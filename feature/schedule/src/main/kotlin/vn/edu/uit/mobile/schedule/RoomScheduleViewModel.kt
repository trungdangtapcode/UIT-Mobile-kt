package vn.edu.uit.mobile.schedule

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import vn.edu.uit.mobile.common.AppError
import vn.edu.uit.mobile.common.UitTimeZone
import vn.edu.uit.mobile.common.today
import vn.edu.uit.mobile.designsystem.BaseMviViewModel
import vn.edu.uit.mobile.domain.FilteredRoomSchedule
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleRepository
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView

data class RoomScheduleUiState(
    val query: RoomScheduleQuery = RoomScheduleQuery(),
    val selectedType: RoomEventType? = null,
    val selectedSession: RoomPeriodSession? = null,
    val selectedFloor: String? = null,
    val searchQuery: String = "",
    val occupiedOnly: Boolean = false,
    val selectedRoomDate: LocalDate = today(),
    val referenceDate: LocalDate = today(),
    val isViewingToday: Boolean = true,
    val currentPeriod: RoomPeriod? = null,
    val snapshot: RoomScheduleSnapshot? = null,
    val filtered: FilteredRoomSchedule? = null,
    val loading: Boolean = false,
    val error: AppError? = null,
    val failedAt: Long? = null,
    val storageFailed: Boolean = false
)

sealed interface RoomScheduleIntent {
    data object OpenCampus : RoomScheduleIntent
    data object Refresh : RoomScheduleIntent
    data object JumpToday : RoomScheduleIntent
    data object ResetFilters : RoomScheduleIntent
    data class SelectView(val view: RoomScheduleView) : RoomScheduleIntent
    data class SelectBuilding(val building: RoomBuilding) : RoomScheduleIntent
    data class ShiftDate(val steps: Int) : RoomScheduleIntent
    data class SelectRoom(val roomId: Int) : RoomScheduleIntent
    data class OpenRoomCalendar(val roomId: Int, val building: RoomBuilding? = null, val date: LocalDate? = null) : RoomScheduleIntent
    data class LookupRoom(val rawRoom: String, val date: LocalDate) : RoomScheduleIntent
    data class SelectEventType(val type: RoomEventType?) : RoomScheduleIntent
    data class SelectSession(val session: RoomPeriodSession?) : RoomScheduleIntent
    data class SelectFloor(val floor: String?) : RoomScheduleIntent
    data class UpdateSearch(val query: String) : RoomScheduleIntent
    data class ToggleOccupiedOnly(val enabled: Boolean) : RoomScheduleIntent
    data class FocusMonthDate(val date: LocalDate) : RoomScheduleIntent
}

private data class RoomScheduleFilters(
    val type: RoomEventType? = null,
    val session: RoomPeriodSession? = null,
    val floor: String? = null,
    val search: String = "",
    val occupiedOnly: Boolean = false,
    val selectedRoomDate: LocalDate = today()
)

