package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 草图/色块画板的画布比例、色板、笔刷范围与撤销/重做纯逻辑规则。
 */
internal object SketchEditorPolicy {

    const val MAX_EXPORT_SIDE = 1536
    const val MIN_BRUSH_FRACTION = 0.008f
    const val MAX_BRUSH_FRACTION = 0.18f

    val CANVAS_PRESETS: List<SketchCanvasPreset> = listOf(
        SketchCanvasPreset(id = "2:3", label = "2:3", width = 832, height = 1216),
        SketchCanvasPreset(id = "1:1", label = "1:1", width = 1024, height = 1024),
        SketchCanvasPreset(id = "3:4", label = "3:4", width = 896, height = 1152),
        SketchCanvasPreset(id = "9:16", label = "9:16", width = 768, height = 1344),
        SketchCanvasPreset(id = "4:3", label = "4:3", width = 1152, height = 896),
        SketchCanvasPreset(id = "16:9", label = "16:9", width = 1344, height = 768),
    )

    val DEFAULT_PRESET: SketchCanvasPreset = CANVAS_PRESETS.first()

    val BRUSH_PALETTE_ARGB: List<Int> = listOf(
        0xFF1F2328.toInt(), // 深墨黑（线稿/轮廓）
        0xFFFFFFFF.toInt(), // 纯白
        0xFFF6D5B8.toInt(), // 肤色
        0xFFE5484D.toInt(), // 朱红
        0xFFF76B15.toInt(), // 橙红
        0xFFF5D90A.toInt(), // 明黄
        0xFF46A758.toInt(), // 翠绿
        0xFF1E5631.toInt(), // 深森绿
        0xFF3E9BFF.toInt(), // 天空蓝
        0xFF234B8A.toInt(), // 群青深蓝
        0xFF8E4EC6.toInt(), // 紫罗兰
        0xFFE93D82.toInt(), // 樱花粉
        0xFF8D5B4C.toInt(), // 大地棕
        0xFF7D8590.toInt(), // 石板灰
    )

    val BACKGROUND_PALETTE_ARGB: List<Int> = listOf(
        0xFFFFFFFF.toInt(), // 纯白
        0xFFECEEF2.toInt(), // 浅灰
        0xFFDCEBFF.toInt(), // 天空浅蓝
        0xFFF7EFE4.toInt(), // 暖米色
        0xFF1F2430.toInt(), // 夜色深蓝灰
    )

    fun targetSize(width: Int, height: Int): IntSize {
        require(width > 0 && height > 0) { "画布尺寸必须为正数" }
        val maxSide = max(width, height)
        if (maxSide <= MAX_EXPORT_SIDE) {
            return IntSize(width, height)
        }
        val scale = MAX_EXPORT_SIDE.toFloat() / maxSide.toFloat()
        return IntSize(
            width = (width * scale).roundToInt().coerceAtLeast(8),
            height = (height * scale).roundToInt().coerceAtLeast(8),
        )
    }

    fun undo(
        strokes: MutableList<SketchStroke>,
        redoStack: MutableList<SketchStroke>,
    ): Boolean {
        if (strokes.isEmpty()) return false
        val removed = strokes.removeAt(strokes.lastIndex)
        redoStack.add(removed)
        return true
    }

    fun redo(
        strokes: MutableList<SketchStroke>,
        redoStack: MutableList<SketchStroke>,
    ): Boolean {
        if (redoStack.isEmpty()) return false
        val restored = redoStack.removeAt(redoStack.lastIndex)
        strokes.add(restored)
        return true
    }

    fun clear(
        strokes: MutableList<SketchStroke>,
        redoStack: MutableList<SketchStroke>,
    ) {
        strokes.clear()
        redoStack.clear()
    }

    /**
     * 按优先级决定画板初始比例列表与默认选中项：
     * 1) 已载入原图时优先匹配或保留原图比例（避免裁切变形）；
     * 2) 否则按工作流宽高参数匹配预设，或插入自定义「跟随工作流」比例；
     * 3) 以上皆无则回退 `DEFAULT_PRESET`。
     */
    fun resolveCanvasOptions(
        workflowWidth: Int?,
        workflowHeight: Int?,
        baseImageWidth: Int? = null,
        baseImageHeight: Int? = null,
    ): Pair<List<SketchCanvasPreset>, SketchCanvasPreset> {
        val workflowCustom = if (
            workflowWidth != null && workflowHeight != null &&
            workflowWidth in 64..4096 && workflowHeight in 64..4096
        ) {
            val sized = targetSize(workflowWidth, workflowHeight)
            findPresetByDimensions(sized.width, sized.height) ?: SketchCanvasPreset(
                id = WORKFLOW_FOLLOW_PRESET_ID,
                label = "${workflowWidth}×${workflowHeight}",
                width = sized.width,
                height = sized.height,
            )
        } else {
            null
        }

        if (baseImageWidth != null && baseImageHeight != null &&
            baseImageWidth > 0 && baseImageHeight > 0
        ) {
            val sized = targetSize(baseImageWidth, baseImageHeight)
            val matched = findPresetByDimensions(sized.width, sized.height)
            val defaultPreset = matched ?: SketchCanvasPreset(
                id = BASE_IMAGE_PRESET_ID,
                label = "${baseImageWidth}×${baseImageHeight}",
                width = sized.width,
                height = sized.height,
            )
            val customExtras = buildList {
                if (matched == null) add(defaultPreset)
                if (workflowCustom != null &&
                    workflowCustom.id == WORKFLOW_FOLLOW_PRESET_ID &&
                    (workflowCustom.width != defaultPreset.width || workflowCustom.height != defaultPreset.height)
                ) {
                    add(workflowCustom)
                }
            }
            return customExtras + CANVAS_PRESETS to defaultPreset
        }

        if (workflowCustom != null) {
            val options = if (workflowCustom.id == WORKFLOW_FOLLOW_PRESET_ID) {
                listOf(workflowCustom) + CANVAS_PRESETS
            } else {
                CANVAS_PRESETS
            }
            return options to workflowCustom
        }

        return CANVAS_PRESETS to DEFAULT_PRESET
    }

    private fun findPresetByDimensions(width: Int, height: Int): SketchCanvasPreset? =
        CANVAS_PRESETS.firstOrNull { it.width == width && it.height == height }

    const val WORKFLOW_FOLLOW_PRESET_ID = "workflow_follow"
    const val BASE_IMAGE_PRESET_ID = "base_image"
}
