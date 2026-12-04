package io.github.xiaowu20245.nekopaint.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.component.nekoVerticalScrollbar
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape
import io.github.xiaowu20245.nekopaint.core.workflow.CustomPromptTag
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import io.github.xiaowu20245.nekopaint.feature.workflow.PromptTagGroupCard
import io.github.xiaowu20245.nekopaint.feature.workflow.PromptTagGroupEditorDialog

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PromptLexiconScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: PromptLexiconViewModel = viewModel(
        factory = PromptLexiconViewModel.factory(app.container),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showCustomTagDialog by remember { mutableStateOf(false) }
    var editingCustomTag by remember { mutableStateOf<CustomPromptTag?>(null) }
    var deletingCustomTag by remember { mutableStateOf<CustomPromptTag?>(null) }
    var showGroupEditor by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<PromptTagGroup?>(null) }
    var deletingGroup by remember { mutableStateOf<PromptTagGroup?>(null) }
    val exportFileName = stringResource(R.string.prompt_lexicon_export_file)

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        uri?.let(viewModel::import)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let(viewModel::exportTagGroups)
    }

    val noticeText = when (val notice = state.notice) {
        is PromptLexiconNotice.Imported -> stringResource(
            R.string.prompt_lexicon_import_success,
            notice.fileName,
            notice.count,
        )
        PromptLexiconNotice.Cleared -> stringResource(R.string.prompt_lexicon_cleared)
        is PromptLexiconNotice.Exported -> stringResource(
            R.string.prompt_lexicon_export_success,
            notice.count,
        )
        is PromptLexiconNotice.CustomTagAdded -> stringResource(
            R.string.prompt_lexicon_custom_added,
            notice.tag,
        )
        is PromptLexiconNotice.CustomTagUpdated -> stringResource(
            R.string.prompt_lexicon_custom_updated,
            notice.tag,
        )
        is PromptLexiconNotice.CustomTagRemoved -> stringResource(
            R.string.prompt_lexicon_custom_removed,
            notice.tag,
        )
        is PromptLexiconNotice.TagGroupSaved -> stringResource(
            R.string.prompt_lexicon_group_saved,
            notice.name,
        )
        is PromptLexiconNotice.TagGroupDeleted -> stringResource(
            R.string.prompt_lexicon_group_deleted,
            notice.name,
        )
        is PromptLexiconNotice.Failed -> notice.message
        null -> null
    }

    LaunchedEffect(state.notice) {
        noticeText?.let { text ->
            snackbarHostState.showSnackbar(text)
            viewModel.consumeNotice()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nekoVerticalScrollbar(
                    state = listState,
                    topPadding = 12.dp,
                    bottomPadding = 16.dp,
                ),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.prompt_lexicon_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            item {
                LexiconStatsCard(
                    builtIn = state.builtInCount,
                    external = state.externalCount,
                    custom = state.customCount,
                    groups = state.tagGroups.size,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            item {
                SettingsSection(title = stringResource(R.string.prompt_lexicon_custom_title)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.prompt_lexicon_custom_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.customTags.isEmpty()) {
                            Text(
                                text = stringResource(R.string.prompt_lexicon_custom_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.customTags.forEach { entry ->
                                    val baseMatch = remember(entry.tag, state.externalCount) {
                                        PromptTagCatalog.findBaseSuggestion(entry.tag)
                                    }
                                    CustomTagChip(
                                        entry = entry,
                                        baseMatch = baseMatch,
                                        removing = state.removingCustomTag
                                            ?.equals(entry.tag, ignoreCase = true) == true,
                                        onEdit = {
                                            editingCustomTag = entry
                                            showCustomTagDialog = true
                                        },
                                        onDeleteRequest = { deletingCustomTag = entry },
                                    )
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                editingCustomTag = null
                                showCustomTagDialog = true
                            },
                            enabled = !state.savingCustom,
                            shape = NekoShape.pill,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.prompt_lexicon_custom_add),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.prompt_lexicon_groups_title)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.prompt_lexicon_groups_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.tagGroups.isEmpty()) {
                            Text(
                                text = stringResource(R.string.prompt_lexicon_groups_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.tagGroups.forEach { group ->
                                    PromptTagGroupCard(
                                        group = group,
                                        onInsert = null,
                                        onEdit = {
                                            editingGroup = group
                                            showGroupEditor = true
                                        },
                                        onDeleteRequest = { deletingGroup = group },
                                    )
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                editingGroup = null
                                showGroupEditor = true
                            },
                            shape = NekoShape.pill,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.prompt_lexicon_groups_add),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.prompt_lexicon_import_title)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.prompt_lexicon_import_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { importLauncher.launch("*/*") },
                            enabled = !state.importing && !state.clearing,
                            shape = NekoShape.pill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            if (state.importing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(stringResource(R.string.prompt_lexicon_import))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { exportLauncher.launch(exportFileName) },
                                enabled = !state.exporting && !state.importing,
                                shape = NekoShape.pill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                if (state.exporting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.prompt_lexicon_export_groups),
                                        maxLines = 1,
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { showClearConfirm = true },
                                enabled = !state.clearing && !state.importing &&
                                    state.externalCount > 0,
                                shape = NekoShape.pill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                if (state.clearing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.prompt_lexicon_clear_external),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }

    if (showClearConfirm) {
        NekoConfirmDialog(
            title = stringResource(R.string.prompt_lexicon_clear_confirm_title),
            message = stringResource(R.string.prompt_lexicon_clear_confirm_msg),
            confirmLabel = stringResource(R.string.prompt_lexicon_clear_external),
            onConfirm = {
                showClearConfirm = false
                viewModel.clearExternal()
            },
            onDismiss = { showClearConfirm = false },
        )
    }

    if (showGroupEditor) {
        PromptTagGroupEditorDialog(
            groups = state.tagGroups,
            editingGroup = editingGroup,
            onSave = viewModel::saveTagGroup,
            onDismiss = {
                showGroupEditor = false
                editingGroup = null
            },
        )
    }

    deletingGroup?.let { target ->
        NekoConfirmDialog(
            title = stringResource(R.string.prompt_editor_group_delete_title),
            message = stringResource(R.string.prompt_editor_group_delete_message, target.name),
            confirmLabel = stringResource(R.string.prompt_editor_group_delete),
            onConfirm = {
                viewModel.deleteTagGroup(target)
                deletingGroup = null
            },
            onDismiss = { deletingGroup = null },
        )
    }

    if (showCustomTagDialog) {
        CustomTagEditorDialog(
            existingCustomTags = state.customTags,
            editingTag = editingCustomTag,
            saving = state.savingCustom,
            onSave = { originalTag, tag, zh, aliasesRaw ->
                if (originalTag == null) {
                    viewModel.addCustomTag(tag, zh, aliasesRaw)
                } else {
                    viewModel.updateCustomTag(originalTag, tag, zh, aliasesRaw)
                }
                showCustomTagDialog = false
                editingCustomTag = null
            },
            onDismiss = {
                showCustomTagDialog = false
                editingCustomTag = null
            },
        )
    }

    deletingCustomTag?.let { target ->
        NekoConfirmDialog(
            title = stringResource(R.string.prompt_lexicon_custom_delete_title),
            message = stringResource(R.string.prompt_lexicon_custom_delete_msg, target.tag),
            confirmLabel = stringResource(R.string.prompt_lexicon_custom_delete_confirm),
            onConfirm = {
                viewModel.removeCustomTag(target.tag)
                deletingCustomTag = null
            },
            onDismiss = { deletingCustomTag = null },
        )
    }
}

@Composable
private fun LexiconStatsCard(
    builtIn: Int,
    external: Int,
    custom: Int,
    groups: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = NekoShape.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LexiconStat(
                count = builtIn,
                label = stringResource(R.string.prompt_lexicon_stats_builtin),
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            LexiconStat(
                count = external,
                label = stringResource(R.string.prompt_lexicon_stats_external),
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            LexiconStat(
                count = custom,
                label = stringResource(R.string.prompt_lexicon_stats_custom),
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            LexiconStat(
                count = groups,
                label = stringResource(R.string.prompt_lexicon_stats_groups),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LexiconStat(
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(44.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}
