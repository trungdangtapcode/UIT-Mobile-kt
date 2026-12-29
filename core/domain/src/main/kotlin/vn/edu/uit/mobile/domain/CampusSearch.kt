package vn.edu.uit.mobile.domain

/** Only these public campus phrases can cross the anonymous Forum search boundary. */
data class CampusTerm(val publicPhrase: String, val aliases: List<String>)

data class CampusQuery(val text: String, val terms: List<CampusTerm>, val academicYear: Int?, val currentYear: Int? = null) {
    val expanded: String get() = (text + " " + terms.joinToString(" ") { it.publicPhrase }).trim().take(400)
}

object CampusVocabulary {
    const val VERSION = 2
    val terms = listOf(
        CampusTerm("nhận quà", listOf("qua tang", "nhan qua", "phat qua", "qua dau nam", "qua nam hoc", "gift")),
        CampusTerm("khám sức khỏe", listOf("kham sk", "kham suc khoe", "ksk", "health examination", "medical check")),
        CampusTerm("PVComBank", listOf("pvcombank", "pvcom bank")),
        CampusTerm("ngân hàng", listOf("ngan hang", "tai khoan nhan", "bank account", "bank", "bidv")),
        CampusTerm("học bổng", listOf("hoc bong", "hbkkht", "kkht", "scholarship", "scholarships")),
        CampusTerm("NĐ 179", listOf("nghi dinh 179", "nd 179", "decree 179")),
        CampusTerm("đăng ký học phần", listOf("dkhp", "dang ky hoc phan", "dang ki hoc phan", "course registration")),
        CampusTerm("học phí", listOf("hoc phi", "tuition")),
        CampusTerm("điểm rèn luyện", listOf("drl", "diem ren luyen")),
        CampusTerm("bảo hiểm y tế", listOf("bhyt", "bao hiem y te", "health insurance")),
        CampusTerm("lịch thi", listOf("lich thi", "exam schedule")),
        CampusTerm("tốt nghiệp", listOf("tot nghiep", "graduation")),
        CampusTerm("thực tập", listOf("thuc tap", "internship"))
    )
    private val year = Regex("""\b(20\d{2})\s+(20\d{2})\b""")
    fun query(raw: String, previous: String = "", vocabulary: List<CampusTerm> = terms): CampusQuery {
        val text = announcementText(raw)
        val prior = announcementText(previous)
        fun matches(input: String) = vocabulary.filter { group -> group.aliases.any { " $it " in " $input " } }
        val direct = matches(text)
        val earlier = matches(prior)
        val related = direct.isEmpty() || direct.any { it in earlier }
        val followUp = related && prior.isNotBlank() && Regex("""\b(vay|con|do|nay|ay|the thi|nguon nao|chi nhanh|dang ky|trong truong hop|then|that|same|what about|source)\b""").containsMatchIn(text)
        val selected = if (followUp && direct.isEmpty()) earlier else direct
        val context = if (followUp && !year.containsMatchIn(text)) "$text $prior" else text
        val start = year.find(context)?.let { match ->
            match.groupValues[1].toInt().takeIf { match.groupValues[2].toInt() == it + 1 }
        }
        return CampusQuery(context.take(300), selected.take(2), start)
    }
}

data class CampusDocument(
    val id: String,
    val title: String,
    val excerpt: String,
    val date: String,
    val body: String = "",
    val corrected: Boolean = false
)

/** The public index is transient. Its normalized strings never become citation text. */
object CampusRanking {
    private val yearToken = Regex("""\b20\d{2}\b""")
    private val current = Regex("""\b(hien tai|bay gio|luc nay|nam nay|moi nhat|current|now|latest|this year)\b""")
    private val academicPeriod = Regex("""\b(20\d{2}) (20\d{2})\b""")

    // A title explicitly naming a different academic year cannot answer a year-specific question.
    // Publication and last-activity timestamps are not enough to prove event applicability.
    private fun periods(text: String): Set<Int> = academicPeriod.findAll(announcementText(text)).mapNotNull { match ->
        match.groupValues[1].toInt().takeIf { match.groupValues[2].toInt() == it + 1 }
    }.toSet()

    private val semester = Regex("""\b(?:hk|hoc ky|semester)\s*([123])\b""")

    fun compatibleSemester(query: CampusQuery, title: String): Boolean {
        val requested = semester.find(query.text)?.groupValues?.get(1) ?: return true
        val offered = semester.findAll(announcementText(title)).map { it.groupValues[1] }.toSet()
        return offered.isEmpty() || requested in offered
    }

