package vn.edu.uit.mobile

import android.app.NotificationManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

    @Test fun systemNotificationOpensDeadlineListOverAssistant() {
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
            compose.onNodeWithTag("dashboard-content").performScrollToNode(hasText("Ask UIT Assistant"))
            compose.onNodeWithText("Ask UIT Assistant").performClick()
            compose.onNodeWithTag("assistant-screen").assertIsDisplayed()
            Assert.assertTrue(notifier.post(account, listOf(AssignmentReminderItem(course, task, task.due)), now))
            compose.waitUntil(30_000) { reminder() != null }
            requireNotNull(reminder()).notification.contentIntent.send()
            compose.waitUntil(60_000) { compose.onAllNodesWithText("Deadlines & inbox").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Deadlines & inbox").assertIsDisplayed()
            compose.onNodeWithTag("assistant-screen").assertDoesNotExist()
        } finally {
            notifier.cancel(account.id)
        }
    }
}
