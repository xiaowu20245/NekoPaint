package io.github.xiaowu20245.nekopaint.core.network

import io.github.xiaowu20245.nekopaint.core.common.AppLog
import io.github.xiaowu20245.nekopaint.core.datastore.ClientIdStore
import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random

enum class ComfyConnectionState {
    Offline,
    Connecting,
    Online,
    Reconnecting,
    Unconfigured,
}

data class NodeProgress(
    val nodeId: String,
    val value: Double,
    val max: Double,
    val state: String?,
)

sealed interface ComfyEvent {    data class Status(val queueRemaining: Int) : ComfyEvent
    data class ExecutionStart(val promptId: String) : ComfyEvent
    data class ExecutionCached(val promptId: String, val nodes: List<String>) : ComfyEvent
    data class Executing(val promptId: String, val nodeId: String?) : ComfyEvent
    data class Progress(
        val promptId: String,
        val nodeId: String,
        val value: Double,
        val max: Double,
    ) : ComfyEvent

    data class ProgressState(
        val promptId: String,
        val nodes: List<NodeProgress>,
    ) : ComfyEvent

    data class Executed(
        val promptId: String,
        val nodeId: String,
        val output: JsonObject?,
    ) : ComfyEvent

    data class Success(val promptId: String) : ComfyEvent
    data class Error(
        val promptId: String,
        val nodeId: String?,
        val message: String,
    ) : ComfyEvent

    data class Interrupted(val promptId: String) : ComfyEvent
}

data class ComfyEventEnvelope(
    val endpointKey: String,
    val connectionToken: Long,
    val socketToken: Long,
    val event: ComfyEvent,
)

internal fun isWebSocketStale(
    lastSeenAt: Long,
    now: Long,
    timeoutMs: Long = NetworkConfig.WebSocketLivenessTimeoutMs,
): Boolean = lastSeenAt > 0L && now - lastSeenAt >= timeoutMs

