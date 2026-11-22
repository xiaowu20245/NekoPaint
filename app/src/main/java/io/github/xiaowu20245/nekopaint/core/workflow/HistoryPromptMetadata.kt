package io.github.xiaowu20245.nekopaint.core.workflow

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 从 TaskRecord.values 或 ComfyUI prompt JSON 提取的历史参数。 */
data class HistoryPromptMetadata(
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

object HistoryPromptMetadataParser {

    fun fromPromptJson(prompt: JsonElement?): HistoryPromptMetadata {
        // ComfyUI 0.27 的 /history prompt 是 [number, promptId, promptObj, extra, outputs]；
        // 部分版本直接返回 promptObj，两者都兼容。
        val root = when (prompt) {
            is JsonObject -> prompt
            is JsonArray -> prompt.getOrNull(2) as? JsonObject
            else -> null
        } ?: return HistoryPromptMetadata()
        val values = buildMap {
            for ((nodeId, nodeElement) in root) {
                val node = nodeElement as? JsonObject ?: continue
                val inputs = node["inputs"] as? JsonObject ?: continue
                for ((inputName, value) in inputs) {
                    val primitive = value as? JsonPrimitive ?: continue
                    val text = primitive.contentOrNull ?: continue
                    put("$nodeId:$inputName", text)
                }
            }
        }
        return fromValues(values)
    }

    fun fromValues(values: Map<String, String>): HistoryPromptMetadata {
        if (values.isEmpty()) return HistoryPromptMetadata()
        var positivePrompt: String? = null
        var negativePrompt: String? = null
        var seed: String? = null
        var steps: String? = null
        var cfg: String? = null
        var sampler: String? = null
        var scheduler: String? = null
        var model: String? = null
        var width: String? = null
        var height: String? = null
        val textCandidates = mutableListOf<Pair<String, String>>()
        val positiveCandidates = mutableListOf<String>()
        val negativeCandidates = mutableListOf<String>()

        for ((key, rawValue) in values) {
            val lowerKey = key.lowercase()
            val trimmed = rawValue.trim()
            if (trimmed.isEmpty()) continue
            when {
                lowerKey.endsWith(":seed") || lowerKey.endsWith(":noise_seed") || lowerKey == "seed" -> seed = trimmed
                lowerKey.endsWith(":steps") || lowerKey == "steps" -> steps = trimmed
                lowerKey.endsWith(":cfg") || lowerKey == "cfg" -> cfg = trimmed
                lowerKey.endsWith(":sampler_name") || lowerKey == "sampler_name" || lowerKey.endsWith(":sampler") -> sampler = trimmed
                lowerKey.endsWith(":scheduler") || lowerKey == "scheduler" -> scheduler = trimmed
                lowerKey.endsWith(":ckpt_name") || lowerKey.endsWith(":unet_name") || lowerKey.endsWith(":model_name") || lowerKey == "ckpt_name" ->
                    model = trimmed.substringAfterLast('/').substringAfterLast('\\')
                lowerKey.endsWith(":width") || lowerKey == "width" -> width = trimmed
                lowerKey.endsWith(":height") || lowerKey == "height" -> height = trimmed
                // 自定义提示词节点常用 positive/negative、text_g/text_l 命名。
                lowerKey.endsWith(":positive") || lowerKey == "positive" -> positiveCandidates.add(trimmed)
                lowerKey.endsWith(":negative") || lowerKey == "negative" -> negativeCandidates.add(trimmed)
                lowerKey.endsWith(":text_g") || lowerKey == "text_g" ||
                    lowerKey.endsWith(":text_l") || lowerKey == "text_l" ->
                    positiveCandidates.add(trimmed)
                lowerKey.endsWith(":text") || lowerKey.endsWith(":prompt") || lowerKey == "text" || lowerKey == "prompt" ->
                    textCandidates.add(key to trimmed)
            }
        }

        if (positiveCandidates.isNotEmpty()) {
            // 多段 positive 片段时优先展示最长的主提示词。
            positivePrompt = positiveCandidates.maxByOrNull { it.length }
        }
        if (negativeCandidates.isNotEmpty() && negativePrompt == null) {
            negativePrompt = negativeCandidates.maxByOrNull { it.length }
        }

        for ((key, text) in textCandidates) {
            val lowerKey = key.lowercase()
            val lowerText = text.lowercase()
            if (lowerKey.contains("neg") ||
                lowerText.contains("worst quality") ||
                lowerText.contains("low quality") ||
                lowerText.contains("bad anatomy")
            ) {
                if (negativePrompt == null) negativePrompt = text
            } else {
                if (positivePrompt == null) positivePrompt = text
                else if (negativePrompt == null) negativePrompt = text
            }
        }

        return HistoryPromptMetadata(
            prompt = positivePrompt,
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
    }
}
