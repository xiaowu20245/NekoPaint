package io.github.xiaowu20245.nekopaint.core.workflow.lora

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraTarget
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate

data class LoraEntry(
    val rowId: String,
    val file: String,
    val modelStrength: String,
    val clipStrength: String?,
)

enum class LoraEditorNote {
    NO_EMPTY_SLOT,
    STANDARD_CHAIN,
}

data class LoraSection(
    val id: String,
    val nodeId: String,
    val title: String,
    val adapterId: String,
    val entries: List<LoraEntry>,
    val canAdd: Boolean,
    val canRemove: Boolean,
    val canReorder: Boolean,
    val supportsClipStrength: Boolean,
    val note: LoraEditorNote? = null,
)

data class LoraEditor(
    val sections: List<LoraSection> = emptyList(),
    val options: List<String> = emptyList(),
    val optionsSource: String? = null,
    val consumedCandidateIds: Set<String> = emptySet(),
)

sealed interface LoraAction {
    data class Add(val file: String) : LoraAction
    data class Remove(val rowId: String) : LoraAction
    data class Rename(val rowId: String, val file: String) : LoraAction
    data class ModelStrength(val rowId: String, val value: String) : LoraAction
    data class ClipStrength(val rowId: String, val value: String) : LoraAction

    /** delta = -1 上移，+1 下移。 */
    data class Move(val rowId: String, val delta: Int) : LoraAction
}

/**
 * 把不同 LoRA 节点统一成可编辑的段落。
 *
 * 适配范围：
 * - WeiLin `lora_str` JSON 堆：可增删、排序、双权重；
 * - rgthree `Lora Loader Stack`：4 个固定槽位，可填满/清空；
 * - CR `CR LoRA Stack`：3 个固定槽位，用 switch 开关；
 * - 标准 `LoraLoader` 链：只允许修改现有节点，不插入/删除节点。
 *
 * 未知节点不强行编辑，保留原有参数展示。
 */
object LoraEditorPolicy {

    const val DYNAMIC_LORA_ADAPTER_ID = "dynamic-lora"

    private val stackAdapterIds = setOf(
        "weilin-stack",
        "rgthree-lora-stack",
        "cr-lora-stack",
    )

    private val adapters: List<Adapter> = listOf(
        WeiLinAdapter,
        RgthreeStackAdapter,
        CrStackAdapter,
        StandardLoraAdapter,
    )

    fun detect(
        candidates: List<ParameterCandidate>,
        dynamicLoraTarget: DynamicLoraTarget? = null,
        dynamicLoras: List<DynamicLoraItem> = emptyList(),
        extraOptions: List<String> = emptyList(),
        extraOptionsSource: String? = null,
    ): LoraEditor {
        val sections = mutableListOf<LoraSection>()
        val consumed = mutableSetOf<String>()
        candidates
            .groupBy { it.nodeId }
            .entries
            .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
            .forEach { (_, inputs) ->
                val node = LoraNode(
                    nodeId = inputs.first().nodeId,
                    classType = inputs.first().classType,
                    inputs = inputs.associateBy { it.inputName },
                )
                val read = adapters.firstNotNullOfOrNull { adapter ->
                    runCatching { adapter.read(node) }.getOrNull()
                } ?: return@forEach
                sections += read.section
                consumed += read.consumed
            }
        if (dynamicLoraTarget != null && sections.none { it.adapterId in stackAdapterIds }) {
            sections += LoraSection(
                id = "$DYNAMIC_LORA_ADAPTER_ID:${dynamicLoraTarget.sourceNodeId}",
                nodeId = dynamicLoraTarget.sourceNodeId,
                title = if (sections.isEmpty()) "LoRA" else "附加 LoRA",
                adapterId = DYNAMIC_LORA_ADAPTER_ID,
                entries = dynamicLoras.mapIndexed { index, item ->
                    LoraEntry(
                        rowId = index.toString(),
                        file = item.file,
                        modelStrength = item.modelStrength.fieldText(),
                        clipStrength = if (dynamicLoraTarget.supportsClip) {
                            item.clipStrength.fieldText()
                        } else {
                            null
                        },
                    )
                },
                canAdd = true,
                canRemove = true,
                canReorder = true,
                supportsClipStrength = dynamicLoraTarget.supportsClip,
                note = null,
            )
        }
        val mergedOptions = (collectOptions(candidates) + extraOptions)
            .filterNot { it == "None" || it.isBlank() }
            .distinct()
        val candidateSource = collectSource(candidates)
        val mergedSource = listOfNotNull(candidateSource, extraOptionsSource)
            .maxByOrNull { sourceRank(it) }
        return LoraEditor(
            sections = sections,
            options = mergedOptions,
            optionsSource = mergedSource,
            consumedCandidateIds = consumed,
        )
    }

