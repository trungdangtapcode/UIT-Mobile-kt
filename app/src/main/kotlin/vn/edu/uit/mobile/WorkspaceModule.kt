package vn.edu.uit.mobile

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import vn.edu.uit.mobile.academic.AcademicViewModel
import vn.edu.uit.mobile.authui.AccountsViewModel
import vn.edu.uit.mobile.authui.StudentProfileViewModel
import vn.edu.uit.mobile.courses.*
import vn.edu.uit.mobile.dashboard.*
import vn.edu.uit.mobile.data.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.forum.ForumViewModel
import vn.edu.uit.mobile.schedule.RevisionViewModel
import vn.edu.uit.mobile.schedule.RoomScheduleViewModel
import vn.edu.uit.mobile.schedule.ScheduleViewModel
import vn.edu.uit.mobile.schedule.WorkloadViewModel

/** The UI and background workers use the same process-wide repositories. */
internal fun workspaceModule() = module {
    single { UitGraph.get(androidContext()) }
    single<PortalRepository> { get<UitGraph>().portal }
    single<AccountRepository> { get<UitGraph>().accounts }
    single<BookmarkRepository> { get<UitGraph>().bookmarks }
    single<WorkloadRepository> { get<UitGraph>().workload }
    single<RevisionRepository> { get<UitGraph>().revision }
    single<PracticeRepository> { get<UitGraph>().practice }
    single<AssistantRepository> { get<UitGraph>().assistant }
    single<StudyAiRepository> { get<UitGraph>().studyAi }
    single<AnnouncementRepository> { get<UitGraph>().announcements }
    single<RoomScheduleRepository> { get<UitGraph>().roomSchedule }
    single<ForumRepository> { get<UitGraph>().forum }
    single<KnowledgeRepository> { get<UitGraph>().knowledge }
    single<ReadingRepository> { get<UitGraph>().reading }
    single<UmaRepository> { get<UitGraph>().uma }
    single { createOfflineDownloadStorage(androidContext()) }
    single { createFreeTimeBlockStorage(androidContext()) }
    single { createOfflineCourseSourceLoader(get()) }
    single { createPassageSearchRepository(androidContext(), get(), get<PortalRepository>().snapshot, get(), get()) }

    viewModel { AccountsViewModel(get(), get()) }
    viewModel { StudentProfileViewModel(get(), get()) }
    viewModel { DashboardViewModel(get()) }
    viewModel { ScheduleViewModel(get(), get(), get()) }
    viewModel { RoomScheduleViewModel(get()) }
    viewModel { WorkloadViewModel(get(), get(), get(), sync = get<PortalRepository>().syncState) }
    viewModel { (workload: WorkloadViewModel) -> RevisionViewModel(get(), workload) }
    viewModel { CoursesViewModel(get()) }
    viewModel { InboxViewModel(get()) }
    viewModel { AcademicViewModel(get()) }
    viewModel { ForumViewModel(get()) }
    viewModel { AnnouncementsViewModel(get()) }
    viewModel { AssistantViewModel(get(), get(), get()) }
    viewModel { (source: StudentContextSource) -> StudentChatViewModel(source) }
    viewModel { UmaViewModel(get()) }

    viewModel { WorkspaceSearchViewModel(get(), get()) }
    viewModel { PassageSearchViewModel(get(), get<PortalRepository>().snapshot, get(), get()) }
    viewModel { BookmarksViewModel(get(), get(), get()) }
    viewModel { StudyViewModel(get(), get(), get()) }
    viewModel { PracticeViewModel(get(), get(), get(), get(), get()) }
    viewModel { CodeTutorViewModel(get(), get(), get(), get(), createOfflineTutorCodeLoader(get())) }
    viewModel { KnowledgeViewModel(get(), get(), get(), get(), createKnowledgeSourceLoader(get())) }
    viewModel {
        CourseReadingViewModel(
            get(),
            get(),
            get(),
            get(),
            createReadingDocumentLoader(get()),
            nativeReadingPdfFactory(androidContext().cacheDir)
        )
    }
    viewModel {
        val app = androidContext()
        OfflineDownloadsViewModel(get(), get(), get(), observeDownloadWifi(app)) { wifiOnly ->
            OfflineDownloadWorker.enqueue(app, wifiOnly)
        }
    }
}
