package io.github.xiaowu20245.nekopaint.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.xiaowu20245.nekopaint.core.model.ai.AiAssistantConfig
import io.github.xiaowu20245.nekopaint.core.network.AiChatMessage
import io.github.xiaowu20245.nekopaint.core.network.ChatCompletionClient
import io.github.xiaowu20245.nekopaint.core.network.ChatPrivacyGuard
import io.github.xiaowu20245.nekopaint.di.AppContainer
import io.github.xiaowu20245.nekopaint.data.repository.ChatImageEncoderApi
import io.github.xiaowu20245.nekopaint.data.repository.ChatImageStorage
import io.github.xiaowu20245.nekopaint.data.repository.chat.ChatActionExecutionRegistry
import io.github.xiaowu20245.nekopaint.data.repository.chat.ChatSendExecutionRegistry
import io.github.xiaowu20245.nekopaint.data.repository.chat.ChatSessionOperationGate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID


/**
 * Chat：多轮文字对话、图片视觉分析，以及模型自主调用只读工具。
 *
 * 从历史/任务详情进入时会携带任务上下文，工具调用失败时自动回退到本地意图路由。
 */
class ChatViewModel(
    internal val configFlow: Flow<AiAssistantConfig>,
    internal val defaultAgentModeFlow: Flow<Boolean>,
    internal val client: ChatCompletionClient,
    internal val imageEncoder: ChatImageEncoderApi,
    internal val imageStore: ChatImageStorage,
    internal val contextBuilder: ChatContextSource,
    internal val toolRegistry: ChatToolRuntime,
    internal val historyStore: ChatSessionStore,
    internal val actionHandler: ChatActionExecutor,
    internal val appScope: CoroutineScope,
    internal val operationScope: CoroutineScope,
    internal val actionRegistry: ChatActionExecutionRegistry,
    internal val sendRegistry: ChatSendExecutionRegistry,
    internal val operationGate: ChatSessionOperationGate,
    internal val privacySanitizer: ChatPrivacyGuard,
    contextPromptId: String? = null,
) : ViewModel() {

    internal val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    internal var config = AiAssistantConfig()
    internal var nextMessageId = 1L
    internal var taskPromptId: String? = contextPromptId
    internal var currentSessionId: String? = null
    internal var mode = ChatMode.CHAT
    internal var defaultMode = ChatMode.CHAT
    internal data class SaveMeta(
        val revision: Long,
        val result: ChatSessionSaveResult,
    )

    internal var nextRevision = 1L
    internal val sessionLock = Any()
    internal val sessionGate = operationGate
    internal val pendingSaveJobs = ConcurrentHashMap<String, Job>()
    internal val pendingSaveResults = ConcurrentHashMap<String, SaveMeta>()

    init {
        if (contextPromptId != null) {
            _state.update {
                it.copy(
                    contextPromptId = contextPromptId,
                    taskContext = currentTaskContext(),
                )
            }
        }
        viewModelScope.launch {
            defaultMode = if (defaultAgentModeFlow.first()) {
                ChatMode.AGENT
            } else {
                ChatMode.CHAT
            }
            val maxRevision = historyStore.maxRevision() + 1L
            synchronized(sessionLock) {
                nextRevision = maxOf(nextRevision, maxRevision)
            }
            val sessions = historyStore.listSessions()
            val latest = ChatStartupPolicy.initialSession(contextPromptId, sessions)
            val restored = hydrateStoredImages(
                latest?.let {
                    historyStore.loadSession(
                        it.id,
                        actionRegistry.activeProposalIds(it.id),
                    )
                }.orEmpty(),
            )
            // 避免与用户极快发送消息的竞态：只有当前仍是空白新对话时才应用启动策略。
            if (currentSessionId == null && _state.value.messages.isEmpty()) {
                currentSessionId = latest?.id
                mode = ChatStartupPolicy.initialMode(latest, defaultMode)
                nextMessageId = (restored.maxOfOrNull { it.id } ?: 0L) + 1L
                _state.update {
                    it.copy(
                        messages = restored,
                        sessions = sessions,
                        currentSessionId = currentSessionId,
                        mode = mode,
                    )
                }
            } else {
                _state.update { it.copy(sessions = sessions) }
            }
        }
        viewModelScope.launch {
            defaultAgentModeFlow.collect { value ->
                defaultMode = if (value) ChatMode.AGENT else ChatMode.CHAT
            }
        }
        viewModelScope.launch {
            configFlow.collect { value ->
                config = value
                _state.update {
                    it.copy(
                        configured = value.isConfigured,
                        visionConfigured = value.visionModel.isNotBlank(),
                        modelLabel = value.textModel,
                    )
                }
            }
        }
        viewModelScope.launch {
            // completion 不要求本地已经显示 EXECUTING：快速 begin/finish 可能被
            // StateFlow 合并，只要当前会话匹配就按 store 终态刷新。
            actionRegistry.completions.collect { completed ->
                if (synchronized(sessionLock) { currentSessionId } != completed.sessionId) {
                    return@collect
                }
                if (_state.value.sending) return@collect
                refreshCurrentSessionFromStore(completed.sessionId)
            }
        }
        viewModelScope.launch {
            // 旧 ViewModel 的后台发送完成时，若新实例已停留在该会话，补齐最终消息。
            sendRegistry.completions.collect { completed ->
                if (_state.value.sending) return@collect
                if (synchronized(sessionLock) { currentSessionId } != completed.sessionId) {
                    return@collect
                }
                refreshCurrentSessionFromStore(completed.sessionId)
            }
        }
        viewModelScope.launch {
            // 其他实例刚开始动作时，把本地仍为 PENDING 的同 proposal 提升为 EXECUTING。
            actionRegistry.activeState.collect { active ->
                val currentId = synchronized(sessionLock) { currentSessionId } ?: return@collect
                val ids = active
                    .filter { it.sessionId == currentId }
                    .mapTo(mutableSetOf()) { it.proposalId }
                if (ids.isEmpty()) return@collect
                val hasPending = _state.value.messages.any { message ->
                    message.actionProposals.any { proposal ->
                        proposal.id in ids && proposal.state == ChatActionState.PENDING
                    }
                }
                if (!hasPending) return@collect
                // 只同步 UI 门禁，不写盘：EXECUTING 的持久化由动作所属实例负责，
                // 避免两个实例同时用本地 revision 写同一会话。
                synchronized(sessionLock) {
                    if (currentSessionId != currentId) return@synchronized
                    _state.update { state ->
                        state.copy(
                            messages = state.messages.map { message ->
                                message.copy(
                                    actionProposals = message.actionProposals.map { proposal ->
                                        if (proposal.id in ids &&
                                            proposal.state == ChatActionState.PENDING
                                        ) {
                                            proposal.copy(
                                                state = ChatActionState.EXECUTING,
                                                resultMessage = null,
                                            )
                                        } else {
                                            proposal
                                        }
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    internal suspend fun answer(
        userText: String,
        history: List<AiChatMessage>,
    ): Result<ChatAnswer> {
        val attachments = currentImageAttachments()
        // 文本模型不直接接收图片；图片通过 analyze_image 工具按需交给视觉模型。
        val toolHistory = history.map { it.copy(imageDataUrl = null) }
        val activities = mutableListOf<ChatToolActivity>()
        val actionProposals = mutableListOf<ChatActionProposal>()
        val historyImages = mutableListOf<ChatHistoryImage>()
        val tools = toolRegistry.definitions(mode)
        val messages = mutableListOf<AiChatMessage>(
            AiChatMessage(
                role = "system",
                content = buildNekoSystemPrompt(
                    basePrompt = if (mode == ChatMode.AGENT) {
                        TOOL_SYSTEM_PROMPT_AGENT
                    } else {
                        TOOL_SYSTEM_PROMPT_CHAT
                    },
                    persona = config.persona,
                    preInstruction = config.preInstruction,
                ),
            ),
        )
        currentTaskContext()?.let { context ->
            messages += AiChatMessage(role = "system", content = taskContextPrompt(context))
        }
        if (attachments.isNotEmpty()) {
            messages += AiChatMessage(
                role = "system",
                content = imageAvailabilityPrompt(attachments),
            )
        }
        messages += toolHistory

        for (round in 0 until MAX_TOOL_ROUNDS) {
            _state.update { it.copy(status = ChatStatus.THINKING) }
            var streamedId: Long? = null
            val completion = client.chatWithToolsStream(
                config = config,
                messages = messages,
                tools = tools,
                onDelta = { delta ->
                    val id = streamedId
                        ?: beginStreamingAssistant().also { streamedId = it }
                    appendStreamingDelta(id, delta)
                },
            ).getOrElse {
                val hadStreamed = streamedId != null
                streamedId?.let(::discardStreamingAssistant)
                if (!hadStreamed) {
                    // 服务商可能不支持流式工具调用，退回一次非流式请求。
                    client.chatWithTools(
                        config = config,
                        messages = messages,
                        tools = tools,
                    ).getOrElse {
                        return legacyAnswer(userText, history).map {
                            ChatAnswer(
                                text = it,
                                toolActivities = activities.toList(),
                                actionProposals = actionProposals.toList(),
                            historyImages = historyImages.toList(),
                            )
                        }
                    }
                } else {
                    // 已经输出过内容就不重试，避免用户看到重复段落。
                    return legacyAnswer(userText, history).map {
                        ChatAnswer(
                            text = it,
                            toolActivities = activities.toList(),
                            actionProposals = actionProposals.toList(),
                            historyImages = historyImages.toList(),
                        )
                    }
                }
            }

            if (completion.toolCalls.isEmpty()) {
                val content = completion.content?.trim().orEmpty()
                return if (content.isNotBlank()) {
                    Result.success(
                        ChatAnswer(
                            text = content,
                            toolActivities = activities.toList(),
                            streamedMessageId = streamedId,
                            actionProposals = actionProposals.toList(),
                            historyImages = historyImages.toList(),
                        ),
                    )
                } else {
                    streamedId?.let(::discardStreamingAssistant)
                    legacyAnswer(userText, history).map {
                        ChatAnswer(
                            text = it,
                            toolActivities = activities.toList(),
                            actionProposals = actionProposals.toList(),
                            historyImages = historyImages.toList(),
                        )
                    }
                }
            }

            // 工具调用轮次即使先输出了少量前言，也以最终回答为准。
            streamedId?.let(::discardStreamingAssistant)
            messages += AiChatMessage(
                role = "assistant",
                content = completion.content,
                toolCalls = completion.toolCalls,
            )
            completion.toolCalls.forEach { call ->
                _state.update { it.copy(status = toolStatus(call.name)) }
                val execution = toolRegistry.execute(
                    mode = mode,
                    call = call,
                    fallbackPromptId = taskPromptId,
                    attachments = attachments,
                )
                if (
                    call.name != "propose_task_action" &&
                    call.name != "propose_submit_task" &&
                    call.name != "propose_batch_task_action" &&
                    call.name != "propose_install_missing_nodes"
                ) {
                    val activity = toolRegistry.describe(call, taskPromptId)
                    activities += if (
                        call.name == "get_history_images" &&
                        execution.historyImages.isNotEmpty()
                    ) {
                        activity.copy(
                            limit = execution.historyImages.size,
                            isError = execution.isError,
                        )
                    } else {
                        activity.copy(isError = execution.isError)
                    }
                }
                execution.actionProposal?.let { actionProposals += it }
                execution.historyImages.forEach { image ->
                    if (historyImages.none { it.url == image.url }) {
                        historyImages += image
                    }
                }
                messages += AiChatMessage(
                    role = "tool",
                    content = execution.content,
                    toolCallId = call.id,
                    name = call.name,
                )
            }
        }

        // 工具轮次用尽后强制模型基于已有结果作答。
        _state.update { it.copy(status = ChatStatus.FINALIZE) }
        var finalStreamId: Long? = null
        val streamed = client.chatWithToolsStream(
            config = config,
            messages = messages,
            tools = tools,
            toolChoice = "none",
            onDelta = { delta ->
                val id = finalStreamId
                    ?: beginStreamingAssistant().also { finalStreamId = it }
                appendStreamingDelta(id, delta)
            },
        )
        val result = streamed.fold(
            onSuccess = { completion ->
                val content = completion.content?.trim()?.takeIf { it.isNotBlank() }
                if (content == null) {
                    finalStreamId?.let(::discardStreamingAssistant)
                    Result.failure(IllegalStateException("模型没有给出最终回答"))
                } else {
                    Result.success(
                        ChatAnswer(
                            text = content,
                            toolActivities = activities.toList(),
                            streamedMessageId = finalStreamId,
                            actionProposals = actionProposals.toList(),
                            historyImages = historyImages.toList(),
                        ),
                    )
                }
            },
            onFailure = { error ->
                val hadStreamed = finalStreamId != null
                finalStreamId?.let(::discardStreamingAssistant)
                if (!hadStreamed) {
                    client.chatWithTools(
                        config = config,
                        messages = messages,
                        tools = tools,
                        toolChoice = "none",
                    ).mapCatching { completion ->
                        val content = completion.content?.trim()?.takeIf { it.isNotBlank() }
                            ?: error("模型没有给出最终回答")
                        ChatAnswer(
                            text = content,
                            toolActivities = activities.toList(),
                            actionProposals = actionProposals.toList(),
                            historyImages = historyImages.toList(),
                        )
                    }
                } else {
                    Result.failure(error)
                }
            },
        )
        return result
    }

    internal suspend fun legacyAnswer(
        userText: String,
        history: List<AiChatMessage>,
    ): Result<String> {
        val hasImage = history.any { !it.imageDataUrl.isNullOrBlank() }
        val localContext = if (hasImage) {
            null
        } else {
            runCatching {
                contextBuilder.build(
                    intent = ChatIntentRouter.route(userText),
                    userText = userText,
                )
            }.getOrNull()
        }
        return client.chat(
            config = config,
            messages = buildList {
                add(
                    AiChatMessage(
                        role = "system",
                        content = if (hasImage) {
                            VISION_TAG_SYSTEM_PROMPT
                        } else {
                            buildNekoSystemPrompt(
                                basePrompt = if (mode == ChatMode.AGENT) {
                                    AGENT_SYSTEM_PROMPT
                                } else {
                                    CHAT_SYSTEM_PROMPT
                                },
                                persona = config.persona,
                                preInstruction = config.preInstruction,
                            )
                        },
                    ),
                )
                currentTaskContext()?.let { context ->
                    add(AiChatMessage(role = "system", content = taskContextPrompt(context)))
                }
                if (!localContext.isNullOrBlank()) {
                    add(
                        AiChatMessage(
                            role = "system",
                            content = "以下是本地只读状态，只用于回答本轮问题；" +
                                "不要编造未列出的数据，也不要输出完整提示词或服务器 IP。\n" +
                                localContext,
                        ),
                    )
                }
                addAll(history)
            },
        )
    }

    internal fun toolStatus(name: String): ChatStatus = when (name) {
        "get_queue_snapshot" -> ChatStatus.QUEUE
        "get_recent_history" -> ChatStatus.HISTORY
        "get_workflow_summary" -> ChatStatus.WORKFLOW
        "diagnose_task" -> ChatStatus.DIAGNOSE
        "propose_task_action" -> ChatStatus.ACTION
        "propose_submit_task" -> ChatStatus.ACTION
        "propose_batch_task_action" -> ChatStatus.ACTION
        "propose_install_missing_nodes" -> ChatStatus.ACTION
        "analyze_image" -> ChatStatus.VISION
        else -> ChatStatus.THINKING
    }

    internal fun currentTaskContext(): ChatTaskContext? = taskPromptId?.let { promptId ->
        runCatching { contextBuilder.taskContext(promptId) }.getOrNull()
    }

    internal suspend fun currentImageAttachments(): List<ChatImageAttachment> =
        _state.value.messages
            .mapNotNull { message ->
                val id = message.imageId ?: return@mapNotNull null
                val dataUrl = message.imageDataUrl
                    ?.takeIf { it.isNotBlank() }
                    ?: imageStore.load(id)
                    ?: return@mapNotNull null
                ChatImageAttachment(id = id, dataUrl = dataUrl)
            }
            .takeLast(MAX_IMAGE_ATTACHMENTS)

    /**
     * 会话恢复时从私有目录加载压缩图片，供聊天界面预览和视觉工具使用。
     */
    internal suspend fun hydrateStoredImages(
        messages: List<ChatUiMessage>,
    ): List<ChatUiMessage> {
        val imageIds = messages.asReversed()
            .asSequence()
            .filter { it.imageId != null && it.imageDataUrl.isNullOrBlank() }
            .mapNotNull { it.imageId }
            .distinct()
            .take(MAX_HYDRATED_IMAGES)
            .toList()
        if (imageIds.isEmpty()) return messages
        val dataById = imageIds.mapNotNull { id ->
            imageStore.load(id)?.let { data -> id to data }
        }.toMap()
        if (dataById.isEmpty()) return messages
        return messages.map { message ->
            val data = message.imageId?.let { dataById[it] }
            if (data != null) message.copy(imageDataUrl = data) else message
        }
    }

    internal fun refreshTaskContext() {
        if (taskPromptId == null) return
        val context = currentTaskContext() ?: return
        _state.update { it.copy(taskContext = context) }
    }

    fun clearTaskContext() {
        synchronized(sessionLock) {
            if (_state.value.sending || hasBackgroundOperation(currentSessionId)) return
            taskPromptId = null
            _state.update { it.copy(contextPromptId = null, taskContext = null) }
        }
    }

    internal fun taskContextPrompt(context: ChatTaskContext): String = buildString {
        appendLine("当前对话从任务详情进入，已关联以下任务。用户说「这个任务」时都指它：")
        appendLine("任务：${context.title}（${context.shortId}），状态：${context.statusLabel}")
        appendLine(context.summary)
        append("需要诊断这个任务时，调用 diagnose_task 并传入 promptId=${context.promptId}，不要查询其他任务。")
    }

    internal fun beginStreamingAssistant(): Long {
        val id = nextMessageId++
        _state.update {
            it.copy(
                messages = it.messages + ChatUiMessage(
                    id = id,
                    role = ChatRole.ASSISTANT,
                    text = "",
                ),
                status = null,
                streamingMessageId = id,
            )
        }
        return id
    }

    internal fun appendStreamingDelta(id: Long, delta: String) {
        _state.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == id) {
                        message.copy(text = message.text + delta)
                    } else {
                        message
                    }
                },
            )
        }
    }

    internal fun discardStreamingAssistant(id: Long) {
        _state.update { state ->
            state.copy(
                messages = state.messages.filterNot { it.id == id },
                streamingMessageId = if (state.streamingMessageId == id) {
                    null
                } else {
                    state.streamingMessageId
                },
            )
        }
    }

    internal fun finalizeAssistant(
        id: Long,
        text: String,
        toolActivities: List<ChatToolActivity>,
        actionProposals: List<ChatActionProposal>,
        historyImages: List<ChatHistoryImage>,
    ) {
        updateAndPersist { state ->
            state.copy(
                sending = false,
                status = null,
                streamingMessageId = null,
                messages = state.messages.map { message ->
                    if (message.id == id) {
                        message.copy(
                            text = text,
                            toolActivities = toolActivities,
                            actionProposals = actionProposals,
                            historyImages = historyImages,
                        )
                    } else {
                        message
                    }
                },
            )
        }
    }

    /** 消息 mutation 与保存快照必须和 session 切换互斥。 */
    internal fun updateAndPersist(transform: (ChatUiState) -> ChatUiState) {
        synchronized(sessionLock) {
            _state.update(transform)
            persistMessages()
        }
    }

    internal fun persistMessages() {
        val job = synchronized(sessionLock) {
            val snapshot = _state.value.messages
            val promptId = taskPromptId
            val modeSnapshot = mode
            val title = sessionTitle(snapshot)
            val sessionId = currentSessionId ?: UUID.randomUUID().toString().also { created ->
                currentSessionId = created
                _state.update { it.copy(currentSessionId = created) }
            }
            val revision = nextRevision++
            val previous = pendingSaveJobs[sessionId]
            // LAZY + 锁内登记，保证 awaitCurrentSave 不会在 job 登记前漏等待。
            val pending = appScope.launch(start = CoroutineStart.LAZY) {
                // 同一会话的保存串行化，避免旧 revision 晚到后制造伪失败提示。
                previous?.join()
                val result = historyStore.saveSession(
                    sessionId = sessionId,
                    promptId = promptId,
                    title = title,
                    mode = modeSnapshot,
                    messages = snapshot,
                    revision = revision,
                )
                pendingSaveResults.compute(sessionId) { _, existing ->
                    if (existing == null || revision >= existing.revision) {
                        SaveMeta(revision, result)
                    } else {
                        existing
                    }
                }
                when (result) {
                    is ChatSessionSaveResult.Saved,
                    is ChatSessionSaveResult.Unchanged,
                    -> {
                        val sessions = historyStore.listSessions()
                        // 只更新列表；绝不把旧 sessionId 写回当前会话。
                        _state.update { it.copy(sessions = sessions) }
                    }

                    is ChatSessionSaveResult.Rejected -> reportSaveFailure(result.reason)
                    is ChatSessionSaveResult.Failed -> reportSaveFailure(result.message)
                }
            }
            pendingSaveJobs[sessionId] = pending
            pending
        }
        job.start()
    }

    internal suspend fun awaitCurrentSave(): ChatSessionSaveResult? {
        val (sessionId, job) = synchronized(sessionLock) {
            val id = currentSessionId
            id to id?.let(pendingSaveJobs::get)
        }
        sessionId ?: return null
        job?.join()
        return pendingSaveResults[sessionId]?.result
    }

    internal suspend fun reportSaveFailure(message: String) {
        val revision = historyStore.maxRevision() + 1L
        synchronized(sessionLock) {
            nextRevision = maxOf(nextRevision, revision)
        }
        _state.update { it.copy(sessionError = message) }
    }

    internal fun saveFailureText(result: ChatSessionSaveResult?): String? = when (result) {
        is ChatSessionSaveResult.Failed -> result.message
        is ChatSessionSaveResult.Rejected -> result.reason
        else -> null
    }

    internal fun appendAssistant(
        text: String,
        isError: Boolean = false,
        toolActivities: List<ChatToolActivity> = emptyList(),
        actionProposals: List<ChatActionProposal> = emptyList(),
        historyImages: List<ChatHistoryImage> = emptyList(),
    ) {
        updateAndPersist {
            it.copy(
                sending = false,
                status = null,
                streamingMessageId = null,
                messages = it.messages + ChatUiMessage(
                    id = nextMessageId++,
                    role = ChatRole.ASSISTANT,
                    text = text,
                    isError = isError,
                    toolActivities = toolActivities,
                    actionProposals = actionProposals,
                    historyImages = historyImages,
                ),
            )
        }
    }

    /**
     * Marks the user message that triggered the failed send and appends a
     * controlled error, so the UI never stays in the "sending" state.
     */
    internal fun failUserMessage(userMessageId: Long, text: String) {
        updateAndPersist { current ->
            current.copy(
                sending = false,
                status = null,
                streamingMessageId = null,
                messages = current.messages.map { message ->
                    if (message.id == userMessageId) {
                        message.copy(isError = true)
                    } else {
                        message
                    }
                } + ChatUiMessage(
                    id = nextMessageId++,
                    role = ChatRole.ASSISTANT,
                    text = text,
                    isError = true,
                ),
            )
        }
    }

    companion object {
        /**
         * 保留原工厂入口；实现委托到顶层 [chatViewModelFactory]。
         */
        fun factory(
            container: AppContainer,
            promptId: String? = null,
        ): ViewModelProvider.Factory = chatViewModelFactory(container, promptId)
    }

}