    fun applyDynamic(
        loras: List<DynamicLoraItem>,
        action: LoraAction,
    ): List<DynamicLoraItem>? {
        val mutable = loras.toMutableList()
        when (action) {
            is LoraAction.Add -> {
                if (action.file.isBlank()) return null
                mutable += DynamicLoraItem(file = action.file)
            }

            is LoraAction.Remove -> {
                val index = action.rowId.toIntOrNull() ?: return null
                if (index !in mutable.indices) return null
                mutable.removeAt(index)
            }

            is LoraAction.Rename -> {
                val index = action.rowId.toIntOrNull() ?: return null
                if (index !in mutable.indices || action.file.isBlank()) return null
                mutable[index] = mutable[index].copy(file = action.file)
            }

            is LoraAction.ModelStrength -> {
                val index = action.rowId.toIntOrNull() ?: return null
                val value = action.value.toFiniteDoubleOrNull() ?: return null
                if (index !in mutable.indices) return null
                mutable[index] = mutable[index].copy(modelStrength = value)
            }

            is LoraAction.ClipStrength -> {
                val index = action.rowId.toIntOrNull() ?: return null
                val value = action.value.toFiniteDoubleOrNull() ?: return null
                if (index !in mutable.indices) return null
                mutable[index] = mutable[index].copy(clipStrength = value)
            }

            is LoraAction.Move -> {
                val index = action.rowId.toIntOrNull() ?: return null
                val target = index + action.delta
                if (index !in mutable.indices || target !in mutable.indices) return null
                val item = mutable.removeAt(index)
                mutable.add(target, item)
            }
        }
        return mutable.takeIf { it != loras }
    }

    /**
     * 返回更新后的候选列表；动作无效时返回 null，不产生 dirty 状态。
     */
    fun apply(
        candidates: List<ParameterCandidate>,
        sectionId: String,
        action: LoraAction,
    ): List<ParameterCandidate>? {
        val section = detect(candidates).sections.firstOrNull { it.id == sectionId } ?: return null
        val inputs = candidates.filter { it.nodeId == section.nodeId }
        val node = LoraNode(
            nodeId = section.nodeId,
            classType = inputs.firstOrNull()?.classType.orEmpty(),
            inputs = inputs.associateBy { it.inputName },
        )
        val adapter = adapters.firstOrNull { it.id == section.adapterId } ?: return null
        val changed = adapter.apply(node, section, action)
        if (changed.isEmpty()) return null
        val updated = candidates.map { candidate ->
            changed[candidate.id]?.let { value -> candidate.copy(value = value) } ?: candidate
        }
        return updated.takeIf { it != candidates }
    }

    private fun collectOptions(candidates: List<ParameterCandidate>): List<String> =
        candidates.asSequence()
            .filter { LoraInputNames.isLoraName(it.inputName) || LoraInputNames.isStackString(it.inputName) }
            .flatMap { it.constraints.options.asSequence() }
            .filterNot { it == "None" || it.isBlank() }
            .distinct()
            .toList()

    private fun collectSource(candidates: List<ParameterCandidate>): String? =
        candidates.asSequence()
            .filter { LoraInputNames.isLoraName(it.inputName) || LoraInputNames.isStackString(it.inputName) }
            .mapNotNull { it.constraints.optionsSource }
            .maxByOrNull { sourceRank(it) }

