package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.feature.common.asString
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.data.repository.DuplicateImportPolicy
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCompatibility
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowInputSlot
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCapability
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowPreset
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowSlotKind
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoEmptyState
import io.github.xiaowu20245.nekopaint.core.ui.component.nekoVerticalScrollbar
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@Composable
fun WorkflowsScreen(
    onOpenTemplate: (String) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: WorkflowsViewModel = viewModel(
        factory = WorkflowsViewModel.factory(app.container),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var renameTarget by remember { mutableStateOf<WorkflowTemplate?>(null) }
    var renameName by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<WorkflowTemplate?>(null) }
    var showAddChoice by rememberSaveable { mutableStateOf(false) }
    var showImportNotice by rememberSaveable { mutableStateOf(false) }
    var showBuiltinCatalog by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.import(uris)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshList()
    }

    LaunchedEffect(state.importedTemplateId) {
        state.importedTemplateId?.let { id ->
            viewModel.consumeImportedTemplate()
            onOpenTemplate(id)
        }
    }

    // 切换筛选类别后回到顶部，避免停留在前一列表的中后位置。
    LaunchedEffect(state.modeFilter) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }

    // 一次性通知用稳定的 collector：清空状态不会取消当前 Snackbar。
    LaunchedEffect(viewModel) {
        snapshotFlow { state.actionNotice }
            .filterNotNull()
            .collect { notice ->
                viewModel.consumeActionNotice()
                val scrollToTop = when (notice) {
                    is WorkflowActionNotice.Copied -> true
                    is WorkflowActionNotice.Pinned -> notice.pinned
                    is WorkflowActionNotice.Imported -> notice.summary.imported > 0
                    is WorkflowActionNotice.BuiltinAdded -> notice.added > 0
                    else -> false
                }
                if (scrollToTop) {
                    listState.animateScrollToItem(0)
                }
                snackbarHostState.showSnackbar(workflowActionMessage(notice, context))
            }
    }
    LaunchedEffect(viewModel) {
        snapshotFlow { state.errorRes to state.errorDetail }
            .filter { (res, detail) -> res != null || detail != null }
            .collect { (res, detail) ->
                viewModel.clearError()
                val message = res?.let(context::getString) ?: detail?.asString(context)
                if (message != null) {
                    snackbarHostState.showSnackbar(message)
                }
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            state.loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            state.templates.isEmpty() -> {
                NekoEmptyState(
                    icon = NekoIcons.WorkflowNodes,
                    title = stringResource(R.string.workflow_empty_title),
                    subtitle = stringResource(R.string.workflow_empty_desc),
                    actionLabel = stringResource(R.string.workflow_add),
                    onAction = { showAddChoice = true },
                )
            }

            else -> {
                val availableModes = remember(state.templates) {
                    state.templates
                        .mapNotNull { it.compatibility?.mode }
                        .filter { it != WorkflowMode.UNKNOWN }
                        .distinct()
                }
                val showFilters = availableModes.size > 1
                val isScrolled by remember {
                    derivedStateOf { listState.canScrollBackward }
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    if (showFilters) {
                        Surface(color = MaterialTheme.colorScheme.background) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp)
                                        .padding(top = 8.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FilterChip(
                                        selected = state.modeFilter == null,
                                        onClick = { viewModel.setModeFilter(null) },
                                        label = {
                                            Text("${stringResource(R.string.workflow_filter_all)} (${state.templates.size})")
                                        },
                                    )
                                    availableModes.forEach { mode ->
                                        FilterChip(
                                            selected = state.modeFilter == mode,
                                            onClick = { viewModel.setModeFilter(mode) },
                                            label = { Text(workflowModeLabel(mode)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = workflowModeIcon(mode),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            },
                                        )
                                    }
                                }
                                if (isScrolled) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .nekoVerticalScrollbar(
                                state = listState,
                                topPadding = 8.dp,
                                bottomPadding = 88.dp,
                            ),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (showFilters) 6.dp else 12.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.filteredTemplates, key = { it.id }) { template ->
                            WorkflowCard(
                                template = template,
                                busy = state.busyTemplateId == template.id,
                                running = state.runningTemplateId == template.id,
                                quickRunBlocked = state.runningTemplateId != null &&
                                    state.runningTemplateId != template.id ||
                                    template.repairRequired,
                                onClick = { onOpenTemplate(template.id) },
                                onQuickRun = { count -> viewModel.quickRun(template.id, count) },
                                onTogglePin = { viewModel.togglePinned(template.id) },
                                onRename = {
                                    renameTarget = template
                                    renameName = template.name
                                },
                                onDuplicate = { viewModel.copyTemplate(template.id) },
                                onDelete = { deleteTarget = template },
                            )
                        }
                    }
                }
            }
        }

        if (state.importing || state.refreshingCompatibility) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            )
        }

        if (!state.importing && state.templates.isNotEmpty()) {
            AnimatedVisibility(
                visible = snackbarHostState.currentSnackbarData == null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { showAddChoice = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.workflow_add)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 16.dp),
        )
    }

    if (showImportNotice) {
        NekoConfirmDialog(
            title = stringResource(R.string.workflow_import_notice_title),
            message = stringResource(R.string.workflow_import_notice_message),
            confirmLabel = stringResource(R.string.workflow_import_notice_confirm),
            onConfirm = {
                showImportNotice = false
                filePicker.launch(JSON_MIME_TYPES)
            },
            onDismiss = { showImportNotice = false },
            destructive = false,
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.workflow_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameName,
                    onValueChange = { renameName = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.workflow_rename_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameTemplate(target.id, renameName)
                        renameTarget = null
                    },
                    enabled = renameName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.workflow_rename))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    state.duplicateImport?.let { duplicate ->
        NekoConfirmDialog(
            title = stringResource(R.string.workflow_duplicate_import_title),
            message = stringResource(
                R.string.workflow_duplicate_import_message,
                duplicate.existingName,
            ),
            confirmLabel = stringResource(R.string.workflow_duplicate_import_overwrite),
            onConfirm = {
                viewModel.resolveDuplicateImport(DuplicateImportPolicy.OVERWRITE)
            },
            onDismiss = viewModel::cancelDuplicateImport,
            destructive = true,
            secondaryLabel = stringResource(R.string.workflow_duplicate_import_copy),
            onSecondary = {
                viewModel.resolveDuplicateImport(DuplicateImportPolicy.COPY)
            },
        )
    }

    state.batchDuplicateImport?.let { pending ->
        NekoConfirmDialog(
            title = stringResource(
                R.string.workflow_batch_duplicate_title,
                pending.items.size,
            ),
            message = stringResource(R.string.workflow_batch_duplicate_message),
            confirmLabel = stringResource(R.string.workflow_batch_duplicate_overwrite),
            onConfirm = {
                viewModel.resolveBatchDuplicateImport(DuplicateImportPolicy.OVERWRITE)
            },
            onDismiss = viewModel::skipBatchDuplicateImport,
            destructive = true,
            secondaryLabel = stringResource(R.string.workflow_batch_duplicate_copy),
            onSecondary = {
                viewModel.resolveBatchDuplicateImport(DuplicateImportPolicy.COPY)
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.workflow_delete_title)) },
            text = {
                Text(stringResource(R.string.workflow_delete_message, target.name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTemplate(target.id)
                        deleteTarget = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.workflow_delete),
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

    if (showAddChoice) {
        WorkflowAddChoiceSheet(
            onSelectBuiltin = {
                showAddChoice = false
                showBuiltinCatalog = true
            },
            onSelectImport = {
                showAddChoice = false
                showImportNotice = true
            },
            onDismiss = { showAddChoice = false },
        )
    }

    if (showBuiltinCatalog) {
        val existingSourceFileNames = remember(state.templates) {
            state.templates.mapTo(HashSet()) { it.sourceFileName }
        }
        BuiltinWorkflowSheet(
            existingSourceFileNames = existingSourceFileNames,
            busy = state.importing,
            onConfirm = { selections ->
                showBuiltinCatalog = false
                viewModel.addBuiltinWorkflows(selections)
            },
            onDismiss = { showBuiltinCatalog = false },
        )
    }
}

private fun workflowActionMessage(
    notice: WorkflowActionNotice,
    context: android.content.Context,
): String = when (notice) {
    is WorkflowActionNotice.Renamed -> context.getString(R.string.workflow_renamed, notice.name)
    is WorkflowActionNotice.Copied -> context.getString(R.string.workflow_copied, notice.name)
    is WorkflowActionNotice.Pinned -> context.getString(
        if (notice.pinned) R.string.workflow_pinned_notice else R.string.workflow_unpinned_notice,
        notice.name,
    )
    WorkflowActionNotice.Deleted -> context.getString(R.string.workflow_deleted)
    is WorkflowActionNotice.Imported -> workflowImportSummaryMessage(notice.summary, context)
    is WorkflowActionNotice.BuiltinAdded -> if (notice.failed > 0) {
        context.getString(R.string.workflow_builtin_added_partial, notice.added, notice.failed)
    } else {
        context.getString(R.string.workflow_builtin_added_summary, notice.added)
    }
    is WorkflowActionNotice.QuickSubmitted -> if (
        notice.failed > 0 || notice.unknown > 0 || notice.skipped > 0
    ) {
        context.getString(
            R.string.workflow_quick_partial,
            notice.name,
            notice.count,
            notice.failed,
            notice.unknown,
            notice.skipped,
        )
    } else {
        context.getString(
            R.string.workflow_quick_submitted,
            notice.name,
            notice.count,
        )
    }
}

private fun workflowImportSummaryMessage(
    summary: WorkflowImportSummary,
    context: android.content.Context,
): String {
    val parts = mutableListOf<String>()
    if (summary.imported > 0) {
        parts += context.getString(R.string.workflow_import_summary_imported, summary.imported)
    }
    if (summary.duplicates > 0) {
        parts += context.getString(R.string.workflow_import_summary_duplicate, summary.duplicates)
    }
    if (summary.uiFormat > 0) {
        parts += context.getString(R.string.workflow_import_summary_ui_format, summary.uiFormat)
    }
    if (summary.failed > 0) {
        parts += context.getString(R.string.workflow_import_summary_failed, summary.failed)
    }
    return if (parts.isEmpty()) {
        context.getString(R.string.workflow_import_summary_empty)
    } else {
        parts.joinToString(context.getString(R.string.workflow_import_summary_separator))
    }
}

@Composable
internal fun workflowModeLabel(mode: WorkflowMode): String = when (mode) {
    WorkflowMode.TEXT_TO_IMAGE -> stringResource(R.string.workflow_mode_text_to_image)
    WorkflowMode.IMAGE_TO_IMAGE -> stringResource(R.string.workflow_mode_image_to_image)
    WorkflowMode.MASK_INPAINT -> stringResource(R.string.workflow_mode_mask_inpaint)
    WorkflowMode.AUTO_DETAIL -> stringResource(R.string.workflow_mode_auto_detail)
    WorkflowMode.VIDEO -> stringResource(R.string.workflow_mode_video)
    WorkflowMode.AUDIO -> stringResource(R.string.workflow_mode_audio)
    WorkflowMode.THREE_D -> stringResource(R.string.workflow_mode_three_d)
    WorkflowMode.OTHER -> stringResource(R.string.workflow_mode_other)
    WorkflowMode.UNKNOWN -> stringResource(R.string.workflow_mode_unknown)
}

@Composable
internal fun workflowCapabilityLabel(capability: WorkflowCapability): String = when (capability) {
    WorkflowCapability.CONTROL_NET -> stringResource(R.string.workflow_capability_control_net)
    WorkflowCapability.UPSCALE -> stringResource(R.string.workflow_capability_upscale)
    WorkflowCapability.DETAILER -> stringResource(R.string.workflow_capability_detailer)
    WorkflowCapability.VIDEO -> stringResource(R.string.workflow_capability_video)
    WorkflowCapability.AUDIO -> stringResource(R.string.workflow_capability_audio)
    WorkflowCapability.THREE_D -> stringResource(R.string.workflow_capability_three_d)
}

internal fun workflowModeIcon(mode: WorkflowMode): ImageVector = when (mode) {
    WorkflowMode.TEXT_TO_IMAGE -> NekoIcons.Sparkles
    WorkflowMode.IMAGE_TO_IMAGE -> NekoIcons.ImageFrame
    WorkflowMode.MASK_INPAINT -> NekoIcons.BrushMask
    WorkflowMode.AUTO_DETAIL -> NekoIcons.TargetCrosshair
    WorkflowMode.VIDEO -> NekoIcons.PlayFilled
    WorkflowMode.AUDIO,
    WorkflowMode.THREE_D,
    WorkflowMode.OTHER,
    WorkflowMode.UNKNOWN,
    -> NekoIcons.WorkflowNodes
}

private val JSON_MIME_TYPES = arrayOf(
    "application/json",
    "text/json",
    "text/plain",
    "image/png",
    "application/octet-stream",
)

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun WorkflowCardPreview() {
    NekoPaintTheme {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        ) {
            WorkflowCard(
                template = workflowPreviewTemplate(),
                busy = false,
                running = false,
                quickRunBlocked = false,
                onClick = {},
                onQuickRun = {},
                onTogglePin = {},
                onRename = {},
                onDuplicate = {},
                onDelete = {},
            )
        }
    }
}

