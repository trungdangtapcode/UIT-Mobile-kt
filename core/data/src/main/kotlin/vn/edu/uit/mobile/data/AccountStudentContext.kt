package vn.edu.uit.mobile.data

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.*
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.daa.StudentServicesClient
import vn.edu.uit.mobile.daa.UitPortalClient
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.moodle.AjaxMoodleApiClient
import vn.edu.uit.mobile.moodle.MoodleGateway
import vn.edu.uit.mobile.network.PortalTransport

internal fun AppError.asServiceFailure() = when (this) {
    AppError.SessionExpired -> ServiceFailureKind.SIGN_IN
    AppError.NetworkOffline -> ServiceFailureKind.NETWORK
    is AppError.PortalUnavailable -> if (code == "invalidresponse") ServiceFailureKind.INVALID_RESPONSE else ServiceFailureKind.UNAVAILABLE
    else -> ServiceFailureKind.UNAVAILABLE
}

internal fun PortalSnapshot.recordRead(section: StudentSection, now: Long, error: AppError? = null): PortalSnapshot {
    val status = if (error == null) SectionSync(now) else SectionSync(sectionSync[section]?.lastSuccessAt ?: 0L, error.asServiceFailure())
    return copy(sectionSync = sectionSync + (section to status))
}

/** Operates on individual vault leases and snapshot rows, never the merged dashboard. */
internal class AccountStudentContext(
    private val vault: SessionStore,
    private val store: SnapshotStore,
    private val mutex: Mutex,
    private val dispatchers: AppDispatchers,
    private val transport: (PortalSession) -> PortalTransport,
    private val now: () -> Long = { Clock.System.now().epochSeconds }
) : StudentContextSource {
    private class Owner(val portal: PortalSession?, val moodle: PortalSession?) {
        private val primary = requireNotNull(portal ?: moodle).account
        val identity = StudentIdentity(
            primary.id,
            primary.displayName,
            buildSet {
                if (portal != null) addAll(listOf(StudentSection.GRADES, StudentSection.TIMETABLE, StudentSection.TUITION))
                if (moodle != null) add(StudentSection.DEADLINES)
            },
            practiceDigest(listOfNotNull(portal, moodle).flatMap { listOf(it.account.id, it.cookie, it.sesskey) })
        )
    }

    private fun owners(sessions: List<PortalSession>): List<Owner> {
        val moodle = sessions.filter { it.account.portal == PortalType.MOODLE && it.account.userId > 0 }
        val portal = sessions.filter { it.account.portal == PortalType.UIT_PORTAL && it.account.userId > 0 && it.account.baseUrl == "https://portal.uit.edu.vn" }
        val paired = portal.map { record ->
            val matching = moodle.singleOrNull { it.account.baseUrl == "https://courses.uit.edu.vn" && it.account.userId == record.account.userId }
                ?.takeIf { portal.count { session -> session.account.userId == record.account.userId } == 1 }
            Owner(record, matching)
        }
        return paired + moodle.filter { candidate -> paired.none { it.moodle == candidate } }.map { Owner(null, it) }
    }

    override val identities = vault.sessions.map { sessions -> owners(sessions).map { it.identity } }.distinctUntilChanged()

    override suspend fun read(grant: StudentGrant, section: StudentSection, window: StudentWindow, refresh: Boolean): StudentRecord = withContext(dispatchers.io) {
        require(section in grant.enabled)
        suspend fun owner(): Owner {
            currentCoroutineContext().ensureActive()
            return owners(vault.sessions.first()).singleOrNull { it.identity == grant.owner } ?: throw SessionExpiredException()
        }
        val selection = owner()
        val session = requireNotNull(if (section == StudentSection.DEADLINES) selection.moodle else selection.portal)
        val id = session.account.id
        val snapshot = if (refresh) {
            mutex.withLock {
                owner()
                val old = store.read(id)
                val at = now()
                val loaded = appResult(session.account.portal) {
                    transport(session).use { source ->
                        when (section) {
                            StudentSection.GRADES -> old.copy(transcript = UitPortalClient(source).transcript())
                            StudentSection.TIMETABLE -> old.copy(timetable = UitPortalClient(source).timetable())
                            StudentSection.DEADLINES -> {
                                val first = LocalDate(window.first.year, window.first.monthNumber, 1)
                                val count = (window.last.year - first.year) * 12 + window.last.monthNumber - first.monthNumber + 1
                                val months = MoodleGateway(source, AjaxMoodleApiClient(source), allowSubmissionPageFallback = false).readCalendar(first, count)
                                val error = months.mapNotNull { (it.result as? AppResult.Failure)?.error }.lastOrNull()
                                old.mergeCalendar(id, months, at).recordRead(section, at, error)
                            }
                            StudentSection.TUITION -> {
                                val tuition = StudentServicesClient(source).tuition().copy(fetchedAt = at)
                                val services = old.studentServices ?: StudentServicesSnapshot()
                                old.copy(studentServices = services.copy(tuition = tuition, issues = services.issues.filterNot { it.key == "tuition" }))
                            }
                        }
                    }
                }
                val updated = when (loaded) {
                    is AppResult.Success -> if (section == StudentSection.DEADLINES) loaded.data else loaded.data.recordRead(section, at)
                    is AppResult.Failure -> old.recordRead(section, at, loaded.error)
                }
                owner()
                store.write(id, updated)
                updated
            }
        } else {
            store.read(id)
        }
        owner()
        val checks = if (section == StudentSection.DEADLINES && refresh && snapshot.sectionSync[section]?.failure == null) {
            checkSubmissions(session, snapshot, window) { owner() }
        } else {
            SubmissionChecks()
        }
        owner()
        snapshot.toStudentRecord(section, id, window, checks)
    }

    // Additional submission reads are exclusive to an explicit refresh. The
    // permission only describes this turn and is never copied to Room.
    private suspend fun checkSubmissions(
        session: PortalSession,
        snapshot: PortalSnapshot,
        window: StudentWindow,
        checkOwner: suspend () -> Unit
    ): SubmissionChecks {
        val at = now()
        val overdue = window.endExclusive <= at
        val events = snapshot.events.filter {
            it.accountId == session.account.id &&
                !it.stale &&
                it.deadline &&
                it.eventType == "due" &&
                it.assignmentId != null &&
                it.courseId != null &&
                it.start in window.start until window.endExclusive &&
                (overdue || it.start >= at)
        }.sortedBy { if (overdue) -it.start else it.start }.distinctBy { it.assignmentId }
        if (events.isEmpty()) return SubmissionChecks()
        val checked = mutableMapOf<Long, SubmissionStatus>()
        val result = appResult(PortalType.MOODLE) {
            transport(session).use { source ->
                val api = MoodleGateway(source, AjaxMoodleApiClient(source), allowSubmissionPageFallback = false)
                withTimeoutOrNull(15_000) {
                    for (event in events.take(8)) {
                        checkOwner()
                        val assignmentId = requireNotNull(event.assignmentId)
                        val item = Assignment(assignmentId, requireNotNull(event.courseId), 0, event.name, due = event.start, accountId = session.account.id)
                        checked[assignmentId] = api.submission(item)
                    }
                }
            }
        }
        val failure = (result as? AppResult.Failure)?.error?.asServiceFailure()
        return SubmissionChecks(checked, failure, checked.size != events.size)
    }
}

