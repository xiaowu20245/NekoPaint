package io.github.xiaowu20245.nekopaint.feature.history

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.common.toNekoMessage
import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigStore
import io.github.xiaowu20245.nekopaint.core.model.ArchivedServer
import io.github.xiaowu20245.nekopaint.core.datastore.SettingsStore
import io.github.xiaowu20245.nekopaint.core.model.ServerProfile
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyConnectionState
import io.github.xiaowu20245.nekopaint.core.workflow.ImageWorkflowTarget
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowImageSendPolicy
import io.github.xiaowu20245.nekopaint.data.repository.HistoryFavoritesStore
import io.github.xiaowu20245.nekopaint.data.repository.HistoryStore
import io.github.xiaowu20245.nekopaint.data.repository.ImageSaver
import io.github.xiaowu20245.nekopaint.data.repository.ImageShareManager
import io.github.xiaowu20245.nekopaint.data.repository.PendingWorkflowRefillStore
import io.github.xiaowu20245.nekopaint.data.repository.TaskManager
import io.github.xiaowu20245.nekopaint.data.repository.TaskStore
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowRepository
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowSubmitResult
import io.github.xiaowu20245.nekopaint.data.repository.dedupeHistoryByPrompt
import io.github.xiaowu20245.nekopaint.data.repository.dedupeTasksByPrompt
import io.github.xiaowu20245.nekopaint.data.repository.mergeHistoryArchives
import io.github.xiaowu20245.nekopaint.data.repository.mergeTaskArchives
import io.github.xiaowu20245.nekopaint.data.repository.sameEndpointServerIds
import io.github.xiaowu20245.nekopaint.di.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface HistoryNotice {
    data class Success(
        val promptId: String,
        val warning: NekoMessage? = null,
    ) : HistoryNotice
    data object NoServer : HistoryNotice
    data class Error(val message: NekoMessage) : HistoryNotice
    data class Unknown(
        val promptId: String,
        val message: NekoMessage,
    ) : HistoryNotice
}

internal fun historyNoticeFor(result: WorkflowSubmitResult): HistoryNotice = when (result) {
    is WorkflowSubmitResult.Success -> HistoryNotice.Success(
        promptId = result.promptId,
        warning = result.localRecordWarning,
    )
    WorkflowSubmitResult.NoServer -> HistoryNotice.NoServer
    is WorkflowSubmitResult.Validation -> HistoryNotice.Error(result.summary)
    is WorkflowSubmitResult.Unknown -> HistoryNotice.Unknown(result.promptId, result.message)
    is WorkflowSubmitResult.Error -> HistoryNotice.Error(result.message)
}

sealed interface SaveNotice {
    data class Success(val uri: Uri, val displayName: String) : SaveNotice
    data class Failure(val message: String) : SaveNotice
    data object Cooldown : SaveNotice
}

sealed interface ShareNotice {
    data class Success(val uri: Uri, val mimeType: String, val displayName: String) : ShareNotice
    data class Failure(val message: String) : ShareNotice
}

sealed interface HistoryEditNotice {
    data object Deleted : HistoryEditNotice
    data object Cleared : HistoryEditNotice
    data class Error(val message: NekoMessage) : HistoryEditNotice
}

/**
 * 历史页一次性事件。
 *
 * 通过 [HistoryViewModel.events] 按到达顺序排队消费；每个事件只交付给一个收集者，
 * 适用于“操作完成 -> 当前页面处理 Snackbar/跳转”的场景。
 */
sealed interface HistoryEvent {
    data class Resubmit(val notice: HistoryNotice) : HistoryEvent
    data class Save(val notice: SaveNotice) : HistoryEvent
    data class Share(val notice: ShareNotice) : HistoryEvent
    data class Edit(val notice: HistoryEditNotice) : HistoryEvent
}

enum class HistoryViewMode {
    TIMELINE,
    GRID,
    COMPACT,
}

enum class HistoryFilter {
    ALL,
    OUTPUTS,
    TEMP,
    FAVORITES,
}

