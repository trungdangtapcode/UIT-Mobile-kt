package vn.edu.uit.mobile.data

import vn.edu.uit.mobile.domain.*

/** Select verbatim passages for a phone with no model configured. Never synthesize a claim from a snippet. */
internal object CampusExcerpts {
    private val date = Regex("""\b\d{1,2}[./-]\d{1,2}(?:[./-]\d{2,4})?\b""")
    private val hour = Regex("""(?i)\b\d{1,2}\s*(?:h|giờ|:)\s*\d{0,2}\b""")
    private val stop = setOf("toi", "cua", "the", "nao", "nay", "sinh", "vien", "uit", "co", "can", "va", "cho", "voi", "duoc", "khong", "nhung", "theo", "and", "what", "where", "when")
    private data class Passage(val index: Int, val raw: String, val text: String, val relevance: Int) {
        fun has(vararg phrases: String) = phrases.any { " $it " in " $text " }
    }

    fun select(query: CampusQuery, evidence: List<AssistantEvidence>, latestQuestion: String = query.text): List<AssistantFact> {
        val asked = " " + query.text + " "
        fun wants(vararg phrases: String) = phrases.any { " $it " in asked }
        val whenRequested = wants("khi nao", "luc nao", "thoi gian", "ngay nao", "han", "bao gio", "when", "deadline", "date")
        val placeRequested = wants("o dau", "dia diem", "noi nhan", "phong nao", "where", "location")
        val preparation = wants("mang", "giay to", "chuan bi", "xuat trinh", "the sinh vien", "the sv", "bring", "documents", "prepare", "student card")
        val latest = " " + announcementText(latestQuestion) + " "
        fun asksNow(vararg phrases: String) = phrases.any { " $it " in latest }
        val accountContext = wants("ngan hang", "tai khoan", "pvcombank", "bank", "account")
        val branchException = accountContext && asksNow("chi nhanh khac", "another branch", "different branch", "other branch")
        val accountIdentifier = accountContext && asksNow("so dien thoai", "so tai khoan goc", "tai khoan goc", "phone number", "account alias", "original account number")
        val paymentTiming = asksNow("khi nao", "bao gio", "ngay nao", "when", "payment date") &&
            asksNow("tien hoc bong", "nhan tien", "chi tra hoc bong", "scholarship arrive", "scholarship be paid", "scholarship payment")
        val cohortSchedule = wants("dang ky hoc phan", "dkhp", "course registration") &&
            asksNow("khoa cua toi", "khoa nao", "theo khoa", "khoa tuyen", "cohort")
        val registrationAvailability = asksNow("con dang ky", "con kip dang ky", "con mo dang ky", "can i still register", "is registration still open")
        val terms = PassageTokens.read(query.expanded).filterNot { it in stop || it.length < 2 }.toSet()
        val used = mutableSetOf<String>()
        val facts = mutableListOf<AssistantFact>()
        for ((order, item) in evidence.withIndex()) {
            if (facts.size >= 10) break
            val rows = item.paragraphs.mapIndexed { index, raw ->
                val normalized = announcementText(raw)
                val phraseHits = query.terms.count { term -> term.aliases.any { " $it " in " $normalized " } }
                Passage(index, raw, normalized, PassageTokens.read(raw).distinct().count(terms::contains) + 3 * phraseHits)
            }
            val eligible = rows.filter { it.raw.trim().length >= 8 && it.text.length >= 6 }
            val selected = linkedSetOf<Passage>()
            if (paymentTiming) {
                // Account-update deadlines do not establish when a grant is paid.
                eligible.filter(::describesPaymentTiming).maxByOrNull { it.relevance }?.let { addFact(facts, used, item, it) }
                continue
            }
            // Preserve the specific exception in a follow-up even when an older notice
            // recommending a branch shares more general bank terms with the conversation.
            if (branchException) {
                eligible.firstOrNull { it.has("chi nhanh khac", "another branch", "different branch", "other branch", "other branches") }
                    ?.let(selected::add)
            }
            if (accountIdentifier) {
                eligible.firstOrNull { it.has("so dien thoai", "phone number", "account alias") && it.has("tai khoan", "account number") }
                    ?.let(selected::add)
            }
            if (cohortSchedule) {
                eligible.filter { row ->
                    date.containsMatchIn(row.raw) &&
                        row.has("khoa", "khoa tuyen", "cohort", "dot 2", "dang ky dieu chinh")
                }.take(4).forEach(selected::add)
            }
            if (registrationAvailability) {
                eligible.filter { date.containsMatchIn(it.raw) && it.has("mo cong dang ky", "thoi han dang ky", "han dang ky", "han chot dang ky", "registration deadline", "registration closes") }
                    .maxByOrNull { it.relevance }?.let(selected::add)
            }
            if (whenRequested) {
                eligible.filter { date.containsMatchIn(it.raw) || hour.containsMatchIn(it.raw) }
                    .maxByOrNull {
                        it.relevance + date.findAll(it.raw).take(2).count() * 2 +
                            (if (hour.containsMatchIn(it.raw)) 4 else 0) +
                            (if (it.has("thoi gian", "thoi han", "han chot", "tu ngay", "den ngay", "deadline")) 8 else 0)
                    }?.let(selected::add)
            }
            if (placeRequested) {
                val location = eligible.firstOrNull { it.has("dia diem", "noi nhan", "location", "venue") }
                if (location != null && location.text.length <= 20) {
                    rows.drop(location.index + 1).take(3)
                        .takeWhile { it.text.length > 7 && !it.has("luu y", "thoi gian", "lien he", "doi tuong", "hinh thuc") }
                        .forEach(selected::add)
                } else {
                    (location ?: eligible.firstOrNull { it.has("tai phong", "truoc phong", "tai sanh", "toa nha", "khu vuc") })?.let(selected::add)
                }
            }
            if (preparation) {
                eligible.filter { it.has("mang theo", "the sinh vien", "xuat trinh", "giay to", "can cuoc", "chuan bi", "student card") }
                    .maxByOrNull { it.relevance + (if (it.has("phai", "bat buoc", "can", "must")) 4 else 0) }?.let { row ->
                        if (row.raw.endsWith(":")) rows.drop(row.index + 1).take(2).forEach(selected::add) else selected += row
                    }
            }
            if (selected.isNotEmpty() || wants("dieu kien", "doi tuong", "eligible", "eligibility")) {
                eligible.firstOrNull { it.has("doi tuong", "dieu kien", "eligible") && it.text.length > 20 }?.let(selected::add)
            }
            if (selected.isEmpty()) {
                val seekingChange = wants("thay doi", "cap nhat", "changed", "changes", "update")
                val best = eligible.maxByOrNull { candidate ->
                    candidate.relevance + if (seekingChange && candidate.has("cap nhat", "thay doi", "chi su dung", "ap dung", "ke tu")) 4 else 0
                }
                if (best != null && (best.relevance > 0 || order == 0 && (eligible.size == 1 || item.source != null))) selected += best
            }
            if (wants("ngan hang nao", "which bank", "what bank")) {
                eligible.firstOrNull { it.has("ngan hang", "bank") && it.has("chi su dung", "su dung tai khoan", "chi tra", "tai khoan mo tai", "must use") }?.let(selected::add)
            }
            for (passage in selected.take(
                if (order == 0) {
                    6
                } else if (cohortSchedule) {
                    4
                } else {
                    2
                }
            )) {
                if (facts.size >= 10) break
                addFact(facts, used, item, passage)
            }
        }
        return facts.ifEmpty { listOf(AssistantFact(AssistantFactKind.UNKNOWN, "No verifiable source excerpt.")) }
    }

    private fun describesPaymentTiming(row: Passage): Boolean {
        val payment = row.has("nhan duoc tien hoc bong", "nhan tien hoc bong", "chi tra hoc bong", "scholarship payment", "scholarship will be paid")
        if (!payment) return false
        if (row.has("chua co thong tin", "chua cong bo", "chua xac dinh", "chua co lich", "not yet announced", "not yet confirmed", "no confirmed date")) return true
        return date.containsMatchIn(row.raw) &&
            row.has("ngay chi tra", "chi tra hoc bong vao", "nhan tien hoc bong vao", "payment date", "scholarship will be paid on") &&
            !row.has("han cap nhat", "thoi han cap nhat", "account update deadline")
    }

    private fun addFact(facts: MutableList<AssistantFact>, used: MutableSet<String>, item: AssistantEvidence, passage: Passage) {
        val quote = passage.raw.take(550).trimEnd { it.isWhitespace() || it.isHighSurrogate() }.trimStart()
        if (quote.length < 8 || !used.add(AssistantRules.normalize(quote))) return
        facts += AssistantFact(AssistantFactKind.FACT, quote, listOf(AssistantReference(item.id, passage.index, quote)))
    }
}
