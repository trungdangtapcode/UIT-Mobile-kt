package vn.edu.uit.mobile.dashboard

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.datetime.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.feature.dashboard.R

@Composable
internal fun WorkspaceDialog(inbox: AnnouncementInbox, configured: Boolean, onEnableSource: ((AnnouncementSource) -> Unit)?, onDismiss: () -> Unit, onCreate: (String, AssistantScope) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var includeForum by rememberSaveable { mutableStateOf(false) }
    var online by rememberSaveable { mutableStateOf(false) }
    var discoverForum by rememberSaveable { mutableStateOf(false) }
    var forumUrl by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableStateOf("1") }
    var count by rememberSaveable { mutableStateOf("20") }
    val target = ForumUrls.target(forumUrl)
    val forumScope = if (includeForum && target != null) AssistantForumScope(target.topicId, start.toIntOrNull() ?: 0, count.toIntOrNull() ?: 0).takeIf { runCatching { AssistantRules.forum(it) }.isSuccess } else null
    var sources by rememberSaveable { mutableStateOf(inbox.sources.filterValues { it.enabled }.keys.sortedBy { if (it == AnnouncementSource.PORTAL) 0 else it.ordinal + 1 }.take(1).map { it.name }) }
    AssistantDialog(onDismiss) {
        Text(stringResource(R.string.as_create), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.as_name)) }, shape = TechnicalShapes.Field, singleLine = true)
        Text(stringResource(R.string.as_scope))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(online, { online = it }, Modifier.testTag("assistant-online"), enabled = !includeForum)
            Text(stringResource(R.string.as_public_search))
        }
        if (online) {
            Text(stringResource(R.string.as_public_online_help), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(discoverForum, { discoverForum = it }, Modifier.testTag("assistant-discover-forum"))
                Text(stringResource(R.string.as_discovery_forum))
            }
            if (discoverForum) Text(stringResource(R.string.as_discovery_forum_help), style = MaterialTheme.typography.bodySmall)
        }
        AnnouncementSource.entries.forEach { source ->
            val enabled = inbox.sources.getValue(source).enabled
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(source.name in sources, { checked -> sources = if (checked) sources + source.name else sources - source.name }, Modifier.testTag("assistant-source-${source.name}"), enabled = enabled)
                Column(Modifier.weight(1f)) {
                    Text(source.label)
                    if (!enabled) {
                        if (online && onEnableSource != null) {
                            TextButton({ onEnableSource(source) }, Modifier.testTag("assistant-enable-${source.name}")) {
                                Text(stringResource(R.string.as_enable_public, source.label))
                            }
                        } else {
                            Text(stringResource(R.string.as_enable_source_first), style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (online && source == AnnouncementSource.CTSV) {
                        Text(stringResource(if (source.name in sources) R.string.as_ctsv_search else R.string.as_link_enabled), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(includeForum, {
                includeForum = it
                if (it) {
                    online = false
                    discoverForum = false
                }
            }, Modifier.testTag("assistant-include-forum"))
            Text(stringResource(R.string.as_forum_include))
        }
        if (includeForum) {
            OutlinedTextField(forumUrl, {
                forumUrl = it.take(2048)
                ForumUrls.target(it)?.let { target -> start = target.postNumber.toString() }
            }, Modifier.fillMaxWidth().testTag("assistant-forum-url"), label = { Text(stringResource(R.string.as_forum_url)) }, shape = TechnicalShapes.Field)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(start, { start = it.filter(Char::isDigit).take(7) }, Modifier.weight(1f), label = { Text(stringResource(R.string.as_forum_start)) }, shape = TechnicalShapes.Field)
                OutlinedTextField(count, { count = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), label = { Text(stringResource(R.string.as_forum_count)) }, shape = TechnicalShapes.Field)
            }
            Text(stringResource(R.string.as_forum_boundary, AssistantRules.FORUM_POSTS), style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(if (online && !configured) R.string.as_search_privacy else R.string.as_send_disclosure), style = MaterialTheme.typography.bodySmall)
        DialogActions(onDismiss, { onCreate(name, AssistantScope(sources.map(AnnouncementSource::valueOf).toSet(), forum = forumScope, online = online, discoverForum = online && discoverForum)) }, name.isNotBlank() && (sources.isNotEmpty() || forumScope != null || online && discoverForum) && (!includeForum || forumScope != null) && sources.all { inbox.sources.getValue(AnnouncementSource.valueOf(it)).enabled })
    }
}

@Composable
internal fun AssistantConnectionDialog(connection: StudyConnection, dismiss: () -> Unit, save: (StudyConnectionMode, String, String, String) -> Unit, disconnect: () -> Unit) {
    var mode by remember { mutableStateOf(if (connection.configured) connection.mode else StudyConnectionMode.CHATGPT) }
    var endpoint by remember { mutableStateOf(if (connection.mode == StudyConnectionMode.GATEWAY) connection.endpoint else "") }
    var model by remember { mutableStateOf(connection.model) }
    // Credential stays only in dialog memory and is never saveable state.
    var secret by remember { mutableStateOf("") }
    val valid = if (mode == StudyConnectionMode.DIRECT) secret.length in 24..1024 && model.trim().matches(Regex("[A-Za-z0-9._-]{1,100}")) else secret.length in 32..512 && !secret.startsWith("sk-") && runCatching { StudyAiRules.endpoint(endpoint) }.isSuccess
    AssistantDialog(dismiss) {
        Text(stringResource(R.string.as_connection), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.as_connection_help))
        listOf(StudyConnectionMode.CHATGPT, StudyConnectionMode.DIRECT, StudyConnectionMode.GATEWAY).forEach { option ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(mode == option, {
                    mode = option
                    secret = ""
                })
                Text(if (option == StudyConnectionMode.CHATGPT) chatGptLabel() else stringResource(if (option == StudyConnectionMode.DIRECT) R.string.as_direct else R.string.as_gateway))
            }
        }
        if (mode == StudyConnectionMode.CHATGPT) {
            ChatGptConnectionPanel({ save(StudyConnectionMode.CHATGPT, "", "", it) })
            TextButton(dismiss) { Text(stringResource(R.string.as_cancel)) }
        } else {
            if (mode == StudyConnectionMode.DIRECT) {
                OutlinedTextField(model, { model = it.take(100) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.as_model)) }, shape = TechnicalShapes.Field, singleLine = true)
            } else {
                OutlinedTextField(endpoint, { endpoint = it.take(2048) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.as_endpoint)) }, shape = TechnicalShapes.Field, singleLine = true)
            }
            OutlinedTextField(secret, { secret = it.take(1024) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.as_secret)) }, visualTransformation = PasswordVisualTransformation(), shape = TechnicalShapes.Field, singleLine = true)
            if (connection.configured) TextButton(disconnect) { Text(stringResource(R.string.as_disconnect)) }
            DialogActions(dismiss, {
                save(mode, endpoint.trim(), secret, model.trim())
                secret = ""
            }, valid)
        }
    }
}

@Composable
internal fun AssistantDialog(dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(16.dp).widthIn(max = 480.dp).fillMaxWidth().heightIn(max = 680.dp), shape = TechnicalShapes.Dialog) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
internal fun DialogActions(cancel: () -> Unit, save: () -> Unit, enabled: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(cancel) { Text(stringResource(R.string.as_cancel)) }
        TextButton(save, enabled = enabled) { Text(stringResource(R.string.as_save)) }
    }
}
