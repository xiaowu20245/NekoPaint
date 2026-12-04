package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.common.AppLog
import io.github.xiaowu20245.nekopaint.core.common.NekoException
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.datastore.ClientIdStore
import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigStore
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueSnapshot
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskPreview
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskProgress
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.network.ComfyConnectionState
import io.github.xiaowu20245.nekopaint.core.network.ComfyEvent
import io.github.xiaowu20245.nekopaint.core.network.ComfyWebSocketManager
import io.github.xiaowu20245.nekopaint.core.network.ServerEndpointValidator
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TaskManager(
    private val taskStore: TaskStore,
    private val taskRecordRepository: TaskRecordRepository,
    private val historyStore: HistoryStore,
    private val queueRepository: QueueRepository,
    private val webSocketManager: ComfyWebSocketManager,
    private val clientIdStore: ClientIdStore,
    private val serverConfigStore: ServerConfigStore,
    private val historyAutoSaver: HistoryAutoSaver,
    private val onTaskFinished: (templateName: String?, success: Boolean, promptId: String) -> Unit = { _, _, _ -> },
) {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, throwable ->
            AppLog.w("task manager scope failed", throwable)
        },
    )

    private val _tasks = MutableStateFlow<List<TaskRecord>>(emptyList())
    val tasks: StateFlow<List<TaskRecord>> = _tasks.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, TaskProgress>>(emptyMap())
    val progress: StateFlow<Map<String, TaskProgress>> = _progress.asStateFlow()

    private val _preview = MutableStateFlow<TaskPreview?>(null)
    val preview: StateFlow<TaskPreview?> = _preview.asStateFlow()

    // 每个 prompt 已完成的节点集合，用于计算工作流总进度。
    private val executedNodeIds = mutableMapOf<String, MutableSet<String>>()

    private val _queue = MutableStateFlow<QueueSnapshot?>(null)
    val queue: StateFlow<QueueSnapshot?> = _queue.asStateFlow()

    private val taskProgress = TaskProgressController(
        executedNodeIds = executedNodeIds,
        queue = _queue,
        progress = _progress,
        tasks = _tasks,
        persist = ::persistTask,
    )

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private val _queueRemaining = MutableStateFlow(0)
    val queueRemaining: StateFlow<Int> = _queueRemaining.asStateFlow()

    private val queueStatusVersion = AtomicLong(0L)

    private val taskEvents = TaskEventReducer(
        tasks = _tasks,
        progress = _progress,
        queue = _queue,
        queueRemaining = _queueRemaining,
        executedNodeIds = executedNodeIds,
        progressController = taskProgress,
        updateTask = { promptId, transform -> updateTask(promptId) { transform(it) } },
        onTaskFinished = onTaskFinished,
        refresh = ::refreshSilently,
        onQueueStatus = { queueStatusVersion.incrementAndGet() },
    )

    private val _localClientId = MutableStateFlow<String?>(null)
    val localClientId: StateFlow<String?> = _localClientId.asStateFlow()

    private val _queueError = MutableStateFlow<NekoMessage?>(null)
    val queueError: StateFlow<NekoMessage?> = _queueError.asStateFlow()

    private val _historyError = MutableStateFlow<NekoMessage?>(null)
    val historyError: StateFlow<NekoMessage?> = _historyError.asStateFlow()

    private val _hasMoreHistory = MutableStateFlow(false)
    val hasMoreHistory: StateFlow<Boolean> = _hasMoreHistory.asStateFlow()

    private val _loadingMoreHistory = MutableStateFlow(false)
    val loadingMoreHistory: StateFlow<Boolean> = _loadingMoreHistory.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _actionError = MutableStateFlow<NekoMessage?>(null)
    val actionError: StateFlow<NekoMessage?> = _actionError.asStateFlow()

    val connection: StateFlow<ComfyConnectionState> = webSocketManager.connection

    private val refreshLock = Any()

    // 以下刷新任务状态统一由 refreshLock 保护。
    private var refreshJob: Job? = null
    private var refreshJobSilent = false
    private var refreshPending = false

    private var historyLimit = HISTORY_PAGE_SIZE

    @Volatile
    private var currentSnapshot: ServerIdentitySnapshot? = null

    private val blockedIdentities =
        java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var identityGeneration = 0L

    private val stateMutex = Mutex()
    val taskRecordWriteState: StateFlow<TaskRecordWriteState> = taskRecordRepository.writeState
    private val taskEventCoordinator = TaskRecordEventCoordinator(
        scope = scope,
        repository = taskRecordRepository,
        stateMutex = stateMutex,
        tasks = _tasks,
        currentServerId = { currentSnapshot?.identity?.serverId },
        localClientId = { _localClientId.value },
        queueSnapshot = { _queue.value },
        persist = ::persistTask,
    )
    private val taskPersistenceQueue = TaskPersistenceQueue(
        scope = scope,
        isCurrent = ::isCurrent,
        writer = { serverId, record ->
            taskRecordRepository.upsert(serverId, record).getOrThrow()
        },
        onWriteError = { serverId, record, throwable ->
            AppLog.w("task persist failed: $serverId/${record.promptId}", throwable)
        },
    )

    private val currentIdentity: ServerIdentity?
        get() = currentSnapshot?.identity

    init {
        scope.launch {
            _localClientId.value = runCatching { clientIdStore.getOrCreate() }.getOrNull()
            taskEventCoordinator.flushPendingUpdates()
        }
        scope.launch {
            serverConfigStore.activeServerWithCache
                .collectLatest { (profile, cache) ->
                    val snapshot = profile?.let {
                        ServerIdentitySnapshot(
                            identity = ServerIdentity(it.id, it.endpointKey),
                            config = it.toConfig(),
                        )
                    }
                    val identity = snapshot?.identity
                    if (identity == currentSnapshot?.identity) {
                        var recoveredFromBlock = false
                        stateMutex.withLock {
                            currentSnapshot = snapshot
                            if (identity != null) {
                                val cached = cache[identity.serverId]
                                if (cached == null || cached != identity.endpointKey) {
                                    blockedIdentities += identity.cacheKey()
                                    val message = TaskErrorPolicy.serverBlock(cacheUnknown = true)
                                    _queueError.value = message
                                    _historyError.value = message
                                } else if (blockedIdentities.remove(identity.cacheKey())) {
                                    _queueError.value = null
                                    _historyError.value = null
                                    recoveredFromBlock = true
                                }
                            }
                        }
                        if (recoveredFromBlock) {
                            refreshSilently()
                        }
                        return@collectLatest
                    }
                    taskPersistenceQueue.flush()
                    var blockReason: NekoMessage? = null
                    val generation = stateMutex.withLock {
                        identityGeneration += 1
                        currentSnapshot = snapshot
                        clearIsolationState()
                        if (identity != null) {
                            val persistedEndpoint = cache[identity.serverId]
                            val cacheUnknown = persistedEndpoint == null
                            val cacheMismatch = cacheUnknown || persistedEndpoint != identity.endpointKey
                            if (cacheMismatch) {
                                blockedIdentities += identity.cacheKey()
                                blockReason = TaskErrorPolicy.serverBlock(cacheUnknown)
                                _queueError.value = blockReason
                                _historyError.value = blockReason
                            } else {
                                // 经由 updateServerEndpointInPlace 原子更新后的同 ID 新地址合法放行。
                                blockedIdentities.remove(identity.cacheKey())
                            }
                        }
                        identityGeneration
                    }
                    // 第一次 flush 之后的并发入队仍可能带旧 generation；切换 token 后
                    // 再强制落盘一次，确保旧服务器最后一批快照不会滞留。
                    taskPersistenceQueue.flush()
                    if (identity == null) return@collectLatest
                    if (blockReason != null) {
                        // Same id but a different/unknown endpoint means legacy
                        // data or a caller bypassed replaceServerEndpoint.
                        return@collectLatest
                    }

                    val serverId = identity.serverId
                    val tasks = try {
                        taskStore.list(serverId)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        AppLog.w("task list load failed for $serverId", error)
                        emptyList()
                    }
                    val loadedHistory = try {
                        historyStore.load(serverId)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        AppLog.w("history load failed for $serverId", error)
                        emptyList()
                    }
                    // 同机更新 IP 后兜底将缓存图片 URL 重写为当前 baseUrl，避免与写盘竞态。
                    val history = ServerEndpointValidator.parse(snapshot.config)
                        .getOrNull()
                        ?.baseUrl
                        ?.let { baseUrl -> HistoryImageUrlRewriter.rewrite(loadedHistory, baseUrl) }
                        ?: loadedHistory
                    if (history != loadedHistory) {
                        runCatching { historyStore.save(serverId, history) }
                    }
                    stateMutex.withLock {
                        if (currentSnapshot?.identity == identity &&
                            identityGeneration == generation
                        ) {
                            _tasks.value = tasks
                            _history.value = history
                        }
                    }
                    refresh()
                }
        }
        scope.launch {
            webSocketManager.events.collect { envelope ->
                stateMutex.withLock {
                    if (!webSocketManager.isCurrentConnection(
                            envelope.connectionToken,
                            envelope.socketToken,
                        )
                    ) {
                        return@withLock
                    }
                    val identity = currentSnapshot?.identity ?: return@withLock
                    if (!TaskEventGuard.accepts(
                            envelope.endpointKey,
                            identity,
                            blockedIdentities,
                        )
                    ) {
                        return@withLock
                    }
                    if (isCurrent(identity, identityGeneration)) {
                        taskEvents.handle(envelope.event)
                        when (val event = envelope.event) {
                            is ComfyEvent.ExecutionStart -> {
                                if (_preview.value?.promptId != event.promptId) {
                                    _preview.value = null
                                }
                            }
                            is ComfyEvent.Success -> clearPreviewFor(event.promptId)
                            is ComfyEvent.Error -> clearPreviewFor(event.promptId)
                            is ComfyEvent.Interrupted -> clearPreviewFor(event.promptId)
                            else -> Unit
                        }
                    }
                }
            }
        }
        scope.launch {
            webSocketManager.previews.collect { frame ->
                stateMutex.withLock {
                    if (!webSocketManager.isCurrentConnection(
                            frame.connectionToken,
                            frame.socketToken,
                        )
                    ) {
                        return@withLock
                    }
                    val identity = currentSnapshot?.identity ?: return@withLock
                    if (!TaskEventGuard.accepts(
                            frame.endpointKey,
                            identity,
                            blockedIdentities,
                        )
                    ) {
                        return@withLock
                    }
                    if (!isCurrent(identity, identityGeneration)) return@withLock
                    val promptId = frame.promptId
                        ?: _queue.value?.running?.firstOrNull()?.promptId
                        ?: _progress.value.keys.firstOrNull()
                        ?: return@withLock
                    _preview.value = TaskPreview(
                        promptId = promptId,
                        mimeType = frame.mimeType,
                        bytes = frame.bytes,
                        receivedAt = frame.receivedAt,
                    )
                }
            }
        }
        scope.launch {
            // 重连成功后主动校准一次，避免断线期间的状态丢失。
            webSocketManager.connection.collect { state ->
                if (state == ComfyConnectionState.Online) refreshSilently()
            }
        }
        webSocketManager.start()
    }

    private fun clearPreviewFor(promptId: String) {
        if (_preview.value?.promptId == promptId) {
            _preview.value = null
        }
    }

    private fun clearIsolationState() {
        synchronized(refreshLock) {
            refreshJob?.cancel()
            refreshJob = null
            refreshJobSilent = false
            refreshPending = false
            _refreshing.value = false
        }
        _tasks.value = emptyList()
        _history.value = emptyList()
        _queue.value = null
        queueStatusVersion.incrementAndGet()
        _queueRemaining.value = 0
        _progress.value = emptyMap()
        _preview.value = null
        executedNodeIds.clear()
        taskEventCoordinator.clearPendingUpdates()
        _queueError.value = null
        _historyError.value = null
        _actionError.value = null
        _hasMoreHistory.value = false
        _loadingMoreHistory.value = false
        historyLimit = HISTORY_PAGE_SIZE
    }

    /**
     * 宿主前后台切换：退后台暂停 WebSocket 发起新连接/重连，回前台立即恢复。
     *
     * 只控制重连，不主动断开已在线连接，避免后台丢失任务完成通知。
     */
    fun setForeground(foreground: Boolean) {
        webSocketManager.setForeground(foreground)
    }

    /**
     * Flushes queued task snapshots without stopping the manager scope.
     * 宿主进入后台时调用，缩小进程被回收时最后状态丢失的窗口。
     */
    fun flushPending() {
        scope.launch { taskPersistenceQueue.flush() }
    }

    /**
     * Flushes the final task snapshots and stops the manager scope.
     *
     * Android 无法保证进程死亡回调；正常生命周期退出时应由宿主显式调用。
     */
    suspend fun shutdown() {
        taskPersistenceQueue.shutdown()
        taskEventCoordinator.close()
        scope.cancel()
    }

    /**
     * 定向检查一个本地 pending prompt：队列 + `/history/{promptId}`。
     *
     * 返回 true 表示服务器队列或历史已命中；false 表示未找到，可进入同 ID 重试。
     * 不依赖最近一页 history，避免 unknown 恢复被分页遗漏。
     */
    suspend fun recheckPending(promptId: String): Result<Boolean> {
        val snapshot = currentSnapshot
            ?: return Result.failure(NekoException(TaskErrorPolicy.serverNotConfigured()))
        val identity = snapshot.identity
        if (isBlocked(identity)) {
            return Result.failure(
                NekoException(TaskErrorPolicy.serverBlock(cacheUnknown = false)),
            )
        }
        val generation = identityGeneration
        val serverId = identity.serverId
        val config = snapshot.config
        val statusVersionBeforeQueue = queueStatusVersion.get()

        return PendingRecheckPolicy.recheck(
            promptId = promptId,
            loadQueue = { queueRepository.queue(config) },
            loadHistory = { queueRepository.historyItem(promptId, config) },
            applyQueue = { queueSnapshot ->
                withCurrentState(identity, generation) {
                    applyQueueSnapshotLocked(queueSnapshot, statusVersionBeforeQueue)
                }
            },
            applyHistory = { entry ->
                val scoped = entry.copy(serverId = serverId)
                withCurrentState(identity, generation) {
                    val previous = _history.value
                    val merged = mergeHistory(previous, listOf(scoped))
                    _history.value = merged
                    taskProgress.syncHistory(listOf(scoped))
                    if (previous != merged) {
                        historyStore.save(serverId, merged)
                    }
                }
            },
            markNotFound = {
                // 定向查询也未找到：若仍是刚预写的 submitting，且已超过阈值，则降级 unknown。
                withCurrentState(identity, generation) {
                    val stored = taskStore.get(serverId, promptId)
                    if (stored != null && stored.status == TaskStatus.SUBMITTING) {
                        val normalized = PendingSubmissionRecoveryPolicy.normalize(
                            record = stored,
                            now = System.currentTimeMillis(),
                        )
                        if (normalized != stored) {
                            taskRecordRepository.upsert(serverId, normalized)
                        }
                    }
                }
            },
        ).also {
            taskEventCoordinator.flushPendingUpdates()
        }
    }

    /** 用户主动刷新：显示刷新状态。 */
    fun refresh() = refresh(silent = false)

    /** 轮询、重连或后台事件触发的刷新：不改变 refreshing，避免任务页闪烁。 */
    fun refreshSilently() = refresh(silent = true)

    private fun refresh(silent: Boolean) {
        synchronized(refreshLock) {
            if (refreshJob?.isActive == true) {
                // 运行中若收到新的刷新请求，记为挂起，待本次完成后补跑一次静默校准，
                // 避免在长耗时 /history 请求期间漏掉刚到达的队列变更。
                refreshPending = true
                // 手动刷新在静默轮询期间到来时，合并到当前任务并补上刷新指示。
                if (!silent && refreshJobSilent) {
                    refreshJobSilent = false
                    _refreshing.value = true
                }
                return
            }
            refreshJobSilent = silent
            _refreshing.value = !silent
            // LAZY + 锁内登记，确保启动前就能安全处理并发调用与完成回调。
            val job = scope.launch(start = CoroutineStart.LAZY) {
                val snapshot = currentSnapshot ?: return@launch
                val identity = snapshot.identity
                if (isBlocked(identity)) return@launch
                val generation = identityGeneration
                val serverId = identity.serverId
                val config = snapshot.config
                if (!RemoteRefreshPolicy.shouldRefreshRemotely(config)) {
                    if (!isCurrent(identity, generation)) return@launch
                    reloadTasks(serverId, identity, generation)
                    withCurrentState(identity, generation) {
                        val message = TaskErrorPolicy.serverConfigInvalid()
                        _queueError.value = message
                        _historyError.value = message
                    }
                    return@launch
                }
                if (!isCurrent(identity, generation)) return@launch
                reloadTasks(serverId, identity, generation)
                val statusVersionBeforeQueue = queueStatusVersion.get()
                queueRepository.queue(config)
                    .onSuccess { snapshot ->
                        withCurrentState(identity, generation) {
                            applyQueueSnapshotLocked(snapshot, statusVersionBeforeQueue)
                            // 队列快照到达后才知道工作流节点总数，重算一次总进度。
                            taskProgress.refreshOverall()
                        }
                        taskEventCoordinator.flushPendingUpdates()
                    }
                    .onFailure { throwable ->
                        withCurrentState(identity, generation) {
                            // 失败时保留上次队列，界面据此标记为过期。
                            _queueError.value = TaskErrorPolicy.queueRefreshFailed()
                        }
                    }
                queueRepository.history(historyLimit + 1, config)
                    .onSuccess { fetched ->
                        withCurrentState(identity, generation) {
                            val hasMore = fetched.size > historyLimit
                            val entries = (if (hasMore) fetched.take(historyLimit) else fetched)
                                .map { entry -> entry.copy(serverId = serverId) }
                            val previous = _history.value
                            val merged = mergeHistory(previous, entries)
                            _history.value = merged
                            _hasMoreHistory.value = hasMore
                            _historyError.value = null
                            taskProgress.syncHistory(entries)
                            // 只有内容变化时才写盘，避免每 5 秒轮询都重复写。
                            if (previous != merged) {
                                historyStore.save(serverId, merged)
                            }
                            // 自动保存设置开启时，补齐历史中尚未保存到相册的 output 图片。
                            scope.launch { historyAutoSaver.saveNew(serverId, merged) }
                        }
                    }
                    .onFailure { throwable ->
                        withCurrentState(identity, generation) {
                            _historyError.value = TaskErrorPolicy.historyRefreshFailed()
                        }
                    }
            }
            refreshJob = job
            job.invokeOnCompletion {
                var rerunSilent = false
                synchronized(refreshLock) {
                    if (refreshJob === job) {
                        refreshJob = null
                        refreshJobSilent = false
                        _refreshing.value = false
                        if (refreshPending) {
                            refreshPending = false
                            rerunSilent = true
                        }
                    }
                }
                if (rerunSilent) refresh(silent = true)
            }
            job.start()
        }
    }

    private fun applyQueueSnapshotLocked(
        snapshot: QueueSnapshot,
        statusVersionBeforeQueue: Long,
    ) {
        _queue.value = snapshot
        _queueError.value = null
        // 仅在 /queue 请求期间未收到更新的 WebSocket status 事件时，才由快照回填剩余总数。
        if (queueStatusVersion.get() == statusVersionBeforeQueue) {
            _queueRemaining.value = snapshot.running.size + snapshot.pending.size
        }
        taskProgress.syncQueue(snapshot)
    }

    fun interrupt(promptId: String) {
        scope.launch { interruptAndAwait(promptId, reportError = true) }
    }

    /** 串行中断当前任务并返回结果，供“中断并重新生成”在确认中断后再提交新任务。 */
    suspend fun interruptAndAwait(
        promptId: String,
        reportError: Boolean = false,
    ): Result<Unit> {
        val snapshot = currentSnapshot
            ?: return Result.failure(NekoException(TaskErrorPolicy.serverNotConfigured()))
        val identity = snapshot.identity
        if (isBlocked(identity)) {
            return Result.failure(NekoException(TaskErrorPolicy.serverBlock(cacheUnknown = false)))
        }
        val generation = identityGeneration
        if (!isCurrent(identity, generation)) {
            return Result.failure(NekoException(TaskErrorPolicy.serverSwitched()))
        }
        val result = queueRepository.interrupt(promptId, snapshot.config)
        if (reportError && result.isFailure) {
            withCurrentState(identity, generation) {
                _actionError.value = TaskErrorPolicy.queueInterruptFailed()
            }
        }
        if (isCurrent(identity, generation)) refreshSilently()
        return result
    }

    fun deletePending(promptId: String) {
        scope.launch {
            val snapshot = currentSnapshot ?: return@launch
            val identity = snapshot.identity
            if (isBlocked(identity)) return@launch
            val generation = identityGeneration
            if (!isCurrent(identity, generation)) return@launch
            queueRepository.deletePending(promptId, snapshot.config)
                .onFailure { throwable ->
                    withCurrentState(identity, generation) {
                        _actionError.value = TaskErrorPolicy.queueDeleteFailed()
                    }
                }
            if (isCurrent(identity, generation)) {
                refreshSilently()
            }
        }
    }

    fun clearActionError() {
        _actionError.value = null
    }

    fun loadMoreHistory() {
        if (_loadingMoreHistory.value) return
        scope.launch {
            val snapshot = currentSnapshot ?: return@launch
            val identity = snapshot.identity
            if (isBlocked(identity)) return@launch
            val generation = identityGeneration
            val config = snapshot.config
            if (withCurrentState(identity, generation) {
                    _loadingMoreHistory.value = true
                } == null
            ) {
                return@launch
            }
            val serverId = identity.serverId
            val newLimit = historyLimit + HISTORY_PAGE_STEP
            queueRepository.history(newLimit + 1, config)
                .onSuccess { fetched ->
                    withCurrentState(identity, generation) {
                        val hasMore = fetched.size > newLimit
                        val entries = (if (hasMore) fetched.take(newLimit) else fetched)
                            .map { entry -> entry.copy(serverId = serverId) }
                        historyLimit = newLimit
                        val merged = mergeHistory(_history.value, entries)
                        _history.value = merged
                        _hasMoreHistory.value = hasMore
                        _historyError.value = null
                        taskProgress.syncHistory(entries)
                        historyStore.save(serverId, merged)
                        scope.launch { historyAutoSaver.saveNew(serverId, merged) }
                    }
                }
                .onFailure { throwable ->
                    withCurrentState(identity, generation) {
                        _historyError.value = TaskErrorPolicy.historyLoadMoreFailed()
                    }
                }
            withCurrentState(identity, generation) {
                _loadingMoreHistory.value = false
            }
        }
    }

    suspend fun deleteHistory(promptIds: Collection<String>): Result<Unit> {
        if (promptIds.isEmpty()) return Result.success(Unit)
        val snapshot = currentSnapshot
            ?: return Result.failure(NekoException(TaskErrorPolicy.serverNotConfigured()))
        val identity = snapshot.identity
        if (isBlocked(identity)) {
            return Result.failure(
                NekoException(TaskErrorPolicy.serverBlock(cacheUnknown = false)),
            )
        }
        val generation = identityGeneration
        if (!isCurrent(identity, generation)) {
            return Result.failure(NekoException(TaskErrorPolicy.serverSwitched()))
        }
        val result = queueRepository.deleteHistory(promptIds.toList(), snapshot.config)
        result.onSuccess {
            val applied = withCurrentState(identity, generation) {
                _history.update { entries ->
                    entries.filterNot { it.promptId in promptIds }
                }
                _historyError.value = null
                historyStore.save(identity.serverId, _history.value)
                true
            } ?: false
            if (!applied) {
                // The user switched servers while the remote call was in
                // flight. Update the old server's archive, never the new one.
                scope.launch {
                    val stored = runCatching { historyStore.load(identity.serverId) }
                        .getOrDefault(emptyList())
                    historyStore.save(
                        identity.serverId,
                        stored.filterNot { it.promptId in promptIds },
                    )
                }
            }
        }.onFailure { throwable ->
            withCurrentState(identity, generation) {
                _historyError.value = TaskErrorPolicy.historyDeleteFailed(throwable)
            }
        }
        return result
    }

    suspend fun clearHistory(): Result<Unit> {
        val snapshot = currentSnapshot
            ?: return Result.failure(NekoException(TaskErrorPolicy.serverNotConfigured()))
        val identity = snapshot.identity
        if (isBlocked(identity)) {
            return Result.failure(
                NekoException(TaskErrorPolicy.serverBlock(cacheUnknown = false)),
            )
        }
        val generation = identityGeneration
        if (!isCurrent(identity, generation)) {
            return Result.failure(NekoException(TaskErrorPolicy.serverSwitched()))
        }
        val result = queueRepository.clearHistory(snapshot.config)
        result.onSuccess {
            val applied = withCurrentState(identity, generation) {
                _history.value = emptyList()
                _hasMoreHistory.value = false
                historyLimit = HISTORY_PAGE_SIZE
                _historyError.value = null
                historyStore.save(identity.serverId, emptyList())
                true
            } ?: false
            if (!applied) {
                // Do not clear the newly active server's local history.
                scope.launch {
                    historyStore.save(identity.serverId, emptyList())
                }
            }
        }.onFailure { throwable ->
            withCurrentState(identity, generation) {
                _historyError.value = TaskErrorPolicy.historyClearFailed(throwable)
            }
        }
        return result
    }

    private suspend fun <T> withCurrentState(
        identity: ServerIdentity,
        generation: Long,
        block: suspend () -> T,
    ): T? = stateMutex.withLock {
        if (isCurrent(identity, generation)) block() else null
    }

    private fun isBlocked(identity: ServerIdentity): Boolean =
        blockedIdentities.contains(identity.cacheKey())

    private fun ServerIdentity.cacheKey(): String = "$serverId|$endpointKey"

    private fun isCurrent(identity: ServerIdentity, generation: Long): Boolean =
        TaskRequestGuard.isCurrent(
            token = TaskRequestToken(identity, generation),
            currentIdentity = currentIdentity,
            currentGeneration = identityGeneration,
        )

    private suspend fun reloadTasks(
        serverId: String,
        identity: ServerIdentity,
        generation: Long,
    ) {
        val stored = runCatching { taskStore.list(serverId) }.getOrNull() ?: return
        val reloaded = TaskListSyncPolicy.reloadWithRecovery(
            stored = stored,
            live = _tasks.value,
            now = System.currentTimeMillis(),
        )
        withCurrentState(identity, generation) {
            _tasks.value = reloaded.tasks
        }
        if (isCurrent(identity, generation)) {
            reloaded.changed.forEach { record ->
                taskRecordRepository.upsert(serverId, record)
            }
        }
    }

    private suspend fun updateTask(
        promptId: String,
        source: TaskStatusSource = TaskStatusSource.WS,
        transform: (TaskRecord) -> TaskRecord,
    ) {
        // 调用方（WS events.collect）已持有 stateMutex；使用无锁版本避免非重入死锁。
        taskEventCoordinator.updateTaskLocked(
            promptId = promptId,
            source = source,
            transform = transform,
        )
    }

    private fun persistTask(record: TaskRecord) {
        val identity = currentSnapshot?.identity ?: return
        val generation = identityGeneration
        val serverId = record.serverId.ifBlank { ServerConfigStore.DEFAULT_SERVER_ID }
        taskPersistenceQueue.enqueue(serverId, record, identity, generation)
    }

    suspend fun remove(promptId: String, serverId: String): Result<Unit> =
        taskEventCoordinator.remove(serverId, promptId)

    suspend fun replace(
        serverId: String,
        oldPromptId: String,
        record: TaskRecord,
    ): Result<Unit> = taskEventCoordinator.replace(serverId, oldPromptId, record)

    private companion object {
        const val HISTORY_PAGE_SIZE = 100
        const val HISTORY_PAGE_STEP = 50
    }
}
