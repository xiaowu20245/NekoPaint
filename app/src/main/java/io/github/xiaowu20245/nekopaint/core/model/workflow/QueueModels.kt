package io.github.xiaowu20245.nekopaint.core.model.workflow

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

data class QueueItem(
    val number: Int?,
    val promptId: String,
    val clientId: String?,
    val prompt: JsonObject?,
    val nodeTitles: Map<String, String>,
)

data class QueueSnapshot(
    val running: List<QueueItem>,
    val pending: List<QueueItem>,
    val updatedAt: Long,
)

@Serializable
enum class HistoryOutputKind {
    VIDEO,
    AUDIO,
    THREE_D,
    TEXT,
    FILE,
}

@Serializable
data class HistoryOutputItem(
    val kind: HistoryOutputKind,
    val label: String,
    val type: String = "output",
)

@Serializable
data class HistoryImage(
    val filename: String,
    val subfolder: String,
    val type: String,
    val url: String? = null,
)

@Serializable
data class HistoryEntry(
    val promptId: String,
    val serverId: String = "",
    val status: String,
    val completed: Boolean,
    val timestamp: Long?,
    val startedAt: Long?,
    val finishedAt: Long?,
    val images: List<HistoryImage>,
    val otherOutputs: List<HistoryOutputItem> = emptyList(),
    val errorNodeId: String?,
    val errorMessage: String?,
    val prompt: String? = null,
    val negativePrompt: String? = null,
    val seed: String? = null,
    val steps: String? = null,
    val cfg: String? = null,
    val sampler: String? = null,
    val scheduler: String? = null,
    val model: String? = null,
    val width: String? = null,
    val height: String? = null,
)

/** 当前运行任务的最新采样预览帧。 */
class TaskPreview(
    val promptId: String,
    val mimeType: String,
    val bytes: ByteArray,
    val receivedAt: Long,
)

data class TaskProgress(
    val promptId: String,
    val status: String,
    val currentNode: String?,
    val currentNodeLabel: String?,
    val value: Double?,
    val max: Double?,
    val completedNodes: Int = 0,
    val totalNodes: Int = 0,
    val overallPercent: Float? = null,
    /** 当前节点开始时间；缺失时隐藏 ETA，避免用整任务耗时误算。 */
    val nodeStartedAt: Long? = null,
)
