package vn.edu.uit.mobile.schedule

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import vn.edu.uit.mobile.domain.FreeTimeBlockStorage
import vn.edu.uit.mobile.domain.PersonalTimeBlock

/** The schedule owns the scope. Only an explicit save writes the current draft list. */
class FreeTimePlanner(
    private val scope: CoroutineScope,
    private val storage: FreeTimeBlockStorage? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private val state = MutableStateFlow(FreeTimeState())
    val uiState = state.asStateFlow()
    private val storageLock = Mutex()
    private var owners: Set<String>? = null
    var opened = false
        private set

    fun onAccounts(ids: Set<String>) {
        val previous = owners
        if (previous == ids) return
        owners = ids.toSet()
        if (previous != null || opened) {
            reset(state.value.date, previous)
        }
    }

    fun open(date: LocalDate) {
        opened = true
        reset(date.toString())
    }

    fun close() {
        opened = false
        state.value = FreeTimeState(session = state.value.session + 1)
    }

    private fun reset(date: String, previous: Set<String>? = null) {
        val session = state.value.session + 1
        val changed = if (previous != null) PlannerMessage.ACCOUNTS_CHANGED else null
        state.value = FreeTimeState(date = date, session = session, busy = opened && storage != null, message = changed)
        val store = storage ?: return
        val ids = owners ?: return // Wait for the first account emission before reading private data.
        val load = opened
        scope.launch {
            storageLock.withLock {
                val cleared = previous == null || attempt { store.clear(previous) } != null
                if (!load || session != state.value.session) return@withLock
                val blocks = attempt { store.loadStrict(ids) }
                if (session != state.value.session) return@withLock
                state.value = state.value.copy(
                    busy = false,
                    canSaveOnDevice = blocks != null,
                    personal = blocks.orEmpty(),
                    message = when {
                        blocks == null -> PlannerMessage.LOAD_FAILED
                        !cleared -> PlannerMessage.CLEAR_FAILED
                        else -> changed
                    }
                )
            }
        }
    }

    fun saveOnDevice(expectedSession: Long) {
        val store = storage ?: return
        val ids = owners ?: return
        val current = state.value
        if (!editable(expectedSession) || !current.canSaveOnDevice || !current.dirty) return
        state.value = current.copy(busy = true, message = null)
        scope.launch {
            storageLock.withLock {
                if (state.value.session != expectedSession) return@withLock
                val saved = attempt { store.save(ids, current.personal) } != null
                if (state.value.session != expectedSession) return@withLock
                state.value = state.value.copy(
                    busy = false,
                    dirty = !saved,
                    message = if (saved) PlannerMessage.SAVED else PlannerMessage.SAVE_FAILED
                )
            }
        }
    }

    private suspend fun <T : Any> attempt(action: () -> T): T? = try {
        withContext(io) { action() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    fun date(value: String) {
        state.value = state.value.copy(date = value.take(10))
    }

    fun start(value: String) {
        state.value = state.value.copy(start = value.take(5))
    }

    fun end(value: String) {
        state.value = state.value.copy(end = value.take(5))
    }

    fun minimum(value: String) {
        state.value = state.value.copy(minimum = value.take(3))
    }

    fun buffer(value: String) {
        state.value = state.value.copy(buffer = value.take(3))
    }

    private fun editable(session: Long): Boolean = opened && state.value.session == session && !state.value.busy

    fun remove(session: Long, id: String) {
        if (!editable(session)) return
        changeBlocks(state.value.personal.filterNot { it.id == id })
    }

    fun submit(session: Long, draft: PersonalBlockDraft): PlannerMessage? {
        if (!editable(session)) return PlannerMessage.SESSION_CHANGED
        val blocks = state.value.personal
        if (draft.id == null && blocks.size >= PersonalTimeBlock.MAX_COUNT) return PlannerMessage.LIMIT
        if (draft.id != null && blocks.none { it.id == draft.id }) return PlannerMessage.SESSION_CHANGED
        val block = try {
            draft.validated()
        } catch (invalid: PlannerInputError) {
            return invalid.reason
        }
        changeBlocks(if (draft.id == null) blocks + block else blocks.map { if (it.id == draft.id) block else it })
        return null
    }

    private fun changeBlocks(blocks: List<PersonalTimeBlock>) {
        val current = state.value
        if (blocks == current.personal) return
        state.value = current.copy(
            personal = blocks,
            dirty = current.canSaveOnDevice,
            message = current.message?.takeIf { it == PlannerMessage.LOAD_FAILED || it == PlannerMessage.CLEAR_FAILED }
        )
    }
}
