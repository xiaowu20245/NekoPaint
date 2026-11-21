package io.github.xiaowu20245.nekopaint.feature.chat

import android.net.Uri
import io.github.xiaowu20245.nekopaint.core.network.AiChatMessage
import io.github.xiaowu20245.nekopaint.core.network.AiToolCall
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

fun ChatViewModel.send(text: String, imageUri: Uri?) {
        val trimmed = text.trim()
        if (_state.value.sending || (trimmed.isEmpty() && imageUri == null)) return
        if (hasExecutingAction()) return

        val sendSessionId = synchronized(sessionLock) {
            currentSessionId ?: UUID.randomUUID().toString().also { created ->
                currentSessionId = created
                _state.update { it.copy(currentSessionId = created) }
            }
        }
        // 发送必须先拿到该会话的 SEND lease：切换/删除等待期间以及动作执行期间都直接拒绝。
        val lease = acquireSendLease(sendSessionId) ?: return
        if (hasBackgroundOperation(sendSessionId)) {
            sessionGate.release(lease)
            reportBackgroundBusy()
            return
        }
        if (!config.isConfigured) {
            try {
                appendAssistant(
                    text = "尚未配置 AI 助手，请先在设置中填写 Base URL 和文本模型。",
                    isError = true,
                )
            } finally {
                sessionGate.release(lease)
            }
            return
        }

        // 历史数据可能在进入聊天后才刷新，这里同步一次关联任务信息。
        refreshTaskContext()

        if (!sendRegistry.begin(sendSessionId)) {
            sessionGate.release(lease)
            reportBackgroundBusy()
            return
        }
        val userText = if (trimmed.isEmpty()) "请分析这张图片。" else trimmed
        val imageId = if (imageUri != null) UUID.randomUUID().toString() else null
        val userMessageId = synchronized(sessionLock) { nextMessageId++ }
        val userMessage = ChatUiMessage(
            id = userMessageId,
            role = ChatRole.USER,
            text = userText,
            imageUri = imageUri,
            imageId = imageId,
        )
        try {
            updateAndPersist {
                it.copy(messages = it.messages + userMessage, sending = true)
            }
        } catch (throwable: Throwable) {
            sendRegistry.finish(sendSessionId)
            sessionGate.release(lease)
            throw throwable
        }
        val sessionForProposals = sendSessionId

        appScope.launch {
            try {
                if (!privacySanitizer.awaitReady()) {
                    failUserMessage(
                        userMessageId = userMessage.id,
                        text = "无法加载服务器隐私配置，已停止发送。请稍后重试。",
                    )
                    return@launch
                }
                val imageData = if (imageUri != null) {
                    val result = imageEncoder.toDataUrl(imageUri)
                    val data = result.getOrElse { error ->
                        failUserMessage(
                            userMessageId = userMessage.id,
                            text = "图片处理失败：${error.message ?: "无法读取图片"}",
                        )
                        return@launch
                    }
                    _state.update { current ->
                        current.copy(
                            messages = current.messages.map { message ->
                                if (message.id == userMessage.id) {
                                    message.copy(imageDataUrl = data)
                                } else {
                                    message
                                }
                            },
                        )
                    }
                    if (imageId != null) {
                        runCatching { imageStore.save(imageId, data) }
                    }
                    data
                } else {
                    null
                }

                val history = _state.value.messages
                    .filterNot { it.isError }
                    .filter { it.text.isNotBlank() }
                    .takeLast(MAX_CONTEXT_MESSAGES)
                    .map { message ->
                        AiChatMessage(
                            role = message.role.apiRole,
                            content = if (message.role == ChatRole.ASSISTANT) {
                                privacySanitizer.sanitize(message.text)
                            } else {
                                message.text
                            },
                            imageDataUrl = message.imageDataUrl,
                        )
                    }

                answer(
                    userText = userText,
                    history = history,
                ).fold(
                    onSuccess = { reply ->
                        val streamedId = reply.streamedMessageId
                        if (streamedId != null) {
                            finalizeAssistant(
                                id = streamedId,
                                text = reply.text.trim(),
                                toolActivities = reply.toolActivities,
                                actionProposals = reply.actionProposals.map {
                                    it.copy(sessionId = sessionForProposals)
                                },
                                historyImages = reply.historyImages,
                            )
                        } else {
                            appendAssistant(
                                text = reply.text.trim(),
                                toolActivities = reply.toolActivities,
                                actionProposals = reply.actionProposals.map {
                                    it.copy(sessionId = sessionForProposals)
                                },
                                historyImages = reply.historyImages,
                            )
                        }
                    },
                    onFailure = { error ->
                        appendAssistant(
                            text = "调用失败：${error.message ?: "请检查网络和模型配置"}",
                            isError = true,
                        )
                    },
                )
            } finally {
                // 终态落盘后再撤销发送登记，新实例切入时能读到完整回复。
                try {
                    awaitCurrentSave()
                } finally {
                    sendRegistry.finish(sendSessionId)
                    sessionGate.release(lease)
                }
            }
        }
    }

    /**
     * 用户从工具面板直接调用只读工具，不经过模型决策。
     */
