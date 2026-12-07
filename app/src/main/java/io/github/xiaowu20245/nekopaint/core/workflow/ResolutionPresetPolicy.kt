package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import kotlin.math.ceil
import kotlin.math.floor

data class ResolutionPreset(
    val label: String,
    val width: Int,
    val height: Int,
)

data class WidthHeightPair(
    val width: ParameterCandidate,
    val height: ParameterCandidate,
)

/**
 * 常用画幅比例预设与宽高互换策略。
 *
 * 同一节点同时暴露可编辑整型 `width` 与 `height` 时才提供预设联动，避免误改跨节点独立尺寸参数。
 */
object ResolutionPresetPolicy {

    val DEFAULT_PRESETS: List<ResolutionPreset> = listOf(
        ResolutionPreset(label = "1:1", width = 1024, height = 1024),
        ResolutionPreset(label = "2:3", width = 832, height = 1216),
        ResolutionPreset(label = "3:4", width = 896, height = 1152),
        ResolutionPreset(label = "9:16", width = 768, height = 1344),
        ResolutionPreset(label = "4:3", width = 1152, height = 896),
        ResolutionPreset(label = "16:9", width = 1344, height = 768),
        ResolutionPreset(label = "512", width = 512, height = 512),
    )

    fun findWidthHeightPair(candidates: List<ParameterCandidate>): WidthHeightPair? {
        val editableInts = candidates.filter {
            !it.readOnly && it.type == ParameterType.INT
        }
        findSameNodePair(editableInts.filter { it.classType in latentSizeNodeTypes })
            ?.let { return it }

        val upstreamByTarget = editableInts
            .filter { !it.upstreamNodeId.isNullOrBlank() }
            .groupBy { it.upstreamNodeId!! }
        for ((_, group) in upstreamByTarget) {
            val width = group.firstOrNull { it.upstreamInput == "width" } ?: continue
            val height = group.firstOrNull { it.upstreamInput == "height" } ?: continue
            return WidthHeightPair(width = width, height = height)
        }

        return findSameNodePair(editableInts)
    }

    private fun findSameNodePair(editableInts: List<ParameterCandidate>): WidthHeightPair? {
        val widthsByNode = editableInts
            .filter { it.inputName == "width" }
            .associateBy { it.nodeId }
        for (height in editableInts) {
            if (height.inputName != "height") continue
            val width = widthsByNode[height.nodeId] ?: continue
            return WidthHeightPair(width = width, height = height)
        }
        return null
    }

    fun swapValues(pair: WidthHeightPair): Map<String, String> {
        val w = pair.width.value.trim()
        val h = pair.height.value.trim()
        if ((w.isEmpty() && h.isEmpty()) || w == h) return emptyMap()
        return mapOf(
            pair.width.id to h,
            pair.height.id to w,
        )
    }

    fun applyPreset(
        pair: WidthHeightPair,
        preset: ResolutionPreset,
    ): Map<String, String> {
        val clampedW = clampToCandidate(preset.width, pair.width)
        val clampedH = clampToCandidate(preset.height, pair.height)
        return mapOf(
            pair.width.id to clampedW.toString(),
            pair.height.id to clampedH.toString(),
        )
    }

    fun matchesPreset(
        pair: WidthHeightPair,
        preset: ResolutionPreset,
    ): Boolean {
        val w = pair.width.value.trim().toIntOrNull() ?: return false
        val h = pair.height.value.trim().toIntOrNull() ?: return false
        return w == clampToCandidate(preset.width, pair.width) &&
            h == clampToCandidate(preset.height, pair.height)
    }

    private fun clampToCandidate(value: Int, candidate: ParameterCandidate): Int {
        val min = candidate.constraints.min?.takeIf { it.isFinite() }?.let { ceil(it).toInt() }
        val max = candidate.constraints.max?.takeIf { it.isFinite() }?.let { floor(it).toInt() }
        if (min != null && max != null && min > max) return value
        return value.let { current ->
            val afterMin = if (min != null && current < min) min else current
            if (max != null && afterMin > max) max else afterMin
        }
    }
}