internal data class SubmissionChecks(
    val attempts: Map<Long, SubmissionStatus> = emptyMap(),
    val failure: ServiceFailureKind? = null,
    val partial: Boolean = false
)

internal fun PortalSnapshot.toStudentRecord(section: StudentSection, id: String, window: StudentWindow, checks: SubmissionChecks = SubmissionChecks()): StudentRecord {
    val stamp = sectionSync[section] ?: SectionSync()
    fun origin(path: String, field: String, items: Any, at: Long = stamp.lastSuccessAt, failure: ServiceFailureKind? = stamp.failure, partial: Boolean = false) = StudentProvenance(section, path, field, at, practiceDigest(listOf(id, section.name, at.toString(), items.toString())), failure, partial)
    return when (section) {
        StudentSection.GRADES -> {
            val partial = transcript.semesters.isEmpty() || transcript.semesters.any { it.courses.isEmpty() }
            StudentRecord.Grades(origin("/api/sinh-vien/bang-diem", "bySemester", transcript, partial = partial), transcript)
        }
        StudentSection.TIMETABLE -> {
            val classes = GetUnifiedScheduleUseCase()(PortalSnapshot(timetable = timetable), window.first, window.last)
                .filter { it.start in window.start until window.endExclusive }
                .map { ClassMeeting(it.classCode, it.title, it.room, it.start, it.end) }
            StudentRecord.Timetable(origin("/api/sinh-vien/tkb/dang-ky", "rows.slots", classes), classes)
        }
        StudentSection.DEADLINES -> {
            val first = LocalDate(window.first.year, window.first.monthNumber, 1)
            val requested = generateSequence(first) { it.plus(1, DateTimeUnit.MONTH) }.takeWhile { it <= window.last }.toList()
            val statuses = requested.mapNotNull { date ->
                calendarMonths.singleOrNull { it.accountId == id && it.year == date.year && it.month == date.monthNumber }
            }
            val at = if (statuses.size != requested.size) 0L else statuses.minOf { it.lastSuccessAt }
            val partial = statuses.size != requested.size || statuses.any { it.failed } || checks.partial
            val tasks = events.filter { it.accountId == id && it.deadline && it.start in window.start until window.endExclusive }
                .mapNotNull { event ->
                    val course = courses.firstOrNull { it.accountId == id && it.id == event.courseId }?.shortname.orEmpty()
                    val status = event.assignmentId?.let { checks.attempts[it] }?.takeUnless { event.stale }
                    val due = status?.extensionDue ?: event.start
                    if (due !in window.start until window.endExclusive) return@mapNotNull null
                    val submitted = when {
                        status == null -> event.submitted
                        status.submitted -> true
                        status.requiresSubmission == true -> false
                        else -> null
                    }
                    DueTask(event.name, due, course, submitted, status?.requiresSubmission ?: event.needsAction, event.stale, status?.canSubmitNow)
                }.sortedBy { it.due }
            val path = if (checks.attempts.isEmpty()) "core_calendar_get_calendar_monthly_view" else "core_calendar_get_calendar_monthly_view + mod_assign_get_submission_status"
            val field = if (checks.attempts.isEmpty()) "weeks.days.events" else "weeks.days.events + lastattempt"
            val error = checks.failure ?: stamp.failure?.takeIf { partial || it == ServiceFailureKind.SIGN_IN }
            StudentRecord.Deadlines(origin(path, field, tasks, at, error, partial = partial), tasks)
        }
        StudentSection.TUITION -> {
            val tuition = studentServices?.tuition
            val error = stamp.failure ?: studentServices?.issues?.firstOrNull { it.key == "tuition" }?.failure
            val terms = tuition?.terms.orEmpty().map { term ->
                TuitionBalance(listOf(term.label, term.academicYear).filter(String::isNotBlank).joinToString(" · "), term.remaining, term.dueDate, term.secondDueDate, term.extensionDate, term.status)
            }
            StudentRecord.Tuition(origin("/api/sv/tuition", "records.remaining", terms, tuition?.fetchedAt ?: 0, error), terms)
        }
    }
}
