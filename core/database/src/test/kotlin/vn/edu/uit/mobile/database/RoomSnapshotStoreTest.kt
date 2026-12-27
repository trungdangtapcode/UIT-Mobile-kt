package vn.edu.uit.mobile.database

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import vn.edu.uit.mobile.model.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class RoomSnapshotStoreTest {
    private lateinit var db: UitDatabase
    private lateinit var store: RoomSnapshotStore

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), UitDatabase::class.java).allowMainThreadQueries().build()
        store = RoomSnapshotStore(db)
    }

    @After fun close() {
        db.close()
    }

    @Test fun cachedSnapshotEmitsBeforeTransactionUpdate() = runTest {
        val course = Course(42, "account", "IT004.O21", "Cached")
        store.write("account", PortalSnapshot(courses = listOf(course), updatedAt = 1))
        store.observe("account").test {
            assertEquals("Cached", awaitItem().courses.single().fullname)
            store.write("account", PortalSnapshot(courses = listOf(course.copy(fullname = "Synced")), updatedAt = 2))
            assertEquals("Synced", awaitItem().courses.single().fullname)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun accountRemovalAndReplacementClearNormalizedRows() = runTest {
        val one = Course(42, "one", "IT004.O21", "First")
        val two = one.copy(accountId = "two", fullname = "Second")
        store.write("one", PortalSnapshot(courses = listOf(one)))
        store.write("two", PortalSnapshot(courses = listOf(two)))
        assertEquals(1, db.dao().searchCourses("one", "First").first().size)
        store.write("one", PortalSnapshot())
        assertTrue(db.dao().searchCourses("one", "").first().isEmpty())
        store.delete("one")
        assertTrue(store.read("one").courses.isEmpty())
        assertEquals("Second", store.read("two").courses.single().fullname)
    }

    @Test fun studentServiceCacheSurvivesRoundTripAndAccountRemoval() = runTest {
        val services = StudentServicesSnapshot(tuition = TuitionSummary(emptyList(), fetchedAt = 123), procedures = listOf(ProcedureSection(ProcedureKind.TRANSCRIPTS, emptyList(), fetchedAt = 124)))
        store.write("portal", PortalSnapshot(studentServices = services))
        assertEquals(services, store.read("portal").studentServices)
        assertNull(store.read("other").studentServices)
        store.delete("portal")
        assertNull(store.read("portal").studentServices)
    }

    @Test fun transcriptEvidenceSurvivesRoomButAnOlderSnapshotDoesNotGainAnInventedTimestamp() = runTest {
        val attempt = CourseGradeRow("TEST", "Fixture", 2, 7.0, 8.0, null, null, null, "normal", "a", GradeWeights(10, 20, 0, 70))
        val term = SemesterGradeSummary("HK1", 8.0, 2, 2, listOf(attempt), "2026", "semester_1")
        val report = AcademicTranscript(listOf(term), 8.5, 2, overallGpa = 8.0, attemptedCredits = 4)
        val snapshot = PortalSnapshot(transcript = report, sectionSync = mapOf(StudentSection.GRADES to SectionSync(100L, ServiceFailureKind.NETWORK)), updatedAt = 500L)
        store.write("portal", snapshot)
        assertEquals(snapshot, RoomSnapshotStore(db).read("portal"))
        val entity = requireNotNull(db.dao().snapshot("portal"))
        val legacy = com.google.gson.JsonParser.parseString(entity.payload).asJsonObject.apply {
            remove("sectionSync")
            getAsJsonObject("transcript").apply {
                remove("overallGpa")
                remove("attemptedCredits")
                getAsJsonArray("semesters")[0].asJsonObject.apply {
                    remove("year")
                    remove("termKey")
                    getAsJsonArray("courses")[0].asJsonObject.apply {
                        listOf("attemptId", "weights", "incompleteCredits", "invalidScore").forEach { remove(it) }
                    }
                }
            }
        }
        db.dao().save(entity.copy(payload = legacy.toString()))
        val restored = store.read("portal")
        assertTrue(restored.sectionSync.isEmpty())
        assertNull(restored.transcript.overallGpa)
        assertEquals(8.5, restored.transcript.cumulativeGpa)
        assertNull(restored.transcript.semesters.single().courses.single().weights)
    }

    @Test fun oldSnapshotWithoutStudentServicesRemainsReadable() = runTest {
        store.write("old", PortalSnapshot(courses = listOf(Course(1, "old", "IT001", "Programming"))))
        val entity = requireNotNull(db.dao().snapshot("old"))
        val payload = com.google.gson.JsonParser.parseString(entity.payload).asJsonObject.apply {
            remove("studentServices")
            remove("portalLinked")
        }
        db.dao().save(entity.copy(payload = payload.toString()))
        val old = store.read("old")
        assertNull(old.studentServices)
        assertFalse(old.portalLinked)
        assertEquals("IT001", old.courses.single().shortname)
    }

    @Test fun cachedMonthAndNewsStatusSurviveReopenAndOlderJsonDefaultsAreSafe() = runTest {
        val snapshot = PortalSnapshot(
            events = listOf(CalendarEvent("m:1", 1, "m", 4, "Deadline", 120, stale = true, extension = AssignmentExtension(300, 60))),
            calendarMonths = listOf(CalendarMonthSync("m", 2027, 1, 55, true)),
            courseNews = listOf(Discussion(3, 5, "Note", "Lecturer", 20, courseId = 4, accountId = "m", stale = true))
        )
        store.write("m", snapshot)
        assertEquals(snapshot, RoomSnapshotStore(db).read("m"))
        val entity = requireNotNull(db.dao().snapshot("m"))
        val legacy = com.google.gson.JsonParser.parseString(entity.payload).asJsonObject.apply {
            remove("calendarMonths")
            getAsJsonArray("events")[0].asJsonObject.remove("stale")
            getAsJsonArray("events")[0].asJsonObject.remove("extension")
            getAsJsonArray("courseNews")[0].asJsonObject.apply {
                remove("courseId")
                remove("accountId")
                remove("stale")
            }
        }
        db.dao().save(entity.copy(payload = legacy.toString()))
        val restored = store.read("m")
        assertTrue(restored.calendarMonths.isEmpty())
        assertFalse(restored.events.single().stale)
        assertNull(restored.events.single().extension)
        assertFalse(restored.courseNews.single().stale)
        assertNull(restored.courseNews.single().courseId)
        assertNull(restored.courseNews.single().accountId)
    }

    @Test fun reminderCheckpointUpsertsSurvivesAdapterRecreationAndIsRemovedWithItsAccount() = runTest {
        val one = vn.edu.uit.mobile.domain.assignmentReminderKey("one")
        val two = vn.edu.uit.mobile.domain.assignmentReminderKey("two")
        db.dao().reserveDelivery(DeliveredAlert(one, 100))
        db.dao().reserveDelivery(DeliveredAlert(one, 200))
        db.dao().reserveDelivery(DeliveredAlert(two, 300))
        assertEquals(200L, db.dao().deliveryTime(one))
        RoomSnapshotStore(db).delete("one")
        assertNull(db.dao().deliveryTime(one))
        assertEquals(300L, db.dao().deliveryTime(two))
    }
}
