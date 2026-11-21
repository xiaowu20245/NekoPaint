package io.github.xiaowu20245.nekopaint.feature.chat

import androidx.lifecycle.viewModelScope
import io.github.xiaowu20245.nekopaint.data.repository.chat.ChatSessionOperationGate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun ChatViewModel.hasExecutingAction(): Boolean =
        ChatActionGate.hasExecutingAction(_state.value.messages)

internal fun ChatViewModel.acquireSendLease(sessionId: String): ChatSessionOperationGate.Lease? =
        sessionGate.tryAcquire(
            ChatSessionOperationGate.Kind.SEND,
            sessionId,
        ) ?: run {
            reportBackgroundBusy()
            null
        }

internal fun ChatViewModel.acquireSessionMutation(        kind: ChatSessionOperationGate.Kind,
        sessionId: String? = null,
    ): ChatSessionOperationGate.Lease? {
        if (!ChatActionGate.canMutateSession(_state.value.sending, _state.value.messages)) {
            return null
        }
        val currentId = synchronized(sessionLock) { currentSessionId }
        if (hasBackgroundOperation(currentId)) {
            reportBackgroundBusy()
            return null
        }
        when (kind) {
            ChatSessionOperationGate.Kind.SWITCH -> {
                // 目标会话仍在后台发送时不能切入，避免看到半截消息后又被旧发送覆盖。
                if (sessionId != null && sendRegistry.isActive(sessionId)) {
                    reportBackgroundBusy()
                    return null
                }
            }

            ChatSessionOperationGate.Kind.DELETE -> {
                if (hasBackgroundOperation(sessionId)) {
                    reportBackgroundBusy()
                    return null
                }
            }

            else -> Unit
        }
        return sessionGate.tryAcquire(kind, setOfNotNull(currentId, sessionId)) ?: run {
            reportBackgroundBusy()
            null
        }
    }

internal fun ChatViewModel.hasBackgroundOperation(sessionId: String?): Boolean =
        sessionId != null && (
            sendRegistry.isActive(sessionId) ||
                actionRegistry.activeProposalIds(sessionId).isNotEmpty()
            )

internal fun ChatViewModel.hasActiveSessionOperation(): Boolean {
        val currentId = synchronized(sessionLock) { currentSessionId }
        return hasExecutingAction() || hasBackgroundOperation(currentId)
    }

internal fun ChatViewModel.reportBackgroundBusy() {
        _state.update { it.copy(sessionError = "后台操作尚未完成，请稍后再试") }
    }

    /** 后台动作/发送完成后，把原会话的终态和结果消息合并回当前 UI。 */
