package vn.edu.uit.mobile.authui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import vn.edu.uit.mobile.designsystem.TechnicalShapes
import vn.edu.uit.mobile.feature.auth.R

@Composable internal fun PrivacyPolicyEntry() {
    var visible by rememberSaveable { mutableStateOf(false) }
    TextButton(
        onClick = { visible = true },
        modifier = Modifier.testTag("privacy-entry"),
        shape = TechnicalShapes.Control,
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        Icon(Icons.Outlined.PrivacyTip, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.privacy_entry))
    }
    if (visible) PrivacyPolicyDialog { visible = false }
}

/** The bundled text needs neither a session nor a network request. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacyPolicyDialog(dismiss: () -> Unit) {
    val context = LocalContext.current
    val title = stringResource(R.string.privacy_title)
    val headings = stringArrayResource(R.array.privacy_headings)
    val paragraphs = stringArrayResource(R.array.privacy_paragraphs)
    val controls = headings.indexOf(stringResource(R.string.privacy_section_controls))
    val email = stringResource(R.string.privacy_email)
    val website = stringResource(R.string.privacy_web_url)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var error by remember { mutableIntStateOf(0) }

    fun open(intent: Intent, failure: Int) {
        error = 0
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            error = failure
        } catch (_: SecurityException) {
            error = failure
        }
    }

    Dialog(dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(12.dp).widthIn(max = 576.dp).fillMaxWidth().fillMaxHeight(.94f).semantics { paneTitle = title },
            shape = TechnicalShapes.Dialog,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.privacy_version), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(dismiss) { Icon(Icons.Outlined.Close, stringResource(R.string.privacy_close)) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(
                    state = list,
                    modifier = Modifier.weight(1f).testTag("privacy-content"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.privacy_summary), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.privacy_overview), style = MaterialTheme.typography.bodyMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (controls >= 0) {
                                    OutlinedButton({ scope.launch { list.scrollToItem(controls + 1) } }, shape = TechnicalShapes.Control) {
                                        Text(stringResource(R.string.privacy_actions))
                                    }
                                }
                                TextButton({ scope.launch { list.scrollToItem(headings.size + 1) } }, shape = TechnicalShapes.Control) {
                                    Text(stringResource(R.string.privacy_contact_short))
                                }
                            }
                        }
                    }
                    itemsIndexed(headings) { index, heading ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(heading, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            SelectionContainer { Text(paragraphs[index], style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(stringResource(R.string.privacy_contact), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.privacy_contact_notice), style = MaterialTheme.typography.bodyMedium)
                            SelectionContainer { Text(email, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                            Text(stringResource(R.string.privacy_correspondence), style = MaterialTheme.typography.bodyMedium)
                            if (error != 0) {
                                Text(stringResource(error), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton({
                                    open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")), R.string.privacy_contact_failure)
                                }, shape = TechnicalShapes.Control) { Text(stringResource(R.string.privacy_contact_action)) }
                                TextButton({
                                    open(Intent(Intent.ACTION_VIEW, Uri.parse(website)), R.string.privacy_web_failure)
                                }, shape = TechnicalShapes.Control) { Text(stringResource(R.string.privacy_web_action)) }
                            }
                            TextButton({ scope.launch { list.scrollToItem(0) } }, shape = TechnicalShapes.Control) {
                                Icon(Icons.Outlined.KeyboardArrowUp, null)
                                Text(stringResource(R.string.privacy_top))
                            }
                        }
                    }
                }
            }
        }
    }
}
