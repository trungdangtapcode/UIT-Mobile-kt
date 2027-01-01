package vn.edu.uit.mobile.data

import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.edu.uit.mobile.common.AppError
import vn.edu.uit.mobile.daa.RoomScheduleRemote
import vn.edu.uit.mobile.domain.RoomBooking
import vn.edu.uit.mobile.domain.RoomBuilding
import vn.edu.uit.mobile.domain.RoomEventType
import vn.edu.uit.mobile.domain.RoomInfo
import vn.edu.uit.mobile.domain.RoomPeriod
import vn.edu.uit.mobile.domain.RoomPeriodSession
import vn.edu.uit.mobile.domain.RoomScheduleQuery
import vn.edu.uit.mobile.domain.RoomScheduleSnapshot
import vn.edu.uit.mobile.domain.RoomScheduleView
import vn.edu.uit.mobile.domain.RoomWeekday

@OptIn(ExperimentalCoroutinesApi::class)
class RoomScheduleRepositoryTest {
    private class MemoryStorage : StudyStorage {
        private val map = linkedMapOf<String, String>()
        override fun read(key: String): String? = map[key]
        override fun write(key: String, value: String) {
            map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
        override fun removeAccount(accountId: String) = Unit
    }

    private fun sampleSnapshot(query: RoomScheduleQuery, checkedAt: Long, roomId: Int? = 101): RoomScheduleSnapshot = RoomScheduleSnapshot(
        query = query,
        dateFrom = query.date,
        dateTo = query.date,
        resolvedRoomId = roomId,
        rooms = listOf(RoomInfo(101, "B1.02", "B1.02", 80, "1", "LT", "Nhà B")),
        periods = listOf(RoomPeriod("first", "Tiết 1", 1.0, RoomPeriodSession.MORNING, "07:30", "08:15")),
        weekdays = listOf(RoomWeekday("wednesday", "Thứ tư", 3, query.date)),
        bookings = listOf(
            RoomBooking(
                id = checkedAt,
                roomId = 101,
                date = query.date,
                weekdayCode = "wednesday",
                periodCodes = listOf("first"),
                title = "Mobile App Dev",
                unitName = "SE114.Q21",
                quantity = 50,
                type = RoomEventType.TIMETABLE
            )
        ),
        checkedAt = checkedAt
    )

    @Test
    fun loadCachesOfflinePreservesSnapshotOnErrorAndRefreshesOnDemand() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = MemoryStorage()
        var currentTime = 1_000_000L
        var remoteCalls = 0
        var shouldFail = false
        val remote = RoomScheduleRemote { query, checkedAt ->
            remoteCalls++
            if (shouldFail) throw IOException("offline")
            sampleSnapshot(query, checkedAt)
        }

        val repo = LocalRoomScheduleRepository(remote, storage, dispatcher) { currentTime }
        val query = RoomScheduleQuery(RoomScheduleView.DAY, RoomBuilding.B, LocalDate(2026, 12, 30))

        repo.load(query)
        assertEquals(1, remoteCalls)
        assertEquals(1_000_000L, repo.state.value.currentSnapshot?.checkedAt)
        assertFalse(repo.state.value.loading)

        // Fresh cache hit within TTL avoids extra remote call.
        currentTime += 60L
        repo.load(query)
        assertEquals(1, remoteCalls)

        // Cold restart reads snapshot offline from storage without hitting network.
        val coldRepo = LocalRoomScheduleRepository(remote, storage, dispatcher) { currentTime }
        coldRepo.initialize()
        coldRepo.load(query)
        assertEquals(1, remoteCalls)
        assertNotNull(coldRepo.state.value.currentSnapshot)

        // Forced failure keeps cached snapshot and sets error.
        shouldFail = true
        currentTime += 5L
        coldRepo.refresh()
        assertEquals(2, remoteCalls)
        assertEquals(AppError.NetworkOffline, coldRepo.state.value.error)
        assertNotNull(coldRepo.state.value.currentSnapshot)

        // Clear wipes memory and persistent storage.
        coldRepo.clear()
        assertNull(coldRepo.state.value.currentSnapshot)
        assertTrue(coldRepo.state.value.snapshots.isEmpty())
    }

    @Test
    fun evictsOldestSnapshotsBeyondBound() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = MemoryStorage()
        var currentTime = 1_000L
        val remote = RoomScheduleRemote { query, checkedAt -> sampleSnapshot(query, checkedAt) }
        val repo = LocalRoomScheduleRepository(remote, storage, dispatcher) { currentTime }

        repeat(22) { index ->
            currentTime += 10L
            val date = LocalDate(2026, 12, 1 + index)
            repo.load(RoomScheduleQuery(RoomScheduleView.DAY, RoomBuilding.A, date))
        }

        assertEquals(18, repo.state.value.snapshots.size)
        assertNull(repo.state.value.snapshots["day:A:2026-12-01"])
        assertNotNull(repo.state.value.snapshots["day:A:2026-12-22"])
    }
}
