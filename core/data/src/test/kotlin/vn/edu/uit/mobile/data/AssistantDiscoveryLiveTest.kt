package vn.edu.uit.mobile.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import vn.edu.uit.mobile.daa.PublicAnnouncementClient
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.forum.network.*

/** Anonymous discovery and reading only. No model, account store, or writes to UIT. */
class AssistantDiscoveryLiveTest {
    @Test fun publicAnswersUseRetrievedParagraphsThroughTheConfiguredModel() = runBlocking {
        assumeTrue(java.lang.Boolean.getBoolean("uit.assistant.live") && System.getProperty("uit.discovery.live") == "true")
        val study = ConnectedStudyAiRepository(AssistantMemory(), AssistantNoAccounts())
        study.configureDirect(requireNotNull(System.getenv("OPENAI_API_KEY")), System.getenv("OPENAI_MODEL") ?: "gpt-6-luna")
        val questions = listOf(
            "Quà tặng đầu năm học 2026–2027 của UIT nhận khi nào, ở đâu và cần mang theo gì?" to 164929L,
            "Tôi đã khám sức khỏe ở nơi khác rồi thì có cần khám lại ở UIT không?" to 164602L
        )
        for ((question, expected) in questions) {
            val repository = LocalAssistantRepository(AssistantMemory(), LocalAnnouncementRepository(PublicAnnouncementClient(), AssistantMemory()), study::assistantModel)
            val id = repository.create("Campus", AssistantScope(online = true, discoverForum = true))
            val start = System.nanoTime()
            try {
                repository.ask(id, question, "Vietnamese")
            } catch (e: Exception) {
                val diagnostic = (e as? StudyAiException)?.diagnostic
                println("PUBLIC_METRIC model failure=${e.javaClass.simpleName} status=${diagnostic?.status} code=${diagnostic?.code}")
                throw e
            }
            val turn = repository.library.value.workspaces.single().turns.single()
            AssistantRules.verify(turn.facts, turn.evidence)
            val used = turn.facts.flatMap { it.references }.map { it.evidenceId }.toSet()
            val cited = turn.evidence.filter { it.id in used }
            val matches = cited.any { it.forum?.topicId == expected }
            println("PUBLIC_METRIC model=${turn.model} questionTopic=$expected matched=$matches notices=${cited.count { it.source != null }} calls=${turn.events.size} elapsedMs=${(System.nanoTime() - start) / 1000000}")
            assertTrue(matches)
            assertEquals(AssistantTurnStatus.COMPLETE, turn.status)
        }
    }

    @Test fun publicSearchOnlyAnswersUseRealSourcesWithoutAnAiConnection() = runBlocking {
        assumeTrue(System.getProperty("uit.discovery.live") == "true")
        val output = java.io.File(requireNotNull(System.getProperty("uit.assistant.live.output"))).apply { mkdirs() }
        val questions = mapOf(
            "u01" to "Quà tặng đầu năm học 2026–2027 của UIT nhận khi nào, ở đâu và cần mang theo gì?",
            "u03" to "Tôi đã khám sức khỏe ở nơi khác rồi thì có cần khám lại ở UIT không?",
            "b01" to "Hiện tại UIT trả học bổng qua ngân hàng nào? Có thay đổi gì không?"
        )
        val passed = mutableListOf<String>()
        for ((key, question) in questions) {
            val inbox = AssistantMemory()
            val memory = AssistantMemory()
            val notices = LocalAnnouncementRepository(PublicAnnouncementClient(), inbox)
            notices.initialize()
            val bank = key == "b01"
            if (bank) notices.configure(AnnouncementSource.CTSV, true)
            val scope = AssistantScope(
                if (bank) setOf(AnnouncementSource.CTSV) else setOf(AnnouncementSource.PORTAL),
                online = true,
                discoverForum = !bank
            )
            val repository = LocalAssistantRepository(memory, notices, { error("Search mode cannot use an AI provider") })
            val id = repository.create("UIT", scope)
            val start = System.nanoTime()
            repository.search(id, question, "Vietnamese")
            val turn = repository.library.value.workspaces.single().turns.single()
            assertEquals(AssistantTurnStatus.COMPLETE, turn.status)
            assertTrue(turn.model.isBlank())
            AssistantRules.verify(turn.facts, turn.evidence)
            val used = turn.facts.flatMap { it.references }.map { it.evidenceId }.toSet()
            val cited = turn.evidence.filter { it.id in used }
            val excerpts = turn.facts.joinToString(" ") { it.text }.lowercase()
            val valid = when (key) {
                "u01" -> cited.any { it.forum?.topicId == 164929L } &&
                    listOf("10/11/2026", "14/11/2026", "a103", "thư viện", "thẻ sinh viên").all(excerpts::contains)
                "u03" -> cited.any { it.forum?.topicId == 164602L } &&
                    cited.any { it.source == AnnouncementSource.PORTAL && "dang-ky-kham-suc-khoe" in it.url } &&
                    "nơi khác" in excerpts &&
                    "điện tử" in excerpts &&
                    cited.none { it.publishedDate.startsWith("2014") }
                else -> cited.any { it.source == AnnouncementSource.CTSV && "thay-doi-ngan-hang" in it.url } &&
                    "pvcombank" in excerpts &&
                    "2026" in excerpts &&
                    cited.any { it.source == AnnouncementSource.CTSV && "nhan-hoc-bong-theo-nd-179" in it.url } &&
                    cited.all { it.publishedDate.startsWith("2026") }
            }
            if (valid) passed += key
            println("PUBLIC_METRIC search=$key matched=$valid status=${turn.discovery?.status} retrieved=${turn.evidence.size} cited=${cited.size} stale=${cited.count { it.offline }} elapsedMs=${(System.nanoTime() - start) / 1000000}")
            java.io.File(output, "discovery-$key-library.json").writeText(requireNotNull(memory.read("library")))
            java.io.File(output, "discovery-$key-notices.json").writeText(inbox.read("inbox").orEmpty())
        }
        assertEquals(questions.keys.toList(), passed)
    }

