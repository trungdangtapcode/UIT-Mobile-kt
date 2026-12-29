package vn.edu.uit.mobile.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.feature.dashboard.R

@Composable
internal fun AssistantComposer(
    workspace: AssistantWorkspace,
    state: AssistantUiState,
    question: String,
    onQuestion: (String) -> Unit,
    onPersonal: ((String?) -> Unit)?,
    onSearchOnly: ((String) -> Unit)?,
    onAsk: (String) -> Unit,
    onStop: () -> Unit,
    onSettings: () -> Unit
) {
    val privateQuestion = remember(question) { question.isNotBlank() && StudentQuestions.routedPrivately(question) }
    val searchOnly = workspace.scope.online && !state.connection.configured && onSearchOnly != null
    val canSend = when {
        state.busy -> true
        question.isBlank() -> false
        privateQuestion -> onPersonal != null
        workspace.turns.size >= AssistantRules.TURNS -> false
        else -> state.connection.configured || workspace.scope.online
    }
    fun submit() {
        if (state.busy) return onStop()
        if (!canSend) return
        when {
            privateQuestion -> onPersonal?.invoke(question)
            searchOnly -> onSearchOnly?.invoke(question)
            else -> onAsk(question)
        }
        onQuestion("")
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (privateQuestion) {
                Text(stringResource(R.string.student_data) + " · " + stringResource(R.string.student_private), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            } else if (!state.connection.configured && workspace.scope.online) {
                if (workspace.turns.isEmpty()) Text(stringResource(R.string.as_search_only), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (!state.connection.configured) {
                TextButton(onSettings, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.as_setup)) }
            } else if (workspace.scope.online && onSearchOnly != null && question.isNotBlank() && !state.busy) {
                TextButton({
                    onSearchOnly(question)
                    onQuestion("")
                }, Modifier.testTag("assistant-excerpts"), enabled = workspace.turns.size < AssistantRules.TURNS, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.as_without_ai))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    question,
                    { onQuestion(it.take(1200)) },
                    Modifier.weight(1f).testTag("assistant-question"),
                    placeholder = { Text(stringResource(R.string.as_question)) },
                    shape = TechnicalShapes.Field,
                    maxLines = 4
                )
                FilledIconButton(
                    onClick = ::submit,
                    modifier = Modifier.size(56.dp).testTag("assistant-send"),
                    enabled = canSend,
                    shape = TechnicalShapes.Control
                ) {
                    Icon(if (state.busy) Icons.Outlined.Stop else Icons.Outlined.ArrowUpward, stringResource(if (state.busy) R.string.as_stop else R.string.as_send))
                }
            }
            Text(stringResource(if (workspace.scope.online && !state.connection.configured) R.string.as_excerpt_caution else R.string.as_composer_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