class RoomScheduleViewModel(
    private val repository: RoomScheduleRepository,
    private val currentDate: () -> LocalDate = { today() },
    private val currentMinutesOfDay: () -> Int = {
        val time = Clock.System.now().toLocalDateTime(UitTimeZone).time
        time.hour * 60 + time.minute
    }
) : BaseMviViewModel<RoomScheduleUiState, RoomScheduleIntent, Unit>(
    RoomScheduleUiState(
        query = RoomScheduleQuery(date = currentDate()),
        selectedRoomDate = currentDate(),
        referenceDate = currentDate()
    )
) {
    private val filters = MutableStateFlow(RoomScheduleFilters(selectedRoomDate = currentDate()))

    init {
        viewModelScope.launch {
            combine(repository.state, filters) { repoState, filter ->
                val snap = repoState.currentSnapshot
                val computed = snap?.let {
                    RoomScheduleEngine.filter(
                        snapshot = it,
                        building = repoState.activeQuery.building,
                        typeFilter = filter.type,
                        sessionFilter = filter.session,
                        floorFilter = filter.floor,
                        searchQuery = filter.search,
                        occupiedOnly = filter.occupiedOnly,
                        selectedRoomId = repoState.activeQuery.roomId ?: it.resolvedRoomId
                    )
                }
                val referenceDate = currentDate()
                val isToday = repoState.activeQuery.date == referenceDate
                val livePeriod = if (snap != null && isToday) {
                    RoomScheduleEngine.currentPeriod(snap.periods, currentMinutesOfDay())
                } else {
                    null
                }
                RoomScheduleUiState(
                    query = repoState.activeQuery,
                    selectedType = filter.type,
                    selectedSession = filter.session,
                    selectedFloor = filter.floor,
                    searchQuery = filter.search,
                    occupiedOnly = filter.occupiedOnly,
                    selectedRoomDate = filter.selectedRoomDate,
                    referenceDate = referenceDate,
                    isViewingToday = isToday,
                    currentPeriod = livePeriod,
                    snapshot = snap,
                    filtered = computed,
                    loading = repoState.loading,
                    error = repoState.error,
                    failedAt = repoState.failedAt,
                    storageFailed = repoState.storageFailed
                )
            }.collect { nextState ->
                state.value = nextState
            }
        }
    }

    override fun onIntent(intent: RoomScheduleIntent) {
        val currentQuery = state.value.query
        when (intent) {
            RoomScheduleIntent.OpenCampus -> {
                if (state.value.snapshot == null && !state.value.loading) {
                    launchLoad(currentQuery, forceRefresh = false)
                }
            }
            RoomScheduleIntent.Refresh -> {
                viewModelScope.launch { repository.refresh() }
            }
            RoomScheduleIntent.JumpToday -> {
                val targetDate = currentDate()
                filters.value = filters.value.copy(selectedRoomDate = targetDate)
                launchLoad(currentQuery.copy(date = targetDate), forceRefresh = false)
            }
            RoomScheduleIntent.ResetFilters -> {
                filters.value = filters.value.copy(
                    type = null,
                    session = null,
                    floor = null,
                    search = "",
                    occupiedOnly = false
                )
            }
            is RoomScheduleIntent.SelectView -> {
                val candidateRoom = if (intent.view == RoomScheduleView.ROOM) {
                    currentQuery.roomId
                        ?: state.value.filtered?.entries?.firstOrNull()?.room?.id
                        ?: state.value.filtered?.selectedRoom?.id
                } else {
                    null
                }
                launchLoad(
                    currentQuery.copy(view = intent.view, roomId = candidateRoom),
                    forceRefresh = false
                )
            }
            is RoomScheduleIntent.SelectBuilding -> {
                val nextRoomId = if (currentQuery.view == RoomScheduleView.ROOM) null else currentQuery.roomId
                filters.value = filters.value.copy(floor = null)
                launchLoad(
                    currentQuery.copy(building = intent.building, roomId = nextRoomId),
                    forceRefresh = false
                )
            }
            is RoomScheduleIntent.ShiftDate -> {
                val nextDate = when (currentQuery.view) {
                    RoomScheduleView.DAY -> currentQuery.date.plus(intent.steps, DateTimeUnit.DAY)
                    RoomScheduleView.WEEK -> currentQuery.date.plus(intent.steps * 7, DateTimeUnit.DAY)
                    RoomScheduleView.ROOM -> currentQuery.date.plus(intent.steps, DateTimeUnit.MONTH)
                }
                filters.value = filters.value.copy(selectedRoomDate = nextDate)
                launchLoad(currentQuery.copy(date = nextDate), forceRefresh = false)
            }
            is RoomScheduleIntent.SelectRoom -> {
                filters.value = filters.value.copy(selectedRoomDate = currentQuery.date)
                launchLoad(
                    currentQuery.copy(view = RoomScheduleView.ROOM, roomId = intent.roomId),
                    forceRefresh = false
                )
            }
            is RoomScheduleIntent.OpenRoomCalendar -> {
                val nextDate = intent.date ?: currentQuery.date
                val nextBuilding = intent.building ?: currentQuery.building
                filters.value = filters.value.copy(
                    search = "",
                    floor = null,
                    selectedRoomDate = nextDate
                )
                launchLoad(
                    RoomScheduleQuery(
                        view = RoomScheduleView.ROOM,
                        building = nextBuilding,
                        date = nextDate,
                        roomId = intent.roomId
                    ),
                    forceRefresh = false
                )
            }
            is RoomScheduleIntent.LookupRoom -> {
                val hint = RoomScheduleEngine.lookupHint(intent.rawRoom, intent.date)
                filters.value = RoomScheduleFilters(
                    type = null,
                    session = null,
                    floor = null,
                    search = hint.searchQuery,
                    occupiedOnly = false,
                    selectedRoomDate = hint.date
                )
                launchLoad(
                    RoomScheduleQuery(
                        view = RoomScheduleView.DAY,
                        building = hint.building,
                        date = hint.date
                    ),
                    forceRefresh = false
                )
            }
            is RoomScheduleIntent.SelectEventType -> {
                filters.value = filters.value.copy(type = intent.type)
            }
            is RoomScheduleIntent.SelectSession -> {
                filters.value = filters.value.copy(session = intent.session)
            }
            is RoomScheduleIntent.SelectFloor -> {
                filters.value = filters.value.copy(floor = intent.floor)
            }
            is RoomScheduleIntent.UpdateSearch -> {
                filters.value = filters.value.copy(search = intent.query)
            }
            is RoomScheduleIntent.ToggleOccupiedOnly -> {
                filters.value = filters.value.copy(occupiedOnly = intent.enabled)
            }
            is RoomScheduleIntent.FocusMonthDate -> {
                filters.value = filters.value.copy(selectedRoomDate = intent.date)
            }
        }
    }

    private fun launchLoad(query: RoomScheduleQuery, forceRefresh: Boolean) {
        viewModelScope.launch {
            repository.load(query, forceRefresh = forceRefresh)
        }
    }
}