    @Test fun publicGiftAndHealthSourcesAreDiscoverableFromACleanLibrary() = runBlocking {
        assumeTrue(System.getProperty("uit.discovery.live") == "true")
        val client = AnonymousForumClient()
        var forumBytes = 0
        var forumRequests = 0
        val forum = AnonymousAssistantForumSource(object : ForumTransport {
            override suspend fun get(request: ForumRequest): String {
                require(request is ForumRequest.Search || request is ForumRequest.Topic || request is ForumRequest.Posts)
                forumRequests++
                return client.get(request).also { forumBytes += it.toByteArray().size }
            }
            override suspend fun image(url: String): ByteArray = error("No image request")
        })
        val remote = PublicAnnouncementClient()
        for ((question, expected) in listOf("qua dau nam hoc 2026-2027 nhan luc nao o dau?" to 164929L, "Tôi khám sức khỏe ở nơi khác rồi thì có cần khám lại ở UIT không?" to 164602L)) {
            val start = System.nanoTime()
            val store = AssistantMemory()
            val repo = LocalAnnouncementRepository(remote, store)
            val scope = AssistantScope(online = true, discoverForum = true)
            val discovery = AssistantDiscovery(repo, forum, scope, question, "", {}, {})
            val initialRequest = forumRequests
            val initialSize = forumBytes
            val hits = discovery.search("", "all", null, 0)
            val id = "topic_" + announcementHash(expected.toString()).take(24)
            val rank = hits.indexOfFirst { it.id == id } + 1
            println("PUBLIC_METRIC topic=$expected rank=$rank")
            assertTrue(rank in 1..5)
            val documents = discovery.read(id)
            assertTrue(documents.any { it.forum?.topicId == expected && it.paragraphs.isNotEmpty() })
            println("PUBLIC_METRIC topic=$expected forumRequests=${forumRequests - initialRequest} forumBytes=${forumBytes - initialSize} durationMs=${(System.nanoTime() - start) / 1_000_000} documents=${documents.size} cacheBytes=${store.read("inbox")?.toByteArray()?.size ?: 0}")
            if (expected == 164602L) assertTrue(documents.any { it.source == AnnouncementSource.PORTAL && "/thong-bao-dang-ky-kham-suc-khoe-sinh-vien-" in it.url && it.paragraphs.isNotEmpty() })
        }
        val first = remote.list(AnnouncementSource.UIT_NEWS, 0)
        val next = remote.list(AnnouncementSource.UIT_NEWS, 1)
        assertTrue(first.more && first.items.first().url != next.items.first().url)
        val news = remote.article(first.items.first())
        assertTrue(news.bodyHtml.isNotBlank() && news.publishedDate.isNotBlank())
        println("PUBLIC_METRIC newsFirst=${first.items.size} newsSecond=${next.items.size} bodyChars=${news.bodyHtml.length}")
    }
}
