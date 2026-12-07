package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SketchEditorPolicyTest {

    @Test
    fun undoRedoAndClearWorkCorrectly() {
        val s1 = SketchStroke(listOf(Offset(0.1f, 0.1f)), 0.05f, 0xFFE5484D.toInt())
        val s2 = SketchStroke(listOf(Offset(0.5f, 0.5f)), 0.08f, 0xFF3E9BFF.toInt())
        val strokes = mutableListOf(s1, s2)
        val redo = mutableListOf<SketchStroke>()

        assertTrue(SketchEditorPolicy.undo(strokes, redo))
        assertEquals(listOf(s1), strokes)
        assertEquals(listOf(s2), redo)

        assertTrue(SketchEditorPolicy.redo(strokes, redo))
        assertEquals(listOf(s1, s2), strokes)
        assertTrue(redo.isEmpty())

        SketchEditorPolicy.clear(strokes, redo)
        assertTrue(strokes.isEmpty())
        assertFalse(SketchEditorPolicy.undo(strokes, redo))
        assertFalse(SketchEditorPolicy.redo(strokes, redo))
    }

    @Test
    fun targetSizeCapsLongSideAt1536() {
        val large = SketchEditorPolicy.targetSize(2048, 3072)
        assertEquals(1536, large.height)
        assertEquals(1024, large.width)

        val small = SketchEditorPolicy.targetSize(832, 1216)
        assertEquals(832, small.width)
        assertEquals(1216, small.height)
    }

    @Test
    fun resolveCanvasOptionsMatchesWorkflowAndPrioritizesBaseImage() {
        val (wfSquareOpts, wfSquare) = SketchEditorPolicy.resolveCanvasOptions(1024, 1024)
        assertEquals("1:1", wfSquare.id)
        assertEquals(SketchEditorPolicy.CANVAS_PRESETS.size, wfSquareOpts.size)

        val (wfCustomOpts, wfCustom) = SketchEditorPolicy.resolveCanvasOptions(768, 1024)
        assertEquals(SketchEditorPolicy.WORKFLOW_FOLLOW_PRESET_ID, wfCustom.id)
        assertEquals("768×1024", wfCustom.label)
        assertEquals(SketchEditorPolicy.CANVAS_PRESETS.size + 1, wfCustomOpts.size)

        // 原图比例优先级高于工作流宽高，超出 1536 自动等比缩放
        val (baseOpts, basePreset) = SketchEditorPolicy.resolveCanvasOptions(
            workflowWidth = 1024,
            workflowHeight = 1024,
            baseImageWidth = 2000,
            baseImageHeight = 1000,
        )
        assertEquals(SketchEditorPolicy.BASE_IMAGE_PRESET_ID, basePreset.id)
        assertEquals(1536, basePreset.width)
        assertEquals(768, basePreset.height)
        assertEquals(SketchEditorPolicy.CANVAS_PRESETS.size + 1, baseOpts.size)

        // 同时存在底图与自定义工作流比例时，默认选底图并保留工作流自定义比例方便切换
        val (bothOpts, bothDefault) = SketchEditorPolicy.resolveCanvasOptions(
            workflowWidth = 768,
            workflowHeight = 1024,
            baseImageWidth = 2000,
            baseImageHeight = 1000,
        )
        assertEquals(SketchEditorPolicy.BASE_IMAGE_PRESET_ID, bothDefault.id)
        assertEquals(SketchEditorPolicy.CANVAS_PRESETS.size + 2, bothOpts.size)
        assertEquals(SketchEditorPolicy.WORKFLOW_FOLLOW_PRESET_ID, bothOpts[1].id)
        assertEquals("768×1024", bothOpts[1].label)

        val (_, fallback) = SketchEditorPolicy.resolveCanvasOptions(null, null)
        assertEquals(SketchEditorPolicy.DEFAULT_PRESET, fallback)
    }
}
