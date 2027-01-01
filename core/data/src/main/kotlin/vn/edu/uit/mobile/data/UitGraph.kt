package vn.edu.uit.mobile.data

import android.content.Context
import java.io.File
import vn.edu.uit.mobile.auth.EncryptedSessionVault
import vn.edu.uit.mobile.database.RoomSnapshotStore
import vn.edu.uit.mobile.database.UitDatabase
import vn.edu.uit.mobile.domain.*

/** Process-wide data dependencies shared by the activity, widgets and workers. */
class UitGraph(context: Context) {
    private val app = context.applicationContext
    val database = UitDatabase.create(app)
    val vault = EncryptedSessionVault(app)
    val store: SnapshotStore = AccountSnapshotStore(vault, RoomSnapshotStore(database))
    private val studyStorage = StudyPrivateStorage(app)
    private val bookmarkStorage = StudyPrivateStorage(app, "bookmarks", "uit.bookmarks.v1")
    private val workloadStorage = StudyPrivateStorage(app, "workload", "uit.workload.v1")
    private val revisionStorage = StudyPrivateStorage(app, "revision", "uit.revision.v1")
    private val practiceStorage = StudyPrivateStorage(app, "practice", "uit.practice.v1")
    private val knowledgeStorage = StudyPrivateStorage(app, "knowledge", "uit.knowledge.v1")
    private val readingStorage = StudyPrivateStorage(app, "reading", "uit.reading.v1")
    private val accountStores = listOf(
        studyStorage,
        bookmarkStorage,
        workloadStorage,
        revisionStorage,
        practiceStorage,
        readingStorage,
        knowledgeStorage
    )
    val accounts: AccountRepository = VaultAccountRepository(vault, store, File(app.filesDir, "materials")) { id ->
        runCatching { AssignmentReminderNotifier(app).cancel(id) }
        clearAccountData(id, accountStores)
    }
    val bookmarks: BookmarkRepository = LocalBookmarkRepository(bookmarkStorage, accounts)
    val workload: WorkloadRepository = LocalWorkloadRepository(workloadStorage, accounts, store)
    val revision: RevisionRepository = LocalRevisionRepository(revisionStorage, accounts)
    val practice: PracticeRepository = LocalPracticeRepository(practiceStorage, accounts)
    val knowledge: KnowledgeRepository = LocalKnowledgeRepository(knowledgeStorage, accounts)
    val announcements: AnnouncementRepository = createAnnouncementRepository(app)
    val roomSchedule: RoomScheduleRepository = createRoomScheduleRepository(app)
    val forum: ForumRepository = createForumRepository(app)
    val reading: ReadingRepository = LocalReadingRepository(readingStorage, accounts)
    val studyAi = ConnectedStudyAiRepository(studyStorage, accounts, chatGptReturnUri = "uitmobile-chatgpt://${app.packageName}/return")
    val uma: UmaRepository = createUmaRepository(app)
    val assistant: AssistantRepository = createAssistantRepository(app, announcements, studyAi)
    val portal: PortalRepository = OfflinePortalRepository(vault, store, File(app.filesDir, "materials"))
    companion object {
        @Volatile private var instance: UitGraph? = null
        fun get(context: Context): UitGraph = instance ?: synchronized(this) { instance ?: UitGraph(context).also { instance = it } }
    }
}
