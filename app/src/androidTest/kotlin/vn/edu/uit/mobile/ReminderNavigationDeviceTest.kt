package vn.edu.uit.mobile

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.*
import org.junit.runner.RunWith
import vn.edu.uit.mobile.data.AssignmentReminderNotifier
import vn.edu.uit.mobile.designsystem.AppLanguage
import vn.edu.uit.mobile.designsystem.LanguagePreference
import vn.edu.uit.mobile.domain.AssignmentReminderItem
import vn.edu.uit.mobile.domain.assignmentReminderKey
import vn.edu.uit.mobile.model.*

@RunWith(AndroidJUnit4::class)
class ReminderNavigationDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    companion object {
        private var originalLanguage: AppLanguage? = null

        @BeforeClass
        @JvmStatic
        fun useEnglishInterface() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            originalLanguage = LanguagePreference.read(context)
            LanguagePreference.write(context, AppLanguage.ENGLISH)
        }

        @AfterClass
        @JvmStatic
        fun restoreLanguage() {
            originalLanguage?.let { LanguagePreference.write(InstrumentationRegistry.getInstrumentation().targetContext, it) }
        }
    }

    // Opt in on an unlocked, account-free test device. Never fall back silently
    // to sending a PendingIntent when the shade interaction was requested.
    private fun activateThroughShade() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        Assert.assertTrue(device.openNotification())
        var clicked = false
        try {
            val label = By.pkg("com.android.systemui").textStartsWith("SE114 · Navigation test · ")
            val reminder = device.wait(Until.findObjects(label), 120_000).orEmpty().singleOrNull()
            checkNotNull(reminder) { "Expected one visible test notification in Android System UI" }.click()
            clicked = true
            Log.i("UitDeviceCheck", "Tapped the test reminder through Android System UI")
        } finally {
            if (!clicked && Build.VERSION.SDK_INT >= 31) {
                instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            }
        }
    }

    @Test fun systemNotificationOpensDeadlineListOverAssistant() {
        val launcher = Intent(compose.activity.intent)
        val context = compose.activity.applicationContext
        val notifier = AssignmentReminderNotifier(context)
        Assume.assumeTrue("The test device must allow app notifications", notifier.available())
        val account = Account("reminder-navigation-test", "https://courses.uit.edu.vn", 1, "Test", PortalType.MOODLE)
        val course = Course(4, account.id, "SE114", "SE114")
        val now = System.currentTimeMillis() / 1000
        val task = Assignment(7, course.id, 42, "Navigation test", due = now + 3600, accountId = account.id)
        val manager = context.getSystemService(NotificationManager::class.java)
        fun reminder() = manager.activeNotifications.firstOrNull { it.tag == assignmentReminderKey(account.id) && it.id == AssignmentReminderNotifier.ID }
        try {
            compose.onNodeWithTag("dashboard-content").performScrollToNode(hasText("Ask Study Assistant"))
            compose.onNodeWithText("Ask Study Assistant").performClick()
            compose.onNodeWithTag("assistant-screen").assertIsDisplayed()
            Assert.assertTrue(notifier.post(account, listOf(AssignmentReminderItem(course, task, task.due)), now))
            compose.waitUntil(30_000) { reminder() != null }
            val throughShade = InstrumentationRegistry.getArguments().getString("useNotificationShade") == "true"
            if (throughShade) {
                activateThroughShade()
            } else {
                requireNotNull(reminder()).notification.contentIntent.send()
            }
            compose.waitUntil(120_000) { compose.onAllNodesWithText("Deadlines & inbox").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Deadlines & inbox").assertIsDisplayed()
            compose.onNodeWithText("Upcoming (", substring = true).assertIsSelected()
            compose.onNodeWithTag("assistant-screen").assertDoesNotExist()
            compose.activityRule.scenario.onActivity { Assert.assertTrue(launcher.filterEquals(it.intent)) }
            if (throughShade) compose.waitUntil(30_000) { reminder() == null }
        } finally {
            notifier.cancel(account.id)
        }
    }
}
