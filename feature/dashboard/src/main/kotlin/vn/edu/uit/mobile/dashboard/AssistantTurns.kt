package vn.edu.uit.mobile.dashboard

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.datetime.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.feature.dashboard.R

/** A question, its citations and its actions stay separate lazy items so long replies can scroll. */
internal fun LazyListScope.assistantTurns(
    workspace: AssistantWorkspace,
    state: AssistantUiState,
    hidden: Set<String>,
    questionMotion: Modifier,
    answerMotion: Modifier,
    now: Long,
    onReference: (Pair<AssistantEvidence, AssistantReference>) -> Unit,
    onCoverage: () -> Unit,
    onCopy: (String) -> Unit,
    onChecklist: (AssistantTurn) -> Unit,
    onCheck: (AssistantTurn, List<AssistantChecklistItem>) -> Unit,
    onRecheck: (String) -> Unit,
    onReuse: (String) -> Unit,
    onDelete: (String) -> Unit,
    onSearchOnly: ((String) -> Unit)?
) {
    val latest = workspace.turns.lastOrNull()
    workspace.turns.forEach { turn ->
        if (turn.id in hidden) {
            item(key = "${turn.id}-private") {
                Column(Modifier.fillMaxWidth().testTag("assistant-hidden-turn")) {
                    Text(stringResource(R.string.as_private_history), style = MaterialTheme.typography.bodyMedium)
                    TextButton({ onDelete(turn.id) }, enabled = !state.busy && turn.status != AssistantTurnStatus.RUNNING) {
                        Text(stringResource(R.string.as_delete_answer))
                    }
                }
            }
            return@forEach
        }
        item(key = "${turn.id}-question") {
            val motion = if (turn.id == latest?.id) questionMotion else Modifier
            Row(motion.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                Surface(Modifier.fillMaxWidth(.88f).testTag("assistant-user-${turn.id}"), shape = TechnicalShapes.Panel, color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.as_you), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .7f))
                        Text(turn.question, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        item(key = "${turn.id}-identity") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyLedgerMark(Modifier.size(28.dp))
                    Text(stringResource(R.string.as_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    if (turn.status == AssistantTurnStatus.COMPLETE && turn.model.isNotBlank()) Text(turn.model, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                turn.forumCoverage?.let { ForumCoverageText(it) }
                turn.discovery?.let { DiscoverySummary(it, turn.model.isBlank()) }
            }
        }
        if (turn.status == AssistantTurnStatus.COMPLETE) {
            val refs = turn.facts.flatMap { it.references }.distinct()
            turn.facts.forEachIndexed { index, fact ->
                item(key = "${turn.id}-fact-$index") {
                    val motion = if (turn.id == latest?.id) answerMotion else Modifier
                    Column(motion.fillMaxWidth().testTag("assistant-answer-${turn.id}-$index"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val original = fact.references.singleOrNull()?.takeIf { turn.model.isBlank() && turn.discovery != null }
                        val previous = turn.facts.getOrNull(index - 1)?.references?.singleOrNull()?.evidenceId
                        if (original != null && previous != original.evidenceId) {
                            turn.evidence.find { it.id == original.evidenceId }?.let { source ->
                                TextButton(
                                    { onReference(source to original) },
                                    Modifier.fillMaxWidth().testTag("assistant-excerpt-${turn.id}-$index"),
                                    contentPadding = PaddingValues(0.dp),
                                    shape = TechnicalShapes.Control
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(source.title, style = MaterialTheme.typography.titleSmall)
                                        Text("${source.sourceLabel} · ${asSourceTime(source.publishedDate)}", style = MaterialTheme.typography.labelMedium)
                                        if (source.offline) Text(stringResource(R.string.as_saved_excerpt), color = MaterialTheme.colorScheme.tertiary)
                                    }
                                    Icon(Icons.Outlined.ChevronRight, stringResource(R.string.as_coverage))
                                }
                            }
                        }
                        if (fact.kind != AssistantFactKind.FACT) Text(stringResource(if (fact.kind == AssistantFactKind.SUGGESTION) R.string.as_suggestion else R.string.as_unknown), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                        val numbers = fact.references.map { refs.indexOf(it) + 1 }.joinToString(", ")
                        val label = if (turn.discovery != null && turn.model.isBlank() && fact.kind == AssistantFactKind.UNKNOWN) {
                            stringResource(R.string.as_no_excerpt)
                        } else {
                            fact.text
                        }
                        Text(label + if (numbers.isEmpty()) "" else "  [$numbers]", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            item(key = "${turn.id}-actions") {
                val unavailable = stringResource(R.string.as_no_excerpt)
                val copyText = turn.facts.joinToString("\n\n") { fact ->
                    if (turn.discovery != null && turn.model.isBlank() && fact.kind == AssistantFactKind.UNKNOWN) unavailable else fact.text
                }
                AssistantReplyActions(
                    turn, state, now, refs,
                    onReference = onReference,
                    onCoverage = onCoverage,
                    onCopy = { onCopy(copyText) },
                    onChecklist = { onChecklist(turn) },
                    onCheck = { items -> onCheck(turn, items) },
                    onRecheck = { onRecheck(turn.id) },
                    onReuse = { onReuse(turn.question) },
                    onDelete = { onDelete(turn.id) }
                )
            }
        } else {
            item(key = "${turn.id}-status") {
                if (turn.status == AssistantTurnStatus.RUNNING && state.busy) {
                    AssistantTyping(state.progress)
                } else {
                    Text(
                        stringResource(
                            when (turn.status) {
                                AssistantTurnStatus.CANCELLED -> R.string.as_cancelled
                                AssistantTurnStatus.INTERRUPTED -> R.string.as_interrupted
                                AssistantTurnStatus.RUNNING -> R.string.as_running
                                else -> R.string.as_failed
                            }
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (turn.status != AssistantTurnStatus.RUNNING) TextButton({ onReuse(turn.question) }) { Text(stringResource(R.string.as_reuse)) }
                    if (turn.status == AssistantTurnStatus.FAILED && workspace.scope.online && onSearchOnly != null && turn.id == latest?.id && !StudentQuestions.routedPrivately(turn.question)) {
                        TextButton(
                            { onSearchOnly(turn.question) },
                            Modifier.testTag("assistant-retry-excerpts"),
                            enabled = !state.busy && workspace.turns.size < AssistantRules.TURNS
                        ) { Text(stringResource(R.string.as_without_ai)) }
                    }
                }
            }
        }
    }
}

internal fun asSourceTime(value: String): String = runCatching { asTime(Instant.parse(value).epochSeconds) }.getOrDefault(value)

internal fun asTime(seconds: Long): String = if (seconds <= 0) "—" else Instant.fromEpochSeconds(seconds).toLocalDateTime(TimeZone.of("Asia/Ho_Chi_Minh")).toString().replace('T', ' ').take(16) + " GMT+07"

/** Number of lazy items preceding the most recent user message. */
internal fun assistantQuestionIndex(workspace: AssistantWorkspace, hidden: Set<String>): Int = workspace.turns.dropLast(1).sumOf { turn ->
    when {
        turn.id in hidden -> 1
        turn.status == AssistantTurnStatus.COMPLETE -> 3 + turn.facts.size
        else -> 3
    }
}

@Composable
private fun DiscoverySummary(report: AssistantDiscoveryReport, local: Boolean) {
    val status = when (report.status) {
        DiscoveryStatus.FOUND -> if (report.partial) R.string.as_some_sources else R.string.as_found_sources
        DiscoveryStatus.EMPTY -> R.string.as_zero_results
        DiscoveryStatus.INCOMPLETE -> if (report.yearMismatch) R.string.as_other_year else R.string.as_incomplete
        DiscoveryStatus.OFFLINE -> R.string.as_no_network
        DiscoveryStatus.RATE_LIMITED -> R.string.as_rate_limit
        DiscoveryStatus.DISABLED -> R.string.as_search_disabled
    }
    if (local) Text(stringResource(R.string.as_local_excerpts), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    Text(stringResource(status), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (report.sources.isNotEmpty()) Text(report.sources.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun AssistantTyping(progress: AssistantProgress?) {
    val stageMotion = rememberPaneMotion(progress?.tool, vertical = true) { _, _ -> 1 }
    Column(stageMotion.fillMaxWidth().testTag("assistant-progress"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                stringResource(
                    when (progress?.tool) {
                        "search_announcements", "search_uit" -> R.string.as_searching
                        "forum_discovery" -> R.string.as_forum_searching
                        "notice_discovery", "read_uit_source" -> R.string.as_reading
                        "read_announcement" -> R.string.as_reading
                        "read_forum_topic" -> R.string.as_forum_reading
                        "writing" -> R.string.as_writing
                        "verifying" -> R.string.as_verifying
                        else -> R.string.as_thinking
                    }
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!progress?.draft.isNullOrBlank()) {
            Text(stringResource(R.string.as_draft), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            Text(progress!!.draft, Modifier.testTag("assistant-draft"), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun AssistantReplyActions(
    turn: AssistantTurn,
    state: AssistantUiState,
    now: Long,
    refs: List<AssistantReference>,
    onReference: (Pair<AssistantEvidence, AssistantReference>) -> Unit,
    onCoverage: () -> Unit,
    onCopy: () -> Unit,
    onChecklist: () -> Unit,
    onCheck: (List<AssistantChecklistItem>) -> Unit,
    onRecheck: () -> Unit,
    onReuse: () -> Unit,
    onDelete: () -> Unit
) {
    var sources by rememberSaveable(turn.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (turn.discovery?.status?.let { it != DiscoveryStatus.FOUND } == true || turn.evidence.any { it.offline }) {
            TextButton(onReuse, enabled = !state.busy) { Text(stringResource(R.string.as_reuse)) }
        }
        turn.forumCoverage?.let { coverage ->
            val checked = state.forumChecks[turn.id]
            if (checked != null) {
                Text(
                    stringResource(
                        when (checked.freshness) {
                            AssistantForumFreshness.CURRENT -> R.string.as_forum_current
                            AssistantForumFreshness.CHANGED -> R.string.as_forum_changed
                            AssistantForumFreshness.UNAVAILABLE -> R.string.as_forum_unavailable
                        },
                        asTime(checked.at)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Row {
                TextButton(onRecheck, enabled = !state.busy && !state.checkingForum, modifier = Modifier.testTag("assistant-recheck-${turn.id}")) { Text(stringResource(if (state.checkingForum) R.string.as_forum_checking else R.string.as_forum_recheck)) }
                if (checked?.freshness == AssistantForumFreshness.CHANGED) TextButton(onReuse) { Text(stringResource(R.string.as_reuse)) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ sources = !sources }, Modifier.testTag("assistant-sources-${turn.id}"), shape = TechnicalShapes.Control, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Outlined.Source, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.as_sources_count, turn.evidence.size))
                Icon(if (sources) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onCopy) { Icon(Icons.Outlined.ContentCopy, stringResource(R.string.as_copy), Modifier.size(20.dp)) }
            if (turn.forumCoverage != null || turn.discovery != null) IconButton(onDelete, enabled = !state.busy) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.as_delete_answer), Modifier.size(20.dp)) }
            IconButton(onChecklist, enabled = !state.busy) { Icon(Icons.Outlined.Checklist, stringResource(if (turn.checklist.isEmpty()) R.string.as_checklist_create else R.string.as_checklist_edit), Modifier.size(20.dp)) }
        }
        if (sources) {
            Panel(Modifier.fillMaxWidth(), spacing = 8.dp) {
                Text(stringResource(R.string.as_historical, asTime(turn.at)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                turn.evidence.filter { e -> refs.any { it.evidenceId == e.id } }.forEach { evidence ->
                    Text("${evidence.sourceLabel} · ${asSourceTime(evidence.publishedDate)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(evidence.title, style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        refs.forEachIndexed { index, ref ->
                            if (ref.evidenceId == evidence.id) {
                                TextButton({ onReference(evidence to ref) }, Modifier.testTag("assistant-reference-${turn.id}-$index"), shape = TechnicalShapes.Control, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                    Text("[${index + 1}]")
                                }
                            }
                        }
                    }
                }
                TextButton(onCoverage) { Text(stringResource(R.string.as_coverage)) }
            }
        }
        if (turn.evidence.any { it.offline || it.abbreviated }) Text(stringResource(R.string.as_partial_evidence), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
        val changed = turn.evidence.any { e -> state.notices.items.find { it.url == e.url && it.bodyHtml.isNotEmpty() }?.let { assistantSourceVersion(it) != e.version } == true }
        if (changed || now - turn.at > 86400) Text(stringResource(R.string.as_stale), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
        turn.checklist.forEach { task ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(task.checked, { checked -> onCheck(turn.checklist.map { if (it.id == task.id) it.copy(checked = checked) else it }) }, enabled = !state.busy)
                Text(task.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun ForumScopeText(scope: AssistantForumScope) {
    Text(stringResource(R.string.as_forum_scope, scope.topicId, scope.startNumber, scope.limit), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.as_forum_boundary, AssistantRules.FORUM_POSTS), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ForumCoverageText(coverage: AssistantForumCoverage) {
    Text(stringResource(R.string.as_forum_coverage, coverage.loadedIds.size, coverage.selectedIds.size, coverage.firstNumber, coverage.lastNumber, coverage.streamCount), Modifier.testTag("assistant-forum-coverage"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    if (coverage.moreBefore || coverage.moreAfter) Text(stringResource(R.string.as_forum_partial), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
    if (coverage.unavailableIds.isNotEmpty() || coverage.abbreviated) Text(stringResource(R.string.as_forum_omitted), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
}
