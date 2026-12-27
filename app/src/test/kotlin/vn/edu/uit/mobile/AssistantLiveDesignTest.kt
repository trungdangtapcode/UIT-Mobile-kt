package vn.edu.uit.mobile

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import vn.edu.uit.mobile.daa.*
import vn.edu.uit.mobile.dashboard.*
import vn.edu.uit.mobile.data.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*

/** Replay an actual public-source capture through production persistence and Compose. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-rVN-w390dp-h844dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class AssistantLiveDesignTest {
    @get:Rule val compose = createComposeRule()

    @After fun resetScale() {
        RuntimeEnvironment.setFontScale(1f)
    }
    private class Memory(private val values: MutableMap<String, String> = mutableMapOf()) : StudyStorage {
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String) {
            values[key] = value
        }
        override fun remove(key: String) {
            values.remove(key)
        }
        override fun removeAccount(accountId: String) = error("No university account access")
    }
    private val owners = object : AccountRepository {
        override val accounts = MutableStateFlow(emptyList<Account>())
        override suspend fun remove(accountId: String) = error("No university account access")
        override suspend fun saveSessions(sessions: List<PortalSession>) = error("No university session access")
    }
    private fun capturedState(answer: Boolean = false, discovery: String? = null): AssistantUiState = runBlocking {
        Assume.assumeTrue(java.lang.Boolean.getBoolean("uit.assistant.preview"))
        val input = File(requireNotNull(System.getProperty("uit.assistant.capture.input")))
        val noticesFile = File(input, discovery?.let { "discovery-$it-notices.json" } ?: if (answer) "notices.json" else "public-notices.json")
        val workspaceFile = File(input, discovery?.let { "discovery-$it-library.json" } ?: if (answer) "workspaces.json" else "public-workspaces.json")
        Assume.assumeTrue("Capture actual public context or a successful model run first", noticesFile.isFile && workspaceFile.isFile)
        val cache = mutableMapOf<String, String>()
        if (noticesFile.length() > 0) cache["inbox"] = noticesFile.readText()
        val notices = LocalAnnouncementRepository(PublicAnnouncementClient(), Memory(cache))
        notices.initialize()
        val study = ConnectedStudyAiRepository(Memory(), owners)
        val repo = createAssistantRepository(notices, study, Memory(mutableMapOf("library" to workspaceFile.readText())))
        repo.initialize()
        AssistantUiState(library = repo.library.value, notices = notices.state.value)
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        val output = File(requireNotNull(System.getProperty("uit.assistant.capture.output"))).apply { mkdirs() }
        captureScreenRoboImage(File(output, "$name.png").absolutePath)
    }
    private fun discovery(code: String, width: Int, large: Boolean = false) {
        val initial = capturedState(discovery = code)
        val workspace = initial.library.workspaces.single()
        val answer = workspace.turns.single()
        check(answer.model.isEmpty() && answer.discovery != null && answer.status == AssistantTurnStatus.COMPLETE)
        AssistantRules.verify(answer.facts, answer.evidence)
        val opened = mutableListOf<String>()
        if (large) RuntimeEnvironment.setFontScale(1.3f)
        compose.setContent {
            UitTheme(dark = true, dynamic = false) {
                WorkspaceFrame(0, {}, {}, "", false, false, 0) {
                    AssistantContent(initial.copy(selected = workspace.id), onOriginal = { opened += it })
                }
            }
        }
        val suffix = "$code-$width${if (large) "-large" else ""}"
        compose.onNodeWithTag("assistant-content").performScrollToIndex(0)
        capture("search-$suffix")
        // The first paragraph of each source group opens its verified excerpt.
        // Check every group and both dialog actions, including large text below the fold.
        val groups = answer.facts.mapIndexedNotNull { index, fact ->
            val ref = fact.references.singleOrNull() ?: return@mapIndexedNotNull null
            if (ref.evidenceId == answer.facts.getOrNull(index - 1)?.references?.singleOrNull()?.evidenceId) return@mapIndexedNotNull null
            index to ref
        }
        Assert.assertTrue(groups.isNotEmpty())
        val cited = answer.facts.flatMap { it.references }.mapTo(mutableSetOf()) { it.evidenceId }
        Assert.assertEquals(cited, groups.mapTo(mutableSetOf()) { it.second.evidenceId })
        for ((index, ref) in groups) {
            val source = "assistant-excerpt-${answer.id}-$index"
            fun openExcerpt() {
                compose.onNodeWithTag("assistant-content").performScrollToNode(hasTestTag(source))
                compose.onNodeWithTag(source).assertIsDisplayed().performClick()
                compose.onNodeWithText(ref.quote, substring = false).assertExists()
            }
            openExcerpt()
            if (index == 0) capture("search-reference-$suffix")
            compose.onNodeWithText("Đóng").performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText("Mở bài gốc").assertDoesNotExist()
            openExcerpt()
            compose.onNodeWithText("Mở bài gốc").performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText("Đóng").assertDoesNotExist()
        }
        val expected = groups.map { (_, ref) -> answer.evidence.single { it.id == ref.evidenceId }.url }
        Assert.assertEquals(expected, opened)
    }

    @Test fun actualSearchGift390() = discovery("u01", 390)

    @Test
    @Config(qualifiers = "vi-rVN-w360dp-h800dp-mdpi")
    fun actualSearchHealth360() = discovery("u03", 360)

    @Test
    @Config(qualifiers = "vi-rVN-w412dp-h915dp-mdpi")
    fun actualSearchBank412Large() = discovery("b01", 412, large = true)

    private fun workspace(width: Int, large: Boolean = false) {
        val initial = capturedState()
        if (large) RuntimeEnvironment.setFontScale(1.3f)
        compose.setContent {
            var selected by remember { mutableStateOf<String?>(null) }
            UitTheme(dark = true, dynamic = false) {
                WorkspaceFrame(0, {}, {}, "", false, false, 0) {
                    AssistantContent(initial.copy(selected = selected), onSelect = { selected = it }, onBack = { selected = null })
                }
            }
        }
        capture("assistant-workspaces-$width${if (large) "-large-text" else ""}")
        compose.onAllNodesWithText("Mở workspace").onFirst().performScrollTo().performClick()
        capture("assistant-chat-empty-$width")
        compose.onNodeWithContentDescription("Context và nguồn tin").performClick()
        capture("assistant-context-$width")
    }

    @Test fun actualPublicContext390() = workspace(390)

    @Test
    @Config(qualifiers = "vi-rVN-w360dp-h800dp-mdpi")
    fun actualPublicContext360() = workspace(360)

    @Test
    @Config(qualifiers = "vi-rVN-w412dp-h915dp-mdpi")
    fun actualPublicContext412LargeText() = workspace(412, true)

    private fun conversation(width: Int, large: Boolean = false, dark: Boolean = true) {
        val initial = capturedState(answer = true)
        if (large) RuntimeEnvironment.setFontScale(1.3f)
        val workspace = initial.library.workspaces.first { it.turns.any { turn -> turn.status == AssistantTurnStatus.COMPLETE } }
        val first = workspace.turns.first()
        val suffix = "$width${if (large) "-large-text" else ""}${if (!dark) "-light" else ""}"
        compose.setContent { UitTheme(dark = dark, dynamic = false) { WorkspaceFrame(0, {}, {}, "", false, false, 0) { AssistantContent(initial.copy(selected = workspace.id)) } } }
        compose.onNodeWithTag("assistant-content").performScrollToIndex(0)
        capture("assistant-chat-answer-$suffix")
        val followUpIndex = 3 + first.facts.size
        compose.onNodeWithTag("assistant-content").performScrollToIndex(followUpIndex)
        capture("assistant-chat-followup-$suffix")
        if (width == 390 && dark) {
            compose.onNodeWithTag("assistant-content").performScrollToNode(hasTestTag("assistant-sources-${first.id}"))
            compose.onNodeWithTag("assistant-sources-${first.id}").performClick()
            compose.onNodeWithTag("assistant-content").performScrollToNode(hasTestTag("assistant-reference-${first.id}-0"))
            capture("assistant-chat-sources-390")
            compose.onNodeWithTag("assistant-reference-${first.id}-0").performClick()
            capture("assistant-chat-evidence-390")
        }
    }

    @Test fun actualModelAnswerAndCitationWhenSuccessfulLiveEvidenceExists() = conversation(390)

    @Test
    @Config(qualifiers = "vi-rVN-w360dp-h800dp-mdpi")
    fun actualConversation360() = conversation(360)

    @Test
    @Config(qualifiers = "vi-rVN-w412dp-h915dp-mdpi")
    fun actualConversation412LargeText() = conversation(412, large = true)

    @Test fun actualConversation390Light() = conversation(390, dark = false)

    @Test fun actualStreamedPreview390() {
        val initial = capturedState(answer = true)
        val input = File(requireNotNull(System.getProperty("uit.assistant.capture.input")))
        val calls = Json.parseToJsonElement(File(input, "provider-calls.json").readText()).jsonArray
        val sample = calls.first { !it.jsonObject["previewSample"]?.jsonPrimitive?.content.isNullOrBlank() }.jsonObject.getValue("previewSample").jsonPrimitive.content
        val workspace = initial.library.workspaces.first()
        val running = workspace.copy(turns = listOf(workspace.turns.first().copy(status = AssistantTurnStatus.RUNNING, facts = emptyList(), evidence = emptyList())))
        val replay = initial.copy(library = AssistantLibrary(listOf(running)), selected = workspace.id, busy = true, progress = AssistantProgress("writing", draft = sample))
        compose.setContent { UitTheme(dark = true, dynamic = false) { WorkspaceFrame(0, {}, {}, "", false, false, 0) { AssistantContent(replay) } } }
        capture("assistant-chat-streaming-390")
    }
}
