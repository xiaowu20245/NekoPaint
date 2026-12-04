package io.github.xiaowu20245.nekopaint.feature.history

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConfirmDialog
import io.github.xiaowu20245.nekopaint.core.ui.component.nekoVerticalScrollbar
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyConnectionState
import io.github.xiaowu20245.nekopaint.core.workflow.ImageWorkflowTarget
import io.github.xiaowu20245.nekopaint.feature.common.asString
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoRadius
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@Composable
fun HistoryDetailScreen(
    promptId: String,
    onBack: () -> Unit,
    onOpenWorkflow: (String) -> Unit = {},
    onAskNekoI: (String) -> Unit = {},
    onTitleChange: (String?) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.factory(app.container),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val detailTitle = stringResource(R.string.history_detail_title)
    LaunchedEffect(detailTitle) {
        onTitleChange(detailTitle)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var pendingSaveImage by remember { mutableStateOf<HistoryImage?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var sendWorkflowImage by remember { mutableStateOf<HistoryImage?>(null) }
    var sendWorkflowTargets by remember { mutableStateOf<List<ImageWorkflowTarget>?>(null) }
    val openSendWorkflow: (HistoryImage) -> Unit = { image ->
        sendWorkflowImage = image
        sendWorkflowTargets = null
        viewModel.loadImageWorkflowTargets { sendWorkflowTargets = it }
    }
    val permissionDeniedMessage = stringResource(R.string.image_save_permission_denied)
    val openSettingsLabel = stringResource(R.string.image_save_open_settings)
    val refillFailedTemplate = stringResource(R.string.history_refill_failed)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val image = pendingSaveImage
        pendingSaveImage = null
        if (granted && image != null) {
            viewModel.saveImage(image)
        } else if (!granted) {
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = permissionDeniedMessage,
                    actionLabel = openSettingsLabel,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = "package:${context.packageName}".toUri()
                        },
                    )
                }
            }
        }
    }

    val requestSaveImage: (HistoryImage) -> Unit = { image ->
        val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingSaveImage = image
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.saveImage(image)
        }
    }

    LaunchedEffect(lifecycleOwner, state.connection) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (state.connection == ComfyConnectionState.Unconfigured) {
                return@repeatOnLifecycle
            }
            delay(250)
            viewModel.refreshSilently()
            // 页面可见期间保持刷新，直到找到记录或用户离开。
            while (isActive) {
                kotlinx.coroutines.delay(10_000)
                viewModel.refreshSilently()
            }
        }
    }

    val savedViewLabel = stringResource(R.string.image_saved_view)
    val shareChooserTitle = stringResource(R.string.image_share_chooser)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HistoryEvent.Resubmit -> {
                    val notice = event.notice
                    val message = when (notice) {
                        is HistoryNotice.Success -> if (notice.warning != null) {
                            resources.getString(
                                R.string.history_resubmit_success_warning,
                                notice.promptId.take(8),
                                notice.warning.asString(context),
                            )
                        } else {
                            resources.getString(
                                R.string.history_resubmit_success,
                                notice.promptId.take(8),
                            )
                        }

                        HistoryNotice.NoServer -> resources.getString(
                            R.string.workflow_submit_no_server,
                        )

                        is HistoryNotice.Error -> notice.message.asString(context)
                        is HistoryNotice.Unknown -> resources.getString(
                            R.string.history_resubmit_unknown,
                            notice.message.asString(context),
                            notice.promptId.take(8),
                        )
                    }
                    snackbarHostState.showSnackbar(message)
                }

                is HistoryEvent.Save -> when (val notice = event.notice) {
                    is SaveNotice.Success -> {
                        val result = snackbarHostState.showSnackbar(
                            message = resources.getString(R.string.image_saved, notice.displayName),
                            actionLabel = savedViewLabel,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(notice.uri, "image/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { context.startActivity(intent) }
                        }
                    }

                    is SaveNotice.Failure -> snackbarHostState.showSnackbar(
                        resources.getString(R.string.image_save_failed, notice.message),
                    )
                    SaveNotice.Cooldown -> snackbarHostState.showSnackbar(
                        resources.getString(R.string.image_save_cooldown),
                    )
                }

                is HistoryEvent.Share -> when (val notice = event.notice) {
                    is ShareNotice.Success -> {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = notice.mimeType
                            putExtra(Intent.EXTRA_STREAM, notice.uri)
                            clipData = ClipData.newRawUri("image", notice.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = Intent.createChooser(sendIntent, shareChooserTitle).apply {
                            // Chooser 预览也会读取 URI，必须把授权标志带到外层 Intent。
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(chooser) }
                    }

                    is ShareNotice.Failure -> snackbarHostState.showSnackbar(
                        resources.getString(R.string.image_share_failed, notice.message),
                    )
                }

                is HistoryEvent.Edit -> when (val notice = event.notice) {
                    HistoryEditNotice.Deleted -> onBack()
                    is HistoryEditNotice.Error -> snackbarHostState.showSnackbar(
                        resources.getString(
                            R.string.history_edit_failed,
                            notice.message.asString(context),
                        ),
                    )
                    HistoryEditNotice.Cleared -> Unit
                }
            }
        }
    }

    val activeServerIds = state.hosts.firstOrNull { it.active }?.serverIds.orEmpty()
    val entry = state.entries.firstOrNull {
        it.promptId == promptId && it.serverId in activeServerIds
    } ?: state.entries.firstOrNull { it.promptId == promptId }
    val task = state.tasks.firstOrNull {
        it.promptId == promptId && it.serverId == entry?.serverId
    } ?: state.tasks.firstOrNull { it.promptId == promptId }
    val images = entry?.visibleImages(state.showTempPreviews).orEmpty()
    val isReadOnly = entry != null && entry.serverId !in activeServerIds
    val hostName = entry?.let { current ->
        state.hosts.firstOrNull { current.serverId in it.serverIds }?.name
            ?: current.serverId.take(8)
    }.orEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        if (entry == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (state.refreshing) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.history_detail_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.history_detail_missing),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = viewModel::refresh) {
                            Text(stringResource(R.string.history_detail_retry))
                        }
                    }
                }
            }
        } else {
            HistoryDetailContent(
                entry = entry,
                task = task,
                images = images,
                resubmitting = state.resubmitting,
                deleting = promptId in state.deletingPromptIds,
                readOnly = isReadOnly,
                readOnlyHostName = hostName,
                isFavorite = promptId in state.favoritePromptIds,
                onToggleFavorite = { viewModel.toggleFavorite(promptId) },
                savingImageUrl = state.savingImageUrl,
                sharingImageUrl = state.sharingImageUrl,
                onResubmit = { task?.let(viewModel::resubmit) },
                onRefillWorkflow = {
                    task?.let { t ->
                        viewModel.refillWorkflow(t) { result ->
                            result.fold(
                                onSuccess = { templateId -> onOpenWorkflow(templateId) },
                                onFailure = { err ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            String.format(refillFailedTemplate, err.message),
                                        )
                                    }
                                },
                            )
                        }
                    }
                },
                onDelete = { showDeleteConfirm = true },
                onOpenImage = { viewerIndex = it },
                onSaveImage = requestSaveImage,
                onShareImage = viewModel::shareImage,
                onSendToWorkflow = openSendWorkflow,
                onAskNekoI = { onAskNekoI(promptId) },
            )
        }

        if (viewerIndex == null) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }
    }

    val viewerOpen = viewerIndex != null
    var previousViewerOpen by remember { mutableStateOf(viewerOpen) }
    LaunchedEffect(viewerOpen) {
        if (previousViewerOpen != viewerOpen) {
            snackbarHostState.currentSnackbarData?.dismiss()
            previousViewerOpen = viewerOpen
        }
    }

    viewerIndex?.let { index ->
        ImagePreviewDialog(
            images = images,
            initialIndex = index,
            snackbarHostState = snackbarHostState,
            onDismiss = { viewerIndex = null },
        )
    }

    sendWorkflowImage?.let { image ->
        HistorySendToWorkflowSheet(
            image = image,
            targets = sendWorkflowTargets,
            onSelectTarget = { target ->
                sendWorkflowImage = null
                viewModel.sendImageToWorkflow(target, image, onOpenWorkflow)
            },
            onDismiss = { sendWorkflowImage = null },
        )
    }

    if (showDeleteConfirm) {
        NekoConfirmDialog(
            title = stringResource(R.string.history_delete_title),
            message = stringResource(R.string.history_delete_message),
            confirmLabel = stringResource(R.string.history_delete),
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteHistory(promptId)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

@Composable
private fun HistoryDetailContent(
    entry: HistoryEntry,
    task: TaskRecord?,
    images: List<HistoryImage>,
    resubmitting: Boolean,
    deleting: Boolean,
    readOnly: Boolean,
    readOnlyHostName: String,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    savingImageUrl: String?,
    sharingImageUrl: String?,
    onResubmit: () -> Unit,
    onRefillWorkflow: () -> Unit,
    onDelete: () -> Unit,
    onOpenImage: (Int) -> Unit,
    onSaveImage: (HistoryImage) -> Unit,
    onShareImage: (HistoryImage) -> Unit,
    onSendToWorkflow: (HistoryImage) -> Unit,
    onAskNekoI: () -> Unit,
) {
    val metadata = HistoryMetadataExtractor.extract(task, entry)
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nekoVerticalScrollbar(
                state = listState,
                topPadding = 8.dp,
                bottomPadding = 80.dp,
            ),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (readOnly) {
            item {
                Surface(
                    shape = RoundedCornerShape(NekoRadius.md),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        text = stringResource(
                            R.string.history_host_readonly_detail,
                            readOnlyHostName,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        item {
            DetailHeaderCard(
                entry = entry,
                task = task,
                resubmitting = resubmitting,
                deleting = deleting,
                readOnly = readOnly,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onResubmit = onResubmit,
                onRefillWorkflow = onRefillWorkflow,
                onDelete = onDelete,
                onAskNekoI = onAskNekoI,
            )
        }

        entry.errorMessage?.let { message ->
            item {
                DetailErrorCard(
                    message = message,
                    errorNodeId = entry.errorNodeId,
                )
            }
        }

        item {
            DetailOutputsCard(
                entry = entry,
                images = images,
                savingImageUrl = savingImageUrl,
                sharingImageUrl = sharingImageUrl,
                onOpenImage = onOpenImage,
                onSaveImage = onSaveImage,
                onShareImage = onShareImage,
                onSendToWorkflow = onSendToWorkflow,
            )
        }

        item {
            DetailParamsCard(task = task, metadata = metadata)
        }

        item {
            // 给系统手势条留白，避免最后一张卡片贴边。
            Box(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DetailParamsCard(task: TaskRecord?, metadata: ExtractedTaskMetadata) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NekoRadius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.history_detail_params),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            val values = task?.values.orEmpty()
            if (values.isEmpty()) {
                Text(
                    text = stringResource(R.string.history_detail_no_params),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val hasMetadata = listOfNotNull(
                    metadata.seed,
                    metadata.steps,
                    metadata.samplerText,
                    metadata.model,
                    metadata.sizeText,
                ).isNotEmpty()
                if (hasMetadata) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        metadata.seed?.let {
                            DetailParamPill(stringResource(R.string.history_sheet_seed), it)
                        }
                        metadata.steps?.let {
                            DetailParamPill(
                                stringResource(R.string.history_sheet_steps),
                                stringResource(R.string.history_steps_value, it),
                            )
                        }
                        metadata.samplerText?.let {
                            DetailParamPill(stringResource(R.string.history_sheet_sampler), it)
                        }
                        metadata.model?.let {
                            DetailParamPill(stringResource(R.string.history_sheet_model), it)
                        }
                        metadata.sizeText?.let {
                            DetailParamPill(stringResource(R.string.history_sheet_size), it)
                        }
                    }
                }
                // 与三视图一致的纯白参数面板
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(NekoRadius.md),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        values.forEach { (key, value) ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = key,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailParamPill(label: String, value: String) {
    Surface(
        shape = NekoShape.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
