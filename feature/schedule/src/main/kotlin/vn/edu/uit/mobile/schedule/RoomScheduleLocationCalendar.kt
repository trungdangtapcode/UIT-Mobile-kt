package vn.edu.uit.mobile.schedule

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import vn.edu.uit.mobile.designsystem.EmptyState
import vn.edu.uit.mobile.designsystem.Panel
import vn.edu.uit.mobile.designsystem.SectionHeading
import vn.edu.uit.mobile.designsystem.StatusPill
import vn.edu.uit.mobile.designsystem.TechnicalShapes
import vn.edu.uit.mobile.designsystem.WorkspaceColors
import vn.edu.uit.mobile.designsystem.friendlyDate
import vn.edu.uit.mobile.designsystem.readableAccent
import vn.edu.uit.mobile.domain.FilteredRoomSchedule
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomInfo
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomTypeCategory
import vn.edu.uit.mobile.feature.schedule.R

internal fun LazyListScope.roomMonthSection(
    state: RoomScheduleUiState,
    snapshot: RoomScheduleSnapshot,
    filtered: FilteredRoomSchedule,
    orderedPeriods: List<RoomPeriod>,
    periodsByCode: Map<String, RoomPeriod>,
    roomsById: Map<Int, RoomInfo>,
    currentPeriodCode: String?,
    onIntent: (RoomScheduleIntent) -> Unit,
    onInspectBooking: (BookingInspection) -> Unit
) {
    if (filtered.buildingRooms.isEmpty()) {
        item {
            EmptyState(
                title = stringResource(R.string.rs_empty_title),
                detail = stringResource(R.string.rs_empty_body),
                action = stringResource(R.string.rs_empty_reset),
                onAction = { onIntent(RoomScheduleIntent.ResetFilters) }
            )
        }
        return
    }
    val selectedRoom = filtered.selectedRoom
    item {
        RoomPickerStrip(
            rooms = filtered.buildingRooms,
            selectedRoomId = selectedRoom?.id,
            onSelectRoom = { onIntent(RoomScheduleIntent.SelectRoom(it)) }
        )
    }
    if (selectedRoom == null) return

    item {
        RoomLocationElevationCard(
            room = selectedRoom,
            availableFloors = filtered.availableFloors.ifEmpty {
                listOfNotNull(selectedRoom.floor.takeIf { it.isNotBlank() })
            }
        )
    }
    val roomBookings = filtered.matchedBookings.filter { it.roomId == selectedRoom.id }
    item {
        RoomMonthCalendar(
            monthAnchor = LocalDate(snapshot.dateFrom.year, snapshot.dateFrom.monthNumber, 1),
            bookings = roomBookings,
            selectedDate = state.selectedRoomDate,
            referenceDate = state.referenceDate,
            onDateSelected = { onIntent(RoomScheduleIntent.FocusMonthDate(it)) }
        )
    }
    val selectedDayBookings = roomBookings.filter { it.date == state.selectedRoomDate }
    item {
        SectionHeading(
            title = stringResource(R.string.rs_month_selected_day, friendlyDate(state.selectedRoomDate))
        )
    }
    if (selectedDayBookings.isNotEmpty() && orderedPeriods.isNotEmpty()) {
        item {
            Panel(Modifier.fillMaxWidth(), spacing = 8.dp) {
                DayOccupancyStrip(
                    periods = orderedPeriods,
                    bookings = selectedDayBookings,
                    currentPeriodCode = if (state.selectedRoomDate == state.referenceDate) currentPeriodCode else null
                )
            }
        }
    }
    if (selectedDayBookings.isEmpty()) {
        item {
            Text(
                stringResource(R.string.rs_no_reported_events),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        items(selectedDayBookings, key = { "sel:${it.id}" }) { booking ->
            Panel(Modifier.fillMaxWidth()) {
                BookingRow(
                    booking = booking,
                    showDate = false,
                    currentPeriodCode = if (booking.date == state.referenceDate) currentPeriodCode else null,
                    periodsByCode = periodsByCode,
                    onClick = { onInspectBooking(BookingInspection(booking, selectedRoom)) }
                )
            }
        }
    }
    if (roomBookings.isNotEmpty()) {
        item {
            SectionHeading(
                title = stringResource(R.string.rs_month_all_events, roomBookings.size)
            )
        }
        items(roomBookings, key = { "month:${it.id}" }) { booking ->
            Panel(Modifier.fillMaxWidth()) {
                BookingRow(
                    booking = booking,
                    showDate = true,
                    currentPeriodCode = if (booking.date == state.referenceDate) currentPeriodCode else null,
                    periodsByCode = periodsByCode,
                    onClick = {
                        onInspectBooking(
                            BookingInspection(booking, roomsById[booking.roomId] ?: selectedRoom)
                        )
                    }
                )
            }
        }
    }
}

@Composable
internal fun RoomPickerStrip(
    rooms: List<RoomInfo>,
    selectedRoomId: Int?,
    onSelectRoom: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.rs_pick_room),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rooms, key = { it.id }) { room ->
                FilterChip(
                    selected = room.id == selectedRoomId,
                    onClick = { onSelectRoom(room.id) },
                    shape = TechnicalShapes.Control,
                    label = { Text(room.code, maxLines = 1) }
                )
            }
        }
    }
}

