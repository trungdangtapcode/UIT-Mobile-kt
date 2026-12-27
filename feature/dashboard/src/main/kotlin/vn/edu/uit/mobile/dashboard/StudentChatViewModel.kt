package vn.edu.uit.mobile.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.math.BigDecimal
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import vn.edu.uit.mobile.common.SessionExpiredException
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.StudentSection

enum class StudentChatProblem { CHANGED, UNAVAILABLE, CANCELLED, SENSITIVE, READ_ONLY, HEALTH }
internal fun String.asScore(): BigDecimal? = replace(',', '.').toBigDecimalOrNull()?.takeIf {
    it.scale() in 0..2 && it >= BigDecimal.ZERO && it <= BigDecimal.TEN
}

/** Raw text stays in this conversation, including in-progress edits such as a decimal comma. */
data class GradeDraft(val target: String, val strict: Boolean, val estimates: Map<String, String>? = null)

data class StudentTurn(
    val id: Long,
    val question: String,
    val request: StudentQuestion,
    val at: Long,
    val records: List<StudentRecord>,
    val draft: GradeDraft? = null
) {
    val context: StudentQuestion get() = draft?.let { request.copy(target = it.target.asScore(), strict = it.strict) } ?: request

    private fun scenarioIdentity(): Pair<String, String>? {
        val grades = records.filterIsInstance<StudentRecord.Grades>().singleOrNull() ?: return null
        val term = StudentGrades.selectTerm(grades.transcript.semesters, request, at) ?: return null
        return grades.origin.version to term.semesterName
    }

    fun follow(previous: StudentTurn?, refresh: Boolean): StudentTurn {
        if (previous == null || StudentSection.GRADES !in request.sections || StudentSection.GRADES !in previous.request.sections) return this
        val identity = scenarioIdentity()
        if (identity == null || identity != previous.scenarioIdentity()) {
            // Only explicit values from this question survive a change of term or snapshot.
            val explicit = StudentQuestions.parse(question)
            return copy(request = request.copy(target = explicit.target, strict = explicit.strict, assumedScore = explicit.assumedScore))
        }
        val prior = previous.draft ?: return this
        if (refresh) return copy(draft = prior)
        if (request.kind in setOf(StudentQuestionKind.MAXIMUM, StudentQuestionKind.FIX_HEAVIEST)) return this
        return copy(draft = GradeDraft(request.target?.toPlainString().orEmpty(), request.strict, prior.estimates))
    }
}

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
        pending?.let { ask(it) }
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
        val request = StudentQuestions.parse(question, state.value.turns.lastOrNull()?.context)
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

    fun editScenario(id: Long, draft: GradeDraft) {
        mutable.update { state ->
            if (state.busy || state.grant?.enabled?.contains(StudentSection.GRADES) != true) return@update state
            state.copy(
                turns = state.turns.map {
                    if (it.id == id && StudentSection.GRADES in it.request.sections) it.copy(draft = draft) else it
                }
            )
        }
    }

    fun selectTerm(id: Long, name: String) {
        mutable.update { state ->
            val turn = state.turns.singleOrNull { it.id == id } ?: return@update state
            val report = turn.records.filterIsInstance<StudentRecord.Grades>().singleOrNull() ?: return@update state
            if (report.transcript.semesters.count { it.semesterName == name } != 1) return@update state
            val current = StudentGrades.selectTerm(report.transcript.semesters, turn.request, turn.at)
            if (current?.semesterName == name && turn.request.selectedTerm == name) return@update state
            val selection = if (current == null || current.semesterName == name) {
                turn.copy(request = turn.request.copy(selectedTerm = name))
            } else {
                val explicit = StudentQuestions.parse(turn.question)
                turn.copy(request = turn.request.copy(selectedTerm = name, target = explicit.target, strict = explicit.strict, assumedScore = explicit.assumedScore), draft = null)
            }
            state.copy(turns = state.turns.map { if (it.id == id) selection else it })
        }
    }

    fun refresh(turn: StudentTurn) {
        if (!state.value.busy && turn in state.value.turns) load(turn.question, turn.request, true, turn)
    }

    private fun load(question: String, request: StudentQuestion, refresh: Boolean, previous: StudentTurn? = state.value.turns.lastOrNull()) {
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
                val result = StudentTurn(serial, question, request, at, records).follow(previous, refresh)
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
