package vn.edu.uit.mobile.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Domain
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import vn.edu.uit.mobile.designsystem.IconTile
import vn.edu.uit.mobile.designsystem.Panel
import vn.edu.uit.mobile.designsystem.StatusPill
import vn.edu.uit.mobile.designsystem.TechnicalShapes
import vn.edu.uit.mobile.designsystem.WorkspaceColors
import vn.edu.uit.mobile.designsystem.friendlyDate
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomInfo
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.domain.RoomTypeCategory
import vn.edu.uit.mobile.feature.schedule.R

internal data class BookingInspection(
    val booking: RoomBooking,
    val room: RoomInfo?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoomBookingDetailSheet(
    inspection: BookingInspection,
    currentView: RoomScheduleView,
    selectedBuilding: RoomBuilding,
    orderedPeriods: List<RoomPeriod>,
    periodsByCode: Map<String, RoomPeriod>,
    buildingFloors: List<String>,
    currentPeriodCode: String?,
    referenceDate: LocalDate,
    onDismiss: () -> Unit,
    onOpenRoomCalendar: (RoomScheduleIntent.OpenRoomCalendar) -> Unit
) {
    val booking = inspection.booking
    val room = inspection.room
    val summary = RoomScheduleEngine.summarizePeriods(booking, periodsByCode)
    val typeColor = eventTypeColor(booking.type, booking.isLeave)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(eventTypeLabel(booking.type), typeColor, true)
                if (booking.isLeave) {
                    StatusPill(stringResource(R.string.rs_canceled), WorkspaceColors.Rose, true)
                } else if (RoomScheduleEngine.isBookingLive(booking, currentPeriodCode) && booking.date == referenceDate) {
                    StatusPill(stringResource(R.string.rs_live_now), WorkspaceColors.Teal, true)
                }
            }
            Text(
                booking.title.ifBlank { eventTypeLabel(booking.type) },
                style = MaterialTheme.typography.headlineSmall,
                textDecoration = if (booking.isLeave) TextDecoration.LineThrough else null
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconTile(Icons.Outlined.Schedule, typeColor)
                Column {
                    Text(friendlyDate(booking.date), style = MaterialTheme.typography.titleSmall)
                    Text(
                        formatPeriodLine(summary.numericText, summary.includesNoon, summary.timeRange),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (orderedPeriods.isNotEmpty()) {
                Panel(Modifier.fillMaxWidth(), spacing = 6.dp) {
                    DayOccupancyStrip(
                        periods = orderedPeriods,
                        bookings = listOf(booking),
                        currentPeriodCode = if (booking.date == referenceDate) currentPeriodCode else null
                    )
                }
            }
            if (room != null) {
                RoomLocationElevationCard(
                    room = room,
                    availableFloors = buildingFloors.ifEmpty {
                        listOfNotNull(room.floor.takeIf { it.isNotBlank() })
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (room != null) {
                val roomDesc = if (room.capacity > 0 && room.floor.isNotBlank()) {
                    "${room.code} (${stringResource(R.string.rs_room_meta, room.floor, room.capacity)})"
                } else {
                    room.code
                }
                SheetDetailLine(Icons.Outlined.LocationOn, stringResource(R.string.rs_detail_room), roomDesc)
                if (room.placeName.isNotBlank()) {
                    SheetDetailLine(Icons.Outlined.Apartment, stringResource(R.string.rs_detail_place), room.placeName)
                }
            }
            SheetDetailLine(
                Icons.AutoMirrored.Outlined.EventNote,
                stringResource(R.string.rs_detail_status),
                stringResource(if (booking.isLeave) R.string.rs_canceled else R.string.rs_reported_status)
            )
            if (booking.unitName.isNotBlank()) {
                SheetDetailLine(Icons.Outlined.Class, stringResource(R.string.rs_detail_unit), booking.unitName)
            }
            if (booking.lecturerName.isNotBlank()) {
                SheetDetailLine(
                    Icons.Outlined.PersonOutline,
                    stringResource(R.string.rs_detail_lecturer),
                    booking.lecturerName
                )
            }
            if (booking.quantity > 0) {
                SheetDetailLine(
                    Icons.Outlined.Groups,
                    stringResource(R.string.rs_detail_quantity),
                    stringResource(R.string.rs_quantity_value, booking.quantity)
                )
            }
            if (room != null && currentView != RoomScheduleView.ROOM) {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenRoomCalendar(
                            RoomScheduleIntent.OpenRoomCalendar(
                                roomId = room.id,
                                building = selectedBuilding,
                                date = booking.date
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = TechnicalShapes.Control
                ) {
                    Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rs_open_room_calendar))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun SheetDetailLine(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, Modifier.width(80.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun LegendDotLabel(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun dateHeaderLabel(state: RoomScheduleUiState, snapshot: RoomScheduleSnapshot?): String = when (state.query.view) {
    RoomScheduleView.DAY -> friendlyDate(state.query.date)
    RoomScheduleView.WEEK -> {
        if (snapshot != null && snapshot.query.view == RoomScheduleView.WEEK) {
            stringResource(R.string.rs_date_range, friendlyDate(snapshot.dateFrom), friendlyDate(snapshot.dateTo))
        } else {
            friendlyDate(state.query.date)
        }
    }
    RoomScheduleView.ROOM -> {
        val month = state.query.date.monthNumber.toString().padStart(2, '0')
        "${state.query.date.year}-$month"
    }
}

@Composable
internal fun formatPeriodCodeOnly(numericText: String, includesNoon: Boolean): String = when {
    numericText.isNotBlank() && includesNoon -> stringResource(R.string.rs_period_noon_combo, numericText)
    numericText.isNotBlank() -> stringResource(R.string.rs_period_prefix, numericText)
    includesNoon -> stringResource(R.string.rs_period_noon)
    else -> stringResource(R.string.rs_period_unknown)
}

@Composable
internal fun formatPeriodLine(numericText: String, includesNoon: Boolean, timeRange: String): String {
    val base = formatPeriodCodeOnly(numericText, includesNoon)
    return if (timeRange.isNotBlank()) "$base · $timeRange" else base
}

@Composable
internal fun viewLabel(view: RoomScheduleView): String = stringResource(
    when (view) {
        RoomScheduleView.DAY -> R.string.rs_mode_day
        RoomScheduleView.WEEK -> R.string.rs_mode_week
        RoomScheduleView.ROOM -> R.string.rs_mode_room
    }
)

internal fun buildingShortCode(building: RoomBuilding): String = when (building) {
    RoomBuilding.A -> "A"
    RoomBuilding.B -> "B"
    RoomBuilding.C -> "C"
    RoomBuilding.E -> "E"
    RoomBuilding.SAN_TAP -> "SAN"
    RoomBuilding.PH -> "PH"
}

internal fun buildingIcon(building: RoomBuilding): ImageVector = when (building) {
    RoomBuilding.A -> Icons.Outlined.Business
    RoomBuilding.B -> Icons.Outlined.Domain
    RoomBuilding.C -> Icons.Outlined.Computer
    RoomBuilding.E -> Icons.Outlined.Apartment
    RoomBuilding.SAN_TAP -> Icons.Outlined.FitnessCenter
    RoomBuilding.PH -> Icons.Outlined.Groups
}

internal fun buildingColor(building: RoomBuilding): Color = when (building) {
    RoomBuilding.A -> WorkspaceColors.Sky
    RoomBuilding.B -> WorkspaceColors.Ocean
    RoomBuilding.C -> WorkspaceColors.Teal
    RoomBuilding.E -> WorkspaceColors.Amber
    RoomBuilding.SAN_TAP -> WorkspaceColors.Teal
    RoomBuilding.PH -> WorkspaceColors.Sky
}

@Composable
internal fun buildingLabel(building: RoomBuilding): String = stringResource(
    when (building) {
        RoomBuilding.A -> R.string.rs_building_a
        RoomBuilding.B -> R.string.rs_building_b
        RoomBuilding.C -> R.string.rs_building_c
        RoomBuilding.E -> R.string.rs_building_e
        RoomBuilding.SAN_TAP -> R.string.rs_building_sports
        RoomBuilding.PH -> R.string.rs_building_meeting
    }
)

@Composable
internal fun buildingRoleLabel(building: RoomBuilding): String = stringResource(
    when (building) {
        RoomBuilding.A -> R.string.rs_building_a_role
        RoomBuilding.B -> R.string.rs_building_b_role
        RoomBuilding.C -> R.string.rs_building_c_role
        RoomBuilding.E -> R.string.rs_building_e_role
        RoomBuilding.SAN_TAP -> R.string.rs_building_sports_role
        RoomBuilding.PH -> R.string.rs_building_meeting_role
    }
)

@Composable
internal fun sessionLabel(session: RoomPeriodSession): String = stringResource(
    when (session) {
        RoomPeriodSession.MORNING -> R.string.rs_session_morning
        RoomPeriodSession.NOON -> R.string.rs_session_noon
        RoomPeriodSession.AFTERNOON -> R.string.rs_session_afternoon
        RoomPeriodSession.EVENING -> R.string.rs_session_evening
    }
)

@Composable
internal fun sessionShortLabel(session: RoomPeriodSession): String = stringResource(
    when (session) {
        RoomPeriodSession.MORNING -> R.string.rs_session_short_morning
        RoomPeriodSession.NOON -> R.string.rs_session_short_noon
        RoomPeriodSession.AFTERNOON -> R.string.rs_session_short_afternoon
        RoomPeriodSession.EVENING -> R.string.rs_session_short_evening
    }
)

@Composable
internal fun roomCategoryLabel(category: RoomTypeCategory): String = stringResource(
    when (category) {
        RoomTypeCategory.LECTURE -> R.string.rs_room_type_lt
        RoomTypeCategory.LAB -> R.string.rs_room_type_th
        RoomTypeCategory.MEETING -> R.string.rs_room_type_ph
        RoomTypeCategory.AUDITORIUM -> R.string.rs_room_type_ht
        RoomTypeCategory.SPORTS -> R.string.rs_room_type_san
        RoomTypeCategory.OTHER -> R.string.rs_room_type_other
    }
)

internal fun roomCategoryColor(category: RoomTypeCategory): Color = when (category) {
    RoomTypeCategory.LECTURE -> WorkspaceColors.Ocean
    RoomTypeCategory.LAB -> WorkspaceColors.Teal
    RoomTypeCategory.MEETING -> WorkspaceColors.Sky
    RoomTypeCategory.AUDITORIUM -> WorkspaceColors.Amber
    RoomTypeCategory.SPORTS -> WorkspaceColors.Teal
    RoomTypeCategory.OTHER -> WorkspaceColors.Ocean
}

@Composable
internal fun eventTypeLabel(type: RoomEventType): String = stringResource(
    when (type) {
        RoomEventType.TIMETABLE -> R.string.rs_type_timetable
        RoomEventType.EXAM -> R.string.rs_type_exam
        RoomEventType.MAKEUP -> R.string.rs_type_makeup
        RoomEventType.MEETING -> R.string.rs_type_meeting
        RoomEventType.OTHER -> R.string.rs_type_other
    }
)

internal fun eventTypeColor(type: RoomEventType, isLeave: Boolean): Color = when {
    isLeave -> WorkspaceColors.Rose
    type == RoomEventType.TIMETABLE -> WorkspaceColors.Ocean
    type == RoomEventType.EXAM -> WorkspaceColors.Amber
    type == RoomEventType.MAKEUP -> WorkspaceColors.Teal
    type == RoomEventType.MEETING -> WorkspaceColors.Sky
    else -> WorkspaceColors.Ocean
}
