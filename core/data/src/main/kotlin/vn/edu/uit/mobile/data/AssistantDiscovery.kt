package vn.edu.uit.mobile.data

import java.io.IOException
import java.net.URI
import kotlinx.coroutines.*
import kotlinx.datetime.Instant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.*
import vn.edu.uit.mobile.common.UitTimeZone
import vn.edu.uit.mobile.domain.*

/** A turn owns its handles. Model-supplied text is used for local ranking only. */
internal class AssistantDiscovery(
    private val repository: AnnouncementRepository,
    private val forum: AssistantForumSource,
    private val scope: AssistantScope,
    private val question: String,
    previous: String,
    private val guard: suspend () -> Unit,
    private val progress: (AssistantProgress) -> Unit,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 }
) {
    private companion object {
        const val MAX_OPERATIONS = 10
        const val LAST_PAGE = 2
        const val MAX_FEED_PAGES = 4
    }

    private val intent = CampusVocabulary.query(question, previous).copy(currentYear = Instant.fromEpochSeconds(now()).toLocalDateTime(UitTimeZone).year)
    private val discovered = mutableMapOf<String, Candidate>()
    private val opened = linkedMapOf<String, AssistantEvidence>()
    private val pages = mutableMapOf<Pair<AnnouncementSource, Int>, AnnouncementPage>()
    private val discussionPages = mutableMapOf<Pair<String, Int>, AssistantForumPage>()
    private val rejected = mutableSetOf<String>()
    private var yearMismatch = false
    private var noExcerpts = false
    private val attempted = linkedSetOf<String>()
    private var failure: DiscoveryStatus? = null
    private var results = 0
    private var requests = 0
    private var truncated = false
    private var remaining = 32_000

    init {
        AssistantRules.scope(scope)
        require(scope.online)
    }

    val evidence: List<AssistantEvidence> get() = opened.values.toList()
    val matchCount: Int get() = results

    private sealed interface Candidate {
        val id: String
        data class Article(val item: OfficialAnnouncement) : Candidate {
            override val id = "notice_" + announcementHash(item.url).take(24)
        }
        data class Topic(val idNumber: Long) : Candidate {
            override val id = "topic_" + announcementHash(idNumber.toString()).take(24)
        }
    }

    private fun moreAfter(page: Int) = pages.any { (key, batch) -> key.second == page && batch.more && (key.first to (page + 1)) !in pages } ||
        discussionPages.any { (key, batch) -> key.second == page && batch.more && (key.first to (page + 1)) !in discussionPages }

    fun report(): AssistantDiscoveryReport {
        val remainingPages = (0..LAST_PAGE).any(::moreAfter)
        val incomplete = truncated || remainingPages || failure != null || opened.values.any { it.offline || it.abbreviated }
        val noYearMatch = yearMismatch && opened.isEmpty() && (noExcerpts || results == 0 || rejected.isNotEmpty())
        val status = when {
            attempted.isEmpty() && scope.sources.none { enabled(it) } && !scope.discoverForum -> DiscoveryStatus.DISABLED
            failure != null && (results > 0 || opened.isNotEmpty()) -> DiscoveryStatus.INCOMPLETE
            failure != null -> requireNotNull(failure)
            results == 0 && scope.discoverForum && intent.terms.isEmpty() -> DiscoveryStatus.INCOMPLETE
            noYearMatch || noExcerpts && incomplete -> DiscoveryStatus.INCOMPLETE
            results == 0 || noExcerpts -> DiscoveryStatus.EMPTY
            else -> DiscoveryStatus.FOUND
        }
        return AssistantDiscoveryReport(status, now(), attempted.toList(), opened.size, incomplete || noYearMatch, yearMismatch = noYearMatch)
    }

    private fun enabled(source: AnnouncementSource) = source in scope.sources && repository.state.value.sources.getValue(source).enabled

    private suspend fun <T> request(source: String, block: suspend () -> T): T? {
        currentCoroutineContext().ensureActive()
        guard()
        if (requests >= MAX_OPERATIONS) {
            truncated = true
            return null
        }
        attempted += source
        requests++
        progress(AssistantProgress(if (source == "UIT Forum") "forum_discovery" else "notice_discovery", requests))
        val result = try {
            withContext(Dispatchers.IO) { withTimeoutOrNull(15_000) { block() } }
                .also { if (it == null) failure = DiscoveryStatus.OFFLINE }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = when {
                e is ForumException && e.reason == ForumFailure.RATE_LIMIT -> DiscoveryStatus.RATE_LIMITED
                e is IOException || e is ForumException && e.reason == ForumFailure.NETWORK -> DiscoveryStatus.OFFLINE
                else -> DiscoveryStatus.INCOMPLETE
            }
            null
        }
        guard()
        return result
    }

    suspend fun search(query: String, source: String, year: Int?, page: Int): List<CampusDocument> {
        require(query.length <= 200 && page in 0..LAST_PAGE && (year == null || year in 1990..2100))
        val feeds = scope.sources.filter { source == "all" || it.name == source }.filter(::enabled)
        val includeForum = scope.discoverForum && source in setOf("all", "forum")
        require(source == "all" || includeForum || scope.sources.any { it.name == source })
        val cached = repository.state.value.items.filter { it.source in feeds }
        val local = if (page == 0) cached.associateBy { it.url }.toMutableMap() else mutableMapOf()
        val rankQuery = intent.copy(text = (intent.text + " " + announcementText(query)).trim().take(320), academicYear = intent.academicYear ?: year)
        val hits = mutableListOf<CampusDocument>()
        val candidates = mutableMapOf<String, Candidate>()
        progress(AssistantProgress("search_uit"))
        for (group in feeds) {
            val state = repository.state.value.sources.getValue(group)
            val stale = state.failed || state.checkedAt == 0L || now() - state.checkedAt > 6 * 3600L
            val localMatch = intent.terms.isNotEmpty() &&
                cached.any { item ->
                    item.source == group &&
                        item.bodyHtml.isNotBlank() &&
                        intent.terms.all { term -> announcementText(term.publicPhrase) in announcementText(item.title) } &&
                        CampusRanking.supportsYear(rankQuery.academicYear, item.title, listOf(item.bodyHtml)) &&
                        CampusRanking.relevantPeriod(rankQuery, item.publishedDate)
                }
            if (page == 0 && !stale && localMatch) {
                attempted += group.label
                continue
            }
            if (page > 0 && pages[group to (page - 1)]?.more != true) continue
            if (pages.size >= MAX_FEED_PAGES && (group to page) !in pages) {
                truncated = true
                continue
            }
            val batch = pages[group to page] ?: request(group.label) {
                check(enabled(group))
                repository.discover(group, page, intent.terms)
            }?.also { pages[group to page] = it } ?: continue
            require(enabled(group))
            for (item in batch.items) {
                if (item.source != group || AnnouncementUrls.article(item.url, group) != item.url) continue
                val previous = local[item.url]
                local[item.url] = item.copy(bodyHtml = previous?.bodyHtml.orEmpty(), bodySavedAt = previous?.bodySavedAt ?: 0L)
            }
        }
        val documents = AssistantEvidenceTools.publicDocuments(local.values)
        for (doc in documents) {
            val entry = Candidate.Article(local.getValue(doc.id))
            candidates[entry.id] = entry
            hits += doc.copy(id = entry.id)
        }
        if (includeForum) {
            if (intent.terms.isEmpty()) truncated = true
            for (term in intent.terms) {
                if (page > 0 && discussionPages[term.publicPhrase to (page - 1)]?.more != true) continue
                val key = term.publicPhrase to page
                val found = discussionPages[key] ?: request("UIT Forum") { forum.search(term, page + 1) }
                    ?.also { discussionPages[key] = it } ?: continue
                for (hit in found.hits.distinctBy { it.topic.id }) {
                    val candidate = Candidate.Topic(hit.topic.id)
                    candidates[candidate.id] = candidate
                    hits += CampusDocument(candidate.id, hit.topic.title, hit.excerpt.take(350), hit.topic.lastPosted.take(10))
                }
            }
        }
        currentCoroutineContext().ensureActive()
        guard()
        val ranked = CampusRanking.rank(rankQuery, hits).filter { hit ->
            val yearMatches = CampusRanking.compatibleTitle(rankQuery.academicYear, hit.title)
            val semesterMatches = CampusRanking.compatibleSemester(rankQuery, hit.title)
            if (!yearMatches) yearMismatch = true
            if (!semesterMatches) truncated = true
            yearMatches && semesterMatches
        }
        if (ranked.size > 10) truncated = true
        val visible = ranked.take(10)
        // Do not grant a read handle for a candidate outside the returned page or year.
        visible.forEach { discovered[it.id] = candidates.getValue(it.id) }
        results += visible.size
        return visible
    }

    private suspend fun readCandidate(candidate: Candidate, linked: Boolean = false): Pair<AssistantEvidence, List<String>>? {
        if (candidate.id in rejected) return null
        opened[candidate.id]?.let { return it to emptyList() }
        if (opened.size >= AssistantRules.ANNOUNCEMENTS || remaining < 8) {
            truncated = true
            return null
        }
        val result = when (candidate) {
            is Candidate.Article -> {
                val item = candidate.item
                require(enabled(item.source))
                val article = request(item.source.label) {
                    require(enabled(item.source))
                    val document = repository.readDiscovered(item)
                    require(document.item.source == item.source && item.url == document.item.url)
                    val text = AssistantEvidenceTools.extract(candidate.id, document, minOf(8000, remaining))
                    val links = document.blocks.flatMap { block -> block.links.map { it.url } }
                    text to links
                } ?: return null
                require(enabled(item.source))
                article
            }
            is Candidate.Topic -> {
                require(scope.discoverForum)
                val window = request("UIT Forum") { forum.read(AssistantForumScope(candidate.idNumber, 1, 1)) } ?: return null
                val first = window.evidence.singleOrNull() ?: return null
                require(first.forum?.topicId == candidate.idNumber && first.forum?.number == 1)
                if (first.paragraphs.sumOf { it.length } > remaining) {
                    truncated = true
                    return null
                }
                first.copy(abbreviated = first.abbreviated || window.coverage.moreAfter) to window.relatedLinks
            }
        }
        if (!CampusRanking.supportsYear(intent.academicYear, result.first.title, result.first.paragraphs, result.first.publishedDate.takeIf { linked })) {
            rejected += candidate.id
            yearMismatch = true
            return null
        }
        remaining -= result.first.paragraphs.sumOf { it.length }
        opened[candidate.id] = result.first
        return result
    }

    private fun related(link: String): Candidate? {
        val uri = runCatching { URI(link) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.rawUserInfo != null || uri.port != -1 || uri.rawQuery != null || uri.rawFragment != null) return null
        if (scope.discoverForum && uri.host == "forum.uit.edu.vn") return ForumUrls.target(link)?.let { Candidate.Topic(it.topicId) }
        val group = listOf(AnnouncementSource.PORTAL, AnnouncementSource.UIT_NEWS, AnnouncementSource.CTSV).firstOrNull { it.origin == "https://" + uri.host && enabled(it) } ?: return null
        if (!uri.rawPath.matches(Regex("/bai-viet/[a-zA-Z0-9_-]+")) || AnnouncementUrls.article(link, group) != link) return null
        return Candidate.Article(OfficialAnnouncement(link, group, group.label))
    }

    suspend fun read(id: String): List<AssistantEvidence> {
        guard()
        val target = requireNotNull(discovered[id])
        val (first, links) = readCandidate(target) ?: return emptyList()
        val linked = links.mapNotNull(::related).distinctBy { it.id }.filter { it.id != id }.take(2)
        val additional = linked.mapNotNull { readCandidate(it, linked = true)?.first }
        guard()
        return listOf(first) + additional
    }

    fun relevantEvidence(): List<AssistantEvidence> {
        val year = intent.currentYear ?: return evidence
        val current = evidence.any { (it.publishedDate.take(4).toIntOrNull() ?: 0) >= year - 1 }
        return evidence.filter { CampusRanking.relevantPeriod(intent, it.publishedDate, current) }
    }

    /** Follow only advertised pages. Repeated results must not spend the read budget twice. */
    suspend fun searchExcerpts(): List<AssistantFact> {
        val seen = mutableSetOf<String>()
        var facts: List<AssistantFact> = emptyList()
        for (page in 0..LAST_PAGE) {
            if (page > 0 && (!moreAfter(page - 1) || requests >= MAX_OPERATIONS)) break
            val hits = search("", "all", null, page)
            val fresh = hits.filterNot { it.id in seen }
            if (fresh.size > 3) truncated = true
            for (hit in fresh.take(3)) {
                if (requests >= MAX_OPERATIONS || opened.size >= AssistantRules.ANNOUNCEMENTS) {
                    truncated = true
                    break
                }
                seen += hit.id
                read(hit.id)
                facts = excerpts()
                if (relevantEvidence().size >= 2 && facts.any { it.kind == AssistantFactKind.FACT }) break
            }
            if (facts.any { it.kind == AssistantFactKind.FACT }) break
        }
        if (facts.isEmpty()) facts = excerpts()
        noExcerpts = facts.none { it.kind == AssistantFactKind.FACT }
        return facts
    }

    private fun excerpts(): List<AssistantFact> {
        val current = relevantEvidence()
        if (current.size < evidence.size) truncated = true
        return CampusExcerpts.select(intent, current, question)
    }

    suspend fun call(name: String, arguments: JsonObject): Pair<String, Int> {
        if (name == "search_uit") {
            require(arguments.keys == setOf("query", "source", "academic_year", "page"))
            val hits = search(
                arguments.getValue("query").jsonPrimitive.content,
                arguments.getValue("source").jsonPrimitive.content,
                arguments.getValue("academic_year").jsonPrimitive.intOrNull,
                arguments.getValue("page").jsonPrimitive.int
            )
            return buildJsonObject {
                put("coverage", discoveryReportJson(report()))
                put(
                    "hits",
                    JsonArray(
                        hits.map { hit ->
                            buildJsonObject {
                                put("source_id", hit.id)
                                put("title", hit.title)
                                put("source", (discovered[hit.id] as? Candidate.Article)?.item?.source?.label ?: "UIT Forum")
                                put("dateOrLastActivity", hit.date)
                                put("excerpt", hit.excerpt.take(350))
                            }
                        }
                    )
                )
            }.toString() to hits.size
        }
        require(name == "read_uit_source" && arguments.keys == setOf("source_id"))
        val items = read(arguments.getValue("source_id").jsonPrimitive.content)
        return buildJsonObject {
            put("coverage", discoveryReportJson(report()))
            put(
                "documents",
                JsonArray(
                    items.map { e ->
                        if (e.forum != null) AssistantForumCodec.evidence(e) else Json.parseToJsonElement(AssistantEvidenceTools.encode(e))
                    }
                )
            )
        }.toString() to items.size
    }
}

internal fun discoveryReportJson(report: AssistantDiscoveryReport) = buildJsonObject {
    put("status", report.status.name)
    put("checkedAt", report.checkedAt)
    put("sources", JsonArray(report.sources.map(::JsonPrimitive)))
    put("documents", report.documents)
    put("partial", report.partial)
    put("vocabulary", report.vocabularyVersion)
    if (report.yearMismatch) put("yearMismatch", true)
}
