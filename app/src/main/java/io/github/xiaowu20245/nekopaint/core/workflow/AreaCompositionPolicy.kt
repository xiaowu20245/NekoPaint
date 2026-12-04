package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import kotlin.math.roundToInt

enum class AreaSplitOrientation {
    HORIZONTAL,
    VERTICAL,
}

data class AreaRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

data class AreaNodeBinding(
    val nodeId: String,
    val xId: String,
    val yId: String,
    val widthId: String,
    val heightId: String,
    val strengthId: String?,
)

data class AreaCompositionBinding(
    val areaA: AreaNodeBinding,
    val areaB: AreaNodeBinding,
    val canvasWidthId: String?,
    val canvasHeightId: String?,
) {
    val consumedCandidateIds: Set<String>
        get() = buildSet {
            add(areaA.xId)
            add(areaA.yId)
            add(areaA.widthId)
            add(areaA.heightId)
            areaA.strengthId?.let(::add)
            add(areaB.xId)
            add(areaB.yId)
            add(areaB.widthId)
            add(areaB.heightId)
            areaB.strengthId?.let(::add)
        }
}

data class AreaCompositionState(
    val canvasWidth: Int,
    val canvasHeight: Int,
    val orientation: AreaSplitOrientation,
    val splitFraction: Float,
    val overlap: Boolean,
    val strength: Double,
    val rectA: AreaRect,
    val rectB: AreaRect,
)

/**
 * 双区构图（两个 ConditioningSetArea）的可视化布局换算与画布宽高自动同步策略。
 */
object AreaCompositionPolicy {

    const val DEFAULT_CANVAS_WIDTH = 1024
    const val DEFAULT_CANVAS_HEIGHT = 1024

    fun detect(candidates: List<ParameterCandidate>): AreaCompositionBinding? {
        val nodes = candidates
            .filter { !it.readOnly && it.selected && it.classType == "ConditioningSetArea" }
            .groupBy { it.nodeId }
            .entries
            .sortedWith(compareBy({ it.key.toIntOrNull() ?: Int.MAX_VALUE }, { it.key }))
            .mapNotNull { (nodeId, list) ->
                val byInput = list.associateBy { it.inputName }
                val x = byInput["x"]?.takeIf { it.type == ParameterType.INT } ?: return@mapNotNull null
                val y = byInput["y"]?.takeIf { it.type == ParameterType.INT } ?: return@mapNotNull null
                val w = byInput["width"]?.takeIf { it.type == ParameterType.INT } ?: return@mapNotNull null
                val h = byInput["height"]?.takeIf { it.type == ParameterType.INT } ?: return@mapNotNull null
                val strength = byInput["strength"]?.takeIf { it.type == ParameterType.FLOAT }
                AreaNodeBinding(
                    nodeId = nodeId,
                    xId = x.id,
                    yId = y.id,
                    widthId = w.id,
                    heightId = h.id,
                    strengthId = strength?.id,
                )
            }
        if (nodes.size != 2) return null

        val nonAreaCandidates = candidates.filter { it.classType != "ConditioningSetArea" }
        val latentPair = ResolutionPresetPolicy.findWidthHeightPair(
            nonAreaCandidates.filter { it.classType in latentSizeNodeTypes },
        ) ?: ResolutionPresetPolicy.findWidthHeightPair(nonAreaCandidates)

        return AreaCompositionBinding(
            areaA = nodes[0],
            areaB = nodes[1],
            canvasWidthId = latentPair?.width?.id,
            canvasHeightId = latentPair?.height?.id,
        )
    }

    fun readState(
        binding: AreaCompositionBinding,
        candidates: List<ParameterCandidate>,
    ): AreaCompositionState {
        val map = candidates.associateBy { it.id }
        fun readInt(id: String?, fallback: Int): Int =
            id?.let { map[it]?.value?.trim()?.toIntOrNull() } ?: fallback
        fun readDouble(id: String?, fallback: Double): Double =
            id?.let { map[it]?.value?.trim()?.toDoubleOrNull()?.takeIf { v -> v.isFinite() } }
                ?: fallback

        val rectA = AreaRect(
            x = readInt(binding.areaA.xId, 0),
            y = readInt(binding.areaA.yId, 0),
            width = readInt(binding.areaA.widthId, DEFAULT_CANVAS_WIDTH / 2),
            height = readInt(binding.areaA.heightId, DEFAULT_CANVAS_HEIGHT),
        )
        val rectB = AreaRect(
            x = readInt(binding.areaB.xId, DEFAULT_CANVAS_WIDTH / 2),
            y = readInt(binding.areaB.yId, 0),
            width = readInt(binding.areaB.widthId, DEFAULT_CANVAS_WIDTH / 2),
            height = readInt(binding.areaB.heightId, DEFAULT_CANVAS_HEIGHT),
        )
        val canvasW = readInt(
            binding.canvasWidthId,
            maxOf(rectA.x + rectA.width, rectB.x + rectB.width, DEFAULT_CANVAS_WIDTH),
        ).coerceAtLeast(128)
        val canvasH = readInt(
            binding.canvasHeightId,
            maxOf(rectA.y + rectA.height, rectB.y + rectB.height, DEFAULT_CANVAS_HEIGHT),
        ).coerceAtLeast(128)

        val orientation = if (rectB.y > rectA.y && rectA.x == 0 && rectB.x == 0) {
            AreaSplitOrientation.VERTICAL
        } else {
            AreaSplitOrientation.HORIZONTAL
        }

        val (overlap, rawFraction) = if (orientation == AreaSplitOrientation.HORIZONTAL) {
            val isOverlap = rectA.x + rectA.width > rectB.x
            val mid = (rectA.x + rectA.width + rectB.x) / 2f
            isOverlap to (mid / canvasW.toFloat())
        } else {
            val isOverlap = rectA.y + rectA.height > rectB.y
            val mid = (rectA.y + rectA.height + rectB.y) / 2f
            isOverlap to (mid / canvasH.toFloat())
        }

        val strength = readDouble(
            binding.areaA.strengthId,
            readDouble(binding.areaB.strengthId, 1.0),
        )

        return AreaCompositionState(
            canvasWidth = canvasW,
            canvasHeight = canvasH,
            orientation = orientation,
            splitFraction = rawFraction.coerceIn(0.25f, 0.75f),
            overlap = overlap,
            strength = strength,
            rectA = rectA,
            rectB = rectB,
        )
    }

