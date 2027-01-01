package vn.edu.uit.mobile.data

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import vn.edu.uit.mobile.common.AppResult
import vn.edu.uit.mobile.common.appResult
import vn.edu.uit.mobile.daa.PublicRoomScheduleClient
import vn.edu.uit.mobile.daa.RoomScheduleRemote
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomInfo
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleRepository
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleState
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.domain.RoomWeekday
import vn.edu.uit.mobile.model.PortalType

fun createRoomScheduleRepository(context: Context): RoomScheduleRepository = LocalRoomScheduleRepository(
    remote = PublicRoomScheduleClient(),
    storage = StudyPrivateStorage(context, "room_schedule", "uit.room.schedule.v1")
)

class LocalRoomScheduleRepository(
    private val remote: RoomScheduleRemote,
    private val storage: StudyStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = { Clock.System.now().epochSeconds }
) : RoomScheduleRepository {
    private val mutex = Mutex()
    private var initialized = false
    private var latestRequestToken = 0L
    private val _state = MutableStateFlow(RoomScheduleState())
    override val state: StateFlow<RoomScheduleState> = _state.asStateFlow()

    override suspend fun initialize() = withContext(ioDispatcher) {
        ensureLoaded()
    }

    override suspend fun load(query: RoomScheduleQuery, forceRefresh: Boolean) = withContext(ioDispatcher) {
        ensureLoaded()
        val cachedSnapshot = mutex.withLock {
            val existing = _state.value.snapshots[query.cacheKey]
            val currentTime = now()
            val fresh = existing != null && !forceRefresh && (currentTime - existing.checkedAt) in 0L until CACHE_TTL_SECONDS
            if (fresh) {
                _state.value = _state.value.copy(
                    activeQuery = query,
                    loading = false,
                    error = null,
                    failedAt = null
                )
                return@withLock existing
            }
            latestRequestToken++
            _state.value = _state.value.copy(
                activeQuery = query,
                loading = true,
                error = null
            )
            null
        }
        if (cachedSnapshot != null) return@withContext

        val token = mutex.withLock { latestRequestToken }
        val checkedAt = now()
        when (val result = appResult(PortalType.UIT_PORTAL) { remote.fetch(query, checkedAt) }) {
            is AppResult.Success -> {
                val snapshot = result.data
                mutex.withLock {
                    val updatedSnapshots = buildMap {
                        putAll(_state.value.snapshots)
                        put(query.cacheKey, snapshot)
                        put(snapshot.query.cacheKey, snapshot)
                        if (snapshot.resolvedRoomId != null && query.view == RoomScheduleView.ROOM) {
                            val resolvedQuery = query.copy(roomId = snapshot.resolvedRoomId)
                            put(resolvedQuery.cacheKey, snapshot)
                        }
                    }
                    val trimmed = trimSnapshots(updatedSnapshots)
                    val nextActiveQuery = if (_state.value.activeQuery == query &&
                        snapshot.resolvedRoomId != null &&
                        query.view == RoomScheduleView.ROOM &&
                        query.roomId == null
                    ) {
                        query.copy(roomId = snapshot.resolvedRoomId)
                    } else {
                        _state.value.activeQuery
                    }
                    val nextState = _state.value.copy(
                        activeQuery = nextActiveQuery,
                        snapshots = trimmed,
                        loading = if (token == latestRequestToken) false else _state.value.loading,
                        error = if (token == latestRequestToken) null else _state.value.error,
                        failedAt = if (token == latestRequestToken) null else _state.value.failedAt
                    )
                    commit(nextState)
                }
            }
            is AppResult.Failure -> {
                mutex.withLock {
                    if (token == latestRequestToken) {
                        _state.value = _state.value.copy(
                            loading = false,
                            error = result.error,
                            failedAt = now()
                        )
                    }
                }
            }
        }
    }

    override suspend fun refresh() {
        val currentQuery = mutex.withLock { _state.value.activeQuery }
        load(currentQuery, forceRefresh = true)
    }

    override suspend fun clear() = withContext(ioDispatcher) {
        mutex.withLock {
            initialized = true
            latestRequestToken++
            runCatching { storage.remove(STORAGE_KEY) }
            _state.value = RoomScheduleState()
        }
    }

    private suspend fun ensureLoaded() {
        mutex.withLock {
            if (initialized) return
            val decoded = runCatching {
                storage.read(STORAGE_KEY)?.let(RoomScheduleCodec::decode)
            }
            initialized = true
            if (decoded.isSuccess) {
                val loadedSnapshots = decoded.getOrNull().orEmpty()
                _state.value = _state.value.copy(
                    snapshots = loadedSnapshots,
                    storageFailed = false
                )
            } else {
                _state.value = _state.value.copy(storageFailed = true)
            }
        }
    }

    private fun trimSnapshots(snapshots: Map<String, RoomScheduleSnapshot>): Map<String, RoomScheduleSnapshot> {
        if (snapshots.size <= MAX_CACHED_SNAPSHOTS) return snapshots
        return snapshots.entries
            .sortedByDescending { it.value.checkedAt }
            .take(MAX_CACHED_SNAPSHOTS)
            .associate { it.key to it.value }
    }

    private fun commit(next: RoomScheduleState) {
        val saved = runCatching {
            storage.write(STORAGE_KEY, RoomScheduleCodec.encode(next.snapshots))
        }.isSuccess
        _state.value = next.copy(storageFailed = !saved)
    }

    companion object {
        private const val STORAGE_KEY = "cache_v1"
        private const val MAX_CACHED_SNAPSHOTS = 18
        private const val CACHE_TTL_SECONDS = 10 * 60L
    }
}

