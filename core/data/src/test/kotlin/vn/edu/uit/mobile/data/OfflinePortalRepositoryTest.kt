package vn.edu.uit.mobile.data

import app.cash.turbine.test
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.client.request.*
import io.ktor.http.HttpMethod
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlinx.datetime.*
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.network.*

class OfflinePortalRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val session = PortalSession(Account("one", "https://courses.uit.edu.vn", 1, "Student", PortalType.MOODLE), "MoodleSession=fake", "key")
    private class Sessions(initial: List<PortalSession>) : SessionStore {
        override val sessions = MutableStateFlow(initial)
        override suspend fun save(sessions: List<PortalSession>) {
            this.sessions.value = sessions
        }
        override suspend fun remove(accountId: String) {
            sessions.value = sessions.value.filterNot { it.account.id == accountId }
        }
    }
    private class Store(initial: PortalSnapshot) : SnapshotStore {
        val value = MutableStateFlow(initial)
        override fun observe(accountId: String): Flow<PortalSnapshot> = value
        override suspend fun read(accountId: String): PortalSnapshot = value.value
        override suspend fun write(accountId: String, snapshot: PortalSnapshot) {
            value.value = snapshot
        }
        override suspend fun delete(accountId: String) {
            value.value = PortalSnapshot()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cacheIsAvailableWithoutWaitingForNetworkAndOfflineSyncRetainsIt() = runTest {
        val course = Course(42, "one", "IT004.O21", "Cached course")
        val cached = PortalSnapshot(courses = listOf(course), updatedAt = 123)
        val store = Store(cached)
        val http = HttpClient(MockEngine { throw java.io.IOException("offline") })
        val repository = OfflinePortalRepository(Sessions(listOf(session)), store, folder.root, AppDispatchers(StandardTestDispatcher(testScheduler)), { SafePortalTransport(it, http) })
        repository.snapshot.test {
            assertEquals(cached, awaitItem())
            val sync = repository.refresh()
            assertTrue(sync is AppResult.Failure)
            assertEquals(AppError.NetworkOffline, repository.syncState.first().error)
            assertEquals(cached, store.read("one"))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        http.close()
    }

    private inner class PartialMoodle : PortalTransport {
        override val session = this@OfflinePortalRepositoryTest.session
        var failures = emptySet<Int>()
        var failedCourses = emptySet<Int>()
        var failedForums = emptySet<Int>()
        var expireAt = ""
        val forumCalls = mutableListOf<Int>()
        var courses = listOf(1, 2)
        var calendarCalls = 0
        var rawMonth: String? = null
        var malformedForum: Int? = null
        var malformedCourse: Int? = null
        override suspend fun download(url: String, destination: java.io.File): DownloadedFile = error("Unexpected download")
        override suspend fun request(path: String, method: HttpMethod, configure: HttpRequestBuilder.() -> Unit): ByteArray {
            val call = Json.parseToJsonElement(HttpRequestBuilder().apply(configure).body as String).jsonArray.single().jsonObject
            val args = call.getValue("args").jsonObject
            if (call.getValue("methodname").jsonPrimitive.content == expireAt) throw SessionExpiredException()
            val response = when (call.getValue("methodname").jsonPrimitive.content) {
                "core_enrol_get_users_courses" -> courses.joinToString(",", "[", "]") { """{"id":$it,"shortname":"Course $it"}""" }
                "core_course_get_enrolled_courses_by_timeline_classification" -> """{"courses":[],"nextoffset":-1}"""
                "core_calendar_get_calendar_monthly_view" -> {
                    if (++calendarCalls in failures) throw java.io.IOException("Month unavailable")
                    rawMonth ?: """{"weeks":[]}"""
                }
                "gradereport_user_get_grade_items" -> """{"usergrades":[]}"""
                "core_course_get_contents" -> {
                    val course = args.getValue("courseid").jsonPrimitive.int
                    if (course in failedCourses) throw java.io.IOException("Missing section")
                    val modules = listOf(10 + course, 20 + course).joinToString(",") {
                        """{"id":$it,"instance":$it,"name":"Announcements","modname":"forum"}"""
                    }
                    if (course == malformedCourse) """[{"id":1,"name":"General"}]""" else """[{"id":1,"name":"General","modules":[$modules]}]"""
                }
                "mod_forum_get_forum_discussions" -> {
                    val id = args.getValue("forumid").jsonPrimitive.int
                    forumCalls += id
                    if (expireAt == "forum-$id") throw SessionExpiredException()
                    if (id in failedForums) throw java.io.IOException("Missing discussion")
                    val story = """{"id":$id,"name":"New","created":$id}"""
                    when (id) {
                        malformedForum -> """{"warnings":[{"message":"Unavailable"}]}"""
                        11 -> """{"discussions":[]}"""
                        else -> """{"discussions":[$story,$story]}"""
                    }
                }
                else -> error("Unexpected Moodle operation")
            }
            return """[{"error":false,"data":$response}]""".toByteArray()
        }
    }

    @Test fun earlyExpiryKeepsUpcomingQuizzesVisibleButIneligibleForNewNotifications() = runTest {
        val first = today().let { LocalDate(it.year, it.monthNumber, 1) }
        val at = dateAt(first, LocalTime(12, 0))
        val events = (0..2).map { offset ->
            CalendarEvent("one:$offset", offset + 1L, "one", 1, "Quiz", dateAt(first.plus(offset, DateTimeUnit.MONTH), LocalTime(12, 15)), deadline = true, needsAction = true)
        }
        val stored = PortalSnapshot(events = events, calendarMonths = listOf(CalendarMonthSync("one", first.year, first.monthNumber, at - 86400, false)))
        assertTrue(stored.verifiedCalendarDeadlines(at).isEmpty())
        assertEquals(listOf(events.first()), stored.verifiedCalendarDeadlines(at - 86400))
        for (method in listOf("core_enrol_get_users_courses", "core_calendar_get_calendar_monthly_view")) {
            val store = Store(stored)
            val transport = PartialMoodle().apply { expireAt = method }
            val repo = OfflinePortalRepository(Sessions(listOf(session)), store, folder.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { transport }
            assertEquals(AppResult.Failure(AppError.SessionExpired), repo.refresh())
            val saved = repo.snapshot.first()
            assertEquals(3, saved.calendarMonths.count { it.failed })
            assertEquals(events.map { it.copy(stale = true) }, saved.events)
            assertTrue(CalculateDeadlineRemindersUseCase()(saved.events, emptySet(), at).isEmpty())
            assertTrue(saved.verifiedCalendarDeadlines(at).isEmpty())
        }
    }

    @Test fun expiryInASecondForumKeepsSuccessfulFirstForumAndStopsFurtherReads() = runTest {
        val old = Discussion(100, 12, "Saved", "Teacher", 10, courseId = 2, accountId = "one")
        val store = Store(PortalSnapshot(courseNews = listOf(old, old.copy(id = 200, forumId = 22))))
        val transport = PartialMoodle().apply {
            courses = listOf(2)
            expireAt = "forum-22"
        }
        val repo = OfflinePortalRepository(Sessions(listOf(session)), store, folder.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { transport }
        assertEquals(AppResult.Failure(AppError.SessionExpired), repo.refresh())
        val result = store.read("one").courseNews
        assertEquals(listOf(12L, 200L), result.map { it.id })
        assertFalse(result.first().stale)
        assertTrue(result.last().stale)
        transport.forumCalls.clear()
        transport.expireAt = "forum-12"
        assertEquals(AppResult.Failure(AppError.SessionExpired), repo.refresh())
        assertEquals(listOf(12), transport.forumCalls)
        assertTrue(store.read("one").courseNews.all { it.stale })
    }

    @Test fun failedCalendarMonthsKeepDeadlinesUntilSuccessfulRetry() = runTest {
        val day = today()
        val due = dateAt(day, LocalTime(23, 59))
        val event = CalendarEvent("one:1", 1, "one", 1, "Cached", due, deadline = true, needsAction = true)
        for (failures in listOf(setOf(1), setOf(1, 2, 3), emptySet())) {
            val store = Store(PortalSnapshot(events = listOf(event), updatedAt = 100))
            val transport = PartialMoodle().apply { this.failures = failures }
            val repository = OfflinePortalRepository(Sessions(listOf(session)), store, folder.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { transport }
            assertEquals(failures.isEmpty(), repository.refresh() is AppResult.Success)
            assertEquals(3, transport.calendarCalls)
            val snapshot = repository.snapshot.first()
            assertEquals(failures.size, snapshot.calendarMonths.count { it.failed })
            if (failures.isNotEmpty()) {
                assertEquals(listOf(event.copy(stale = true)), snapshot.events)
                assertTrue(CalculateDeadlineRemindersUseCase()(snapshot.events, emptySet(), due - 900).isEmpty())
                transport.failures = emptySet()
                assertTrue(repository.calendar(day.year, day.monthNumber) is AppResult.Success)
                assertEquals(failures.size - 1, repository.snapshot.first().calendarMonths.count { it.failed })
            }
            assertTrue(store.read("one").events.isEmpty())
        }
    }

    @Test fun malformedSuccessRetainsOnlyTheAffectedSourcesUntilAnAuthoritativeRetry() = runTest {
        val day = today()
        val event = CalendarEvent("one:1", 1, "one", 1, "Saved", dateAt(day, LocalTime(12, 0)), deadline = true)
        val first = Discussion(100, 11, "Saved", "", 1, courseId = 1, accountId = "one")
        val second = first.copy(id = 200, forumId = 12, courseId = 2)
        val store = Store(PortalSnapshot(events = listOf(event), courseNews = listOf(first, second)))
        val transport = PartialMoodle().apply {
            rawMonth = """{"weeks":[{"days":[{"hasevents":true}]}]}"""
            malformedCourse = 1
            malformedForum = 12
        }
        val repository = OfflinePortalRepository(Sessions(listOf(session)), store, folder.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { transport }
        assertTrue(repository.refresh() is AppResult.Failure)
        val cached = store.read("one")
        assertEquals(listOf(event.copy(stale = true)), cached.events)
        assertEquals(listOf(22L), cached.courseNews.filterNot { it.stale }.map { it.id })
        assertEquals(setOf(100L, 200L), cached.courseNews.filter { it.stale }.map { it.id }.toSet())
        for (response in listOf(
            """{"initialeventsloaded":0,"weeks":[]}""",
            """{"weeks":[{}]}""",
            """{"weeks":[{"days":[{"events":[{}]}]}]}""",
            """{"weeks":[{"days":[{"hasevents":true,"events":[]}]}]}"""
        )) {
            transport.rawMonth = response
            assertTrue(repository.calendar(day.year, day.monthNumber) is AppResult.Failure)
            assertEquals(event.copy(stale = true), store.read("one").events.single())
        }
        transport.rawMonth = """{"weeks":[{"days":[{"events":[]}]}]}"""
        transport.malformedCourse = null
        transport.malformedForum = null
        assertTrue(repository.refresh() is AppResult.Success)
        assertTrue(store.read("one").events.isEmpty())
        assertEquals(listOf(22L, 21L, 12L), store.read("one").courseNews.map { it.id })
    }

    @Test fun authoritativeMonthOwnsMidnightAndFreshMovesReplaceOtherMonthCopies() {
        val december = LocalDate(2026, 12, 1)
        val january = LocalDate(2027, 1, 1)
        val midnight = dateAt(january, LocalTime(0, 0))
        val moved = CalendarEvent("one:1", 1, "one", 1, "Moved", midnight - 1)
        val other = moved.copy(accountId = "other")
        val future = moved.copy(key = "one:2", id = 2, start = midnight + 40 * 86400)
        val atBoundary = moved.copy(start = midnight)
        val cached = PortalSnapshot(events = listOf(moved, other, future), calendarMonths = listOf(CalendarMonthSync("one", 2026, 12, 99, false)))
        val failedDecember = MonthRead(december, AppResult.Failure(AppError.NetworkOffline))
        val newJanuary = MonthRead(january, AppResult.Success(listOf(atBoundary, atBoundary)))
        for (reads in listOf(listOf(failedDecember, newJanuary), listOf(newJanuary, failedDecember))) {
            val result = cached.mergeCalendar("one", reads, 101)
            assertEquals(listOf(other, atBoundary, future), result.events)
            assertEquals(99L, result.calendarMonths.single { it.failed }.lastSuccessAt)
            assertEquals(101L, result.calendarMonths.single { !it.failed }.lastSuccessAt)
            val cleared = result.mergeCalendar("one", listOf(MonthRead(december, AppResult.Success(emptyList()))), 102)
            assertEquals(result.events, cleared.events)
            assertTrue(cleared.calendarMonths.none { it.failed })
        }
    }

    @Test fun discussionRefreshPreservesOnlyFailedForumsAcrossLegacySnapshotsAndCourseRemoval() = runTest {
        val legacy = Discussion(100, 11, "Cached", "Teacher", 1)
        val oldSibling = legacy.copy(id = 101, forumId = 21, courseId = 1, accountId = "one")
        val foreign = legacy.copy(id = 102, accountId = "unrelated")
        for (order in listOf(listOf(1, 2), listOf(2, 1))) {
            val store = Store(PortalSnapshot(courseNews = listOf(legacy, oldSibling, foreign)))
            val transport = PartialMoodle().apply {
                courses = order
                failedForums = setOf(11)
            }
            val repo = OfflinePortalRepository(Sessions(listOf(session)), store, folder.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { transport }
            assertTrue(repo.refresh() is AppResult.Failure)
            val news = repo.snapshot.first().courseNews
            assertEquals(listOf(22L, 21L, 12L, 100L), news.map { it.id })
            assertEquals(legacy.copy(accountId = "one", courseId = 1, stale = true), news.single { it.stale })
            transport.failedCourses = setOf(1, 2)
            assertTrue(repo.refresh() is AppResult.Failure)
            assertEquals(news.map { it.copy(stale = true) }, repo.snapshot.first().courseNews)
            transport.failedCourses = setOf(1)
            assertTrue(repo.refresh() is AppResult.Failure)
            assertEquals(setOf(100L, 21L), repo.snapshot.first().courseNews.filter { it.stale }.map { it.id }.toSet())
            transport.failedCourses = emptySet()
            transport.failedForums = emptySet()
            assertTrue(repo.refresh() is AppResult.Success)
            assertEquals(listOf(22L, 21L, 12L), repo.snapshot.first().courseNews.map { it.id })
            transport.courses = listOf(2)
            assertTrue(repo.refresh() is AppResult.Success)
            assertTrue(repo.snapshot.first().courseNews.all { it.courseId == 2L && !it.stale })
            transport.courses = emptyList()
            assertTrue(repo.refresh() is AppResult.Success)
            assertTrue(repo.snapshot.first().courseNews.isEmpty())
        }
    }

    @Test fun removingAnAccountFencesAnAlreadyStartedSnapshotWriteAndRejectsLateWriters() = runTest {
        val vault = Sessions(listOf(session))
        val cached = Store(PortalSnapshot())
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val blocked = object : SnapshotStore by cached {
            override suspend fun write(accountId: String, snapshot: PortalSnapshot) {
                entered.complete(Unit)
                resume.await()
                cached.write(accountId, snapshot)
            }
        }
        val fenced = AccountSnapshotStore(vault, blocked)
        val accounts = VaultAccountRepository(vault, fenced)
        val result = PortalSnapshot(transcript = AcademicTranscript(cumulativeGpa = 8.0))
        val pending = launch { fenced.write("one", result) }
        entered.await()
        val removal = launch { accounts.remove("one") }
        testScheduler.runCurrent()
        assertTrue(vault.sessions.first().isEmpty())
        val late = async { runCatching { fenced.write("one", result) }.exceptionOrNull() }
        resume.complete(Unit)
        pending.join()
        removal.join()
        assertTrue(late.await() is SessionExpiredException)
        assertEquals(PortalSnapshot(), cached.read("one"))
    }

    @Test fun failedAccountCleanupStillVisitsEveryPrivateStore() {
        val cleared = mutableListOf<String>()
        fun store(name: String, fail: Boolean) = object : StudyStorage {
            override fun read(key: String): String? = null
            override fun write(key: String, value: String) = error("Unexpected write")
            override fun remove(key: String) = error("Unexpected key")
            override fun removeAccount(accountId: String) {
                cleared += "$name/$accountId"
                check(!fail) { name }
            }
        }
        val stores = listOf(store("first", true), store("second", true), store("third", false))
        val failure = runCatching { clearAccountData("one", stores) }.exceptionOrNull()
        assertEquals(listOf("first/one", "second/one", "third/one"), cleared)
        assertEquals("first", failure?.message)
        assertEquals("second", failure?.suppressed?.single()?.message)
    }

    @Test fun removingAccountDropsCachedData() = runTest {
        val sessions = Sessions(listOf(session))
        val store = Store(PortalSnapshot(courses = listOf(Course(42, "one", "A", "Cached"))))
        val repository = VaultAccountRepository(sessions, store)
        repository.remove("one")
        assertTrue(repository.accounts.first().isEmpty())
        assertTrue(store.read("one").courses.isEmpty())
    }

    @Test fun aTransferFinishingAfterAccountRemovalCannotLeaveDownloadedBytes() = runTest {
        val sessions = Sessions(listOf(session))
        val store = Store(PortalSnapshot())
        val transport = object : PortalTransport {
            override val session = this@OfflinePortalRepositoryTest.session
            override suspend fun request(path: String, method: io.ktor.http.HttpMethod, configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit): ByteArray = error("No page request expected")
            override suspend fun download(url: String, destination: java.io.File): DownloadedFile {
                destination.parentFile!!.mkdirs()
                destination.writeText("Synthetic resource")
                sessions.remove("one")
                return DownloadedFile(destination.path, "a".repeat(64))
            }
        }
        val repository = OfflinePortalRepository(sessions, store, folder.root, transportFactory = { transport })
        val result = repository.download(Course(1, "one", "IT004", "Databases"), CourseFile("Notes.pdf", "https://courses.uit.edu.vn/notes.pdf"))
        assertEquals(AppError.SessionExpired, (result as AppResult.Failure).error)
        assertTrue(folder.root.walkTopDown().none { it.isFile })
    }
}
