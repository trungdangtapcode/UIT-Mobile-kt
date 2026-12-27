package vn.edu.uit.mobile.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlinx.datetime.Instant
import kotlinx.datetime.toLocalDateTime
import vn.edu.uit.mobile.common.UitTimeZone
import vn.edu.uit.mobile.model.*

enum class AverageMetric(val field: String) {
    CUMULATIVE("summary.gpa_accumulated"),
    OVERALL("summary.gpa_all"),
    TERM("semester_groups.average_point")
}

data class ReportedAverage(val metric: AverageMetric, val score: BigDecimal, val semester: String?, val version: String) {
    val id: String get() = practiceDigest(listOf(version, metric.field, semester.orEmpty(), score.toPlainString()))
}

enum class GradeTreatment { INCLUDED, PLANNED, PENDING, EXEMPT, SPECIAL, ZERO_CREDITS, UNKNOWN_STATUS, PREVIOUS_ATTEMPT, FAILED }
enum class GradeBlock { INCOMPLETE_COURSE, MISSING_ROWS, NO_CREDITS, AMBIGUOUS_ATTEMPT, UNKNOWN_STATUS, MISSING_SCORE, UNVERIFIED_RULE, UNKNOWN_SCALE, INVALID_WEIGHTS, MISSING_COMPONENT, OUT_OF_RANGE, UNKNOWN_TERM }
data class GradeContribution(
    val key: String,
    val term: String,
    val row: CourseGradeRow,
    val score: BigDecimal?,
    val treatment: GradeTreatment
) {
    val included get() = treatment == GradeTreatment.INCLUDED || treatment == GradeTreatment.PLANNED
    val product: BigDecimal? get() = if (included) score?.multiply(row.credits.toBigDecimal()) else null
}

/** A published reference is only applied as an official policy with matching program metadata. */
enum class AcademicPolicy(val version: String, val scale: Int) {
    UIT_790_2022("790/QĐ-ĐHCNTT-2022:24-25", 10)
}

data class GradeTrace(
    val snapshot: String,
    val metric: AverageMetric,
    val policy: String,
    val rows: List<GradeContribution>,
    val numerator: BigDecimal,
    val credits: Int,
    val reported: BigDecimal?,
    val blocked: GradeBlock?,
    val hypothetical: Boolean
) {
    val average: BigDecimal? get() = if (blocked == null && credits > 0) numerator.divide(credits.toBigDecimal(), MathContext.DECIMAL128) else null
    val displayed: BigDecimal? get() = average?.setScale(2, RoundingMode.HALF_UP)
    val mismatch: Boolean get() = !hypothetical && reported != null && displayed?.compareTo(reported)?.let { it != 0 } == true
    val id: String get() = practiceDigest(listOf(snapshot, policy, metric.name, hypothetical.toString()) + rows.map { "${it.key}:${it.treatment}:${it.row.credits}:${it.score}" })

    fun verifies(calculationId: String, value: BigDecimal): Boolean = id == calculationId && displayed?.compareTo(value) == 0
}

data class ScoreEquation(val target: BigDecimal, val totalWeight: Int, val knownPoints: BigDecimal, val remainingWeight: Int)

data class ScoreRequirement(val value: BigDecimal? = null, val unavailable: GradeBlock? = null, val equation: ScoreEquation? = null) {
    val feasible get() = value != null && value <= BigDecimal.TEN
}

object StudentGrades {
    private const val SCENARIO = "weighted-term-10-v1"

    fun selectTerm(terms: List<SemesterGradeSummary>, request: StudentQuestion, at: Long): SemesterGradeSummary? {
        request.selectedTerm?.let { selected -> return terms.singleOrNull { it.semesterName == selected } }
        val date = Instant.fromEpochSeconds(at).toLocalDateTime(UitTimeZone).date
        val year = request.year ?: (if (date.monthNumber >= 8) date.year else date.year - 1).toString()
        val candidates = terms.filter { term ->
            val key = announcementText(term.termKey.orEmpty() + " " + term.semesterName.substringBefore("·"))
            val firstYear = Regex("""\b20\d{2}\b""").find(term.year ?: term.semesterName)?.value
            val semester = request.term
            firstYear == year && (semester == null || Regex("""\b(?:hk|semester|hoc ky|hoc ki) ?$semester\b""").containsMatchIn(key))
        }
        return candidates.singleOrNull() ?: candidates.singleOrNull { term ->
            term.courses.any { it.totalScore == null && it.status.equals("normal", ignoreCase = true) }
        }
    }

    fun reported(record: StudentRecord.Grades): List<ReportedAverage> = buildList {
        val transcript = record.transcript
        fun addScore(metric: AverageMetric, score: Double?, term: String? = null) {
            if (score != null && score.isFinite() && score in 0.0..10.0) add(ReportedAverage(metric, score.toBigDecimal(), term, record.origin.version))
        }
        addScore(AverageMetric.CUMULATIVE, transcript.cumulativeGpa)
        addScore(AverageMetric.OVERALL, transcript.overallGpa)
        transcript.semesters.forEach { addScore(AverageMetric.TERM, it.semesterGpa, it.semesterName) }
    }

