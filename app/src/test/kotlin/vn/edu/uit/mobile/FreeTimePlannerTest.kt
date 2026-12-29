package vn.edu.uit.mobile

import kotlinx.coroutines.test.*
import kotlinx.datetime.LocalDate
import org.junit.Assert.*
import org.junit.Test
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.schedule.*

class FreeTimePlannerTest {
    private val day = LocalDate(2026, 10, 26)

    private fun FreeTimePlanner.add(title: String, start: String, end: String) = submit(uiState.value.session, PersonalBlockDraft("$day", title, start, end))

    @Test fun personalBlocksAreExplicitDraftsThatClearWhenThePlannerCloses() {
        val planner = FreeTimePlanner(TestScope())
        planner.open(day)
        assertTrue(planner.uiState.value.personal.isEmpty())
        assertNull(planner.add("Lunch and travel", "12:00", "13:00"))
        val block = planner.uiState.value.personal.single()
        assertEquals("Lunch and travel", block.title)
        assertTrue(block.end > block.start)
        planner.remove(planner.uiState.value.session, block.id)
        assertTrue(planner.uiState.value.personal.isEmpty())
        planner.add("Draft", "12:00", "13:00")
        planner.close()
        assertTrue(planner.uiState.value.personal.isEmpty())
    }

    @Test fun accountChangesClearDraftsWhileOrdinaryRefreshesPreserveThem() {
        val planner = FreeTimePlanner(TestScope())
        planner.onAccounts(setOf("one", "calendar-only"))
        planner.open(day)
        planner.add("Draft", "12:00", "13:00")
        planner.onAccounts(setOf("one", "calendar-only"))
        assertEquals(1, planner.uiState.value.personal.size)
        planner.onAccounts(setOf("one"))
        assertTrue(planner.uiState.value.personal.isEmpty())
        assertNotNull(planner.uiState.value.message)
    }

    @Test fun invalidTimesAndTheBlockLimitReturnErrorsWithoutAddingDrafts() {
        val planner = FreeTimePlanner(TestScope())
        planner.open(day)
        assertNotNull(planner.add("Overnight", "23:00", "01:00"))
        assertNotNull(planner.add("Bad", "24:00", "25:00"))
        assertNotNull(planner.add("", "12:00", "13:00"))
        repeat(10) { assertNull(planner.add("Draft $it", "12:00", "13:00")) }
        assertNotNull(planner.add("Limit", "12:00", "13:00"))
        assertEquals(10, planner.uiState.value.personal.size)
    }

    @Test fun aStaleFormCannotAddPrivateTextAfterItsAccountSessionWasReset() {
        val planner = FreeTimePlanner(TestScope())
        planner.onAccounts(setOf("one", "calendar-only"))
        planner.open(day)
        val formSession = planner.uiState.value.session
        planner.onAccounts(setOf("one"))
        assertNotNull(planner.submit(formSession, PersonalBlockDraft("$day", "Private stale draft")))
        assertTrue(planner.uiState.value.personal.isEmpty())
    }

    @Test fun typedSettingsValidateBeforeTheyCanProduceCandidateGaps() {
        for (state in listOf(FreeTimeState(date = "invalid"), FreeTimeState(date = "2026-02-30"), FreeTimeState(start = "25:00"), FreeTimeState(minimum = "abc"))) {
            assertTrue(runCatching { state.options() }.isFailure)
        }
        val options = FreeTimeState(date = "$day", start = "07:00", end = "20:00", minimum = "30", buffer = "10").options()
        assertEquals(day, options.date)
        assertEquals(30, options.minimumMinutes)
        assertEquals(10, options.bufferMinutes)
    }

    private class Blocks : FreeTimeBlockStorage {
        val saved = mutableMapOf<Set<String>, List<PersonalTimeBlock>>()
        var failRead = false
        var failWrite = false
        var beforeWrite: (() -> Unit)? = null
        override fun load(accountIds: Set<String>): List<PersonalTimeBlock> {
            check(!failRead)
            return saved[accountIds].orEmpty()
        }
        override fun save(accountIds: Set<String>, blocks: List<PersonalTimeBlock>) {
            beforeWrite?.invoke()
            check(!failWrite)
            saved[accountIds] = blocks
        }
        override fun clear(accountIds: Set<String>) {
            saved.remove(accountIds)
        }
    }

