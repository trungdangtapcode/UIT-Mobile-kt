package vn.edu.uit.mobile

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.edu.uit.mobile.authui.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.AccountRepository
import vn.edu.uit.mobile.model.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class PrivacyPolicyDesignTest {
    init {
        // The Compose test host is debug-only. Register it in Robolectric's isolated package
        // manager so the release resources are exercised without adding an Activity to the APK.
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
    }

    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()
    private val launches = mutableListOf<Intent>()
    private var failOpen = false

    @After fun cleanup() {
        store.clear()
        RuntimeEnvironment.setFontScale(1f)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        if (java.lang.Boolean.getBoolean("roborazzi.test.record")) {
            val output = File("build/outputs/privacy-review").apply { mkdirs() }
            captureScreenRoboImage(File(output, "$name.png").absolutePath)
        }
    }

    @Composable private fun Frame(dark: Boolean, content: @Composable () -> Unit) {
        val original = LocalContext.current
        val intercept = remember(original) {
            object : ContextWrapper(original) {
                override fun startActivity(intent: Intent) {
                    launches += intent
                    if (failOpen) throw ActivityNotFoundException()
                }
            }
        }
        CompositionLocalProvider(LocalContext provides intercept) {
            UitTheme(dark = dark, dynamic = false) {
                WorkspaceFrame(4, {}, {}, "", false, false, 0) { content() }
            }
        }
    }

    private fun accounts(connected: Boolean, dark: Boolean) {
        val linked = Account("local", "https://courses.uit.edu.vn", 1, "Test student", PortalType.MOODLE)
        val repository = object : AccountRepository {
            override val accounts = MutableStateFlow(if (connected) listOf(linked) else emptyList())
            override suspend fun remove(accountId: String) = error("Reading a notice cannot remove an account")
            override suspend fun saveSessions(sessions: List<PortalSession>) = error("Reading a notice cannot save a session")
        }
        lateinit var vm: AccountsViewModel
        compose.runOnUiThread {
            vm = AccountsViewModel(repository, vn.edu.uit.mobile.domain.FakePortalRepository())
            store.put("accounts", vm)
        }
        compose.setContent {
            Frame(dark) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    AccountsScreen(vm, { error("No sign-in") }, dark, false, {}, {}, onReconnect = { error("No reconnect") })
                }
            }
        }
    }

    @Test fun policyIsAvailableBeforeSignInAndExternalActionsAreExplicit() {
        accounts(connected = false, dark = true)
        capture("before-signin-390")
        compose.onNodeWithText("Privacy policy").assertIsDisplayed().performClick()
        compose.onNodeWithText("Campus Study Ledger Privacy Policy").assertIsDisplayed()
        compose.onNodeWithText("Version 1.1 · Effective 2 January 2027").assertIsDisplayed()
        capture("policy-390")
        compose.onNodeWithText("How to delete data").performClick()
        compose.onNodeWithText("Manage or delete data").assertIsDisplayed()
        capture("deletion-390")
        compose.onNodeWithTag("privacy-content").performScrollToNode(hasText("Write an email"))
        assertTrue(launches.isEmpty())
        compose.onNodeWithText("Write an email").performClick()
        assertEquals(Intent.ACTION_SENDTO, launches.single().action)
        assertEquals("mailto:tcuong1000@gmail.com", launches.single().dataString)
        assertNull(launches.single().extras)
        failOpen = true
        compose.onNodeWithText("Read online").performClick()
        compose.onNodeWithTag("privacy-content").performScrollToNode(hasText("Could not open the website", substring = true))
        compose.onNodeWithText("Could not open the website", substring = true).assertIsDisplayed()
        assertEquals(Intent.ACTION_VIEW, launches.last().action)
        assertEquals("https://trungdangtapcode.github.io/uit-mobile/privacy/", launches.last().dataString)
        assertNull(launches.last().extras)
        compose.onNodeWithContentDescription("Close privacy policy").performClick()
        compose.onNodeWithTag("privacy-content").assertDoesNotExist()
        compose.onNodeWithText("Sign in with UIT SSO").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "vi-rVN-w360dp-h800dp-mdpi")
    fun compactProfileOffersOfflineReadingAndKeepsContactAvailableAfterAnError() {
        RuntimeEnvironment.setFontScale(1.3f)
        val restore = StateRestorationTester(compose)
        restore.setContent {
            Frame(true) {
                StudentProfileContent(StudentProfileState(), onManageAccounts = { error("No sign-in required") })
            }
        }
        capture("disconnected-360-large")
        compose.onNodeWithText("Chính sách quyền riêng tư").assertIsDisplayed().performClick()
        compose.onNodeWithText("Chính sách quyền riêng tư của Sổ Lịch Sinh Viên").assertIsDisplayed()
        capture("policy-360-large")
        compose.onNodeWithTag("privacy-content").performScrollToNode(hasText("Liên hệ"))
        compose.onNodeWithText("Liên hệ").performClick()
        compose.onNodeWithText("Liên hệ về quyền riêng tư").assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Liên hệ về quyền riêng tư").assertIsDisplayed()
        capture("contact-360-large")
        assertTrue(launches.isEmpty())
        failOpen = true
        compose.onNodeWithTag("privacy-content").performScrollToNode(hasText("Soạn email"))
        compose.onNodeWithText("Soạn email").performClick()
        compose.onNodeWithTag("privacy-content").performScrollToNode(hasText("Không có ứng dụng gửi thư", substring = true))
        compose.onNodeWithText("Không có ứng dụng gửi thư", substring = true).assertIsDisplayed()
        compose.onNodeWithText("tcuong1000@gmail.com").assertExists()
        failOpen = false
        compose.onNodeWithTag("privacy-content").performScrollToNode(hasText("Đọc trên web"))
        compose.onNodeWithText("Đọc trên web").performClick()
        assertEquals("https://trungdangtapcode.github.io/uit-mobile/privacy/vi/", launches.last().dataString)
        compose.onNodeWithContentDescription("Đóng chính sách quyền riêng tư").performClick()
        compose.onNodeWithText("Đăng nhập UIT SSO").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w412dp-h915dp-mdpi")
    fun connectedAccountsCanReadEverySectionWithoutOpeningAnotherApp() {
        accounts(connected = true, dark = false)
        compose.onNodeWithText("Sign in again").assertExists()
        compose.onNodeWithTag("privacy-entry").assertIsDisplayed().performClick()
        capture("policy-412-light")
        val contents = compose.onNodeWithTag("privacy-content")
        for (heading in listOf("Connecting to UIT", "Courses and academic records", "Detailed student profile", "Messages, submissions and Forum", "Public sources and network activity", "Private questions and public chats", "UMA and optional AI services", "Local storage and security", "Manage or delete data", "Your choices and policy changes", "Privacy contact")) {
            contents.performScrollToNode(hasText(heading))
            compose.onNodeWithText(heading).assertIsDisplayed()
        }
        contents.performScrollToNode(hasText("Back to top"))
        compose.onNodeWithText("Back to top").performClick()
        compose.onNodeWithText("How to delete data").assertIsDisplayed()
        assertTrue(launches.isEmpty())
    }
}
