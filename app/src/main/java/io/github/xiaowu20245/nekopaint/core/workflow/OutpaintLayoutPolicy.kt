package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import kotlin.math.abs
import kotlin.math.roundToInt

data class OutpaintBinding(
    val nodeId: String,
    val leftId: String,
    val topId: String,
    val rightId: String,
    val bottomId: String,
    val featheringId: String?,
    val sourceImageCandidateId: String?,
) {
    val consumedCandidateIds: Set<String>
        get() = buildSet {
            add(leftId)
            add(topId)
            add(rightId)
            add(bottomId)
            featheringId?.let(::add)
        }
}

data class OutpaintMargins(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val feathering: Int,
)

enum class OutpaintTargetPreset {
    RATIO_16_9,
    RATIO_9_16,
    RATIO_1_1,
    PAD_128,
    PAD_256,
    RESET,
}

/**
 * 四周扩图（ImagePadForOutpaint）的可视化边距绑定、目标画幅一键换算与步进规则。
 */
object OutpaintLayoutPolicy {

    const val MAX_SIDE_MARGIN = 1024
    const val DEFAULT_FALLBACK_SIZE = 1024

    fun detect(candidates: List<ParameterCandidate>): OutpaintBinding? {
        val byNode = candidates
            .filter { !it.readOnly && it.selected && it.classType == "ImagePadForOutpaint" }
            .groupBy { it.nodeId }
        for ((nodeId, list) in byNode) {
            val byInput = list.associateBy { it.inputName }
            val left = byInput["left"]?.takeIf { it.type == ParameterType.INT } ?: continue
            val top = byInput["top"]?.takeIf { it.type == ParameterType.INT } ?: continue
            val right = byInput["right"]?.takeIf { it.type == ParameterType.INT } ?: continue
            val bottom = byInput["bottom"]?.takeIf { it.type == ParameterType.INT } ?: continue
            val feathering = byInput["feathering"]?.takeIf { it.type == ParameterType.INT }
            val sourceImage = candidates.firstOrNull {
                !it.readOnly && it.type == ParameterType.IMAGE && it.classType == "LoadImage"
            } ?: candidates.firstOrNull {
                !it.readOnly && it.type == ParameterType.IMAGE && !it.classType.contains("Mask", ignoreCase = true)
            }
            return OutpaintBinding(
                nodeId = nodeId,
                leftId = left.id,
                topId = top.id,
                rightId = right.id,
                bottomId = bottom.id,
                featheringId = feathering?.id,
                sourceImageCandidateId = sourceImage?.id,
            )
        }
        return null
    }

    fun readMargins(
        binding: OutpaintBinding,
        candidates: List<ParameterCandidate>,
    ): OutpaintMargins {
        val map = candidates.associateBy { it.id }
        fun readInt(id: String?, fallback: Int): Int =
            id?.let { map[it]?.value?.trim()?.toIntOrNull() }?.coerceAtLeast(0) ?: fallback
        return OutpaintMargins(
            left = readInt(binding.leftId, 0),
            top = readInt(binding.topId, 0),
            right = readInt(binding.rightId, 0),
            bottom = readInt(binding.bottomId, 0),
            feathering = readInt(binding.featheringId, 40),
        )
    }

    fun applyPreset(
        binding: OutpaintBinding,
        preset: OutpaintTargetPreset,
        sourceWidth: Int,
        sourceHeight: Int,
    ): Map<String, String> {
        val w = sourceWidth.coerceAtLeast(64)
        val h = sourceHeight.coerceAtLeast(64)
        val (left, top, right, bottom) = when (preset) {
            OutpaintTargetPreset.PAD_128 -> listOf(128, 128, 128, 128)
            OutpaintTargetPreset.PAD_256 -> listOf(256, 256, 256, 256)
            OutpaintTargetPreset.RESET -> listOf(0, 0, 0, 0)
            OutpaintTargetPreset.RATIO_16_9 -> marginsForRatio(w, h, 16.0 / 9.0, symmetricFallbackHorizontal = true)
            OutpaintTargetPreset.RATIO_9_16 -> marginsForRatio(w, h, 9.0 / 16.0, symmetricFallbackHorizontal = false)
            OutpaintTargetPreset.RATIO_1_1 -> marginsForSquare(w, h)
        }
        return mapOf(
            binding.leftId to left.toString(),
            binding.topId to top.toString(),
            binding.rightId to right.toString(),
            binding.bottomId to bottom.toString(),
        )
    }

    fun stepMargin(current: Int, delta: Int): Int =
        snap8((current + delta).coerceIn(0, MAX_SIDE_MARGIN))

    private fun marginsForRatio(
        w: Int,
        h: Int,
        targetRatio: Double,
        symmetricFallbackHorizontal: Boolean,
    ): List<Int> {
        val currentRatio = w.toDouble() / h.toDouble()
        if (abs(currentRatio - targetRatio) <= 0.02) {
            return if (symmetricFallbackHorizontal) {
                listOf(128, 0, 128, 0)
            } else {
                listOf(0, 128, 0, 128)
            }
        }
        return if (currentRatio < targetRatio) {
            // 原图偏窄：左右对称扩边到目标宽高比
            val totalAddW = (h * targetRatio - w).coerceAtLeast(16.0)
            val each = snap8((totalAddW / 2.0).roundToInt()).coerceIn(8, MAX_SIDE_MARGIN)
            listOf(each, 0, each, 0)
        } else {
            // 原图偏宽：上下对称扩边到目标宽高比
            val totalAddH = (w / targetRatio - h).coerceAtLeast(16.0)
            val each = snap8((totalAddH / 2.0).roundToInt()).coerceIn(8, MAX_SIDE_MARGIN)
            listOf(0, each, 0, each)
        }
    }

    private fun marginsForSquare(w: Int, h: Int): List<Int> {
        if (abs(w - h) <= 16) {
            return listOf(128, 128, 128, 128)
        }
        return if (w < h) {
            val each = snap8(((h - w) / 2.0).roundToInt()).coerceIn(8, MAX_SIDE_MARGIN)
            listOf(each, 0, each, 0)
        } else {
            val each = snap8(((w - h) / 2.0).roundToInt()).coerceIn(8, MAX_SIDE_MARGIN)
            listOf(0, each, 0, each)
        }
    }

    private fun snap8(value: Int): Int = ((value + 4) / 8) * 8
}