data class HistoryHost(
    val id: String,
    val name: String,
    val active: Boolean,
    val serverIds: Set<String> = emptySet(),
    val aliasNames: List<String> = listOf(name),
    val aliasCount: Int = 1,
)

data class HistoryUiState(
    val entries: List<HistoryEntry> = emptyList(),
    val tasks: List<TaskRecord> = emptyList(),
    val hosts: List<HistoryHost> = emptyList(),
    val activeServerId: String = ServerConfigStore.DEFAULT_SERVER_ID,
    val selectedHostId: String? = null,
    val connection: ComfyConnectionState = ComfyConnectionState.Offline,
    val error: NekoMessage? = null,
    val refreshing: Boolean = false,
    val resubmitting: Boolean = false,
    val savingImageUrl: String? = null,
    val recentlySavedImageUrl: String? = null,
    val sharingImageUrl: String? = null,
    val showTempPreviews: Boolean = false,
    val hasMoreHistory: Boolean = false,
    val loadingMoreHistory: Boolean = false,
    val deletingPromptIds: Set<String> = emptySet(),
    val clearingHistory: Boolean = false,
    val viewMode: HistoryViewMode = HistoryViewMode.TIMELINE,
    val filter: HistoryFilter = HistoryFilter.ALL,
    val searchQuery: String = "",
    val favoritePromptIds: Set<String> = emptySet(),
    val exporting: Boolean = false,
)

