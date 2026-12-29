package vn.edu.uit.mobile.schedule

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import vn.edu.uit.mobile.designsystem.Panel
import vn.edu.uit.mobile.designsystem.TechnicalShapes
import vn.edu.uit.mobile.designsystem.clockText
import vn.edu.uit.mobile.designsystem.dateText
import vn.edu.uit.mobile.domain.PersonalTimeBlock
import vn.edu.uit.mobile.feature.schedule.R

@Composable
internal fun PersonalBlockRow(
    block: PersonalTimeBlock,
    enabled: Boolean,
    onEdit: (PersonalBlockDraft) -> Unit,
    onRemove: () -> Unit
) {
    val day = dateText(block.start)
    val start = clockText(block.start)
    val end = clockText(block.end)
    Panel(Modifier.fillMaxWidth()) {
        Text(block.title, style = MaterialTheme.typography.titleMedium)
        Text("$day · $start–$end", style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = { onEdit(PersonalBlockDraft(day, block.title, start, end, block.id)) },
                enabled = enabled,
                shape = TechnicalShapes.Control
            ) { Text(stringResource(R.string.ft_edit_block)) }
            TextButton(onClick = onRemove, enabled = enabled, shape = TechnicalShapes.Control) {
                Text(stringResource(R.string.ft_remove_block))
            }
        }
    }
}

@Composable
internal fun PersonalBlockDialog(
    initial: PersonalBlockDraft,
    onClose: () -> Unit,
    onSubmit: (PersonalBlockDraft) -> PlannerMessage?
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var error by remember(initial) { mutableStateOf<PlannerMessage?>(null) }
    val editing = initial.id != null
    fun update(value: PersonalBlockDraft) {
        draft = value
        error = null
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.imePadding().padding(16.dp).widthIn(max = 480.dp).fillMaxWidth().heightIn(max = 620.dp),
            shape = TechnicalShapes.Dialog
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(if (editing) R.string.ft_edit_title else R.string.ft_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(stringResource(R.string.ft_dialog_draft), style = MaterialTheme.typography.bodySmall)
                    BlockField(draft.title, R.string.ft_block_title, KeyboardType.Text) {
                        update(draft.copy(title = it.take(PersonalTimeBlock.MAX_TITLE_LENGTH)))
                    }
                    BlockField(draft.date, R.string.ft_block_date) { update(draft.copy(date = it.take(10))) }
                    BlockField(draft.start, R.string.ft_block_start) { update(draft.copy(start = it.take(5))) }
                    BlockField(draft.end, R.string.ft_block_end) { update(draft.copy(end = it.take(5))) }
                }
                error?.let { Text(stringResource(it.label), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose, shape = TechnicalShapes.Control) { Text(stringResource(R.string.ft_cancel)) }
                    Button(
                        onClick = {
                            error = onSubmit(draft)
                            if (error == null) onClose()
                        },
                        enabled = draft.title.isNotBlank(),
                        shape = TechnicalShapes.Control
                    ) {
                        Text(stringResource(if (editing) R.string.ft_apply_edit else R.string.ft_add_draft))
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockField(value: String, label: Int, keyboard: KeyboardType = KeyboardType.Ascii, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = TechnicalShapes.Field
    )
}