internal suspend fun ChatViewModel.refreshCurrentSessionFromStore(sessionId: String) {
        // 先让本地编辑落盘；之后的合并仍保留调用期间产生的本地状态。
        awaitCurrentSave()
        val stored = runCatching {
            hydrateStoredImages(
                historyStore.loadSession(
                    sessionId,
                    actionRegistry.activeProposalIds(sessionId),
                ),
            )
        }.getOrElse { error ->
            _state.update {
                it.copy(sessionError = "刷新会话失败：${error.message ?: "未知错误"}")
            }
            return
        }
        synchronized(sessionLock) {
            if (currentSessionId != sessionId || _state.value.sending) return@synchronized
            val current = _state.value.messages
            if (current.isEmpty()) {
                nextMessageId = (stored.maxOfOrNull { it.id } ?: 0L) + 1L
                _state.update {
                    it.copy(
                        messages = stored,
                        taskContext = currentTaskContext(),
                    )
                }
                return@synchronized
            }

            val storedProposals = stored
                .flatMap { it.actionProposals }
                .associateBy { it.id }
            val merged = current.map { message ->
                message.copy(
                    actionProposals = message.actionProposals.map { proposal ->
                        val remote = storedProposals[proposal.id]
                        if (remote == null) {
                            proposal
                        } else {
                            proposal.copy(
                                state = mergeProposalState(
                                    local = proposal,
                                    remote = remote,
                                    active = actionRegistry.isActive(
                                        sessionId,
                                        proposal.id,
                                    ),
                                ),
                                resultMessage = remote.resultMessage
                                    ?: proposal.resultMessage,
                                presetSaved = proposal.presetSaved || remote.presetSaved,
                                presetName = proposal.presetName ?: remote.presetName,
                                presetSaving = false,
                                presetError = remote.presetError ?: proposal.presetError,
                            )
                        }
                    },
                )
            }
            val localIds = current.mapTo(mutableSetOf()) { it.id }
            val localSignatures = current.mapTo(mutableSetOf()) { it.role to it.text }
            val extras = stored.mapNotNull { message ->
                val signature = message.role to message.text
                if (message.id !in localIds && signature !in localSignatures) {
                    message.copy(id = nextMessageId++)
                } else {
                    null
                }
            }
            val mergedMessages = merged + extras
            nextMessageId = maxOf(
                nextMessageId,
                (mergedMessages.maxOfOrNull { it.id } ?: 0L) + 1L,
            )
            _state.update {
                it.copy(
                    messages = mergedMessages,
                    taskContext = currentTaskContext(),
                )
            }
        }
    }

    /**
     * 远程 PENDING 不能覆盖本地终态/执行态；远程终态优先。
     */
internal fun ChatViewModel.mergeProposalState(
        local: ChatActionProposal,
        remote: ChatActionProposal,
        active: Boolean,
    ): ChatActionState = when (remote.state) {
        ChatActionState.SUCCESS,
        ChatActionState.FAILED,
        ChatActionState.EXECUTING,
        ChatActionState.CANCELLED,
        -> remote.state

        ChatActionState.PENDING -> when (local.state) {
            ChatActionState.CANCELLED -> ChatActionState.CANCELLED
            ChatActionState.EXECUTING -> if (active) {
                ChatActionState.EXECUTING
            } else {
                ChatActionState.FAILED
            }

            ChatActionState.SUCCESS,
            ChatActionState.FAILED,
            -> local.state

            ChatActionState.PENDING -> ChatActionState.PENDING
        }
    }

internal fun ChatViewModel.markActionFailed(
        actionSessionId: String,
        messageId: Long,
        proposalId: String,
        message: String,
    ) {
        if (synchronized(sessionLock) { currentSessionId } != actionSessionId) return
        runCatching {
            updateActionProposal(messageId, proposalId) { proposal ->
                if (proposal.state == ChatActionState.EXECUTING) {
                    proposal.copy(
                        state = ChatActionState.FAILED,
                        resultMessage = message,
                    )
                } else {
                    proposal
                }
            }
        }
    }

fun ChatViewModel.clearSessionError() {
        _state.update { it.copy(sessionError = null) }
    }

internal fun ChatViewModel.sessionTitle(messages: List<ChatUiMessage>): String {
        currentTaskContext()?.let { return it.title }
        return messages.firstOrNull {
            it.role == ChatRole.USER && it.text.isNotBlank()
        }?.text
            ?.lineSequence()
            ?.firstOrNull()
            ?.trim()
            ?.take(28)
            ?.takeIf { it.isNotBlank() }
            ?: "新会话"
    }

fun ChatViewModel.newSession() {
        val lease = acquireSessionMutation(ChatSessionOperationGate.Kind.SWITCH) ?: return
        viewModelScope.launch {
            try {
                val result = awaitCurrentSave()
                if (!sessionGate.isCurrent(lease)) return@launch
                saveFailureText(result)?.let { error ->
                    _state.update { it.copy(sessionError = error) }
                    return@launch
                }
                val applied = synchronized(sessionLock) {
                    if (!sessionGate.isCurrent(lease) ||
                        !ChatActionGate.canMutateSession(
                            _state.value.sending,
                            _state.value.messages,
                        )
                    ) {
                        return@synchronized false
                    }
                    currentSessionId = null
                    taskPromptId = null
                    mode = defaultMode
                    _state.update {
                        it.copy(
                            messages = emptyList(),
                            currentSessionId = null,
                            contextPromptId = null,
                            taskContext = null,
                            sending = false,
                            status = null,
                            streamingMessageId = null,
                            mode = defaultMode,
                            sessionError = null,
                        )
                    }
                    true
                }
                if (!applied) return@launch
            } finally {
                sessionGate.release(lease)
            }
        }
    }