    fun computeUpdates(
        binding: AreaCompositionBinding,
        canvasWidth: Int,
        canvasHeight: Int,
        orientation: AreaSplitOrientation,
        splitFraction: Float,
        overlap: Boolean,
        strength: Double? = null,
    ): Map<String, String> {
        val w = snap8(canvasWidth).coerceAtLeast(128)
        val h = snap8(canvasHeight).coerceAtLeast(128)
        val fraction = splitFraction.coerceIn(0.25f, 0.75f)

        val (rectA, rectB) = if (orientation == AreaSplitOrientation.HORIZONTAL) {
            val splitX = snap8((w * fraction).roundToInt()).coerceIn(64, w - 64)
            val pad = if (overlap) snap8((w * 0.06f).roundToInt()).coerceAtLeast(32) else 0
            val aW = (splitX + pad).coerceIn(64, w)
            val bX = (splitX - pad).coerceIn(0, w - 64)
            val bW = (w - bX).coerceIn(64, w)
            AreaRect(0, 0, aW, h) to AreaRect(bX, 0, bW, h)
        } else {
            val splitY = snap8((h * fraction).roundToInt()).coerceIn(64, h - 64)
            val pad = if (overlap) snap8((h * 0.06f).roundToInt()).coerceAtLeast(32) else 0
            val aH = (splitY + pad).coerceIn(64, h)
            val bY = (splitY - pad).coerceIn(0, h - 64)
            val bH = (h - bY).coerceIn(64, h)
            AreaRect(0, 0, w, aH) to AreaRect(0, bY, w, bH)
        }

        return buildMap {
            put(binding.areaA.xId, rectA.x.toString())
            put(binding.areaA.yId, rectA.y.toString())
            put(binding.areaA.widthId, rectA.width.toString())
            put(binding.areaA.heightId, rectA.height.toString())
            put(binding.areaB.xId, rectB.x.toString())
            put(binding.areaB.yId, rectB.y.toString())
            put(binding.areaB.widthId, rectB.width.toString())
            put(binding.areaB.heightId, rectB.height.toString())
            if (strength != null && strength.isFinite()) {
                val strengthText = formatStrength(strength)
                binding.areaA.strengthId?.let { put(it, strengthText) }
                binding.areaB.strengthId?.let { put(it, strengthText) }
            }
        }
    }

    /**
     * 当画布宽高被修改（例如点了分辨率快捷栏或手动改动宽高）时，自动按当前比例和方向重算区域 A/B 坐标。
     */
    fun syncForCanvasResize(
        candidates: List<ParameterCandidate>,
        incomingUpdates: Map<String, String>,
    ): Map<String, String> {
        val binding = detect(candidates) ?: return incomingUpdates
        val wId = binding.canvasWidthId
        val hId = binding.canvasHeightId
        val touchesCanvas = (wId != null && wId in incomingUpdates) ||
            (hId != null && hId in incomingUpdates)
        if (!touchesCanvas || binding.areaA.widthId in incomingUpdates) {
            return incomingUpdates
        }

        val current = readState(binding, candidates)
        val nextW = wId?.let { incomingUpdates[it]?.trim()?.toIntOrNull() } ?: current.canvasWidth
        val nextH = hId?.let { incomingUpdates[it]?.trim()?.toIntOrNull() } ?: current.canvasHeight
        if (nextW < 128 || nextH < 128) return incomingUpdates

        val synced = computeUpdates(
            binding = binding,
            canvasWidth = nextW,
            canvasHeight = nextH,
            orientation = current.orientation,
            splitFraction = current.splitFraction,
            overlap = current.overlap,
        )
        return incomingUpdates + synced
    }

    private fun snap8(value: Int): Int = ((value + 4) / 8) * 8

    private fun formatStrength(value: Double): String {
        val rounded = (value * 100.0).roundToInt() / 100.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()}.0" else rounded.toString()
    }
}
