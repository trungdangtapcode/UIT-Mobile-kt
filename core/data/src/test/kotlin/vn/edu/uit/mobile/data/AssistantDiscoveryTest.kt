package vn.edu.uit.mobile.data

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import vn.edu.uit.mobile.daa.AnnouncementRemote
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.forum.network.ForumTransport

class AssistantDiscoveryTest {
    private val portal = AnnouncementSource.PORTAL
    private val scope = AssistantScope(online = true, discoverForum = true)
    private val notice = OfficialAnnouncement("https://portal.uit.edu.vn/bai-viet/rules", portal, "Clinic timetable", "2026-10-15")
    private val forumCalls = mutableListOf<ForumRequest>()
    private val published = mutableListOf<String>()
    private var forumError: ForumException? = null
    private var offline = false
    private var pause: CompletableDeferred<Unit>? = null
    private val guest = AnonymousAssistantForumSource(object : ForumTransport {
        override suspend fun get(request: ForumRequest): String {
            forumCalls += request
            forumError?.let { throw it }
            return when (request) {
                is ForumRequest.Search -> """{"grouped_search_result":{},"topics":[{"id":8,"posts_count":1,"title":"Khám sức khỏe 2026–2027"}],"posts":[{"id":10,"topic_id":8,"post_number":1,"blurb":"Excerpt only"}]}"""
                is ForumRequest.Topic -> """{"archetype":"regular","id":8,"title":"Khám sức khỏe 2026–2027","post_stream":{"stream":[10],"posts":[{"id":10,"topic_id":8,"post_number":1,"username":"staff","version":1,"cooked":"<p>Follow the <a href='https://portal.uit.edu.vn/bai-viet/rules'>published timetable</a> from UIT. <a href='https://portal.uit.edu.vn/sinh-vien/ho-so'>Profile</a></p>"}]}}"""
                else -> error("Unexpected Forum request")
            }
        }
        override suspend fun image(url: String): ByteArray = error("No media requests")
    })
    private val remote = object : AnnouncementRemote {
        override suspend fun list(source: AnnouncementSource, page: Int): AnnouncementPage {
            published += source.page(page)
            if (offline) throw IOException()
            return AnnouncementPage(if (page == 0) emptyList() else listOf(notice), page == 0)
        }
        override suspend fun article(item: OfficialAnnouncement): OfficialAnnouncement {
            published += item.url
            pause?.await()
            if (offline) throw IOException()
            require(item.url == notice.url)
            return notice.copy(bodyHtml = "<p>The appointment window closed in October.</p>")
        }
        override suspend fun image(url: String): ByteArray = error("No media requests")
    }
    private val repository = LocalAnnouncementRepository(remote, AssistantMemory())
    private fun turn(text: String, selection: AssistantScope = scope) = AssistantDiscovery(repository, guest, selection, text, "", {}, {})

    @Test fun discoveryUsesOnlyPublicVocabularyAndOpaqueHandlesThenReadsLinkedNotice() = runTest {
        val search = turn("Kham suc khoe 2026-2027 for 99999999, GPA 9.3")
        val hits = search.search("give me 99999999", "all", null, 0)
        assertEquals(listOf(ForumRequest.Search("khám sức khỏe", 1)), forumCalls)
        assertEquals(1, hits.size)
        assertTrue(search.evidence.isEmpty())
        assertTrue(runCatching { search.read("https://forum.uit.edu.vn/t/8") }.isFailure)
        assertTrue(runCatching { search.read("topic_8") }.isFailure)
        val read = search.read(hits.single().id)
        assertEquals(2, read.size)
        assertEquals(8L, read.first().forum?.topicId)
        assertEquals("The appointment window closed in October.", read.last().paragraphs.single())
        assertEquals(listOf(portal.page(0), notice.url), published)
        assertTrue(repository.state.value.items.single().unread)
        val citation = AssistantReference(read.last().id, 0, read.last().paragraphs.single())
        val fact = AssistantFact(AssistantFactKind.FACT, "The appointment window closed in October.", listOf(citation))
        val turn = AssistantTurn("t", "Question", 10, AssistantTurnStatus.COMPLETE, listOf(fact), read, discovery = search.report())
        val stored = AssistantLibrary(listOf(AssistantWorkspace("w", "Campus", scope, 1, listOf(turn))))
        assertEquals(stored, AssistantCodec.decode(AssistantCodec.encode(stored)))
        val narrowed = AssistantCodec.encode(stored).replace("\"discoverForum\":true", "\"discoverForum\":false")
        assertTrue(runCatching { AssistantCodec.decode(narrowed) }.isFailure)
    }