    private fun sourceRank(source: String): Int = when (source) {
        "NETWORK" -> 4
        "CACHE" -> 3
        "UNSUPPORTED" -> 2
        "ERROR" -> 1
        else -> 0
    }

    private data class LoraNode(
        val nodeId: String,
        val classType: String,
        val inputs: Map<String, ParameterCandidate>,
    ) {
        fun value(inputName: String): String = inputs[inputName]?.value.orEmpty()
        fun has(inputName: String): Boolean = inputs.containsKey(inputName)
    }

    private data class ReadResult(
        val section: LoraSection,
        val consumed: Set<String>,
    )

    private interface Adapter {
        val id: String
        fun read(node: LoraNode): ReadResult?
        fun apply(node: LoraNode, section: LoraSection, action: LoraAction): Map<String, String>
    }

    private object WeiLinAdapter : Adapter {
        override val id = "weilin-stack"

        override fun read(node: LoraNode): ReadResult? {
            if (node.classType != "WeiLinPromptUI" &&
                node.classType != "WeiLinPromptUIOnlyLoraStack"
            ) {
                return null
            }
            val stack = node.inputs["lora_str"] ?: return null
            val items = LoraStackCodec.parse(stack.value) ?: return null
            val section = LoraSection(
                id = "$id:${node.nodeId}",
                nodeId = node.nodeId,
                title = "LoRA 堆",
                adapterId = id,
                entries = items.mapIndexed { index, item ->
                    LoraEntry(
                        rowId = index.toString(),
                        file = item.file,
                        modelStrength = item.modelStrength.fieldText(),
                        clipStrength = item.clipStrength.fieldText(),
                    )
                },
                canAdd = true,
                canRemove = true,
                canReorder = true,
                supportsClipStrength = true,
            )
            return ReadResult(section, setOf(stack.id))
        }

        override fun apply(
            node: LoraNode,
            section: LoraSection,
            action: LoraAction,
        ): Map<String, String> {
            val stack = node.inputs["lora_str"] ?: return emptyMap()
            val items = LoraStackCodec.parse(stack.value)?.toMutableList() ?: return emptyMap()
            when (action) {
                is LoraAction.Add -> items += LoraStackCodec.newItem(action.file)
                is LoraAction.Remove -> {
                    val index = action.rowId.toIntOrNull() ?: return emptyMap()
                    if (index !in items.indices) return emptyMap()
                    items.removeAt(index)
                }

                is LoraAction.Rename -> {
                    val index = action.rowId.toIntOrNull() ?: return emptyMap()
                    if (index !in items.indices) return emptyMap()
                    items[index] = items[index].copy(file = action.file, name = action.file)
                }

                is LoraAction.ModelStrength -> {
                    val index = action.rowId.toIntOrNull() ?: return emptyMap()
                    val value = action.value.toFiniteDoubleOrNull() ?: return emptyMap()
                    if (index !in items.indices) return emptyMap()
                    items[index] = items[index].copy(modelStrength = value)
                }

                is LoraAction.ClipStrength -> {
                    val index = action.rowId.toIntOrNull() ?: return emptyMap()
                    val value = action.value.toFiniteDoubleOrNull() ?: return emptyMap()
                    if (index !in items.indices) return emptyMap()
                    items[index] = items[index].copy(clipStrength = value)
                }

                is LoraAction.Move -> {
                    val index = action.rowId.toIntOrNull() ?: return emptyMap()
                    val target = index + action.delta
                    if (index !in items.indices || target !in items.indices) return emptyMap()
                    val item = items.removeAt(index)
                    items.add(target, item)
                }
            }
            return mapOf(stack.id to LoraStackCodec.encode(items))
        }
    }

    private object RgthreeStackAdapter : Adapter {
        override val id = "rgthree-lora-stack"
        private const val CLASS_TYPE = "Lora Loader Stack (rgthree)"
        private const val EMPTY = "None"
        private val slots = 1..4

