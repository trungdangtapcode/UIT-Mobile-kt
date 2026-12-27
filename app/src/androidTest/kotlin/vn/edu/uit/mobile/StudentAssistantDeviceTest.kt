package vn.edu.uit.mobile

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import vn.edu.uit.mobile.common.dateAt
import vn.edu.uit.mobile.dashboard.*
import vn.edu.uit.mobile.designsystem.UitTheme
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*

/** Android Compose journey with a local source. Never use an actual account or call a provider. */
@RunWith(AndroidJUnit4::class)
class StudentAssistantDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()

    @After fun cleanup() = store.clear()

    @Test fun mixedQuestionRequiresConsentAndEditsStayInsideThePrivateConversation() {
        val at = dateAt(LocalDate(2026, 12, 21), LocalTime(12, 0))
        val student = StudentIdentity("fixture", "Test student", setOf(StudentSection.GRADES), "session")
        val source = object : StudentContextSource {
            override val identities = MutableStateFlow(listOf(student))
            var reads = 0
            override suspend fun read(grant: StudentGrant, section: StudentSection, window: StudentWindow, refresh: Boolean): StudentRecord.Grades {
                check(grant.owner == student && section in grant.enabled && section == StudentSection.GRADES && !refresh)
                reads++
                val courses = listOf(
                    CourseGradeRow("A", "First", 3, null, null, null, null, 8.0, "normal"),
                    CourseGradeRow("B", "Second", 4, null, null, null, null, null, "normal"),
                    CourseGradeRow("C", "Third", 2, null, null, null, null, null, "normal")
                )
                val semester = SemesterGradeSummary("HK1 · 2026-2027", 8.0, 9, 3, courses, "2026-2027", "semester_1")
                return StudentRecord.Grades(
                    StudentProvenance(section, "test", "test", at, "fixture"),
                    AcademicTranscript(listOf(semester), 8.25, 3)
                )
            }
        }
        val workspace = AssistantWorkspace("general", "Public", AssistantScope(online = true), at)
        val state = AssistantUiState(AssistantLibrary(listOf(workspace)), workspace.id, StudyConnection(configured = true, model = "fixture"))
        lateinit var vm: StudentChatViewModel
        compose.runOnUiThread {
            vm = StudentChatViewModel(source) { at }
            store.put("student", vm)
        }
        var publicSends = 0
        compose.setContent {
            var personal by remember { mutableStateOf(false) }
            UitTheme {
                if (personal) {
                    StudentChatScreen(vm, { personal = false }, {})
                } else {
                    AssistantContent(
                        state,
                        onAsk = { publicSends++ },
                        onSearchOnly = { publicSends++ },
                        onPersonal = { message ->
                            personal = true
                            message?.let(vm::ask)
                        }
                    )
                }
            }
        }
        compose.onNodeWithTag("assistant-question").performTextInput("ĐTB của em là 8,25. Có đủ điều kiện học bổng không?")
        compose.onNodeWithTag("assistant-send").performClick()
        compose.onNodeWithTag("student-grant").assertIsNotEnabled()
        assertEquals(0, source.reads)
        assertEquals(0, publicSends)
        compose.onNodeWithTag("student-section-GRADES").performScrollTo().performClick()
        compose.onNodeWithTag("student-grant").performClick()
        compose.onNodeWithText("8.25").performScrollTo().assertIsDisplayed()
        fun ask(prompt: String) {
            compose.onNodeWithTag("student-question").performTextInput(prompt)
            compose.onNodeWithTag("student-send").performClick()
            compose.waitForIdle()
        }
        ask("GPA > 9")
        compose.onNode(hasSetTextAction() and hasText("9")).performScrollTo().performTextReplacement("8")
        ask("What if the course with most credits is 8?")
        compose.onNodeWithText("8.05", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals("8", vm.state.value.turns.last().request.target?.toPlainString())
        compose.onNodeWithTag("student-permissions").performClick()
        compose.onNodeWithTag("student-revoke").performClick()
        compose.onNodeWithTag("student-grant").assertIsNotEnabled()
        assertNull(vm.state.value.grant)
        assertTrue(vm.state.value.turns.isEmpty())
        assertEquals(0, publicSends)
    }
}