    @Test fun pinnedAndDisabledSourcesCannotBecomeGeneralSearch() = runTest {
        assertTrue(runCatching { turn("query", scope.copy(urls = setOf(notice.url))) }.isFailure)
        assertTrue(runCatching { turn("query", scope.copy(forum = AssistantForumScope(8))) }.isFailure)
        val search = turn("ksk", scope.copy(discoverForum = false))
        assertTrue(search.search("", "all", null, 0).isEmpty())
        val next = search.search("clinic", "PORTAL", null, 1).single()
        repository.configure(portal, false)
        assertTrue(runCatching { search.read(next.id) }.isFailure)
        assertTrue(forumCalls.isEmpty())
        assertFalse(notice.url in published)
        val revoked = turn("ksk", scope.copy(discoverForum = false))
        assertTrue(revoked.search("", "all", null, 0).isEmpty())
        assertEquals(DiscoveryStatus.DISABLED, revoked.report().status)
    }

    @Test fun networkFailureRateLimitAndCancellationAreDistinctFromAnEmptySearch() = runTest {
        val empty = turn("nothing", scope.copy(discoverForum = false))
        assertTrue(empty.search("none", "all", null, 0).isEmpty())
        assertEquals(DiscoveryStatus.EMPTY, empty.report().status)
        offline = true
        val inaccessible = turn("ksk", scope.copy(discoverForum = false))
        inaccessible.search("", "all", null, 0)
        assertEquals(DiscoveryStatus.OFFLINE, inaccessible.report().status)
        forumError = ForumException(ForumFailure.RATE_LIMIT, 60)
        val limited = turn("ksk")
        limited.search("", "forum", null, 0)
        assertEquals(DiscoveryStatus.RATE_LIMITED, limited.report().status)
        limited.search("", "forum", null, 1)
        assertEquals(1, forumCalls.size)
        offline = false
        val request = turn("clinic", scope.copy(discoverForum = false))
        request.search("", "all", null, 0)
        val hit = request.search("", "all", null, 1).single()
        pause = CompletableDeferred()
        val job = launch { request.read(hit.id) }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        assertTrue(request.evidence.isEmpty())
    }

    @Test fun searchWithoutAProviderPersistsOnlyVerifiedExcerptsAndNoModelCall() = runTest {
        val memory = AssistantMemory()
        val workspaces = LocalAssistantRepository(memory, repository, { error("Unexpected model access") }, guest)
        val id = workspaces.create("Public search", scope)
        workspaces.search(id, "Khám sức khỏe ở nơi khác", "Vietnamese")
        val turn = AssistantCodec.decode(requireNotNull(memory.read("library"))).workspaces.single().turns.single()
        assertEquals(AssistantTurnStatus.COMPLETE, turn.status)
        assertTrue(turn.model.isEmpty())
        assertEquals(2, turn.evidence.size)
        assertTrue(turn.facts.all { it.text == it.references.single().quote })
        AssistantRules.verify(turn.facts, turn.evidence)
    }

