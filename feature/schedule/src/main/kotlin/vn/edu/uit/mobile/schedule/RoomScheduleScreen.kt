package vn.edu.uit.mobile.schedule

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.uit.mobile.designsystem.CampusMono
import vn.edu.uit.mobile.designsystem.EmptyState
import vn.edu.uit.mobile.designsystem.InlineNotice
import vn.edu.uit.mobile.designsystem.PageHeading
import vn.edu.uit.mobile.designsystem.Panel
import vn.edu.uit.mobile.designsystem.SearchField
import vn.edu.uit.mobile.designsystem.StatusPill
import vn.edu.uit.mobile.designsystem.TechnicalShapes
import vn.edu.uit.mobile.designsystem.WorkspaceColors
import vn.edu.uit.mobile.designsystem.clockText
import vn.edu.uit.mobile.designsystem.dateText
import vn.edu.uit.mobile.designsystem.text
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.feature.schedule.R

@Composable
fun RoomScheduleScreen(
    viewModel: RoomScheduleViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onIntent(RoomScheduleIntent.OpenCampus) }
    RoomScheduleContent(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = onBack
    )
}

@Composable
fun RoomScheduleContent(
    state: RoomScheduleUiState,
    onIntent: (RoomScheduleIntent) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var inspected by remember { mutableStateOf<BookingInspection?>(null) }

    val snapshot = state.snapshot
    val filtered = state.filtered
    val orderedPeriods = remember(snapshot) {
        snapshot?.let { RoomScheduleEngine.orderedPeriods(it.periods) }.orEmpty()
    }
    val periodsByCode = remember(snapshot) {
        snapshot?.let { RoomScheduleEngine.periodsByCode(it) }.orEmpty()
    }
    val roomsById = remember(snapshot) {
        snapshot?.rooms?.associateBy { it.id }.orEmpty()
    }
    val currentPeriodCode = state.currentPeriod?.code

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("room-schedule-list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onBack, shape = TechnicalShapes.Control) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.rs_back))
                }
                IconButton(
                    onClick = { onIntent(RoomScheduleIntent.Refresh) },
                    enabled = !state.loading
                ) {
                    Icon(Icons.Outlined.Refresh, stringResource(R.string.rs_refresh))
                }
            }
            PageHeading(
                title = stringResource(R.string.rs_title),
                subtitle = stringResource(R.string.rs_subtitle)
            )
        }

        item {
            FreshnessStatusPanel(state, snapshot)
        }

        if (state.storageFailed) {
            item {
                InlineNotice(stringResource(R.string.rs_storage_warning), error = true)
            }
        }

        state.error?.let { appError ->
            item {
                InlineNotice(appError.text(), error = true)
            }
        }

        item {
            CampusZoneSelector(
                selectedBuilding = state.query.building,
                onSelectBuilding = { onIntent(RoomScheduleIntent.SelectBuilding(it)) }
            )
        }

        item {
            ViewAndDateDeck(
                state = state,
                snapshot = snapshot,
                onIntent = onIntent
            )
        }

        item {
            SearchField(
                value = state.searchQuery,
                onValueChange = { onIntent(RoomScheduleIntent.UpdateSearch(it)) },
                placeholder = stringResource(R.string.rs_search_hint),
                modifier = Modifier.testTag("room-schedule-search")
            )
        }

        if (filtered != null && filtered.availableFloors.size > 1 && state.query.view != RoomScheduleView.ROOM) {
            item {
                FloorFilterStrip(
                    floors = filtered.availableFloors,
                    selectedFloor = state.selectedFloor,
                    onSelectFloor = { onIntent(RoomScheduleIntent.SelectFloor(it)) }
                )
            }
        }

        item {
            SessionAndTypeFilterRow(
                view = state.query.view,
                selectedSession = state.selectedSession,
                selectedType = state.selectedType,
                occupiedOnly = state.occupiedOnly,
                onSelectSession = { onIntent(RoomScheduleIntent.SelectSession(it)) },
                onSelectType = { onIntent(RoomScheduleIntent.SelectEventType(it)) },
                onToggleOccupied = { onIntent(RoomScheduleIntent.ToggleOccupiedOnly(it)) }
            )
        }

        if (snapshot == null || filtered == null) {
            if (!state.loading && state.error != null) {
                item {
                    EmptyState(
                        title = stringResource(R.string.rs_error_load_title),
                        detail = stringResource(R.string.rs_error_load_body),
                        action = stringResource(R.string.rs_retry),
                        onAction = { onIntent(RoomScheduleIntent.Refresh) }
                    )
                }
            }
        } else {
            when (state.query.view) {
                RoomScheduleView.DAY, RoomScheduleView.WEEK -> roomAgendaSection(
                    state = state,
                    snapshot = snapshot,
                    filtered = filtered,
                    orderedPeriods = orderedPeriods,
                    periodsByCode = periodsByCode,
                    currentPeriodCode = currentPeriodCode,
                    onIntent = onIntent,
                    onInspectBooking = { inspected = it }
                )
                RoomScheduleView.ROOM -> roomMonthSection(
                    state = state,
                    snapshot = snapshot,
                    filtered = filtered,
                    orderedPeriods = orderedPeriods,
                    periodsByCode = periodsByCode,
                    roomsById = roomsById,
                    currentPeriodCode = currentPeriodCode,
                    onIntent = onIntent,
                    onInspectBooking = { inspected = it }
                )
            }
        }
    }

    inspected?.let { inspection ->
        RoomBookingDetailSheet(
            inspection = inspection,
            currentView = state.query.view,
            selectedBuilding = state.query.building,
            orderedPeriods = orderedPeriods,
            periodsByCode = periodsByCode,
            buildingFloors = filtered?.availableFloors.orEmpty(),
            currentPeriodCode = currentPeriodCode,
            referenceDate = state.referenceDate,
            onDismiss = { inspected = null },
            onOpenRoomCalendar = onIntent
        )
    }
}

@Composable
internal fun FreshnessStatusPanel(state: RoomScheduleUiState, snapshot: RoomScheduleSnapshot?) {
    Panel(Modifier.fillMaxWidth(), spacing = 8.dp) {
        val checkedAt = snapshot?.checkedAt
        val livePeriod = state.currentPeriod
        if ((checkedAt != null && checkedAt > 0L) || livePeriod != null || state.loading) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (checkedAt != null && checkedAt > 0L) {
                    Text(
                        stringResource(R.string.rs_freshness, clockText(checkedAt), dateText(checkedAt)),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = CampusMono),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (state.loading) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.rs_loading), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                }
                if (livePeriod != null) {
                    StatusPill(
                        stringResource(
                            R.string.rs_live_period_banner,
                            livePeriod.label,
                            livePeriod.startTime,
                            livePeriod.endTime
                        ),
                        WorkspaceColors.Teal,
                        dot = true
                    )
                }
                if (state.loading && checkedAt != null && checkedAt > 0L) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }
        }
        Text(
            stringResource(R.string.rs_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