internal object RoomScheduleCodec {
    private const val MAX_JSON_CHARS = 12 * 1024 * 1024

    fun encode(snapshots: Map<String, RoomScheduleSnapshot>): String {
        val payload = buildJsonObject {
            put(
                "entries",
                JsonArray(
                    snapshots.entries.map { (key, snap) ->
                        buildJsonObject {
                            put("key", key)
                            put("view", snap.query.view.wireValue)
                            put("building", snap.query.building.code)
                            put("date", snap.query.date.toString())
                            snap.query.roomId?.let { put("queryRoomId", it) }
                            put("dateFrom", snap.dateFrom.toString())
                            put("dateTo", snap.dateTo.toString())
                            snap.gridFrom?.let { put("gridFrom", it.toString()) }
                            snap.gridTo?.let { put("gridTo", it.toString()) }
                            snap.resolvedRoomId?.let { put("resolvedRoomId", it) }
                            put("checkedAt", snap.checkedAt)
                            put(
                                "rooms",
                                JsonArray(
                                    snap.rooms.map { r ->
                                        buildJsonObject {
                                            put("id", r.id)
                                            put("code", r.code)
                                            put("name", r.name)
                                            put("capacity", r.capacity)
                                            put("floor", r.floor)
                                            put("type", r.roomTypeCode)
                                            put("place", r.placeName)
                                        }
                                    }
                                )
                            )
                            put(
                                "periods",
                                JsonArray(
                                    snap.periods.map { p ->
                                        buildJsonObject {
                                            put("code", p.code)
                                            put("label", p.label)
                                            put("order", p.order)
                                            put("session", p.session.name)
                                            put("start", p.startTime)
                                            put("end", p.endTime)
                                        }
                                    }
                                )
                            )
                            put(
                                "weekdays",
                                JsonArray(
                                    snap.weekdays.map { w ->
                                        buildJsonObject {
                                            put("code", w.code)
                                            put("label", w.label)
                                            put("seq", w.sequence)
                                            put("date", w.date.toString())
                                        }
                                    }
                                )
                            )
                            put(
                                "bookings",
                                JsonArray(
                                    snap.bookings.map { b ->
                                        buildJsonObject {
                                            put("id", b.id)
                                            put("roomId", b.roomId)
                                            put("date", b.date.toString())
                                            put("weekday", b.weekdayCode)
                                            put("periods", JsonArray(b.periodCodes.map(::JsonPrimitive)))
                                            b.startTime?.let { put("start", it) }
                                            b.endTime?.let { put("end", it) }
                                            put("title", b.title)
                                            put("unit", b.unitName)
                                            put("qty", b.quantity)
                                            put("type", b.type.wireValue)
                                            put("leave", b.isLeave)
                                            put("lecturer", b.lecturerName)
                                        }
                                    }
                                )
                            )
                        }
                    }
                )
            )
        }.toString()
        require(payload.length <= MAX_JSON_CHARS) { "Room schedule cache exceeded limit" }
        return payload
    }

