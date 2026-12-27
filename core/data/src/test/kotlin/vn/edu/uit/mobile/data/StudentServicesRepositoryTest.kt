package vn.edu.uit.mobile.data

import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.*
import java.io.File
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.network.*

class StudentServicesRepositoryTest {
    @get:Rule val directory = TemporaryFolder()
    private val portal = PortalSession(Account("portal-test", "https://portal.uit.edu.vn", 1, "Test Student", PortalType.UIT_PORTAL), "ums_portal_session=synthetic")
    private class Sessions(initial: List<PortalSession>) : SessionStore {
        override val sessions = MutableStateFlow(initial)
        override suspend fun save(sessions: List<PortalSession>) {
            this.sessions.value = sessions
        }
        override suspend fun remove(accountId: String) {
            sessions.value = sessions.value.filterNot { it.account.id == accountId }
        }
    }
    private class Store : SnapshotStore {
        val values = mutableMapOf<String, MutableStateFlow<PortalSnapshot>>()
        private fun entry(id: String) = values.getOrPut(id) { MutableStateFlow(PortalSnapshot()) }
        override fun observe(accountId: String): Flow<PortalSnapshot> = entry(accountId)
        override suspend fun read(accountId: String) = entry(accountId).value
        override suspend fun write(accountId: String, snapshot: PortalSnapshot) {
            entry(accountId).value = snapshot
        }
        override suspend fun delete(accountId: String) {
            entry(accountId).value = PortalSnapshot()
        }
    }