    fun attempts(record: StudentRecord.Grades, term: String? = null): List<GradeContribution> = record.transcript.semesters
        .flatMapIndexed { semesterIndex, semester ->
            if (term != null && term != semester.semesterName) return@flatMapIndexed emptyList()
            semester.courses.mapIndexed { index, row ->
                val key = practiceDigest(listOf(semester.year.orEmpty(), semester.termKey.orEmpty(), semester.semesterName, row.attemptId.orEmpty(), row.courseCode, index.toString(), semesterIndex.toString()))
                val grade = row.totalScore?.takeIf { it.isFinite() && it in 0.0..10.0 }?.toBigDecimal()
                val treatment = when {
                    row.status.lowercase() == "exempt" -> GradeTreatment.EXEMPT
                    row.status.uppercase() in setOf("I", "M", "BL") -> GradeTreatment.SPECIAL
                    row.incompleteCredits || row.invalidScore || row.credits < 0 || row.totalScore != null && grade == null -> GradeTreatment.UNKNOWN_STATUS
                    row.credits == 0 -> GradeTreatment.ZERO_CREDITS
                    row.status.lowercase() !in setOf("normal", "passed", "failed") -> GradeTreatment.UNKNOWN_STATUS
                    grade == null -> GradeTreatment.PENDING
                    else -> GradeTreatment.INCLUDED
                }
                GradeContribution(key, semester.semesterName, row, grade, treatment)
            }
        }

    /** Preserve every attempt. A verified equivalence map and inclusion set belong to the adapter. */
    fun reconcile(
        record: StudentRecord.Grades,
        metric: AverageMetric,
        term: String? = null,
        policy: AcademicPolicy? = null,
        scale: Int? = null,
        equivalentCodes: Map<String, String>? = null,
        excluded: Set<String>? = null
    ): GradeTrace {
        val rows = attempts(record, term.takeIf { metric == AverageMetric.TERM })
        val reported = reported(record).singleOrNull { it.metric == metric && (metric != AverageMetric.TERM || it.semester == term) }?.score
        val block = when {
            metric == AverageMetric.TERM && (term == null || record.transcript.semesters.count { it.semesterName == term } != 1) -> GradeBlock.UNKNOWN_TERM
            record.transcript.semesterRowsMissing || rows.isEmpty() || metric != AverageMetric.TERM && record.transcript.semesters.any { it.courses.isEmpty() } -> GradeBlock.MISSING_ROWS
            policy == null -> GradeBlock.UNVERIFIED_RULE
            scale != policy.scale -> GradeBlock.UNKNOWN_SCALE
            excluded == null ||
                equivalentCodes == null ||
                rows.any { it.row.courseCode.isBlank() } ||
                equivalentCodes.any { (from, to) -> from.isBlank() || to.isBlank() || to in equivalentCodes && equivalentCodes[to] != to } -> GradeBlock.AMBIGUOUS_ATTEMPT
            rows.any { it.row.incompleteCredits || it.row.invalidScore } -> GradeBlock.INCOMPLETE_COURSE
            rows.any { it.treatment == GradeTreatment.UNKNOWN_STATUS } -> GradeBlock.UNKNOWN_STATUS
            rows.any { it.treatment == GradeTreatment.PENDING } -> GradeBlock.MISSING_SCORE
            else -> null
        }
        if (block != null) return GradeTrace(record.origin.version, metric, policy?.version.orEmpty(), rows, BigDecimal.ZERO, 0, reported, block, false)
        fun group(row: GradeContribution) = equivalentCodes?.get(row.row.courseCode) ?: row.row.courseCode
        val eligible = rows.filter { it.included && it.row.courseCode !in excluded.orEmpty() }
        val best = eligible.groupBy(::group).mapValues { (_, attempts) -> attempts.maxBy { requireNotNull(it.score) }.key }
        val classified = rows.map {
            val treatment = when {
                it.row.courseCode in excluded.orEmpty() -> GradeTreatment.EXEMPT
                !it.included -> it.treatment
                metric != AverageMetric.TERM && best[group(it)] != it.key -> GradeTreatment.PREVIOUS_ATTEMPT
                metric == AverageMetric.CUMULATIVE && requireNotNull(it.score) < 5.toBigDecimal() -> GradeTreatment.FAILED
                else -> it.treatment
            }
            it.copy(treatment = treatment)
        }
        return trace(record, metric, requireNotNull(policy).version, classified, reported, false)
    }