        override fun read(node: LoraNode): ReadResult? {
            if (node.classType != CLASS_TYPE) return null
            val entries = slots.mapNotNull { slot ->
                val file = node.value(slotName(slot))
                if (file.isBlank() || file == EMPTY) return@mapNotNull null
                LoraEntry(
                    rowId = slot.toString(),
                    file = file,
                    modelStrength = node.value(slotStrength(slot)).ifBlank { "1.0" },
                    clipStrength = null,
                )
            }
            val canAdd = slots.any { slot ->
                val file = node.value(slotName(slot))
                file.isBlank() || file == EMPTY
            }
            val section = LoraSection(
                id = "$id:${node.nodeId}",
                nodeId = node.nodeId,
                title = "LoRA 堆",
                adapterId = id,
                entries = entries,
                canAdd = canAdd,
                canRemove = true,
                canReorder = entries.size > 1,
                supportsClipStrength = false,
                note = if (canAdd) null else LoraEditorNote.NO_EMPTY_SLOT,
            )
            return ReadResult(section, consumed(node))
        }

        override fun apply(
            node: LoraNode,
            section: LoraSection,
            action: LoraAction,
        ): Map<String, String> {
            return when (action) {
                is LoraAction.Add -> {
                    val slot = slots.firstOrNull {
                        val file = node.value(slotName(it))
                        file.isBlank() || file == EMPTY
                    } ?: return emptyMap()
                    buildMap {
                        node.inputs[slotName(slot)]?.let { put(it.id, action.file) }
                        node.inputs[slotStrength(slot)]?.let { put(it.id, "1.0") }
                    }
                }

                is LoraAction.Remove -> {
                    val slot = action.rowId.toIntOrNull()?.takeIf { it in slots }
                        ?: return emptyMap()
                    buildMap {
                        node.inputs[slotName(slot)]?.let { put(it.id, EMPTY) }
                        node.inputs[slotStrength(slot)]?.let { put(it.id, "1.0") }
                    }
                }

                is LoraAction.Rename -> {
                    val slot = action.rowId.toIntOrNull()?.takeIf { it in slots }
                        ?: return emptyMap()
                    node.inputs[slotName(slot)]?.let { mapOf(it.id to action.file) }
                        ?: emptyMap()
                }

                is LoraAction.ModelStrength -> {
                    val slot = action.rowId.toIntOrNull()?.takeIf { it in slots }
                        ?: return emptyMap()
                    action.value.toFiniteDoubleOrNull() ?: return emptyMap()
                    node.inputs[slotStrength(slot)]?.let { mapOf(it.id to action.value.trim()) }
                        ?: emptyMap()
                }

                is LoraAction.ClipStrength -> emptyMap()
                is LoraAction.Move -> swapSlots(node, action)
            }
        }

        private fun swapSlots(node: LoraNode, action: LoraAction.Move): Map<String, String> {
            val active = slots.filter { slot ->
                val file = node.value(slotName(slot))
                file.isNotBlank() && file != EMPTY
            }
            val index = active.indexOf(action.rowId.toIntOrNull() ?: return emptyMap())
            if (index < 0) return emptyMap()
            val target = active.getOrNull(index + action.delta) ?: return emptyMap()
            val current = active[index]
            return buildMap {
                node.inputs[slotName(current)]?.let {
                    put(it.id, node.value(slotName(target)))
                }
                node.inputs[slotStrength(current)]?.let {
                    put(it.id, node.value(slotStrength(target)))
                }
                node.inputs[slotName(target)]?.let {
                    put(it.id, node.value(slotName(current)))
                }
                node.inputs[slotStrength(target)]?.let {
                    put(it.id, node.value(slotStrength(current)))
                }
            }
        }

        private fun slotName(slot: Int): String = "lora_%02d".format(slot)
        private fun slotStrength(slot: Int): String = "strength_%02d".format(slot)