    @Test fun savedPersonalBlocksRestoreWhenReopenedAndClearOnAccountChange() = runTest {
        val store = Blocks()
        val planner = FreeTimePlanner(this, store, StandardTestDispatcher(testScheduler))
        planner.onAccounts(setOf("one"))
        planner.open(day)
        testScheduler.advanceUntilIdle()
        assertNull(planner.add("Gym", "17:00", "18:00"))
        assertTrue(planner.uiState.value.dirty)
        planner.saveOnDevice(planner.uiState.value.session)
        testScheduler.advanceUntilIdle()
        assertFalse(planner.uiState.value.dirty)
        planner.close()
        planner.open(day)
        testScheduler.advanceUntilIdle()
        assertEquals("Gym", planner.uiState.value.personal.single().title)
        planner.onAccounts(setOf("two"))
        testScheduler.advanceUntilIdle()
        assertTrue(planner.uiState.value.personal.isEmpty())
        assertTrue(store.load(setOf("one")).isEmpty())
    }

    @Test fun editingAnExistingBlockWorksAtCapacityAndPreservesItsDateAndId() {
        val planner = FreeTimePlanner(TestScope())
        planner.open(day)
        repeat(PersonalTimeBlock.MAX_COUNT) { planner.add("Block $it", "12:00", "13:00") }
        val first = planner.uiState.value.personal.first()
        planner.date("2026-12-09")
        val session = planner.uiState.value.session
        val changed = PersonalBlockDraft("$day", " Lunch ", "11:30", "13:30", first.id)
        assertEquals(PlannerMessage.DATE, planner.submit(session, changed.copy(date = "2026-02-30")))
        assertEquals(PlannerMessage.BLOCK_ORDER, planner.submit(session, changed.copy(end = "11:30")))
        assertEquals(first, planner.uiState.value.personal.first())
        assertNull(planner.submit(session, changed))
        val edited = planner.uiState.value.personal.first()
        assertEquals(first.id, edited.id)
        assertEquals(first.start - 30 * 60, edited.start)
        assertEquals(first.end + 30 * 60, edited.end)
        assertEquals("Lunch", edited.title)
        assertEquals(PersonalTimeBlock.MAX_COUNT, planner.uiState.value.personal.size)
        planner.remove(session, first.id)
        assertEquals(PlannerMessage.SESSION_CHANGED, planner.submit(session, changed))
        assertEquals(PersonalTimeBlock.MAX_COUNT - 1, planner.uiState.value.personal.size)
    }

    @Test fun failedPersistenceDoesNotOverwriteSavedDataAndCanBeRetried() = runTest {
        val store = Blocks()
        val planner = FreeTimePlanner(this, store, StandardTestDispatcher(testScheduler))
        planner.open(day)
        assertTrue(planner.uiState.value.busy)
        planner.onAccounts(emptySet())
        testScheduler.advanceUntilIdle()
        val session = planner.uiState.value.session
        planner.add("Lunch", "12:00", "13:00")
        store.failWrite = true
        planner.saveOnDevice(session)
        assertTrue(planner.uiState.value.busy)
        testScheduler.advanceUntilIdle()
        assertTrue(planner.uiState.value.dirty)
        assertEquals(PlannerMessage.SAVE_FAILED, planner.uiState.value.message)
        store.failWrite = false
        planner.saveOnDevice(session)
        testScheduler.advanceUntilIdle()
        assertEquals(PlannerMessage.SAVED, planner.uiState.value.message)
        store.failRead = true
        planner.open(day)
        testScheduler.advanceUntilIdle()
        assertEquals(PlannerMessage.LOAD_FAILED, planner.uiState.value.message)
        assertFalse(planner.uiState.value.canSaveOnDevice)
        planner.add("Do not overwrite lunch", "11:00", "12:00")
        planner.saveOnDevice(planner.uiState.value.session)
        testScheduler.advanceUntilIdle()
        store.failRead = false
        assertEquals("Lunch", store.load(emptySet()).single().title)
    }

    @Test fun aLateSaveCannotReappearAfterAnAccountChange() = runTest {
        val store = Blocks()
        val planner = FreeTimePlanner(this, store, StandardTestDispatcher(testScheduler))
        planner.onAccounts(setOf("old"))
        planner.open(day)
        testScheduler.advanceUntilIdle()
        val old = planner.uiState.value.session
        planner.add("Old account", "12:00", "13:00")
        store.beforeWrite = { planner.onAccounts(setOf("next")) }
        planner.saveOnDevice(old)
        testScheduler.advanceUntilIdle()
        assertTrue(store.saved.isEmpty())
        assertTrue(planner.uiState.value.personal.isEmpty())
        assertEquals(PlannerMessage.ACCOUNTS_CHANGED, planner.uiState.value.message)
        val current = planner.uiState.value.session
        planner.add("New account", "12:00", "13:00")
        val id = planner.uiState.value.personal.single().id
        planner.remove(old, id)
        planner.saveOnDevice(old)
        testScheduler.advanceUntilIdle()
        assertEquals("New account", planner.uiState.value.personal.single().title)
        assertTrue(store.saved.isEmpty())
        assertNotEquals(old, current)
    }
}
