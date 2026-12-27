package vn.edu.uit.mobile

import android.app.Application
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.edu.uit.mobile.common.SessionExpiredException
import vn.edu.uit.mobile.dashboard.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class StudentChatViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val grades = setOf(StudentSection.GRADES)
    private val first = StudentIdentity("one", "First", StudentSection.entries.toSet(), "session1")
    private val second = StudentIdentity("two", "Second", grades, "session2")
    private val source = object : StudentContextSource {
        override val identities = MutableStateFlow(listOf(first, second))
        val requests = mutableListOf<Triple<String, StudentSection, Boolean>>()
        var wait: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        override suspend fun read(grant: StudentGrant, section: StudentSection, window: StudentWindow, refresh: Boolean): StudentRecord {
            check(section in grant.enabled)
            requests += Triple(grant.owner.key, section, refresh)
            failure?.let { throw it }
            // The transport might still complete after cancellation.
            wait?.let { withContext(NonCancellable) { it.await() } }
            val origin = StudentProvenance(section, "test", "test", 42, grant.owner.revision)
            return when (section) {
                StudentSection.GRADES -> StudentRecord.Grades(origin, AcademicTranscript(cumulativeGpa = if (grant.owner == first) 7.0 else 8.0))
                StudentSection.DEADLINES -> StudentRecord.Deadlines(origin, emptyList())
                StudentSection.TIMETABLE -> StudentRecord.Timetable(origin, emptyList())
                StudentSection.TUITION -> StudentRecord.Tuition(origin, emptyList())
            }
        }
    }
    private var clock = 1800000000L
    private lateinit var vm: StudentChatViewModel

    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
        vm = StudentChatViewModel(source) { clock }
        store.put("student", vm)
        dispatcher.scheduler.runCurrent()
    }

    @After fun cleanup() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test fun askFromPublicComposerWaitsForConsentAndReadsOnlyTheSelectedCategory() = runTest(dispatcher) {
        vm.ask("What is my GPA?")
        runCurrent()
        assertTrue(vm.state.value.settings)
        assertTrue(source.requests.isEmpty())
        vm.grant(first, grades)
        runCurrent()
        val turn = vm.state.value.turns.single()
        assertEquals(7.0, (turn.records.single() as StudentRecord.Grades).transcript.cumulativeGpa!!, 0.0)
        assertEquals(listOf(Triple("one", StudentSection.GRADES, false)), source.requests)
        vm.refresh(turn)
        runCurrent()
        assertTrue(source.requests.last().third)
        vm.ask("Deadline this week?")
        assertTrue(vm.state.value.settings)
        vm.grant(first, grades + StudentSection.DEADLINES)
        runCurrent()
        assertEquals(StudentQuestionKind.DEADLINES, vm.state.value.turns.single().request.kind)
        assertFalse(source.requests.last().third)
        vm.ask("Next week?")
        runCurrent()
        assertEquals(StudentPeriod.NEXT_WEEK, vm.state.value.turns.last().request.period)
        vm.grant(second, grades)
        assertTrue(vm.state.value.turns.isEmpty())
        vm.refresh(turn)
        runCurrent()
        assertEquals(4, source.requests.size)
        vm.ask("GPA")
        runCurrent()
        val data = vm.state.value.turns.single().records.single() as StudentRecord.Grades
        assertEquals(8.0, data.transcript.cumulativeGpa!!, 0.0)
        assertEquals(second.revision, data.origin.version)
    }

    @Test fun revokeDuringCombinedReadStopsTheSecondCategoryAndClearsHistory() = runTest(dispatcher) {
        vm.grant(first, first.sections)
        vm.ask("GPA")
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        source.wait = gate
        vm.ask("My schedule and deadlines")
        runCurrent()
        assertTrue(vm.state.value.busy)
        vm.revoke()
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(StudentSection.GRADES, StudentSection.TIMETABLE), source.requests.map { it.second })
        assertEquals(StudentChatState(students = listOf(first, second), settings = true), vm.state.value)
    }

    @Test fun resumingReevaluatesAgeWithoutReplayingTheQuestionOrMovingItsWindow() = runTest(dispatcher) {
        vm.grant(first, grades)
        vm.ask("GPA")
        runCurrent()
        val turn = vm.state.value.turns.single()
        assertEquals(clock, vm.state.value.asOf)
        clock += 86401
        vm.recheckAge()
        assertEquals(clock, vm.state.value.asOf)
        assertEquals(turn, vm.state.value.turns.single())
        assertEquals(1, source.requests.size)
    }

    @Test fun accountSwitchIgnoresAnOldResultEvenAfterTheNewAnswerIsReady() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        source.wait = gate
        vm.grant(first, grades)
        vm.ask("GPA")
        runCurrent()
        vm.grant(second, grades)
        source.wait = null
        vm.ask("GPA")
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals("session2", vm.state.value.turns.single().records.single().origin.version)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.pending)
    }

    @Test fun removalOrReauthenticationDestroysPrivateTurnsIncludingPendingDrafts() = runTest(dispatcher) {
        vm.grant(first, grades)
        vm.ask("GPA")
        runCurrent()
        vm.ask("My tuition")
        assertNotNull(vm.state.value.pending)
        source.identities.value = listOf(first.copy(revision = "replaced"), second)
        runCurrent()
        assertNull(vm.state.value.grant)
        assertNull(vm.state.value.pending)
        assertTrue(vm.state.value.turns.isEmpty())
        assertEquals(StudentChatProblem.CHANGED, vm.state.value.problem)
        vm.ask("My GPA")
        source.identities.value = listOf(second)
        runCurrent()
        assertNull(vm.state.value.pending)
        vm.grant(second, grades)
        runCurrent()
        assertEquals(1, source.requests.size)
    }

    @Test fun healthAndMutationQuestionsNeverNeedAnAccountOrReadStudentSources() = runTest(dispatcher) {
        vm.ask("My health appointment")
        assertEquals(StudentChatProblem.HEALTH, vm.state.value.problem)
        vm.ask("Pay my tuition for me")
        assertEquals(StudentChatProblem.READ_ONLY, vm.state.value.problem)
        vm.ask("My student id is 00000000")
        assertEquals(StudentChatProblem.SENSITIVE, vm.state.value.problem)
        assertNull(vm.state.value.pending)
        assertTrue(vm.state.value.turns.isEmpty())
        assertTrue(source.requests.isEmpty())
        assertFalse(vm.state.value.toString().contains("00000000"))
    }

    @Test fun errorsAreSanitizedAndCancellationNeverPublishesLateWork() = runTest(dispatcher) {
        vm.grant(first, grades)
        source.failure = IllegalArgumentException("confidential")
        vm.ask("My GPA")
        runCurrent()
        assertEquals(StudentChatProblem.UNAVAILABLE, vm.state.value.problem)
        assertFalse(vm.state.value.toString().contains("confidential"))
        source.failure = SessionExpiredException()
        vm.ask("My GPA")
        runCurrent()
        assertEquals(StudentChatProblem.CHANGED, vm.state.value.problem)
        assertNull(vm.state.value.grant)
        source.failure = null
        val gate = CompletableDeferred<Unit>()
        source.wait = gate
        vm.grant(first, grades)
        vm.ask("My GPA")
        runCurrent()
        vm.stop()
        gate.complete(Unit)
        runCurrent()
        assertFalse(vm.state.value.busy)
        assertTrue(vm.state.value.turns.isEmpty())
        assertEquals(StudentChatProblem.CANCELLED, vm.state.value.problem)
    }
}
