package vn.edu.uit.mobile.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.*
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.moodle.MoodleGateway

internal data class MonthRead(val first: LocalDate, val result: AppResult<List<CalendarEvent>, AppError>)

internal suspend fun MoodleGateway.readCalendar(first: LocalDate, count: Int): List<MonthRead> {
    val reads = mutableListOf<MonthRead>()
    for (delta in 0 until count) {
        val month = first.plus(delta, DateTimeUnit.MONTH)
        val result = appResult(PortalType.MOODLE) { calendar(month.year, month.monthNumber) }
        reads += MonthRead(month, result)
        if (result is AppResult.Failure && result.error == AppError.SessionExpired) break
    }
    return reads
}

// A calendar week can straddle two months. Only a successful read of the
// event's own UIT-local month can confirm its removal. Fresh IDs win on moves.
internal fun PortalSnapshot.mergeCalendar(accountId: String, reads: List<MonthRead>, now: Long): PortalSnapshot {
    val months = calendarMonths.associateBy { Triple(it.accountId, it.year, it.month) }.toMutableMap()
    val replacements = linkedMapOf<String, CalendarEvent>()
    val retained = events.toMutableList()
    for ((first, result) in reads) {
        val key = Triple(accountId, first.year, first.monthNumber)
        val start = dateAt(first, LocalTime(0, 0))
        val end = dateAt(first.plus(1, DateTimeUnit.MONTH), LocalTime(0, 0))
        fun belongs(event: CalendarEvent) = event.accountId == accountId && event.start in start until end
        val success = result is AppResult.Success
        val savedAt = if (success) now else months[key]?.lastSuccessAt ?: 0L
        months[key] = CalendarMonthSync(accountId, first.year, first.monthNumber, savedAt, !success)
        when (result) {
            is AppResult.Success -> {
                retained.removeAll(::belongs)
                result.data.filter(::belongs).forEach { replacements[it.key] = it.copy(stale = false) }
            }
            is AppResult.Failure -> retained.replaceAll { if (belongs(it)) it.copy(stale = true) else it }
        }
    }
    val merged = (replacements.values + retained).distinctBy { it.accountId to it.key }.sortedBy { it.start }
    return copy(events = merged, calendarMonths = months.values.toList())
}

private val newsTitle = Regex("thông báo|announcement|tin tức|news", RegexOption.IGNORE_CASE)
private val CourseModule.newsId: Long get() = instanceId.takeIf { it > 0 } ?: -id

private data class CourseRead(
    val course: Course,
    val grades: AppResult<List<GradeItem>, AppError>,
    val forums: AppResult<List<ForumRead>, AppError>
)

private data class ForumRead(val forumId: Long, val discussions: AppResult<List<Discussion>, AppError>)

private suspend fun MoodleGateway.readCourse(course: Course): CourseRead {
    val grades = appResult(PortalType.MOODLE) { grades(course.id) }
    if (grades is AppResult.Failure && grades.error == AppError.SessionExpired) return CourseRead(course, grades, grades)
    val forums = appResult(PortalType.MOODLE) {
        val modules = sections(course.id).flatMap { it.modules }
            .filter { it.type == "forum" && newsTitle.containsMatchIn(it.name) }
            .distinctBy { it.newsId }
        val reads = mutableListOf<ForumRead>()
        for (module in modules) {
            val result = appResult(PortalType.MOODLE) { discussions(module) }
            if (result is AppResult.Failure && result.error == AppError.SessionExpired) throw SessionExpiredException()
            reads += ForumRead(module.newsId, result)
        }
        reads
    }
    return CourseRead(course, grades, forums)
}

internal data class CourseRefresh(val snapshot: PortalSnapshot, val error: AppError?, val anySuccess: Boolean)

internal suspend fun MoodleGateway.refreshCourses(accountId: String, cached: PortalSnapshot, catalogLoaded: Boolean): CourseRefresh {
    val limit = Semaphore(4)
    val results = coroutineScope {
        cached.courses.filter { it.accountId == accountId && it.classification !in setOf("past", "hidden", "future") && !it.hidden }
            .map { course -> async { limit.withPermit { readCourse(course) } } }.awaitAll()
    }
    val grades = cached.grades.toMutableMap()
    val news = mutableListOf<Discussion>()
    val failedCourses = mutableSetOf<Long>()
    val failedForums = mutableSetOf<Pair<Long, Long>>()
    val owners = mutableMapOf<Long, Long>()
    // Older Room snapshots stored the forum ID without an owning course.
    cached.sections.values.flatten().flatMap { it.modules }.filter { it.type == "forum" }
        .forEach { owners[it.newsId] = it.courseId }
    var error: AppError? = null
    var anySuccess = false
    fun failed(cause: AppError) {
        if (error != AppError.SessionExpired) error = cause
    }
    for ((course, gradeResult, forums) in results) {
        when (gradeResult) {
            is AppResult.Success -> {
                grades["$accountId:${course.id}"] = gradeResult.data
                anySuccess = true
            }
            is AppResult.Failure -> failed(gradeResult.error)
        }
        when (forums) {
            is AppResult.Failure -> {
                failedCourses += course.id
                failed(forums.error)
            }
            is AppResult.Success -> {
                if (forums.data.isEmpty()) anySuccess = true
                for ((forumId, discussions) in forums.data) {
                    owners[forumId] = course.id
                    when (discussions) {
                        is AppResult.Failure -> {
                            failedForums += course.id to forumId
                            failed(discussions.error)
                        }
                        is AppResult.Success -> {
                            anySuccess = true
                            news += discussions.data.map { it.copy(accountId = accountId, courseId = course.id, forumId = forumId, stale = false) }
                        }
                    }
                }
            }
        }
    }
    val requested = results.map { it.course.id }.toSet()
    for (previous in cached.courseNews) {
        if (previous.accountId != null && previous.accountId != accountId) continue
        val owner = previous.courseId ?: owners[previous.forumId]
        val unresolved = when {
            owner == null -> !catalogLoaded || failedCourses.isNotEmpty() || previous.forumId == 0L && failedForums.isNotEmpty()
            owner !in requested -> !catalogLoaded
            else -> owner in failedCourses || (owner to previous.forumId) in failedForums
        }
        if (unresolved) news += previous.copy(accountId = accountId, courseId = owner, stale = true)
    }
    val merged = news.distinctBy { Triple(it.courseId, it.forumId, it.id) }.sortedByDescending { it.created }
    return CourseRefresh(cached.copy(grades = grades, courseNews = merged), error, anySuccess)
}
