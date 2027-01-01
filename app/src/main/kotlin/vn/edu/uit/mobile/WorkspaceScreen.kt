package vn.edu.uit.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import vn.edu.uit.mobile.academic.AcademicScreen
import vn.edu.uit.mobile.authui.StudentProfileIntent
import vn.edu.uit.mobile.authui.StudentProfileScreen
import vn.edu.uit.mobile.common.today
import vn.edu.uit.mobile.courses.*
import vn.edu.uit.mobile.dashboard.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.forum.ForumScreen
import vn.edu.uit.mobile.model.Account
import vn.edu.uit.mobile.model.Course
import vn.edu.uit.mobile.model.PortalSnapshot
import vn.edu.uit.mobile.schedule.ScheduleIntent
import vn.edu.uit.mobile.schedule.ScheduleScreen
import vn.edu.uit.mobile.widgets.WidgetRoute

private enum class WorkspacePage { TAB, PROFILE, SEARCH, BOOKMARKS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkspaceModels.WorkspaceScreen(
    onUmaLogin: () -> Unit,
    announcementRoute: String?,
    onAnnouncementConsumed: () -> Unit,
    onAnnouncementPermission: () -> Unit,
    widgetRoute: WidgetRoute?,
    onWidgetRouteConsumed: () -> Unit,
    accounts: @Composable ((Account) -> Unit) -> Unit
) {
    var showAssistant by rememberSaveable { mutableStateOf(false) }
    var returnToAssistant by rememberSaveable { mutableStateOf(false) }
    var assistantSeed by rememberSaveable { mutableStateOf<String?>(null) }
    var showAnnouncements by rememberSaveable { mutableStateOf(false) }
    var announcementTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val forumState by forum.uiState.collectAsStateWithLifecycle()
    val readingState by reading.uiState.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var returnToSearch by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(WorkspacePage.TAB) }
    var bookmarksFromSearch by rememberSaveable { mutableStateOf(false) }
    var returnToBookmarks by rememberSaveable { mutableStateOf(false) }
    val bookmarkScreenState = rememberSaveableStateHolder()
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    var profileAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    fun dismissAssistantAndAnnouncements() {
        if (showAssistant || returnToAssistant) assistant.stop()
        returnToAssistant = false
        showAssistant = false
        assistantSeed = null
        showAnnouncements = false
        announcementTarget = null
    }
    fun resetNavigation() {
        dismissAssistantAndAnnouncements()
        if (page == WorkspacePage.PROFILE) studentProfile.onIntent(StudentProfileIntent.Close)
        profileAccountId = null
        if (page == WorkspacePage.SEARCH || returnToSearch || returnToBookmarks || bookmarksFromSearch) search.close()
        returnToBookmarks = false
        bookmarksFromSearch = false
        returnToSearch = false
        showAccounts = false
        forum.close()
        page = WorkspacePage.TAB
    }
    fun navigate(action: () -> Unit) {
        val change = {
            resetNavigation()
            action()
        }
        if (reading.uiState.value.open) reading.leave(change) else change()
    }
    fun openProfile(account: Account? = null) {
        navigate {
            page = WorkspacePage.PROFILE
            profileAccountId = account?.id
            studentProfile.onIntent(StudentProfileIntent.Open(account?.id))
        }
    }
    fun openCourse(course: Course) {
        courses.onIntent(CoursesIntent.Select(course))
        selected = 2
    }
    fun showNews() {
        announcementTarget = null
        showAnnouncements = true
    }
    LaunchedEffect(Unit) { if (page == WorkspacePage.PROFILE) studentProfile.onIntent(StudentProfileIntent.Open(profileAccountId)) }
    LaunchedEffect(announcementRoute) {
        if (announcementRoute != null) {
            dismissAssistantAndAnnouncements()
            showAccounts = false
            announcementTarget = announcementRoute
            showAnnouncements = true
            onAnnouncementConsumed()
        }
    }
    LaunchedEffect(widgetRoute) {
        val route = widgetRoute ?: return@LaunchedEffect
        reading.preempt()
        resetNavigation()
        when (route.destination) {
            "schedule" -> {
                selected = 1
                schedule.onIntent(ScheduleIntent.FocusDate(route.date?.let(LocalDate::parse) ?: today()))
            }
            "deadlines", "overdue" -> {
                selected = 3
                inbox.onIntent(InboxIntent.ShowDeadlines(route.destination == "overdue"))
            }
            "profile" -> {
                page = WorkspacePage.PROFILE
                studentProfile.onIntent(StudentProfileIntent.Open(null))
            }
        }
        onWidgetRouteConsumed()
    }
    fun backToAssistant() {
        forum.close()
        returnToAssistant = false
        showAssistant = true
    }
    fun backToBookmarks() {
        search.back()
        page = WorkspacePage.BOOKMARKS
        returnToBookmarks = false
    }
    fun backToSearch() {
        courses.onIntent(CoursesIntent.Back)
        returnToSearch = false
        page = WorkspacePage.SEARCH
    }
    val accountContent: @Composable () -> Unit = { accounts { openProfile(it) } }
    val sync by repository.syncState.collectAsStateWithLifecycle(SyncState())
    val snapshot by repository.snapshot.collectAsStateWithLifecycle(PortalSnapshot())
    val now = Clock.System.now().epochSeconds
    WorkspaceFrame(
        selected,
        { destination -> navigate { selected = destination } },
        { openProfile() },
        snapshot.profile.fullName,
        connected = snapshot.updatedAt > 0, syncing = sync.syncing, lastSync = snapshot.updatedAt,
        deadlineCount = snapshot.events.count { it.deadline && it.needsAction && it.start in now..(now + 7 * 86400) },
        errorMessage = sync.error?.text(),
        onSearch = { navigate { page = WorkspacePage.SEARCH } }
    ) {
        if (showAssistant) {
            key(assistantSeed) {
                val forumSeed = assistantSeed?.let(::parseForumScope)
                AssistantScreen(
                    assistant,
                    {
                        showAssistant = false
                        assistantSeed = null
                    },
                    initialUrl = assistantSeed?.takeUnless { it.startsWith("forum:") },
                    initialForum = forumSeed,
                    uma = uma,
                    onUmaLogin = onUmaLogin,
                    studentChat = studentChat,
                    onAccounts = { showAccounts = true }
                ) { url ->
                    showAssistant = false
                    assistantSeed = null
                    returnToAssistant = true
                    val target = ForumUrls.target(url)
                    if (target != null) {
                        showAnnouncements = false
                        forum.openPublicTopic(target.topicId, target.postNumber)
                    } else {
                        announcementTarget = url
                        showAnnouncements = true
                    }
                }
            }
        } else if (showAnnouncements) {
            key(announcementTarget) {
                AnnouncementsScreen(announcements, {
                    showAnnouncements = false
                    announcementTarget = null
                    if (returnToAssistant) {
                        returnToAssistant = false
                        showAssistant = true
                    }
                }, announcementTarget, onAnnouncementPermission, onAssistant = { url ->
                    assistantSeed = url
                    showAssistant = true
                })
            }
        } else if (readingState.open) {
            CourseReadingScreen(reading)
        } else if (forumState.open) {
            ForumScreen(
                forum,
                onAssistant = { scope ->
                    returnToAssistant = false
                    assistantSeed = "forum:${scope.topicId}:${scope.startNumber}:${scope.limit}"
                    showAssistant = true
                },
                onReturn = if (returnToAssistant) ::backToAssistant else null
            )
        } else if (page == WorkspacePage.BOOKMARKS) {
            // Retain filters and list position while source detail replaces the collection.
            bookmarkScreenState.SaveableStateProvider("saved-items") {
                BookmarksScreen(bookmarks, {
                    page = if (bookmarksFromSearch) WorkspacePage.SEARCH else WorkspacePage.TAB
                }) { hit ->
                    search.back()
                    search.open(hit.key)
                    if (search.uiState.value.selected == hit.key) {
                        page = WorkspacePage.SEARCH
                        returnToBookmarks = true
                    } else {
                        bookmarks.problem(BookmarkProblem.SOURCE)
                    }
                }
            }
        } else if (page == WorkspacePage.SEARCH) {
            WorkspaceSearchScreen(
                search,
                {
                    search.close()
                    page = WorkspacePage.TAB
                },
                { course ->
                    openCourse(course)
                    page = WorkspacePage.TAB
                    returnToSearch = true
                },
                bookmarks,
                {
                    page = WorkspacePage.BOOKMARKS
                    bookmarksFromSearch = true
                },
                if (returnToBookmarks) ::backToBookmarks else null,
                onOpenPdf = reading::open,
                passages = passages,
                onOpenPassagePdf = reading::openExpected
            )
        } else if (page == WorkspacePage.PROFILE) {
            StudentProfileScreen(studentProfile, onBack = { resetNavigation() }, onManageAccounts = { showAccounts = true })
        } else {
            when (selected) {
                0 -> DashboardScreen(
                    dashboard,
                    onCourse = ::openCourse,
                    onSchedule = { selected = 1 },
                    onInbox = { selected = 3 },
                    onConnect = { showAccounts = true },
                    onAnnouncements = ::showNews,
                    onAssistant = {
                        assistantSeed = null
                        showAssistant = true
                    }
                )
                1 -> ScheduleScreen(schedule, workload, revision, roomSchedule = roomSchedule, onCourse = ::openCourse)
                2 -> CoursesScreen(
                    courses,
                    study,
                    if (returnToSearch) ::backToSearch else null,
                    downloads,
                    bookmarks,
                    {
                        page = WorkspacePage.BOOKMARKS
                        bookmarksFromSearch = false
                        returnToBookmarks = false
                    },
                    practice = practice,
                    tutor = tutor,
                    knowledge = knowledge,
                    onReading = { reading.library() },
                    onOpenPdf = reading::open
                )
                3 -> InboxScreen(inbox, onForum = { forum.open() }, onAnnouncements = ::showNews)
                else -> AcademicScreen(academic, accountContent)
            }
        }
    }
    if (showAccounts) AccountSheet(onDismiss = { showAccounts = false }, content = accountContent)
}

private fun parseForumScope(seed: String): AssistantForumScope? {
    val parts = seed.split(':')
    if (parts.size != 4 || parts[0] != "forum") return null
    return AssistantForumScope(
        parts[1].toLongOrNull() ?: return null,
        parts[2].toIntOrNull() ?: return null,
        parts[3].toIntOrNull() ?: return null
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(shape = TechnicalShapes.Dialog, onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SectionHeading(stringResource(R.string.account_sheet_title), stringResource(R.string.account_sheet_detail))
            content()
        }
    }
}