private fun workflowPreviewTemplate(): WorkflowTemplate {
    val selectedCandidates = listOf(
        ParameterCandidate(
            id = "6:text",
            nodeId = "6",
            inputName = "text",
            label = "正向提示词",
            type = ParameterType.MULTILINE_TEXT,
            group = ParameterGroup.PROMPT,
            defaultValue = "cute fox girl",
            value = "1girl, silver hair, soft lighting, detailed eyes",
            selected = true,
            classType = "CLIPTextEncode",
        ),
        ParameterCandidate(
            id = "3:steps",
            nodeId = "3",
            inputName = "steps",
            label = "采样步数",
            type = ParameterType.INT,
            group = ParameterGroup.SAMPLING,
            defaultValue = "20",
            value = "28",
            selected = true,
            classType = "KSampler",
        ),
        ParameterCandidate(
            id = "3:seed",
            nodeId = "3",
            inputName = "seed",
            label = "随机种子",
            type = ParameterType.INT,
            group = ParameterGroup.SAMPLING,
            defaultValue = "1",
            value = "123456789",
            selected = true,
            classType = "KSampler",
        ),
    )
    return WorkflowTemplate(
        id = "preview",
        name = "局部蒙版重绘 Inpaint",
        sourceFileName = "inpaint_sdxl_api.json",
        sourceHash = "preview",
        importedAt = 1_760_000_000_000L,
        nodeCount = 12,
        reachableNodeCount = 12,
        outputNodeIds = listOf("9"),
        catalogChecked = true,
        candidates = selectedCandidates,
        compatibility = WorkflowCompatibility(
            mode = WorkflowMode.MASK_INPAINT,
            imageSlots = listOf(
                WorkflowInputSlot(
                    nodeId = "11",
                    inputName = "image",
                    title = "输入图片",
                    kind = WorkflowSlotKind.IMAGE,
                    currentValue = "example.png",
                ),
            ),
            maskSlots = listOf(
                WorkflowInputSlot(
                    nodeId = "14",
                    inputName = "mask",
                    title = "输入蒙版",
                    kind = WorkflowSlotKind.MASK,
                    currentValue = "mask_01.png",
                ),
            ),
            catalogChecked = true,
            analyzerVersion = 1,
        ),
        presets = listOf(
            WorkflowPreset(id = "preset-preview", name = "白发少女光影"),
        ),
        activePresetId = "preset-preview",
    )
}
