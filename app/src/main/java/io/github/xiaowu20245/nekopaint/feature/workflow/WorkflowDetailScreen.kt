package io.github.xiaowu20245.nekopaint.feature.workflow

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.feature.common.asString
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCompatibility
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowPreset
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.network.ComfyImageUrlBuilder
import io.github.xiaowu20245.nekopaint.core.workflow.ResolutionPresetPolicy
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarAction
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius

@Composable
fun WorkflowDetailScreen(
    templateId: String,
    onTopBarActionChange: (NekoTopBarAction?) -> Unit,
    onOpenAiSettings: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onBack: () -> Unit = {},
    onBackHandlerChange: ((() -> Boolean)?) -> Unit = {},
    onTitleChange: (String?) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: WorkflowDetailViewModel = viewModel(
        factory = WorkflowDetailViewModel.factory(app.container, templateId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val promptTagGroups by viewModel.promptTagGroups.collectAsStateWithLifecycle()
    val nodeInstallState by viewModel.nodeInstallState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumedOnce by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (resumedOnce) {
                    viewModel.refreshModelOptions()
                } else {
                    resumedOnce = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.template?.name) {
        onTitleChange(state.template?.name)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val simpleListState = rememberLazyListState()
    val advancedListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val currentListState = if (pagerState.currentPage == 1) advancedListState else simpleListState
    val headerCollapsed by remember(currentListState) {
        derivedStateOf {
            currentListState.firstVisibleItemIndex > 0 ||
                currentListState.firstVisibleItemScrollOffset > 24
        }
    }
    val template = state.template
    val savedMessage = stringResource(R.string.workflow_saved)
    val rawJsonCopiedMessage = stringResource(R.string.workflow_raw_json_copied)
    var pendingImageCandidateId by remember { mutableStateOf<String?>(null) }
    var historyImagePickerCandidateId by remember { mutableStateOf<String?>(null) }
    var maskEditorCandidateId by remember { mutableStateOf<String?>(null) }
    var sketchEditorCandidateId by rememberSaveable { mutableStateOf<String?>(null) }
    var promptEditorCandidateId by remember { mutableStateOf<String?>(null) }
    var showPresetDialog by rememberSaveable { mutableStateOf(false) }
    var showUnsavedDialog by rememberSaveable { mutableStateOf(false) }
    var showManualBinding by rememberSaveable { mutableStateOf(false) }
    val currentDirty by rememberUpdatedState(state.dirty)
    val backgroundSubmissionMessage = stringResource(R.string.workflow_submit_background_running)
    val currentBackgroundMessage by rememberUpdatedState(backgroundSubmissionMessage)

    DisposableEffect(Unit) {
        // 外部 TopAppBar 的返回箭头也走同一套未保存拦截。
        onBackHandlerChange {
            when {
                currentDirty -> {
                    showUnsavedDialog = true
                    true
                }

                viewModel.hasActiveSubmission() -> {
                    // 非阻断：允许离开，但提示结果仍可在工作流列表恢复。
                    Toast.makeText(
                        context,
                        currentBackgroundMessage,
                        Toast.LENGTH_SHORT,
                    ).show()
                    false
                }

                else -> false
            }
        }
        onDispose { onBackHandlerChange(null) }
    }

    BackHandler(enabled = state.dirty && !showUnsavedDialog) {
        showUnsavedDialog = true
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        val candidateId = pendingImageCandidateId
        pendingImageCandidateId = null
        if (uri != null && candidateId != null) {
            viewModel.uploadImage(candidateId, uri)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        viewModel.setAdvanced(pagerState.currentPage == 1)
    }

    val defaultPresetLabel = stringResource(R.string.workflow_preset_default)
    val activePresetName = template?.presets
        ?.firstOrNull { it.id == template.activePresetId }
        ?.name
        ?: defaultPresetLabel
    val presetActionDesc = stringResource(R.string.workflow_preset_open_desc, activePresetName)

    // 顶栏右侧常驻当前预设胶囊：不论在顶部还是下滑状态都可一键切换与管理预设。
    DisposableEffect(template?.id, activePresetName, state.dirty, presetActionDesc) {
        if (template != null) {
            onTopBarActionChange(
                NekoTopBarAction(
                    label = activePresetName,
                    leadingIcon = NekoIcons.Bookmark,
                    showDropdownArrow = true,
                    showBadgeDot = state.dirty,
                    contentDescription = presetActionDesc,
                    onClick = { showPresetDialog = true },
                ),
            )
        } else {
            onTopBarActionChange(null)
        }
        onDispose { onTopBarActionChange(null) }
    }

    // 用稳定 collector 观察一次性状态：clear 不会取消当前 Snackbar。
    LaunchedEffect(viewModel) {
        snapshotFlow { state.savedNotice }
            .filter { it }
            .collect {
                viewModel.clearSavedNotice()
                snackbarHostState.showSnackbar(savedMessage)
            }
    }
    LaunchedEffect(viewModel) {
        snapshotFlow { state.presetNotice }
            .filterNotNull()
            .collect { notice ->
                viewModel.clearPresetNotice()
                snackbarHostState.showSnackbar(presetNoticeMessage(notice, context))
            }
    }
    LaunchedEffect(viewModel) {
        snapshotFlow { state.errorRes }
            .filterNotNull()
            .collect { messageRes ->
                viewModel.clearError()
                snackbarHostState.showSnackbar(resources.getString(messageRes))
            }
    }
    LaunchedEffect(viewModel) {
        snapshotFlow { state.uploadedImageName }
            .filterNotNull()
            .collect { fileName ->
                if (maskEditorCandidateId != null) {
                    maskEditorCandidateId = null
                }
                if (sketchEditorCandidateId != null) {
                    sketchEditorCandidateId = null
                }
                viewModel.clearImageUploadNotice()
                snackbarHostState.showSnackbar(
                    resources.getString(R.string.workflow_image_uploaded, fileName),
                )
            }
    }
    LaunchedEffect(viewModel) {
        snapshotFlow { state.imageUploadError }
            .filterNotNull()
            .collect { error ->
                viewModel.clearImageUploadNotice()
                snackbarHostState.showSnackbar(error.asString(context))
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

            template == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.workflow_error_generic))
                }
            }

            else -> {
                var overviewExpanded by rememberSaveable(template.id) {
                    mutableStateOf(false)
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    // 顶部固定区：未滚动时展示概览条；向下滚动后自动收起概览，保留模式切换行。
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedVisibility(visible = !headerCollapsed) {
                            CompactOverviewStrip(
                                template = template,
                                expanded = overviewExpanded,
                                checkingNodes = state.checkingNodes,
                                onToggleExpanded = { overviewExpanded = !overviewExpanded },
                                onShowRawJson = viewModel::showRawJson,
                                onInstallMissingNodes = viewModel::openNodeInstall,
                            )
                        }
                        ModeControlRow(
                            selectedCount = template.selectedCount,
                            totalCount = template.candidates.size,
                            advanced = state.advanced,
                            editing = state.editing,
                            onSelectMode = { targetPage ->
                                viewModel.setAdvanced(targetPage == 1)
                                scope.launch {
                                    pagerState.animateScrollToPage(targetPage)
                                }
                            },
                            onStartEditing = viewModel::startEditing,
                            onFinishEditing = viewModel::finishEditing,
                        )
                    }

                    if (template.repairRequired) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(NekoRadius.md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.workflow_repair_required),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                state.repairError?.let { message ->
                                    Text(
                                        text = message.asString(),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Button(
                                    onClick = viewModel::repairTemplate,
                                    enabled = !state.repairing,
                                ) {
                                    Text(stringResource(R.string.workflow_repair_action))
                                }
                            }
                        }
                    }

                    // 仅参数列表区域可左右滑动切换简单 / 高级模式。
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) { page ->
                        val advancedPage = page == 1
                        val simpleVisible = if (state.editing) {
                            template.candidates.filter { it.id in state.editSnapshotIds }
                        } else {
                            template.selectedCandidates
                        }
                        WorkflowPage(
                            template = template,
                            advanced = advancedPage,
                            editing = state.editing && !advancedPage,
                            fieldErrors = state.fieldErrors,
                            submitError = state.submitError,
                            visibleCandidates = if (advancedPage) {
                                template.candidates
                            } else {
                                simpleVisible
                            },
                            listState = if (advancedPage) advancedListState else simpleListState,
                            onToggleCandidate = viewModel::toggleCandidate,
                            onValueChange = viewModel::onValueChange,
                            onBatchValueChange = viewModel::onBatchValueChange,
                            uploadingCandidateId = state.uploadingCandidateId,
                            onPickImage = { candidateId ->
                                pendingImageCandidateId = candidateId
                                imagePicker.launch("image/*")
                            },
                            onPickHistoryImage = { candidateId ->
                                historyImagePickerCandidateId = candidateId
                            },
                            serverBaseUrl = state.serverBaseUrl,
                            onDrawMask = { candidateId -> maskEditorCandidateId = candidateId },
                            onDrawSketch = { candidateId -> sketchEditorCandidateId = candidateId },
                            onClearSubmitError = viewModel::clearSubmitError,
                            promptTagGroups = promptTagGroups,
                            onOpenPromptEditor = { candidateId ->
                                promptEditorCandidateId = candidateId
                            },
                            onSetPrimaryPrompt = viewModel::setPrimaryPrompt,
                            onOpenManualBinding = { showManualBinding = true },
                            onLoraAction = viewModel::applyLoraAction,
                            dynamicLoraOptions = state.dynamicLoraOptions,
                            dynamicLoraOptionsSource = state.dynamicLoraOptionsSource,
                            refreshingModels = state.refreshingModels,
                            onRefreshModels = viewModel::refreshModelOptions,
                            dimensionReader = app.container.imageDimensionReader,
                            onSwitchToAdvanced = { viewModel.setAdvanced(true) },
                            onAddDynamicReference = viewModel::addDynamicReferenceImage,
                            onRemoveDynamicReference = viewModel::removeDynamicReferenceImage,
                            onToggleDynamicReference = viewModel::setDynamicReferenceEnabled,
                            onDynamicReferenceDenoiseChange = viewModel::setDynamicReferenceDenoise,
                            onClearDynamicReferenceImage = viewModel::clearDynamicReferenceImage,
                        )
                    }

                    // 方案 B 底部常驻单行一体式步进器底栏
                    StickyBatchBottomBar(
                        template = template,
                        dirty = state.dirty,
                        saving = state.saving,
                        submitting = state.submitting,
                        batchCount = state.batchCount,
                        seedStrategy = state.seedStrategy,
                        onSave = { viewModel.save() },
                        onCycleSeedStrategy = viewModel::cycleSeedStrategy,
                        onStepBatch = viewModel::stepBatchCount,
                        onSubmit = viewModel::submit,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 72.dp),
        )
    }

    if (showPresetDialog && template != null) {
        WorkflowPresetDialog(
            presets = template.presets,
            activePresetId = template.activePresetId,
            dirty = state.dirty,
            onSelectPreset = viewModel::selectPreset,
            onSaveNewPreset = viewModel::saveNewPreset,
            onUpdateActivePreset = { viewModel.save() },
            onSaveAndSelectPreset = { targetId ->
                viewModel.save {
                    viewModel.selectPreset(targetId)
                }
            },
            onRenamePreset = viewModel::renamePreset,
            onDeletePreset = viewModel::deletePreset,
            onDismiss = { showPresetDialog = false },
        )
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text(stringResource(R.string.workflow_unsaved_dialog_title)) },
            text = { Text(stringResource(R.string.workflow_unsaved_dialog_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.save {
                            showUnsavedDialog = false
                            onBack()
                        }
                    },
                    enabled = !state.saving,
                ) {
                    Text(stringResource(R.string.workflow_unsaved_dialog_save))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showUnsavedDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            showUnsavedDialog = false
                            onBack()
                        },
                    ) {
                        Text(stringResource(R.string.workflow_unsaved_dialog_discard))
                    }
                }
            },
        )
    }

    template?.let { current ->
        promptEditorCandidateId?.let { candidateId ->
            current.candidates.firstOrNull { it.id == candidateId }?.let { candidate ->
                PromptEditorDialog(
                    candidate = candidate,
                    groups = promptTagGroups,
                    onValueChange = { value ->
                        viewModel.onValueChange(candidate.id, value)
                    },
                    onSaveTagGroup = viewModel::savePromptTagGroup,
                    onDeleteTagGroup = viewModel::deletePromptTagGroup,
                    onOpenAiSettings = onOpenAiSettings,
                    onDismiss = { promptEditorCandidateId = null },
                )
            }
        }
    }

    state.submission?.let { submission ->
        SubmissionDialog(
            submission = submission,
            submittedCount = state.submittedBatchCount,
            onDismiss = viewModel::clearSubmission,
            onOpenQueue = onOpenQueue,
        )
    }

    historyImagePickerCandidateId?.let { candidateId ->
        val historyImages by viewModel.maskSourceImages.collectAsStateWithLifecycle()
        HistoryImagePickerDialog(
            images = historyImages,
            onSelect = { image ->
                historyImagePickerCandidateId = null
                viewModel.uploadHistoryImage(candidateId, image)
            },
            onDismiss = { historyImagePickerCandidateId = null },
        )
    }

    maskEditorCandidateId?.let { candidateId ->
        val maskSourceImages by viewModel.maskSourceImages.collectAsStateWithLifecycle()
        val maskExportState by viewModel.maskExportState.collectAsStateWithLifecycle()
        val initialImage = remember(
            template?.id,
            template?.candidates,
            candidateId,
            state.serverBaseUrl,
        ) {
            template?.let { current ->
                resolveInitialMaskImage(
                    template = current,
                    maskCandidateId = candidateId,
                    serverBaseUrl = state.serverBaseUrl,
                )
            }
        }
        val dialogImages = remember(initialImage, maskSourceImages) {
            mergeMaskSourceImages(
                uploaded = listOfNotNull(initialImage),
                history = emptyList(),
            ).let { prefix ->
                mergeMaskSourceImages(
                    uploaded = prefix + maskSourceImages,
                    history = emptyList(),
                )
            }
        }
        LaunchedEffect(maskExportState.success) {
            if (maskExportState.success) {
                maskEditorCandidateId = null
                viewModel.resetMaskExportState()
            }
        }
        MaskEditorDialog(
            images = dialogImages,
            uploading = maskExportState.busy,
            uploadError = maskExportState.error,
            initialImage = initialImage,
            dimensionReader = app.container.imageDimensionReader,
            onDismiss = {
                maskEditorCandidateId = null
                viewModel.clearImageUploadNotice()
                viewModel.resetMaskExportState()
            },
            onUpload = { strokes, sourceSize, inverted, featherRatio ->
                viewModel.exportMask(
                    candidateId = candidateId,
                    strokes = strokes,
                    sourceWidth = sourceSize.width,
                    sourceHeight = sourceSize.height,
                    inverted = inverted,
                    featherRatio = featherRatio,
                )
            },
        )
    }

    sketchEditorCandidateId?.let { candidateId ->
        val sketchExportState by viewModel.sketchExportState.collectAsStateWithLifecycle()
        val workflowResolution = remember(template?.candidates) {
            template?.candidates?.let(ResolutionPresetPolicy::findWidthHeightPair)
        }
        val initialImageRef = remember(template, candidateId) {
            if (candidateId == DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID) {
                template?.dynamicReferenceImage?.image.orEmpty()
            } else {
                template?.candidates?.firstOrNull { it.id == candidateId }?.value.orEmpty()
            }
        }
        val initialBaseImageUrl = remember(state.serverBaseUrl, initialImageRef) {
            val baseUrl = state.serverBaseUrl ?: return@remember null
            if (initialImageRef.isBlank()) null else ComfyImageUrlBuilder.buildInputPreview(baseUrl, initialImageRef)
        }
        LaunchedEffect(sketchExportState.success) {
            if (sketchExportState.success) {
                sketchEditorCandidateId = null
                viewModel.resetSketchExportState()
            }
        }
        SketchEditorDialog(
            uploading = sketchExportState.busy,
            uploadError = sketchExportState.error,
            initialWorkflowWidth = workflowResolution?.width?.value.toWorkflowDimensionInt(),
            initialWorkflowHeight = workflowResolution?.height?.value.toWorkflowDimensionInt(),
            initialBaseImageUrl = initialBaseImageUrl,
            dimensionReader = app.container.imageDimensionReader,
            onDismiss = {
                sketchEditorCandidateId = null
                viewModel.clearImageUploadNotice()
                viewModel.resetSketchExportState()
            },
            onUpload = { strokes, width, height, backgroundArgb, softBlur, baseImageUrl ->
                viewModel.exportSketch(
                    candidateId = candidateId,
                    strokes = strokes,
                    width = width,
                    height = height,
                    backgroundArgb = backgroundArgb,
                    softBlur = softBlur,
                    baseImageUrl = baseImageUrl,
                )
            },
        )
    }

    if (state.rawJsonVisible) {
        RawJsonDialog(
            json = state.rawJson,
            onDismiss = viewModel::dismissRawJson,
            onCopy = { text ->
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("workflow", text))
                scope.launch {
                    snackbarHostState.showSnackbar(rawJsonCopiedMessage)
                }
            },
        )
    }

    if (showManualBinding) {
        ManualBindingDialog(
            onDismiss = { showManualBinding = false },
            onConfirm = { nodeId, inputName, label, type, group, value ->
                viewModel.addManualCandidate(
                    nodeId = nodeId,
                    inputName = inputName,
                    label = label,
                    type = type,
                    group = group,
                    value = value,
                )
                showManualBinding = false
            },
        )
    }

    if (nodeInstallState.visible) {
        NodeInstallDialog(
            state = nodeInstallState,
            onDismiss = viewModel::dismissNodeInstall,
            onConfirm = viewModel::confirmNodeInstall,
            onRetry = viewModel::openNodeInstall,
            onRecheck = viewModel::recheckNodeInstall,
            onRestartChange = viewModel::setRestartAfterInstall,
        )
    }
}

private fun String?.toWorkflowDimensionInt(): Int? {
    val raw = this?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return (raw.toIntOrNull() ?: raw.toDoubleOrNull()?.takeIf { it.isFinite() }?.roundToInt())
        ?.takeIf { it > 0 }
}

private fun presetNoticeMessage(
    notice: PresetNotice,
    context: android.content.Context,
): String = when (notice) {
    is PresetNotice.Saved -> context.getString(R.string.workflow_preset_saved_notice, notice.name)
    is PresetNotice.Updated -> context.getString(R.string.workflow_preset_updated_notice, notice.name)
    PresetNotice.Deleted -> context.getString(R.string.workflow_preset_deleted_notice)
}
