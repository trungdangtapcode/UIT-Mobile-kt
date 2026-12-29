package vn.edu.uit.mobile.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*

sealed interface SearchProblem {
    data object Unavailable : SearchProblem
    data object OpenFailed : SearchProblem
    data class DownloadFailed(val error: AppError) : SearchProblem
}

data class WorkspaceSearchState(val hits: List<WorkspaceSearchHit> = emptyList(), val query: String = "", val selected: String? = null, val busy: Boolean = false, val problem: SearchProblem? = null, val unownedNotices: Boolean = false)
data class WorkspaceSearchFile(val path: String, val key: String, val generation: Int, val course: Course? = null, val file: CourseFile? = null)
class WorkspaceSearchViewModel(private val repository: PortalRepository, accounts: AccountRepository) : ViewModel() {
    private val state = MutableStateFlow(WorkspaceSearchState())
    val uiState = state.asStateFlow()
    private val effects = Channel<WorkspaceSearchFile>(Channel.BUFFERED)
    val files = effects.receiveAsFlow()
    private var download: Job? = null
    private var epoch = 0
    init {
        viewModelScope.launch {
            combine(repository.snapshot, accounts.accounts) { snapshot, owners -> snapshot to owners }.collect { (snapshot, owners) ->
                val hits = SearchWorkspaceUseCase().index(snapshot, owners)
                val selected = state.value.selected
                val removed = selected != null && hits.none { it.key == selected }
                if (removed) {
                    epoch++
                    download?.cancel()
                }
                state.value = state.value.copy(hits = hits, selected = selected?.takeUnless { removed }, busy = state.value.busy && !removed, problem = if (removed) SearchProblem.Unavailable else state.value.problem, unownedNotices = snapshot.daaSearchSources.isEmpty() && (snapshot.notices.isNotEmpty() || snapshot.announcements.isNotEmpty()))
            }
        }
    }
    fun canOpen(file: WorkspaceSearchFile) = file.generation == epoch && state.value.selected == file.key && state.value.hits.any { it.key == file.key }
    fun query(value: String) {
        state.value = state.value.copy(query = value.take(120), problem = null)
    }
    fun open(key: String) {
        if (!state.value.busy && state.value.hits.any { it.key == key }) state.value = state.value.copy(selected = key, problem = null)
    }
    fun back() {
        epoch++
        download?.cancel()
        state.value = state.value.copy(selected = null, busy = false)
    }
    fun close() {
        back()
        state.value = state.value.copy(query = "", problem = null)
    }
    fun download(file: CourseFile) {
        val hit = state.value.hits.firstOrNull { it.key == state.value.selected } ?: return
        val course = hit.course ?: return
        val allowed = listOfNotNull(hit.file) + hit.module?.files.orEmpty() + hit.assignment?.files.orEmpty()
        if (state.value.busy || file !in allowed) return
        val expected = ++epoch
        state.value = state.value.copy(busy = true, problem = null)
        download = viewModelScope.launch {
            try {
                when (val result = repository.download(course, file)) {
                    is AppResult.Success -> {
                        currentCoroutineContext().ensureActive()
                        if (epoch == expected && state.value.hits.any { it.key == hit.key }) effects.send(WorkspaceSearchFile(result.data.path, hit.key, expected, course, file))
                    }
                    is AppResult.Failure -> if (epoch == expected) state.value = state.value.copy(problem = SearchProblem.DownloadFailed(result.error))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (epoch == expected) state.value = state.value.copy(problem = SearchProblem.OpenFailed)
            } finally {
                if (epoch == expected) state.value = state.value.copy(busy = false)
            }
        }
    }
}
