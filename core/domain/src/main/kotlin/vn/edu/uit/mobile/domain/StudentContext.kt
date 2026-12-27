package vn.edu.uit.mobile.domain

import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.*
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.model.*

/** A local lease changes when either linked service signs out or replaces its session. */
data class StudentIdentity(val key: String, val label: String, val sections: Set<StudentSection>, val revision: String)

data class StudentGrant(val owner: StudentIdentity, val enabled: Set<StudentSection>, val revision: Long) {
    init {
        require(enabled.isNotEmpty() && owner.sections.containsAll(enabled))
    }
}

/** Only category-specific values leave the data adapter. These types never enter the model protocol. */
data class StudentProvenance(
    val section: StudentSection,
    val sourcePath: String,
    val field: String,
    val lastSuccessAt: Long,
    val version: String,
    val failure: ServiceFailureKind? = null,
    val partial: Boolean = false
) {
    fun stale(now: Long) = lastSuccessAt <= 0 || lastSuccessAt > now || now - lastSuccessAt > 86400 || failure != null || partial
}

sealed interface StudentRecord {
    val origin: StudentProvenance
    data class Grades(override val origin: StudentProvenance, val transcript: AcademicTranscript) : StudentRecord
    data class Timetable(override val origin: StudentProvenance, val classes: List<ClassMeeting>) : StudentRecord
    data class Deadlines(override val origin: StudentProvenance, val tasks: List<DueTask>) : StudentRecord
    data class Tuition(override val origin: StudentProvenance, val terms: List<TuitionBalance>) : StudentRecord
}

data class ClassMeeting(val code: String, val title: String, val room: String, val start: Long, val end: Long)
data class DueTask(val title: String, val due: Long, val course: String, val submitted: Boolean?, val needsAction: Boolean, val stale: Boolean, val canSubmitNow: Boolean? = null)
data class TuitionBalance(val term: String, val remaining: String?, val due: String, val secondDue: String, val extension: String, val status: String)

interface StudentContextSource {
    val identities: Flow<List<StudentIdentity>>
    suspend fun read(grant: StudentGrant, section: StudentSection, window: StudentWindow, refresh: Boolean): StudentRecord
}

enum class StudentPeriod { TODAY, THIS_WEEK, NEXT_WEEK, NEXT_48_HOURS, OVERDUE }
data class StudentWindow(val start: Long, val endExclusive: Long) {
    init {
        require(endExclusive > start && endExclusive - start <= 32L * 86400)
    }
    val first: LocalDate get() = Instant.fromEpochSeconds(start).toLocalDateTime(UitTimeZone).date
    val last: LocalDate get() = Instant.fromEpochSeconds(endExclusive - 1).toLocalDateTime(UitTimeZone).date

    companion object {
        fun of(period: StudentPeriod, now: Long): StudentWindow {
            val day = Instant.fromEpochSeconds(now).toLocalDateTime(UitTimeZone).date
            val monday = day.minus(day.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
            fun midnight(date: LocalDate) = dateAt(date, LocalTime(0, 0))
            return when (period) {
                StudentPeriod.TODAY -> StudentWindow(midnight(day), midnight(day.plus(1, DateTimeUnit.DAY)))
                StudentPeriod.THIS_WEEK -> StudentWindow(midnight(monday), midnight(monday.plus(7, DateTimeUnit.DAY)))
                StudentPeriod.NEXT_WEEK -> StudentWindow(midnight(monday.plus(7, DateTimeUnit.DAY)), midnight(monday.plus(14, DateTimeUnit.DAY)))
                StudentPeriod.NEXT_48_HOURS -> StudentWindow(now, now + 48 * 3600)
                StudentPeriod.OVERDUE -> StudentWindow(now - 30L * 86400, now)
            }
        }
    }
}

enum class StudentQuestionKind {
    GPA,
    EXPLAIN_GPA,
    PROJECT,
    MAXIMUM,
    FIX_HEAVIEST,
    FINAL_EXAM,
    TIMETABLE,
    DEADLINES,
    PRIORITIES,
    TUITION,
    HEALTH_APPOINTMENT,
    READ_ONLY,
    SENSITIVE_INPUT,
    HELP
}

data class StudentQuestion(
    val kind: StudentQuestionKind,
    val period: StudentPeriod = StudentPeriod.THIS_WEEK,
    val target: BigDecimal? = null,
    val strict: Boolean = false,
    val assumedScore: BigDecimal? = null,
    val term: String? = null,
    val year: String? = null,
    val selectedTerm: String? = null
) {
    val sections: Set<StudentSection> get() = when (kind) {
        StudentQuestionKind.GPA, StudentQuestionKind.EXPLAIN_GPA, StudentQuestionKind.PROJECT, StudentQuestionKind.MAXIMUM,
        StudentQuestionKind.FIX_HEAVIEST, StudentQuestionKind.FINAL_EXAM -> setOf(StudentSection.GRADES)
        StudentQuestionKind.TIMETABLE -> setOf(StudentSection.TIMETABLE)
        StudentQuestionKind.DEADLINES -> setOf(StudentSection.DEADLINES)
        StudentQuestionKind.PRIORITIES -> setOf(StudentSection.TIMETABLE, StudentSection.DEADLINES)
        StudentQuestionKind.TUITION -> setOf(StudentSection.TUITION)
        else -> emptySet()
    }
}

/** Route personal questions before the public history or any provider sees the prompt. */
object StudentQuestions {
    private val number = Regex("""(?<![\p{L}\d.,-])(?:10(?:[.,]0{1,2})?|[0-9](?:[.,]\d{1,2})?)(?![\p{L}\d]|[.,]\d)""")
    private val identifier = Regex("""(?i)\b\d{8,}\b|@(?:gm\.)?uit\.edu\.vn\b|(?<!\w)sk-[\w-]{12,}""")
    private val termInQuestion = Regex("""(?i)\b(?:hk|h[oọ]c k[yỳiì]|semester)\s*[123]\b""")
    private val semester = Regex("""\b(?:hk|hoc ky|hoc ki|semester)\s*([123])\b""")
    private val academicYear = Regex("""\b(20\d{2})(?:\s+20\d{2})?\b""")

