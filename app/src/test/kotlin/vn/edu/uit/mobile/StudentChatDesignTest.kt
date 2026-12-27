package vn.edu.uit.mobile

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelStore
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.edu.uit.mobile.academic.AcademicContent
import vn.edu.uit.mobile.academic.AcademicState
import vn.edu.uit.mobile.common.dateAt
import vn.edu.uit.mobile.dashboard.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*

/** Local layout and interaction fixtures. Never record a real student account. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-rVN-w390dp-h844dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class StudentChatDesignTest {
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()
    private val at = dateAt(LocalDate(2026, 12, 21), LocalTime(14, 0))
    private val owner = StudentIdentity("test", "Test Student", StudentSection.entries.toSet(), "rev")
    private var multipleTerms = false
    private var extraPendingCourse = false
    private var summaryOnly = false
    private var version = "fixture"
    private var privateReads = 0
    private var publicSends = 0
    private var callsToAccounts = 0
    private val source = object : StudentContextSource {
        override val identities = MutableStateFlow(listOf(owner))
        override suspend fun read(grant: StudentGrant, section: StudentSection, window: StudentWindow, refresh: Boolean): StudentRecord {
            check(owner == grant.owner && section in grant.enabled)
            privateReads++
            val origin = StudentProvenance(section, "/api/sinh-vien/bang-diem", "bySemester", at - 120, version)
            return when (section) {
                StudentSection.GRADES -> {
                    val courses = mutableListOf(
                        CourseGradeRow("TEST1", "Course one", 3, 8.0, 8.0, null, 8.0, 8.0, "normal"),
                        CourseGradeRow("TEST2", "Course two", 4, 9.0, 8.0, null, null, null, "normal", weights = GradeWeights(20, 30, 0, 50))
                    )
                    if (extraPendingCourse) courses += CourseGradeRow("TEST3", "Course three", 2, null, null, null, null, null, "normal")
                    val semester = SemesterGradeSummary("HK1 · 2026-2027", 8.0, courses.sumOf { it.credits }, 3, courses, "2026-2027", "semester_1")
                    val terms = if (multipleTerms) listOf(semester, semester.copy(semesterName = "HK2 · 2026-2027", termKey = "semester_2")) else listOf(semester)
                    val transcript = AcademicTranscript(terms, 8.25, 3, overallGpa = 8.1, semesterRowsMissing = summaryOnly, retainedRowsAt = if (summaryOnly) at - 86400 else null)
                    StudentRecord.Grades(origin.copy(partial = summaryOnly), transcript)
                }
                StudentSection.DEADLINES -> StudentRecord.Deadlines(
                    origin.copy(lastSuccessAt = at - 90000, failure = ServiceFailureKind.SIGN_IN, partial = true),
                    listOf(DueTask("Test deadline", at + 300, "TEST1", null, false, true), DueTask("Submitted", at + 400, "TEST2", true, false, false))
                )
                StudentSection.TIMETABLE -> StudentRecord.Timetable(origin.copy(lastSuccessAt = 0), emptyList())
                StudentSection.TUITION -> StudentRecord.Tuition(origin, emptyList())
            }
        }
    }
    private lateinit var vm: StudentChatViewModel

    @After fun cleanup() = store.clear()

    private fun start(personal: Boolean = false, scale: Float = 1f, landing: Boolean = false) {
        val workspace = AssistantWorkspace("test", "Public", AssistantScope(), at)
        val state = AssistantUiState(AssistantLibrary(listOf(workspace)), workspace.id.takeUnless { landing })
        compose.runOnUiThread {
            vm = StudentChatViewModel(source) { at }
            store.put("test", vm)
        }
        compose.setContent {
            var local by remember { mutableStateOf(personal) }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                UitTheme(dark = true, dynamic = false) {
                    WorkspaceFrame(0, {}, {}, "", false, false, 0) {
                        if (local) {
                            StudentChatScreen(vm, { local = false }, { callsToAccounts++ })
                        } else {
                            AssistantContent(state, onAsk = { publicSends++ }, onUma = if (landing) ({}) else null, onPersonal = { text ->
                                local = true
                                text?.let(vm::ask)
                            })
                        }
                    }
                }
            }
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        if (java.lang.Boolean.getBoolean("roborazzi.test.record")) {
            val directory = File("build/outputs/student-design").apply { mkdirs() }
            captureScreenRoboImage(File(directory, "$name.png").absolutePath)
        }
    }

    private fun allow(section: StudentSection) {
        compose.onNodeWithTag("student-section-${section.name}").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithTag("student-grant").assertIsDisplayed().assertIsEnabled().performClick()
        compose.waitForIdle()
    }

    private fun ask(text: String) {
        compose.onNodeWithTag("student-question").performTextInput(text)
        compose.onNodeWithTag("student-send").performClick()
        compose.waitForIdle()
    }

    @Test fun aPersonalScoreTakesThePrivateRouteEvenWhenTheQuestionMentionsPolicy() {
        val workspace = AssistantWorkspace("test", "Public", AssistantScope(online = true), at)
        val state = AssistantUiState(AssistantLibrary(listOf(workspace)), workspace.id, StudyConnection(configured = true, model = "fixture"))
        var privateQuestion: String? = null
        compose.setContent {
            UitTheme { AssistantContent(state, onAsk = { publicSends++ }, onSearchOnly = { publicSends++ }, onPersonal = { privateQuestion = it }) }
        }
        val question = "GPA mình 8.2 có đủ điều kiện nhận học bổng không?"
        compose.onNodeWithTag("assistant-question").performTextInput(question)
        compose.onNodeWithTag("assistant-excerpts").assertDoesNotExist()
        compose.onNodeWithTag("assistant-send").performClick()
        assertEquals(0, publicSends)
        assertEquals(question, privateQuestion)
    }

    @Test fun normalComposerRoutesGpaLocallyWithNoProviderAndShowsItsFieldAndCalculation() {
        start()
        compose.onNodeWithTag("assistant-question").performTextInput("GPA hiện tại của tôi?")
        compose.onNodeWithTag("assistant-send").assertIsEnabled().performClick()
        assertEquals(0, publicSends)
        assertEquals(0, privateReads)
        compose.onNodeWithTag("student-grant").assertIsNotEnabled()
        capture("permissions-390")
        allow(StudentSection.GRADES)
        compose.onNodeWithText("8.25").assertIsDisplayed()
        compose.onNodeWithText("8.10").assertIsDisplayed()
        assertEquals(1, privateReads)
        capture("gpa-390")
        compose.onNodeWithTag("student-transcript").performScrollTo().performClick()
        compose.onNodeWithText("TEST1", substring = true).assertExists()
        compose.onNodeWithText("Đóng").performScrollTo().performClick()
        compose.onNodeWithTag("student-source-GRADES").performScrollTo().performClick()
        compose.onNodeWithText("bySemester.summary.gpa_accumulated", substring = true).performScrollTo().assertIsDisplayed()
        capture("source-390")
        ask("GPA kỳ này lớn hơn 9?")
        compose.onNodeWithText("9.77", substring = true).performScrollTo().assertIsDisplayed()
        capture("projection-390")
        compose.onNodeWithTag("student-calculation").performScrollTo().performClick()
        compose.onNodeWithText("9.01 × 7", substring = true).performScrollTo().assertIsDisplayed()
        capture("trace-390")
        compose.onNodeWithTag("student-permissions").performClick()
        compose.onNodeWithTag("student-revoke").assertIsDisplayed().performClick()
        compose.onNodeWithText("8.25").assertDoesNotExist()
        compose.onNodeWithTag("student-grant").assertIsNotEnabled()
        assertTrue(vm.state.value.turns.isEmpty())
        assertNull(vm.state.value.grant)
        assertEquals(0, publicSends)
    }

    @Test
    @Config(qualifiers = "vi-rVN-w360dp-h800dp-mdpi")
    fun largeTextAndExpiredDeadlineStillAllowRecovery() {
        start(true, 1.3f)
        capture("permissions-360-large")
        allow(StudentSection.DEADLINES)
        ask("Tuần này có deadline nào?")
        compose.onNodeWithText("Test deadline", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Submitted", substring = true).assertDoesNotExist()
        capture("stale-360-large")
        compose.onNodeWithText("Quản lý tài khoản").performScrollTo().performClick()
        assertEquals(1, callsToAccounts)
        compose.onNodeWithTag("student-permissions").performClick()
        compose.onNodeWithTag("student-revoke").assertIsDisplayed()
        capture("revoke-360-large")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun landingAndNoDataRemainUsefulWithoutAnAiConnection() {
        start(landing = true)
        capture("landing-412")
        compose.onNodeWithTag("assistant-my-uit").performClick()
        allow(StudentSection.TIMETABLE)
        compose.onNodeWithText("What classes do I have today?").performClick()
        compose.onNodeWithText("The device has no verified", substring = true).assertExists()
        capture("missing-412")
        compose.onNodeWithText("Refresh this answer").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(2, privateReads)
        assertEquals(0, publicSends)
    }

    @Test fun theNextQuestionUsesTheEditedGpaTargetAndResetsItWhenTheSnapshotChanges() {
        extraPendingCourse = true
        start(personal = true)
        allow(StudentSection.GRADES)
        ask("GPA kỳ này > 9")
        compose.onNodeWithText("9.52", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("GPA mục tiêu").performScrollTo().performTextReplacement("8")
        compose.onNodeWithText("8.02", substring = true).performScrollTo().assertIsDisplayed()
        ask("Nếu môn nhiều tín chỉ nhất chỉ được 8 điểm?")
        val followUp = vm.state.value.turns.last()
        assertEquals("8", followUp.request.target?.toPlainString())
        assertTrue(followUp.request.strict)
        compose.onNodeWithText("8.05", substring = true).performScrollTo().assertIsDisplayed()
        capture("edited-goal-390")
        version = "refreshed"
        ask("Nếu môn nhiều tín chỉ nhất chỉ được 7 điểm?")
        assertNull(vm.state.value.turns.last().request.target)
        assertFalse(vm.state.value.turns.last().request.strict)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun summaryOnlyShowsTheRetainedDateAndClearingAlsoRemovesAnUnsentQuestion() {
        summaryOnly = true
        start(personal = true, scale = 1.3f)
        allow(StudentSection.GRADES)
        ask("What is my GPA?")
        compose.onNodeWithText("Semester details were saved", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2026-12-20", substring = true).assertExists()
        capture("retained-rows-360-large")
        compose.onNodeWithTag("student-question").performTextInput("Private draft")
        compose.onNodeWithContentDescription("Clear private chat").performClick()
        compose.onNodeWithText("Private draft").assertDoesNotExist()
        assertTrue(vm.state.value.turns.isEmpty())
    }

    @Test
    @Config(qualifiers = "vi-rVN-w412dp-h915dp-mdpi")
    fun academicScreenLabelsRetainedRowsSeparatelyFromTheNewSummary() {
        val cached = CourseGradeRow("TEST", "Test module", 3, null, null, null, null, 7.0, "normal")
        val term = SemesterGradeSummary("HK1 · 2026-2027", 7.0, 3, 3, listOf(cached))
        val grades = AcademicTranscript(listOf(term), 7.25, semesterRowsMissing = true, retainedRowsAt = at - 86400)
        val snapshot = PortalSnapshot(transcript = grades, profile = StudentProfile("A", "Test student"))
        compose.setContent {
            UitTheme(dark = true, dynamic = false) {
                WorkspaceFrame(4, {}, {}, "Test student", true, false, at) { AcademicContent(AcademicState(snapshot)) }
            }
        }
        compose.onNodeWithText("7.25").assertIsDisplayed()
        compose.onNodeWithText("2026-12-20", substring = true).assertIsDisplayed()
        capture("academic-retained-412")
        compose.onNodeWithTag("academic-content").performScrollToNode(hasText("Test module", substring = true))
        compose.onNodeWithText("Test module", substring = true).assertIsDisplayed()
    }

    @Test fun ambiguousTermRequiresAChoiceAndTheNextScenarioUsesThatTerm() {
        multipleTerms = true
        start(personal = true)
        allow(StudentSection.GRADES)
        ask("GPA")
        compose.onNodeWithTag("student-transcript").assertIsNotEnabled()
        compose.onNodeWithTag("student-choose-term").performScrollTo().performClick()
        compose.onNodeWithText("HK2 · 2026-2027").performClick()
        assertEquals("HK2 · 2026-2027", vm.state.value.turns.last().request.selectedTerm)
        ask("Nếu tất cả môn còn lại đều được 10 thì sao?")
        assertEquals("HK2 · 2026-2027", vm.state.value.turns.last().request.selectedTerm)
        compose.onNodeWithText("9.14").performScrollTo().assertIsDisplayed()
        capture("maximum-390")
    }

    @Test fun contextCanBeOpenedWithoutTypingAndUnlinkedAccountsHaveASignInAction() {
        source.identities.value = emptyList()
        start()
        compose.onNodeWithContentDescription("Context và nguồn tin").performClick()
        compose.onNodeWithText("Dữ liệu UIT của tôi").performClick()
        compose.onNodeWithText("Quản lý tài khoản").performScrollTo().performClick()
        assertEquals(1, callsToAccounts)
        assertEquals(0, privateReads)
        assertEquals(0, publicSends)
        capture("unlinked-390")
    }
}
