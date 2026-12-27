package vn.edu.uit.mobile.dashboard

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.feature.dashboard.R
import vn.edu.uit.mobile.model.SemesterGradeSummary

private fun BigDecimal.display() = setScale(2, RoundingMode.HALF_UP).toPlainString()
private fun BigDecimal.reported() = setScale(maxOf(scale(), 2)).toPlainString()

@Composable
internal fun StudentGradeAnswer(record: StudentRecord.Grades, turn: StudentTurn, asOf: Long, onTerm: (String) -> Unit, onScenario: (GradeDraft) -> Unit) {
    val question = turn.request
    val at = turn.at
    val summaries = remember(record) { StudentGrades.reported(record) }
    val terms = record.transcript.semesters
    // A specific row-age notice replaces the generic partial warning for a summary-only read.
    val stamp = if (record.transcript.semesterRowsMissing) record.origin.copy(partial = false) else record.origin
    var term by remember(record, question) { mutableStateOf(StudentGrades.selectTerm(terms, question, at)) }
    var transcript by remember { mutableStateOf(false) }
    var calculating by remember { mutableStateOf(question.kind !in setOf(StudentQuestionKind.GPA, StudentQuestionKind.EXPLAIN_GPA)) }
    val current = term
    if (!calculating) {
        val overall = summaries.filter { it.metric != AverageMetric.TERM }
        if (overall.isEmpty()) Text(stringResource(R.string.student_unreported))
        overall.forEach { summary ->
            val label = if (summary.metric == AverageMetric.CUMULATIVE) R.string.student_gpa_acc else R.string.student_gpa_all
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(summary.score.reported(), style = MaterialTheme.typography.titleLarge.copy(fontFamily = CampusMono), color = MaterialTheme.colorScheme.primary)
            }
        }
        StatusLine(stamp, asOf)
        summaries.filter { !record.transcript.semesterRowsMissing && it.metric == AverageMetric.TERM }.takeIf { it.size > 1 }?.minByOrNull { it.score }?.let { lowest ->
            Text(stringResource(R.string.student_lowest, lowest.semester.orEmpty(), lowest.score.reported()), style = MaterialTheme.typography.bodyMedium)
        }
        if (question.kind == StudentQuestionKind.EXPLAIN_GPA) {
            val check = remember(record) { StudentGrades.reconcile(record, AverageMetric.CUMULATIVE) }
            check.blocked?.let { Text(blockMessage(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary) }
        }
    }
    if (calculating) StatusLine(stamp, asOf)
    if (record.transcript.semesterRowsMissing) SemesterCacheNotice(record.transcript.retainedRowsAt)
    if (terms.isNotEmpty()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (terms.size > 1 || current == null) {
                var selecting by remember { mutableStateOf(false) }
                OutlinedButton({ selecting = true }, Modifier.fillMaxWidth().testTag("student-choose-term"), shape = TechnicalShapes.Control) {
                    Text(current?.semesterName ?: stringResource(R.string.student_term), Modifier.weight(1f))
                    Icon(androidx.compose.material.icons.Icons.Outlined.ExpandMore, stringResource(R.string.student_term))
                }
                if (selecting) {
                    AssistantDialog({ selecting = false }) {
                        Text(stringResource(R.string.student_term), style = MaterialTheme.typography.titleMedium)
                        terms.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(current == item, role = Role.RadioButton) {
                                    term = item
                                    onTerm(item.semesterName)
                                    selecting = false
                                },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RadioButton(current == item, null)
                                Text(item.semesterName)
                            }
                        }
                        TextButton({ selecting = false }) { Text(stringResource(R.string.student_close)) }
                    }
                }
            } else {
                Text(current.semesterName, style = MaterialTheme.typography.titleSmall)
            }
            if (current != null) {
                current.semesterGpa?.takeIf { it.isFinite() && it in 0.0..10.0 }?.let { score ->
                    Text(stringResource(R.string.student_gpa_term) + " · " + score.toBigDecimal().reported(), style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Text(stringResource(R.string.student_missing_term), style = MaterialTheme.typography.bodyMedium)
            }
            if (calculating && current != null) {
                key(current.semesterName) { GradeScenario(record, current, turn, onScenario) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ transcript = true }, enabled = current != null, shape = TechnicalShapes.Control, modifier = Modifier.testTag("student-transcript")) {
                    Text(stringResource(R.string.student_transcript))
                }
                TextButton({ calculating = !calculating }, shape = TechnicalShapes.Control) {
                    Text(stringResource(if (calculating) R.string.student_reported else R.string.student_calculate))
                }
            }
        }
    } else if (!record.transcript.semesterRowsMissing) {
        Text(stringResource(R.string.student_missing_term), style = MaterialTheme.typography.bodyMedium)
    }
    if (transcript && current != null) {
        AssistantDialog({ transcript = false }) {
            Text(current.semesterName, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.student_reported), style = MaterialTheme.typography.labelMedium)
            current.courses.forEach { row ->
                HorizontalDivider()
                Text(row.courseCode + " · " + row.courseName, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.student_credits, row.credits) + " · " + (row.totalScore?.toString() ?: "—"), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.student_weights, row.processScore ?: "—", row.midtermScore ?: "—", row.practiceScore ?: "—", row.finalScore ?: "—"), style = MaterialTheme.typography.bodySmall)
            }
            TextButton({ transcript = false }) { Text(stringResource(R.string.student_close)) }
        }
    }
}

