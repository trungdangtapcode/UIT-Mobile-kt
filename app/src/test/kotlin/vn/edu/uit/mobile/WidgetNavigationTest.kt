package vn.edu.uit.mobile

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.edu.uit.mobile.daa.AnnouncementRemote
import vn.edu.uit.mobile.data.AssignmentReminderNotifier
import vn.edu.uit.mobile.data.LocalAnnouncementRepository
import vn.edu.uit.mobile.data.LocalForumRepository
import vn.edu.uit.mobile.data.LocalPracticeRepository
import vn.edu.uit.mobile.data.StudyStorage
import vn.edu.uit.mobile.designsystem.AppLanguage
import vn.edu.uit.mobile.designsystem.LanguagePreference
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.forum.network.ForumTransport
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.widgets.WidgetRoute

/** Exercise schedule and widget intents through the production Activity with synthetic cached data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class WidgetNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val repository = FakePortalRepository().apply { snapshot.value = WorkspacePreviewData.snapshot }
    private val owners = MutableStateFlow(emptyList<Account>())
    private val bookmarks = object : BookmarkRepository {
        override val collection = MutableStateFlow(BookmarkCollection())
        override suspend fun save(bookmark: Bookmark) {
            collection.value = collection.value.copy(items = collection.value.items.filterNot { it.id == bookmark.id } + bookmark)
        }
        override suspend fun remove(accountId: String, id: String) {
            collection.value = collection.value.copy(items = collection.value.items.filterNot { it.accountId == accountId && it.id == id })
        }
    }

    @Before fun inject() {
        // Assertions name English interface text, so pin the language before the Activity starts.
        LanguagePreference.write(ApplicationProvider.getApplicationContext(), AppLanguage.ENGLISH)
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(
                workspaceModule(),
                module {
                    single<PortalRepository> { repository }
                    single<AnnouncementRepository> {
                        LocalAnnouncementRepository(
                            object : AnnouncementRemote {
                                override suspend fun list(source: AnnouncementSource, page: Int) = AnnouncementPage(emptyList(), false)
                                override suspend fun article(item: OfficialAnnouncement) = error("Unexpected announcement read")
                                override suspend fun image(url: String): ByteArray = error("Unexpected image read")
                            },
                            object : StudyStorage {
                                override fun read(key: String): String? = null
                                override fun write(key: String, value: String) {}
                                override fun remove(key: String) {}
                                override fun removeAccount(accountId: String) = error("No account writes")
                            }
                        )
                    }
                    single<ForumRepository> {
                        LocalForumRepository(
                            object : ForumTransport {
                                override suspend fun get(request: ForumRequest) = ForumFixtures.response(request)
                                override suspend fun image(url: String): ByteArray = error("Implicit image request forbidden")
                            },
                            object : StudyStorage {
                                private val values = mutableMapOf<String, String>()
                                override fun read(key: String) = values[key]
                                override fun write(key: String, value: String) {
                                    values[key] = value
                                }
                                override fun remove(key: String) {
                                    values.remove(key)
                                }
                                override fun removeAccount(accountId: String) = error("Forum is independent of university accounts")
                            }
                        ) { ForumFixtures.AT }
                    }
                    single<BookmarkRepository> { bookmarks }
                    single<PracticeRepository> {
                        LocalPracticeRepository(
                            object : StudyStorage {
                                private val values = mutableMapOf<String, String>()
                                override fun read(key: String) = values[key]
                                override fun write(key: String, value: String) {
                                    values[key] = value
                                }
                                override fun remove(key: String) {
                                    values.remove(key)
                                }
                                override fun removeAccount(accountId: String) = error("Account writes are outside this test")
                            },
                            get()
                        )
                    }
                    single<RevisionRepository> {
                        object : RevisionRepository {
                            override val accounts = owners.map { connected -> connected.filter { it.portal != PortalType.MOODLE }.map { RevisionAccount(it.id) } }
                            override suspend fun replace(accountId: String, expected: RevisionWorkspace, value: RevisionWorkspace) = Unit
                        }
                    }
                    single<WorkloadRepository> {
                        object : WorkloadRepository {
                            override val accounts = owners.map { connected -> connected.map { WorkloadAccount(it, repository.snapshot.value) } }
                            override suspend fun savePolicy(accountId: String, policy: WorkloadPolicy) = Unit
                            override suspend fun saveEstimate(estimate: WorkloadEstimate) = Unit
                            override suspend fun removeEstimate(ref: WorkloadRef) = Unit
                        }
                    }
                    single<AccountRepository> {
                        object : AccountRepository {
                            override val accounts = owners
                            override suspend fun remove(accountId: String) {}
                            override suspend fun saveSessions(sessions: List<PortalSession>) {}
                        }
                    }
                }
            )
        }
    }

    @After fun cleanup() {
        stopKoin()
    }

    @Test fun forumOpensFromInboxWithoutAccountAndBottomNavigationCanLeave() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithText("Inbox", substring = false).performClick()
            compose.onNodeWithText("Public campus discussions · no sign-in needed").assertExists()
            compose.onNodeWithText("UIT Forum", substring = false).performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText(ForumFixtures.TITLE).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(ForumFixtures.TITLE).performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithTag("forum-post-1").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Schedule", substring = false).performClick()
            compose.onNodeWithTag("forum-reader").assertDoesNotExist()
            assertTrue(owners.value.isEmpty())
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun readingLibraryOpensFromCoursesAndBottomNavigationCanLeaveIt() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithText("Reading workspace").performScrollTo().performClick()
            compose.onNodeWithText("Verified saved PDFs").assertExists()
            compose.onNodeWithText("Schedule", substring = false).performClick()
            compose.onNodeWithText("Verified saved PDFs").assertDoesNotExist()
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithText("Reading workspace").performScrollTo().performClick()
            compose.onNodeWithText("Back", substring = false).performClick()
            compose.onNodeWithText("Course directory").assertExists()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun codeTutorRetainsActivityMemoryButExcludesPrivateCodeFromSavedState() {
        var activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithText("AI Code Tutor").performScrollTo().performClick()
            val privateCode = "private_tutor_marker_921 = 42"
            compose.onNodeWithTag("tutor-editor").performScrollTo().performTextReplacement(privateCode)
            compose.onNodeWithText("Schedule", substring = false).performClick()
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithTag("tutor-editor").assertTextContains(privateCode)
            val saved = Bundle()
            activity.saveInstanceState(saved)
            val parcel = android.os.Parcel.obtain()
            try {
                parcel.writeBundle(saved)
                val bytes = parcel.marshall()
                assertFalse(bytes.toString(Charsets.UTF_16LE).contains(privateCode))
                assertFalse(bytes.toString(Charsets.UTF_8).contains(privateCode))
            } finally {
                parcel.recycle()
            }
            activity.pause().stop().destroy()
            activity = Robolectric.buildActivity(MainActivity::class.java).setup(saved).visible()
            compose.onNodeWithTag("tutor-editor").assertTextEquals("Code · indentation preserved", "")
            compose.onNodeWithText("Back", substring = false).performClick()
            compose.onNodeWithText("Course directory").assertExists()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun savedPracticeLibrarySurvivesActivityRecreationAndReturnsToCourses() {
        var activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithText("Saved practice sets").performScrollTo().performClick()
            compose.onNodeWithText("No practice sets saved").assertExists()
            val saved = Bundle()
            activity.saveInstanceState(saved).pause().stop().destroy()
            activity = Robolectric.buildActivity(MainActivity::class.java).setup(saved).visible()
            compose.onNodeWithText("No practice sets saved").assertExists()
            compose.onNodeWithText("Back", substring = false).performClick()
            compose.onNodeWithText("Course directory").assertExists()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun scheduleWidgetOpensItsDateAndConsumesTheLaunchIntent() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val launch = WidgetRoute("schedule", "2026-10-26").intent(context)
        var activity = Robolectric.buildActivity(MainActivity::class.java, launch).setup().visible()
        try {
            compose.onNodeWithContentDescription("Show schedule for 2026-10-26").assertIsSelected()
            compose.onNodeWithText("Advanced Database Systems").assertIsDisplayed()
            assertNull(WidgetRoute.read(activity.get().intent))
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithText("Course directory").assertIsDisplayed()
            val saved = Bundle()
            activity.saveInstanceState(saved).pause().stop().destroy()
            activity = Robolectric.buildActivity(MainActivity::class.java, launch).setup(saved).visible()
            compose.onNodeWithText("Course directory").assertIsDisplayed()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun previewAppLinkSelectsItsDateOnColdAndWarmLaunch() {
        val host = BuildConfig.PREVIEW_APP_LINK_HOST
        Assume.assumeTrue("Requires -PpreviewAppLinkHost", host.isNotEmpty())
        repository.snapshot.value = PortalSnapshot()
        fun link(date: String) = Intent(Intent.ACTION_VIEW, Uri.parse("https://$host/se114/schedule/?date=$date"))
        val activity = Robolectric.buildActivity(MainActivity::class.java, link("2026-11-25")).setup().visible()
        try {
            compose.onNodeWithContentDescription("Show schedule for 2026-11-25").assertIsSelected()
            assertNull(activity.get().intent.data)

            compose.onNodeWithText("Courses", substring = false).performClick()
            activity.newIntent(link("2026-11-26"))
            compose.onNodeWithContentDescription("Show schedule for 2026-11-26").assertIsSelected()
            assertNull(activity.get().intent.data)
        } finally {
            activity.pause().stop().destroy()
        }
    }

    private fun reminderIntent(): Intent {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val account = Account("fixture", "https://courses.uit.edu.vn", 1, "Student", PortalType.MOODLE)
        val course = Course(4, account.id, "SE114", "Mobile development")
        val task = Assignment(1, course.id, 10, "Exercise", due = 1_800_000_000L, accountId = account.id)
        assertTrue(AssignmentReminderNotifier(context).post(account, listOf(AssignmentReminderItem(course, task, task.due)), task.due - 3600))
        val notification = context.getSystemService(NotificationManager::class.java).activeNotifications.single().notification
        return shadowOf(notification.contentIntent).savedIntent
    }

    @Test fun notificationOpensDeadlineInboxOnColdLaunchAndIsConsumedOnce() {
        val launch = reminderIntent()
        var activity = Robolectric.buildActivity(MainActivity::class.java, launch).setup().visible()
        try {
            compose.onNodeWithText("Deadlines & inbox").assertIsDisplayed()
            assertNull(activity.get().intent.data)
            compose.onNodeWithText("Submitted (", substring = true).performClick()
            val saved = Bundle()
            activity.saveInstanceState(saved).pause().stop().destroy()
            activity = Robolectric.buildActivity(MainActivity::class.java, launch).setup(saved).visible()
            compose.onNodeWithText("Submitted (", substring = true).assertIsSelected()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun reminderClosesAssistantAndAnnouncementsOnWarmDelivery() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val launcher = Intent.makeMainActivity(android.content.ComponentName(context, MainActivity::class.java))
        val activity = Robolectric.buildActivity(MainActivity::class.java, Intent(launcher)).setup().visible()
        try {
            val reminder = reminderIntent()
            for ((button, tag) in listOf("Ask Study Assistant" to "assistant-screen", "University announcements" to "announcements-list")) {
                compose.onNodeWithText(button).performClick()
                compose.onNodeWithTag(tag).assertIsDisplayed()
                activity.newIntent(Intent(reminder))
                compose.onNodeWithTag(tag).assertDoesNotExist()
                assertTrue("A warm reminder must preserve the launcher intent", launcher.filterEquals(activity.get().intent))
                compose.onNodeWithText("Deadlines & inbox").assertIsDisplayed()
                compose.onNodeWithText("Upcoming (", substring = true).assertIsSelected()
                assertNull(activity.get().intent.data)
                compose.onNodeWithText("Today", substring = false).performClick()
            }
            compose.onNodeWithText("University announcements").performClick()
            activity.newIntent(WidgetRoute("overdue").intent(activity.get()))
            compose.onNodeWithText("Overdue (", substring = true).assertIsSelected()
            compose.onNodeWithTag("announcements-list").assertDoesNotExist()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun quizDeadlineFromGeneralSyncAlsoClosesChatAndUsesTheUpcomingList() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val action = requireNotNull(vn.edu.uit.mobile.data.deadlineNotificationAction(context))
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithText("Ask Study Assistant").performClick()
            compose.onNodeWithTag("assistant-screen").assertIsDisplayed()
            activity.newIntent(Intent(shadowOf(action).savedIntent))
            compose.onNodeWithText("Deadlines & inbox").assertIsDisplayed()
            compose.onNodeWithText("Upcoming (", substring = true).assertIsSelected()
            compose.onNodeWithTag("assistant-screen").assertDoesNotExist()
            assertNull(activity.get().intent.data)
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun overdueWidgetOpensTheCorrectInboxFilter() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(MainActivity::class.java, WidgetRoute("overdue").intent(context)).setup().visible()
        try {
            compose.onNodeWithText("Deadlines & inbox").assertIsDisplayed()
            compose.onNodeWithText("Overdue (", substring = true).assertIsSelected()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun privacyIsReachableWithoutSignInAndNeverCoversAnIncomingReminder() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithContentDescription("Open student profile").performClick()
            compose.onNodeWithTag("privacy-entry").assertIsDisplayed().performClick()
            compose.onNodeWithText("Campus Study Ledger Privacy Policy").assertIsDisplayed()
            compose.onNodeWithContentDescription("Close privacy policy").performClick()
            compose.onNodeWithContentDescription("Manage accounts and appearance").performClick()
            compose.onNodeWithText("Accounts & appearance").assertExists()
            compose.onAllNodesWithTag("privacy-entry").onLast().performScrollTo().performClick()
            compose.onNodeWithTag("privacy-content").assertIsDisplayed()
            activity.newIntent(WidgetRoute("deadlines").intent(context))
            compose.onNodeWithTag("privacy-content").assertDoesNotExist()
            compose.onNodeWithText("Deadlines & inbox").assertIsDisplayed()
            compose.onNodeWithText("Upcoming (", substring = true).assertIsSelected()
            assertTrue(owners.value.isEmpty())
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun tappingAWidgetClosesThePinChooserAndAccountSheet() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithContentDescription("Open student profile").performClick()
            compose.onNodeWithContentDescription("Manage accounts and appearance").performClick()
            compose.onNodeWithText("Home screen widgets").performScrollTo().performClick()
            compose.onNodeWithText("See your saved timetable without opening Campus Study Ledger.").assertIsDisplayed()
            activity.newIntent(WidgetRoute("schedule", "2026-10-26").intent(context))
            compose.onNodeWithContentDescription("Show schedule for 2026-10-26").assertIsSelected()
            compose.onNodeWithText("See your saved timetable without opening Campus Study Ledger.").assertDoesNotExist()
            compose.onNodeWithText("Accounts & appearance").assertDoesNotExist()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun scheduleWidgetClosesTimetableImageSharingAndOpensItsDate() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(MainActivity::class.java, WidgetRoute("schedule", "2026-10-26").intent(context)).setup().visible()
        try {
            compose.onNodeWithText("Share timetable image").performClick()
            compose.onNodeWithText("Share PNG").assertExists()
            activity.newIntent(WidgetRoute("schedule", "2026-10-27").intent(context))
            compose.onNodeWithContentDescription("Show schedule for 2026-10-27").assertIsSelected()
            compose.onNodeWithText("Share PNG").assertDoesNotExist()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun scheduleWidgetCanFocusAnotherDayWhilePersonalPlanningIsOpen() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(MainActivity::class.java, WidgetRoute("schedule", "2026-10-26").intent(context)).setup().visible()
        try {
            compose.onNodeWithText("Find free time").performScrollTo().performClick()
            compose.onNodeWithTag("free-time-content").assertExists()
            activity.newIntent(WidgetRoute("schedule", "2026-10-27").intent(context))
            compose.onNodeWithContentDescription("Show schedule for 2026-10-27").assertIsSelected()
            compose.onNodeWithTag("free-time-content").assertDoesNotExist()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun scheduleWidgetClosesWorkloadAndOpensItsDate() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(MainActivity::class.java, WidgetRoute("schedule", "2026-10-26").intent(context)).setup().visible()
        try {
            compose.onNodeWithText("Workload preview").performScrollTo().performClick()
            compose.onNodeWithText("Upcoming workload").assertExists()
            activity.newIntent(WidgetRoute("schedule", "2026-10-27").intent(context))
            compose.onNodeWithContentDescription("Show schedule for 2026-10-27").assertIsSelected()
            compose.onNodeWithText("Upcoming workload").assertDoesNotExist()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun workloadReloadsItsSourcesWhenTheActivityIsRecreated() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val id = repository.snapshot.value.courses.first().accountId
        owners.value = listOf(Account(id, "https://courses.uit.edu.vn", 1, "Synthetic", PortalType.MOODLE))
        repository.snapshot.value = repository.snapshot.value.copy(assignments = emptyList(), events = emptyList(), exams = emptyList(), updatedAt = kotlinx.datetime.Clock.System.now().epochSeconds)
        var activity = Robolectric.buildActivity(MainActivity::class.java, WidgetRoute("schedule", "2026-10-26").intent(context)).setup().visible()
        try {
            compose.onNodeWithText("Workload preview").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Known study time · 0 min").fetchSemanticsNodes().isNotEmpty() }
            val saved = Bundle()
            activity.saveInstanceState(saved).pause().stop().destroy()
            activity = Robolectric.buildActivity(MainActivity::class.java).setup(saved).visible()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Known study time · 0 min").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Upcoming workload").assertExists()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun revisionReloadsAfterActivityRecreationAndWidgetFocusClosesIt() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        owners.value = listOf(Account("teaching", "https://portal.uit.edu.vn", 1, "Teaching", PortalType.UIT_PORTAL))
        repository.snapshot.value = repository.snapshot.value.copy(assignments = emptyList(), events = emptyList(), exams = emptyList(), updatedAt = kotlinx.datetime.Clock.System.now().epochSeconds)
        var activity = Robolectric.buildActivity(MainActivity::class.java, WidgetRoute("schedule", "2026-10-26").intent(context)).setup().visible()
        try {
            compose.onNodeWithText("Exam revision planner").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("0 of 0 effort min completed").fetchSemanticsNodes().isNotEmpty() }
            val saved = Bundle()
            activity.saveInstanceState(saved).pause().stop().destroy()
            activity = Robolectric.buildActivity(MainActivity::class.java).setup(saved).visible()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("0 of 0 effort min completed").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Exam revision", substring = false).assertExists()
            activity.newIntent(WidgetRoute("schedule", "2026-10-27").intent(context))
            compose.onNodeWithContentDescription("Show schedule for 2026-10-27").assertIsSelected()
            compose.onNodeWithText("Exam revision", substring = false).assertDoesNotExist()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun savedItemRetainsFiltersThroughDetailCourseAndActivityRecreation() {
        val course = repository.snapshot.value.courses.first()
        val owner = Account(course.accountId, "https://courses.uit.edu.vn", 1, "Synthetic", PortalType.MOODLE)
        owners.value = listOf(owner)
        val hit = SearchWorkspaceUseCase().index(repository.snapshot.value, listOf(owner)).first { it.kind == WorkspaceSearchKind.COURSES }
        bookmarks.collection.value = BookmarkCollection(listOf(requireNotNull(bookmarkFor(hit))))
        var activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithText("Saved items").performClick()
            compose.onNodeWithText("Find a saved item").performTextInput(hit.title)
            courseFilter().performClick().assertIsSelected()
            compose.onNodeWithText("Open saved item").performScrollTo().performClick()
            compose.onNodeWithText("Open course workspace").performScrollTo().performClick()
            compose.onNodeWithText("All courses").performScrollTo().performClick()
            compose.onNodeWithText("Open course workspace").assertExists()
            compose.onNodeWithText("Saved items", substring = false).performScrollTo().performClick()
            compose.onNodeWithText("Your local study collection").assertExists()
            assertSavedFilters(hit.title)
            val saved = Bundle()
            activity.saveInstanceState(saved).pause().stop().destroy()
            activity = Robolectric.buildActivity(MainActivity::class.java).setup(saved).visible()
            assertSavedFilters(hit.title)
            if (java.lang.Boolean.getBoolean("roborazzi.test.record")) {
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(64)
                compose.waitForIdle()
                captureScreenRoboImage(File(System.getProperty("uit.preview.dir"), "bookmarks-return-390-phone.png").absolutePath)
            }
            compose.onNodeWithText("Workspace", substring = false).performScrollTo().performClick()
            compose.onNodeWithText("Course directory").assertExists()
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun savedItemRetainsItsScrollPositionAfterReturningFromDetail() {
        val original = repository.snapshot.value.courses.first()
        val courses = (1..20).map { number -> original.copy(id = number.toLong(), shortname = "SAVED$number", fullname = "Saved course $number") }
        repository.snapshot.value = repository.snapshot.value.copy(courses = courses)
        val owner = Account(original.accountId, "https://courses.uit.edu.vn", 1, "Synthetic", PortalType.MOODLE)
        owners.value = listOf(owner)
        val hits = SearchWorkspaceUseCase().index(repository.snapshot.value, listOf(owner)).filter { it.kind == WorkspaceSearchKind.COURSES }
        val items = hits.map { requireNotNull(bookmarkFor(it)) }
        bookmarks.collection.value = BookmarkCollection(items)
        val target = items.last()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            compose.onNodeWithText("Courses", substring = false).performClick()
            compose.onNodeWithText("Saved items").performClick()
            val list = compose.onNodeWithTag("bookmarks-content")
            list.performScrollToNode(hasTestTag("bookmark:${target.id}"))
            val open = compose.onNode(hasText("Open saved item") and hasAnyAncestor(hasTestTag("bookmark:${target.id}")))
            open.performScrollTo()
            val position = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
            assertTrue(position > 0f)
            open.performClick()
            compose.onNodeWithText("Saved items", substring = false).performScrollTo().performClick()
            compose.onNodeWithTag("bookmark:${target.id}").assertIsDisplayed()
            assertEquals(position, list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0.5f)
        } finally {
            activity.pause().stop().destroy()
        }
    }

    private fun courseFilter() = compose.onNode(hasText("Courses") and hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)))

    private fun assertSavedFilters(query: String) {
        compose.onNodeWithTag("bookmarks-content").performScrollToNode(hasSetTextAction())
        assertEquals(query, compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        courseFilter().assertIsSelected()
        compose.onNodeWithText("All", substring = false).assertIsNotSelected()
    }
}