class HistoryViewModel(
    private val taskManager: TaskManager,
    private val taskStore: TaskStore,
    private val historyStore: HistoryStore,
    private val serverConfigStore: ServerConfigStore,
    private val workflowRepository: WorkflowRepository,
    private val pendingRefillStore: PendingWorkflowRefillStore,
    private val imageSaver: ImageSaver,
    private val imageShareManager: ImageShareManager,
    private val settingsStore: SettingsStore,
    private val historyFavoritesStore: HistoryFavoritesStore? = null,
) : ViewModel() {

    private val archivedEntries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    private val archivedTasks = MutableStateFlow<List<TaskRecord>>(emptyList())

    private val liveState = combine(
        taskManager.history,
        taskManager.tasks,
        taskManager.connection,
    ) { entries, tasks, connection ->
        Triple(entries, tasks, connection)
    }

    private val archiveState = combine(archivedEntries, archivedTasks) { entries, tasks ->
        entries to tasks
    }

    private val serverState = combine(
        serverConfigStore.servers,
        serverConfigStore.activeServerId,
        serverConfigStore.archivedServers,
    ) { servers, activeId, archived ->
        ServerState(
            servers = servers,
            archived = archived,
            activeId = activeId
                ?: servers.firstOrNull()?.id
                ?: ServerConfigStore.DEFAULT_SERVER_ID,
        )
    }

    private val base = combine(liveState, archiveState, serverState) { live, archive, servers ->
        val (liveEntries, liveTasks, connection) = live
        val mergedEntries = mergeHistoryArchives(
            archived = archive.first,
            live = liveEntries,
        ).map { it.withHostId() }
        val mergedTasks = mergeTaskArchives(
            archived = archive.second,
            live = liveTasks,
        ).map { it.withHostId() }
        HistoryUiState(
            entries = dedupeHistoryByPrompt(mergedEntries, servers.activeId),
            tasks = dedupeTasksByPrompt(mergedTasks, servers.activeId),
            connection = connection,
        )
    }

    private val resubmitState = MutableStateFlow(ResubmitState())
    private val saveState = MutableStateFlow(SaveState())
    private val saveCooldownGate = ImageSaveCooldownGate()
    private var saveCooldownResetJob: Job? = null
    private val shareState = MutableStateFlow(ShareState())

    private val operationState = combine(
        resubmitState,
        saveState,
        shareState,
    ) { resubmit, save, share ->
        OperationState(resubmit = resubmit, save = save, share = share)
    }

    private val runtimeState = combine(
        taskManager.historyError,
        taskManager.refreshing,
        taskManager.hasMoreHistory,
        taskManager.loadingMoreHistory,
    ) { error, refreshing, hasMore, loadingMore ->
        RuntimeState(
            error = error,
            refreshing = refreshing,
            hasMore = hasMore,
            loadingMore = loadingMore,
        )
    }

    private val editState = MutableStateFlow(EditState())
    private val customViewState = MutableStateFlow(CustomViewState())
    private val eventChannel = Channel<HistoryEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    private val combinedEditState = combine(editState, customViewState) { edit, custom ->
        edit to custom
    }

    private val controlsState = combine(
        runtimeState,
        operationState,
        combinedEditState,
    ) { runtime, operation, editAndCustom ->
        ControlsState(
            runtime = runtime,
            operation = operation,
            edit = editAndCustom.first,
            custom = editAndCustom.second,
        )
    }

    private val favoritesFlow =
        historyFavoritesStore?.favorites ?: MutableStateFlow(emptySet())

    val uiState: StateFlow<HistoryUiState> = combine(
        base,
        controlsState,
        settingsStore.showTempPreviews,
        serverState,
        favoritesFlow,
    ) { state, controls, showTempPreviews, servers, favorites ->
        val runtime = controls.runtime
        val operation = controls.operation
        val edit = controls.edit
        val custom = controls.custom
        val hosts = HistoryHostBuilder.build(
            servers = servers.servers,
            archivedServers = servers.archived,
            activeId = servers.activeId,
            entries = state.entries,
            tasks = state.tasks,
        )
        state.copy(
            hosts = hosts,
            activeServerId = servers.activeId,
            selectedHostId = custom.selectedHostId
                ?.takeIf { id -> hosts.any { it.id == id } },
            error = runtime.error,
            refreshing = runtime.refreshing,
            resubmitting = operation.resubmit.submitting,
            savingImageUrl = operation.save.savingUrl,
            recentlySavedImageUrl = operation.save.recentlySavedUrl,
            sharingImageUrl = operation.share.sharingUrl,
            showTempPreviews = showTempPreviews,
            hasMoreHistory = runtime.hasMore,
            loadingMoreHistory = runtime.loadingMore,
            deletingPromptIds = edit.deletingPromptIds,
            clearingHistory = edit.clearing,
            viewMode = custom.viewMode,
            filter = custom.filter,
            searchQuery = custom.searchQuery,
            favoritePromptIds = favorites,
            exporting = custom.exporting,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState(),
    )

    init {
        taskManager.refresh()
        refreshArchive()
        viewModelScope.launch { historyFavoritesStore?.ensureLoaded() }
        viewModelScope.launch {
            combine(
                serverConfigStore.activeServerId,
                serverConfigStore.servers,
            ) { activeId, servers ->
                activeId to servers.map { it.id to it.endpointKey }
            }
                .distinctUntilChanged()
                .collect { refreshArchive() }
        }
    }

    fun setHostFilter(hostId: String?) {
        customViewState.value = customViewState.value.copy(selectedHostId = hostId)
    }

    private fun refreshArchive() {
        viewModelScope.launch {
            archivedEntries.value = runCatching { historyStore.loadAll() }
                .getOrDefault(emptyList())
            archivedTasks.value = runCatching { taskStore.listAll() }
                .getOrDefault(emptyList())
        }
    }

    private fun HistoryEntry.withHostId(): HistoryEntry =
        if (serverId.isBlank()) copy(serverId = ServerConfigStore.DEFAULT_SERVER_ID) else this

    private fun TaskRecord.withHostId(): TaskRecord =
        if (serverId.isBlank()) copy(serverId = ServerConfigStore.DEFAULT_SERVER_ID) else this

    fun refresh() = taskManager.refresh()

    fun refreshSilently() = taskManager.refreshSilently()

    fun resubmit(task: TaskRecord) {
        if (resubmitState.value.submitting) return
        resubmitState.value = ResubmitState(submitting = true)
        viewModelScope.launch {
            val result = workflowRepository.resubmit(task)
            val notice = historyNoticeFor(result)
            resubmitState.value = ResubmitState(submitting = false)
            eventChannel.trySend(HistoryEvent.Resubmit(notice))
            if (result is WorkflowSubmitResult.Success ||
                result is WorkflowSubmitResult.Unknown
            ) {
                taskManager.refreshSilently()
            }
        }
    }

    fun saveImage(image: HistoryImage) {
        if (saveState.value.savingUrl != null) return
        val url = image.url
        if (url.isNullOrBlank()) {
            eventChannel.trySend(HistoryEvent.Save(SaveNotice.Failure("图片地址无效")))
            return
        }
        if (saveCooldownGate.remainingMs(url) > 0L) {
            eventChannel.trySend(HistoryEvent.Save(SaveNotice.Cooldown))
            return
        }
        saveState.value = saveState.value.copy(savingUrl = url)
        viewModelScope.launch {
            val result = imageSaver.save(url, image.filename)
            if (result.isSuccess) {
                saveCooldownGate.recordSuccess(url)
                saveState.value = SaveState(savingUrl = null, recentlySavedUrl = url)
                saveCooldownResetJob?.cancel()
                saveCooldownResetJob = viewModelScope.launch {
                    delay(ImageSaveCooldownGate.DEFAULT_PER_IMAGE_COOLDOWN_MS)
                    if (saveState.value.recentlySavedUrl == url) {
                        saveState.value = saveState.value.copy(recentlySavedUrl = null)
                    }
                }
            } else {
                saveState.value = saveState.value.copy(savingUrl = null)
            }
            eventChannel.trySend(HistoryEvent.Save(
                result.fold(
                    onSuccess = { SaveNotice.Success(it.uri, it.displayName) },
                    onFailure = { SaveNotice.Failure(it.message ?: "保存失败") },
                ),
            ))
        }
    }

    fun shareImage(image: HistoryImage) {
        if (shareState.value.sharingUrl != null) return
        val url = image.url
        if (url.isNullOrBlank()) {
            eventChannel.trySend(HistoryEvent.Share(ShareNotice.Failure("图片地址无效")))
            return
        }
        shareState.value = ShareState(sharingUrl = url)
        viewModelScope.launch {
            val result = imageShareManager.share(url, image.filename)
            shareState.value = ShareState()
            eventChannel.trySend(HistoryEvent.Share(
                result.fold(
                    onSuccess = {
                        ShareNotice.Success(it.uri, it.mimeType, it.displayName)
                    },
                    onFailure = { ShareNotice.Failure(it.message ?: "分享准备失败") },
                ),
            ))
        }
    }

    fun setShowTempPreviews(value: Boolean) {
        viewModelScope.launch {
            settingsStore.setShowTempPreviews(value)
        }
    }

    fun loadMoreHistory() {
        taskManager.loadMoreHistory()
    }

    fun deleteHistory(promptId: String) {
        deleteHistory(setOf(promptId))
    }

    fun deleteHistory(promptIds: Set<String>) {
        if (promptIds.isEmpty() || editState.value.deletingPromptIds.isNotEmpty()) return
        viewModelScope.launch {
            val activeServerIds = activeHostServerIds()
            val activeServerId = serverConfigStore.activeServerId.first()
                ?: ServerConfigStore.DEFAULT_SERVER_ID
            // 同一地址的多个配置共享同一个远端历史；允许删除其中任一配置归档过的记录。
            val targetPromptIds = buildSet {
                taskManager.history.value.mapTo(this) { it.promptId }
                archivedEntries.value
                    .filter { it.serverId.ifBlank { ServerConfigStore.DEFAULT_SERVER_ID } in activeServerIds }
                    .mapTo(this) { it.promptId }
            }
            val deletable = promptIds intersect targetPromptIds
            if (deletable.isEmpty()) {
                eventChannel.trySend(HistoryEvent.Edit(
                    HistoryEditNotice.Error(
                        NekoMessage(NekoMessageKey.HISTORY_DELETE_CURRENT_HOST),
                    ),
                ))
                return@launch
            }
            editState.value = editState.value.copy(deletingPromptIds = deletable)
            val result = taskManager.deleteHistory(deletable)
            val notice = result.fold(
                    onSuccess = {
                        val archivedSnapshot = archivedEntries.value
                        archivedEntries.update { entries ->
                            entries.filterNot {
                                it.serverId.ifBlank { ServerConfigStore.DEFAULT_SERVER_ID } in
                                    activeServerIds && it.promptId in deletable
                            }
                        }
                        // 活跃主机由 TaskManager 写盘；其他同地址别名同步清理本地归档。
                        activeServerIds
                            .filter { it != activeServerId }
                            .forEach { serverId ->
                                val remaining = archivedSnapshot.filter {
                                    it.serverId.ifBlank { ServerConfigStore.DEFAULT_SERVER_ID } ==
                                        serverId && it.promptId !in deletable
                                }
                                runCatching { historyStore.save(serverId, remaining) }
                            }
                        refreshArchive()
                        viewModelScope.launch { historyFavoritesStore?.removeAll(deletable) }
                        HistoryEditNotice.Deleted
                    },
                    onFailure = {
                        HistoryEditNotice.Error(
                            it.toNekoMessage(NekoMessageKey.HISTORY_DELETE_FAILED),
                        )
                    },
                )
            editState.value = editState.value.copy(deletingPromptIds = emptySet())
            eventChannel.trySend(HistoryEvent.Edit(notice))
        }
    }

    fun clearHistory() {
        if (editState.value.clearing) return
        editState.value = editState.value.copy(clearing = true)
        viewModelScope.launch {
            val activeServerIds = activeHostServerIds()
            val result = taskManager.clearHistory()
            val notice = result.fold(
                    onSuccess = {
                        archivedEntries.update { entries ->
                            entries.filterNot {
                                it.serverId.ifBlank { ServerConfigStore.DEFAULT_SERVER_ID } in
                                    activeServerIds
                            }
                        }
                        // 同一地址的别名配置也清空本地归档，避免清空后旧卡片重新出现。
                        activeServerIds.forEach { serverId ->
                            runCatching { historyStore.save(serverId, emptyList()) }
                        }
                        refreshArchive()
                        HistoryEditNotice.Cleared
                    },
                    onFailure = {
                        HistoryEditNotice.Error(
                            it.toNekoMessage(NekoMessageKey.HISTORY_CLEAR_FAILED),
                        )
                    },
                )
            editState.value = editState.value.copy(clearing = false)
            eventChannel.trySend(HistoryEvent.Edit(notice))
        }
    }

    private suspend fun activeHostServerIds(): Set<String> {
        val servers = runCatching { serverConfigStore.servers.first() }.getOrDefault(emptyList())
        val activeId = runCatching { serverConfigStore.activeServerId.first() }.getOrNull()
            ?: servers.firstOrNull()?.id
            ?: ServerConfigStore.DEFAULT_SERVER_ID
        val activeProfile = servers.firstOrNull { it.id == activeId }
        if (activeProfile == null) return setOf(activeId)
        return sameEndpointServerIds(servers, activeProfile.id)
    }

    fun setViewMode(mode: HistoryViewMode) {
        customViewState.value = customViewState.value.copy(viewMode = mode)
    }

    fun setFilter(filter: HistoryFilter) {
        customViewState.value = customViewState.value.copy(filter = filter)
    }

    fun setSearchQuery(query: String) {
        customViewState.value = customViewState.value.copy(searchQuery = query)
    }

    fun toggleFavorite(promptId: String) {
        viewModelScope.launch { historyFavoritesStore?.toggle(promptId) }
    }

    fun refillWorkflow(task: TaskRecord, onComplete: (Result<String>) -> Unit) {
        if (task.values.isEmpty()) {
            onComplete(Result.failure(IllegalStateException("该记录没有保存参数快照")))
            return
        }
        viewModelScope.launch {
            val template = runCatching { workflowRepository.getTemplate(task.templateId) }.getOrNull()
            if (template == null) {
                onComplete(Result.failure(IllegalStateException("找不到原工作流模板")))
                return@launch
            }
            // 只暂存参数，到详情页由用户确认后保存，避免直接覆盖已保存模板。
            pendingRefillStore.put(
                templateId = template.id,
                values = task.values,
                dynamicLoras = task.dynamicLoras,
                referencePatch = io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferencePatch(
                    task.dynamicReferenceImage,
                ),
            )
            onComplete(Result.success(template.id))
        }
    }

    fun loadImageWorkflowTargets(onResult: (List<ImageWorkflowTarget>) -> Unit) {
        viewModelScope.launch {
            val templates = runCatching { workflowRepository.listTemplates() }
                .getOrDefault(emptyList())
            onResult(WorkflowImageSendPolicy.findCompatibleTargets(templates))
        }
    }

    fun sendImageToWorkflow(
        target: ImageWorkflowTarget,
        image: HistoryImage,
        onReady: (String) -> Unit,
    ) {
        if (image.url.isNullOrBlank()) return
        pendingRefillStore.putImageSend(
            templateId = target.template.id,
            image = image,
            candidateId = target.candidateId,
        )
        onReady(target.template.id)
    }

    fun exportImages(images: List<HistoryImage>, onComplete: (success: Int, failed: Int) -> Unit) {
        if (images.isEmpty() || customViewState.value.exporting) return
        customViewState.value = customViewState.value.copy(exporting = true)
        viewModelScope.launch {
            var successCount = 0
            var failCount = 0
            for (img in images) {
                val url = img.url ?: continue
                val result = imageSaver.save(url, img.filename)
                if (result.isSuccess) successCount++ else failCount++
            }
            customViewState.value = customViewState.value.copy(exporting = false)
            onComplete(successCount, failCount)
        }
    }

    private data class CustomViewState(
        val viewMode: HistoryViewMode = HistoryViewMode.TIMELINE,
        val filter: HistoryFilter = HistoryFilter.ALL,
        val searchQuery: String = "",
        val selectedHostId: String? = null,
        val exporting: Boolean = false,
    )

    private data class ServerState(
        val servers: List<ServerProfile>,
        val archived: List<ArchivedServer>,
        val activeId: String,
    )

    private data class ControlsState(
        val runtime: RuntimeState,
        val operation: OperationState,
        val edit: EditState,
        val custom: CustomViewState,
    )

    private data class ResubmitState(
        val submitting: Boolean = false,
    )

    private data class SaveState(
        val savingUrl: String? = null,
        val recentlySavedUrl: String? = null,
    )

    private data class ShareState(
        val sharingUrl: String? = null,
    )

    private data class OperationState(
        val resubmit: ResubmitState,
        val save: SaveState,
        val share: ShareState,
    )

    private data class RuntimeState(
        val error: NekoMessage? = null,
        val refreshing: Boolean = false,
        val hasMore: Boolean = false,
        val loadingMore: Boolean = false,
    )

    private data class EditState(
        val deletingPromptIds: Set<String> = emptySet(),
        val clearing: Boolean = false,
    )

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HistoryViewModel(
                    taskManager = container.taskManager,
                    taskStore = container.taskStore,
                    historyStore = container.historyStore,
                    serverConfigStore = container.serverConfigStore,
                    workflowRepository = container.workflowRepository,
                    pendingRefillStore = container.pendingWorkflowRefillStore,
                    imageSaver = container.imageSaver,
                    imageShareManager = container.imageShareManager,
                    settingsStore = container.settingsStore,
                    historyFavoritesStore = container.historyFavoritesStore,
                )
            }
        }
    }
}
