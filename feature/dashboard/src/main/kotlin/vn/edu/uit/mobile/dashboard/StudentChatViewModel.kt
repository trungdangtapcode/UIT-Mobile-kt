package vn.edu.uit.mobile.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import vn.edu.uit.mobile.common.SessionExpiredException
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.StudentSection

enum class StudentChatProblem { CHANGED, UNAVAILABLE, CANCELLED, SENSITIVE, READ_ONLY, HEALTH }
data class StudentTurn(
    val id: Long,
    val question: String,
    val request: StudentQuestion,
    val at: Long,
    val records: List<StudentRecord>
)

data class StudentChatState(
    val students: List<StudentIdentity> = emptyList(),
    val grant: StudentGrant? = null,
    val settings: Boolean = false,
    val pending: String? = null,
    val turns: List<StudentTurn> = emptyList(),
    val busy: Boolean = false,
    val problem: StudentChatProblem? = null,
    val asOf: Long = 0
)

/** Private turns live only in this ViewModel and never enter the public chat store. */
class StudentChatViewModel(
    private val source: StudentContextSource,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 }
) : ViewModel() {
    private val mutable = MutableStateFlow(StudentChatState())
    val state = mutable.asStateFlow()
    private var generation = 0L
    private var work: Job? = null

    init {
        viewModelScope.launch {
            source.identities.collect { students ->
                val current = mutable.value
                val lostOwner = current.grant != null && current.grant.owner !in students
                val pendingAccountChange = current.grant == null && current.pending != null && current.students.isNotEmpty() && current.students != students
                if (lostOwner || pendingAccountChange) {
                    cancelRead()
                    mutable.value = StudentChatState(students = students, settings = true, problem = StudentChatProblem.CHANGED)
                } else {
                    mutable.update { it.copy(students = students) }
                }
            }
        }
    }

    fun recheckAge() {
        mutable.update { if (it.turns.isEmpty()) it else it.copy(asOf = now()) }
    }

    fun settings(show: Boolean) {
        if (show) stop()
        mutable.update { it.copy(settings = show, pending = if (show) it.pending else null, problem = null) }
    }

    fun grant(owner: StudentIdentity, sections: Set<StudentSection>) {
        val old = mutable.value
        if (owner !in old.students || sections.isEmpty() || !owner.sections.containsAll(sections)) return
        val sameOwner = old.grant == null || owner == old.grant.owner
        val pending = old.pending.takeIf { sameOwner }
        cancelRead()
        val grant = StudentGrant(owner, sections.toSet(), generation)
        val retain = sameOwner && old.grant?.enabled == grant.enabled
        mutable.value = StudentChatState(old.students, grant, turns = if (retain) old.turns else emptyList(), asOf = now())
        pending?.let { load(it, StudentQuestions.parse(it, old.turns.lastOrNull()?.request), false) }
    }

    fun revoke() {
        cancelRead()
        mutable.value = StudentChatState(students = state.value.students, settings = true)
    }

    fun clear() {
        cancelRead()
        mutable.update { it.copy(turns = emptyList(), problem = null, pending = null, busy = false) }
    }

    fun stop() {
        if (mutable.value.busy) {
            cancelRead()
            mutable.update { it.copy(busy = false, problem = StudentChatProblem.CANCELLED) }
        }
    }

    private fun cancelRead() {
        generation++
        work?.cancel()
        work = null
    }

    fun ask(question: String) {
        if (question.isBlank() || question.length > 1200 || state.value.busy) return
        val request = StudentQuestions.parse(question, state.value.turns.lastOrNull()?.request)
        val advice = when (request.kind) {
            StudentQuestionKind.SENSITIVE_INPUT -> StudentChatProblem.SENSITIVE
            StudentQuestionKind.READ_ONLY -> StudentChatProblem.READ_ONLY
            StudentQuestionKind.HEALTH_APPOINTMENT -> StudentChatProblem.HEALTH
            else -> null
        }
        if (advice != null) {
            mutable.update { it.copy(problem = advice, pending = null) }
            return
        }
        load(question.trim(), request, false)
    }

    fun selectTerm(id: Long, name: String) {
        mutable.update { state ->
            val turn = state.turns.singleOrNull { it.id == id } ?: return@update state
            val report = turn.records.filterIsInstance<StudentRecord.Grades>().singleOrNull() ?: return@update state
            if (report.transcript.semesters.count { it.semesterName == name } != 1) return@update state
            state.copy(turns = state.turns.map { if (it.id == id) it.copy(request = it.request.copy(selectedTerm = name)) else it })
        }
    }

    fun refresh(turn: StudentTurn) {
        if (!state.value.busy && turn in state.value.turns) load(turn.question, turn.request, true)
    }

    private fun load(question: String, request: StudentQuestion, refresh: Boolean) {
        val grant = state.value.grant
        if (grant == null || !grant.enabled.containsAll(request.sections)) {
            mutable.update { it.copy(settings = true, pending = question, problem = null) }
            return
        }
        cancelRead()
        val serial = generation
        mutable.update { it.copy(busy = true, pending = null, problem = null) }
        work = viewModelScope.launch {
            try {
                val at = now()
                val window = StudentWindow.of(request.period, at)
                val records = request.sections.map { section ->
                    ensureActive()
                    check(serial == generation && grant == state.value.grant)
                    source.read(grant, section, window, refresh).also { check(it.origin.section == section) }
                }
                ensureActive()
                val owners = source.identities.first()
                ensureActive()
                if (serial != generation || grant != state.value.grant) return@launch
                if (grant.owner !in owners) throw SessionExpiredException()
                val result = StudentTurn(serial, question, request, at, records)
                mutable.update { it.copy(turns = (it.turns + result).takeLast(AssistantRules.TURNS), pending = null, problem = null, asOf = now()) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SessionExpiredException) {
                if (serial == generation) mutable.value = StudentChatState(students = state.value.students, settings = true, problem = StudentChatProblem.CHANGED)
            } catch (_: Exception) {
                if (serial == generation) mutable.update { it.copy(problem = StudentChatProblem.UNAVAILABLE, pending = question) }
            } finally {
                if (serial == generation) mutable.update { it.copy(busy = false) }
            }
        }
    }
}
