package vn.edu.uit.mobile

import androidx.activity.ComponentActivity
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.getViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.parameter.parametersOf
import vn.edu.uit.mobile.academic.AcademicViewModel
import vn.edu.uit.mobile.authui.AccountsViewModel
import vn.edu.uit.mobile.authui.StudentProfileViewModel
import vn.edu.uit.mobile.courses.*
import vn.edu.uit.mobile.dashboard.*
import vn.edu.uit.mobile.domain.PortalRepository
import vn.edu.uit.mobile.domain.StudyAiRepository
import vn.edu.uit.mobile.forum.ForumViewModel
import vn.edu.uit.mobile.schedule.RevisionViewModel
import vn.edu.uit.mobile.schedule.RoomScheduleViewModel
import vn.edu.uit.mobile.schedule.ScheduleViewModel
import vn.edu.uit.mobile.schedule.WorkloadViewModel

/** ViewModels belong to this activity. Nothing in the process graph holds the activity. */
internal class WorkspaceModels(owner: ComponentActivity) {
    val repository by owner.inject<PortalRepository>()
    val studyRepository by owner.inject<StudyAiRepository>()

    // These observers also reconcile saved data on sign-out, even on an unopened tab.
    val auth = owner.getViewModel<AccountsViewModel>()
    val schedule = owner.getViewModel<ScheduleViewModel>()
    val downloads = owner.getViewModel<OfflineDownloadsViewModel>()
    val passages = owner.getViewModel<PassageSearchViewModel>()

    val dashboard by owner.viewModel<DashboardViewModel>()
    val workload by owner.viewModel<WorkloadViewModel>()
    val roomSchedule by owner.viewModel<RoomScheduleViewModel>()
    val revision by owner.viewModel<RevisionViewModel> { parametersOf(workload) }
    val courses by owner.viewModel<CoursesViewModel>()
    val inbox by owner.viewModel<InboxViewModel>()
    val academic by owner.viewModel<AcademicViewModel>()
    val studentProfile by owner.viewModel<StudentProfileViewModel>()

    val search by owner.viewModel<WorkspaceSearchViewModel>()
    val bookmarks by owner.viewModel<BookmarksViewModel>()
    val reading by owner.viewModel<CourseReadingViewModel>()
    val study by owner.viewModel<StudyViewModel>()
    val practice by owner.viewModel<PracticeViewModel>()
    val tutor by owner.viewModel<CodeTutorViewModel>()
    val knowledge by owner.viewModel<KnowledgeViewModel>()

    val forum by owner.viewModel<ForumViewModel>()
    val assistant by owner.viewModel<AssistantViewModel>()
    val announcements by owner.viewModel<AnnouncementsViewModel>()
    val uma by owner.viewModel<UmaViewModel>()
    val studentChat by lazy {
        repository.studentContext?.let { source -> owner.getViewModel<StudentChatViewModel> { parametersOf(source) } }
    }
}
