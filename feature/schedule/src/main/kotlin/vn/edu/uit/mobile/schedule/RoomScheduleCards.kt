package vn.edu.uit.mobile.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import vn.edu.uit.mobile.designsystem.CampusMono
import vn.edu.uit.mobile.designsystem.EmptyState
import vn.edu.uit.mobile.designsystem.Panel
import vn.edu.uit.mobile.designsystem.StatusPill
import vn.edu.uit.mobile.designsystem.TechnicalShapes
import vn.edu.uit.mobile.designsystem.WorkspaceColors
import vn.edu.uit.mobile.designsystem.friendlyDate
import vn.edu.uit.mobile.designsystem.readableAccent
import vn.edu.uit.mobile.domain.FilteredRoomSchedule
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.domain.RoomTypeCategory
import vn.edu.uit.mobile.domain.RoomWeekday
import vn.edu.uit.mobile.domain.RoomWithBookings
import vn.edu.uit.mobile.feature.schedule.R

internal fun LazyListScope.roomAgendaSection(
    state: RoomScheduleUiState,
    snapshot: RoomScheduleSnapshot,
    filtered: FilteredRoomSchedule,
    orderedPeriods: List<RoomPeriod>,
    periodsByCode: Map<String, RoomPeriod>,
    currentPeriodCode: String?,
    onIntent: (RoomScheduleIntent) -> Unit,
    onInspectBooking: (BookingInspection) -> Unit
) {
    item {
        OccupancySummaryCard(filtered = filtered)
    }
    if (filtered.entries.isEmpty()) {
        item {
            EmptyState(
                title = stringResource(R.string.rs_empty_title),
                detail = stringResource(R.string.rs_empty_body),
                action = stringResource(R.string.rs_empty_reset),
                onAction = { onIntent(RoomScheduleIntent.ResetFilters) }
            )
        }
    } else {
        items(filtered.entries, key = { "room:${it.room.id}" }) { entry ->
            RoomAgendaPanel(
                entry = entry,
                view = state.query.view,
                showBuildingBadge = state.query.building == RoomBuilding.PH,
                orderedPeriods = orderedPeriods,
                periodsByCode = periodsByCode,
                weekdays = snapshot.weekdays,
                currentPeriodCode = currentPeriodCode,
                referenceDate = state.referenceDate,
                onOpenBooking = { booking ->
                    onInspectBooking(BookingInspection(booking, entry.room))
                },
                onOpenRoomCalendar = {
                    onIntent(
                        RoomScheduleIntent.OpenRoomCalendar(
                            roomId = entry.room.id,
                            building = state.query.building,
                            date = state.query.date
                        )
                    )
                }
            )
        }
    }
}

@Composable
internal fun RoomAgendaPanel(
    entry: RoomWithBookings,
    view: RoomScheduleView,
    showBuildingBadge: Boolean,
    orderedPeriods: List<RoomPeriod>,
    periodsByCode: Map<String, RoomPeriod>,
    weekdays: List<RoomWeekday>,
    currentPeriodCode: String?,
    referenceDate: LocalDate,
    onOpenBooking: (RoomBooking) -> Unit,
    onOpenRoomCalendar: () -> Unit
) {
    val room = entry.room
    val category = RoomTypeCategory.fromCode(room.roomTypeCode)
    val roomColor = roomCategoryColor(category)
    val physicalBuilding = RoomBuilding.physicalFromRoom(room)
    Panel(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .clip(TechnicalShapes.Control)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            room.code,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = CampusMono, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    StatusPill(roomCategoryLabel(category), roomColor)
                    if (showBuildingBadge && room.placeName.isNotBlank()) {
                        StatusPill(buildingLabel(physicalBuilding), MaterialTheme.colorScheme.secondary)
                    }
                }
                val metaParts = buildList {
                    if (room.name != room.code && room.name.isNotBlank()) add(room.name)
                    if (room.floor.isNotBlank()) add(stringResource(R.string.rs_room_floor, room.floor))
                    if (room.capacity > 0) add(stringResource(R.string.rs_room_seats, room.capacity))
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onOpenRoomCalendar) {
                Icon(Icons.Outlined.CalendarMonth, stringResource(R.string.rs_open_room_calendar))
            }
        }
        if (view == RoomScheduleView.DAY && orderedPeriods.isNotEmpty()) {
            DayOccupancyStrip(
                periods = orderedPeriods,
                bookings = entry.bookings,
                currentPeriodCode = currentPeriodCode
            )
        } else if (view == RoomScheduleView.WEEK && weekdays.isNotEmpty()) {
            WeekOccupancyStrip(
                weekdays = weekdays,
                bookings = entry.bookings
            )
        }
        if (entry.bookings.isEmpty()) {
            Text(
                stringResource(R.string.rs_no_reported_events),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            entry.bookings.forEachIndexed { index, booking ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
                }
                BookingRow(
                    booking = booking,
                    showDate = view == RoomScheduleView.WEEK,
                    currentPeriodCode = if (booking.date == referenceDate) currentPeriodCode else null,
                    periodsByCode = periodsByCode,
                    onClick = { onOpenBooking(booking) }
                )
            }
        }
    }
}