        private fun consumed(node: LoraNode): Set<String> =
            slots.flatMap { listOf(slotName(it), slotStrength(it)) }
                .mapNotNull { node.inputs[it]?.id }
                .toSet()
    }

    private object CrStackAdapter : Adapter {
        override val id = "cr-lora-stack"
        private const val CLASS_TYPE = "CR LoRA Stack"
        private val slots = 1..3

        override fun read(node: LoraNode): ReadResult? {
            if (node.classType != CLASS_TYPE) return null
            val entries = slots.mapNotNull { slot ->
                if (!node.value(switchName(slot)).equals("On", ignoreCase = true)) {
                    return@mapNotNull null
                }
                val file = node.value(nameName(slot))
                if (file.isBlank()) return@mapNotNull null
                LoraEntry(
                    rowId = slot.toString(),
                    file = file,
                    modelStrength = node.value(modelName(slot)).ifBlank { "1.0" },
                    clipStrength = node.value(clipName(slot)).ifBlank { "1.0" },
                )
            }
            val canAdd = slots.any { slot ->
                !node.value(switchName(slot)).equals("On", ignoreCase = true) ||
                    node.value(nameName(slot)).isBlank()
            }
            val section = LoraSection(
                id = "$id:${node.nodeId}",
                nodeId = node.nodeId,
                title = "LoRA 堆",
                adapterId = id,
                entries = entries,
                canAdd = canAdd,
                canRemove = true,
                canReorder = entries.size > 1,
                supportsClipStrength = true,
                note = if (canAdd) null else LoraEditorNote.NO_EMPTY_SLOT,
            )
            return ReadResult(section, consumed(node))
        }

        override fun apply(
            node: LoraNode,
            section: LoraSection,
            action: LoraAction,
        ): Map<String, String> {
            return when (action) {
                is LoraAction.Add -> {
                    val slot = slots.firstOrNull {
                        !node.value(switchName(it)).equals("On", ignoreCase = true) ||
                            node.value(nameName(it)).isBlank()
                    } ?: return emptyMap()
                    buildMap {
                        node.inputs[switchName(slot)]?.let { put(it.id, "On") }
                        node.inputs[nameName(slot)]?.let { put(it.id, action.file) }
                        node.inputs[modelName(slot)]?.let { put(it.id, "1.0") }
                        node.inputs[clipName(slot)]?.let { put(it.id, "1.0") }
                    }
                }

                is LoraAction.Remove -> {
                    val slot = action.rowId.toIntOrNull()?.takeIf { it in slots }
                        ?: return emptyMap()
                    node.inputs[switchName(slot)]?.let { mapOf(it.id to "Off") }
                        ?: emptyMap()
                }

                is LoraAction.Rename -> {
                    val slot = action.rowId.toIntOrNull()?.takeIf { it in slots }
                        ?: return emptyMap()
                    node.inputs[nameName(slot)]?.let { mapOf(it.id to action.file) }
                        ?: emptyMap()
                }

                is LoraAction.ModelStrength -> {
                    val slot = action.rowId.toIntOrNull()?.takeIf { it in slots }
                        ?: return emptyMap()
                    action.value.toFiniteDoubleOrNull() ?: return emptyMap()
                    node.inputs[modelName(slot)]?.let { mapOf(it.id to action.value.trim()) }
                        ?: emptyMap()
                }

                is LoraAction.ClipStrength -> {
                    val slot = action.rowId.toIntOrNull()?.takeIf { it in slots }
                        ?: return emptyMap()
                    action.value.toFiniteDoubleOrNull() ?: return emptyMap()
                    node.inputs[clipName(slot)]?.let { mapOf(it.id to action.value.trim()) }
                        ?: emptyMap()
                }

                is LoraAction.Move -> swapSlots(node, action)
            }
        }

