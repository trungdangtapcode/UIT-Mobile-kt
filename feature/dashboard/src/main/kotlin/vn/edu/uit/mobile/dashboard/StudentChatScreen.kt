package vn.edu.uit.mobile.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.feature.dashboard.R
import vn.edu.uit.mobile.model.ServiceFailureKind
import vn.edu.uit.mobile.model.StudentSection

@Composable
fun StudentChatScreen(vm: StudentChatViewModel, onBack: () -> Unit, onAccounts: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    DisposableEffect(vm) { onDispose { vm.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.recheckAge() }
    val back = {
        if (state.settings && state.grant != null) {
            vm.settings(false)
        } else {
            vm.settings(false)
            onBack()
        }
    }
    BackHandler { back() }
    StudentChatContent(state, back, onAccounts, vm::grant, vm::settings, vm::ask, vm::refresh, vm::revoke, vm::clear, vm::stop, vm::selectTerm, vm::editScenario)
}

@Composable
fun StudentChatContent(
    state: StudentChatState,
    onBack: () -> Unit,
    onAccounts: () -> Unit,
    onGrant: (StudentIdentity, Set<StudentSection>) -> Unit,
    onSettings: (Boolean) -> Unit,
    onAsk: (String) -> Unit,
    onRefresh: (StudentTurn) -> Unit,
    onRevoke: () -> Unit,
    onClear: () -> Unit,
    onStop: () -> Unit,
    onTerm: (Long, String) -> Unit = { _, _ -> },
    onScenario: (Long, GradeDraft) -> Unit = { _, _ -> }
) {
    val grant = state.grant
    val editing = state.settings || grant == null
    var question by remember(grant?.revision) { mutableStateOf("") }
    val handler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().testTag("student-context")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.student_back)) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.student_data), style = MaterialTheme.typography.titleLarge)
                Text(grant?.let { identityLabel(it.owner, state.students) } ?: stringResource(R.string.student_private), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!editing) {
                IconButton({
                    question = ""
                    onClear()
                }, enabled = state.turns.isNotEmpty() || state.busy || question.isNotEmpty()) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.student_clear)) }
                IconButton({ onSettings(true) }, Modifier.testTag("student-permissions")) { Icon(Icons.Outlined.Tune, stringResource(R.string.student_settings)) }
            }
        }
        state.problem?.let { problem ->
            Column(Modifier.padding(horizontal = 16.dp)) {
                InlineNotice(
                    stringResource(
                        when (problem) {
                            StudentChatProblem.CHANGED -> R.string.student_changed
                            StudentChatProblem.UNAVAILABLE -> R.string.student_error
                            StudentChatProblem.CANCELLED -> R.string.student_cancelled
                            StudentChatProblem.READ_ONLY -> R.string.student_read_only
                            StudentChatProblem.SENSITIVE -> R.string.student_sensitive
                            StudentChatProblem.HEALTH -> R.string.student_health_info
                        }
                    ),
                    problem == StudentChatProblem.UNAVAILABLE || problem == StudentChatProblem.CHANGED
                )
                if (problem == StudentChatProblem.HEALTH) {
                    val url = "https://portal.uit.edu.vn/sinh-vien/kham-suc-khoe"
                    var unresolved by remember { mutableStateOf(false) }
                    TextButton({ unresolved = runCatching { handler.openUri(url) }.isFailure }) { Text(stringResource(R.string.student_health_link)) }
                    if (unresolved) Text(url, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (editing) {
            PermissionEditor(state, onAccounts, onGrant, onRevoke)
            return@Column
        }
        key(grant.revision) {
            val list = rememberLazyListState()
            val latest = state.turns.lastOrNull()
            val motion = rememberPaneMotion(latest?.id, vertical = true) { _, _ -> 1 }
            LaunchedEffect(latest?.id) { if (latest != null) list.animateScrollToItem(state.turns.lastIndex) }
            TextButton({ onSettings(true) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), shape = TechnicalShapes.Control) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(grant.enabled.map { sectionName(it) }.joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Icon(Icons.Outlined.ExpandMore, stringResource(R.string.student_settings))
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("student-answers"), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (state.turns.isEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.student_empty), style = MaterialTheme.typography.titleLarge)
                            for (section in grant.enabled) {
                                val prompt = stringResource(
                                    when (section) {
                                        StudentSection.GRADES -> R.string.student_prompt_gpa
                                        StudentSection.TIMETABLE -> R.string.student_prompt_timetable
                                        StudentSection.DEADLINES -> R.string.student_prompt_deadlines
                                        StudentSection.TUITION -> R.string.student_prompt_tuition
                                    }
                                )
                                OutlinedButton({ onAsk(prompt) }, Modifier.fillMaxWidth(), enabled = !state.busy, shape = TechnicalShapes.Control) { Text(prompt) }
                            }
                        }
                    }
                }
                items(state.turns, key = { it.id }) { turn ->
                    Column(if (turn.id == latest?.id) motion.fillMaxWidth() else Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(Modifier.fillMaxWidth(.88f).align(Alignment.End), color = MaterialTheme.colorScheme.primaryContainer, shape = TechnicalShapes.Panel) {
                            Text(turn.question, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudyLedgerMark(Modifier.size(24.dp))
                            Text(stringResource(R.string.student_private), style = MaterialTheme.typography.labelMedium)
                        }
                        StudentAnswer(turn, state.asOf, onAccounts, { onRefresh(turn) }, state.busy, { onTerm(turn.id, it) }, { onScenario(turn.id, it) })
                        if (turn == latest && turn.request.kind == StudentQuestionKind.GPA) {
                            val prompt = stringResource(R.string.student_prompt_plan)
                            OutlinedButton({ onAsk(prompt) }, enabled = !state.busy, shape = TechnicalShapes.Control) { Text(prompt) }
                        }
                    }
                }
                if (state.problem == StudentChatProblem.UNAVAILABLE) {
                    item { state.pending?.let { text -> TextButton({ onAsk(text) }) { Text(stringResource(R.string.student_try_again)) } } }
                }
            }
            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.student_reading), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelMedium)
            }
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        OutlinedTextField(question, { question = it.take(1200) }, Modifier.weight(1f).testTag("student-question"), placeholder = { Text(stringResource(R.string.student_composer)) }, maxLines = 4, shape = TechnicalShapes.Field)
                        FilledIconButton({
                            if (state.busy) {
                                onStop()
                            } else {
                                onAsk(question)
                                question = ""
                            }
                        }, Modifier.size(56.dp).testTag("student-send"), enabled = state.busy || question.isNotBlank(), shape = TechnicalShapes.Control) {
                            Icon(if (state.busy) Icons.Outlined.Stop else Icons.Outlined.ArrowUpward, stringResource(if (state.busy) R.string.as_stop else R.string.as_send))
                        }
                    }
                    Text(stringResource(R.string.student_answer_local), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun identityLabel(owner: StudentIdentity, students: List<StudentIdentity>): String {
    if (owner.label.isNotBlank() && students.count { it.label == owner.label } == 1) return owner.label
    val ordinal = stringResource(R.string.student_account_index, students.indexOf(owner) + 1)
    return listOf(owner.label, ordinal).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun ColumnScope.PermissionEditor(
    state: StudentChatState,
    onAccounts: () -> Unit,
    onGrant: (StudentIdentity, Set<StudentSection>) -> Unit,
    onRevoke: () -> Unit
) {
    val grant = state.grant
    var selected by remember(state.students, grant?.revision) { mutableStateOf(grant?.owner ?: state.students.singleOrNull()) }
    var enabled by remember(selected, grant?.revision) { mutableStateOf(grant?.enabled?.takeIf { grant.owner == selected }.orEmpty()) }
    val required = state.pending?.let { StudentQuestions.parse(it, state.turns.lastOrNull()?.context).sections }.orEmpty()
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.student_disclosure), style = MaterialTheme.typography.bodyMedium)
        if (state.students.isEmpty()) {
            Text(stringResource(R.string.student_no_account))
            Button(onAccounts, Modifier.fillMaxWidth(), shape = TechnicalShapes.Control) { Text(stringResource(R.string.student_manage)) }
            return@Column
        }
        Text(stringResource(R.string.student_choose_account), style = MaterialTheme.typography.titleMedium)
        state.students.forEachIndexed { index, owner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("student-account-$index").selectable(selected == owner, role = Role.RadioButton) { selected = owner },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadioButton(selected == owner, null)
                Text(identityLabel(owner, state.students), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
        HorizontalDivider()
        Text(stringResource(R.string.student_select), style = MaterialTheme.typography.titleMedium)
        if (required.isNotEmpty()) Text(stringResource(R.string.student_source_help), style = MaterialTheme.typography.bodySmall)
        for (section in StudentSection.entries) {
            val available = selected?.sections?.contains(section) == true
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("student-section-${section.name}").toggleable(section in enabled, enabled = available, role = Role.Checkbox) { checked ->
                    enabled = if (checked) enabled + section else enabled - section
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Checkbox(section in enabled, null, enabled = available)
                Column(Modifier.weight(1f)) {
                    Text(sectionName(section), style = MaterialTheme.typography.bodyLarge)
                    if (available) {
                        val detail = when (section) {
                            StudentSection.GRADES -> R.string.student_grades_preview
                            StudentSection.TIMETABLE -> R.string.student_schedule_preview
                            StudentSection.DEADLINES -> R.string.student_deadlines_preview
                            StudentSection.TUITION -> R.string.student_fees_preview
                        }
                        Text(stringResource(detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (section in required) Text(stringResource(R.string.student_needs), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    if (selected != null && !available) Text(stringResource(R.string.student_no_link), style = MaterialTheme.typography.bodySmall)
                    if (selected == grant?.owner && section in enabled) {
                        state.turns.asReversed().firstNotNullOfOrNull { turn -> turn.records.firstOrNull { it.origin.section == section } }?.let {
                            StatusLine(it.origin, state.asOf)
                        }
                    }
                }
            }
        }
        if (selected?.sections?.size != StudentSection.entries.size) {
            TextButton(onAccounts) { Text(stringResource(R.string.student_manage)) }
        }
        Text(stringResource(R.string.student_retention), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (state.students.isNotEmpty()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Button(
                    { selected?.let { onGrant(it, enabled) } },
                    Modifier.fillMaxWidth().testTag("student-grant"),
                    enabled = selected != null && enabled.isNotEmpty() && (selected != grant?.owner && grant != null || enabled.containsAll(required)),
                    shape = TechnicalShapes.Control
                ) { Text(stringResource(R.string.student_apply)) }
                if (grant != null) {
                    TextButton(onRevoke, Modifier.fillMaxWidth().testTag("student-revoke")) {
                        Text(stringResource(R.string.student_revoke), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun sectionName(section: StudentSection) = stringResource(
    when (section) {
        StudentSection.GRADES -> R.string.student_grades
        StudentSection.TIMETABLE -> R.string.student_schedule
        StudentSection.DEADLINES -> R.string.student_deadlines
        StudentSection.TUITION -> R.string.student_fees
    }
)

@Composable
internal fun StatusLine(origin: StudentProvenance, now: Long) {
    val time = origin.lastSuccessAt
    val text = if (time > 0) stringResource(R.string.student_stamp, sectionName(origin.section), "${dateText(time)} · ${clockText(time)}") else stringResource(R.string.student_not_synced, sectionName(origin.section))
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (origin.stale(now) && (time > 0 || origin.failure != null)) Text(stringResource(if (origin.failure == ServiceFailureKind.SIGN_IN) R.string.student_expired else R.string.student_stale), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
}

@Composable
private fun StudentAnswer(turn: StudentTurn, asOf: Long, onAccounts: () -> Unit, onRefresh: () -> Unit, busy: Boolean, onTerm: (String) -> Unit, onScenario: (GradeDraft) -> Unit) {
    when (turn.request.kind) {
        StudentQuestionKind.HELP -> Text(stringResource(R.string.student_unknown))
        StudentQuestionKind.PRIORITIES -> Text(stringResource(R.string.student_priority))
        else -> Unit
    }
    for (record in turn.records) {
        when (record) {
            is StudentRecord.Grades -> {
                if (record.transcript.semesters.isEmpty() && StudentGrades.reported(record).isEmpty()) {
                    EmptyRecord(record)
                } else {
                    StudentGradeAnswer(record, turn, asOf, onTerm, onScenario)
                }
            }
            is StudentRecord.Deadlines -> {
                PeriodLabel(turn)
                val tasks = record.tasks.filter { task ->
                    task.submitted != true && (turn.request.period == StudentPeriod.OVERDUE || task.due >= turn.at)
                }
                val ordered = if (turn.request.period == StudentPeriod.OVERDUE) {
                    tasks.sortedWith(compareByDescending<DueTask> { it.canSubmitNow == true }.thenByDescending { it.due })
                } else {
                    tasks
                }
                if (ordered.isEmpty()) EmptyRecord(record)
                for (task in ordered.take(12)) {
                    Text(listOf(task.course, task.title).filter(String::isNotBlank).joinToString(" · "), style = MaterialTheme.typography.titleSmall)
                    Text("${dateText(task.due)} · ${clockText(task.due)}", style = MaterialTheme.typography.bodyMedium)
                    val status = when {
                        task.stale -> R.string.student_check
                        task.canSubmitNow == true -> R.string.student_submission_allowed
                        task.canSubmitNow == false -> R.string.student_submission_blocked
                        task.submitted == false && task.needsAction -> R.string.student_due_pending
                        else -> R.string.student_due_unknown
                    }
                    Text(stringResource(status), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                }
                Omitted(tasks.size, 12)
                Text(stringResource(R.string.student_deadline_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is StudentRecord.Timetable -> {
                PeriodLabel(turn)
                if (record.classes.isEmpty()) EmptyRecord(record)
                record.classes.take(25).forEach { meeting ->
                    Text(listOf(meeting.code, meeting.title).filter(String::isNotBlank).joinToString(" · "), style = MaterialTheme.typography.titleSmall)
                    Text("${dateText(meeting.start)} · ${clockText(meeting.start)}–${clockText(meeting.end)} · ${meeting.room}", style = MaterialTheme.typography.bodyMedium)
                }
                Omitted(record.classes.size, 25)
                if (record.classes.isNotEmpty()) Text(stringResource(R.string.student_schedule_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is StudentRecord.Tuition -> {
                if (record.terms.isEmpty()) EmptyRecord(record)
                record.terms.take(6).forEach { term ->
                    Text(term.term, style = MaterialTheme.typography.titleMedium)
                    Text(term.remaining?.let { stringResource(R.string.student_balance, it) } ?: stringResource(R.string.student_unknown_balance), style = MaterialTheme.typography.titleSmall)
                    if (term.status.isNotBlank()) Text(term.status)
                    for (date in listOf(term.due, term.secondDue).filter(String::isNotBlank)) Text(stringResource(R.string.student_due, date))
                    if (term.extension.isNotBlank()) Text(stringResource(R.string.student_extension, term.extension))
                }
                Omitted(record.terms.size, 6)
            }
        }
        SourceDetails(record, asOf)
    }
    if (turn.records.isNotEmpty()) {
        val expired = turn.records.any { it.origin.failure == ServiceFailureKind.SIGN_IN }
        TextButton(if (expired) onAccounts else onRefresh, enabled = !busy, shape = TechnicalShapes.Control) {
            Icon(if (expired) Icons.Outlined.Person else Icons.Outlined.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (expired) R.string.student_manage else R.string.student_refresh))
        }
    }
}

@Composable
private fun Omitted(size: Int, limit: Int) {
    if (size > limit) Text(stringResource(R.string.student_omitted, limit, size), style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun SourceDetails(record: StudentRecord, at: Long) {
    val origin = record.origin
    var expanded by remember(origin.version) { mutableStateOf(false) }
    if (record !is StudentRecord.Grades || record.transcript.semesters.isEmpty() && StudentGrades.reported(record).isEmpty()) StatusLine(origin, at)
    TextButton({ expanded = !expanded }, Modifier.testTag("student-source-${origin.section.name}"), shape = TechnicalShapes.Control) {
        Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
        Text(stringResource(R.string.student_source))
    }
    if (expanded) {
        val fields = if (record is StudentRecord.Grades) {
            StudentGrades.reported(record).map { it.metric.field }.distinct().map { "${origin.field}.$it" }.ifEmpty { listOf(origin.field) }
        } else {
            listOf(origin.field)
        }
        if (record is StudentRecord.Grades) Text(stringResource(R.string.student_scale_unknown), style = MaterialTheme.typography.bodySmall)
        Text(origin.sourcePath, style = MaterialTheme.typography.bodySmall.copy(fontFamily = CampusMono))
        fields.forEach { field -> Text(stringResource(R.string.student_field, field), style = MaterialTheme.typography.bodySmall) }
        Text(stringResource(R.string.student_snapshot, origin.version.take(12)), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EmptyRecord(record: StudentRecord) {
    val message = when {
        record.origin.lastSuccessAt == 0L -> R.string.student_no_data
        record.origin.partial || record.origin.failure != null -> R.string.student_source_unavailable
        else -> R.string.student_none
    }
    Text(stringResource(message))
}

@Composable
private fun PeriodLabel(turn: StudentTurn) {
    val window = StudentWindow.of(turn.request.period, turn.at)
    Text(
        stringResource(
            when (turn.request.period) {
                StudentPeriod.TODAY -> R.string.student_period_today
                StudentPeriod.THIS_WEEK -> R.string.student_period_week
                StudentPeriod.NEXT_WEEK -> R.string.student_period_next
                StudentPeriod.NEXT_48_HOURS -> R.string.student_period_hours
                StudentPeriod.OVERDUE -> R.string.student_late
            }
        ),
        style = MaterialTheme.typography.titleMedium
    )
    val period = when {
        turn.request.period == StudentPeriod.NEXT_48_HOURS || turn.request.period == StudentPeriod.OVERDUE ->
            stringResource(R.string.student_range, "${dateText(window.start)} ${clockText(window.start)}", "${dateText(window.endExclusive)} ${clockText(window.endExclusive)}")
        window.first == window.last -> dateText(window.start) + " · GMT+7"
        else -> stringResource(R.string.student_range, dateText(window.start), dateText(window.endExclusive - 1))
    }
    Text(period, style = MaterialTheme.typography.bodySmall)
}
