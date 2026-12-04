package io.github.xiaowu20245.nekopaint.core.workflow.lora

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraTarget
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowGraph
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowApplyException
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowCompatibilityAnalyzer
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowJsonApplier
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParseResult
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParser
import io.github.xiaowu20245.nekopaint.core.workflow.asNodeLink
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

/**
 * 在提交阶段向临时 API JSON 链式注入 ComfyUI 原生 `LoraLoader` / `LoraLoaderModelOnly`，
 * 不修改磁盘保存的原始 `api.json`。
 *
 * 保守边界：仅当可达子图含唯一主模型加载器（`CheckpointLoaderSimple` 或 `UNETLoader`）、
 * 存在模型槽位消费者、非非生图模式且未含已有动态/多槽 LoRA 堆时开放挂载。
 */
object DynamicLoraInjector {

    private val primaryLoaderTypes = setOf(
        "CheckpointLoaderSimple",
        "UNETLoader",
    )

    private val existingStackTypes = setOf(
        "WeiLinPromptUI",
        "WeiLinPromptUIOnlyLoraStack",
        "Lora Loader Stack (rgthree)",
        "CR LoRA Stack",
    )

    private val disallowedModes = setOf(
        WorkflowMode.AUDIO,
        WorkflowMode.THREE_D,
        WorkflowMode.OTHER,
    )

    fun detectTarget(
        graph: WorkflowGraph,
        mode: WorkflowMode,
    ): DynamicLoraTarget? {
        if (mode in disallowedModes) return null
        val reachableNodes = graph.reachableNodeIds.mapNotNull { graph.nodes[it] }
        if (reachableNodes.isEmpty()) return null

        val hasExistingStack = reachableNodes.any { node ->
            node.classType in existingStackTypes ||
                (node.inputs.containsKey("lora_str") && node.classType.contains("lora", ignoreCase = true))
        }
        if (hasExistingStack) return null

        val primaryLoaders = reachableNodes.filter { it.classType in primaryLoaderTypes }
        val source = primaryLoaders.singleOrNull() ?: return null

        val nodeIds = graph.nodes.keys
        var hasModelConsumer = false
        var hasClipConsumer = false
        for (node in reachableNodes) {
            for (value in node.inputs.values) {
                val link = value.asNodeLink(nodeIds) ?: continue
                if (link.first == source.id) {
                    if (link.second == 0) hasModelConsumer = true
                    if (link.second == 1) hasClipConsumer = true
                }
            }
        }
        if (!hasModelConsumer) return null

        val supportsClip = source.classType == "CheckpointLoaderSimple" && hasClipConsumer
        return DynamicLoraTarget(
            sourceNodeId = source.id,
            sourceClassType = source.classType,
            supportsClip = supportsClip,
        )
    }

    fun inject(
        prompt: JsonObject,
        target: DynamicLoraTarget?,
        loras: List<DynamicLoraItem>,
    ): JsonObject {
        val active = loras.filter {
            it.file.isNotBlank() && it.modelStrength.isFinite() && it.clipStrength.isFinite()
        }
        if (active.isEmpty() || target == null) return prompt
        if (target.sourceNodeId !in prompt) {
            throw WorkflowApplyException("找不到动态 LoRA 挂载节点 ${target.sourceNodeId}")
        }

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

        var currentModelSource = target.sourceNodeId to 0
        var currentClipSource = if (target.supportsClip) target.sourceNodeId to 1 else null
        val injectedNodes = linkedMapOf<String, JsonObject>()

        for (item in active) {
            val nodeId = allocateId()
            val nodeJson = buildJsonObject {
                put(
                    "class_type",
                    JsonPrimitive(if (target.supportsClip) "LoraLoader" else "LoraLoaderModelOnly"),
                )
                put(
                    "inputs",
                    buildJsonObject {
                        put("lora_name", JsonPrimitive(item.file))
                        put("strength_model", JsonPrimitive(item.modelStrength))
                        put("model", linkArray(currentModelSource.first, currentModelSource.second))
                        if (target.supportsClip && currentClipSource != null) {
                            put("strength_clip", JsonPrimitive(item.clipStrength))
                            put("clip", linkArray(currentClipSource.first, currentClipSource.second))
                        }
                    },
                )
            }
            injectedNodes[nodeId] = nodeJson
            currentModelSource = nodeId to 0
            if (target.supportsClip) {
                currentClipSource = nodeId to 1
            }
        }

        val allNodeIds = prompt.keys
        val rewritten = LinkedHashMap<String, JsonObject>(prompt.size + injectedNodes.size)
        for ((nodeId, element) in prompt) {
            val nodeObj = element as? JsonObject ?: continue
            val inputs = nodeObj["inputs"] as? JsonObject
            if (inputs == null) {
                rewritten[nodeId] = nodeObj
                continue
            }
            var changed = false
            val updatedInputs = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>(inputs.size)
            for ((inputName, inputVal) in inputs) {
                val link = inputVal.asNodeLink(allNodeIds)
                val replacement = when {
                    link != null && link.first == target.sourceNodeId && link.second == 0 ->
                        linkArray(currentModelSource.first, currentModelSource.second)
                    link != null && target.supportsClip && link.first == target.sourceNodeId && link.second == 1 ->
                        linkArray(currentClipSource!!.first, currentClipSource.second)
                    else -> null
                }
                if (replacement != null) {
                    updatedInputs[inputName] = replacement
                    changed = true
                } else {
                    updatedInputs[inputName] = inputVal
                }
            }
            rewritten[nodeId] = if (changed) {
                JsonObject(nodeObj + mapOf("inputs" to JsonObject(updatedInputs)))
            } else {
                nodeObj
            }
        }
        rewritten.putAll(injectedNodes)
        return JsonObject(rewritten)
    }

    fun applyAndInject(
        rawJson: String,
        candidates: List<ParameterCandidate>,
        target: DynamicLoraTarget?,
        loras: List<DynamicLoraItem>,
    ): JsonObject {
        val basePrompt = WorkflowJsonApplier.apply(rawJson, candidates)
        val hasActive = loras.any {
            it.file.isNotBlank() && it.modelStrength.isFinite() && it.clipStrength.isFinite()
        }
        if (!hasActive) return basePrompt
        val effectiveTarget = target ?: (WorkflowParser.parse(rawJson) as? WorkflowParseResult.Success)
            ?.let { parsed ->
                WorkflowCompatibilityAnalyzer.analyze(parsed.graph, catalog = null).dynamicLoraTarget
            }
        return inject(basePrompt, effectiveTarget, loras)
    }

    private fun linkArray(nodeId: String, slot: Int): JsonArray = buildJsonArray {
        add(JsonPrimitive(nodeId))
        add(JsonPrimitive(slot))
    }
}
