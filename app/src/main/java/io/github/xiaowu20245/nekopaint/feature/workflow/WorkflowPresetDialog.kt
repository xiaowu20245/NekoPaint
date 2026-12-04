package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.PresetValueEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowPreset
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoTheme

private const val PRESET_SEARCH_THRESHOLD = 5

private data class PendingPresetSwitch(
    val presetId: String?,
    val targetName: String,
)

@Composable
internal fun WorkflowPresetDialog(
    presets: List<WorkflowPreset>,
    activePresetId: String?,
    dirty: Boolean,
    onSelectPreset: (String?) -> Unit,
    onSaveNewPreset: (String) -> Unit,
    onUpdateActivePreset: () -> Unit,
    onSaveAndSelectPreset: (String?) -> Unit = {},
    onRenamePreset: (String, String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<WorkflowPreset?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<WorkflowPreset?>(null) }
    var pendingSwitch by remember { mutableStateOf<PendingPresetSwitch?>(null) }
    val showSearch = presets.size >= PRESET_SEARCH_THRESHOLD
    val term = query.trim()
    val filteredPresets = remember(presets, term) {
        if (term.isEmpty()) {
            presets
        } else {
            presets.filter { it.name.contains(term, ignoreCase = true) }
        }
    }
    val defaultName = stringResource(R.string.workflow_preset_default)
    val showDefault = term.isEmpty() || defaultName.contains(term, ignoreCase = true)

    fun requestSwitch(targetId: String?, targetName: String) {
        if (dirty && targetId != activePresetId) {
            pendingSwitch = PendingPresetSwitch(targetId, targetName)
        } else {
            onSelectPreset(targetId)
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(NekoRadius.xl),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PresetDialogHeader(
                    totalCount = presets.size + 1,
                    dirty = dirty,
                )

                if (showSearch) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(NekoRadius.md),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        placeholder = {
                            Text(stringResource(R.string.workflow_preset_search_hint))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(
                                            R.string.workflow_lora_clear_search,
                                        ),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showDefault) {
                        item(key = "preset-default") {
                            PresetOptionCard(
                                title = defaultName,
                                subtitle = stringResource(R.string.workflow_preset_default_desc),
                                selected = activePresetId == null,
                                onClick = { requestSwitch(null, defaultName) },
                            )
                        }
                    }
                    items(filteredPresets, key = { it.id }) { preset ->
                        PresetOptionCard(
                            title = preset.name,
                            subtitle = stringResource(
                                R.string.workflow_preset_entries_count,
                                preset.entries.size,
                            ),
                            selected = activePresetId == preset.id,
                            onClick = { requestSwitch(preset.id, preset.name) },
                            onRename = {
                                renameTarget = preset
                                renameText = preset.name
                            },
                            onDelete = { deleteTarget = preset },
                        )
                    }
                    if (!showDefault && filteredPresets.isEmpty()) {
                        item(key = "preset-empty") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(NekoRadius.md),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            ) {
                                Text(
                                    text = stringResource(R.string.workflow_preset_search_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                )

                if (dirty && activePresetId != null) {
                    val activeName = presets.firstOrNull { it.id == activePresetId }?.name
                    if (activeName != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(NekoRadius.md),
                            color = NekoTheme.colors.warningContainer.copy(alpha = 0.7f),
                            contentColor = NekoTheme.colors.onWarningContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.workflow_preset_update_hint,
                                        activeName,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        onUpdateActivePreset()
                                        onDismiss()
                                    },
                                ) {
                                    Text(stringResource(R.string.workflow_preset_update_current))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FilledTonalButton(
                        onClick = {
                            newPresetName = ""
                            showAddDialog = true
                        },
                        shape = NekoShape.pill,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = stringResource(R.string.workflow_preset_add),
                            maxLines = 1,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(stringResource(R.string.workflow_preset_save_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.workflow_preset_save_dialog_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = workflowFieldShape(),
                        colors = workflowFieldColors(),
                        label = { Text(stringResource(R.string.workflow_preset_name_hint)) },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveNewPreset(newPresetName)
                        showAddDialog = false
                        onDismiss()
                    },
                    enabled = newPresetName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.workflow_preset_save_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.workflow_preset_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = workflowFieldShape(),
                    colors = workflowFieldColors(),
                    label = { Text(stringResource(R.string.workflow_preset_name_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenamePreset(target.id, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.isNotBlank(),
                ) {
                    Text(stringResource(R.string.workflow_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.workflow_preset_delete_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.workflow_preset_delete_confirm_message,
                        target.name,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePreset(target.id)
                        deleteTarget = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.workflow_preset_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingSwitch?.let { target ->
        val activeName = activePresetId?.let { id ->
            presets.firstOrNull { it.id == id }?.name
        }
        AlertDialog(
            onDismissRequest = { pendingSwitch = null },
            title = { Text(stringResource(R.string.workflow_preset_switch_unsaved_title)) },
            text = {
                Text(
                    if (activeName != null) {
                        stringResource(
                            R.string.workflow_preset_switch_unsaved_message_named,
                            activeName,
                            target.targetName,
                        )
                    } else {
                        stringResource(
                            R.string.workflow_preset_switch_unsaved_message_default,
                            target.targetName,
                        )
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetId = target.presetId
                        pendingSwitch = null
                        onSaveAndSelectPreset(targetId)
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.workflow_preset_switch_save_and_go))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { pendingSwitch = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            val targetId = target.presetId
                            pendingSwitch = null
                            onSelectPreset(targetId)
                            onDismiss()
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.workflow_preset_switch_discard_and_go),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun PresetDialogHeader(
    totalCount: Int,
    dirty: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = NekoIcons.Bookmark,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.workflow_preset_title),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Surface(
            shape = NekoShape.pill,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(
                text = stringResource(R.string.workflow_lora_options_count, totalCount),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (dirty) {
            Surface(
                shape = RoundedCornerShape(NekoRadius.xs),
                color = NekoTheme.colors.warningContainer,
                contentColor = NekoTheme.colors.onWarningContainer,
            ) {
                Text(
                    text = stringResource(R.string.workflow_preset_modified),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PresetOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NekoRadius.md))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(NekoRadius.md),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (selected) {
                        Surface(
                            shape = NekoShape.pill,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = stringResource(R.string.workflow_preset_active_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (onRename != null) {
                IconButton(onClick = onRename) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.workflow_rename),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.workflow_preset_delete),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WorkflowPresetDialogPreview() {
    NekoPaintTheme(darkTheme = false, dynamicColor = false) {
        WorkflowPresetDialog(
            presets = listOf(
                WorkflowPreset(
                    id = "p1",
                    name = "Park",
                    entries = listOf(PresetValueEntry("3:steps", value = "24")),
                ),
                WorkflowPreset(
                    id = "p2",
                    name = "夜色人像",
                    entries = listOf(
                        PresetValueEntry("3:steps", value = "30"),
                        PresetValueEntry("3:cfg", value = "7"),
                    ),
                ),
            ),
            activePresetId = "p1",
            dirty = true,
            onSelectPreset = {},
            onSaveNewPreset = {},
            onUpdateActivePreset = {},
            onRenamePreset = { _, _ -> },
            onDeletePreset = {},
            onDismiss = {},
        )
    }
}