        private fun swapSlots(node: LoraNode, action: LoraAction.Move): Map<String, String> {
            val active = slots.filter { slot ->
                node.value(switchName(slot)).equals("On", ignoreCase = true) &&
                    node.value(nameName(slot)).isNotBlank()
            }
            val index = active.indexOf(action.rowId.toIntOrNull() ?: return emptyMap())
            if (index < 0) return emptyMap()
            val target = active.getOrNull(index + action.delta) ?: return emptyMap()
            val current = active[index]
            return buildMap {
                fun swap(currentInput: String, targetInput: String) {
                    node.inputs[currentInput]?.let {
                        put(it.id, node.value(targetInput))
                    }
                    node.inputs[targetInput]?.let {
                        put(it.id, node.value(currentInput))
                    }
                }
                swap(switchName(current), switchName(target))
                swap(nameName(current), nameName(target))
                swap(modelName(current), modelName(target))
                swap(clipName(current), clipName(target))
            }
        }

        private fun switchName(slot: Int): String = "switch_$slot"
        private fun nameName(slot: Int): String = "lora_name_$slot"
        private fun modelName(slot: Int): String = "model_weight_$slot"
        private fun clipName(slot: Int): String = "clip_weight_$slot"

        private fun consumed(node: LoraNode): Set<String> =
            slots.flatMap {
                listOf(switchName(it), nameName(it), modelName(it), clipName(it))
            }.mapNotNull { node.inputs[it]?.id }.toSet()
    }

    private object StandardLoraAdapter : Adapter {
        override val id = "standard-lora"
        private val classTypes = setOf(
            "LoraLoader",
            "LoraLoaderModelOnly",
            "LoraLoaderBypass",
            "LoraLoaderBypassModelOnly",
        )

        override fun read(node: LoraNode): ReadResult? {
            if (node.classType !in classTypes) return null
            val name = node.inputs["lora_name"] ?: return null
            val clip = node.inputs["strength_clip"]
            val section = LoraSection(
                id = "$id:${node.nodeId}",
                nodeId = node.nodeId,
                title = if (node.classType == "LoraLoaderModelOnly" ||
                    node.classType == "LoraLoaderBypassModelOnly"
                ) {
                    "LoRA（仅模型）"
                } else {
                    "LoRA"
                },
                adapterId = id,
                entries = listOf(
                    LoraEntry(
                        rowId = "0",
                        file = name.value,
                        modelStrength = node.value("strength_model").ifBlank { "1.0" },
                        clipStrength = clip?.value?.ifBlank { "1.0" },
                    ),
                ),
                canAdd = false,
                canRemove = false,
                canReorder = false,
                supportsClipStrength = clip != null,
                note = LoraEditorNote.STANDARD_CHAIN,
            )
            val consumed = listOfNotNull(
                name.id,
                node.inputs["strength_model"]?.id,
                clip?.id,
            ).toSet()
            return ReadResult(section, consumed)
        }

        override fun apply(
            node: LoraNode,
            section: LoraSection,
            action: LoraAction,
        ): Map<String, String> = when (action) {
            is LoraAction.Rename -> node.inputs["lora_name"]?.let { mapOf(it.id to action.file) }
                ?: emptyMap()

            is LoraAction.ModelStrength -> {
                val validated = action.value.toFiniteDoubleOrNull() ?: return emptyMap()
                node.inputs["strength_model"]?.let { mapOf(it.id to action.value.trim()) }
                    ?: emptyMap<String, String>().also { _ -> validated.let {} }
            }

            is LoraAction.ClipStrength -> {
                action.value.toFiniteDoubleOrNull() ?: return emptyMap()
                node.inputs["strength_clip"]?.let { mapOf(it.id to action.value.trim()) }
                    ?: emptyMap()
            }

            is LoraAction.Add,
            is LoraAction.Remove,
            is LoraAction.Move,
            -> emptyMap()
        }
    }

    private fun String.toFiniteDoubleOrNull(): Double? =
        trim().toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun Double.fieldText(): String {
        if (!isFinite()) return "1"
        return if (kotlin.math.abs(this) <= Long.MAX_VALUE.toDouble() && this == toLong().toDouble()) {
            toLong().toString()
        } else {
            toString()
        }
    }
}
