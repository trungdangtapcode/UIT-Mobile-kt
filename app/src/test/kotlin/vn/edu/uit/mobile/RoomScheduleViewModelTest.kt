package vn.edu.uit.mobile

import android.app.Application
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomInfo
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleRepository
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleState
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.domain.RoomWeekday
import vn.edu.uit.mobile.schedule.RoomScheduleIntent
import vn.edu.uit.mobile.schedule.RoomScheduleViewModel

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class RoomScheduleViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private val fixedToday = LocalDate(2026, 12, 30)

    private class FakeRoomScheduleRepository : RoomScheduleRepository {
        private val _state = MutableStateFlow(RoomScheduleState())
        override val state: StateFlow<RoomScheduleState> = _state.asStateFlow()
        val requests = mutableListOf<Pair<RoomScheduleQuery, Boolean>>()

        override suspend fun initialize() = Unit

        override suspend fun load(query: RoomScheduleQuery, forceRefresh: Boolean) {
            requests += query to forceRefresh
            val place = query.building.placeToken
            val rooms = listOf(
                RoomInfo(101, "${query.building.code}1.02", "${query.building.code}1.02", 80, "1", "LT", place),
                RoomInfo(102, "${query.building.code}2.05", "${query.building.code}2.05", 45, "2", "TH", place)
            )
            val periods = listOf(
                RoomPeriod("first", "Tiết 1", 1.0, RoomPeriodSession.MORNING, "07:30", "08:15"),
                RoomPeriod("noon", "Trưa", 5.5, RoomPeriodSession.NOON, "11:30", "13:00"),
                RoomPeriod("eleventh", "Tiết 11", 11.0, RoomPeriodSession.EVENING, "17:00", "17:45")
            )
            val bookings = listOf(
                RoomBooking(
                    id = 1L,
                    roomId = 101,
                    date = query.date,
                    weekdayCode = "wednesday",
                    periodCodes = listOf("first"),
                    title = "Lập trình di động",
                    unitName = "SE114.Q21",
                    quantity = 60,
                    type = RoomEventType.TIMETABLE,
                    lecturerName = "Nguyễn Văn A"
                ),
                RoomBooking(
                    id = 2L,
                    roomId = 102,
                    date = query.date,
                    weekdayCode = "wednesday",
                    periodCodes = listOf("eleventh"),
                    title = "Thi cuối kỳ",
                    unitName = "IT004.Q21",
                    quantity = 40,
                    type = RoomEventType.EXAM,
                    isLeave = true
                )
            )
            val snap = RoomScheduleSnapshot(
                query = query,
                dateFrom = query.date,
                dateTo = query.date,
                resolvedRoomId = query.roomId ?: rooms.first().id,
                rooms = rooms,
                periods = periods,
                weekdays = listOf(RoomWeekday("wednesday", "Thứ tư", 3, query.date)),
                bookings = bookings,
                checkedAt = 1_798_600_000L
            )
            _state.value = _state.value.copy(
                activeQuery = query,
                snapshots = _state.value.snapshots + (query.cacheKey to snap),
                loading = false,
                error = null
            )
        }

        override suspend fun refresh() {
            load(_state.value.activeQuery, forceRefresh = true)
        }

        override suspend fun clear() {
            _state.value = RoomScheduleState()
        }
    }

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun cleanup() {
        models.clear()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test
    fun lookupAndFilteringUpdateQueryAndFilteredRooms() = runTest(dispatcher) {
        val repo = FakeRoomScheduleRepository()
        val vm = RoomScheduleViewModel(
            repository = repo,
            currentDate = { fixedToday },
            currentMinutesOfDay = { 7 * 60 + 45 }
        ).also { models.put("room", it) }

        vm.onIntent(RoomScheduleIntent.OpenCampus)
        runCurrent()
        assertEquals(1, repo.requests.size)
        assertEquals(RoomBuilding.A, vm.uiState.value.query.building)
        assertEquals(2, vm.uiState.value.filtered?.entries?.size)
        assertEquals("first", vm.uiState.value.currentPeriod?.code)
        assertEquals(listOf("1", "2"), vm.uiState.value.filtered?.availableFloors)

        vm.onIntent(RoomScheduleIntent.SelectFloor("2"))
        runCurrent()
        assertEquals(listOf("A2.05"), vm.uiState.value.filtered?.entries?.map { it.room.code })

        vm.onIntent(RoomScheduleIntent.SelectSession(RoomPeriodSession.EVENING))
        runCurrent()
        assertEquals(1, vm.uiState.value.filtered?.canceledBookingCount)

        vm.onIntent(RoomScheduleIntent.LookupRoom("P. B1.02", LocalDate(2026, 12, 31)))
        runCurrent()
        assertEquals(RoomBuilding.B, vm.uiState.value.query.building)
        assertEquals(LocalDate(2026, 12, 31), vm.uiState.value.query.date)
        assertEquals("B1.02", vm.uiState.value.searchQuery)
        assertNull(vm.uiState.value.selectedFloor)
        assertNull(vm.uiState.value.selectedSession)
        assertEquals(listOf("B1.02"), vm.uiState.value.filtered?.entries?.map { it.room.code })

        vm.onIntent(RoomScheduleIntent.ResetFilters)
        runCurrent()
        assertEquals("", vm.uiState.value.searchQuery)
        assertNull(vm.uiState.value.selectedType)
        assertNull(vm.uiState.value.selectedFloor)
        assertNull(vm.uiState.value.selectedSession)
        assertFalse(vm.uiState.value.occupiedOnly)

        vm.onIntent(RoomScheduleIntent.SelectEventType(RoomEventType.EXAM))
        vm.onIntent(RoomScheduleIntent.ToggleOccupiedOnly(true))
        runCurrent()
        assertEquals(listOf("B2.05"), vm.uiState.value.filtered?.entries?.map { it.room.code })

        vm.onIntent(RoomScheduleIntent.OpenRoomCalendar(roomId = 101, building = RoomBuilding.B, date = LocalDate(2027, 1, 5)))
        runCurrent()
        assertEquals(RoomScheduleView.ROOM, vm.uiState.value.query.view)
        assertEquals(101, vm.uiState.value.query.roomId)
        assertEquals(LocalDate(2027, 1, 5), vm.uiState.value.selectedRoomDate)

        vm.onIntent(RoomScheduleIntent.Refresh)
        runCurrent()
        assertTrue(repo.requests.last().second)
        assertNotNull(vm.uiState.value.snapshot)
    }
}
