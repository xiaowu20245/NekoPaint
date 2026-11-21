package io.github.xiaowu20245.nekopaint.feature.chat

import androidx.lifecycle.viewModelScope
import io.github.xiaowu20245.nekopaint.data.repository.chat.ChatSessionOperationGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

fun ChatViewModel.confirmAction(messageId: Long, proposalId: String) {
        if (mode != ChatMode.AGENT) return
        val currentId = synchronized(sessionLock) { currentSessionId }
        if (hasBackgroundOperation(currentId)) {
            reportBackgroundBusy()
            return
        }
        val lease = sessionGate.tryAcquire(
            ChatSessionOperationGate.Kind.ACTION,
            currentId,
        ) ?: run {
            reportBackgroundBusy()
            return
        }
        val located = ChatActionLocator.find(
            messages = _state.value.messages,
            sessionId = synchronized(sessionLock) { currentSessionId },
            proposalId = proposalId,
        )
        if (located == null ||
            located.message.id != messageId ||
            located.proposal.state != ChatActionState.PENDING ||
            hasExecutingAction()
        ) {
            sessionGate.release(lease)
            return
        }
        val proposal = located.proposal
        val actionSessionId = synchronized(sessionLock) {
            currentSessionId ?: UUID.randomUUID().toString().also { created ->
                currentSessionId = created
                _state.update { it.copy(currentSessionId = created) }
            }
        }
        if (hasBackgroundOperation(actionSessionId)) {
            sessionGate.release(lease)
            reportBackgroundBusy()
            return
        }
        if (!actionRegistry.begin(actionSessionId, proposalId)) {
            sessionGate.release(lease)
            return
        }
        updateActionProposal(messageId, proposalId) {
            it.copy(state = ChatActionState.EXECUTING, resultMessage = null)
        }
        operationScope.launch {
            try {
                val result = try {
                    actionHandler.execute(proposal)
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) {
                        markActionFailed(
                            actionSessionId = actionSessionId,
                            messageId = messageId,
                            proposalId = proposalId,
                            message = "操作已取消",
                        )
                        throw throwable
                    }
                    Result.failure(throwable)
                }
                if (synchronized(sessionLock) { currentSessionId } != actionSessionId) {
                    persistActionOutcomeToSession(actionSessionId, proposalId, result)
                    return@launch
                }
                // 状态和成功后的结果消息一次写入、一次保存，避免双 persist 乱序。
                updateAndPersist { state ->
                    val updated = state.messages.map { message ->
                        if (message.id != messageId) {
                            message
                        } else {
                            message.copy(
                                actionProposals = message.actionProposals.map { current ->
                                    if (current.id != proposalId) {
                                        current
                                    } else {
                                        result.fold(
                                            onSuccess = { text ->
                                                current.copy(
                                                    state = ChatActionState.SUCCESS,
                                                    resultMessage = text,
                                                )
                                            },
                                            onFailure = { error ->
                                                current.copy(
                                                    state = ChatActionState.FAILED,
                                                    resultMessage = error.message ?: "执行失败",
                                                )
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }
                    val withOutcome = result.getOrNull()?.let { text ->
                        updated + ChatUiMessage(
                            id = nextMessageId++,
                            role = ChatRole.ASSISTANT,
                            text = text,
                        )
                    } ?: updated
                    state.copy(messages = withOutcome)
                }
                // 等终态落盘后再释放 registry，避免切换会话时把 EXECUTING 误判为进程死亡。
                awaitCurrentSave()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                if (synchronized(sessionLock) { currentSessionId } == actionSessionId) {
                    markActionFailed(
                        actionSessionId = actionSessionId,
                        messageId = messageId,
                        proposalId = proposalId,
                        message = throwable.message ?: "执行失败",
                    )
                } else {
                    runCatching {
                        persistActionOutcomeToSession(
                            actionSessionId,
                            proposalId,
                            Result.failure(throwable),
                        )
                    }
                }
            } finally {
                actionRegistry.finish(actionSessionId, proposalId)
                sessionGate.release(lease)
            }
        }
    }

internal suspend fun ChatViewModel.persistActionOutcomeToSession(
        sessionId: String?,
        proposalId: String,
        result: Result<String>,
    ) {
        val targetId = sessionId
        if (targetId == null) {
            _state.update { it.copy(sessionError = "找不到动作所属会话") }
            return
        }
        val summary = _state.value.sessions.firstOrNull { it.id == targetId }
            ?: historyStore.listSessions().firstOrNull { it.id == targetId }
        if (summary == null) {
            _state.update { it.copy(sessionError = "找不到原会话，动作结果未保存") }
            return
        }
        val messages = historyStore.loadSession(
            targetId,
            actionRegistry.activeProposalIds(targetId),
        ).toMutableList()
        val index = messages.indexOfFirst { message ->
            message.actionProposals.any { it.id == proposalId }
        }
        if (index < 0) {
            _state.update { it.copy(sessionError = "找不到原会话中的动作结果") }
            return
        }
        val message = messages[index]
        messages[index] = message.copy(
            actionProposals = message.actionProposals.map { proposal ->
                if (proposal.id != proposalId) {
                    proposal
                } else {
                    result.fold(
                        onSuccess = { text ->
                            proposal.copy(state = ChatActionState.SUCCESS, resultMessage = text)
                        },
                        onFailure = { error ->
                            proposal.copy(
                                state = ChatActionState.FAILED,
                                resultMessage = error.message ?: "执行失败",
                            )
                        },
                    )
                }
            },
        )
        result.getOrNull()?.let { text ->
            val nextId = (messages.maxOfOrNull { it.id } ?: 0L) + 1L
            messages += ChatUiMessage(
                id = nextId,
                role = ChatRole.ASSISTANT,
                text = text,
            )
        }
        // 先等该会话已有的保存完成，再由 store 在写锁内分配最新 revision。
        synchronized(sessionLock) { pendingSaveJobs[targetId] }?.join()
        val saved = historyStore.saveSessionWithNextRevision(
            sessionId = targetId,
            promptId = summary.promptId,
            title = summary.title,
            mode = summary.mode,
            messages = messages,
        )
        val revisionAfterSave = historyStore.maxRevision() + 1L
        synchronized(sessionLock) {
            nextRevision = maxOf(nextRevision, revisionAfterSave)
        }
        if (saved is ChatSessionSaveResult.Saved ||
            saved is ChatSessionSaveResult.Unchanged
        ) {
            val sessions = historyStore.listSessions()
            _state.update {
                it.copy(
                    sessions = sessions,
                    sessionError = "动作结果已写入原会话",
                )
            }
        } else {
            _state.update { it.copy(sessionError = "动作结果写回原会话失败") }
        }
    }

fun ChatViewModel.cancelAction(messageId: Long, proposalId: String) {
        if (hasActiveSessionOperation()) return
        val proposal = _state.value.messages
            .firstOrNull { it.id == messageId }
            ?.actionProposals
            ?.firstOrNull { it.id == proposalId }
            ?: return
        if (proposal.state != ChatActionState.PENDING) return
        updateActionProposal(messageId, proposalId) {
            it.copy(state = ChatActionState.CANCELLED)
        }
    }

fun ChatViewModel.selectPromptCandidate(
        messageId: Long,
        proposalId: String,
        candidateId: String,
    ) {
        if (hasActiveSessionOperation()) return
        val proposal = _state.value.messages
            .firstOrNull { it.id == messageId }
            ?.actionProposals
            ?.firstOrNull { it.id == proposalId }
            ?: return
        if (proposal.action != ChatTaskAction.SUBMIT ||
            proposal.state != ChatActionState.PENDING
        ) {
            return
        }
        val option = proposal.promptOptions.firstOrNull { it.id == candidateId } ?: return
        updateActionProposal(messageId, proposalId) {
            it.copy(
                promptCandidateId = option.id,
                promptCandidateLabel = option.label,
            )
        }
    }

fun ChatViewModel.toggleInstallRestart(messageId: Long, proposalId: String) {
        if (mode != ChatMode.AGENT) return
        if (hasActiveSessionOperation()) return
        val proposal = _state.value.messages
            .firstOrNull { it.id == messageId }
            ?.actionProposals
            ?.firstOrNull { it.id == proposalId }
            ?: return
        if (proposal.action != ChatTaskAction.INSTALL_NODES ||
            proposal.state != ChatActionState.PENDING
        ) {
            return
        }
        updateActionProposal(messageId, proposalId) {
            it.copy(restartAfterInstall = !it.restartAfterInstall)
        }
    }

fun ChatViewModel.savePreset(messageId: Long, proposalId: String, name: String) {
        if (mode != ChatMode.AGENT) return
        if (hasActiveSessionOperation()) {
            reportBackgroundBusy()
            return
        }
        val proposal = _state.value.messages
            .firstOrNull { it.id == messageId }
            ?.actionProposals
            ?.firstOrNull { it.id == proposalId }
            ?: return
        if (proposal.action != ChatTaskAction.SUBMIT ||
            proposal.state != ChatActionState.SUCCESS ||
            proposal.presetSaved ||
            proposal.presetSaving ||
            name.isBlank()
        ) {
            return
        }
        updateActionProposal(messageId, proposalId) {
            it.copy(presetSaving = true, presetError = null)
        }
        viewModelScope.launch {
            val result = actionHandler.savePreset(proposal, name)
            updateActionProposal(messageId, proposalId) { current ->
                result.fold(
                    onSuccess = { message ->
                        current.copy(
                            presetSaving = false,
                            presetSaved = true,
                            presetName = name.trim(),
                            presetError = null,
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            presetSaving = false,
                            presetError = error.message ?: "保存预设失败",
                        )
                    },
                )
            }
        }
    }

internal fun ChatViewModel.updateActionProposal(
        messageId: Long,
        proposalId: String,
        transform: (ChatActionProposal) -> ChatActionProposal,
    ) {
        updateAndPersist { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id != messageId) {
                        message
                    } else {
                        message.copy(
                            actionProposals = message.actionProposals.map { proposal ->
                                if (proposal.id == proposalId) transform(proposal) else proposal
                            },
                        )
                    }
                },
            )
        }
    }
