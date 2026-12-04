package io.github.xiaowu20245.nekopaint.feature.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SketchBitmapRendererTest {

    @Test
    fun boxBlurSmoothsSharpBoundaryWithoutTransparentPixels() {
        val width = 16
        val height = 16
        val pixels = IntArray(width * height) { idx ->
            val x = idx % width
            if (x < width / 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt()
        }
        boxBlurPixels(pixels, width, height, radius = 2)

        // 中心交界处红蓝应混合，且所有像素保持完全不透明（alpha == 255）。
        val boundaryPx = pixels[8 * width + (width / 2)]
        val r = (boundaryPx ushr 16) and 0xFF
        val b = boundaryPx and 0xFF
        assertTrue("交界处红色分量应混合: $r", r in 60..190)
        assertTrue("交界处蓝色分量应混合: $b", b in 60..190)
        assertEquals(0xFF, pixels.first() ushr 24)
        assertEquals(0xFF, boundaryPx ushr 24)
    }

    @Test
    fun premultipliedBoxBlurPreservesTransparentRegionWithoutDarkHalo() {
        val width = 16
        val height = 16
        val pixels = IntArray(width * height) { idx ->
            val x = idx % width
            if (x < width / 2) 0xFFFFFFFF.toInt() else 0x00000000
        }
        boxBlurPremultipliedArgb(pixels, width, height, radius = 2)

        // 右侧远离边界区域保持全透明
        val farTransparent = pixels[8 * width + (width - 1)]
        assertEquals(0, farTransparent ushr 24)

        // 过渡边缘有半透明羽化且 RGB 为纯白（无预乘误差导致的黑边）
        val edge = pixels[8 * width + (width / 2)]
        val edgeAlpha = edge ushr 24
        val edgeRed = (edge ushr 16) and 0xFF
        assertTrue("边缘应产生半透明羽化: $edgeAlpha", edgeAlpha in 40..200)
        assertTrue("纯白笔迹羽化边缘不应发黑: r=$edgeRed", edgeRed >= 250)
    }
}
