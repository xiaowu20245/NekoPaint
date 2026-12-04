package io.github.xiaowu20245.nekopaint.feature.history

import android.content.ClipData
import android.content.Intent
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.xiaowu20245.nekopaint.NekoPaintApplication
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigStore
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyConnectionState
import io.github.xiaowu20245.nekopaint.core.ui.NekoTopBarIconAction
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoConnectionStatus
import io.github.xiaowu20245.nekopaint.core.ui.component.NekoStatusMapper
import io.github.xiaowu20245.nekopaint.core.ui.component.icon
import io.github.xiaowu20245.nekopaint.core.ui.component.label
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoPaintTheme
import io.github.xiaowu20245.nekopaint.core.ui.icon.NekoIcons
import io.github.xiaowu20245.nekopaint.core.workflow.ImageWorkflowTarget
import io.github.xiaowu20245.nekopaint.feature.common.asString
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import io.github.xiaowu20245.nekopaint.core.ui.theme.NekoShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onOpenDetail: (String) -> Unit,
    onOpenWorkflow: (String) -> Unit = {},
    onAskNekoI: (String) -> Unit = {},
    onTopBarIconActionsChange: (List<NekoTopBarIconAction>) -> Unit = {},
    onSelectionModeChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as NekoPaintApplication
    val viewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.factory(app.container),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showClearConfirm by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var activeSheetEntry by remember { mutableStateOf<Pair<HistoryEntry, Int>?>(null) }
    var lightboxSession by remember { mutableStateOf<LightboxSession?>(null) }
    var actionTarget by remember { mutableStateOf<Pair<HistoryEntry, HistoryImage>?>(null) }
    var pendingDeletePromptId by remember { mutableStateOf<String?>(null) }
    var sendWorkflowImage by remember { mutableStateOf<HistoryImage?>(null) }
    var sendWorkflowTargets by remember { mutableStateOf<List<ImageWorkflowTarget>?>(null) }
    val openSendWorkflow: (HistoryImage) -> Unit = { image ->
        sendWorkflowImage = image
        sendWorkflowTargets = null
        viewModel.loadImageWorkflowTargets { sendWorkflowTargets = it }
    }

    val exportResultTemplate = stringResource(R.string.history_export_result)
    val refillFailedTemplate = stringResource(R.string.history_refill_failed)
    val promptCopiedMessage = stringResource(R.string.history_prompt_copied)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HistoryEvent.Save -> {
                    val message = when (val notice = event.notice) {
                        is SaveNotice.Success -> resources.getString(
                            R.string.image_saved,
                            notice.displayName,
                        )
                        is SaveNotice.Failure -> resources.getString(
                            R.string.image_save_failed,
                            notice.message,
                        )
                        SaveNotice.Cooldown -> resources.getString(R.string.image_save_cooldown)
                    }
                    snackbarHostState.showSnackbar(message)
                }

                is HistoryEvent.Edit -> {
                    val message = when (val notice = event.notice) {
                        HistoryEditNotice.Deleted -> resources.getString(R.string.history_deleted)
                        HistoryEditNotice.Cleared -> resources.getString(R.string.history_cleared)
                        is HistoryEditNotice.Error -> resources.getString(
                            R.string.history_edit_failed,
                            notice.message.asString(context),
                        )
                    }
                    snackbarHostState.showSnackbar(message)
                }

                is HistoryEvent.Share -> when (val notice = event.notice) {
                    is ShareNotice.Success -> {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = notice.mimeType
                            putExtra(Intent.EXTRA_STREAM, notice.uri)
                            clipData = ClipData.newRawUri("image", notice.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = Intent.createChooser(
                            sendIntent,
                            resources.getString(R.string.image_share_chooser),
                        ).apply {
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(chooser) }
                    }

                    is ShareNotice.Failure -> snackbarHostState.showSnackbar(
                        resources.getString(R.string.image_share_failed, notice.message),
                    )
                }

                // 历史列表不发起 resubmit；该事件由详情页处理。
                is HistoryEvent.Resubmit -> Unit

            }
        }
    }

    val readOnlyNoticeTemplate = stringResource(R.string.history_host_readonly_notice)
    val activeHost = remember(state.hosts) { state.hosts.firstOrNull { it.active } }
    val activeServerIds = remember(activeHost) { activeHost?.serverIds.orEmpty() }
    val (hostByServerId, hostDisplayNames) = remember(state.hosts) {
        HistoryHostBuilder.buildHostMaps(state.hosts)
    }
    val hostSimpleName: (String) -> String = { serverId ->
        hostByServerId[serverId]?.name ?: serverId.take(8)
    }
    val hostDisplayName: (String) -> String = { serverId ->
        hostDisplayNames[serverId] ?: serverId.take(8)
    }
    val activeHostName = activeHost?.name ?: hostSimpleName(state.activeServerId)
    val isOperable: (String) -> Boolean = { serverId ->
        serverId.ifBlank { ServerConfigStore.DEFAULT_SERVER_ID } in activeServerIds
    }
    val notifyReadOnly: (String) -> Unit = { serverId ->
        scope.launch {
            snackbarHostState.showSnackbar(
                String.format(readOnlyNoticeTemplate, hostSimpleName(serverId)),
            )
        }
    }

    LaunchedEffect(state.activeServerId, state.selectedHostId) {
        selectionMode = false
        selectedIds = emptySet()
    }
    LaunchedEffect(selectionMode) {
        onSelectionModeChange(selectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
    }

    LaunchedEffect(lifecycleOwner, state.connection) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (state.connection == ComfyConnectionState.Unconfigured) {
                return@repeatOnLifecycle
            }
            delay(250)
            while (isActive) {
                viewModel.refreshSilently()
                delay(10_000)
            }
        }
    }

    val selectedHost = remember(state.hosts, state.selectedHostId) {
        state.hosts.firstOrNull { it.id == state.selectedHostId }
    }
    // 先按主机组筛选，再按成图/草稿筛选。
    val hostFilteredEntries = remember(state.entries, selectedHost) {
        if (selectedHost == null) {
            state.entries
        } else {
            state.entries.filter { it.serverId in selectedHost.serverIds }
        }
    }
    val tasksById = remember(state.tasks) {
        state.tasks.associateBy { it.promptId }
    }
    val favoriteCount = remember(hostFilteredEntries, state.favoritePromptIds) {
        hostFilteredEntries.count { it.promptId in state.favoritePromptIds }
    }
    val filteredEntries = remember(
        hostFilteredEntries,
        tasksById,
        state.filter,
        state.favoritePromptIds,
        state.searchQuery,
    ) {
        HistorySearchPolicy.filterEntries(
            entries = hostFilteredEntries,
            tasksById = tasksById,
            filter = state.filter,
            favoriteIds = state.favoritePromptIds,
            query = state.searchQuery,
        )
    }
    val showTempImages = HistoryVisibilityPolicy.effectiveShowTemp(
        filter = state.filter,
        globalShowTemp = state.showTempPreviews,
    )
    val tempSwitchEnabled = HistoryVisibilityPolicy.isTempSwitchEnabled(state.filter)
    val showHostBadge = HistoryVisibilityPolicy.shouldShowHostBadge(
        hostCount = state.hosts.size,
        selectedHostId = state.selectedHostId,
    )
    val activeHostEntries = remember(state.entries, activeServerIds) {
        state.entries.filter { isOperable(it.serverId) }
    }
    val selectableEntries = remember(filteredEntries, activeServerIds) {
        filteredEntries.filter { isOperable(it.serverId) }
    }
    val selectableIds = remember(selectableEntries) {
        selectableEntries.map { it.promptId }.toSet()
    }

    LaunchedEffect(selectableIds) {
        selectedIds = HistorySelectionPolicy.prune(selectedIds, selectableIds)
        if (selectionMode && selectableIds.isEmpty()) {
            selectionMode = false
        }
    }

    val openLightboxForImage: (HistoryEntry, HistoryImage) -> Unit = { entry, image ->
        lightboxSession = HistoryLightboxPolicy.buildSession(
            entries = filteredEntries,
            showTempImages = showTempImages,
            targetEntry = entry,
            targetImage = image,
        )
    }
    val openLightbox: (HistoryEntry, Int) -> Unit = { entry, index ->
        entry.visibleImages(showTempImages).getOrNull(index)?.let { openLightboxForImage(entry, it) }
    }
    val enterSelection: (HistoryEntry) -> Unit = { entry ->
        if (!isOperable(entry.serverId)) {
            notifyReadOnly(entry.serverId)
        } else if (!selectionMode) {
            selectionMode = true
            selectedIds = setOf(entry.promptId)
        }
    }
    val toggleSelection: (HistoryEntry) -> Unit = { entry ->
        if (!isOperable(entry.serverId)) {
            notifyReadOnly(entry.serverId)
        } else {
            selectedIds = HistorySelectionPolicy.toggle(
                selected = selectedIds,
                promptId = entry.promptId,
                selectable = selectableIds,
            )
        }
    }
    val openDetail: (HistoryEntry) -> Unit = { entry ->
        if (!isOperable(entry.serverId)) {
            notifyReadOnly(entry.serverId)
        } else {
            onOpenDetail(entry.promptId)
        }
    }
    val refillWorkflow: (TaskRecord) -> Unit = { task ->
        if (!isOperable(task.serverId)) {
            notifyReadOnly(task.serverId)
        } else {
            viewModel.refillWorkflow(task) { result ->
                result.fold(
                    onSuccess = { templateId ->
                        onOpenWorkflow(templateId)
                    },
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
    }
    val askNekoI: (HistoryEntry) -> Unit = { entry ->
        if (!isOperable(entry.serverId)) {
            notifyReadOnly(entry.serverId)
        } else {
            activeSheetEntry = null
            onAskNekoI(entry.promptId)
        }
    }

    val canClearHistory = activeHostEntries.isNotEmpty()
    val canLoadMore = selectedHost == null || selectedHost.active
    val searchDescription = stringResource(R.string.history_search_action)
    val refreshDescription = stringResource(R.string.history_refresh)
    val moreDescription = stringResource(R.string.history_more_actions)
    val batchSelectLabel = stringResource(R.string.history_batch_select)
    val clearAllLabel = stringResource(R.string.history_clear_current)
    val exportDescription = stringResource(R.string.history_export_selected)
    val deleteDescription = stringResource(R.string.history_delete_selected)
    val doneLabel = stringResource(R.string.history_select_done)
    val doneDescription = stringResource(R.string.history_select_done_desc)
    val allSelected = HistorySelectionPolicy.allSelected(selectedIds, selectableIds)
    val selectAllDescription = stringResource(
        if (allSelected) R.string.history_deselect_all else R.string.history_select_all,
    )
    val searchActiveTint = MaterialTheme.colorScheme.primary
    val deleteTint = if (selectedIds.isNotEmpty()) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    val nextViewMode = when (state.viewMode) {
        HistoryViewMode.TIMELINE -> HistoryViewMode.GRID
        HistoryViewMode.GRID -> HistoryViewMode.COMPACT
        HistoryViewMode.COMPACT -> HistoryViewMode.TIMELINE
    }
    val viewSwitchIcon = when (nextViewMode) {
        HistoryViewMode.TIMELINE -> NekoIcons.Timeline
        HistoryViewMode.GRID -> NekoIcons.GridView
        HistoryViewMode.COMPACT -> NekoIcons.ViewCompact
    }
    val viewSwitchDescription = stringResource(
        when (nextViewMode) {
            HistoryViewMode.TIMELINE -> R.string.history_view_timeline
            HistoryViewMode.GRID -> R.string.history_view_grid
            HistoryViewMode.COMPACT -> R.string.history_view_compact
        },
    )
    val searchActive = searchVisible || state.searchQuery.isNotBlank()
    DisposableEffect(
        selectionMode,
        selectedIds,
        filteredEntries,
        selectableEntries,
        state.exporting,
        state.deletingPromptIds,
        showTempImages,
        canClearHistory,
        state.refreshing,
        state.viewMode,
        viewSwitchDescription,
        searchActive,
    ) {
        val actions = buildHistoryTopBarActions(
            selectionMode = selectionMode,
            allSelected = allSelected,
            selectedIds = selectedIds,
            exporting = state.exporting,
            deleting = state.deletingPromptIds.isNotEmpty(),
            refreshing = state.refreshing,
            searchActive = searchActive,
            selectableNotEmpty = selectableEntries.isNotEmpty(),
            canClearHistory = canClearHistory,
            viewSwitchIcon = viewSwitchIcon,
            viewSwitchDescription = viewSwitchDescription,
            searchDescription = searchDescription,
            refreshDescription = refreshDescription,
            moreDescription = moreDescription,
            batchSelectLabel = batchSelectLabel,
            clearAllLabel = clearAllLabel,
            selectAllDescription = selectAllDescription,
            exportDescription = exportDescription,
            deleteDescription = deleteDescription,
            deleteTint = deleteTint,
            searchActiveTint = searchActiveTint,
            doneLabel = doneLabel,
            doneDescription = doneDescription,
            onToggleAll = {
                selectedIds = HistorySelectionPolicy.toggleAll(
                    selected = selectedIds,
                    selectable = selectableIds,
                )
            },
            onExport = {
                val selectedImages = filteredEntries
                    .filter { it.promptId in selectedIds }
                    .flatMap { it.visibleImages(showTempImages) }
                viewModel.exportImages(selectedImages) { success, _ ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            String.format(exportResultTemplate, success),
                        )
                    }
                }
            },
            onDeleteSelected = { showBatchDeleteConfirm = true },
            onDoneSelection = {
                selectionMode = false
                selectedIds = emptySet()
            },
            onSwitchView = { viewModel.setViewMode(nextViewMode) },
            onToggleSearch = {
                if (searchVisible) {
                    searchVisible = false
                    viewModel.setSearchQuery("")
                } else {
                    searchVisible = true
                }
            },
            onRefresh = viewModel::refresh,
            onStartSelection = {
                selectionMode = true
                selectedIds = emptySet()
            },
            onRequestClear = { showClearConfirm = true },
        )
        onTopBarIconActionsChange(actions)
        onDispose { onTopBarIconActionsChange(emptyList()) }
    }

    val snackbarLayer = HistorySnackbarLayerPolicy.activeLayer(
        hasActionSheet = actionTarget != null,
        hasLightbox = lightboxSession != null,
        hasDetailSheet = activeSheetEntry != null,
    )
    var previousSnackbarLayer by remember { mutableStateOf(snackbarLayer) }
    LaunchedEffect(snackbarLayer) {
        if (HistorySnackbarLayerPolicy.shouldDismissOnTransition(previousSnackbarLayer, snackbarLayer)) {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
        previousSnackbarLayer = snackbarLayer
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 极简画廊流：Sub-header 只保留一行通透的筛选胶囊
            HistorySubHeader(
                filter = state.filter,
                totalCount = hostFilteredEntries.size,
                favoriteCount = favoriteCount,
                selectedCount = if (selectionMode) selectedIds.size else null,
                hosts = state.hosts,
                selectedHostId = state.selectedHostId,
                showTempPreviews = showTempImages,
                tempSwitchEnabled = tempSwitchEnabled,
                onHostChange = viewModel::setHostFilter,
                onFilterChange = viewModel::setFilter,
                onShowTempChange = viewModel::setShowTempPreviews,
            )
            if (searchVisible || state.searchQuery.isNotEmpty()) {
                HistorySearchBar(
                    query = state.searchQuery,
                    onQueryChange = viewModel::setSearchQuery,
                    onClose = {
                        searchVisible = false
                        viewModel.setSearchQuery("")
                    },
                )
            }

            val errorMessage = state.error?.asString()
            val connectionStatus = NekoStatusMapper.connection(
                state = state.connection,
                hasError = state.error != null,
            )
            val statusNotice = when {
                connectionStatus == NekoConnectionStatus.UNCONFIGURED ->
                    stringResource(R.string.history_config_invalid)
                connectionStatus == NekoConnectionStatus.ERROR ->
                    stringResource(R.string.history_error, errorMessage.orEmpty())
                connectionStatus != NekoConnectionStatus.ONLINE ->
                    stringResource(R.string.history_stale)
                else -> null
            }
            if (statusNotice != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = statusNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 2,
                    )
                }
            }

            val selectedInactiveHost = selectedHost != null && !selectedHost.active
            if (selectedInactiveHost) {
                Text(
                    text = stringResource(
                        R.string.history_host_filter_readonly,
                        activeHostName,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.weight(1f),
            ) {
            if (filteredEntries.isEmpty()) {
                val (emptyTitle, emptySubtitle) = when {
                    state.searchQuery.isNotBlank() ->
                        stringResource(R.string.history_search_empty) to
                            stringResource(R.string.history_search_hint)
                    state.filter == HistoryFilter.FAVORITES ->
                        stringResource(R.string.history_favorites_empty) to
                            stringResource(R.string.history_empty_desc)
                    else ->
                        stringResource(R.string.history_empty) to
                            stringResource(R.string.history_empty_desc)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item {
                        EmptyHistory(
                            loading = state.refreshing,
                            emptyTitle = emptyTitle,
                            emptySubtitle = emptySubtitle,
                        )
                    }
                }
            } else {
                key(state.selectedHostId, state.filter) {
                    when (state.viewMode) {
                        HistoryViewMode.TIMELINE -> {
                            TimelineBatchView(
                                entries = filteredEntries,
                                tasksById = tasksById,
                                hostNames = hostDisplayNames,
                                activeServerIds = activeServerIds,
                                favoritePromptIds = state.favoritePromptIds,
                                showTempPreviews = showTempImages,
                                selectionMode = selectionMode,
                                selectedIds = selectedIds,
                                onToggleSelect = toggleSelection,
                                onLongClick = enterSelection,
                                onOpenSheet = { entry, imageIndex ->
                                    activeSheetEntry = entry to imageIndex
                                },
                                onOpenLightbox = openLightbox,
                                onOpenDetail = openDetail,
                                onRefillWorkflow = refillWorkflow,
                                hasMore = state.hasMoreHistory && canLoadMore,
                                loadingMore = state.loadingMoreHistory && canLoadMore,
                                onLoadMore = viewModel::loadMoreHistory,
                            )
                        }

                        HistoryViewMode.GRID -> {
                            GalleryGridView(
                                entries = filteredEntries,
                                tasksById = tasksById,
                                hostNames = hostDisplayNames,
                                activeServerIds = activeServerIds,
                                favoritePromptIds = state.favoritePromptIds,
                                showHostBadge = showHostBadge,
                                showTempPreviews = showTempImages,
                                selectionMode = selectionMode,
                                selectedIds = selectedIds,
                                selectableIds = selectableIds,
                                onEnterSelection = enterSelection,
                                onToggleSelect = toggleSelection,
                                onUpdateSelectedIds = { selectedIds = it },
                                onReadOnlyNotify = notifyReadOnly,
                                onOpenSheet = { entry, imageIndex ->
                                    activeSheetEntry = entry to imageIndex
                                },
                                onOpenLightbox = openLightbox,
                                hasMore = state.hasMoreHistory && canLoadMore,
                                loadingMore = state.loadingMoreHistory && canLoadMore,
                                onLoadMore = viewModel::loadMoreHistory,
                            )
                        }

                        HistoryViewMode.COMPACT -> {
                            CompactAlbumView(
                                entries = filteredEntries,
                                hostNames = hostDisplayNames,
                                activeServerIds = activeServerIds,
                                favoritePromptIds = state.favoritePromptIds,
                                showHostBadge = showHostBadge,
                                showTempPreviews = showTempImages,
                                selectionMode = selectionMode,
                                selectedIds = selectedIds,
                                selectableIds = selectableIds,
                                onEnterSelection = enterSelection,
                                onToggleSelect = toggleSelection,
                                onUpdateSelectedIds = { selectedIds = it },
                                onReadOnlyNotify = notifyReadOnly,
                                onOpenLightbox = openLightbox,
                                hasMore = state.hasMoreHistory && canLoadMore,
                                loadingMore = state.loadingMoreHistory && canLoadMore,
                                onLoadMore = viewModel::loadMoreHistory,
                            )
                        }
                    }
                }
            }
            }
        }

        if (snackbarLayer == HistorySnackbarLayer.SCREEN) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            )
        }
    }

    // ModalBottomSheet Parameter Drawer
    activeSheetEntry?.let { (entry, imgIndex) ->
        val task = tasksById[entry.promptId]
        val images = entry.visibleImages(showTempImages)
        val selectedImage = images.getOrNull(imgIndex) ?: images.firstOrNull()

        ModalBottomSheet(
            onDismissRequest = { activeSheetEntry = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = NekoShape.largeRadius, topEnd = NekoShape.largeRadius),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            HistoryDetailDrawerContent(
                entry = entry,
                task = task,
                image = selectedImage,
                hostName = hostDisplayName(entry.serverId),
                isActiveHost = isOperable(entry.serverId),
                snackbarHostState = snackbarHostState.takeIf { snackbarLayer == HistorySnackbarLayer.DETAIL_SHEET },
                onSaveImage = viewModel::saveImage,
                onImageClick = { image -> openLightboxForImage(entry, image) },
                onImageLongPress = { image -> actionTarget = entry to image },
                onRefillWorkflow = { t ->
                    activeSheetEntry = null
                    refillWorkflow(t)
                },
                onOpenFullDetail = {
                    activeSheetEntry = null
                    openDetail(entry)
                },
                onAskNekoI = { askNekoI(entry) },
                onCopyPrompt = { text ->
                    copyPromptToClipboard(context, text, scope, snackbarHostState, promptCopiedMessage)
                },
            )
        }
    }

    lightboxSession?.let { session ->
        HistoryLightboxDialog(
            session = session,
            savingImageUrl = state.savingImageUrl,
            sharingImageUrl = state.sharingImageUrl,
            recentlySavedImageUrl = state.recentlySavedImageUrl,
            snackbarHostState = snackbarHostState.takeIf { snackbarLayer == HistorySnackbarLayer.LIGHTBOX },
            onDismiss = { lightboxSession = null },
            onSaveImage = viewModel::saveImage,
            onShareImage = viewModel::shareImage,
            onSendToWorkflow = openSendWorkflow,
            favoritePromptIds = state.favoritePromptIds,
            onToggleFavorite = { entry -> viewModel.toggleFavorite(entry.promptId) },
            onMore = { item -> actionTarget = item.entry to item.image },
        )
    }

    actionTarget?.let { (entry, image) ->
        val task = tasksById[entry.promptId]
        val promptText = HistoryMetadataExtractor.extract(task, entry).prompt
            ?: HistoryMetadataExtractor.extractPrompt(task, null).orEmpty()
        HistoryImageActionSheet(
            onDismiss = { actionTarget = null },
            canDelete = isOperable(entry.serverId),
            isFavorite = entry.promptId in state.favoritePromptIds,
            snackbarHostState = snackbarHostState.takeIf { snackbarLayer == HistorySnackbarLayer.ACTION_SHEET },
            onSaveImage = { actionTarget = null; viewModel.saveImage(image) },
            onShareImage = { actionTarget = null; viewModel.shareImage(image) },
            onSendToWorkflow = {
                actionTarget = null
                openSendWorkflow(image)
            },
            onToggleFavorite = { viewModel.toggleFavorite(entry.promptId) },
            onCopyPrompt = {
                actionTarget = null
                if (promptText.isNotBlank()) {
                    copyPromptToClipboard(context, promptText, scope, snackbarHostState, promptCopiedMessage)
                }
            },
            onDelete = {
                actionTarget = null; activeSheetEntry = null; lightboxSession = null
                pendingDeletePromptId = entry.promptId
            },
        )
    }

    sendWorkflowImage?.let { image ->
        HistorySendToWorkflowSheet(
            image = image,
            targets = sendWorkflowTargets,
            onSelectTarget = { target ->
                sendWorkflowImage = null
                activeSheetEntry = null
                lightboxSession = null
                viewModel.sendImageToWorkflow(target, image, onOpenWorkflow)
            },
            onDismiss = { sendWorkflowImage = null },
        )
    }

    HistoryConfirmDialogs(
        pendingDeletePromptId = pendingDeletePromptId,
        onConfirmDeleteSingle = { promptId ->
            pendingDeletePromptId = null
            viewModel.deleteHistory(promptId)
        },
        onDismissDeleteSingle = { pendingDeletePromptId = null },
        showClearConfirm = showClearConfirm,
        activeHostName = activeHostName,
        onConfirmClear = {
            showClearConfirm = false
            selectionMode = false
            selectedIds = emptySet()
            viewModel.clearHistory()
        },
        onDismissClear = { showClearConfirm = false },
        showBatchDeleteConfirm = showBatchDeleteConfirm,
        selectedCount = selectedIds.size,
        onConfirmBatchDelete = {
            val ids = selectedIds
            showBatchDeleteConfirm = false
            selectionMode = false
            selectedIds = emptySet()
            viewModel.deleteHistory(ids)
        },
        onDismissBatchDelete = { showBatchDeleteConfirm = false },
    )
}
