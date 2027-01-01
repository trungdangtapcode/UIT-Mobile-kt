package vn.edu.uit.mobile

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.edu.uit.mobile.common.today
import vn.edu.uit.mobile.daa.PublicRoomScheduleClient
import vn.edu.uit.mobile.data.LocalRoomScheduleRepository
import vn.edu.uit.mobile.data.StudyStorage
import vn.edu.uit.mobile.designsystem.UitTheme
import vn.edu.uit.mobile.designsystem.WorkspaceFrame
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.schedule.RoomScheduleScreen
import vn.edu.uit.mobile.schedule.RoomScheduleViewModel

/** Actual live UIT Portal /lich-phong responses through the production client, parser, repository, ViewModel, and Compose UI. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-rVN-w390dp-h844dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class RoomScheduleLiveDesignTest {
    @get:Rule
    val compose = createComposeRule()

    private class MemoryStorage : StudyStorage {
        private val entries = mutableMapOf<String, String>()
        override fun read(key: String): String? = entries[key]
        override fun write(key: String, value: String) {
            entries[key] = value
        }
        override fun remove(key: String) {
            entries.remove(key)
        }
        override fun removeAccount(accountId: String) = error("No account operations on public room schedule")
    }

    private fun liveRepository(): LocalRoomScheduleRepository = LocalRoomScheduleRepository(
        remote = PublicRoomScheduleClient(),
        storage = MemoryStorage(),
        ioDispatcher = Dispatchers.IO
    )

    private fun outputDir(): File = File(requireNotNull(System.getProperty("uit.roomSchedule.output"))).apply { mkdirs() }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()
        captureScreenRoboImage(File(outputDir(), "$name.png").absolutePath)
    }

    @Composable
    private fun LiveFrame(checkedAt: Long, content: @Composable () -> Unit) {
        UitTheme(dark = true, dynamic = false) {
            WorkspaceFrame(1, {}, {}, "UIT Portal Live", true, false, checkedAt) {
                content()
            }
        }
    }

    @Test
    fun livePortalDayBuildingBAndDetailSheet() = runBlocking {
        Assume.assumeTrue(java.lang.Boolean.getBoolean("uit.roomSchedule.live"))
        val repo = liveRepository()
        val query = RoomScheduleQuery(RoomScheduleView.DAY, RoomBuilding.B, today())
        repo.load(query, forceRefresh = true)

        val repoState = repo.state.value
        assertNull("Expected live Portal request to succeed: ${repoState.error}", repoState.error)
        val snap = requireNotNull(repoState.currentSnapshot)
        assertTrue("Expected non-empty live rooms in Building B", snap.rooms.isNotEmpty())
        assertTrue("Expected live bookings in Building B", snap.bookings.isNotEmpty())

        val filtered = RoomScheduleEngine.filter(snap, RoomBuilding.B, occupiedOnly = true)
        val busyEntry = filtered.entries.first { it.bookings.isNotEmpty() }
        val firstBooking = busyEntry.bookings.first { it.title.isNotBlank() }

        val vm = RoomScheduleViewModel(repo)
        compose.setContent {
            LiveFrame(snap.checkedAt) {
                RoomScheduleScreen(vm, onBack = {})
            }
        }
        compose.waitForIdle()
        capture("live-room-day-b-top-390")

        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText(firstBooking.title))
        compose.onAllNodes(hasText(firstBooking.title)).onFirst().assertIsDisplayed()
        capture("live-room-day-b-list-390")

        compose.onAllNodes(hasText(firstBooking.title)).onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Xem lịch tháng của phòng").assertIsDisplayed()
        capture("live-room-day-b-sheet-390")

        File(outputDir(), "room-schedule-live-day-provenance.txt").writeText(
            buildString {
                appendLine("Captured: ${Instant.now()}")
                appendLine("Runtime: Robolectric API 35 native Compose host rendering; host lacks /dev/kvm permission for x86_64 emulator")
                appendLine("Mode: anonymous live HTTPS GET (no cookies, no university credentials)")
                appendLine("URL: https://portal.uit.edu.vn/lich-phong?view=${query.view.wireValue}&building=${query.building.code}&date=${query.date}")
                appendLine("Rooms: ${snap.rooms.size}")
                appendLine("Periods: ${snap.periods.size} (${snap.periods.firstOrNull()?.code}..${snap.periods.lastOrNull()?.code})")
                appendLine("Bookings: ${snap.bookings.size}")
                appendLine("Sampled room: ${busyEntry.room.code} (${busyEntry.room.placeName}, cap=${busyEntry.room.capacity})")
                appendLine("Sampled booking: ${firstBooking.title} | unit=${firstBooking.unitName} | periods=${firstBooking.periodCodes} | leave=${firstBooking.isLeave}")
            }
        )
    }

    @Test
    fun livePortalWeekBuildingA() = runBlocking {
        Assume.assumeTrue(java.lang.Boolean.getBoolean("uit.roomSchedule.live"))
        val repo = liveRepository()
        val query = RoomScheduleQuery(RoomScheduleView.WEEK, RoomBuilding.A, today())
        repo.load(query, forceRefresh = true)

        val repoState = repo.state.value
        assertNull("Expected live Portal week request to succeed: ${repoState.error}", repoState.error)
        val snap = requireNotNull(repoState.currentSnapshot)
        assertTrue("Expected live rooms in Building A", snap.rooms.isNotEmpty())
        val firstBusy = RoomScheduleEngine.filter(snap, RoomBuilding.A).entries.firstOrNull { it.bookings.isNotEmpty() }
        assertNotNull("Expected at least one booked room in Building A week view", firstBusy)
        val targetBooking = requireNotNull(firstBusy).bookings.first { it.title.isNotBlank() }

        val vm = RoomScheduleViewModel(repo)
        compose.setContent {
            LiveFrame(snap.checkedAt) {
                RoomScheduleScreen(vm, onBack = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText(targetBooking.title))
        compose.onAllNodes(hasText(targetBooking.title)).onFirst().assertIsDisplayed()
        capture("live-room-week-a-390")

        File(outputDir(), "room-schedule-live-week-provenance.txt").writeText(
            buildString {
                appendLine("Captured: ${Instant.now()}")
                appendLine("URL: https://portal.uit.edu.vn/lich-phong?view=week&building=A&date=${query.date}")
                appendLine("Range: ${snap.dateFrom}..${snap.dateTo}")
                appendLine("Rooms: ${snap.rooms.size}, Bookings: ${snap.bookings.size}")
                appendLine("Sampled: ${firstBusy.room.code} -> ${targetBooking.title}")
            }
        )
    }

    @Test
    @Config(qualifiers = "vi-rVN-w412dp-h915dp-mdpi")
    fun livePortalRoomMonthlyCalendar() = runBlocking {
        Assume.assumeTrue(java.lang.Boolean.getBoolean("uit.roomSchedule.live"))
        val repo = liveRepository()
        val dayQuery = RoomScheduleQuery(RoomScheduleView.DAY, RoomBuilding.B, today())
        repo.load(dayQuery, forceRefresh = true)
        val daySnap = requireNotNull(repo.state.value.currentSnapshot)
        val busiestRoom = daySnap.bookings
            .groupingBy { it.roomId }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?.let { id -> daySnap.rooms.firstOrNull { it.id == id } }
            ?: daySnap.rooms.first()

        val roomQuery = RoomScheduleQuery(RoomScheduleView.ROOM, RoomBuilding.B, today(), roomId = busiestRoom.id)
        repo.load(roomQuery, forceRefresh = true)
        val roomSnap = requireNotNull(repo.state.value.currentSnapshot)
        assertTrue("Expected bookings in monthly room calendar", roomSnap.bookings.isNotEmpty())

        val vm = RoomScheduleViewModel(repo)
        compose.setContent {
            LiveFrame(roomSnap.checkedAt) {
                RoomScheduleScreen(vm, onBack = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("Vị trí phòng"))
        capture("live-room-month-b-calendar-412")

        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("Lịch trong tháng", substring = true))
        capture("live-room-month-b-412")

        File(outputDir(), "room-schedule-live-room-provenance.txt").writeText(
            buildString {
                appendLine("Captured: ${Instant.now()}")
                appendLine("URL: https://portal.uit.edu.vn/lich-phong?view=room&building=B&date=${roomQuery.date}&room=${busiestRoom.id}")
                appendLine("Room: ${busiestRoom.code} (id=${busiestRoom.id}, cap=${busiestRoom.capacity})")
                appendLine("Month range: ${roomSnap.dateFrom}..${roomSnap.dateTo}, grid=${roomSnap.gridFrom}..${roomSnap.gridTo}")
                appendLine("Bookings in month: ${roomSnap.bookings.size}")
            }
        )
    }
}