fun ChatViewModel.switchMode(newMode: ChatMode) {
        if (!ChatActionGate.canSwitchMode(_state.value.sending, _state.value.messages) ||
            mode == newMode
        ) {
            return
        }
        val currentId = synchronized(sessionLock) { currentSessionId }
        if (hasBackgroundOperation(currentId)) {
            reportBackgroundBusy()
            return
        }
        val lease = sessionGate.tryAcquire(
            ChatSessionOperationGate.Kind.SWITCH,
            currentId,
        ) ?: run {
            reportBackgroundBusy()
            return
        }
        try {
            synchronized(sessionLock) {
                if (!ChatActionGate.canSwitchMode(_state.value.sending, _state.value.messages)) {
                    return
                }
                mode = newMode
                _state.update {
                    it.copy(
                        mode = newMode,
                        status = null,
                    )
                }
                if (currentSessionId != null) {
                    persistMessages()
                }
            }
        } finally {
            sessionGate.release(lease)
        }
    }

fun ChatViewModel.switchSession(sessionId: String) {
        if (_state.value.currentSessionId == sessionId) return
        val lease = acquireSessionMutation(
            ChatSessionOperationGate.Kind.SWITCH,
            sessionId,
        ) ?: return
        viewModelScope.launch {
            try {
                val saveResult = awaitCurrentSave()
                if (!sessionGate.isCurrent(lease)) return@launch
                saveFailureText(saveResult)?.let { error ->
                    _state.update { it.copy(sessionError = error) }
                    return@launch
                }
                val summary = _state.value.sessions.firstOrNull { it.id == sessionId }
                    ?: return@launch
                var applied = false
                var attempts = 0
                while (!applied && attempts < MAX_SESSION_LOAD_ATTEMPTS) {
                    attempts++
                    val version = actionRegistry.version(sessionId)
                    val activeProposalIds = actionRegistry.activeProposalIds(sessionId)
                    val messages = runCatching {
                        hydrateStoredImages(historyStore.loadSession(sessionId, activeProposalIds))
                    }.getOrElse { error ->
                        _state.update {
                            it.copy(sessionError = "加载会话失败：${error.message ?: "未知错误"}")
                        }
                        return@launch
                    }
                    if (!sessionGate.isCurrent(lease)) return@launch
                    var shouldReturn = false
                    var changedDuringApply = false
                    applied = synchronized(sessionLock) {
                        if (!sessionGate.isCurrent(lease) ||
                            !ChatActionGate.canMutateSession(
                                _state.value.sending,
                                _state.value.messages,
                            )
                        ) {
                            shouldReturn = true
                            return@synchronized false
                        }
                        if (actionRegistry.version(sessionId) != version) {
                            changedDuringApply = true
                            return@synchronized false
                        }
                        taskPromptId = summary.promptId
                        mode = summary.mode
                        nextMessageId = (messages.maxOfOrNull { it.id } ?: 0L) + 1L
                        currentSessionId = sessionId
                        _state.update {
                            it.copy(
                                messages = messages,
                                currentSessionId = sessionId,
                                contextPromptId = summary.promptId,
                                taskContext = currentTaskContext(),
                                mode = summary.mode,
                                sending = false,
                                status = null,
                                streamingMessageId = null,
                            )
                        }
                        true
                    }
                    if (shouldReturn) return@launch
                    if (applied && actionRegistry.version(sessionId) != version) {
                        // load 期间动作已完成：丢弃旧快照，重新读取终态。
                        applied = false
                        changedDuringApply = true
                    }
                    if (!applied && !changedDuringApply) return@launch
                }
                if (!applied) {
                    _state.update { it.copy(sessionError = "会话正在更新，请稍后重试") }
                }
            } finally {
                sessionGate.release(lease)
            }
        }
    }