    fun decode(raw: String): Map<String, RoomScheduleSnapshot> {
        require(raw.length <= MAX_JSON_CHARS) { "Room schedule cache exceeded limit" }
        val root = Json.parseToJsonElement(raw).jsonObject
        val result = linkedMapOf<String, RoomScheduleSnapshot>()
        root["entries"]?.jsonArray.orEmpty().take(32).forEach { element ->
            val obj = element.jsonObject
            val key = obj.s("key").ifBlank { return@forEach }
            val queryDate = parseDate(obj.s("date")) ?: return@forEach
            val dateFrom = parseDate(obj.s("dateFrom")) ?: queryDate
            val dateTo = parseDate(obj.s("dateTo")) ?: dateFrom
            val query = RoomScheduleQuery(
                view = RoomScheduleView.fromWire(obj.s("view")),
                building = RoomBuilding.fromCode(obj.s("building")),
                date = queryDate,
                roomId = obj.iOrNull("queryRoomId")
            )
            val rooms = obj["rooms"]?.jsonArray.orEmpty().mapNotNull { r ->
                val o = r.jsonObject
                val id = o.iOrNull("id") ?: return@mapNotNull null
                val code = o.s("code").ifBlank { return@mapNotNull null }
                RoomInfo(
                    id = id,
                    code = code,
                    name = o.s("name").ifBlank { code },
                    capacity = o.i("capacity"),
                    floor = o.s("floor"),
                    roomTypeCode = o.s("type"),
                    placeName = o.s("place")
                )
            }
            val periods = obj["periods"]?.jsonArray.orEmpty().mapNotNull { p ->
                val o = p.jsonObject
                val code = o.s("code").ifBlank { return@mapNotNull null }
                val order = o.s("order").toDoubleOrNull() ?: return@mapNotNull null
                val session = runCatching { RoomPeriodSession.valueOf(o.s("session")) }.getOrElse {
                    RoomPeriodSession.fromPeriod(code, order, "")
                }
                RoomPeriod(
                    code = code,
                    label = o.s("label").ifBlank { code },
                    order = order,
                    session = session,
                    startTime = o.s("start"),
                    endTime = o.s("end")
                )
            }
            val weekdays = obj["weekdays"]?.jsonArray.orEmpty().mapNotNull { w ->
                val o = w.jsonObject
                val date = parseDate(o.s("date")) ?: return@mapNotNull null
                RoomWeekday(
                    code = o.s("code"),
                    label = o.s("label"),
                    sequence = o.i("seq"),
                    date = date
                )
            }
            val bookings = obj["bookings"]?.jsonArray.orEmpty().mapNotNull { b ->
                val o = b.jsonObject
                val id = o.l("id")
                val roomId = o.i("roomId")
                val date = parseDate(o.s("date")) ?: return@mapNotNull null
                if (id <= 0 || roomId <= 0) return@mapNotNull null
                RoomBooking(
                    id = id,
                    roomId = roomId,
                    date = date,
                    weekdayCode = o.s("weekday"),
                    periodCodes = o["periods"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content },
                    startTime = o.sOrNull("start"),
                    endTime = o.sOrNull("end"),
                    title = o.s("title"),
                    unitName = o.s("unit"),
                    quantity = o.i("qty"),
                    type = RoomEventType.fromWire(o.s("type")),
                    isLeave = o.b("leave"),
                    lecturerName = o.s("lecturer")
                )
            }
            result[key] = RoomScheduleSnapshot(
                query = query,
                dateFrom = dateFrom,
                dateTo = dateTo,
                gridFrom = parseDate(obj.s("gridFrom")),
                gridTo = parseDate(obj.s("gridTo")),
                resolvedRoomId = obj.iOrNull("resolvedRoomId"),
                rooms = rooms,
                periods = periods,
                weekdays = weekdays,
                bookings = bookings,
                checkedAt = obj.l("checkedAt")
            )
        }
        return result
    }

    private fun parseDate(raw: String): LocalDate? = if (raw.length < 10) null else runCatching { LocalDate.parse(raw.take(10)) }.getOrNull()

    private fun JsonObject.s(key: String): String = (get(key) as? JsonPrimitive)?.contentOrNullOrEmpty().orEmpty()
    private fun JsonObject.sOrNull(key: String): String? = (get(key) as? JsonPrimitive)?.let { if (it.isString) it.content else null }
    private fun JsonObject.i(key: String): Int = s(key).toIntOrNull() ?: 0
    private fun JsonObject.iOrNull(key: String): Int? = s(key).toIntOrNull()
    private fun JsonObject.l(key: String): Long = s(key).toLongOrNull() ?: 0L
    private fun JsonObject.b(key: String): Boolean = s(key) == "true"

    private fun JsonPrimitive.contentOrNullOrEmpty(): String? = if (isString || content != "null") content else null
}