    fun project(record: StudentRecord.Grades, term: String, estimates: Map<String, BigDecimal>): GradeTrace {
        val original = attempts(record, term)
        if (record.transcript.semesters.count { it.semesterName == term } != 1) {
            return GradeTrace(record.origin.version, AverageMetric.TERM, SCENARIO, original, BigDecimal.ZERO, 0, null, GradeBlock.UNKNOWN_TERM, true)
        }
        require(estimates.keys.all { id -> original.any { it.key == id && it.treatment == GradeTreatment.PENDING } })
        require(estimates.values.all { it >= BigDecimal.ZERO && it <= BigDecimal.TEN && it.scale() in 0..2 })
        val rows = original.map { row ->
            estimates[row.key]?.let { row.copy(score = it, treatment = GradeTreatment.PLANNED) } ?: row
        }
        return trace(record, AverageMetric.TERM, SCENARIO, rows, null, true)
    }

    private fun trace(record: StudentRecord.Grades, metric: AverageMetric, policy: String, rows: List<GradeContribution>, reported: BigDecimal?, hypothetical: Boolean): GradeTrace {
        val totalCredits = rows.filter { it.included || it.treatment == GradeTreatment.PENDING }.sumOf { it.row.credits.toLong() }
        val credits = rows.filter { it.included }.sumOf { it.row.credits.toLong() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val blocked = when {
            rows.isEmpty() -> GradeBlock.MISSING_ROWS
            totalCredits > Int.MAX_VALUE || rows.any { it.row.incompleteCredits || it.row.invalidScore } -> GradeBlock.INCOMPLETE_COURSE
            rows.any { it.treatment == GradeTreatment.UNKNOWN_STATUS } -> GradeBlock.UNKNOWN_STATUS
            rows.any { it.treatment == GradeTreatment.PENDING } -> GradeBlock.MISSING_SCORE
            credits <= 0 -> GradeBlock.NO_CREDITS
            else -> null
        }
        return GradeTrace(record.origin.version, metric, policy, rows, rows.mapNotNull { it.product }.fold(BigDecimal.ZERO, BigDecimal::add), credits, reported, blocked, hypothetical)
    }

    /** Conservative target at two decimals, without rounding existing course products. */
    fun requiredAverage(trace: GradeTrace, target: BigDecimal, strict: Boolean): ScoreRequirement {
        if (!trace.hypothetical || trace.blocked != GradeBlock.MISSING_SCORE) return ScoreRequirement(unavailable = trace.blocked ?: GradeBlock.NO_CREDITS)
        val pending = trace.rows.filter { it.treatment == GradeTreatment.PENDING }.sumOf { it.row.credits }
        if (pending <= 0) return ScoreRequirement(unavailable = GradeBlock.NO_CREDITS)
        if (target < BigDecimal.ZERO || target > BigDecimal.TEN || target.scale() !in 0..2) return ScoreRequirement(unavailable = GradeBlock.OUT_OF_RANGE)
        val threshold = if (strict) target.setScale(2, RoundingMode.FLOOR) + BigDecimal("0.01") else target
        val points = threshold * (trace.credits + pending).toBigDecimal() - trace.numerator
        return ScoreRequirement(
            points.divide(pending.toBigDecimal(), 2, RoundingMode.CEILING).max(BigDecimal.ZERO),
            equation = ScoreEquation(threshold, trace.credits + pending, trace.numerator, pending)
        )
    }

    fun requiredFinal(row: CourseGradeRow, courseTarget: BigDecimal): ScoreRequirement {
        if (courseTarget < BigDecimal.ZERO || courseTarget > BigDecimal.TEN || courseTarget.scale() !in 0..2) return ScoreRequirement(unavailable = GradeBlock.OUT_OF_RANGE)
        val weights = row.weights ?: return ScoreRequirement(unavailable = GradeBlock.INVALID_WEIGHTS)
        val components = listOf(weights.process to row.processScore, weights.midterm to row.midtermScore, weights.practice to row.practiceScore)
        val final = weights.final
        if (final == null || final !in 1..100 || components.any { it.first == null || it.first !in 0..100 } || components.sumOf { it.first ?: 0 } + final != 100) {
            return ScoreRequirement(unavailable = GradeBlock.INVALID_WEIGHTS)
        }
        var required = courseTarget * 100.toBigDecimal()
        for ((weight, score) in components) {
            if (weight == 0) continue
            if (score == null || !score.isFinite() || score !in 0.0..10.0) return ScoreRequirement(unavailable = GradeBlock.MISSING_COMPONENT)
            required -= score.toBigDecimal() * requireNotNull(weight).toBigDecimal()
        }
        return ScoreRequirement(
            required.divide(final.toBigDecimal(), 2, RoundingMode.CEILING).max(BigDecimal.ZERO),
            equation = ScoreEquation(courseTarget, 100, courseTarget * 100.toBigDecimal() - required, final)
        )
    }
}
