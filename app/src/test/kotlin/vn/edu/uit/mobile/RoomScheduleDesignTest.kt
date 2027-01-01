package vn.edu.uit.mobile

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.edu.uit.mobile.common.AppError
import vn.edu.uit.mobile.designsystem.UitTheme
import vn.edu.uit.mobile.designsystem.WorkspaceFrame
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomInfo
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.domain.RoomWeekday
import vn.edu.uit.mobile.model.DaaTimetableSlot
import vn.edu.uit.mobile.model.PortalSnapshot
import vn.edu.uit.mobile.model.PortalType
import vn.edu.uit.mobile.schedule.RoomScheduleContent
import vn.edu.uit.mobile.schedule.RoomScheduleIntent
import vn.edu.uit.mobile.schedule.RoomScheduleUiState
import vn.edu.uit.mobile.schedule.ScheduleContent
import vn.edu.uit.mobile.schedule.ScheduleState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomScheduleDesignTest {
    @get:Rule
    val compose = createComposeRule()

    @After
    fun reset() {
        RuntimeEnvironment.setFontScale(1f)
    }

    private val anchorDate = LocalDate(2026, 12, 30)
    private val periods = listOf(
        RoomPeriod("first", "Tiết 1", 1.0, RoomPeriodSession.MORNING, "07:30", "08:15"),
        RoomPeriod("second", "Tiết 2", 2.0, RoomPeriodSession.MORNING, "08:15", "09:00"),
        RoomPeriod("third", "Tiết 3", 3.0, RoomPeriodSession.MORNING, "09:00", "09:45"),
        RoomPeriod("noon", "Trưa", 5.5, RoomPeriodSession.NOON, "11:30", "13:00"),
        RoomPeriod("eleventh", "Tiết 11", 11.0, RoomPeriodSession.EVENING, "17:00", "17:45"),
        RoomPeriod("twelfth", "Tiết 12", 12.0, RoomPeriodSession.EVENING, "17:45", "18:30")
    )
    private val rooms = listOf(
        RoomInfo(101, "B1.02", "B1.02", 80, "1", "LT", "Nhà B"),
        RoomInfo(102, "B2.04", "B2.04", 45, "2", "TH", "Nhà B"),
        RoomInfo(103, "B3.01", "B3.01", 60, "3", "LT", "Nhà B")
    )
    private val bookings = listOf(
        RoomBooking(
            id = 1001L,
            roomId = 101,
            date = anchorDate,
            weekdayCode = "wednesday",
            periodCodes = listOf("first", "second", "third"),
            title = "SE114 Mobile Application Development",
            unitName = "SE114.Q21",
            quantity = 65,
            type = RoomEventType.TIMETABLE,
            isLeave = false,
            lecturerName = "ThS. Nguyễn Văn A"
        ),
        RoomBooking(
            id = 1002L,
            roomId = 101,
            date = anchorDate,
            weekdayCode = "wednesday",
            periodCodes = listOf("noon"),
            startTime = "12:00",
            endTime = "12:45",
            title = "SE114 Design Review",
            unitName = "Khoa CNPM",
            quantity = 20,
            type = RoomEventType.MEETING
        ),
        RoomBooking(
            id = 1003L,
            roomId = 102,
            date = anchorDate,
            weekdayCode = "wednesday",
            periodCodes = listOf("eleventh", "twelfth"),
            title = "NT106 Linux Lab Exam",
            unitName = "NT106.Q21.2",
            quantity = 40,
            type = RoomEventType.EXAM,
            isLeave = true,
            lecturerName = "TS. Trần Văn B"
        ),
        RoomBooking(
            id = 1004L,
            roomId = 101,
            date = LocalDate(2026, 12, 29),
            weekdayCode = "tuesday",
            periodCodes = listOf("first", "second"),
            title = "Make-up Session",
            unitName = "SE114.Q21",
            quantity = 55,
            type = RoomEventType.MAKEUP
        )
    )

    private fun uiState(
        view: RoomScheduleView = RoomScheduleView.DAY,
        error: AppError? = null,
        selectedRoomId: Int? = if (view == RoomScheduleView.ROOM) 101 else null
    ): RoomScheduleUiState {
        val query = RoomScheduleQuery(view, RoomBuilding.B, anchorDate, selectedRoomId)
        val weekDays = listOf(
            RoomWeekday("monday", "Thứ hai", 1, LocalDate(2026, 12, 28)),
            RoomWeekday("tuesday", "Thứ ba", 2, LocalDate(2026, 12, 29)),
            RoomWeekday("wednesday", "Thứ tư", 3, LocalDate(2026, 12, 30)),
            RoomWeekday("thursday", "Thứ năm", 4, LocalDate(2026, 12, 31)),
            RoomWeekday("friday", "Thứ sáu", 5, LocalDate(2027, 1, 1)),
            RoomWeekday("saturday", "Thứ bảy", 6, LocalDate(2027, 1, 2)),
            RoomWeekday("sunday", "Chủ nhật", 0, LocalDate(2027, 1, 3))
        )
        val snapshot = RoomScheduleSnapshot(
            query = query,
            dateFrom = when (view) {
                RoomScheduleView.ROOM -> LocalDate(2026, 12, 1)
                RoomScheduleView.WEEK -> LocalDate(2026, 12, 28)
                RoomScheduleView.DAY -> anchorDate
            },
            dateTo = when (view) {
                RoomScheduleView.ROOM -> LocalDate(2026, 12, 31)
                RoomScheduleView.WEEK -> LocalDate(2027, 1, 3)
                RoomScheduleView.DAY -> anchorDate
            },
            resolvedRoomId = selectedRoomId,
            rooms = rooms,
            periods = periods,
            weekdays = if (view == RoomScheduleView.DAY) listOf(weekDays[2]) else weekDays,
            bookings = bookings.filter { view != RoomScheduleView.DAY || it.date == anchorDate },
            checkedAt = 1_798_600_000L
        )
        return RoomScheduleUiState(
            query = query,
            selectedRoomDate = anchorDate,
            referenceDate = anchorDate,
            isViewingToday = true,
            currentPeriod = periods[1],
            snapshot = snapshot,
            filtered = RoomScheduleEngine.filter(
                snapshot = snapshot,
                building = RoomBuilding.B,
                selectedRoomId = selectedRoomId
            ),
            error = error,
            failedAt = if (error != null) 1_798_600_100L else null
        )
    }

    @Test
    fun dayViewRendersEveningAndNoonPeriodsWithFreshnessAndDisclaimer() {
        compose.setContent { Frame { RoomScheduleContent(uiState(), onIntent = {}, onBack = {}) } }
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("B1.02"))
        compose.onNodeWithText("SE114 Mobile Application Development").assertIsDisplayed()
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("B2.04"))
        compose.onNodeWithText("P.11–12").assertIsDisplayed()
        compose.onAllNodesWithText("Canceled").onLast().assertIsDisplayed()
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("Public Portal room occupancy and university timetable"))
        capture("room-schedule-day-390-phone")
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun bookingBottomSheetDisplaysRoomDetailsAndMonthAction() {
        val recorded = mutableListOf<RoomScheduleIntent>()
        compose.setContent { Frame { RoomScheduleContent(uiState(), onIntent = { recorded += it }, onBack = {}) } }
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("SE114 Mobile Application Development"))
        compose.onNodeWithText("SE114 Mobile Application Development").performClick()
        compose.onNodeWithText("ThS. Nguyễn Văn A").assertIsDisplayed()
        compose.onNodeWithText("65 students").assertIsDisplayed()
        compose.onNodeWithText("Open room month view").assertIsDisplayed()
        capture("room-schedule-sheet-360-phone")
        compose.onNodeWithText("Open room month view").performClick()
        assertTrue(recorded.any { it is RoomScheduleIntent.OpenRoomCalendar })
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun roomMonthCalendarSupportsLargeText() {
        RuntimeEnvironment.setFontScale(1.3f)
        compose.setContent { Frame { RoomScheduleContent(uiState(RoomScheduleView.ROOM), onIntent = {}, onBack = {}) } }
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("Room location"))
        capture("room-schedule-month-location-412-large-phone")
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("SE114 Mobile Application Development"))
        compose.onAllNodesWithText("SE114 Mobile Application Development").onFirst().assertIsDisplayed()
        capture("room-schedule-month-412-large-phone")
    }

    @Test
    fun weekViewDisplaysMultiDayRoomBookingsAcrossWeek() {
        compose.setContent { Frame { RoomScheduleContent(uiState(RoomScheduleView.WEEK), onIntent = {}, onBack = {}) } }
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("Make-up Session"))
        compose.onNodeWithText("Make-up Session").assertIsDisplayed()
        capture("room-schedule-week-390-phone")
    }

    @Test
    @Config(qualifiers = "vi-rVN-w390dp-h844dp-mdpi")
    fun vietnameseLocaleTranslatesHeadersFiltersAndPeriods() {
        compose.setContent { Frame(dark = false) { RoomScheduleContent(uiState(), onIntent = {}, onBack = {}) } }
        compose.onNodeWithText("Lịch phòng & TKB trường").assertIsDisplayed()
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("B2.04"))
        compose.onNodeWithText("Tiết 11–12").assertIsDisplayed()
        compose.onAllNodesWithText("Báo nghỉ").onLast().assertIsDisplayed()
        capture("room-schedule-day-vi-390-phone")
    }

    @Test
    fun offlineRefreshFailurePreservesCachedSchedule() {
        val state = uiState(error = AppError.PortalUnavailable(PortalType.UIT_PORTAL, "http_503"))
        compose.setContent { Frame { RoomScheduleContent(state, onIntent = {}, onBack = {}) } }
        compose.onNodeWithTag("room-schedule-list").performScrollToNode(hasText("B1.02"))
        compose.onNodeWithText("SE114 Mobile Application Development").assertIsDisplayed()
    }

    @Test
    fun personalScheduleLinksToCampusRoomsAndEntryRoomLookup() {
        var openedCampus = false
        var lookedUp: Pair<String, LocalDate>? = null
        val snapshot = PortalSnapshot(
            timetable = listOf(
                DaaTimetableSlot(
                    classCode = "SE114.Q21",
                    courseCode = "SE114",
                    courseName = "Mobile Development",
                    credits = 4,
                    dayOfWeek = 3,
                    lessonStart = 1,
                    lessonEnd = 3,
                    room = "P. B1.02",
                    lecturerName = "ThS. Nguyễn Văn A",
                    startDate = "2026-12-01",
                    endDate = "2027-01-15"
                )
            )
        )
        val scheduleState = ScheduleState(
            snapshot = snapshot,
            anchor = anchorDate
        )
        compose.setContent {
            Frame {
                ScheduleContent(
                    state = scheduleState,
                    onRoomSchedule = { openedCampus = true },
                    onLookupRoom = { room, date -> lookedUp = room to date }
                )
            }
        }
        compose.onNodeWithText("Campus rooms").performClick()
        assertTrue(openedCampus)
        compose.onAllNodes(hasText("Mobile Development")).onFirst().performClick()
        compose.onNodeWithText("View room schedule").performClick()
        assertEquals("P. B1.02" to anchorDate, lookedUp)
    }

    @Composable
    private fun Frame(dark: Boolean = true, content: @Composable () -> Unit) {
        UitTheme(dark = dark, dynamic = false) {
            WorkspaceFrame(1, {}, {}, "Synthetic", true, false, 1_798_600_000L) {
                content()
            }
        }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (java.lang.Boolean.getBoolean("roborazzi.test.record")) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(64)
            compose.waitForIdle()
            captureScreenRoboImage(File(System.getProperty("uit.preview.dir"), "$name.png").absolutePath)
        }
    }
}
