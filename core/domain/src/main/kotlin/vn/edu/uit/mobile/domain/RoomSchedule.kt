package vn.edu.uit.mobile.domain

import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import vn.edu.uit.mobile.common.AppError
import vn.edu.uit.mobile.common.today

enum class RoomScheduleView(val wireValue: String) {
    DAY("day"),
    WEEK("week"),
    ROOM("room");

    companion object {
        fun fromWire(raw: String): RoomScheduleView = when (raw.trim().lowercase()) {
            "day", "compact" -> DAY
            "room" -> ROOM
            else -> WEEK
        }
    }
}

enum class RoomBuilding(val code: String, val placeToken: String, val isRoomTypeFilter: Boolean = false) {
    A("A", "Nhà A"),
    B("B", "Nhà B"),
    C("C", "Nhà C"),
    E("E", "Nhà E"),
    SAN_TAP("SAN_TAP", "Sân tập"),
    PH("PH", "Phòng họp", isRoomTypeFilter = true);

    companion object {
        fun fromCode(raw: String): RoomBuilding = entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) } ?: A

        fun fromRoom(room: RoomInfo): RoomBuilding? = when {
            room.roomTypeCode.equals("PH", ignoreCase = true) -> PH
            room.placeName.contains("Nhà A", ignoreCase = true) -> A
            room.placeName.contains("Nhà B", ignoreCase = true) -> B
            room.placeName.contains("Nhà C", ignoreCase = true) -> C
            room.placeName.contains("Nhà E", ignoreCase = true) -> E
            room.placeName.contains("Sân tập", ignoreCase = true) -> SAN_TAP
            else -> null
        }

        fun physicalFromRoom(room: RoomInfo): RoomBuilding = when {
            room.placeName.contains("Nhà A", ignoreCase = true) -> A
            room.placeName.contains("Nhà B", ignoreCase = true) -> B
            room.placeName.contains("Nhà C", ignoreCase = true) -> C
            room.placeName.contains("Nhà E", ignoreCase = true) -> E
            room.placeName.contains("Sân tập", ignoreCase = true) -> SAN_TAP
            room.code.startsWith("A", ignoreCase = true) -> A
            room.code.startsWith("B", ignoreCase = true) -> B
            room.code.startsWith("C", ignoreCase = true) -> C
            room.code.startsWith("E", ignoreCase = true) -> E
            else -> SAN_TAP
        }
    }
}

enum class RoomTypeCategory {
    LECTURE,
    LAB,
    MEETING,
    AUDITORIUM,
    SPORTS,
    OTHER;

    companion object {
        fun fromCode(raw: String): RoomTypeCategory = when (raw.trim().uppercase()) {
            "LT" -> LECTURE
            "TH", "PM" -> LAB
            "PH" -> MEETING
            "HT" -> AUDITORIUM
            "SAN" -> SPORTS
            else -> OTHER
        }
    }
}

enum class RoomEventType(val wireValue: String) {
    TIMETABLE("timetable"),
    EXAM("exam"),
    MAKEUP("makeup"),
    MEETING("meeting"),
    OTHER("other");

    companion object {
        fun fromWire(raw: String): RoomEventType = when (raw.trim().lowercase()) {
            "timetable" -> TIMETABLE
            "exam" -> EXAM
            "makeup" -> MAKEUP
            "meeting" -> MEETING
            "optional", "other", "" -> OTHER
            else -> OTHER
        }
    }
}

enum class RoomPeriodSession {
    MORNING,
    NOON,
    AFTERNOON,
    EVENING;

    companion object {
        fun fromPeriod(code: String, order: Double, rawSession: String): RoomPeriodSession = when {
            code.equals("noon", ignoreCase = true) ||
                rawSession.equals("noon", ignoreCase = true) ||
                (order > 5.0 && order < 6.0) -> NOON
            rawSession.equals("morning", ignoreCase = true) || order <= 5.0 -> MORNING
            rawSession.equals("afternoon", ignoreCase = true) || order <= 10.0 -> AFTERNOON
            else -> EVENING
        }
    }
}

data class RoomScheduleQuery(
    val view: RoomScheduleView = RoomScheduleView.DAY,
    val building: RoomBuilding = RoomBuilding.A,
    val date: LocalDate = today(),
    val roomId: Int? = null
) {
    val cacheKey: String
        get() = when (view) {
            RoomScheduleView.WEEK -> {
                val weekMonday = date.plus(-(date.dayOfWeek.isoDayNumber - 1), DateTimeUnit.DAY)
                "${view.wireValue}:${building.code}:$weekMonday"
            }
            RoomScheduleView.ROOM -> {
                val month = date.monthNumber.toString().padStart(2, '0')
                "${view.wireValue}:${building.code}:${date.year}-$month:${roomId ?: 0}"
            }
            RoomScheduleView.DAY -> "${view.wireValue}:${building.code}:$date"
        }
}

