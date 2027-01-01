package vn.edu.uit.mobile.dashboard

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.datetime.*
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.domain.*
import vn.edu.uit.mobile.feature.dashboard.R

@Composable
fun AssistantScreen(vm: AssistantViewModel, onBack: () -> Unit, initialUrl: String? = null, initialForum: AssistantForumScope? = null, uma: UmaViewModel? = null, onUmaLogin: () -> Unit = {}, studentChat: StudentChatViewModel? = null, onAccounts: () -> Unit = {}, onOriginal: (String) -> Unit = {}) {
    var showUma by rememberSaveable { mutableStateOf(false) }
    if (showUma && uma != null) {
        UmaScreen(uma, { showUma = false }, onUmaLogin)
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    var showPersonal by rememberSaveable { mutableStateOf(false) }
    var restored by rememberSaveable { mutableStateOf<String?>(null) }
    var seeded by rememberSaveable(initialUrl, initialForum) { mutableStateOf(false) }
    LaunchedEffect(initialUrl, initialForum) {
        if (initialForum != null && !seeded) {
            seeded = true
            vm.createForForum(initialForum)
        } else if (initialUrl != null && !seeded) {
            seeded = true
            vm.createFor(initialUrl)
        }
    }
    LaunchedEffect(state.selected) { if (state.selected != null) restored = state.selected }
    LaunchedEffect(state.library.workspaces.isNotEmpty()) { if (vm.state.value.selected == null && restored != null && state.library.workspaces.any { it.id == restored }) vm.select(restored) }
    DisposableEffect(Unit) { onDispose { vm.stop() } }
    val language = if (androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "vi") "Vietnamese" else "English"
    fun back() {
        if (state.selected != null) {
            restored = null
            vm.select(null)
        } else {
            onBack()
        }
    }
    if (showPersonal && studentChat != null) {
        StudentChatScreen(studentChat, { showPersonal = false }, onAccounts)
        return
    }
    BackHandler { back() }
    AssistantContent(
        state, onBack = ::back, onSelect = vm::select, onCreate = vm::create, onRename = vm::rename,
        onDelete = {
            if (restored == it) restored = null
            vm.delete(it)
        }, onClear = {
            restored = null
            studentChat?.revoke()
            vm.clear()
        },
        onAsk = { vm.ask(it, language) }, onSearchOnly = { vm.ask(it, language, searchOnly = true) }, onStop = vm::stop, onDismiss = vm::dismiss,
        onPersonal = studentChat?.let { local ->
            { prompt ->
                vm.stop()
                showPersonal = true
                if (!prompt.isNullOrBlank()) local.ask(prompt)
            }
        },
        onRefresh = vm::refresh, onEnableSource = vm::enableSource, onConfigure = vm::configure, onDisconnect = vm::disconnect,
        onChecklist = vm::checklist, onOriginal = onOriginal, onRecheckForum = vm::recheckForum, onDeleteTurn = vm::deleteTurn,
        onUma = if (uma == null) {
            null
        } else {
            { showUma = true }
        }
    )
}

@Composable
fun AssistantContent(
    state: AssistantUiState,
    onBack: () -> Unit = {},
    onSelect: (String?) -> Unit = {},
    onCreate: (String, AssistantScope) -> Unit = { _, _ -> },
    onRename: (String, String) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
    onClear: () -> Unit = {},
    onAsk: (String) -> Unit = {},
    onStop: () -> Unit = {},
    onDismiss: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onConfigure: (StudyConnectionMode, String, String, String) -> Unit = { _, _, _, _ -> },
    onDisconnect: () -> Unit = {},
    onChecklist: (String, String, List<AssistantChecklistItem>) -> Unit = { _, _, _ -> },
    onOriginal: (String) -> Unit = {},
    onRecheckForum: (String) -> Unit = {},
    onDeleteTurn: (String) -> Unit = {},
    onUma: (() -> Unit)? = null,
    onPersonal: ((String?) -> Unit)? = null,
    onEnableSource: ((AnnouncementSource) -> Unit)? = null,
    onSearchOnly: ((String) -> Unit)? = null
) {
    val workspace = state.library.workspaces.find { it.id == state.selected }
    var create by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var context by rememberSaveable(workspace?.id) { mutableStateOf(false) }
    var rename by rememberSaveable(workspace?.id) { mutableStateOf(false) }
    var deletion by rememberSaveable { mutableStateOf<String?>(null) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var question by remember(workspace?.id) { mutableStateOf("") }
    var reference by remember { mutableStateOf<Pair<AssistantEvidence, AssistantReference>?>(null) }
    var checklistTurn by remember { mutableStateOf<AssistantTurn?>(null) }
    var deletionTurn by remember { mutableStateOf<String?>(null) }
    val scroll = rememberLazyListState()
    var menu by remember { mutableStateOf(false) }
    val coroutine = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val frozenNow = remember { kotlinx.datetime.Clock.System.now().epochSeconds }
    val latest = workspace?.turns?.lastOrNull()
    val hidden = remember(workspace?.turns) {
        workspace?.turns.orEmpty().filter { StudentQuestions.sensitive(it.question) }.mapTo(mutableSetOf()) { it.id }
    }
    val questionMotion = key(workspace?.id) {
        rememberPaneMotion(latest?.id, vertical = true) { _, id -> if (id != null && latest?.status == AssistantTurnStatus.RUNNING) 1 else 0 }
    }
    val answerMotion = key(workspace?.id, latest?.id) {
        rememberPaneMotion(latest?.status, vertical = true) { from, _ -> if (from == AssistantTurnStatus.RUNNING) 1 else 0 }
    }
    // Follow a newly submitted question, not every token or the end of a long answer.
    LaunchedEffect(workspace?.id, workspace?.turns?.size) {
        if (workspace != null && workspace.turns.isNotEmpty()) scroll.animateScrollToItem(assistantQuestionIndex(workspace, hidden))
    }
    Column(Modifier.fillMaxSize().testTag("assistant-screen")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.as_back)) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.as_title), style = MaterialTheme.typography.titleLarge)
                if (workspace != null) Text(workspace.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            if (workspace != null) {
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.as_chat_options)) }
                    DropdownMenu(menu, { menu = false }, shape = TechnicalShapes.Control) {
                        DropdownMenuItem({ Text(stringResource(R.string.as_rename)) }, {
                            menu = false
                            rename = true
                        }, enabled = !state.busy)
                        DropdownMenuItem({ Text(stringResource(R.string.as_connection)) }, {
                            menu = false
                            settings = true
                        }, enabled = !state.busy)
                        DropdownMenuItem({ Text(stringResource(R.string.as_delete)) }, {
                            menu = false
                            deletion = workspace.id
                        })
                    }
                }
            } else {
                IconButton({ settings = true }, enabled = !state.busy) { Icon(Icons.Outlined.Settings, stringResource(R.string.as_connection)) }
            }
        }
        if (state.problem != null || state.library.storageFailed) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    stringResource(
                        if (state.library.storageFailed) {
                            R.string.as_storage_error
                        } else if (state.problem == AssistantProblem.CONNECTION) {
                            R.string.as_connection_error
                        } else if (state.problem == AssistantProblem.ACCESS) {
                            R.string.as_access_error
                        } else if (state.problem == AssistantProblem.QUOTA) {
                            R.string.as_quota_error
                        } else if (state.problem == AssistantProblem.NETWORK) {
                            R.string.as_network_error
                        } else if (state.problem == AssistantProblem.TIMEOUT) {
                            R.string.as_timeout_error
                        } else if (state.problem == AssistantProblem.REQUEST) {
                            R.string.as_request_error
                        } else if (state.problem == AssistantProblem.STREAM) {
                            R.string.as_stream_error
                        } else if (state.problem == AssistantProblem.VERIFICATION) {
                            R.string.as_verification_error
                        } else if (state.problem == AssistantProblem.GENERATION) {
                            R.string.as_generation_error
                        } else {
                            R.string.as_action_error
                        }
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Row {
                    TextButton(onDismiss) { Text(stringResource(R.string.as_dismiss)) }
                    state.diagnostic?.let { details ->
                        TextButton({ coroutine.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Study Assistant diagnostics", details.report() + "\nconnectionMode=${state.connection.mode}\nmodel=${state.connection.model}"))) } }, Modifier.testTag("assistant-copy-diagnostics")) { Text(stringResource(R.string.as_copy_diagnostics)) }
                    }
                    if (state.library.storageFailed) TextButton({ reset = true }) { Text(stringResource(R.string.as_reset)) }
                }
            }
        }
        if (state.preparingContext) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.as_forum_checking), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
        }
        if (workspace != null) {
            if (state.connection.configured) {
                TextButton({ settings = true }, Modifier.padding(horizontal = 8.dp).testTag("assistant-active-connection"), enabled = !state.busy) {
                    Text(
                        stringResource(
                            when (state.connection.mode) {
                                StudyConnectionMode.CHATGPT -> R.string.as_chatgpt_model
                                StudyConnectionMode.DIRECT -> R.string.as_api_model
                                StudyConnectionMode.GATEWAY -> R.string.as_gateway_model
                            },
                            state.connection.model
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Source, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton({ context = true }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(
                            if (workspace.scope.online) {
                                stringResource(if (workspace.scope.discoverForum) R.string.as_public_forum else R.string.as_public_search)
                            } else if (workspace.scope.forum != null && workspace.scope.sources.isEmpty()) {
                                stringResource(R.string.as_forum_only)
                            } else if (workspace.scope.forum != null) {
                                stringResource(R.string.as_forum_context, workspace.scope.sources.size)
                            } else {
                                stringResource(R.string.as_chat_context, workspace.scope.sources.size)
                            },
                            Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Icon(Icons.Outlined.ExpandMore, stringResource(R.string.as_context), Modifier.size(18.dp))
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("assistant-content"), state = scroll, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (workspace == null) {
                if (onPersonal != null) {
                    item {
                        Surface(
                            onClick = { onPersonal(null) },
                            modifier = Modifier.fillMaxWidth().testTag("assistant-my-uit"),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = TechnicalShapes.Panel
                        ) {
                            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(stringResource(R.string.student_data), style = MaterialTheme.typography.titleMedium)
                                    Text(stringResource(R.string.student_intro), style = MaterialTheme.typography.bodyMedium)
                                }
                                Icon(Icons.Outlined.ChevronRight, null)
                            }
                        }
                    }
                }
                if (onUma != null) {
                    item {
                        Panel(Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.uma_title), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.uma_official), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.uma_entry), style = MaterialTheme.typography.bodyMedium)
                            Button(onUma, Modifier.fillMaxWidth().testTag("assistant-open-uma"), shape = TechnicalShapes.Control) { Text(stringResource(R.string.uma_open)) }
                        }
                    }
                }
                item {
                    Text(stringResource(R.string.student_public_sources), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.as_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Button({ create = true }, Modifier.fillMaxWidth(), enabled = !state.library.storageFailed && state.library.workspaces.size < AssistantRules.WORKSPACES, shape = TechnicalShapes.Control) { Text(stringResource(R.string.as_create)) }
                    ChatGptUsage(state.connection)
                    if (!state.connection.configured) TextButton({ settings = true }) { Text(stringResource(R.string.as_setup)) }
                    Text(stringResource(R.string.as_limits, AssistantRules.WORKSPACES, AssistantRules.TURNS), style = MaterialTheme.typography.bodySmall)
                }
                items(state.library.workspaces, key = { it.id }) { saved ->
                    Panel(Modifier.fillMaxWidth()) {
                        Text(saved.name, style = MaterialTheme.typography.titleMedium)
                        Text((saved.scope.sources.map { it.label } + listOfNotNull("UIT Forum".takeIf { saved.scope.discoverForum || saved.scope.forum != null })).joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.as_turn_count, saved.turns.size), style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton({ onSelect(saved.id) }) { Text(stringResource(R.string.as_open)) }
                            TextButton({ deletion = saved.id }) { Text(stringResource(R.string.as_delete)) }
                        }
                    }
                }
                if (state.library.workspaces.isNotEmpty()) item { TextButton({ reset = true }) { Text(stringResource(R.string.as_reset)) } }
            } else {
                if (workspace.turns.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            StudyLedgerMark(Modifier.size(40.dp))
                            Text(stringResource(R.string.as_chat_welcome), style = MaterialTheme.typography.headlineSmall)
                            Text(stringResource(if (workspace.scope.online) R.string.as_discovery_prompt else R.string.as_empty_chat), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(if (workspace.scope.online) R.string.as_public_online_help else R.string.as_chat_scope_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (workspace.scope.forum != null) {
                                val digest = stringResource(R.string.as_forum_digest_question)
                                OutlinedButton({ question = digest }, enabled = !state.busy, shape = TechnicalShapes.Control) { Text(stringResource(R.string.as_forum_digest)) }
                                ForumScopeText(requireNotNull(workspace.scope.forum))
                            } else {
                                TextButton(onRefresh) { Text(stringResource(R.string.as_refresh_sources)) }
                            }
                        }
                    }
                }
                assistantTurns(
                    workspace = workspace,
                    state = state,
                    hidden = hidden,
                    questionMotion = questionMotion,
                    answerMotion = answerMotion,
                    now = frozenNow,
                    onReference = { reference = it },
                    onCoverage = { context = true },
                    onCopy = { text ->
                        coroutine.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Study Assistant", text))) }
                    },
                    onChecklist = { checklistTurn = it },
                    onCheck = { turn, items -> onChecklist(workspace.id, turn.id, items) },
                    onRecheck = onRecheckForum,
                    onReuse = { question = it },
                    onDelete = { deletionTurn = it },
                    onSearchOnly = onSearchOnly
                )
            }
        }
        if (workspace != null) {
            val latestVisible by remember { derivedStateOf { scroll.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 } }
            if (workspace.turns.isNotEmpty() && latestVisible < scroll.layoutInfo.totalItemsCount - 1) {
                TextButton({ coroutine.launch { scroll.animateScrollToItem(scroll.layoutInfo.totalItemsCount - 1) } }, Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Outlined.ArrowDownward, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.as_latest))
                }
            }
            AssistantComposer(
                workspace = workspace,
                state = state,
                question = question,
                onQuestion = { question = it },
                onPersonal = onPersonal,
                onSearchOnly = onSearchOnly,
                onAsk = onAsk,
                onStop = onStop,
                onSettings = { settings = true }
            )
        }
    }

    if (deletionTurn != null) {
        AlertDialog(onDismissRequest = { deletionTurn = null }, shape = TechnicalShapes.Dialog, title = { Text(stringResource(R.string.as_delete_answer)) }, text = { Text(stringResource(R.string.as_delete_answer_help)) }, confirmButton = {
            TextButton({
                deletionTurn?.let(onDeleteTurn)
                deletionTurn = null
            }) { Text(stringResource(R.string.as_delete_answer)) }
        }, dismissButton = { TextButton({ deletionTurn = null }) { Text(stringResource(R.string.as_cancel)) } })
    }
    if (create) {
        WorkspaceDialog(state.notices, state.connection.configured, onEnableSource, { create = false }, onCreate = { name, scope ->
            create = false
            onCreate(name, scope)
        })
    }
    if (settings) {
        AssistantConnectionDialog(state.connection, { settings = false }, { mode, endpoint, secret, model ->
            settings = false
            onConfigure(mode, endpoint, secret, model)
        }, {
            settings = false
            onDisconnect()
        })
    }
    if (rename && workspace != null) {
        var name by remember(workspace.id) { mutableStateOf(workspace.name) }
        AssistantDialog({ rename = false }) {
            Text(stringResource(R.string.as_rename), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.as_name)) }, shape = TechnicalShapes.Field)
            DialogActions({ rename = false }, {
                onRename(workspace.id, name)
                rename = false
            }, name.isNotBlank())
        }
    }
    if (context && workspace != null) {
        AssistantDialog({ context = false }) {
            Text(stringResource(R.string.as_context), style = MaterialTheme.typography.titleLarge)
            if (onPersonal != null) {
                OutlinedButton({
                    context = false
                    onPersonal(null)
                }, shape = TechnicalShapes.Control) { Text(stringResource(R.string.student_data)) }
            }
            Text(stringResource(if (workspace.scope.online) R.string.as_public_online_help else R.string.as_public_only))
            Text(stringResource(if (workspace.scope.online && !state.connection.configured) R.string.as_search_privacy else R.string.as_send_disclosure))
            if (workspace.scope.online && AnnouncementSource.CTSV in workspace.scope.sources) Text(stringResource(R.string.as_ctsv_search), style = MaterialTheme.typography.bodySmall)
            workspace.scope.forum?.let { ForumScopeText(it) }
            workspace.scope.sources.forEach { source ->
                val value = state.notices.sources.getValue(source)
                Text(source.label, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.as_source_state, asTime(value.checkedAt), if (value.enabled && !value.failed) stringResource(R.string.as_source_available) else stringResource(R.string.as_source_unavailable)), style = MaterialTheme.typography.bodySmall)
            }
            val items = state.notices.items.filter { it.source in workspace.scope.sources && (workspace.scope.urls.isEmpty() || it.url in workspace.scope.urls) }
            if (workspace.scope.sources.isNotEmpty()) Text(stringResource(R.string.as_cache_count, items.size), style = MaterialTheme.typography.bodyMedium)
            items.sortedByDescending { it.publishedDate }.take(12).forEach { item -> Text(item.title, style = MaterialTheme.typography.bodySmall) }
            if (workspace.scope.discoverForum) Text(stringResource(R.string.as_discovery_forum_help))
            if (!workspace.scope.online) Text(stringResource(R.string.as_coverage_help))
            if (workspace.scope.sources.isNotEmpty()) TextButton(onRefresh, enabled = !state.busy) { Text(stringResource(R.string.as_refresh_sources)) }
            TextButton({ context = false }) { Text(stringResource(R.string.as_close)) }
        }
    }
    reference?.let { (source, ref) ->
        AssistantDialog({ reference = null }) {
            Text(source.title, style = MaterialTheme.typography.titleLarge)
            Text("${source.sourceLabel} · ${asSourceTime(source.publishedDate)}", color = MaterialTheme.colorScheme.primary)
            source.forum?.let { post ->
                Text(stringResource(R.string.as_forum_post_revision, post.postId, post.revision, asSourceTime(post.updated.ifBlank { post.created })), style = MaterialTheme.typography.bodySmall)
                post.replyTo?.let { Text(stringResource(R.string.as_forum_reply_to, it), style = MaterialTheme.typography.bodySmall) }
                if (post.staff == true) Text(stringResource(R.string.as_forum_staff), style = MaterialTheme.typography.labelMedium)
                if (post.accepted == true) Text(stringResource(R.string.as_forum_accepted), style = MaterialTheme.typography.labelMedium)
            }
            Text(stringResource(R.string.as_evidence_version, source.version.take(12), asTime(source.fetchedAt), ref.paragraph + 1), style = MaterialTheme.typography.bodySmall)
            Text(ref.quote, style = MaterialTheme.typography.titleMedium)
            source.paragraphs.getOrNull(ref.paragraph)?.takeIf { it != ref.quote }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            Text(stringResource(R.string.as_quote_limits), style = MaterialTheme.typography.bodySmall)
            TextButton({
                reference = null
                onOriginal(source.url)
            }) { Text(stringResource(R.string.as_original)) }
            TextButton({ reference = null }) { Text(stringResource(R.string.as_close)) }
        }
    }
    checklistTurn?.let { turn ->
        var text by remember(turn.id) { mutableStateOf(if (turn.checklist.isNotEmpty()) turn.checklist.joinToString("\n") { it.text } else turn.facts.filter { it.kind != AssistantFactKind.UNKNOWN }.joinToString("\n") { it.text.take(1200) }) }
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        AssistantDialog({ checklistTurn = null }) {
            Text(stringResource(R.string.as_checklist_edit), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.as_checklist_help))
            OutlinedTextField(text, { text = it.take(24000) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.as_checklist_lines)) }, shape = TechnicalShapes.Field, minLines = 3, maxLines = 10)
            DialogActions({ checklistTurn = null }, {
                workspace?.let { w ->
                    onChecklist(
                        w.id,
                        turn.id,
                        lines.mapIndexed { index, line ->
                            val old = turn.checklist.getOrNull(index)
                            AssistantChecklistItem(old?.id ?: "task-$index", line, old?.checked == true && old.text == line)
                        }
                    )
                }
                checklistTurn = null
            }, lines.size <= 20 && lines.all { it.length <= 1200 })
        }
    }
    if (deletion != null || reset) {
        AlertDialog(onDismissRequest = {
            deletion = null
            reset = false
        }, shape = TechnicalShapes.Dialog, title = { Text(stringResource(if (reset) R.string.as_reset else R.string.as_delete)) }, text = { Text(stringResource(R.string.as_delete_help)) }, confirmButton = {
            TextButton({
                if (reset) onClear() else deletion?.let(onDelete)
                deletion = null
                reset = false
            }) { Text(stringResource(R.string.as_delete)) }
        }, dismissButton = {
            TextButton({
                deletion = null
                reset = false
            }) { Text(stringResource(R.string.as_cancel)) }
        })
    }
}