@Composable
private fun GradeScenario(record: StudentRecord.Grades, term: SemesterGradeSummary, turn: StudentTurn, onEdit: (GradeDraft) -> Unit) {
    val request = turn.request
    val draft = turn.draft ?: GradeDraft(request.target?.toPlainString().orEmpty(), request.strict)
    val attempts = remember(record, term) { StudentGrades.attempts(record, term.semesterName) }
    val pending = attempts.filter { it.treatment == GradeTreatment.PENDING }
    val target = draft.target
    val strict = draft.strict
    val estimates = draft.estimates ?: remember(request, pending) {
        val fixed = request.assumedScore
        val largest = pending.maxByOrNull { it.row.credits }
        when {
            request.kind == StudentQuestionKind.MAXIMUM -> pending.associate { it.key to "10" }
            request.kind in setOf(StudentQuestionKind.FIX_HEAVIEST, StudentQuestionKind.FINAL_EXAM) && fixed != null && largest != null && pending.count { it.row.credits == largest.row.credits } == 1 ->
                mapOf(largest.key to fixed.toPlainString())
            else -> emptyMap()
        }
    }
    val invalid = estimates.values.any { it.isNotEmpty() && it.asScore() == null }
    val trace = remember(record, term, estimates) {
        StudentGrades.project(record, term.semesterName, estimates.mapNotNull { (id, value) -> value.asScore()?.let { id to it } }.toMap())
    }
    val desired = target.asScore()
    val required = if (desired != null && trace.blocked == GradeBlock.MISSING_SCORE && !invalid) StudentGrades.requiredAverage(trace, desired, strict) else null
    Text(stringResource(R.string.student_simulated), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Text(stringResource(R.string.student_hypothesis), style = MaterialTheme.typography.bodySmall)
    if (invalid || target.isNotBlank() && desired == null) {
        Text(stringResource(R.string.student_invalid_score), color = MaterialTheme.colorScheme.error)
    } else {
        trace.displayed?.let { score ->
            Text(score.display(), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = CampusMono), color = MaterialTheme.colorScheme.primary)
            if (estimates.isEmpty() && term.semesterGpa?.toBigDecimal()?.subtract(score)?.abs()?.let { it > BigDecimal("0.005") } == true) {
                Text(stringResource(R.string.student_mismatch), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (required != null) {
            val result = required.value
            if (result != null) {
                Text(if (required.feasible) stringResource(R.string.student_required, result.display()) else stringResource(R.string.student_impossible), style = MaterialTheme.typography.titleSmall)
            } else {
                required.unavailable?.let { Text(blockMessage(it)) }
            }
        } else {
            trace.blocked?.let { Text(blockMessage(it)) }
        }
    }
    if (pending.isNotEmpty()) {
        if (request.assumedScore != null && pending.count { it.row.credits == pending.maxOf { row -> row.row.credits } } > 1 && estimates.isEmpty()) {
            Text(stringResource(R.string.student_tie), style = MaterialTheme.typography.bodySmall)
        }
        ScoreField(target, stringResource(R.string.student_target)) { onEdit(draft.copy(target = it)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(strict, { onEdit(draft.copy(strict = it)) })
            Text(stringResource(R.string.student_more_than), style = MaterialTheme.typography.bodyMedium)
        }
        if (request.kind == StudentQuestionKind.FINAL_EXAM) Text(stringResource(R.string.student_final_help), style = MaterialTheme.typography.bodySmall)
        pending.forEach { attempt ->
            val row = attempt.row
            val raw = estimates[attempt.key].orEmpty()
            Text(row.courseName + " · " + stringResource(R.string.student_credits, row.credits), style = MaterialTheme.typography.titleSmall)
            ScoreField(raw, stringResource(R.string.student_estimate, row.courseCode)) { onEdit(draft.copy(estimates = estimates + (attempt.key to it))) }
            if (request.kind == StudentQuestionKind.FINAL_EXAM) {
                val courseTarget = raw.asScore()
                if (courseTarget != null) {
                    val exam = StudentGrades.requiredFinal(row, courseTarget)
                    Text(
                        when {
                            exam.unavailable != null -> blockMessage(requireNotNull(exam.unavailable))
                            !exam.feasible -> stringResource(R.string.student_impossible)
                            else -> stringResource(R.string.student_final, row.courseCode, requireNotNull(exam.value).display())
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    exam.equation?.let { eq ->
                        Text(stringResource(R.string.student_final_equation, eq.target.display(), eq.knownPoints.stripTrailingZeros().toPlainString(), eq.remainingWeight), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        TextButton({ onEdit(draft.copy(estimates = pending.associate { it.key to "10" })) }, shape = TechnicalShapes.Control) { Text(stringResource(R.string.student_all_tens)) }
        if (estimates.isNotEmpty()) TextButton({ onEdit(draft.copy(estimates = emptyMap())) }, shape = TechnicalShapes.Control) { Text(stringResource(R.string.student_reset)) }
    }
    var showTrace by remember { mutableStateOf(request.kind == StudentQuestionKind.EXPLAIN_GPA) }
    TextButton({ showTrace = !showTrace }, shape = TechnicalShapes.Control, modifier = Modifier.testTag("student-calculation")) { Text(stringResource(if (showTrace) R.string.student_close else R.string.student_details)) }
    if (showTrace) {
        Text(stringResource(R.string.student_formula), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.student_denominator, trace.credits, trace.numerator.stripTrailingZeros().toPlainString()))
        required?.equation?.let { eq ->
            Text(stringResource(R.string.student_target_equation, eq.target.display(), eq.totalWeight, eq.knownPoints.stripTrailingZeros().toPlainString(), eq.remainingWeight))
        }
        Text(stringResource(R.string.student_assumptions), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.student_precision), style = MaterialTheme.typography.bodySmall)
        trace.rows.forEach { contribution ->
            val reason = when (contribution.treatment) {
                GradeTreatment.INCLUDED -> R.string.student_recorded
                GradeTreatment.PLANNED -> R.string.student_estimated
                GradeTreatment.PENDING -> R.string.student_pending
                GradeTreatment.EXEMPT -> R.string.student_exempt
                GradeTreatment.UNKNOWN_STATUS -> R.string.student_unknown_status
                else -> R.string.student_excluded
            }
            val label = if (contribution.included) {
                "${contribution.row.credits} × ${contribution.score} = ${contribution.product?.stripTrailingZeros()?.toPlainString()}"
            } else {
                stringResource(R.string.student_credits, contribution.row.credits)
            }
            Text("${contribution.row.courseCode} · $label · " + stringResource(reason), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ScoreField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 5 && it.all { ch -> ch.isDigit() || ch in ".," }) onChange(it) },
        label = { Text(label) },
        shape = TechnicalShapes.Field,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        isError = value.isNotEmpty() && value.asScore() == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}

@Composable
private fun blockMessage(block: GradeBlock): String = stringResource(
    when (block) {
        GradeBlock.INCOMPLETE_COURSE -> R.string.student_incomplete_course
        GradeBlock.MISSING_ROWS, GradeBlock.UNKNOWN_TERM -> R.string.student_missing_term
        GradeBlock.NO_CREDITS -> R.string.student_no_credits
        GradeBlock.AMBIGUOUS_ATTEMPT, GradeBlock.UNKNOWN_STATUS -> R.string.student_unknown_status
        GradeBlock.MISSING_SCORE -> R.string.student_need_estimate
        GradeBlock.UNVERIFIED_RULE, GradeBlock.UNKNOWN_SCALE -> R.string.student_policy_unknown
        GradeBlock.INVALID_WEIGHTS -> R.string.student_invalid_weights
        GradeBlock.MISSING_COMPONENT -> R.string.student_missing_components
        GradeBlock.OUT_OF_RANGE -> R.string.student_invalid_score
    }
)