    private const val GRADE_ABBREVIATIONS = "gpa|cpa|tbtl|dtb|dtbtl|dtbctl|dtbhk|dtbc"
    private val personalGrade = Regex("""\b(?:$GRADE_ABBREVIATIONS|diem trung binh|diem tich luy|diem tong ket|diem hoc tap|bang diem|diem cuoi ky|diem cuoi ki|transcript|grades?|(?:term|semester|weighted) average|final exam score)\b""")
    private val credentialWords = Regex("""\b(mat khau cua toi|my password|my bank account number|my student id is)\b""")

    // A more precise score must still stay private. Only 'number' above
    // is allowed to supply numeric inputs to the two-decimal projection.
    private val joinedScore = Regex("""\b(?:$GRADE_ABBREVIATIONS)\d{1,2}\b""")
    private const val SCORE = """(?<![\p{L}\d.,])(?:10|\d)(?:[.,]\d+)?"""
    private val disclosedNumber = Regex("""$SCORE(?![\p{L}\d]|[.,]\d)""")
    private val scoreWithUnit = Regex("""$SCORE\s*(?:điểm|diem|points?)\b""", RegexOption.IGNORE_CASE)
    private val reportedScore = Regex("""\b(?:i (?:scored|got|earned)|my score(?: is| was)?|(?:toi|minh|em|tui|tao) (?:duoc|dat|co diem)) (?:10|\d)\b(?! (?:suat |hoc bong|scholarships?\b))""")
    private val scholarship = Regex("""\b(?:hoc bong|scholarships?)\b""")
    private val decimalOrScale = Regex("""$SCORE\s*/\s*(?:4|10)\b|(?<!\d)\d{1,2}[.,]\d+\b""")
    private val speaker = Regex("""\b(?:toi|minh|em|tui|tao|my|mine|i)\b""")

    /** Also used to hide legacy turns written before mixed grade/policy prompts were protected. */
    fun sensitive(raw: String): Boolean {
        val text = announcementText(raw)
        return identifier.containsMatchIn(raw) || credentialWords.containsMatchIn(text) || personalScore(raw, text)
    }

    private fun personalScore(raw: String, text: String): Boolean {
        if (joinedScore.containsMatchIn(text)) return true
        val firstPerson = speaker.containsMatchIn(text)
        if (personalGrade.containsMatchIn(text)) return firstPerson || disclosedNumber.containsMatchIn(termInQuestion.replace(raw, " "))
        if (!firstPerson) return false
        if (scoreWithUnit.containsMatchIn(raw)) return true
        return reportedScore.containsMatchIn(text) &&
            (decimalOrScale.containsMatchIn(raw) || scholarship.containsMatchIn(text) || "i scored" in text || "my score" in text)
    }

    /** General policy wording must never override an explicit score or a first-person grade. */
    fun routedPrivately(raw: String): Boolean {
        val kind = parse(raw).kind
        if (kind == StudentQuestionKind.HELP) return false
        if (kind in setOf(StudentQuestionKind.SENSITIVE_INPUT, StudentQuestionKind.READ_ONLY, StudentQuestionKind.HEALTH_APPOINTMENT)) return true
        val text = " " + announcementText(raw) + " "
        fun has(vararg words: String) = words.any { " $it " in text }
        if (personalScore(raw, text)) return true
        if (has("my", "cua toi", "cua minh", "cua em", "toi co", "toi can", "toi con", "minh con", "chua nop", "ky nay")) return true
        return !has("tom tat", "thong bao", "dieu kien", "quy dinh", "quy che", "hoc bong", "bai viet", "forum", "policy", "scholarship", "summarize", "notice", "this post", "this topic")
    }

