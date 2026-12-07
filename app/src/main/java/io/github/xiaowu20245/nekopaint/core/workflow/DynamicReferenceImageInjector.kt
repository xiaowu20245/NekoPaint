package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageTarget
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowGraph
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowInputSlot
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowNode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.roundToInt

/**
 * 在提交阶段将标准文生图工作流中的空潜空间（`EmptyLatentImage` 等）按需替换为
 * `LoadImage → ImageScale → VAEEncode`，并接管采样器 `denoise` 参数，不改写原始 `api.json`。
 */
object DynamicReferenceImageInjector {

    private const val DEFAULT_DIMENSION = 1024
    private const val MIN_DIMENSION = 64
    private const val MAX_DIMENSION = 4096

    private val emptyLatentTypes = setOf(
        "EmptyLatentImage",
        "EmptySD3LatentImage",
        "EmptyFlux2LatentImage",
    )

    private val supportedSamplerTypes = setOf("KSampler")

    fun detectTarget(
        graph: WorkflowGraph,
        mode: WorkflowMode,
        imageSlots: List<WorkflowInputSlot>,
        maskSlots: List<WorkflowInputSlot>,
    ): DynamicReferenceImageTarget? {
        if (mode != WorkflowMode.TEXT_TO_IMAGE || imageSlots.isNotEmpty() || maskSlots.isNotEmpty()) {
            return null
        }
        val reachableNodes = graph.reachableNodeIds.mapNotNull { graph.nodes[it] }
        if (reachableNodes.isEmpty()) return null
        val nodeIds = graph.nodes.keys

        val matches = reachableNodes.mapNotNull { sampler ->
            if (sampler.classType !in supportedSamplerTypes || !sampler.inputs.containsKey("denoise")) {
                return@mapNotNull null
            }
            val link = sampler.inputs["latent_image"]?.asNodeLink(nodeIds) ?: return@mapNotNull null
            val latentNode = graph.nodes[link.first] ?: return@mapNotNull null
            if (latentNode.id !in graph.reachableNodeIds || latentNode.classType !in emptyLatentTypes) {
                return@mapNotNull null
            }
            sampler to latentNode
        }
        val (samplerNode, latentNode) = matches.singleOrNull() ?: return null

        val vaeSource = resolveVaeSource(reachableNodes, nodeIds) ?: return null
        return DynamicReferenceImageTarget(
            samplerNodeId = samplerNode.id,
            samplerClassType = samplerNode.classType,
            latentNodeId = latentNode.id,
            latentClassType = latentNode.classType,
            vaeSourceNodeId = vaeSource.first,
            vaeSourceOutputIndex = vaeSource.second,
        )
    }