    fun compatibleTitle(year: Int?, title: String): Boolean {
        val named = periods(title)
        return year == null || named.isEmpty() || year in named
    }

    fun supportsYear(year: Int?, title: String, paragraphs: List<String>, linkedPublicationDate: String? = null): Boolean {
        if (year == null) return true
        val named = periods(title)
        if (named.isNotEmpty()) return year in named
        val inText = paragraphs.flatMap(::periods)
        if (inText.isNotEmpty()) return year in inText
        val dates = (sequenceOf(title) + paragraphs.asSequence()).flatMap { yearToken.findAll(it) }.map { it.value.toInt() }.toSet()
        if (dates.isNotEmpty()) return dates.any { it in year..year + 1 }
        // An explicitly linked companion notice may rely on the primary article's period.
        val linkedYear = linkedPublicationDate?.take(4)?.toIntOrNull() ?: return false
        return linkedYear in year..year + 1
    }

    private val filler = setOf("hien", "tai", "hay", "nao", "toi", "cho", "co", "gi", "khong", "vay", "voi", "thi", "uit", "qua", "the", "what", "which", "where", "when", "this", "now", "my")
    private data class Result(val item: CampusDocument, val score: Double, val fullMatch: Boolean)
    private fun undatedTopic(query: CampusQuery) = query.academicYear == null && !yearToken.containsMatchIn(query.text) && query.terms.isNotEmpty()
    private fun currentIntent(query: CampusQuery) = undatedTopic(query) && current.containsMatchIn(query.text)
    fun relevantPeriod(query: CampusQuery, published: String, newerResultAvailable: Boolean = false): Boolean {
        val today = query.currentYear ?: return true
        val publishedYear = published.take(4).toIntOrNull() ?: return true
        if (currentIntent(query)) return publishedYear >= today - 1
        return !newerResultAvailable || !undatedTopic(query) || publishedYear >= today - 2
    }

    fun rank(query: CampusQuery, documents: List<CampusDocument>): List<CampusDocument> {
        val distinct = documents.distinctBy { it.id }
        if (query.expanded.isBlank()) return distinct.sortedByDescending { it.date }
        val fields = distinct.map { item ->
            val text = listOf(item.title, item.title, item.excerpt, item.body).joinToString("\n")
            CoursePassage(item.id, item.id, 0, PassagePartKind.TEXT, 0, text.length, 1, 1, text)
        }
        val topicWords = query.terms.flatMap { announcementText(it.publicPhrase).split(" ") }.toSet()
        val keywords = announcementText(query.expanded).split(" ").filter { it in topicWords || it !in filler }.joinToString(" ")
        if (keywords.isBlank()) return emptyList()
        val scores = PassageBm25(fields, PassageConfig()).search(keywords, distinct.size).toMap()
        val preferRecent = currentIntent(query)
        val ranked = distinct.mapNotNull { item ->
            val bm25 = scores[item.id] ?: return@mapNotNull null
            val title = announcementText(item.title)
            val matchingTerms = query.terms.count { term -> term.aliases.any { " $it " in " $title " } }
            val years = query.academicYear
            val titleYears = yearToken.findAll(title).map { it.value.toInt() }.toList()
            val mostRecent = (titleYears + listOfNotNull(item.date.take(4).toIntOrNull())).maxOrNull()
            val yearWeight = when {
                years != null && "$years " + (years + 1) in title -> 2.5
                years != null && academicPeriod.containsMatchIn(title) -> .15
                preferRecent && query.currentYear != null && mostRecent != null && mostRecent < query.currentYear - 1 -> .2
                preferRecent && query.currentYear != null && mostRecent == query.currentYear -> 1.25
                undatedTopic(query) && query.currentYear != null && mostRecent != null && mostRecent < query.currentYear - 2 -> .35
                else -> 1.0
            }
            val phraseWeight = when {
                matchingTerms > 1 && matchingTerms == query.terms.size -> 6.0
                matchingTerms > 0 -> 2.5
                else -> 1.0
            }
            val correctionWeight = if (item.corrected) 1.1 else 1.0
            val fullMatch = matchingTerms > 1 && matchingTerms == query.terms.size && yearWeight >= 1.0
            Result(item, bm25 * yearWeight * phraseWeight * correctionWeight, fullMatch)
        }
        return ranked.sortedWith(compareByDescending<Result> { it.fullMatch }.thenByDescending { it.score }.thenByDescending { it.item.date }.thenBy { it.item.id }).map { it.item }
    }
}
