package io.github.xiaowu20245.nekopaint.feature.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskExportPolicyTest {

    @Test
    fun dimensionLimitScalesLongestSideTo4096() {
        assertEquals(
            MaskTargetSize(4096, 2458),
            MaskExportPolicy.targetSize(5000, 3000),
        )
        assertEquals(
            MaskTargetSize(4096, 512),
            MaskExportPolicy.targetSize(8000, 1000),
        )
    }

    @Test
    fun sixteenMegapixelBudgetAppliesAfterDimensionLimit() {
        assertEquals(
            MaskTargetSize(4000, 4000),
            MaskExportPolicy.targetSize(4096, 4096),
        )
        assertEquals(
            MaskTargetSize(4000, 4000),
            MaskExportPolicy.targetSize(10_000, 10_000),
        )
    }

    @Test
    fun tinyAndInvalidSourcesAreClamped() {
        assertEquals(MaskTargetSize(1, 1), MaskExportPolicy.targetSize(1, 1))
        assertEquals(MaskTargetSize(1, 1), MaskExportPolicy.targetSize(0, 0))
        assertEquals(MaskTargetSize(1, 1), MaskExportPolicy.targetSize(-10, 20))
    }

    @Test
    fun targetAlwaysFitsPixelAndByteBudget() {
        val sizes = listOf(
            4096 to 4096,
            50_000 to 50_000,
            20_000 to 200,
            200 to 20_000,
            8000 to 4000,
        )
        sizes.forEach { (width, height) ->
            val target = MaskExportPolicy.targetSize(width, height)
            assertTrue(target.width >= 1 && target.height >= 1)
            assertTrue(
                target.width.toLong() * target.height.toLong() <=
                    MaskExportPolicy.MAX_PIXELS,
            )
            assertTrue(
                MaskExportPolicy.estimatedBytes(target) <=
                    MaskExportPolicy.MAX_BITMAP_BYTES,
            )
        }
    }

    @Test
    fun formatIsAlwaysOpaqueRgb565() {
        assertEquals(MaskPixelFormat.RGB_565, MaskExportPolicy.pixelFormat)
    }

    @Test
    fun featherTargetSizeAndRadiusRespectBudgets() {
        assertEquals(
            MaskTargetSize(2048, 1024),
            MaskExportPolicy.targetSizeForFeather(4096, 2048, featherEnabled = true),
        )
        assertEquals(
            MaskTargetSize(2000, 2000),
            MaskExportPolicy.targetSizeForFeather(4096, 4096, featherEnabled = true),
        )
        assertEquals(
            MaskTargetSize(4000, 4000),
            MaskExportPolicy.targetSizeForFeather(4096, 4096, featherEnabled = false),
        )
        assertEquals(0, MaskExportPolicy.featherRadiusPx(1024, 1024, 0f))
        assertEquals(26, MaskExportPolicy.featherRadiusPx(1024, 1024, MaskFeatherPreset.SOFT.ratio))
        assertEquals(
            MaskExportPolicy.MAX_FEATHER_RADIUS_PX,
            MaskExportPolicy.featherRadiusPx(2048, 2048, 0.2f),
        )
    }

    @Test
    fun featherGrayscaleMaskKeepsCoreSolidAndCreatesSmoothRamp() {
        val w = 100
        val h = 100
        val mask = IntArray(w * h)
        for (y in 40..60) {
            for (x in 40..60) {
                mask[y * w + x] = 255
            }
        }
        featherGrayscaleMask(mask, w, h, radius = 12)

        // 用户涂抹中心应保持完全重绘（255），不塌陷发灰
        assertEquals(255, mask[50 * w + 50])
        // 外扩过渡带应存在 1..254 的平滑灰阶且向外单调非增
        val innerEdge = mask[50 * w + 62]
        val midRamp = mask[50 * w + 66]
        val outerRamp = mask[50 * w + 70]
        assertTrue("过渡带应产生灰阶值: inner=$innerEdge mid=$midRamp outer=$outerRamp", midRamp in 1..254)
        assertTrue("过渡带应向外平滑衰减: $innerEdge >= $midRamp >= $outerRamp", innerEdge >= midRamp && midRamp >= outerRamp)
        // 远离涂抹区的像素保持纯黑 0
        assertEquals(0, mask[5 * w + 5])

        // 反选后核心保护区应为 0、远离区为 255
        val inverted = IntArray(mask.size) { 255 - mask[it] }
        assertEquals(0, inverted[50 * w + 50])
        assertEquals(255, inverted[5 * w + 5])
    }
}