    fun inject(
        prompt: JsonObject,
        target: DynamicReferenceImageTarget?,
        config: DynamicReferenceImageConfig?,
    ): JsonObject {
        if (target == null || config == null || !config.enabled) return prompt
        if (config.image.isBlank()) {
            throw WorkflowApplyException("已启用参考图，请先选择或绘制参考图")
        }
        if (!config.denoise.isFinite() || config.denoise !in 0.01..1.0) {
            throw WorkflowApplyException("参考图重绘幅度无效")
        }
        val samplerNode = prompt[target.samplerNodeId] as? JsonObject
            ?: throw WorkflowApplyException("找不到参考图目标采样节点 ${target.samplerNodeId}")
        if (target.vaeSourceNodeId !in prompt) {
            throw WorkflowApplyException("找不到参考图所需 VAE 节点 ${target.vaeSourceNodeId}")
        }

        val targetWidth = resolveDimensionInput(prompt, target.latentNodeId, "width")
        val targetHeight = resolveDimensionInput(prompt, target.latentNodeId, "height")
        val occupiedIds = prompt.keys.toMutableSet()
        var nextNumericId = (prompt.keys.mapNotNull { it.toLongOrNull() }.maxOrNull() ?: 0L) + 1L
        fun allocateId(): String {
            while (nextNumericId.toString() in occupiedIds) {
                nextNumericId += 1L
            }
            val allocated = nextNumericId.toString()
            occupiedIds += allocated
            nextNumericId += 1L
            return allocated
        }

        val loadImageId = allocateId()
        val scaleId = allocateId()
        val vaeEncodeId = allocateId()

        val injectedNodes = linkedMapOf(
            loadImageId to buildJsonObject {
                put("class_type", JsonPrimitive("LoadImage"))
                put(
                    "inputs",
                    buildJsonObject {
                        put("image", JsonPrimitive(config.image))
                    },
                )
                put(
                    "_meta",
                    buildJsonObject {
                        put("title", JsonPrimitive("动态参考图"))
                    },
                )
            },
            scaleId to buildJsonObject {
                put("class_type", JsonPrimitive("ImageScale"))
                put(
                    "inputs",
                    buildJsonObject {
                        put("image", linkArray(loadImageId, 0))
                        put("upscale_method", JsonPrimitive("lanczos"))
                        put("width", targetWidth)
                        put("height", targetHeight)
                        put("crop", JsonPrimitive("center"))
                    },
                )
                put(
                    "_meta",
                    buildJsonObject {
                        put("title", JsonPrimitive("对齐画布尺寸"))
                    },
                )
            },
            vaeEncodeId to buildJsonObject {
                put("class_type", JsonPrimitive("VAEEncode"))
                put(
                    "inputs",
                    buildJsonObject {
                        put("pixels", linkArray(scaleId, 0))
                        put("vae", linkArray(target.vaeSourceNodeId, target.vaeSourceOutputIndex))
                    },
                )
                put(
                    "_meta",
                    buildJsonObject {
                        put("title", JsonPrimitive("参考图编码"))
                    },
                )
            },
        )

        val samplerInputs = samplerNode["inputs"] as? JsonObject
            ?: throw WorkflowApplyException("采样节点 ${target.samplerNodeId} 缺少 inputs")
        val updatedSamplerInputs = JsonObject(
            samplerInputs + mapOf(
                "latent_image" to linkArray(vaeEncodeId, 0),
                "denoise" to JsonPrimitive(config.denoise.coerceIn(0.01, 1.0)),
            ),
        )
        val updatedSampler = JsonObject(samplerNode + mapOf("inputs" to updatedSamplerInputs))

        val rebuilt = LinkedHashMap<String, JsonObject>(prompt.size + injectedNodes.size)
        for ((nodeId, element) in prompt) {
            val nodeObj = element as? JsonObject ?: continue
            rebuilt[nodeId] = if (nodeId == target.samplerNodeId) updatedSampler else nodeObj
        }
        rebuilt.putAll(injectedNodes)
        return JsonObject(rebuilt)
    }

    fun injectIfEnabled(
        rawJson: String,
        prompt: JsonObject,
        target: DynamicReferenceImageTarget?,
        config: DynamicReferenceImageConfig?,
    ): JsonObject {
        if (config == null || !config.enabled) return prompt
        val effectiveTarget = target ?: (WorkflowParser.parse(rawJson) as? WorkflowParseResult.Success)
            ?.let { parsed ->
                val compat = WorkflowCompatibilityAnalyzer.analyze(parsed.graph, catalog = null)
                compat.dynamicReferenceTarget
            }
        return inject(prompt, effectiveTarget, config)
    }

    private fun resolveVaeSource(
        reachableNodes: List<WorkflowNode>,
        allNodeIds: Set<String>,
    ): Pair<String, Int>? {
        val decodeLink = reachableNodes
            .firstOrNull { it.classType == "VAEDecode" }
            ?.inputs
            ?.get("vae")
            ?.asNodeLink(allNodeIds)
        if (decodeLink != null) return decodeLink

        val vaeLoader = reachableNodes.filter { it.classType == "VAELoader" }.singleOrNull()
        if (vaeLoader != null) return vaeLoader.id to 0

        val ckptLoader = reachableNodes.filter { it.classType == "CheckpointLoaderSimple" }.singleOrNull()
        if (ckptLoader != null) return ckptLoader.id to 2

        return null
    }

    private fun resolveDimensionInput(
        prompt: JsonObject,
        latentNodeId: String,
        key: String,
    ): JsonElement {
        val inputs = (prompt[latentNodeId] as? JsonObject)?.get("inputs") as? JsonObject
        val raw = inputs?.get(key)
        if (raw != null && raw.asNodeLink(prompt.keys) != null) {
            // 宽高来自上游节点连线时直接透传给 ImageScale，保留工作流原始分辨率。
            return raw
        }
        val numeric = (raw as? JsonPrimitive)?.let { primitive ->
            primitive.intOrNull
                ?: primitive.doubleOrNull?.takeIf { it.isFinite() }?.roundToInt()
        } ?: DEFAULT_DIMENSION
        return JsonPrimitive(alignDimension(numeric))
    }

    private fun alignDimension(value: Int): Int {
        val clamped = value.coerceIn(MIN_DIMENSION, MAX_DIMENSION)
        return ((clamped / 8) * 8).coerceAtLeast(MIN_DIMENSION)
    }

    private fun linkArray(nodeId: String, slot: Int): JsonArray = buildJsonArray {
        add(JsonPrimitive(nodeId))
        add(JsonPrimitive(slot))
    }
}
