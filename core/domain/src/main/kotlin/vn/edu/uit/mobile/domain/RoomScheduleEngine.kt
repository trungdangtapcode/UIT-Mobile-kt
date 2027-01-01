package vn.edu.uit.mobile.domain

import kotlin.math.abs
import kotlin.math.round
import kotlinx.datetime.LocalDate
import vn.edu.uit.mobile.common.today

object RoomScheduleEngine {
    private val prefixRegex = Regex("^(?:PH[OÒ]NG\\s+|P\\.\\s*|P\\s+)", RegexOption.IGNORE_CASE)
    private val shortBuildingRoomRegex = Regex("^([ABCE])\\s*(\\d|[.])")

    fun orderedPeriods(periods: List<RoomPeriod>): List<RoomPeriod> = periods.sortedWith(compareBy<RoomPeriod> { it.order }.thenBy { it.code })

    fun periodsByCode(snapshot: RoomScheduleSnapshot): Map<String, RoomPeriod> = snapshot.periods.associateBy { it.code }

    fun roomsForBuilding(rooms: List<RoomInfo>, building: RoomBuilding): List<RoomInfo> = rooms.filter { it.matchesBuilding(building) }

    fun firstOrder(booking: RoomBooking, periodsByCode: Map<String, RoomPeriod>): Double = booking.periodCodes.mapNotNull { periodsByCode[it]?.order }.minOrNull() ?: Double.MAX_VALUE