fun ChatViewModel.runTool(toolName: String, label: String) {
        if (_state.value.sending) return
        if (toolName !in ChatToolPolicy.readOnlyTools) return
        if (hasExecutingAction()) return
        val sendSessionId = synchronized(sessionLock) {
            currentSessionId ?: UUID.randomUUID().toString().also { created ->
                currentSessionId = created
                _state.update { it.copy(currentSessionId = created) }
            }
        }
        val lease = acquireSendLease(sendSessionId) ?: return
        if (hasBackgroundOperation(sendSessionId)) {
            sessionGate.release(lease)
            reportBackgroundBusy()
            return
        }
        if (!sendRegistry.begin(sendSessionId)) {
            sessionGate.release(lease)
            reportBackgroundBusy()
            return
        }
        val userMessage = ChatUiMessage(
            id = synchronized(sessionLock) { nextMessageId++ },
            role = ChatRole.USER,
            text = "使用工具：$label",
        )
        try {
            updateAndPersist {
                it.copy(
                    messages = it.messages + userMessage,
                    sending = true,
                    status = toolStatus(toolName),
                )
            }
        } catch (throwable: Throwable) {
            sendRegistry.finish(sendSessionId)
            sessionGate.release(lease)
            throw throwable
        }
        appScope.launch {
            try {
                val args = buildJsonObject {
                    taskPromptId?.let { put("promptId", it) }
                }
                val call = AiToolCall(
                    id = "manual-${UUID.randomUUID()}",
                    name = toolName,
                    arguments = args.toString(),
                )
                val execution = toolRegistry.execute(
                    mode = mode,
                    call = call,
                    fallbackPromptId = taskPromptId,
                    attachments = emptyList(),
                    direct = true,
                )
                val activity = toolRegistry.describe(call, taskPromptId)
                    .copy(isError = execution.isError)
                appendAssistant(
                    text = execution.content,
                    isError = execution.isError,
                    toolActivities = listOf(activity),
                    historyImages = execution.historyImages,
                )
            } finally {
                try {
                    awaitCurrentSave()
                } finally {
                    sendRegistry.finish(sendSessionId)
                    sessionGate.release(lease)
                }
            }
        }
    }

    /**
     * 用户从图片工具面板直接调用视觉模型，不经过文本模型。
     */
fun ChatViewModel.runImageTool(imageUri: Uri?, mode: String, question: String?) {
        if (imageUri == null || _state.value.sending) return
        val trimmedQuestion = question?.trim().orEmpty()
        val label = when (mode) {
            "tags" -> "提取这张图片的标签"
            "describe" -> "描述这张图片"
            "question" -> trimmedQuestion.takeIf { it.isNotBlank() } ?: return
            else -> return
        }
        if (hasExecutingAction()) return
        val sendSessionId = synchronized(sessionLock) {
            currentSessionId ?: UUID.randomUUID().toString().also { created ->
                currentSessionId = created
                _state.update { it.copy(currentSessionId = created) }
            }
        }
        val lease = acquireSendLease(sendSessionId) ?: return
        if (hasBackgroundOperation(sendSessionId)) {
            sessionGate.release(lease)
            reportBackgroundBusy()
            return
        }
        if (!sendRegistry.begin(sendSessionId)) {
            sessionGate.release(lease)
            reportBackgroundBusy()
            return
        }
        val imageId = UUID.randomUUID().toString()
        val userMessage = ChatUiMessage(
            id = synchronized(sessionLock) { nextMessageId++ },
            role = ChatRole.USER,
            text = label,
            imageUri = imageUri,
            imageId = imageId,
        )
        try {
            updateAndPersist {
                it.copy(
                    messages = it.messages + userMessage,
                    sending = true,
                    status = ChatStatus.VISION,
                )
            }
        } catch (throwable: Throwable) {
            sendRegistry.finish(sendSessionId)
            sessionGate.release(lease)
            throw throwable
        }
        val viewModel = this
        appScope.launch {
            try {
                val data = imageEncoder.toDataUrl(imageUri).getOrElse { error ->
                    appendAssistant(
                        text = "图片处理失败：${error.message ?: "无法读取图片"}",
                        isError = true,
                    )
                    return@launch
                }
                _state.update { current ->
                    current.copy(
                        messages = current.messages.map { message ->
                            if (message.id == userMessage.id) {
                                message.copy(imageDataUrl = data)
                            } else {
                                message
                            }
                        },
                    )
                }
                runCatching { imageStore.save(imageId, data) }
                val args = buildJsonObject {
                    put("mode", mode)
                    if (mode == "question") put("question", trimmedQuestion)
                }
                val call = AiToolCall(
                    id = "manual-${UUID.randomUUID()}",
                    name = "analyze_image",
                    arguments = args.toString(),
                )
                val execution = toolRegistry.execute(
                    mode = viewModel.mode,
                    call = call,
                    fallbackPromptId = taskPromptId,
                    attachments = currentImageAttachments(),
                    direct = true,
                )
                val activity = toolRegistry.describe(call, taskPromptId)
                    .copy(isError = execution.isError)
                appendAssistant(
                    text = execution.content,
                    isError = execution.isError,
                    toolActivities = listOf(activity),
                    historyImages = execution.historyImages,
                )
            } finally {
                try {
                    awaitCurrentSave()
                } finally {
                    sendRegistry.finish(sendSessionId)
                    sessionGate.release(lease)
                }
            }
        }
    }
