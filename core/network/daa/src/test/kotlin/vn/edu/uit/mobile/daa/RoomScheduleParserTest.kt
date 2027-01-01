package vn.edu.uit.mobile.daa

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import vn.edu.uit.mobile.common.InvalidResponseException
import vn.edu.uit.mobile.common.OriginRejectedException
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.network.PortalJson

class RoomScheduleParserTest {
    private fun wrapFlightHtml(payloadJson: String): String {
        val compact = PortalJson.parseToJsonElement(payloadJson).toString()
        val frame = "15:[\"$\",\"\$L30\",null,$compact]\n"
        val encoded = PortalJson.encodeToString(frame)
        return "<html><body><script>self.__next_f.push([1,$encoded])</script></body></html>"
    }

    private fun samplePayloadJson(
        view: String = "week",
        building: String = "B",
        roomId: String = "null",
        weekdaysJson: String = """[{"code":"wednesday","label":"Thứ tư","sequence":3,"date":"2026-12-30"}]""",
        gridFrom: String = "",
        gridTo: String = ""
    ): String = """
        {
          "view": "$view",
          "building": "$building",
          "date_from": "2026-12-28",
          "date_to": "2027-01-03",
          "room_id": $roomId,
          "grid_from": "$gridFrom",
          "grid_to": "$gridTo",
          "initialData": {
            "rooms": [
              {"id": 1067, "code": "B1.02", "name": "<b>B1.02</b>", "capacity": 80, "floor": "1", "room_type_code": "LT", "place_name": "Nhà B"},
              {"id": 1079, "code": "A114", "name": "A114 (Phòng Họp)", "capacity": 15, "floor": "1", "room_type_code": "PH", "place_name": "Nhà A"}
            ],
            "periods": [
              {"code": "fifteenth", "label": "Tiết 15", "order": 15, "session": "evening", "start_time": "20:00", "end_time": "20:45"},
              {"code": "noon", "label": "Trưa", "order": 5.5, "session": "morning", "start_time": "11:30", "end_time": "13:00"},
              {"code": "first", "label": "Tiết 1", "order": 1, "session": "morning", "start_time": "07:30", "end_time": "08:15"},
              {"code": "sixth", "label": "Tiết 6", "order": 6, "session": "afternoon", "start_time": "13:00", "end_time": "13:45"}
            ],
            "weekdays": $weekdaysJson,
            "bookings": [
              {
                "id": 1516817,
                "room_id": 1067,
                "date": "2026-12-30",
                "weekday_code": "wednesday",
                "period_codes": ["first", "noon", "fifteenth"],
                "start_time": null,
                "end_time": null,
                "title": "SE114 &amp; Mobile <i>Studio</i>",
                "unit_name": "<span>Khoa CNPM</span>",
                "quantity": 65,
                "regist_type": "optional",
                "is_leave": true,
                "lecturer_name": "Nguyễn Văn A"
              }
            ]
          }
        }
    """.trimIndent()

    @Test
    fun `parses flight payload preserving noon, evening periods, canceled flag, and sanitized html`() {
        val html = wrapFlightHtml(samplePayloadJson())
        val query = RoomScheduleQuery(RoomScheduleView.WEEK, RoomBuilding.B, LocalDate(2026, 12, 30))
        val snapshot = RoomScheduleParser.parse(html, query, checkedAt = 999L)

        assertEquals(RoomScheduleView.WEEK, snapshot.query.view)
        assertEquals(RoomBuilding.B, snapshot.query.building)
        assertEquals(LocalDate(2026, 12, 28), snapshot.dateFrom)
        assertEquals(LocalDate(2027, 1, 3), snapshot.dateTo)
        assertNull(snapshot.gridFrom)

        assertEquals(listOf("first", "noon", "sixth", "fifteenth"), snapshot.periods.map { it.code })
        assertEquals(RoomPeriodSession.NOON, snapshot.periods[1].session)
        assertEquals(RoomPeriodSession.EVENING, snapshot.periods[3].session)

        assertEquals(2, snapshot.rooms.size)
        assertEquals("B1.02", snapshot.rooms[0].name)

        val booking = snapshot.bookings.single()
        assertEquals(listOf("first", "noon", "fifteenth"), booking.periodCodes)
        assertNull(booking.startTime)
        assertEquals("SE114 & Mobile Studio", booking.title)
        assertEquals("Khoa CNPM", booking.unitName)
        assertEquals(RoomEventType.OTHER, booking.type)
        assertTrue(booking.isLeave)
    }

    @Test
    fun `synthesizes weekdays when portal omits weekdays on day view and parses room grid`() {
        val html = wrapFlightHtml(
            samplePayloadJson(
                view = "room",
                building = "B",
                roomId = "1067",
                weekdaysJson = "null",
                gridFrom = "2026-11-30",
                gridTo = "2027-01-03"
            )
        )
        val query = RoomScheduleQuery(RoomScheduleView.ROOM, RoomBuilding.B, LocalDate(2026, 12, 30))
        val snapshot = RoomScheduleParser.parse(html, query, checkedAt = 1_234L)

        assertEquals(1067, snapshot.resolvedRoomId)
        assertEquals(LocalDate(2026, 11, 30), snapshot.gridFrom)
        assertEquals(LocalDate(2027, 1, 3), snapshot.gridTo)
        assertEquals(7, snapshot.weekdays.size)
        assertEquals(LocalDate(2026, 12, 28), snapshot.weekdays.first().date)
    }

    @Test
    fun `anonymous client sends clean query params without cookies and rejects auth redirects`() = runTest {
        var seenUrl = ""
        var hadCookie = false
        val mockHttp = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                addHandler { request ->
                    seenUrl = request.url.toString()
                    hadCookie = request.headers.contains(HttpHeaders.Cookie) || request.headers.contains(HttpHeaders.Authorization)
                    respond(
                        content = wrapFlightHtml(samplePayloadJson(view = "day", building = "B")),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString())
                    )
                }
            }
        }
        val client = PublicRoomScheduleClient(mockHttp)
        val snapshot = client.fetch(RoomScheduleQuery(RoomScheduleView.DAY, RoomBuilding.B, LocalDate(2026, 12, 30)), 500L)

        assertEquals("https://portal.uit.edu.vn/lich-phong?view=day&building=B&date=2026-12-30", seenUrl)
        assertFalse(hadCookie)
        assertEquals(RoomScheduleView.DAY, snapshot.query.view)

        val loginRedirectClient = PublicRoomScheduleClient(
            HttpClient(MockEngine) {
                followRedirects = false
                engine {
                    addHandler {
                        respond(
                            content = "",
                            status = HttpStatusCode.Found,
                            headers = headersOf(HttpHeaders.Location, "https://portal.uit.edu.vn/login")
                        )
                    }
                }
            }
        )
        var rejected = false
        try {
            loginRedirectClient.fetch(RoomScheduleQuery(), 100L)
        } catch (_: OriginRejectedException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun `throws InvalidResponseException when initialData is missing`() {
        val html = "<html><body><div>Maintenance</div></body></html>"
        assertThrows(InvalidResponseException::class.java) {
            RoomScheduleParser.parse(html, RoomScheduleQuery(), 100L)
        }
    }
}
