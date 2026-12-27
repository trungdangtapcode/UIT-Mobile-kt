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
