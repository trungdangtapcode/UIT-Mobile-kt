package vn.edu.uit.mobile.daa

import com.fleeksoft.ksoup.Ksoup
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.net.URI
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import vn.edu.uit.mobile.common.InvalidResponseException
import vn.edu.uit.mobile.common.OriginRejectedException
import vn.edu.uit.mobile.common.PortalException
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomInfo
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleEngine
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.domain.RoomWeekday
import vn.edu.uit.mobile.network.field
import vn.edu.uit.mobile.network.flag
import vn.edu.uit.mobile.network.int
import vn.edu.uit.mobile.network.list
import vn.edu.uit.mobile.network.long
import vn.edu.uit.mobile.network.str

fun interface RoomScheduleRemote {
    suspend fun fetch(query: RoomScheduleQuery, checkedAt: Long): RoomScheduleSnapshot
}

class PublicRoomScheduleClient(
    private val client: HttpClient = defaultHttpClient()
) : RoomScheduleRemote {
    override suspend fun fetch(query: RoomScheduleQuery, checkedAt: Long): RoomScheduleSnapshot {
        val url = buildUrl(query)
        val html = get(url, MAX_BODY_BYTES).toString(Charsets.UTF_8)
        return RoomScheduleParser.parse(html, query, checkedAt)
    }

    internal fun buildUrl(query: RoomScheduleQuery): String {
        val params = mutableListOf(
            "view=${query.view.wireValue}",
            "building=${query.building.code}",
            "date=${query.date}"
        )
        val roomId = query.roomId
        if (query.view == RoomScheduleView.ROOM && roomId != null) {
            require(roomId > 0) { "Room id must be positive" }
            params += "room=$roomId"
        }
        return "$ORIGIN$PATH?${params.joinToString("&")}"
    }

    private suspend fun get(url: String, limit: Int, redirects: Int = 0): ByteArray {
        val parsed = URI(url)
        if (parsed.scheme != "https" || parsed.host != HOST || !parsed.rawPath.startsWith(PATH)) {
            throw OriginRejectedException()
        }
        if (PRIVATE_ROUTE_REGEX.containsMatchIn(parsed.rawPath)) {
            throw OriginRejectedException()
        }
        return client.prepareGet(url) {
            header(HttpHeaders.Accept, "text/html")
            header(HttpHeaders.UserAgent, USER_AGENT)
            headers.remove(HttpHeaders.Cookie)
            headers.remove(HttpHeaders.Authorization)
        }.execute { response ->
            val finalUrl = URI(response.call.request.url.toString())
            if (finalUrl.scheme != "https" ||
                finalUrl.host != HOST ||
                !finalUrl.rawPath.startsWith(PATH) ||
                PRIVATE_ROUTE_REGEX.containsMatchIn(finalUrl.rawPath)
            ) {
                throw OriginRejectedException()
            }
            if (response.status.value in REDIRECT_CODES) {
                val location = response.headers[HttpHeaders.Location].orEmpty()
                if (redirects >= MAX_REDIRECTS || location.isBlank()) {
                    throw OriginRejectedException()
                }
                val resolved = runCatching { parsed.resolve(location).toString() }.getOrNull()
                    ?: throw OriginRejectedException()
                response.bodyAsChannel().cancel()
                return@execute get(resolved, limit, redirects + 1)
            }
            if (response.status.value != 200) {
                throw PortalException(
                    errorcode = "http_${response.status.value}",
                    message = "Portal room schedule unavailable (${response.status.value})"
                )
            }
            val mime = response.contentType()?.withoutParameters()?.toString().orEmpty()
            if (mime != "text/html" && mime != "application/xhtml+xml") {
                throw InvalidResponseException("Unexpected Portal room schedule content type: $mime")
            }
            val declaredLength = response.contentLength() ?: 0L
            if (declaredLength > limit) {
                throw InvalidResponseException("Portal room schedule response exceeded size limit")
            }
            val input = response.bodyAsChannel()
            val output = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val count = input.readAvailable(chunk)
                if (count < 0) break
                if (output.size() + count > limit) {
                    throw InvalidResponseException("Portal room schedule response exceeded size limit")
                }
                output.write(chunk, 0, count)
            }
            output.toByteArray()
        }
    }

    companion object {
        const val ORIGIN = "https://portal.uit.edu.vn"
        const val HOST = "portal.uit.edu.vn"
        const val PATH = "/lich-phong"
        const val MAX_BODY_BYTES = 4 * 1024 * 1024
        private const val MAX_REDIRECTS = 3
        private const val USER_AGENT = "UIT-Mobile/0.1 (public room schedule reader)"
        private val REDIRECT_CODES = setOf(301, 302, 307, 308)
        private val PRIVATE_ROUTE_REGEX = Regex("/(?:user|login|sinh-vien|api|wp-admin)(?:/|$)", RegexOption.IGNORE_CASE)

        fun defaultHttpClient(): HttpClient = HttpClient(OkHttp) {
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 25_000
                connectTimeoutMillis = 8_000
                socketTimeoutMillis = 15_000
            }
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                }
            }
        }
    }
}