    @Test fun realToolLoopCanOnlyCiteReadDocumentsAndKeepsTheStudentInControl() = runTest {
        val memory = AssistantMemory()
        val calls = mutableListOf<JsonObject>()
        val answer = AssistantModel { payload ->
            calls += payload
            assertTrue(payload.getValue("discovery").jsonPrimitive.boolean)
            val output = payload.getValue("input").jsonArray.last().jsonObject["output"]?.jsonPrimitive?.content
            when (calls.size) {
                1 -> assistantOutput(assistantCall("find", "search_uit", """{"query":"khám sức khỏe","source":"all","academic_year":null,"page":0}"""))
                2 -> {
                    val handle = Json.parseToJsonElement(requireNotNull(output)).jsonObject.getValue("hits").jsonArray.first().jsonObject.getValue("source_id").jsonPrimitive.content
                    assistantOutput(assistantCall("read", "read_uit_source", """{"source_id":"$handle"}"""))
                }
                else -> {
                    val noticeId = Json.parseToJsonElement(requireNotNull(output)).jsonObject.getValue("documents").jsonArray.last().jsonObject.getValue("id").jsonPrimitive.content
                    assistantAnswer("""[{"kind":"FACT","text":"The appointment window closed in October.","references":[{"evidenceId":"$noticeId","paragraph":0,"quote":"closed in October"}]}]""")
                }
            }
        }
        val repo = LocalAssistantRepository(memory, repository, { answer }, guest)
        val workspace = repo.create("Campus", scope)
        repo.ask(workspace, "khám sức khỏe", "Vietnamese")
        val result = AssistantCodec.decode(requireNotNull(memory.read("library"))).workspaces.single().turns.single()
        assertEquals(3, calls.size)
        assertEquals(2, result.discovery?.documents)
        assertEquals(AssistantTurnStatus.COMPLETE, result.status)
        assertEquals(listOf("search_uit", "read_uit_source"), result.events.map { it.tool })
        assertTrue(result.evidence.any { it.source == portal })
    }

    @Test fun frozenCorpusRecognizesAliasesBodiesAndAcademicYear() {
        val corpus = listOf(
            CampusDocument("gift", "Thông báo nhận quà tặng đầu năm học 2026-2027", "", "2026-11-02"),
            CampusDocument("old", "Nhận quà tặng năm học 2024-2025", "", "2024-10-30"),
            CampusDocument("jobs", "UIT Job Fair: nhận quà tặng tại gian hàng", "", "2026-11-04"),
            CampusDocument("clinic", "Đăng ký khám sức khỏe sinh viên", "", "2026-10-16"),
            CampusDocument("bank", "Hướng dẫn tài khoản", "", "2026-10-30", "PVComBank nhận học bổng và cập nhật chi nhánh"),
            CampusDocument("register", "Điều chỉnh đăng ký học phần", "", "2026-09-02", corrected = true),
            CampusDocument("insurance", "Thời hạn bảo hiểm y tế", "", "2026-11-08"),
            CampusDocument("grades", "Lịch các buổi chấm đồ án", "", "2026-12-16"),
            CampusDocument("books", "Thư viện", "", "2026-11-15", "gia hạn mượn giáo trình")
        )
        val questions = mapOf(
            "qua dau nam hoc 2026-2027" to "gift",
            "nhận quà năm học 2026–2027" to "gift",
            "gift 2026-2027" to "gift",
            "KSK" to "clinic",
            "Kham suc khoe" to "clinic",
            "khám sk sinh viên" to "clinic",
            "PVComBank" to "bank",
            "ĐKHP" to "register",
            "BHYT" to "insurance",
            "gia hạn mượn giáo trình" to "books"
        )
        var baseline = 0
        var found = 0
        questions.forEach { (q, expected) ->
            val tokens = announcementText(q).split(" ").distinct()
            val old = corpus.map { d -> d to tokens.count { it in announcementText(d.title + " " + d.excerpt) } }
                .filter { it.second > 0 }.sortedWith(compareByDescending<Pair<CampusDocument, Int>> { it.second }.thenByDescending { it.first.date })
            if (old.take(5).any { it.first.id == expected }) baseline++
            val ranked = CampusRanking.rank(CampusVocabulary.query(q), corpus)
            if (ranked.take(5).any { it.id == expected }) found++
            assertEquals(q, expected, ranked.firstOrNull()?.id)
        }
        println("Frozen query count=${questions.size} baseline_recall_at_5=$baseline new_recall_at_5=$found")
        assertEquals(questions.size, found)
    }
}
