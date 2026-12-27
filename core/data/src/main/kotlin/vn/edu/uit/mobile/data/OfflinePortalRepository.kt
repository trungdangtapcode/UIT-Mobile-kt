package vn.edu.uit.mobile.data

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.*
import vn.edu.uit.mobile.auth.*
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.daa.*
import vn.edu.uit.mobile.database.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.moodle.*
import vn.edu.uit.mobile.network.*

class VaultAccountRepository(private val vault: SessionStore, private val store: SnapshotStore, private val materials: File? = null, private val onRemove: (String) -> Unit = {}) : AccountRepository {
    private val updates = Mutex()
    override val accounts: Flow<List<Account>> = vault.sessions.map { sessions -> sessions.map { it.account } }
    override suspend fun saveSessions(sessions: List<PortalSession>) = updates.withLock {
        vault.save(sessions)
    }
    override suspend fun remove(accountId: String) = updates.withLock {
        vault.remove(accountId)
        // Once the session is removed, cancellation must not skip its local-data cleanup.
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                onRemove(accountId)
            } finally {
                try {
                    store.delete(accountId)
                } finally {
                    materials?.let { root -> File(root, accountFolder(accountId)).deleteRecursively() }
                }
            }
        }
    }
}

/** Removal waits for an in-progress write. A writer queued behind deletion must recheck the account. */
internal class AccountSnapshotStore(private val vault: SessionStore, private val delegate: SnapshotStore) : SnapshotStore by delegate {
    private val writes = Mutex()
    override suspend fun write(accountId: String, snapshot: PortalSnapshot) = writes.withLock {
        if (vault.sessions.first().none { it.account.id == accountId }) throw SessionExpiredException()
        delegate.write(accountId, snapshot)
    }
    override suspend fun delete(accountId: String) = writes.withLock { delegate.delete(accountId) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OfflinePortalRepository(
    private val vault: SessionStore,
    private val store: SnapshotStore,
    private val fileRoot: File,
    private val dispatchers: AppDispatchers = AppDispatchers(),
    private val transportFactory: (PortalSession) -> PortalTransport = { SafePortalTransport(it) }
) : PortalRepository {
    private val mutex = Mutex()
    override val studentContext: StudentContextSource = AccountStudentContext(vault, store, mutex, dispatchers, transportFactory)
    private val state = MutableStateFlow(SyncState())
    override val syncState: StateFlow<SyncState> = state.asStateFlow()
    override val snapshot: Flow<PortalSnapshot> = vault.sessions.flatMapLatest { sessions ->
        if (sessions.isEmpty()) {
            flowOf(PortalSnapshot())
        } else {
            // Academic records, profile and services must come from the same session. A
            // missing section on the first Portal account never selects a second student.
            val academicIndex = sessions.indexOfFirst { it.account.portal == PortalType.UIT_PORTAL }.takeIf { it >= 0 }
                ?: sessions.indexOfFirst { it.account.portal == PortalType.DAA }
            combine(sessions.map { store.observe(it.account.id) }) { entries ->
                val academic = entries.getOrNull(academicIndex)
                val now = Clock.System.now().epochSeconds
                PortalSnapshot(
                    courses = entries.flatMap { it.courses }, timetable = entries.flatMap { it.timetable }, notices = entries.flatMap { it.notices },
                    exams = entries.flatMap { it.exams }, events = entries.flatMap { it.events }.map { it.displayedAt(now) }.sortedBy { it.start }, announcements = entries.flatMap { it.announcements }.sortedByDescending { it.createdAt },
                    transcript = academic?.transcript ?: AcademicTranscript(),
                    profile = academic?.profile ?: StudentProfile(),
                    sections = entries.flatMap { it.sections.entries }.associate { it.toPair() }, assignments = entries.flatMap { it.assignments },
                    calendarMonths = entries.flatMap { it.calendarMonths },
                    courseNews = entries.flatMap { it.courseNews }.sortedByDescending { it.created },
                    studentServices = academic?.studentServices,
                    daaSearchSources = sessions.indices.filter { sessions[it].account.portal == PortalType.DAA }.map { DaaSearchSource(sessions[it].account.id, entries[it].announcements, entries[it].notices) },
                    portalLinked = sessions.any { it.account.portal == PortalType.UIT_PORTAL },
                    grades = entries.flatMap { it.grades.entries }.associate { it.toPair() }, updatedAt = entries.maxOfOrNull { it.updatedAt } ?: 0
                )
            }
        }
    }.distinctUntilChanged()
    override suspend fun refresh(): AppResult<Unit, AppError> = withContext(dispatchers.io) {
        mutex.withLock {
            state.value = SyncState(syncing = true)
            var error: AppError? = null
            try {
                for (session in vault.sessions.first()) {
                    transportFactory(session).use { transport ->
                        var cached = store.read(session.account.id)
                        suspend fun save(snapshot: PortalSnapshot, refreshed: Boolean = true) {
                            val next = if (refreshed) snapshot.copy(updatedAt = Clock.System.now().epochSeconds) else snapshot
                            if (next == cached) return
                            if (session !in vault.sessions.first()) throw SessionExpiredException()
                            store.write(session.account.id, next)
                            cached = next
                        }
                        fun recordError(cause: AppError) {
                            if (error != AppError.SessionExpired) error = cause
                            if (cause == AppError.SessionExpired) throw SessionExpiredException()
                        }
                        suspend fun update(section: StudentSection? = null, block: suspend () -> PortalSnapshot): Boolean {
                            when (val result = appResult(session.account.portal) { block() }) {
                                is AppResult.Success -> save(if (section == null) result.data else result.data.recordRead(section, Clock.System.now().epochSeconds))
                                is AppResult.Failure -> {
                                    if (section != null) save(cached.recordRead(section, 0, result.error), refreshed = false)
                                    recordError(result.error)
                                    return false
                                }
                            }
                            return true
                        }
                        val calendarStart = today().let { LocalDate(it.year, it.monthNumber, 1) }
                        var calendarChecked = false
                        var coursesChecked = false
                        val result = appResult(session.account.portal) {
                            if (session.account.portal == PortalType.MOODLE) {
                                val api = MoodleGateway(transport)
                                val catalogLoaded = update { cached.copy(courses = api.courses()) }
                                val reads = api.readCalendar(calendarStart, SYNC_MONTHS)
                                calendarChecked = true
                                val loaded = reads.any { it.result is AppResult.Success }
                                if (loaded || catalogLoaded || cached.events.isNotEmpty() || cached.calendarMonths.isNotEmpty()) {
                                    val at = Clock.System.now().epochSeconds
                                    val failure = reads.mapNotNull { (it.result as? AppResult.Failure)?.error }.lastOrNull()
                                    save(cached.mergeCalendar(session.account.id, reads, at).recordRead(StudentSection.DEADLINES, at, failure), loaded)
                                }
                                reads.forEach { read -> (read.result as? AppResult.Failure)?.let { recordError(it.error) } }
                                val details = api.refreshCourses(session.account.id, cached, catalogLoaded)
                                save(details.snapshot, details.anySuccess)
                                coursesChecked = true
                                details.error?.let(::recordError)
                            } else if (session.account.portal == PortalType.UIT_PORTAL) {
                                val api = UitPortalClient(transport)
                                update(StudentSection.TIMETABLE) { cached.copy(timetable = api.timetable()) }
                                update { cached.copy(exams = api.exams()) }
                                update { cached.copy(profile = api.profile()) }
                                update(StudentSection.GRADES) { cached.withTranscript(api.transcript()) }
                            } else {
                                val api = DaaClient(transport)
                                update { cached.copy(timetable = api.timetable()) }
                                update { cached.copy(exams = api.exams()) }
                                update { cached.copy(notices = api.changes()) }
                                update { cached.copy(announcements = api.announcements()) }
                                update { cached.copy(profile = api.profile()) }
                                update { cached.copy(transcript = api.transcript()) }
                            }
                        }
                        if (result is AppResult.Failure) {
                            if (error != AppError.SessionExpired) error = result.error
                            if (result.error == AppError.SessionExpired && session in vault.sessions.first()) {
                                val sections = when (session.account.portal) {
                                    PortalType.UIT_PORTAL -> listOf(StudentSection.TIMETABLE, StudentSection.GRADES, StudentSection.TUITION)
                                    PortalType.MOODLE -> listOf(StudentSection.DEADLINES)
                                    PortalType.DAA -> emptyList()
                                }
                                var retained = cached
                                if (session.account.portal == PortalType.MOODLE) {
                                    if (!calendarChecked) {
                                        retained = retained.mergeCalendar(session.account.id, failedCalendar(calendarStart, SYNC_MONTHS, result.error), 0)
                                    }
                                    if (!coursesChecked) {
                                        retained = retained.copy(courseNews = retained.courseNews.map { it.copy(stale = true) })
                                    }
                                }
                                save(sections.fold(retained) { data, section -> data.recordRead(section, 0, result.error) }, refreshed = false)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = AppError.NetworkOffline
            } finally {
                state.value = SyncState(error = error)
            }
            error?.let { AppResult.Failure(it) } ?: AppResult.Success(Unit)
        }
    }
    override suspend fun studentProfile(accountId: String): AppResult<StudentProfileDetails, AppError> = appResult(PortalType.UIT_PORTAL) {
        withContext(dispatchers.io) {
            val (selected, portal) = profileSessions(accountId)
            transportFactory(portal).use { transport ->
                val api = UitPortalClient(transport)
                var details = api.profileDetails()
                if (details.sections.any { it.id == "insurance" }) {
                    val insurance = when (val result = appResult(PortalType.UIT_PORTAL) { api.profileInsurance() }) {
                        is AppResult.Success -> result.data
                        is AppResult.Failure -> ProfileSection("insurance", "Insurance", emptyList(), if (result.error == AppError.SessionExpired) ServiceFailureKind.SIGN_IN else ServiceFailureKind.UNAVAILABLE)
                    }
                    details = details.copy(sections = details.sections.map { if (it.id == "insurance") insurance else it })
                }
                val portrait = when (val photo = appResult(PortalType.UIT_PORTAL) { api.profilePortrait() }) {
                    is AppResult.Success -> photo.data
                    else -> null
                }
                details = details.copy(accountId = accountId, portrait = portrait, fetchedAt = Clock.System.now().epochSeconds)
                checkProfileSessions(selected, portal)
                details
            }
        }
    }
    override suspend fun studentProfileScan(accountId: String, documentId: String): AppResult<ProfileScan, AppError> = appResult(PortalType.UIT_PORTAL) {
        withContext(dispatchers.io) {
            val (selected, portal) = profileSessions(accountId)
            transportFactory(portal).use { transport ->
                val scan = UitPortalClient(transport).profileScan(documentId)
                checkProfileSessions(selected, portal)
                scan
            }
        }
    }
    private suspend fun profileSessions(accountId: String): Pair<PortalSession, PortalSession> {
        val sessions = vault.sessions.first()
        val selected = sessions.firstOrNull { it.account.id == accountId } ?: throw SessionExpiredException()
        val portal = when {
            selected.account.portal == PortalType.UIT_PORTAL -> selected
            selected.account.portal == PortalType.MOODLE && selected.account.baseUrl == "https://courses.uit.edu.vn" -> sessions.firstOrNull { it.account.portal == PortalType.UIT_PORTAL && it.account.userId == selected.account.userId }
            else -> null
        } ?: throw IllegalArgumentException("This account has no linked UIT Portal profile. Sign in with UIT SSO to link it.")
        return selected to portal
    }
    private suspend fun checkProfileSessions(selected: PortalSession, portal: PortalSession) {
        val current = vault.sessions.first()
        if (current.none { it.account == selected.account } || current.none { it.account == portal.account }) throw SessionExpiredException()
    }
    override suspend fun refreshStudentServices(): AppResult<Unit, AppError> = withContext(dispatchers.io) {
        mutex.withLock {
            val session = vault.sessions.first().firstOrNull { it.account.portal == PortalType.UIT_PORTAL }
                ?: return@withLock AppResult.Failure(AppError.SessionExpired)
            var cached = store.read(session.account.id)
            var services = cached.studentServices ?: StudentServicesSnapshot()
            var firstError: AppError? = null
            val issues = services.issues.associateBy { it.key }.toMutableMap()
            suspend fun persist() {
                services = services.copy(issues = issues.values.toList())
                cached = cached.copy(studentServices = services)
                store.write(session.account.id, cached)
            }
            suspend fun attempt(key: String, read: suspend () -> StudentServicesSnapshot): Boolean = when (val result = appResult(PortalType.UIT_PORTAL) { read() }) {
                is AppResult.Success -> {
                    services = result.data
                    issues.remove(key)
                    if (key == "tuition") cached = cached.recordRead(StudentSection.TUITION, Clock.System.now().epochSeconds)
                    persist()
                    true
                }
                is AppResult.Failure -> {
                    firstError = firstError ?: result.error
                    val failure = result.error.asServiceFailure()
                    if (key == "tuition") cached = cached.recordRead(StudentSection.TUITION, 0, result.error)
                    issues[key] = ServiceIssue(key, failure)
                    persist()
                    failure != ServiceFailureKind.SIGN_IN
                }
            }
            when (
                val result = appResult(PortalType.UIT_PORTAL) {
                    transportFactory(session).use { transport ->
                        val api = StudentServicesClient(transport)
                        if (!attempt("tuition") { services.copy(tuition = api.tuition().copy(fetchedAt = Clock.System.now().epochSeconds)) }) return@use
                        for (kind in ProcedureKind.entries) {
                            if (!attempt(kind.name) {
                                    val section = api.procedure(kind).copy(fetchedAt = Clock.System.now().epochSeconds)
                                    services.copy(procedures = services.procedures.filterNot { it.kind == kind } + section)
                                }
                            ) {
                                return@use
                            }
                        }
                        attempt("graduation") { services.copy(graduation = api.graduation().copy(fetchedAt = Clock.System.now().epochSeconds)) }
                    }
                }
            ) {
                is AppResult.Failure -> firstError = result.error
                else -> Unit
            }
            firstError?.let { AppResult.Failure(it) } ?: AppResult.Success(Unit)
        }
    }
    override suspend fun calendar(year: Int, month: Int): AppResult<Unit, AppError> = withContext(dispatchers.io) {
        if (year !in 1970..9998 || month !in 1..12) return@withContext AppResult.Failure(AppError.ValidationError("Invalid calendar month"))
        val first = LocalDate(year, month, 1)
        mutex.withLock {
            var error: AppError? = null
            for (session in vault.sessions.first().filter { it.account.portal == PortalType.MOODLE }) {
                val account = session.account.id
                val result = appResult(PortalType.MOODLE) {
                    val reads = transportFactory(session).use { MoodleGateway(it).readCalendar(first, 1) }
                    val old = store.read(account)
                    if (session !in vault.sessions.first()) throw SessionExpiredException()
                    val at = Clock.System.now().epochSeconds
                    val failure = (reads.single().result as? AppResult.Failure)?.error
                    store.write(account, old.mergeCalendar(account, reads, at).recordRead(StudentSection.DEADLINES, at, failure))
                    reads.single().result
                }
                val failure = when (result) {
                    is AppResult.Failure -> result.error
                    is AppResult.Success -> (result.data as? AppResult.Failure)?.error
                }
                if (failure != null && error != AppError.SessionExpired) error = failure
            }
            error?.let { AppResult.Failure(it) } ?: AppResult.Success(Unit)
        }
    }
    private suspend fun <T> withCourse(course: Course, block: suspend (MoodleGateway, PortalTransport) -> T): AppResult<T, AppError> = appResult(PortalType.MOODLE) {
        withContext(dispatchers.io) {
            val session = vault.sessions.first().firstOrNull { it.account.id == course.accountId } ?: throw SessionExpiredException()
            transportFactory(session).use { block(MoodleGateway(it), it) }
        }
    }
    private suspend fun <T> withActive(block: suspend (MoodleGateway) -> T): AppResult<T, AppError> = appResult(PortalType.MOODLE) {
        withContext(dispatchers.io) {
            val session = vault.sessions.first().firstOrNull { it.account.portal == PortalType.MOODLE } ?: throw SessionExpiredException()
            transportFactory(session).use { block(MoodleGateway(it)) }
        }
    }
    override suspend fun courseDetails(course: Course): AppResult<List<CourseSection>, AppError> = withCourse(course) { api, _ ->
        val sections = api.sections(course.id)
        mutex.withLock {
            val old = store.read(course.accountId)
            store.write(course.accountId, old.copy(sections = old.sections + ("${course.accountId}:${course.id}" to sections)))
        }
        sections
    }
    override suspend fun assignments(course: Course): AppResult<List<Assignment>, AppError> = withCourse(course) { api, _ ->
        val assignments = api.assignments(course.id)
        mutex.withLock {
            val old = store.read(course.accountId)
            store.write(course.accountId, old.copy(assignments = old.assignments.filterNot { it.courseId == course.id } + assignments))
        }
        assignments
    }
    override suspend fun submission(course: Course, assignment: Assignment) = withCourse(course) { api, _ ->
        val status = api.submission(assignment)
        mutex.withLock {
            val old = store.read(course.accountId)
            store.write(
                course.accountId,
                old.copy(
                    events = old.events.map { event ->
                        if (event.accountId == course.accountId && event.courseId == course.id && event.assignmentId == assignment.id) {
                            event.withExtension(status, Clock.System.now().epochSeconds).copy(submitted = status.submitted, needsAction = !status.submitted)
                        } else {
                            event
                        }
                    }
                )
            )
        }
        status
    }
    override suspend fun submitFile(course: Course, assignment: Assignment, name: String, bytes: ByteArray, confirmed: Boolean) = withCourse(course) { api, _ -> api.submitFile(assignment, name, bytes, confirmed) }
    override suspend fun discussions(course: Course, module: CourseModule) = withCourse(course) { api, _ -> api.discussions(module) }
    override suspend fun reply(course: Course, postId: Long, message: String) = withCourse(course) { api, _ -> api.reply(postId, message) }
    override suspend fun grades(course: Course) = withCourse(course) { api, _ ->
        val grades = api.grades(course.id)
        mutex.withLock {
            val old = store.read(course.accountId)
            store.write(course.accountId, old.copy(grades = old.grades + ("${course.accountId}:${course.id}" to grades)))
        }
        grades
    }
    override suspend fun participants(course: Course) = withCourse(course) { api, _ -> api.participants(course.id) }
    override suspend fun notifications() = withActive { it.notifications() }
    override suspend fun markRead(id: Long?) = withActive { it.markRead(id) }
    override suspend fun conversations() = withActive { it.conversations() }
    override suspend fun messages(conversationId: Long) = withActive { it.messages(conversationId) }
    override suspend fun sendMessage(conversationId: Long, text: String) = withActive { it.sendMessage(conversationId, text) }
    override suspend fun download(course: Course, file: CourseFile) = withCourse(course) { _, transport ->
        val destination = materialDestination(fileRoot, course, file)
        verifiedMaterial(destination)?.let { return@withCourse it }
        val downloaded = transport.download(file.url, destination)
        if (vault.sessions.first().none { it.account.id == course.accountId }) {
            destination.delete()
            File(destination.path + ".sha256").delete()
            throw SessionExpiredException()
        }
        currentCoroutineContext().ensureActive()
        writeMaterialChecksum(destination, downloaded.sha256)
        downloaded
    }
    override suspend fun inspectH5p(course: Course, file: CourseFile) = withCourse(course) { _, transport -> H5pPackageReader().read(transport.request(file.url)) }
}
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
    val accounts: AccountRepository = VaultAccountRepository(vault, store, File(app.filesDir, "materials")) { id ->
        runCatching { AssignmentReminderNotifier(app).cancel(id) }
        try {
            studyStorage.removeAccount(id)
        } finally {
            try {
                bookmarkStorage.removeAccount(id)
            } finally {
                try {
                    workloadStorage.removeAccount(id)
                } finally {
                    try {
                        revisionStorage.removeAccount(id)
                    } finally {
                        try {
                            practiceStorage.removeAccount(id)
                        } finally {
                            try {
                                readingStorage.removeAccount(id)
                            } finally {
                                knowledgeStorage.removeAccount(id)
                            }
                        }
                    }
                }
            }
        }
    }
    val bookmarks: BookmarkRepository = LocalBookmarkRepository(bookmarkStorage, accounts)
    val workload: WorkloadRepository = LocalWorkloadRepository(workloadStorage, accounts, store)
    val revision: RevisionRepository = LocalRevisionRepository(revisionStorage, accounts)
    val practice: PracticeRepository = LocalPracticeRepository(practiceStorage, accounts)
    val knowledge: KnowledgeRepository = LocalKnowledgeRepository(knowledgeStorage, accounts)
    val announcements: AnnouncementRepository = createAnnouncementRepository(app)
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

internal fun accountFolder(accountId: String): String = MessageDigest.getInstance("SHA-256").digest(accountId.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