    fun parse(raw: String, previous: StudentQuestion? = null): StudentQuestion {
        val text = " " + announcementText(raw) + " "
        fun has(vararg alternatives: String) = alternatives.any { " $it " in text }
        val grade = personalGrade.containsMatchIn(text) || personalScore(raw, text)
        val task = has("deadline", "deadlines", "han nop", "bai tap", "chua nop", "assignment", "assignments", "qua han", "overdue")
        val calendar = has("lich hoc", "thoi khoa bieu", "tkb", "timetable", "my schedule", "my classes", "classes do i have", "class do i have", "what classes")
        val gradeFollowUp = previous?.sections?.contains(StudentSection.GRADES) == true
        val action = has("dang ky", "nop bai", "doi tai khoan", "cap nhat", "huy lich", "thanh toan", "register", "submit", "book", "pay", "change")
        val kind = when {
            identifier.containsMatchIn(raw) || credentialWords.containsMatchIn(text) -> StudentQuestionKind.SENSITIVE_INPUT
            has("dang ky giup", "nop bai giup", "thay toi", "thanh toan giup", "cap nhat tai khoan ngan hang va dang ky") ||
                action &&
                has("giup toi", "giup minh", "ho toi", "ho minh", "for me", "on my behalf") -> StudentQuestionKind.READ_ONLY
            has("lich hen", "lich kham cua toi", "toi da dang ky kham", "my appointment", "my health appointment", "my health check") -> StudentQuestionKind.HEALTH_APPOINTMENT
            has("hoc phi", "tuition", "con no") && (previous != null || has("toi", "minh", "cua em", "my", "con no", "con lai", "balance")) -> StudentQuestionKind.TUITION
            has("diem cuoi ky", "diem cuoi ki", "final exam score") -> StudentQuestionKind.FINAL_EXAM
            has("nhieu tin chi nhat", "highest credit", "most credits") -> StudentQuestionKind.FIX_HEAVIEST
            (grade || gradeFollowUp) && has("cao nhat", "diem toi da", "gpa toi da", "maximum", "duoc 10", "all 10", "all tens") -> StudentQuestionKind.MAXIMUM
            (grade || gradeFollowUp) && (has("muc tieu", "hon", "dat", "can bao nhieu", "neu", "target", "what if", "lon hon", "above", "greater than", "at least") || '>' in raw || '≥' in raw) -> StudentQuestionKind.PROJECT
            (grade || gradeFollowUp) && has("vi sao", "cach tinh", "giai thich", "phep tinh", "why", "explain", "tinh nhu the nao") -> StudentQuestionKind.EXPLAIN_GPA
            grade -> StudentQuestionKind.GPA
            task && (calendar || has("uu tien", "lam gi truoc", "prioritize")) -> StudentQuestionKind.PRIORITIES
            task -> StudentQuestionKind.DEADLINES
            calendar -> StudentQuestionKind.TIMETABLE
            previous != null && has("tuan sau", "tuan nay", "hom nay", "next week", "this week", "today", "48 gio", "nguon nao", "tiep theo", "show sources") -> previous.kind
            else -> StudentQuestionKind.HELP
        }
        val period = when {
            has("qua han", "tre han", "overdue") -> StudentPeriod.OVERDUE
            has("48 gio", "48 hours") -> StudentPeriod.NEXT_48_HOURS
            has("tuan sau", "tuan toi", "next week") -> StudentPeriod.NEXT_WEEK
            has("hom nay", "toi nay", "today", "tonight") -> StudentPeriod.TODAY
            has("tuan nay", "this week") -> StudentPeriod.THIS_WEEK
            previous?.kind == kind -> previous.period
            else -> StudentPeriod.THIS_WEEK
        }
        val currentTerm = has("ky nay", "ki nay", "hoc ky nay", "hoc ki nay", "this term", "this semester", "current semester", "current term")
        val priorTerm = previous.takeIf { gradeFollowUp && !currentTerm }
        val explicitTerm = semester.find(text)?.groupValues?.get(1)
        val year = academicYear.find(text)?.groupValues?.get(1)
        val cleaned = termInQuestion.replace(raw, " ")
        val parsedScore = number.findAll(cleaned).singleOrNull()?.value?.replace(',', '.')?.toBigDecimalOrNull()
        val target = parsedScore.takeIf { kind == StudentQuestionKind.PROJECT }
        val fixed = parsedScore.takeIf { kind == StudentQuestionKind.FIX_HEAVIEST }
        return StudentQuestion(
            kind,
            period,
            target ?: previous?.target?.takeIf { gradeFollowUp && kind != StudentQuestionKind.PROJECT },
            if (target != null) ('>' in raw && ">=" !in raw || has("lon hon", "tren", "hon", "above", "greater than")) else gradeFollowUp && previous?.strict == true,
            fixed ?: previous?.assumedScore?.takeIf { gradeFollowUp && kind == StudentQuestionKind.FINAL_EXAM },
            explicitTerm ?: priorTerm?.term?.takeIf { year == null },
            year ?: priorTerm?.year,
            priorTerm?.selectedTerm?.takeIf { year == null && explicitTerm == null }
        )
    }
}
