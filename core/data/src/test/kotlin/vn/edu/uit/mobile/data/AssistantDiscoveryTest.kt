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
        val older = AssistantCodec.encode(stored).replace("\"vocabulary\":2", "\"vocabulary\":1")
        assertEquals(1, AssistantCodec.decode(older).workspaces.single().turns.single().discovery?.vocabularyVersion)
        assertEquals(older, AssistantCodec.encode(AssistantCodec.decode(older)))
        val narrowed = AssistantCodec.encode(stored).replace("\"discoverForum\":true", "\"discoverForum\":false")
        assertTrue(runCatching { AssistantCodec.decode(narrowed) }.isFailure)
    }

    @Test fun studentCardParaphraseReturnsTheRequirementAlongsideTheLocation() {
        val item = AssistantEvidence(
            id = "gift",
            url = "https://portal.uit.edu.vn/bai-viet/test",
            source = AnnouncementSource.PORTAL,
            title = "Nhận quà đầu năm học",
            publishedDate = "2026-11-02",
            fetchedAt = 1,
            version = "fixture",
            paragraphs = listOf("Nhận quà trước phòng A103.", "Sinh viên phải xuất trình thẻ sinh viên.")
        )
        for (prompt in listOf("Nhan qua o dau, can the SV khong?", "Nhận quà ở đâu, cần thẻ sinh viên không?", "Where do I collect my gift? Do I need a student card?")) {
            val facts = CampusExcerpts.select(CampusVocabulary.query(prompt), listOf(item))
            AssistantRules.verify(facts, listOf(item))
            assertEquals(listOf(0, 1), facts.flatMap { it.references }.map { it.paragraph })
        }
    }

    @Test fun bankFollowUpsPrioritizeTheRequestedDetailOverEarlierGeneralBankText() {
        val item = AssistantEvidence(
            id = "bank",
            url = "https://ctsv.uit.edu.vn/bai-viet/test",
            source = AnnouncementSource.CTSV,
            title = "Thông tin ngân hàng nhận học bổng",
            publishedDate = "2026-11-05",
            fetchedAt = 1,
            version = "fixture",
            paragraphs = listOf(
                "Ngân hàng chi trả học bổng theo thông báo.",
                "Tài khoản mở ở chi nhánh khác vẫn dùng được.",
                "Dùng số tài khoản gốc, không dùng số điện thoại định danh."
            )
        )
        val first = "Ngân hàng nào nhận học bổng?"
        val branch = "Vậy tài khoản ở chi nhánh khác dùng được không?"
        val alias = "Vậy dùng số điện thoại được không?"
        val branchQuery = CampusVocabulary.query(branch, first)
        val branchFacts = CampusExcerpts.select(branchQuery, listOf(item), branch)
        assertEquals(1, branchFacts.first().references.single().paragraph)
        val aliasFacts = CampusExcerpts.select(CampusVocabulary.query(alias, branchQuery.text), listOf(item), alias)
        assertEquals(2, aliasFacts.first().references.single().paragraph)
        AssistantRules.verify(branchFacts, listOf(item))
        AssistantRules.verify(aliasFacts, listOf(item))
    }

    @Test fun scholarshipPaymentQuestionCitesAnExplicitUnknownInsteadOfAnUpdateCutoff() {
        val notice = AssistantEvidence(
            id = "bank",
            url = "https://ctsv.uit.edu.vn/bai-viet/test",
            source = AnnouncementSource.CTSV,
            title = "Thông tin nhận học bổng",
            publishedDate = "2026-11-05",
            fetchedAt = 1,
            version = "fixture",
            paragraphs = listOf(
                "Cập nhật tài khoản trước 08:00 ngày 09/11/2026.",
                "Trường chưa công bố ngày sinh viên nhận tiền học bổng."
            )
        )
        val prompt = "Vậy khi nào tiền học bổng về?"
        val query = CampusVocabulary.query(prompt, "Hạn cập nhật tài khoản học bổng là khi nào?")
        val facts = CampusExcerpts.select(query, listOf(notice), prompt)
        AssistantRules.verify(facts, listOf(notice))
        assertEquals(listOf(1), facts.flatMap { it.references }.map { it.paragraph })
        val noPayment = CampusExcerpts.select(query, listOf(notice.copy(paragraphs = notice.paragraphs.take(1))), prompt)
        assertEquals(AssistantFactKind.UNKNOWN, noPayment.single().kind)
        val dated = notice.copy(paragraphs = listOf(notice.paragraphs.first(), "Trường chi trả học bổng vào ngày 25/11/2026."))
        val datedFacts = CampusExcerpts.select(query, listOf(dated), prompt)
        assertEquals(listOf(1), datedFacts.flatMap { it.references }.map { it.paragraph })
    }

    @Test fun courseRegistrationRejectsTheOtherSemesterOfTheSameAcademicYear() {
        val query = CampusVocabulary.query("Có đổi lịch đăng ký học phần HK1 năm 2026–2027 không?")
        assertFalse(CampusRanking.compatibleSemester(query, "Kế hoạch ĐKHP HK2 năm học 2026–2027"))
        assertTrue(CampusRanking.compatibleSemester(query, "Điều chỉnh đăng ký học phần học kỳ 1 năm học 2026–2027"))
        assertTrue(CampusRanking.compatibleSemester(query, "Thông báo đăng ký học phần"))
    }

    @Test fun courseRegistrationQuestionKeepsDistinctDatedCohortInstructions() {
        val notice = AssistantEvidence(
            id = "amendment",
            url = "https://portal.uit.edu.vn/bai-viet/test",
            source = AnnouncementSource.PORTAL,
            title = "Điều chỉnh lịch đăng ký học phần",
            publishedDate = "2026-08-01",
            fetchedAt = 1,
            version = "fixture",
            paragraphs = listOf(
                "Việc điều chỉnh lịch đăng ký học phần áp dụng cho từng khóa.",
                "Ngày 06/08/2026: Khóa tuyển năm 2023.",
                "Ngày 07/08/2026: Khóa tuyển năm 2024.",
                "Ngày 08/08/2026: Khóa tuyển năm 2025.",
                "Đợt 2 – Đăng ký điều chỉnh ngày 12/08/2026."
            )
        )
        val prompt = "Lịch đăng ký học phần HK1 có điều chỉnh không? Khóa của tôi theo lịch nào?"
        val facts = CampusExcerpts.select(CampusVocabulary.query(prompt), listOf(notice), prompt)
        AssistantRules.verify(facts, listOf(notice))
        assertEquals(listOf(1, 2, 3, 4), facts.flatMap { it.references }.map { it.paragraph })
    }

    @Test fun stillOpenQuestionReturnsTheDatedRegistrationWindow() {
        val notice = AssistantEvidence(
            id = "health",
            url = "https://portal.uit.edu.vn/bai-viet/test",
            source = AnnouncementSource.PORTAL,
            title = "Thông báo khám sức khỏe",
            publishedDate = "2026-10-10",
            fetchedAt = 1,
            version = "fixture",
            paragraphs = listOf(
                "Sinh viên đăng ký khám sức khỏe trên cổng thông tin.",
                "Thời gian mở cổng đăng ký đến ngày 15/10/2026.",
                "Thời gian khám từ ngày 21/10/2026."
            )
        )
        val prompt = "Bây giờ tôi còn đăng ký khám sức khỏe được không?"
        val facts = CampusExcerpts.select(CampusVocabulary.query(prompt), listOf(notice), prompt)
        AssistantRules.verify(facts, listOf(notice))
        assertEquals(listOf(1), facts.flatMap { it.references }.map { it.paragraph })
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

    @Test fun privatePromptsCannotEnterPublicHistoryOrReachAProviderThroughTheRepository() = runTest {
        var invoked = false
        val saved = AssistantMemory()
        val repo = LocalAssistantRepository(saved, repository, {
            invoked = true
            error("Model should not be requested")
        }, guest)
        val workspace = repo.create("Public", scope)
        val privatePrompts = listOf(
            "My GPA",
            "My deadlines this week",
            "My student ID is 00000000",
            "Pay my tuition for me",
            "GPA mình 8.2 có đủ điều kiện nhận học bổng không?",
            "GPA 8,2 co du dieu kien hoc bong khong?",
            "I have a GPA of 8.2. Scholarship eligibility?",
            "ĐTB của em là 8,25. Có đủ điều kiện học bổng không?",
            "GPA 8.275 có đủ để xin học bổng không?",
            "I scored 8.25. Can I apply for a scholarship?"
        )
        for (prompt in privatePrompts) {
            assertTrue(runCatching { repo.ask(workspace, prompt, "English") }.isFailure)
            assertTrue(runCatching { repo.search(workspace, prompt, "English") }.isFailure)
        }
        assertFalse(invoked)
        assertTrue(AssistantCodec.decode(requireNotNull(saved.read("library"))).workspaces.single().turns.isEmpty())
        assertTrue(forumCalls.isEmpty())
        assertTrue(published.isEmpty())
    }

    @Test fun olderMixedQuestionAndAnswerAreNeverReplayedToANewProviderCall() = runTest {
        val memory = AssistantMemory()
        val privateGpa = "8.2"
        val legacy = AssistantTurn(
            "private",
            "GPA mình $privateGpa có đủ điều kiện nhận học bổng không?",
            1,
            AssistantTurnStatus.COMPLETE,
            facts = listOf(AssistantFact(AssistantFactKind.UNKNOWN, "Earlier private answer")),
            model = "test"
        )
        val old = AssistantWorkspace("legacy", "Public", scope, 1, listOf(legacy))
        memory.write("library", AssistantCodec.encode(AssistantLibrary(listOf(old))))
        val requests = mutableListOf<JsonObject>()
        val model = AssistantModel { payload ->
            requests += payload
            assistantAnswer("""[{"kind":"UNKNOWN","text":"No evidence","references":[]}]""")
        }
        val chat = LocalAssistantRepository(memory, repository, { model }, guest)
        chat.ask("legacy", "Library policy", "English")
        val request = requests.single()
        val messages = request.getValue("input").jsonArray.map { it.jsonObject }
        assertEquals(listOf("user", "user"), messages.map { it.getValue("role").jsonPrimitive.content })
        assertEquals("Library policy", messages.last().getValue("content").jsonPrimitive.content)

        // Fractional seconds (e.g. 08:05:38.250) can contain the same digits as the GPA.
        val coverage = messages.first().getValue("content").jsonPrimitive.content.removePrefix("Workspace coverage: ")
        val announcements = Json.parseToJsonElement(coverage).jsonObject.getValue("announcements").jsonObject
        val timestamp = java.time.ZonedDateTime.parse(announcements.getValue("asOfVietnam").jsonPrimitive.content)
        val sent = request.toString().replaceFirst(timestamp.toString(), "")
        assertFalse(legacy.question in sent)
        assertFalse(privateGpa in sent)
        assertFalse(legacy.facts.single().text in sent)
        assertEquals(2, chat.library.value.workspaces.single().turns.size)
    }

    @Test fun disablingTheSelectedFeedCancelsAnInFlightModelBeforeItCanPublish() = runTest {
        val entered = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val model = AssistantModel {
            entered.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                stopped.complete(Unit)
            }
        }
        val repo = LocalAssistantRepository(AssistantMemory(), repository, { model }, guest)
        val workspace = repo.create("Public", scope)
        val active = launch { repo.ask(workspace, "Public health policy", "English") }
        entered.await()
        repository.configure(portal, false)
        stopped.await()
        active.join()
        val result = repo.library.value.workspaces.single().turns.single()
        assertEquals(AssistantTurnStatus.CANCELLED, result.status)
        assertTrue(result.facts.isEmpty() && result.evidence.isEmpty())
    }

    @Test fun locationTimeEligibilityAndRequiredItemsAreSeparateVerbatimPassages() {
        val query = CampusVocabulary.query("Nhận tài liệu ở đâu, phải mang gì và nhận khi nào?")
        val paragraphs = listOf(
            "New campus program",
            "Đối tượng là sinh viên đang học tại trường.",
            "Thời gian nhận từ 01/12/2026 đến 02/12/2026",
            "Địa điểm:",
            "Nhóm một nhận tại phòng A.",
            "Nhóm hai tại sảnh B.",
            "Lưu ý phải mang theo giấy hẹn."
        )
        val item = AssistantEvidence("one", notice.url, portal, "Title", notice.publishedDate, 10, "a".repeat(64), paragraphs)
        val facts = CampusExcerpts.select(query, listOf(item, item.copy(id = "copy")))
        assertEquals(listOf(2, 4, 5, 6, 1), facts.map { it.references.single().paragraph })
        assertTrue(facts.all { it.text == paragraphs[it.references.single().paragraph] })
        AssistantRules.verify(facts, listOf(item))
    }

    @Test fun currentSemesterQuestionPrefersRelevantPolicyToOlderSponsorshipWithoutErasingTheArchive() {
        val question = CampusVocabulary.query("Hiện tại UIT trả học bổng qua ngân hàng nào? Có thay đổi gì không?").copy(currentYear = 2026)
        val articles = listOf(
            CampusDocument("sponsor", "Quyết định số 45/2023 trao học bổng do ngân hàng tài trợ", "Học bổng do ngân hàng tài trợ", ""),
            CampusDocument("bank", "Thông báo thay đổi ngân hàng nhận học bổng từ năm 2026", "Sinh viên", ""),
            CampusDocument("update", "Cập nhật tài khoản ngân hàng để nhận học bổng", "Sinh viên", "")
        )
        assertEquals(listOf("bank", "update", "sponsor"), CampusRanking.rank(question, articles).map { it.id })
        assertFalse(question.expanded.contains("pvcombank", ignoreCase = true))
        assertFalse(CampusRanking.relevantPeriod(question, "2013-07-12"))
        assertTrue(CampusRanking.relevantPeriod(question, "2026-11-05"))
        assertTrue(CampusRanking.relevantPeriod(question.copy(academicYear = 2013), "2013-07-12"))
    }

    @Test fun relatedQuestionsRetainTheAcademicYearAndChangingTopicsStartsFresh() {
        val question = CampusVocabulary.query("Nhận quà năm học 2026–2027 ở đâu?")
        val followUp = CampusVocabulary.query("Vậy tôi cần mang gì để nhận quà đợt đó?", question.text)
        val trace = CampusVocabulary.query("Nguồn nào nói vậy?", followUp.text)
        assertEquals(question.terms, trace.terms)
        assertEquals(2026, trace.academicYear)
        assertEquals(2024, CampusVocabulary.query("Vậy năm 2024–2025 thì sao?", trace.text).academicYear)
        assertNull(CampusVocabulary.query("Còn khám sức khỏe thì sao?", trace.text).academicYear)
    }

    @Test fun searchWithoutAModelFollowsTheFeedUntilItFindsTheRequestedPeriod() = runTest {
        val pages = mutableListOf<Int>()
        val reads = mutableListOf<String>()
        val old = notice.copy(title = "Gift collection 2024-2025", publishedDate = "2024-10-01")
        val current = notice.copy(title = "Gift collection 2026-2027", url = notice.url + "-current")
        val archive = object : AnnouncementRemote {
            override suspend fun list(source: AnnouncementSource, page: Int): AnnouncementPage {
                pages += page
                return AnnouncementPage(listOf(if (page == 0) old else current), true)
            }
            override suspend fun article(item: OfficialAnnouncement): OfficialAnnouncement {
                reads += item.url
                return item.copy(bodyHtml = "<p>Collection dates 10/11/2026 to 14/11/2026</p>")
            }
            override suspend fun image(url: String): ByteArray = error("No image access")
        }
        val chat = LocalAssistantRepository(AssistantMemory(), LocalAnnouncementRepository(archive, AssistantMemory()), { error("No provider") })
        val id = chat.create("Campus", scope.copy(discoverForum = false))
        chat.search(id, "When is gift collection 2026-2027?", "English")
        val answer = chat.library.value.workspaces.single().turns.single()
        assertEquals(listOf(0, 1), pages)
        assertEquals(listOf(current.url), reads)
        assertEquals(current.title, answer.evidence.single().title)
        assertFalse(requireNotNull(answer.discovery).yearMismatch)
        assertTrue(answer.facts.any { "10/11/2026" in it.text })
    }

    @Test fun forumPaginationFollowsTheServerFlagAndNeverReadsAnUnreturnedTopic() = runTest {
        val queries = mutableListOf<ForumRequest>()
        val transport = object : ForumTransport {
            override suspend fun get(request: ForumRequest): String {
                queries += request
                return when (request) {
                    is ForumRequest.Search -> if (request.page == 1) {
                        """{"grouped_search_result":{"more_full_page_results":true},"topics":[{"id":7,"posts_count":1,"title":"KSK 2024-2025"}],"posts":[{"id":2,"topic_id":7,"post_number":1,"blurb":"Earlier"}]}"""
                    } else {
                        """{"grouped_search_result":{"more_full_page_results":false},"topics":[{"id":8,"posts_count":1,"title":"KSK 2026-2027"}],"posts":[{"id":10,"topic_id":8,"post_number":1,"blurb":"Current"}]}"""
                    }
                    is ForumRequest.Topic -> {
                        assertEquals(ForumRequest.Topic(8, 1), request)
                        """{"archetype":"regular","id":8,"title":"KSK 2026-2027","post_stream":{"stream":[10],"posts":[{"id":10,"topic_id":8,"post_number":1,"username":"fixture","version":1,"cooked":"<p>Khám sức khỏe vào ngày 01/10/2026</p>"}]}}"""
                    }
                    else -> error("Unexpected public request")
                }
            }
            override suspend fun image(url: String): ByteArray = error("No media requests")
        }
        val lookup = AssistantDiscovery(repository, AnonymousAssistantForumSource(transport), scope.copy(sources = emptySet()), "KSK 2026-2027", "", {}, {})
        val result = lookup.searchExcerpts()
        assertEquals(1, result.size)
        assertTrue(result.single().text.contains("01/10/2026"))
        assertEquals(8L, lookup.evidence.single().forum?.topicId)
        val unseen = "topic_" + announcementHash("7").take(24)
        assertTrue(runCatching { lookup.read(unseen) }.isFailure)
        assertEquals(listOf(ForumRequest.Search("khám sức khỏe", 1), ForumRequest.Search("khám sức khỏe", 2), ForumRequest.Topic(8, 1)), queries)
    }

    @Test fun anOldBodyBehindAGenericTitleCannotSupportAnExplicitSchoolYear() = runTest {
        val archive = object : AnnouncementRemote {
            override suspend fun list(source: AnnouncementSource, page: Int) = AnnouncementPage(listOf(notice.copy(title = "Gift collection")), false)
            override suspend fun article(item: OfficialAnnouncement) = item.copy(bodyHtml = "<p>Gift collection in 2024–2025. Dates 01/11/2024 to 05/11/2024</p>")
            override suspend fun image(url: String): ByteArray = error("No image access")
        }
        val memory = AssistantMemory()
        val notices = LocalAnnouncementRepository(archive, AssistantMemory())
        val chat = LocalAssistantRepository(memory, notices, { error("No provider") })
        val id = chat.create("Campus", scope.copy(discoverForum = false))
        chat.search(id, "When is gift collection 2026-2027?", "English")
        val restored = AssistantCodec.decode(requireNotNull(memory.read("library")))
        val turn = restored.workspaces.single().turns.single()
        assertTrue(turn.evidence.isEmpty())
        assertTrue(turn.facts.all { it.kind == AssistantFactKind.UNKNOWN })
        assertTrue(requireNotNull(turn.discovery).yearMismatch)
        assertEquals(DiscoveryStatus.INCOMPLETE, turn.discovery?.status)
        val reader = AssistantDiscovery(notices, guest, scope.copy(discoverForum = false), "Gift 2026-2027", "", {}, {})
        val match = reader.search("", "all", null, 0).single()
        assertTrue(reader.read(match.id).isEmpty())
        assertTrue(reader.evidence.isEmpty())
    }

    @Test fun boundedArchiveSearchDoesNotClaimAnExhaustiveMiss() = runTest {
        val pages = mutableListOf<Int>()
        val source = object : AnnouncementRemote {
            override suspend fun list(source: AnnouncementSource, page: Int): AnnouncementPage {
                pages += page
                return AnnouncementPage(listOf(notice), true)
            }
            override suspend fun article(item: OfficialAnnouncement): OfficialAnnouncement = error("Irrelevant article")
            override suspend fun image(url: String): ByteArray = error("Unexpected image")
        }
        val chat = LocalAssistantRepository(AssistantMemory(), LocalAnnouncementRepository(source, AssistantMemory()), { error("No AI") })
        val id = chat.create("General", scope.copy(discoverForum = false))
        chat.search(id, "Registration", "English")
        val answer = chat.library.value.workspaces.single().turns.single()
        assertEquals(listOf(0, 1, 2), pages)
        assertEquals(DiscoveryStatus.INCOMPLETE, answer.discovery?.status)
        assertTrue(requireNotNull(answer.discovery).partial)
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
