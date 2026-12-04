package io.github.xiaowu20245.nekopaint.core.workflow

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * 预置工作流的底模架构模式。
 *
 * - [CHECKPOINT]：单文件底模（`CheckpointLoaderSimple`，适合 SDXL / Illustrious / Pony / NoobAI 等）
 * - [SPLIT_DIFFUSION]：分体 Diffusion（`UNETLoader + CLIPLoader + VAELoader`，适合 Anima / Qwen / MOSS 等）
 */
enum class BuiltinWorkflowArchitecture {
    CHECKPOINT,
    SPLIT_DIFFUSION,
}

/**
 * 分体 Diffusion 预置工作流的自动匹配结果。
 */
data class SplitDiffusionModelSelection(
    val unetName: String = "",
    val clipName: String = "",
    val clipType: String = "stable_diffusion",
    val vaeName: String = "",
)

/**
 * 将基于 `CheckpointLoaderSimple` ("4") 的预置工作流按架构转换为目标 API JSON 与参数规则。
 */
object BuiltinWorkflowArchitectureSupport {

    private const val CHECKPOINT_NODE_ID = "4"
    private const val CLIP_NODE_ID = "40"
    private const val VAE_NODE_ID = "41"

    private val jsonFormat = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val samplerTypes = setOf("KSampler", "KSamplerAdvanced")

    private val splitDiffusionSelectedIds = setOf(
        "$CHECKPOINT_NODE_ID:unet_name",
        "$CLIP_NODE_ID:clip_name",
        "$CLIP_NODE_ID:type",
        "$VAE_NODE_ID:vae_name",
    )

    fun sourceFileNameFor(
        spec: BuiltinWorkflowSpec,
        architecture: BuiltinWorkflowArchitecture,
    ): String {
        if (architecture == BuiltinWorkflowArchitecture.CHECKPOINT) return spec.sourceFileName
        return if (spec.sourceFileName.endsWith(".json", ignoreCase = true)) {
            spec.sourceFileName.dropLast(5) + ".diffusion.json"
        } else {
            spec.sourceFileName + ".diffusion"
        }
    }

    fun extraSelectedFor(architecture: BuiltinWorkflowArchitecture): Set<String> =
        when (architecture) {
            BuiltinWorkflowArchitecture.CHECKPOINT -> emptySet()
            BuiltinWorkflowArchitecture.SPLIT_DIFFUSION -> splitDiffusionSelectedIds
        }

    /**
     * 将含 `"4": CheckpointLoaderSimple` 的预置 API JSON 转换为 `UNETLoader("4") + CLIPLoader("40") + VAELoader("41")`。
     */
    fun convertCheckpointJsonToSplitDiffusion(
        rawJson: String,
        models: SplitDiffusionModelSelection,
    ): String {
        val root = Json.parseToJsonElement(rawJson).jsonObject
        val rebuilt = linkedMapOf<String, JsonElement>()
        val clipType = models.clipType.ifBlank { "stable_diffusion" }

        for ((nodeId, element) in root) {
            if (nodeId == CHECKPOINT_NODE_ID) {
                rebuilt[CHECKPOINT_NODE_ID] = buildJsonObject {
                    put("class_type", "UNETLoader")
                    put(
                        "inputs",
                        buildJsonObject {
                            put("unet_name", models.unetName)
                            put("weight_dtype", "default")
                        },
                    )
                    put(
                        "_meta",
                        buildJsonObject {
                            put("title", "加载 Diffusion 模型 (UNet)")
                        },
                    )
                }
                rebuilt[CLIP_NODE_ID] = buildJsonObject {
                    put("class_type", "CLIPLoader")
                    put(
                        "inputs",
                        buildJsonObject {
                            put("clip_name", models.clipName)
                            put("type", clipType)
                        },
                    )
                    put(
                        "_meta",
                        buildJsonObject {
                            put("title", "加载文本编码器 (CLIP)")
                        },
                    )
                }
                rebuilt[VAE_NODE_ID] = buildJsonObject {
                    put("class_type", "VAELoader")
                    put(
                        "inputs",
                        buildJsonObject {
                            put("vae_name", models.vaeName)
                        },
                    )
                    put(
                        "_meta",
                        buildJsonObject {
                            put("title", "加载 VAE")
                        },
                    )
                }
                continue
            }

            val nodeObj = element.jsonObject
            val classType = (nodeObj["class_type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val inputsObj = nodeObj["inputs"] as? JsonObject
            if (inputsObj == null) {
                rebuilt[nodeId] = element
                continue
            }

            val updatedInputs = buildJsonObject {
                for ((inputKey, inputValue) in inputsObj) {
                    val rewritten = rewriteLinkElement(inputValue)
                    if (classType in samplerTypes) {
                        when (inputKey) {
                            "cfg" -> put(inputKey, 4.0)
                            "sampler_name" -> put(inputKey, "euler")
                            "scheduler" -> put(inputKey, "simple")
                            else -> put(inputKey, rewritten)
                        }
                    } else {
                        put(inputKey, rewritten)
                    }
                }
            }

            rebuilt[nodeId] = buildJsonObject {
                for ((k, v) in nodeObj) {
                    if (k == "inputs") {
                        put("inputs", updatedInputs)
                    } else {
                        put(k, v)
                    }
                }
            }
        }

        return jsonFormat.encodeToString(JsonObject.serializer(), JsonObject(rebuilt))
    }

    private fun rewriteLinkElement(element: JsonElement): JsonElement {
        if (element !is JsonArray || element.size != 2) return element
        val sourceId = (element[0] as? JsonPrimitive)?.contentOrNull
        val outputIndex = (element[1] as? JsonPrimitive)?.intOrNull
        if (sourceId != CHECKPOINT_NODE_ID) return element
        return when (outputIndex) {
            1 -> JsonArray(listOf(JsonPrimitive(CLIP_NODE_ID), JsonPrimitive(0)))
            2 -> JsonArray(listOf(JsonPrimitive(VAE_NODE_ID), JsonPrimitive(0)))
            else -> element
        }
    }
}
