package io.github.xiaowu20245.nekopaint.feature.chat

import android.net.Uri

enum class ChatRole(val apiRole: String) {
    USER("user"),
    ASSISTANT("assistant"),
}

enum class ChatStatus {
    THINKING,
    QUEUE,
    HISTORY,
    WORKFLOW,
    DIAGNOSE,
    ACTION,
    VISION,
    FINALIZE,
}

data class ChatUiMessage(
    val id: Long,
    val role: ChatRole,
    val text: String,
    val imageUri: Uri? = null,
    val imageId: String? = null,
    val imageDataUrl: String? = null,
    val isError: Boolean = false,
    val toolActivities: List<ChatToolActivity> = emptyList(),
    val actionProposals: List<ChatActionProposal> = emptyList(),
    val historyImages: List<ChatHistoryImage> = emptyList(),
)

data class ChatUiState(
    val messages: List<ChatUiMessage> = emptyList(),
    val sending: Boolean = false,
    val configured: Boolean = false,
    val visionConfigured: Boolean = false,
    val modelLabel: String = "",
    val status: ChatStatus? = null,
    val contextPromptId: String? = null,
    val taskContext: ChatTaskContext? = null,
    val streamingMessageId: Long? = null,
    val currentSessionId: String? = null,
    val sessions: List<ChatSessionSummary> = emptyList(),
    val mode: ChatMode = ChatMode.CHAT,
    val sessionError: String? = null,
)

internal data class ChatAnswer(
    val text: String,
    val toolActivities: List<ChatToolActivity> = emptyList(),
    val streamedMessageId: Long? = null,
    val actionProposals: List<ChatActionProposal> = emptyList(),
    val historyImages: List<ChatHistoryImage> = emptyList(),
)
