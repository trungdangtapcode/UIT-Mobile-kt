package vn.edu.uit.mobile.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.edu.uit.mobile.designsystem.CampusMono
import vn.edu.uit.mobile.designsystem.Panel
import vn.edu.uit.mobile.designsystem.TechnicalShapes
import vn.edu.uit.mobile.designsystem.WorkspaceColors
import vn.edu.uit.mobile.designsystem.readableAccent
import vn.edu.uit.mobile.domain.FilteredRoomSchedule
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.feature.schedule.R

@Composable
internal fun CampusZoneSelector(
    selectedBuilding: RoomBuilding,
    onSelectBuilding: (RoomBuilding) -> Unit
) {
    Panel(Modifier.fillMaxWidth(), spacing = 10.dp) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Apartment, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.rs_zone_title), style = MaterialTheme.typography.titleSmall)
            }
            Text(
                stringResource(R.string.rs_zone_selected, buildingLabel(selectedBuilding)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        val rows = RoomBuilding.entries.chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowBuildings ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowBuildings.forEach { building ->
                        CampusZoneBlock(
                            building = building,
                            selected = building == selectedBuilding,
                            onClick = { onSelectBuilding(building) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CampusZoneBlock(
    building: RoomBuilding,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = readableAccent(buildingColor(building))
    val containerColor = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val borderColor = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = TechnicalShapes.Field,
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    buildingShortCode(building),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = CampusMono, fontWeight = FontWeight.Bold),
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Icon(
                    buildingIcon(building),
                    null,
                    Modifier.size(15.dp),
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                buildingLabel(building),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildingRoleLabel(building),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ViewAndDateDeck(
    state: RoomScheduleUiState,
    snapshot: RoomScheduleSnapshot?,
    onIntent: (RoomScheduleIntent) -> Unit
) {
    Panel(Modifier.fillMaxWidth(), spacing = 10.dp) {
        val views = RoomScheduleView.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            views.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.query.view == mode,
                    onClick = { onIntent(RoomScheduleIntent.SelectView(mode)) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = views.size,
                        baseShape = TechnicalShapes.Control
                    ),
                    label = {
                        Text(
                            viewLabel(mode),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = { onIntent(RoomScheduleIntent.ShiftDate(-1)) }) {
                Icon(Icons.Outlined.ChevronLeft, stringResource(R.string.rs_prev_date))
            }
            Text(
                dateHeaderLabel(state, snapshot),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            TextButton(
                onClick = { onIntent(RoomScheduleIntent.JumpToday) },
                shape = TechnicalShapes.Control
            ) {
                Text(stringResource(R.string.rs_today))
            }
            IconButton(onClick = { onIntent(RoomScheduleIntent.ShiftDate(1)) }) {
                Icon(Icons.Outlined.ChevronRight, stringResource(R.string.rs_next_date))
            }
        }
    }
}

@Composable
internal fun FloorFilterStrip(
    floors: List<String>,
    selectedFloor: String?,
    onSelectFloor: (String?) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selectedFloor == null,
            onClick = { onSelectFloor(null) },
            shape = TechnicalShapes.Control,
            label = { Text(stringResource(R.string.rs_floor_all), maxLines = 1) }
        )
        floors.forEach { floor ->
            FilterChip(
                selected = selectedFloor == floor,
                onClick = { onSelectFloor(if (selectedFloor == floor) null else floor) },
                shape = TechnicalShapes.Control,
                label = { Text(stringResource(R.string.rs_floor_chip, floor), maxLines = 1) }
            )
        }
    }
}

@Composable
internal fun SessionAndTypeFilterRow(
    view: RoomScheduleView,
    selectedSession: RoomPeriodSession?,
    selectedType: RoomEventType?,
    occupiedOnly: Boolean,
    onSelectSession: (RoomPeriodSession?) -> Unit,
    onSelectType: (RoomEventType?) -> Unit,
    onToggleOccupied: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (view != RoomScheduleView.ROOM) {
            FilterChip(
                selected = occupiedOnly,
                onClick = { onToggleOccupied(!occupiedOnly) },
                shape = TechnicalShapes.Control,
                label = { Text(stringResource(R.string.rs_filter_busy), maxLines = 1) }
            )
        }
        RoomPeriodSession.entries.forEach { session ->
            FilterChip(
                selected = selectedSession == session,
                onClick = { onSelectSession(if (selectedSession == session) null else session) },
                shape = TechnicalShapes.Control,
                label = { Text(sessionLabel(session), maxLines = 1) }
            )
        }
        FilterChip(
            selected = selectedType == null,
            onClick = { onSelectType(null) },
            shape = TechnicalShapes.Control,
            label = { Text(stringResource(R.string.rs_type_all), maxLines = 1) }
        )
        RoomEventType.entries.forEach { eventType ->
            FilterChip(
                selected = selectedType == eventType,
                onClick = { onSelectType(if (selectedType == eventType) null else eventType) },
                shape = TechnicalShapes.Control,
                label = { Text(eventTypeLabel(eventType), maxLines = 1) }
            )
        }
    }
}

@Composable
internal fun OccupancySummaryCard(filtered: FilteredRoomSchedule) {
    val totalEvents = filtered.activeBookingCount + filtered.canceledBookingCount
    val roomCount = filtered.entries.size
    val occupiedCount = filtered.occupiedRoomCount
    val ratio = if (roomCount > 0) occupiedCount.toFloat() / roomCount.toFloat() else 0f
    val summaryText = if (filtered.canceledBookingCount > 0) {
        stringResource(R.string.rs_summary_canceled, roomCount, totalEvents, filtered.canceledBookingCount)
    } else {
        stringResource(R.string.rs_summary, roomCount, totalEvents)
    }
    Panel(Modifier.fillMaxWidth(), spacing = 8.dp) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(summaryText, style = MaterialTheme.typography.labelLarge)
            }
            Text(
                stringResource(R.string.rs_summary_occupancy, occupiedCount, roomCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(TechnicalShapes.Field)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(ratio.coerceIn(0f, 1f))
                    .height(6.dp)
                    .background(readableAccent(WorkspaceColors.Ocean))
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDotLabel(readableAccent(WorkspaceColors.Ocean), stringResource(R.string.rs_legend_reported))
            LegendDotLabel(readableAccent(WorkspaceColors.Rose), stringResource(R.string.rs_legend_canceled))
            LegendDotLabel(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), stringResource(R.string.rs_legend_blank))
        }
    }
}