    fun availableFloors(rooms: List<RoomInfo>): List<String> = rooms
        .map { it.floor.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .sortedWith(compareBy<String> { it.toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it })

    fun parseClockMinutes(raw: String): Int? {
        val parts = raw.trim().split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    fun currentPeriod(periods: List<RoomPeriod>, nowMinutes: Int): RoomPeriod? = orderedPeriods(periods).firstOrNull { period ->
        val start = parseClockMinutes(period.startTime) ?: return@firstOrNull false
        val end = parseClockMinutes(period.endTime) ?: return@firstOrNull false
        nowMinutes in start until end
    }

    fun isBookingLive(booking: RoomBooking, currentPeriodCode: String?): Boolean = !booking.isLeave && currentPeriodCode != null && currentPeriodCode in booking.periodCodes

    fun buildDaySlots(
        periods: List<RoomPeriod>,
        bookings: List<RoomBooking>,
        currentPeriodCode: String? = null
    ): List<PeriodVisualSlot> = orderedPeriods(periods).map { period ->
        val covering = bookings.filter { period.code in it.periodCodes }
        val active = covering.firstOrNull { !it.isLeave }
        val canceled = if (active == null) covering.firstOrNull { it.isLeave } else null
        PeriodVisualSlot(
            period = period,
            booking = active ?: canceled,
            isCanceledOnly = active == null && canceled != null,
            isCurrent = period.code == currentPeriodCode
        )
    }

    fun buildWeekStrip(
        weekdays: List<RoomWeekday>,
        bookings: List<RoomBooking>
    ): List<WeekDayOccupancy> = weekdays.distinctBy { it.date }.sortedBy { it.date }.map { weekday ->
        val dayBookings = bookings.filter { it.date == weekday.date }
        val active = dayBookings.filterNot { it.isLeave }
        val canceled = dayBookings.count { it.isLeave }
        WeekDayOccupancy(
            weekday = weekday,
            activeCount = active.size,
            canceledCount = canceled,
            dominantType = active.firstOrNull()?.type ?: dayBookings.firstOrNull()?.type
        )
    }

    fun summarizePeriods(booking: RoomBooking, periodsByCode: Map<String, RoomPeriod>): RoomPeriodSummary {
        val resolved = booking.periodCodes.mapNotNull { periodsByCode[it] }.sortedBy { it.order }
        val integerPeriods = resolved.filter { it.session != RoomPeriodSession.NOON }
            .mapNotNull { period ->
                val rounded = round(period.order).toInt()
                if (abs(period.order - rounded) < 0.01) rounded else null
            }
            .distinct()
            .sorted()

        val spans = mutableListOf<IntRange>()
        for (value in integerPeriods) {
            val last = spans.lastOrNull()
            if (last != null && value == last.last + 1) {
                spans[spans.lastIndex] = last.first..value
            } else {
                spans += value..value
            }
        }

        val explicitStart = booking.startTime?.trim().orEmpty()
        val explicitEnd = booking.endTime?.trim().orEmpty()
        val start = explicitStart.ifBlank { resolved.firstOrNull()?.startTime.orEmpty() }
        val end = explicitEnd.ifBlank { resolved.lastOrNull()?.endTime.orEmpty() }
        val timeRange = when {
            start.isNotBlank() && end.isNotBlank() -> "$start–$end"
            start.isNotBlank() -> start
            else -> ""
        }

        val includesNoon = resolved.any { it.session == RoomPeriodSession.NOON }
        val primarySession = resolved.firstOrNull()?.session ?: RoomPeriodSession.MORNING
        return RoomPeriodSummary(
            numericSpans = spans,
            includesNoon = includesNoon,
            firstOrder = resolved.firstOrNull()?.order,
            startTime = start,
            endTime = end,
            timeRange = timeRange,
            primarySession = primarySession
        )
    }

    fun filter(
        snapshot: RoomScheduleSnapshot,
        building: RoomBuilding = snapshot.query.building,
        typeFilter: RoomEventType? = null,
        sessionFilter: RoomPeriodSession? = null,
        floorFilter: String? = null,
        searchQuery: String = "",
        occupiedOnly: Boolean = false,
        selectedRoomId: Int? = snapshot.resolvedRoomId ?: snapshot.query.roomId
    ): FilteredRoomSchedule {
        val buildingRooms = roomsForBuilding(snapshot.rooms, building)
        val availableFloors = availableFloors(buildingRooms)
        val floorRooms = if (floorFilter.isNullOrBlank()) {
            buildingRooms
        } else {
            buildingRooms.filter { it.floor.trim() == floorFilter.trim() }
        }
        val periodsMap = periodsByCode(snapshot)
        val typeFiltered = if (typeFilter == null) {
            snapshot.bookings
        } else {
            snapshot.bookings.filter { it.type == typeFilter }
        }
        val sessionFiltered = if (sessionFilter == null) {
            typeFiltered
        } else {
            typeFiltered.filter { booking ->
                booking.periodCodes.any { code -> periodsMap[code]?.session == sessionFilter }
            }
        }

        val tokens = announcementText(searchQuery).split(' ').filter { it.isNotEmpty() }
        val bookingsByRoom = sessionFiltered.groupBy { it.roomId }
        val entries = mutableListOf<RoomWithBookings>()
        val allMatched = mutableListOf<RoomBooking>()

        for (room in floorRooms) {
            val roomIndexText = announcementText("${room.code} ${room.name} ${room.placeName} ${room.roomTypeCode}")
            val roomMatches = tokens.isEmpty() || tokens.all { it in roomIndexText }
            val rawRoomBookings = bookingsByRoom[room.id].orEmpty()
                .sortedWith(
                    compareBy<RoomBooking> { it.date }
                        .thenBy { firstOrder(it, periodsMap) }
                        .thenBy { it.id }
                )

            val visibleBookings = if (tokens.isEmpty() || roomMatches) {
                rawRoomBookings
            } else {
                rawRoomBookings.filter { booking ->
                    val bookingText = announcementText(
                        "${room.code} ${room.name} ${booking.title} ${booking.unitName} ${booking.lecturerName}"
                    )
                    tokens.all { it in bookingText }
                }
            }

            val shouldInclude = when {
                tokens.isEmpty() -> !occupiedOnly || visibleBookings.isNotEmpty()
                roomMatches -> !occupiedOnly || visibleBookings.isNotEmpty()
                else -> visibleBookings.isNotEmpty()
            }

            if (shouldInclude) {
                entries += RoomWithBookings(room = room, bookings = visibleBookings)
                allMatched += visibleBookings
            }
        }

        val selectedRoom = selectedRoomId?.let { id -> buildingRooms.firstOrNull { it.id == id } }
            ?: floorRooms.firstOrNull()
            ?: buildingRooms.firstOrNull()

        return FilteredRoomSchedule(
            buildingRooms = buildingRooms,
            availableFloors = availableFloors,
            entries = entries,
            matchedBookings = allMatched,
            selectedRoom = selectedRoom,
            activeBookingCount = allMatched.count { !it.isLeave },
            canceledBookingCount = allMatched.count { it.isLeave },
            occupiedRoomCount = entries.count { it.bookings.isNotEmpty() }
        )
    }

    fun lookupHint(rawRoom: String, preferredDate: LocalDate = today()): RoomLookupHint {
        val cleaned = rawRoom.trim().replace(prefixRegex, "").trim()
        val normalizedUpper = cleaned.uppercase()
        val normalizedAscii = announcementText(cleaned)
        val decoded = UitRoomDecoder.decode(cleaned)

        val building = when {
            decoded != null && decoded.building in setOf("A", "B", "C", "E") ->
                RoomBuilding.fromCode(decoded.building)
            "san" in normalizedAscii || "pickle" in normalizedAscii || "cau long" in normalizedAscii ->
                RoomBuilding.SAN_TAP
            normalizedUpper == "PH" || "phong hop" in normalizedAscii ->
                RoomBuilding.PH
            else -> {
                val match = shortBuildingRoomRegex.find(normalizedUpper)
                if (match != null) RoomBuilding.fromCode(match.groupValues[1]) else RoomBuilding.A
            }
        }

        return RoomLookupHint(
            building = building,
            searchQuery = cleaned,
            date = preferredDate
        )
    }
}
