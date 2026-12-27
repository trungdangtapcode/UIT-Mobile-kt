package vn.edu.uit.mobile.domain

/** Only these public campus phrases can cross the anonymous Forum search boundary. */
data class CampusTerm(val publicPhrase: String, val aliases: List<String>)

data class CampusQuery(val text: String, val terms: List<CampusTerm>, val academicYear: Int?) {
    val expanded: String get() = (text + " " + terms.joinToString(" ") { it.publicPhrase }).trim().take(400)
}

object CampusVocabulary {
    const val VERSION = 1
    val terms = listOf(
        CampusTerm("nhận quà", listOf("qua tang", "nhan qua", "phat qua", "qua dau nam", "qua nam hoc", "gift")),
        CampusTerm("khám sức khỏe", listOf("kham sk", "kham suc khoe", "ksk", "health examination", "medical check")),
        CampusTerm("PVComBank", listOf("pvcombank", "pvcom bank", "ngan hang", "tai khoan nhan", "bank account")),
        CampusTerm("học bổng", listOf("hoc bong", "hbkkht", "kkht", "scholarship")),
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
        val followUp = direct.isEmpty() && prior.isNotBlank() && Regex("""\b(vay|con|do|nay|ay|the thi|nguon nao|chi nhanh|dang ky|trong truong hop|then|that|same|what about|source)\b""").containsMatchIn(text)
        val selected = if (followUp) matches(prior) else direct
        val context = if (followUp) "$text $prior" else text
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
    fun rank(query: CampusQuery, documents: List<CampusDocument>): List<CampusDocument> {
        val distinct = documents.distinctBy { it.id }
        if (query.expanded.isBlank()) return distinct.sortedByDescending { it.date }
        val fields = distinct.map { item ->
            val text = listOf(item.title, item.title, item.excerpt, item.body).joinToString("\n")
            CoursePassage(item.id, item.id, 0, PassagePartKind.TEXT, 0, text.length, 1, 1, text)
        }
        val scores = PassageBm25(fields, PassageConfig()).search(query.expanded, distinct.size).toMap()
        val ranked = distinct.mapNotNull { item ->
            val bm25 = scores[item.id] ?: return@mapNotNull null
            val title = announcementText(item.title)
            val titleMatch = query.terms.any { term -> term.aliases.any { " $it " in " $title " } }
            val years = query.academicYear
            val yearWeight = when {
                years == null -> 1.0
                "$years " + (years + 1) in title -> 2.5
                Regex("""\b20\d{2} 20\d{2}\b""").containsMatchIn(title) -> .15
                else -> 1.0
            }
            val phraseWeight = if (titleMatch) 2.5 else 1.0
            val correctionWeight = if (item.corrected) 1.1 else 1.0
            item to bm25 * yearWeight * phraseWeight * correctionWeight
        }
        return ranked.sortedWith(compareByDescending<Pair<CampusDocument, Double>> { it.second }.thenByDescending { it.first.date }.thenBy { it.first.id }).map { it.first }
    }
}