object RoomScheduleParser {
    private val whitespaceRegex = Regex("\\s+")
    private const val MAX_SYNTHETIC_DAYS = 62

    fun parse(body: String, fallbackQuery: RoomScheduleQuery, checkedAt: Long): RoomScheduleSnapshot {
        if (body.length > PublicRoomScheduleClient.MAX_BODY_BYTES) {
            throw InvalidResponseException("Portal room schedule HTML exceeded size limit")
        }
        val payload = PortalFlightReader.objects(body).firstOrNull { it.field("initialData") is JsonObject }
            ?: throw InvalidResponseException("Portal room schedule data is missing")
        return parsePayload(payload, fallbackQuery, checkedAt)
    }

    internal fun parsePayload(
        payload: JsonObject,
        fallbackQuery: RoomScheduleQuery,
        checkedAt: Long
    ): RoomScheduleSnapshot {
        val initial = payload.field("initialData") as? JsonObject
            ?: throw InvalidResponseException("Portal room schedule initialData is missing")

        val parsedView = RoomScheduleView.fromWire(payload.str("view").ifBlank { fallbackQuery.view.wireValue })
        val parsedBuilding = RoomBuilding.fromCode(payload.str("building").ifBlank { fallbackQuery.building.code })
        val dateFrom = parseDate(payload.str("date_from")) ?: fallbackQuery.date
        val dateTo = parseDate(payload.str("date_to"))?.takeIf { it >= dateFrom } ?: dateFrom
        val gridFrom = parseDate(payload.str("grid_from"))
        val gridTo = parseDate(payload.str("grid_to"))
        val resolvedRoomId = payload.str("room_id").toIntOrNull()?.takeIf { it > 0 } ?: fallbackQuery.roomId

        val periods = RoomScheduleEngine.orderedPeriods(
            initial.list("periods").mapNotNull { item ->
                val code = item.str("code").trim()
                if (code.isBlank()) return@mapNotNull null
                val order = item.str("order").toDoubleOrNull() ?: return@mapNotNull null
                RoomPeriod(
                    code = code,
                    label = plainText(item.str("label")).ifBlank { code },
                    order = order,
                    session = RoomPeriodSession.fromPeriod(code, order, item.str("session")),
                    startTime = item.str("start_time").trim(),
                    endTime = item.str("end_time").trim()
                )
            }
        )
        if (periods.isEmpty()) {
            throw InvalidResponseException("Portal room schedule periods are missing")
        }

        val rooms = initial.list("rooms").mapNotNull { item ->
            val id = item.int("id")
            val code = plainText(item.str("code"))
            if (id <= 0 || code.isBlank()) return@mapNotNull null
            RoomInfo(
                id = id,
                code = code,
                name = plainText(item.str("name")).ifBlank { code },
                capacity = item.int("capacity").coerceAtLeast(0),
                floor = plainText(item.str("floor")),
                roomTypeCode = plainText(item.str("room_type_code")),
                placeName = plainText(item.str("place_name"))
            )
        }

        val rawWeekdays = (initial.field("weekdays") as? JsonArray).orEmpty().mapNotNull { item ->
            val parsedDate = parseDate(item.str("date")) ?: return@mapNotNull null
            val code = item.str("code").trim().ifBlank { parsedDate.dayOfWeek.name.lowercase() }
            val label = plainText(item.str("label")).ifBlank { weekdayFallbackLabel(parsedDate.dayOfWeek) }
            val seq = item.str("sequence").toIntOrNull() ?: (parsedDate.dayOfWeek.ordinal + 1)
            RoomWeekday(code = code, label = label, sequence = seq, date = parsedDate)
        }
        val weekdays = if (rawWeekdays.isNotEmpty()) {
            rawWeekdays
        } else {
            synthesizeWeekdays(dateFrom, dateTo)
        }

        val bookings = initial.list("bookings").mapNotNull { item ->
            val id = item.long("id")
            val roomId = item.int("room_id")
            val date = parseDate(item.str("date")) ?: return@mapNotNull null
            if (id <= 0 || roomId <= 0) return@mapNotNull null
            RoomBooking(
                id = id,
                roomId = roomId,
                date = date,
                weekdayCode = item.str("weekday_code").trim(),
                periodCodes = item.list("period_codes").mapNotNull { code ->
                    code.str().trim().takeIf { it.isNotEmpty() }
                },
                startTime = item.str("start_time").trim().ifBlank { null },
                endTime = item.str("end_time").trim().ifBlank { null },
                title = plainText(item.str("title")),
                unitName = plainText(item.str("unit_name")),
                quantity = item.int("quantity").coerceAtLeast(0),
                type = RoomEventType.fromWire(item.str("regist_type")),
                isLeave = item.flag("is_leave"),
                lecturerName = plainText(item.str("lecturer_name"))
            )
        }

        val effectiveQuery = RoomScheduleQuery(
            view = parsedView,
            building = parsedBuilding,
            date = fallbackQuery.date,
            roomId = fallbackQuery.roomId
        )

        return RoomScheduleSnapshot(
            query = effectiveQuery,
            dateFrom = dateFrom,
            dateTo = dateTo,
            gridFrom = gridFrom,
            gridTo = gridTo,
            resolvedRoomId = resolvedRoomId,
            rooms = rooms,
            periods = periods,
            weekdays = weekdays,
            bookings = bookings,
            checkedAt = checkedAt
        )
    }

