package vn.edu.uit.mobile.domain

import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoomScheduleEngineTest {
    private val fullPeriods = listOf(
        RoomPeriod("first", "Tiết 1", 1.0, RoomPeriodSession.MORNING, "07:30", "08:15"),
        RoomPeriod("fifth", "Tiết 5", 5.0, RoomPeriodSession.MORNING, "10:45", "11:30"),
        RoomPeriod("noon", "Trưa", 5.5, RoomPeriodSession.NOON, "11:30", "13:00"),
        RoomPeriod("sixth", "Tiết 6", 6.0, RoomPeriodSession.AFTERNOON, "13:00", "13:45"),
        RoomPeriod("eleventh", "Tiết 11", 11.0, RoomPeriodSession.EVENING, "17:00", "17:45"),
        RoomPeriod("twelfth", "Tiết 12", 12.0, RoomPeriodSession.EVENING, "17:45", "18:30"),
        RoomPeriod("fifteenth", "Tiết 15", 15.0, RoomPeriodSession.EVENING, "20:00", "20:45")
    ).associateBy { it.code }

    @Test
    fun `summarizePeriods preserves noon and evening periods beyond 10`() {
        val evening = RoomBooking(
            id = 1L,
            roomId = 10,
            date = LocalDate(2026, 12, 30),
            weekdayCode = "wednesday",
            periodCodes = listOf("eleventh", "twelfth", "fifteenth"),
            title = "Evening seminar",
            type = RoomEventType.MAKEUP
        )
        val eveningSummary = RoomScheduleEngine.summarizePeriods(evening, fullPeriods)
        assertEquals("11–12, 15", eveningSummary.numericText)
        assertEquals("17:00–20:45", eveningSummary.timeRange)
        assertFalse(eveningSummary.includesNoon)
        assertEquals(RoomPeriodSession.EVENING, eveningSummary.primarySession)

        val noon = RoomBooking(
            id = 2L,
            roomId = 10,
            date = LocalDate(2026, 12, 30),
            weekdayCode = "wednesday",
            periodCodes = listOf("noon"),
            startTime = "12:00",
            endTime = "12:45",
            title = "Club meeting",
            type = RoomEventType.MEETING
        )
        val noonSummary = RoomScheduleEngine.summarizePeriods(noon, fullPeriods)
        assertEquals("", noonSummary.numericText)
        assertTrue(noonSummary.includesNoon)
        assertEquals("12:00–12:45", noonSummary.timeRange)
        assertEquals(RoomPeriodSession.NOON, noonSummary.primarySession)
    }

    @Test
    fun `filter matches both room codes and booking fields with Vietnamese accents`() {
        val snapshot = RoomScheduleSnapshot(
            query = RoomScheduleQuery(RoomScheduleView.DAY, RoomBuilding.B, LocalDate(2026, 12, 30)),
            dateFrom = LocalDate(2026, 12, 30),
            dateTo = LocalDate(2026, 12, 30),
            rooms = listOf(
                RoomInfo(101, "B1.02", "B1.02", 80, "1", "LT", "Nhà B"),
                RoomInfo(102, "B2.04", "B2.04", 60, "2", "LT", "Nhà B"),
                RoomInfo(103, "A114", "A114 (Phòng Họp)", 15, "1", "PH", "Nhà A")
            ),
            periods = fullPeriods.values.toList(),
            weekdays = listOf(RoomWeekday("wednesday", "Thứ tư", 3, LocalDate(2026, 12, 30))),
            bookings = listOf(
                RoomBooking(
                    id = 1L,
                    roomId = 101,
                    date = LocalDate(2026, 12, 30),
                    weekdayCode = "wednesday",
                    periodCodes = listOf("first", "fifth"),
                    title = "Nhập môn ứng dụng di động",
                    unitName = "SE114.Q21",
                    quantity = 60,
                    type = RoomEventType.TIMETABLE,
                    isLeave = false,
                    lecturerName = "Nguyễn Văn A"
                ),
                RoomBooking(
                    id = 2L,
                    roomId = 102,
                    date = LocalDate(2026, 12, 30),
                    weekdayCode = "wednesday",
                    periodCodes = listOf("sixth"),
                    title = "Thực hành mạng",
                    unitName = "NT106.Q21",
                    quantity = 40,
                    type = RoomEventType.EXAM,
                    isLeave = true,
                    lecturerName = "Trần Thị B"
                )
            ),
            checkedAt = 1_000L
        )

        val byRoom = RoomScheduleEngine.filter(snapshot, RoomBuilding.B, searchQuery = "B1.02")
        assertEquals(2, byRoom.buildingRooms.size)
        assertEquals(listOf("B1.02"), byRoom.entries.map { it.room.code })

        val bySubjectWithoutAccents = RoomScheduleEngine.filter(snapshot, RoomBuilding.B, searchQuery = "ung dung di dong")
        assertEquals(listOf("B1.02"), bySubjectWithoutAccents.entries.map { it.room.code })
        assertEquals(1, bySubjectWithoutAccents.activeBookingCount)

        val canceledExam = RoomScheduleEngine.filter(snapshot, RoomBuilding.B, typeFilter = RoomEventType.EXAM)
        assertEquals(1, canceledExam.canceledBookingCount)
        assertEquals(0, canceledExam.activeBookingCount)

        val phRooms = RoomScheduleEngine.filter(snapshot, RoomBuilding.PH)
        assertEquals(listOf("A114"), phRooms.buildingRooms.map { it.code })
    }

    @Test
    fun `lookupHint infers building and room query across UIT formats`() {
        val date = LocalDate(2026, 12, 30)
        assertEquals(RoomLookupHint(RoomBuilding.B, "B1.02", date), RoomScheduleEngine.lookupHint("P. B1.02", date))
        assertEquals(RoomLookupHint(RoomBuilding.C, "C205", date), RoomScheduleEngine.lookupHint("Phòng C205", date))
        assertEquals(RoomLookupHint(RoomBuilding.E, "E3.2", date), RoomScheduleEngine.lookupHint("E3.2", date))
        assertEquals(RoomLookupHint(RoomBuilding.SAN_TAP, "SanPickleball_01", date), RoomScheduleEngine.lookupHint("SanPickleball_01", date))
        assertEquals(RoomLookupHint(RoomBuilding.PH, "PH", date), RoomScheduleEngine.lookupHint("PH", date))
    }

    @Test
    fun `week and room cache keys normalize week start and month`() {
        val wednesday = RoomScheduleQuery(RoomScheduleView.WEEK, RoomBuilding.A, LocalDate(2026, 12, 30))
        val sunday = RoomScheduleQuery(RoomScheduleView.WEEK, RoomBuilding.A, LocalDate(2027, 1, 3))
        assertEquals(wednesday.cacheKey, sunday.cacheKey)
        assertEquals("week:A:2026-12-28", wednesday.cacheKey)

        val monthRoom = RoomScheduleQuery(RoomScheduleView.ROOM, RoomBuilding.B, LocalDate(2026, 12, 30), roomId = 1067)
        assertEquals("room:B:2026-12:1067", monthRoom.cacheKey)
    }

    @Test
    fun `availableFloors sorts numerically and visual day slots track current and canceled periods`() {
        val mixedRooms = listOf(
            RoomInfo(1, "E11.2", "E11.2", 32, "11", "LT", "Nhà E"),
            RoomInfo(2, "E2.1", "E2.1", 40, "2", "LT", "Nhà E"),
            RoomInfo(3, "E1.1", "E1.1", 25, "1", "PH", "Nhà E")
        )
        assertEquals(listOf("1", "2", "11"), RoomScheduleEngine.availableFloors(mixedRooms))

        val periodsList = fullPeriods.values.toList()
        val livePeriod = RoomScheduleEngine.currentPeriod(periodsList, nowMinutes = 7 * 60 + 45)
        assertEquals("first", livePeriod?.code)

        val slots = RoomScheduleEngine.buildDaySlots(
            periods = periodsList,
            bookings = listOf(
                RoomBooking(
                    id = 10L,
                    roomId = 1,
                    date = LocalDate(2026, 12, 30),
                    weekdayCode = "wednesday",
                    periodCodes = listOf("first"),
                    title = "Canceled Lecture",
                    type = RoomEventType.TIMETABLE,
                    isLeave = true
                ),
                RoomBooking(
                    id = 11L,
                    roomId = 1,
                    date = LocalDate(2026, 12, 30),
                    weekdayCode = "wednesday",
                    periodCodes = listOf("eleventh", "twelfth"),
                    title = "Active Lab",
                    type = RoomEventType.MAKEUP,
                    isLeave = false
                )
            ),
            currentPeriodCode = "first"
        )
        val firstSlot = slots.first { it.period.code == "first" }
        assertTrue(firstSlot.isCurrent)
        assertTrue(firstSlot.isCanceledOnly)
        val noonSlot = slots.first { it.period.code == "noon" }
        assertEquals(null, noonSlot.booking)
        val eleventhSlot = slots.first { it.period.code == "eleventh" }
        assertEquals(RoomEventType.MAKEUP, eleventhSlot.booking?.type)
        assertFalse(eleventhSlot.isCanceledOnly)
    }
}