fun ChatViewModel.deleteSession(sessionId: String) {
        if (_state.value.sending) return
        if (actionRegistry.activeProposalIds(sessionId).isNotEmpty()) return
        val lease = acquireSessionMutation(
            ChatSessionOperationGate.Kind.DELETE,
            sessionId,
        ) ?: return
        viewModelScope.launch {
            try {
                val messages = runCatching {
                    historyStore.loadSession(
                        sessionId,
                        actionRegistry.activeProposalIds(sessionId),
                    )
                }.getOrDefault(emptyList())
                if (!sessionGate.isCurrent(lease)) return@launch
                if (!ChatActionGate.canMutateSession(
                        _state.value.sending,
                        _state.value.messages,
                    )
                ) {
                    return@launch
                }
                if (actionRegistry.activeProposalIds(sessionId).isNotEmpty()) {
                    return@launch
                }
                val imageIds = messages.mapNotNull { it.imageId }
                val result = historyStore.deleteSession(sessionId)
                if (result is ChatSessionSaveResult.Failed) {
                    _state.update { it.copy(sessionError = result.message) }
                    return@launch
                }
                val revisionAfterDelete = historyStore.maxRevision() + 1L
                synchronized(sessionLock) {
                    nextRevision = maxOf(nextRevision, revisionAfterDelete)
                }
                imageStore.delete(imageIds)
                val sessions = historyStore.listSessions()
                synchronized(sessionLock) {
                    if (!sessionGate.isCurrent(lease)) return@synchronized
                    if (currentSessionId == sessionId) {
                        currentSessionId = null
                        taskPromptId = null
                        nextMessageId = 1L
                        mode = defaultMode
                        _state.update {
                            it.copy(
                                messages = emptyList(),
                                currentSessionId = null,
                                contextPromptId = null,
                                taskContext = null,
                                sessions = sessions,
                                sending = false,
                                status = null,
                                streamingMessageId = null,
                                mode = defaultMode,
                            )
                        }
                    } else {
                        _state.update { it.copy(sessions = sessions) }
                    }
                }
            } finally {
                sessionGate.release(lease)
            }
        }
    }

fun ChatViewModel.renameSession(sessionId: String, title: String) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        if (hasBackgroundOperation(sessionId)) {
            reportBackgroundBusy()
            return
        }
        viewModelScope.launch {
            runCatching { historyStore.renameSession(sessionId, trimmed) }
                .onFailure {
                    _state.update { state -> state.copy(sessionError = "重命名会话失败") }
                    return@launch
                }
            val revision = historyStore.maxRevision() + 1L
            synchronized(sessionLock) { nextRevision = maxOf(nextRevision, revision) }
            val sessions = historyStore.listSessions()
            _state.update { it.copy(sessions = sessions) }
        }
    }

fun ChatViewModel.togglePinned(sessionId: String, pinned: Boolean) {
        if (hasBackgroundOperation(sessionId)) {
            reportBackgroundBusy()
            return
        }
        viewModelScope.launch {
            runCatching { historyStore.setPinned(sessionId, pinned) }
                .onFailure {
                    _state.update { state -> state.copy(sessionError = "更新会话置顶失败") }
                    return@launch
                }
            val revision = historyStore.maxRevision() + 1L
            synchronized(sessionLock) { nextRevision = maxOf(nextRevision, revision) }
            val sessions = historyStore.listSessions()
            _state.update { it.copy(sessions = sessions) }
        }
    }