@Composable
internal fun RoomLocationElevationCard(
    room: RoomInfo,
    availableFloors: List<String>
) {
    val category = RoomTypeCategory.fromCode(room.roomTypeCode)
    val categoryColor = readableAccent(roomCategoryColor(category))
    val physicalBuilding = RoomBuilding.physicalFromRoom(room)
    val displayFloors = remember(availableFloors, room.floor) {
        val cleaned = availableFloors.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) listOf(room.floor.ifBlank { "1" }) else cleaned
    }
    val highlightColor = MaterialTheme.colorScheme.primary
    val inactiveFloorColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val highlightFill = highlightColor.copy(alpha = 0.25f)

    Panel(Modifier.fillMaxWidth(), spacing = 10.dp) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(width = 58.dp, height = 72.dp)) {
                val levels = displayFloors.take(8)
                val count = levels.size.coerceAtLeast(1)
                val gap = 3.dp.toPx()
                val slotHeight = ((size.height - gap * (count - 1)) / count).coerceAtLeast(5f)
                val barLeft = 6.dp.toPx()
                val barWidth = size.width - barLeft - 6.dp.toPx()
                // Draw from top floor down so floor 1 stays at ground level.
                val topToBottom = levels.reversed()
                topToBottom.forEachIndexed { idx, floorLabel ->
                    val y = idx * (slotHeight + gap)
                    val isTarget = floorLabel == room.floor || (count == 1)
                    if (isTarget) {
                        drawRoundRect(
                            color = highlightFill,
                            topLeft = Offset(barLeft, y),
                            size = Size(barWidth, slotHeight),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawRoundRect(
                            color = highlightColor,
                            topLeft = Offset(barLeft, y),
                            size = Size(barWidth, slotHeight),
                            cornerRadius = CornerRadius(4f, 4f),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = highlightColor,
                            radius = 3.5.dp.toPx(),
                            center = Offset(barLeft + 8.dp.toPx(), y + slotHeight / 2f)
                        )
                    } else {
                        drawRoundRect(
                            color = inactiveFloorColor,
                            topLeft = Offset(barLeft + 4.dp.toPx(), y),
                            size = Size(barWidth - 8.dp.toPx(), slotHeight),
                            cornerRadius = CornerRadius(3f, 3f),
                            style = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                            )
                        )
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.rs_location_section), style = MaterialTheme.typography.titleSmall)
                    StatusPill(roomCategoryLabel(category), categoryColor)
                }
                val floorDisplay = room.floor.ifBlank { "1" }
                val placeDisplay = room.placeName.ifBlank { buildingLabel(physicalBuilding) }
                Text(
                    stringResource(
                        R.string.rs_location_wing_note,
                        floorDisplay,
                        placeDisplay,
                        room.name
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                val decoded = RoomScheduleEngine.lookupHint(room.code)
                if (room.floor.isNotBlank()) {
                    Text(
                        stringResource(
                            R.string.rs_location_decode_note,
                            room.code,
                            buildingLabel(decoded.building),
                            room.floor
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (room.capacity > 0) {
                    Text(
                        "${stringResource(R.string.rs_location_capacity)}: ${stringResource(R.string.rs_room_seats, room.capacity)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun RoomMonthCalendar(
    monthAnchor: LocalDate,
    bookings: List<RoomBooking>,
    selectedDate: LocalDate,
    referenceDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit
) {
    val firstOfMonth = LocalDate(monthAnchor.year, monthAnchor.monthNumber, 1)
    val offset = firstOfMonth.dayOfWeek.isoDayNumber - 1
    val days = firstOfMonth.plus(1, DateTimeUnit.MONTH).toEpochDays() - firstOfMonth.toEpochDays()
    val byDate = remember(bookings) { bookings.groupBy { it.date } }

    Panel {
        Row(Modifier.fillMaxWidth()) {
            stringArrayResource(R.array.month_weekdays).forEach { label ->
                Text(
                    label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        repeat((offset + days + 6) / 7) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { column ->
                    val index = row * 7 + column - offset
                    if (index !in 0 until days) {
                        Spacer(
                            Modifier
                                .weight(1f)
                                .height(54.dp)
                        )
                    } else {
                        val date = firstOfMonth.plus(index, DateTimeUnit.DAY)
                        val events = byDate[date].orEmpty()
                        val dayDescription = stringResource(R.string.rs_month_day_events, date.toString(), events.size)
                        val isToday = date == referenceDate
                        Column(
                            Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(TechnicalShapes.Field)
                                .background(
                                    if (date == selectedDate) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .border(
                                    width = if (isToday && date != selectedDate) 1.dp else 0.dp,
                                    color = if (isToday && date != selectedDate) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = TechnicalShapes.Field
                                )
                                .clickable { onDateSelected(date) }
                                .semantics { contentDescription = dayDescription },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                "${date.dayOfMonth}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isToday) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Row(
                                Modifier
                                    .height(10.dp)
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                events.take(3).forEach { event ->
                                    Box(
                                        Modifier
                                            .size(5.dp)
                                            .background(eventTypeColor(event.type, event.isLeave), CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDotLabel(WorkspaceColors.Ocean, stringResource(R.string.rs_type_timetable))
            LegendDotLabel(WorkspaceColors.Teal, stringResource(R.string.rs_type_makeup))
            LegendDotLabel(WorkspaceColors.Amber, stringResource(R.string.rs_type_exam))
            LegendDotLabel(WorkspaceColors.Rose, stringResource(R.string.rs_canceled))
        }
    }
}