    @Test fun studentContextRequiresASelectedLeaseAndAnExplicitCategory() = runTest {
        val second = PortalSession(Account("second", portal.account.baseUrl, 2, "Second", PortalType.UIT_PORTAL), "fixture-two")
        val courses = PortalSession(Account("courses", "https://courses.uit.edu.vn", 2, "Second", PortalType.MOODLE), "fixture-moodle")
        val sessions = Sessions(listOf(portal, courses, second))
        val store = Store()
        store.write(portal.account.id, PortalSnapshot(transcript = AcademicTranscript(cumulativeGpa = 4.0), updatedAt = 330))
        store.write(second.account.id, PortalSnapshot(transcript = AcademicTranscript(cumulativeGpa = 8.0), updatedAt = 400).recordRead(StudentSection.GRADES, 200))
        val whenAsked = StudentWindow.of(StudentPeriod.THIS_WEEK, 1800000000L)
        val source = OfflinePortalRepository(sessions, store, directory.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { error("Offline answers must not contact UIT") }.studentContext
        val identities = source.identities.first()
        assertEquals(2, identities.size)
        val student = identities.single { it.key == "second" }
        assertTrue(StudentSection.DEADLINES in student.sections)
        val grant = StudentGrant(student, setOf(StudentSection.GRADES), 10)
        val report = source.read(grant, StudentSection.GRADES, whenAsked, false) as StudentRecord.Grades
        assertEquals(8.0, report.transcript.cumulativeGpa)
        assertEquals(200L, report.origin.lastSuccessAt)
        assertTrue(report.origin.stale(1800000000L))
        assertTrue(runCatching { source.read(grant, StudentSection.TIMETABLE, whenAsked, false) }.isFailure)
        sessions.save(listOf(portal, courses, second.copy(cookie = "changed-session")))
        assertTrue(runCatching { source.read(grant, StudentSection.GRADES, whenAsked, false) }.isFailure)
        sessions.remove("second")
        assertTrue(runCatching { source.read(grant, StudentSection.GRADES, whenAsked, false) }.isFailure)
    }

    @Test fun focusedTranscriptRefreshNeverRefreshesOtherServicesOrAccounts() = runTest {
        val store = Store()
        val sessions = Sessions(listOf(portal))
        val paths = mutableListOf<String>()
        var online = true
        val repository = OfflinePortalRepository(sessions, store, directory.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { lease ->
            SafePortalTransport(
                lease,
                HttpClient(
                    MockEngine { request ->
                        paths += request.url.encodedPath
                        if (!online) throw java.io.IOException("Offline")
                        respond("""{"bySemester":{"semester_groups":[],"summary":{"gpa_accumulated":8.5}}}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                )
            )
        }
        val source = repository.studentContext
        val grant = StudentGrant(source.identities.first().single(), setOf(StudentSection.GRADES), 1)
        val window = StudentWindow.of(StudentPeriod.THIS_WEEK, 1800000000L)
        val fresh = source.read(grant, StudentSection.GRADES, window, true) as StudentRecord.Grades
        assertTrue(fresh.origin.lastSuccessAt > 0)
        assertEquals(8.5, fresh.transcript.cumulativeGpa)
        online = false
        val saved = source.read(grant, StudentSection.GRADES, window, true) as StudentRecord.Grades
        assertEquals(fresh.transcript, saved.transcript)
        assertEquals(fresh.origin.lastSuccessAt, saved.origin.lastSuccessAt)
        assertEquals(ServiceFailureKind.NETWORK, saved.origin.failure)
        assertEquals(setOf("/api/sinh-vien/bang-diem"), paths.toSet())
    }

    @Test fun deadlineStatusUsesOnlyBoundedAjaxReadsAndNeverReplaysLatePermissionFromCache() = runTest {
        val account = PortalSession(Account("courses", "https://courses.uit.edu.vn", 1, "Test", PortalType.MOODLE), "fixture", "fixture")
        val at = dateAt(LocalDate(2026, 12, 21), LocalTime(14, 0))
        val store = Store()
        val calls = mutableListOf<String>()
        var supported = true
        val client = object : PortalTransport {
            override val session = account
            override suspend fun download(url: String, destination: File): DownloadedFile = error("No downloads")
            override suspend fun request(path: String, method: HttpMethod, configure: HttpRequestBuilder.() -> Unit): ByteArray {
                assertTrue(path.startsWith("/lib/ajax/service.php?"))
                assertEquals(HttpMethod.Post, method)
                val call = Json.parseToJsonElement(HttpRequestBuilder().apply(configure).body as String).jsonArray.single().jsonObject
                val name = call.getValue("methodname").jsonPrimitive.content
                calls += name
                val data = when (name) {
                    "core_calendar_get_calendar_monthly_view" -> {
                        val events = (1L..11L).map { key ->
                            obj("id" to key, "name" to "Task $key", "timestart" to at - key * 60, "course" to obj("id" to 4), "eventtype" to "due", "modulename" to "assign", "instance" to key)
                        }
                        obj("weeks" to listOf(obj("days" to listOf(obj("events" to events))))).toString()
                    }
                    "mod_assign_get_submission_status" -> {
                        if (!supported) return """[{"error":true,"exception":{"errorcode":"invalidfunction","message":"Not available for ajax"}}]""".toByteArray()
                        when (call.getValue("args").jsonObject.getValue("assignid").jsonPrimitive.long) {
                            1L -> """{"lastattempt":{"submissionsenabled":true,"locked":false,"cansubmit":true,"submission":{"status":"draft"}}}"""
                            2L -> """{"lastattempt":{"submissionsenabled":true,"locked":true,"cansubmit":true,"submission":{"status":"draft"}}}"""
                            3L -> """{"lastattempt":{"submission":{"status":"submitted"}}}"""
                            4L -> """{"lastattempt":{"extensionduedate":${at + 7200},"submission":{"status":"new"}}}"""
                            else -> """{"lastattempt":{"submission":{"status":"new"}}}"""
                        }
                    }
                    else -> error("Unexpected Moodle operation")
                }
                return """[{"error":false,"data":$data}]""".toByteArray()
            }
        }
        val source = AccountStudentContext(Sessions(listOf(account)), store, Mutex(), AppDispatchers(StandardTestDispatcher(testScheduler)), { client }, { at })
        val grant = StudentGrant(source.identities.first().single(), setOf(StudentSection.DEADLINES), 1)
        val window = StudentWindow(at - 3600, at)
        suspend fun read(refresh: Boolean) = source.read(grant, StudentSection.DEADLINES, window, refresh) as StudentRecord.Deadlines
        assertTrue(read(false).origin.partial)
        assertTrue(calls.isEmpty())
        val checked = read(true)
        assertTrue(checked.origin.partial)
        assertEquals(8, calls.count { it == "mod_assign_get_submission_status" })
        assertEquals(true, checked.tasks.single { it.title == "Task 1" }.canSubmitNow)
        assertEquals(false, checked.tasks.single { it.title == "Task 2" }.canSubmitNow)
        assertEquals(true, checked.tasks.single { it.title == "Task 3" }.submitted)
        assertTrue(checked.tasks.none { it.title == "Task 4" })
        assertNull(checked.tasks.single { it.title == "Task 5" }.canSubmitNow)
        assertTrue(read(false).tasks.all { it.canSubmitNow == null })
        assertEquals(9, calls.size)
        supported = false
        val unavailable = read(true)
        assertTrue(unavailable.origin.partial)
        assertTrue(unavailable.tasks.all { it.canSubmitNow == null })
        assertEquals(11, calls.size)
    }

    @Test fun focusedServiceReadsProvideTheRequestedTimeWindowAndMinimalTuitionFieldsOnly() = runTest {
        val store = Store()
        val sessions = Sessions(listOf(portal))
        val reads = mutableListOf<Pair<HttpMethod, String>>()
        val source = OfflinePortalRepository(sessions, store, directory.root, AppDispatchers(StandardTestDispatcher(testScheduler))) { lease ->
            SafePortalTransport(
                lease,
                HttpClient(
                    MockEngine { req ->
                        val path = req.url.encodedPath
                        reads += req.method to path
                        val data = when (path) {
                            "/api/sinh-vien/tkb/dang-ky" -> """{"rows":[{"code":"TEST.01","subjectCode":"TEST","subjectName":"Test course","startDate":"2026-12-01","endDate":"2026-12-30","slots":[{"thu":2,"tietBatDau":1,"tietKetThuc":3,"room":"A1"},{"thu":3,"tietBatDau":1,"tietKetThuc":3,"room":"B2"}]}]}"""
                            "/api/sv/tuition" -> """{"records":[{"id":"test","remaining":120,"note":"private note","detail_ids":[],"payment_ids":[{"bank_name":"private bank"}]}]}"""
                            else -> error("No profile or health reads")
                        }
                        respond(data, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                )
            )
        }.studentContext
        val grant = StudentGrant(source.identities.first().single(), setOf(StudentSection.TIMETABLE, StudentSection.TUITION), 1)
        val window = StudentWindow.of(StudentPeriod.TODAY, dateAt(LocalDate(2026, 12, 21), LocalTime(6, 0)))
        val timetable = source.read(grant, StudentSection.TIMETABLE, window, true) as StudentRecord.Timetable
        assertEquals("A1", timetable.classes.single().room)
        val tuition = source.read(grant, StudentSection.TUITION, window, true) as StudentRecord.Tuition
        assertEquals("120", tuition.terms.single().remaining)
        assertFalse(tuition.toString().contains("private"))
        assertEquals(listOf(HttpMethod.Get to "/api/sinh-vien/tkb/dang-ky", HttpMethod.Post to "/api/sv/tuition"), reads)
        assertTrue(tuition.origin.lastSuccessAt > 0)
    }

    @Test fun offlineServiceRefreshRetainsEachCachedSectionAndItsTimestamp() = runTest {
        val sessions = Sessions(listOf(portal))
        val store = Store()
        val cached = StudentServicesSnapshot(tuition = TuitionSummary(emptyList(), 100), procedures = listOf(ProcedureSection(ProcedureKind.TRANSCRIPTS, emptyList(), fetchedAt = 101)))
        store.write(portal.account.id, PortalSnapshot(studentServices = cached))
        val http = HttpClient(MockEngine { throw java.io.IOException("offline") })
        val repository = OfflinePortalRepository(sessions, store, directory.root, AppDispatchers(StandardTestDispatcher(testScheduler)), { SafePortalTransport(it, http) })
        assertTrue(repository.refreshStudentServices() is AppResult.Failure)
        val result = requireNotNull(store.read(portal.account.id).studentServices)
        assertEquals(cached.tuition, result.tuition)
        assertEquals(cached.procedures, result.procedures)
        assertEquals(9, result.issues.size)
        assertTrue(result.issues.all { it.failure == ServiceFailureKind.NETWORK })
        assertTrue(repository.snapshot.first().portalLinked)
        assertEquals(result, repository.snapshot.first().studentServices)
    }

    @Test fun oneBadServiceDoesNotPreventOtherReadsAndOnlyTuitionUsesPost() = runTest {
        val store = Store()
        val cached = ProcedureSection(ProcedureKind.TRANSCRIPTS, listOf(ProcedureRecord("test", "Official transcript", "Processing", "2026-10-01", "")), fetchedAt = 50)
        store.write(portal.account.id, PortalSnapshot(studentServices = StudentServicesSnapshot(procedures = listOf(cached))))
        val requests = mutableListOf<Pair<HttpMethod, String>>()
        val http = HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                requests += request.method to path
                val body = when {
                    path == "/api/sv/tuition" -> """{"records":[]}"""
                    path.endsWith("giay-xac-nhan") -> """{"history":{"xnsv":[],"vvnh":[],"ggt":[],"xntt":[],"drl":[],"udgd":[],"gkhk":[]}}"""
                    path.endsWith("xin-bang-diem") -> """{"unexpected":true}"""
                    path.endsWith("hoan-thi") -> """{"history":[],"reexamHistory":[]}"""
                    path.endsWith("xac-nhan-chung-chi") -> """{"certs":[]}"""
                    path.endsWith("tot-nghiep") -> """{"data":{"conditions":[],"debts":[]}}"""
                    else -> """{"history":[]}"""
                }
                respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }
        )
        val repository = OfflinePortalRepository(Sessions(listOf(portal)), store, directory.root, AppDispatchers(StandardTestDispatcher(testScheduler)), { SafePortalTransport(it, http) })
        assertTrue(repository.refreshStudentServices() is AppResult.Failure)
        val result = requireNotNull(store.read(portal.account.id).studentServices)
        assertEquals(cached, result.procedures.single { it.kind == ProcedureKind.TRANSCRIPTS })
        assertNotNull(result.tuition)
        assertNotNull(result.graduation)
        assertEquals(ServiceFailureKind.INVALID_RESPONSE, result.issues.single().failure)
        assertEquals(9, requests.size)
        assertEquals(listOf("/api/sv/tuition"), requests.filter { it.first == HttpMethod.Post }.map { it.second })
    }

    @Test fun expiredSessionStopsFurtherStudentServiceRequests() = runTest {
        var requests = 0
        val http = HttpClient(
            MockEngine {
                requests++
                respond("", HttpStatusCode.Unauthorized)
            }
        )
        val store = Store()
        val repository = OfflinePortalRepository(Sessions(listOf(portal)), store, directory.root, AppDispatchers(StandardTestDispatcher(testScheduler)), { SafePortalTransport(it, http) })
        val result = repository.refreshStudentServices() as AppResult.Failure
        assertEquals(AppError.SessionExpired, result.error)
        assertEquals(1, requests)
        assertEquals(ServiceFailureKind.SIGN_IN, store.read(portal.account.id).studentServices?.issues?.single()?.failure)
    }

    @Test fun serviceCacheDisappearsWhenPortalAccountIsRemovedWhileMoodleRemains() = runTest {
        val moodle = portal.copy(account = portal.account.copy(id = "moodle", baseUrl = "https://courses.uit.edu.vn", portal = PortalType.MOODLE))
        val sessions = Sessions(listOf(moodle, portal))
        val store = Store()
        store.write(portal.account.id, PortalSnapshot(studentServices = StudentServicesSnapshot(tuition = TuitionSummary(emptyList(), 123))))
        val repository = OfflinePortalRepository(sessions, store, directory.root)
        assertTrue(repository.snapshot.first().portalLinked)
        VaultAccountRepository(sessions, store).remove(portal.account.id)
        assertFalse(repository.snapshot.first().portalLinked)
        assertNull(repository.snapshot.first().studentServices)
        assertNull(store.read(portal.account.id).studentServices)
    }
}