@OptIn(FlowPreview::class)
class ComfyWebSocketManager(
    private val client: OkHttpClient,
    private val json: Json,
    private val serverConfigStore: ServerConfigStore,
    private val clientIdStore: ClientIdStore,
    private val networkMonitor: NetworkMonitor? = null,
) {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, throwable ->
            AppLog.w("websocket scope failed", throwable)
        },
    )
    private val _connection = MutableStateFlow(ComfyConnectionState.Offline)
    val connection: StateFlow<ComfyConnectionState> = _connection.asStateFlow()

    private val _events = MutableSharedFlow<ComfyEventEnvelope>(extraBufferCapacity = 128)
    val events: SharedFlow<ComfyEventEnvelope> = _events.asSharedFlow()

    private val _previews = MutableSharedFlow<ComfyPreviewFrame>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val previews: SharedFlow<ComfyPreviewFrame> = _previews.asSharedFlow()

    private val activePromptId = AtomicReference<String?>(null)
    private val lastPreviewAt = AtomicLong(0L)

    private val eventParser = ComfyEventParser(json)

    private val lifecycleGate = WebSocketLifecycleGate()

    private val connectionToken = AtomicLong(0L)
    private val socketToken = AtomicLong(0L)
    private val lastSeenAt = AtomicLong(0L)

    @Volatile
    private var job: Job? = null

    @Volatile
    private var socket: WebSocket? = null

    init {
        networkMonitor?.let { monitor ->
            scope.launch {
                monitor.available
                    .debounce(500)
                    .collect { reconnectIfOnline() }
            }
        }
    }

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            serverConfigStore.config.collectLatest { config ->
                val token = connectionToken.incrementAndGet()
                socket?.close(1000, null)
                socket = null
                if (config == null) {
                    _connection.value = ComfyConnectionState.Unconfigured
                    return@collectLatest
                }
                val endpoint = ServerEndpointValidator.parse(config).getOrNull()
                if (endpoint == null) {
                    _connection.value = ComfyConnectionState.Offline
                    return@collectLatest
                }
                connectLoop(endpoint, token)
            }
        }
    }

    fun isCurrentConnection(token: Long, socket: Long): Boolean =
        token == connectionToken.get() && socket == socketToken.get()

    /**
     * 宿主前后台切换。
     *
     * 退后台只暂停“发起新连接/重连”；已在线连接不主动断开，保留任务完成通知。
     */
    fun setForeground(foreground: Boolean) {
        lifecycleGate.update(foreground)
    }

    fun stop() {
        connectionToken.incrementAndGet()
        socketToken.incrementAndGet()
        job?.cancel()
        job = null
        socket?.close(1000, null)
        socket = null
        activePromptId.set(null)
        lastPreviewAt.set(0L)
        _connection.value = ComfyConnectionState.Offline
    }

    /**
     * 系统网络恢复/切换后主动重建 WebSocket。
     *
     * 只在已经在线时触发，避免 App 冷启动注册网络回调时产生一次无意义的重连。
     */
    private fun reconnectIfOnline() {
        if (_connection.value != ComfyConnectionState.Online) return
        scope.launch {
            if (job?.isActive != true) return@launch
            AppLog.d("websocket network changed, reconnecting")
            connectionToken.incrementAndGet()
            socketToken.incrementAndGet()
            job?.cancel()
            job = null
            socket?.close(1000, null)
            socket = null
            _connection.value = ComfyConnectionState.Reconnecting
            start()
        }
    }

    private fun trackActivePrompt(event: ComfyEvent) {
        when (event) {
            is ComfyEvent.ExecutionStart -> activePromptId.set(event.promptId)
            is ComfyEvent.Executing -> activePromptId.set(event.promptId)
            is ComfyEvent.Progress -> activePromptId.set(event.promptId)
            is ComfyEvent.ProgressState -> activePromptId.set(event.promptId)
            is ComfyEvent.Executed -> activePromptId.set(event.promptId)
            is ComfyEvent.Success -> activePromptId.compareAndSet(event.promptId, null)
            is ComfyEvent.Error -> activePromptId.compareAndSet(event.promptId, null)
            is ComfyEvent.Interrupted -> activePromptId.compareAndSet(event.promptId, null)
            is ComfyEvent.Status,
            is ComfyEvent.ExecutionCached,
            -> Unit
        }
    }

    private suspend fun connectLoop(endpoint: ServerEndpoint, token: Long) {
        var backoffMs = NetworkConfig.WebSocketBackoffInitialMs
        while (currentCoroutineContext().isActive) {
            lifecycleGate.awaitForeground()
            val attemptToken = socketToken.incrementAndGet()
            _connection.value = ComfyConnectionState.Connecting
            val clientId = try {
                clientIdStore.getOrCreate()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                AppLog.w("websocket client id unavailable", error)
                _connection.value = ComfyConnectionState.Reconnecting
                backoffDelay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(NetworkConfig.WebSocketBackoffMaxMs)
                continue
            }
            val connected = CompletableDeferred<Unit>()
            val closed = CompletableDeferred<Unit>()

            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (token != connectionToken.get() || attemptToken != socketToken.get()) return
                    backoffMs = NetworkConfig.WebSocketBackoffInitialMs
                    lastSeenAt.set(System.currentTimeMillis())
                    activePromptId.set(null)
                    lastPreviewAt.set(0L)
                    _connection.value = ComfyConnectionState.Online
                    connected.complete(Unit)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (token != connectionToken.get() || attemptToken != socketToken.get()) return
                    lastSeenAt.set(System.currentTimeMillis())
                    val event = eventParser.parse(text) ?: return
                    trackActivePrompt(event)
                    _events.tryEmit(
                        ComfyEventEnvelope(endpoint.endpointKey, token, attemptToken, event),
                    )
                }

                override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                    if (token != connectionToken.get() || attemptToken != socketToken.get()) return
                    lastSeenAt.set(System.currentTimeMillis())
                    val preview = parseComfyPreview(bytes.toByteArray()) ?: return
                    val now = System.currentTimeMillis()
                    if (now - lastPreviewAt.get() < NetworkConfig.PreviewThrottleMs) return
                    lastPreviewAt.set(now)
                    _previews.tryEmit(
                        ComfyPreviewFrame(
                            endpointKey = endpoint.endpointKey,
                            connectionToken = token,
                            socketToken = attemptToken,
                            promptId = activePromptId.get(),
                            mimeType = preview.mimeType,
                            bytes = preview.bytes,
                            receivedAt = now,
                        ),
                    )
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (token != connectionToken.get() || attemptToken != socketToken.get()) return
                    closed.complete(Unit)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (token != connectionToken.get() || attemptToken != socketToken.get()) return
                    closed.complete(Unit)
                }
            }

            val ws = try {
                client.newWebSocket(
                    Request.Builder().url(endpoint.webSocketUrl(clientId)).build(),
                    listener,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: InvalidServerConfigException) {
                _connection.value = ComfyConnectionState.Unconfigured
                return
            } catch (invalid: IllegalArgumentException) {
                _connection.value = ComfyConnectionState.Unconfigured
                return
            } catch (error: Throwable) {
                AppLog.w("websocket open failed", error)
                _connection.value = ComfyConnectionState.Reconnecting
                backoffDelay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(NetworkConfig.WebSocketBackoffMaxMs)
                continue
            }
            socket = ws

            try {
                withTimeout(NetworkConfig.WebSocketConnectTimeoutMs) { connected.await() }
                lastSeenAt.set(System.currentTimeMillis())
                // 连接建立后按 last-seen 做应用级半开检测：长时间无任何事件则主动重连。
                while (currentCoroutineContext().isActive && !closed.isCompleted) {
                    withTimeoutOrNull(NetworkConfig.WebSocketLivenessCheckMs) {
                        closed.await()
                    }
                    if (closed.isCompleted) break
                    if (isWebSocketStale(
                            lastSeenAt = lastSeenAt.get(),
                            now = System.currentTimeMillis(),
                        )
                    ) {
                        AppLog.w("websocket liveness timeout, reconnecting")
                        ws.cancel()
                        break
                    }
                }
            } catch (cancelled: CancellationException) {
                ws.cancel()
                // withTimeout 超时也会抛 CancellationException，但协程本身没被取消；
                // 只有父 Job 真的取消时才退出重连循环。
                if (!currentCoroutineContext().isActive) throw cancelled
            } catch (error: Throwable) {
                AppLog.w("websocket wait failed", error)
                ws.cancel()
            } finally {
                if (socket === ws) socket = null
                if (currentCoroutineContext().isActive) {
                    _connection.value = ComfyConnectionState.Reconnecting
                    // 加少量抖动，避免多个客户端同时重连。
                    backoffDelay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(NetworkConfig.WebSocketBackoffMaxMs)
                }
            }
        }
    }

    /**
     * 分片等待重连间隔：退后台时快速退出，交给循环顶部的 [WebSocketLifecycleGate] 挂起；
     * 回前台后无需等完剩余退避时间即可立即重连。
     */
    private suspend fun backoffDelay(backoffMs: Long) {
        var remainingMs = backoffMs + Random.nextLong(0, NetworkConfig.WebSocketBackoffJitterMs)
        while (remainingMs > 0 && lifecycleGate.isForeground) {
            val slice = remainingMs.coerceAtMost(NetworkConfig.WebSocketBackoffSliceMs)
            delay(slice)
            remainingMs -= slice
        }
    }

}
