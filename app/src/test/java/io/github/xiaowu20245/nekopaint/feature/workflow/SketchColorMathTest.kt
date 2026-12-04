package io.github.xiaowu20245.nekopaint.feature.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SketchColorMathTest {

    @Test
    fun hsvRoundTripsPrimaryAndCustomColorsWithAlpha() {
        val red = SketchColorMath.hsvToArgb(hue = 0f, saturation = 1f, value = 1f, alpha = 1f)
        assertEquals(0xFFFF0000.toInt(), red)
        val (h, s, v) = SketchColorMath.argbToHsv(red)
        assertEquals(0f, h, 0.5f)
        assertEquals(1f, s, 0.01f)
        assertEquals(1f, v, 0.01f)

        val semiBlue = SketchColorMath.hsvToArgb(hue = 240f, saturation = 0.75f, value = 0.8f, alpha = 0.5f)
        val alphaByte = (semiBlue ushr 24) and 0xFF
        assertTrue("半透明 alpha 通道应约等于 128，实际=$alphaByte", alphaByte in 126..130)
        val (bh, bs, bv) = SketchColorMath.argbToHsv(semiBlue)
        assertEquals(240f, bh, 1.0f)
        assertEquals(0.75f, bs, 0.02f)
        assertEquals(0.8f, bv, 0.02f)
    }

    @Test
    fun generateShadesProducesSixDistinctTonesForHue() {
        val shades = SketchColorMath.generateShades(hue = 200f)
        assertEquals(6, shades.size)
        assertEquals(6, shades.distinct().size)
        shades.forEach { shade ->
            val (h, _, _) = SketchColorMath.argbToHsv(shade)
            assertEquals(200f, h, 2.0f)
        }
        assertEquals("#FF0000", SketchColorMath.toHexRgb(0xFFFF0000.toInt()))
    }
}