    private fun parseDate(raw: String): LocalDate? {
        val text = raw.trim()
        if (text.length < 10) return null
        return runCatching { LocalDate.parse(text.take(10)) }.getOrNull()
    }

    private fun synthesizeWeekdays(from: LocalDate, to: LocalDate): List<RoomWeekday> {
        val days = mutableListOf<RoomWeekday>()
        var current = from
        while (current <= to && days.size < MAX_SYNTHETIC_DAYS) {
            days += RoomWeekday(
                code = current.dayOfWeek.name.lowercase(),
                label = weekdayFallbackLabel(current.dayOfWeek),
                sequence = if (current.dayOfWeek == DayOfWeek.SUNDAY) 0 else current.dayOfWeek.ordinal + 1,
                date = current
            )
            current = current.plus(1, DateTimeUnit.DAY)
        }
        return days
    }

    private fun weekdayFallbackLabel(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Thứ hai"
        DayOfWeek.TUESDAY -> "Thứ ba"
        DayOfWeek.WEDNESDAY -> "Thứ tư"
        DayOfWeek.THURSDAY -> "Thứ năm"
        DayOfWeek.FRIDAY -> "Thứ sáu"
        DayOfWeek.SATURDAY -> "Thứ bảy"
        DayOfWeek.SUNDAY -> "Chủ nhật"
    }

    private fun plainText(raw: String): String = if ('<' !in raw && '&' !in raw) {
        raw.replace(whitespaceRegex, " ").trim()
    } else {
        Ksoup.parseBodyFragment(raw).text().replace(whitespaceRegex, " ").trim()
    }
}
