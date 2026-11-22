package io.github.xiaowu20245.nekopaint.feature.history

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.QueueItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord
import io.github.xiaowu20245.nekopaint.core.workflow.HistoryPromptMetadata
import io.github.xiaowu20245.nekopaint.core.workflow.HistoryPromptMetadataParser
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class ExtractedTaskMetadata(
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
) {
    val sizeText: String?
        get() = if (width != null && height != null) "${width}x${height}" else null

    val samplerText: String?
        get() = when {
            sampler != null && scheduler != null -> "$sampler / $scheduler"
            sampler != null -> sampler
            scheduler != null -> scheduler
            else -> null
        }
}

object HistoryMetadataExtractor {

    fun extract(task: TaskRecord?): ExtractedTaskMetadata {
        if (task == null || task.values.isEmpty()) return ExtractedTaskMetadata()
        return HistoryPromptMetadataParser.fromValues(task.values).toExtracted()
    }

    /** 历史参数优先使用本地 TaskRecord；缺失时回退到 /history 返回的完整 prompt。 */
    fun extract(task: TaskRecord?, entry: HistoryEntry?): ExtractedTaskMetadata {
        val fromTask = extract(task)
        if (entry == null) return fromTask
        return fromTask.copy(
            prompt = fromTask.prompt ?: entry.prompt,
            negativePrompt = fromTask.negativePrompt ?: entry.negativePrompt,
            seed = fromTask.seed ?: entry.seed,
            steps = fromTask.steps ?: entry.steps,
            cfg = fromTask.cfg ?: entry.cfg,
            sampler = fromTask.sampler ?: entry.sampler,
            scheduler = fromTask.scheduler ?: entry.scheduler,
            model = fromTask.model ?: entry.model,
            width = fromTask.width ?: entry.width,
            height = fromTask.height ?: entry.height,
        )
    }

    private fun HistoryPromptMetadata.toExtracted(): ExtractedTaskMetadata =
        ExtractedTaskMetadata(
            prompt = prompt,
            negativePrompt = negativePrompt,
            seed = seed,
            steps = steps,
            cfg = cfg,
            sampler = sampler,
            scheduler = scheduler,
            model = model,
            width = width,
            height = height,
        )

    fun extractPrompt(task: TaskRecord?, item: QueueItem?): String? {
        val fromTask = extract(task).prompt
        if (!fromTask.isNullOrBlank()) return fromTask

        val promptObj = item?.prompt ?: return null
        for ((_, nodeElement) in promptObj) {
            val node = nodeElement as? JsonObject ?: continue
            val classType = (node["class_type"] as? JsonPrimitive)?.contentOrNull
            if (classType == "CLIPTextEncode") {
                val inputs = node["inputs"] as? JsonObject ?: continue
                val text = (inputs["text"] as? JsonPrimitive)?.contentOrNull
                if (!text.isNullOrBlank()) {
                    return text
                }
            }
        }
        return null
    }
}