@Composable
internal fun DayOccupancyStrip(
    periods: List<RoomPeriod>,
    bookings: List<RoomBooking>,
    currentPeriodCode: String?
) {
    val slots = remember(periods, bookings, currentPeriodCode) {
        RoomScheduleEngine.buildDaySlots(periods, bookings, currentPeriodCode)
    }
    val groups = remember(slots) {
        RoomPeriodSession.entries.mapNotNull { session ->
            val items = slots.filter { it.period.session == session }
            if (items.isEmpty()) null else session to items
        }
    }
    if (groups.isEmpty()) return

    val emptyBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val currentRing = MaterialTheme.colorScheme.onSurface

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            groups.forEach { (session, items) ->
                val weight = if (session == RoomPeriodSession.NOON) 1.75f else items.size.toFloat()
                Row(
                    Modifier.weight(weight),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items.forEach { slot ->
                        val booking = slot.booking
                        val fillColor = when {
                            booking == null -> Color.Transparent
                            slot.isCanceledOnly -> readableAccent(WorkspaceColors.Rose).copy(alpha = 0.35f)
                            else -> readableAccent(eventTypeColor(booking.type, isLeave = false))
                        }
                        val strokeColor = when {
                            slot.isCurrent -> currentRing
                            slot.isCanceledOnly -> readableAccent(WorkspaceColors.Rose)
                            booking == null -> emptyBorder
                            else -> fillColor
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(10.dp)
                                .clip(TechnicalShapes.Field)
                                .background(fillColor)
                                .border(if (slot.isCurrent) 1.5.dp else 1.dp, strokeColor, TechnicalShapes.Field)
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            groups.forEach { (session, items) ->
                val weight = if (session == RoomPeriodSession.NOON) 1.75f else items.size.toFloat()
                Text(
                    sessionShortLabel(session),
                    Modifier.weight(weight),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun WeekOccupancyStrip(
    weekdays: List<RoomWeekday>,
    bookings: List<RoomBooking>
) {
    val cells = remember(weekdays, bookings) {
        RoomScheduleEngine.buildWeekStrip(weekdays, bookings).take(7)
    }
    if (cells.isEmpty()) return
    val dayNames = stringArrayResource(R.array.month_weekdays)

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        cells.forEach { cell ->
            val labelIdx = (cell.weekday.date.dayOfWeek.isoDayNumber - 1).coerceIn(0, dayNames.lastIndex)
            val hasActivity = cell.activeCount > 0 || cell.canceledCount > 0
            val accent = cell.dominantType?.let {
                readableAccent(eventTypeColor(it, isLeave = cell.activeCount == 0 && cell.canceledCount > 0))
            } ?: MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            Column(
                Modifier
                    .weight(1f)
                    .clip(TechnicalShapes.Field)
                    .background(if (hasActivity) accent.copy(alpha = 0.14f) else Color.Transparent)
                    .border(
                        1.dp,
                        if (hasActivity) accent.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        TechnicalShapes.Field
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    dayNames[labelIdx],
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasActivity) accent else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${cell.activeCount + cell.canceledCount}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = CampusMono),
                    color = if (hasActivity) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun BookingRow(
    booking: RoomBooking,
    showDate: Boolean,
    currentPeriodCode: String?,
    periodsByCode: Map<String, RoomPeriod>,
    onClick: () -> Unit
) {
    val summary = RoomScheduleEngine.summarizePeriods(booking, periodsByCode)
    val accent = readableAccent(eventTypeColor(booking.type, booking.isLeave))
    val isLive = RoomScheduleEngine.isBookingLive(booking, currentPeriodCode)
    val slotWidth = 72.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.width(slotWidth), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    formatPeriodCodeOnly(summary.numericText, summary.includesNoon),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = CampusMono),
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
                if (summary.startTime.isNotBlank()) {
                    Text(
                        summary.startTime,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = CampusMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (summary.endTime.isNotBlank() && summary.endTime != summary.startTime) {
                    Text(
                        summary.endTime,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = CampusMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val headerText = if (showDate) {
                        "${friendlyDate(booking.date)} · ${eventTypeLabel(booking.type)}"
                    } else {
                        eventTypeLabel(booking.type)
                    }
                    Text(
                        headerText,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                    if (booking.isLeave) {
                        StatusPill(stringResource(R.string.rs_canceled), WorkspaceColors.Rose, true)
                    } else if (isLive) {
                        StatusPill(stringResource(R.string.rs_live_now), WorkspaceColors.Teal, true)
                    }
                }
                Text(
                    booking.title.ifBlank { eventTypeLabel(booking.type) },
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (booking.isLeave) TextDecoration.LineThrough else null
                )
                val details = listOf(booking.unitName, booking.lecturerName)
                    .filter(String::isNotBlank)
                    .joinToString(" · ")
                if (details.isNotBlank()) {
                    Text(
                        details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