data class RoomInfo(
    val id: Int,
    val code: String,
    val name: String,
    val capacity: Int = 0,
    val floor: String = "",
    val roomTypeCode: String = "",
    val placeName: String = ""
) {
    fun matchesBuilding(building: RoomBuilding): Boolean = if (building.isRoomTypeFilter) {
        roomTypeCode.equals(building.code, ignoreCase = true)
    } else {
        placeName.contains(building.placeToken, ignoreCase = true) ||
            (placeName.isBlank() && code.startsWith(building.code, ignoreCase = true))
    }
}

data class RoomPeriod(
    val code: String,
    val label: String,
    val order: Double,
    val session: RoomPeriodSession,
    val startTime: String,
    val endTime: String
)

data class RoomWeekday(
    val code: String,
    val label: String,
    val sequence: Int,
    val date: LocalDate
)

data class RoomBooking(
    val id: Long,
    val roomId: Int,
    val date: LocalDate,
    val weekdayCode: String,
    val periodCodes: List<String>,
    val startTime: String? = null,
    val endTime: String? = null,
    val title: String,
    val unitName: String = "",
    val quantity: Int = 0,
    val type: RoomEventType = RoomEventType.OTHER,
    val isLeave: Boolean = false,
    val lecturerName: String = ""
)

data class RoomScheduleSnapshot(
    val query: RoomScheduleQuery,
    val dateFrom: LocalDate,
    val dateTo: LocalDate,
    val gridFrom: LocalDate? = null,
    val gridTo: LocalDate? = null,
    val resolvedRoomId: Int? = null,
    val rooms: List<RoomInfo>,
    val periods: List<RoomPeriod>,
    val weekdays: List<RoomWeekday>,
    val bookings: List<RoomBooking>,
    val checkedAt: Long
)

data class RoomScheduleState(
    val activeQuery: RoomScheduleQuery = RoomScheduleQuery(),
    val snapshots: Map<String, RoomScheduleSnapshot> = emptyMap(),
    val loading: Boolean = false,
    val error: AppError? = null,
    val failedAt: Long? = null,
    val storageFailed: Boolean = false
) {
    val currentSnapshot: RoomScheduleSnapshot?
        get() = snapshots[activeQuery.cacheKey]
            ?: if (activeQuery.view == RoomScheduleView.ROOM && activeQuery.roomId == null) {
                snapshots.values.firstOrNull {
                    it.query.view == RoomScheduleView.ROOM &&
                        it.query.building == activeQuery.building &&
                        it.dateFrom <= activeQuery.date &&
                        it.dateTo >= activeQuery.date
                }
            } else {
                null
            }
}

interface RoomScheduleRepository {
    val state: StateFlow<RoomScheduleState>
    suspend fun initialize()
    suspend fun load(query: RoomScheduleQuery, forceRefresh: Boolean = false)
    suspend fun refresh()
    suspend fun clear()
}

data class RoomPeriodSummary(
    val numericSpans: List<IntRange>,
    val includesNoon: Boolean,
    val firstOrder: Double?,
    val startTime: String,
    val endTime: String,
    val timeRange: String,
    val primarySession: RoomPeriodSession
) {
    val numericText: String
        get() = numericSpans.joinToString(", ") { span ->
            if (span.first == span.last) "${span.first}" else "${span.first}–${span.last}"
        }
}

data class RoomWithBookings(
    val room: RoomInfo,
    val bookings: List<RoomBooking>
)

data class FilteredRoomSchedule(
    val buildingRooms: List<RoomInfo>,
    val availableFloors: List<String>,
    val entries: List<RoomWithBookings>,
    val matchedBookings: List<RoomBooking>,
    val selectedRoom: RoomInfo?,
    val activeBookingCount: Int,
    val canceledBookingCount: Int,
    val occupiedRoomCount: Int
)

data class PeriodVisualSlot(
    val period: RoomPeriod,
    val booking: RoomBooking?,
    val isCanceledOnly: Boolean,
    val isCurrent: Boolean
)

data class WeekDayOccupancy(
    val weekday: RoomWeekday,
    val activeCount: Int,
    val canceledCount: Int,
    val dominantType: RoomEventType?
)

data class RoomLookupHint(
    val building: RoomBuilding,
    val searchQuery: String,
    val date: LocalDate
)
