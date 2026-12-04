package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.ui.text.TextRange
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagSuggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PromptCursorSuggestionHelperTest {

    @Test
    fun `extractCursorSegment tracks start middle end and chinese delimiters`() {
        val text = "1girl, 狐耳, smile"

        val startSeg = extractCursorSegment(text, TextRange(2))
        assertNotNull(startSeg)
        assertEquals("1girl", startSeg!!.query)
        assertEquals(true, startSeg.hasFollowingDelimiter)

        val midSeg = extractCursorSegment(text, TextRange(9))
        assertNotNull(midSeg)
        assertEquals("狐耳", midSeg!!.query)
        assertEquals(6, midSeg.segmentStart)
        assertEquals(9, midSeg.segmentEnd)
        assertEquals(true, midSeg.hasFollowingDelimiter)

        val endSeg = extractCursorSegment(text, TextRange(text.length))
        assertNotNull(endSeg)
        assertEquals("smile", endSeg!!.query)
        assertEquals(false, endSeg.hasFollowingDelimiter)

        val ideographicSeg = extractCursorSegment("神社、狐耳", TextRange(5))
        assertNotNull(ideographicSeg)
        assertEquals("狐耳", ideographicSeg!!.query)
    }

    @Test
    fun `extractCursorSegment returns null when selection spans delimiter`() {
        val segment = extractCursorSegment("1girl, fox ears", TextRange(2, 9))
        assertNull(segment)
    }

    @Test
    fun `extractCursorSegment returns empty query after trailing comma`() {
        val text = "1girl, "
        val segment = extractCursorSegment(text, TextRange(text.length))
        assertNotNull(segment)
        assertEquals("", segment!!.query)
    }

    @Test
    fun `replaceCursorSegment replaces in place for middle start and end`() {
        val middleText = "1girl, 狐耳, smile"
        val middleSeg = extractCursorSegment(middleText, TextRange(9))!!
        val middleReplaced = replaceCursorSegment(middleText, middleSeg, "fox ears")
        assertEquals("1girl, fox ears, smile", middleReplaced.text)
        assertEquals(15, middleReplaced.selection.end)

        val startText = "狐耳, smile"
        val startSeg = extractCursorSegment(startText, TextRange(2))!!
        val startReplaced = replaceCursorSegment(startText, startSeg, "fox ears")
        assertEquals("fox ears, smile", startReplaced.text)
        assertEquals(8, startReplaced.selection.end)

        val endText = "1girl, 狐耳"
        val endSeg = extractCursorSegment(endText, TextRange(endText.length))!!
        val endReplaced = replaceCursorSegment(endText, endSeg, "fox ears")
        assertEquals("1girl, fox ears, ", endReplaced.text)
        assertEquals(endReplaced.text.length, endReplaced.selection.end)
    }

    @Test
    fun `removeCursorSegment cleans delimiter around picked local word`() {
        val single = extractCursorSegment("白丝", TextRange(2))!!
        assertEquals("", removeCursorSegment("白丝", single).text)

        val trailing = extractCursorSegment("神社、白丝", TextRange(5))!!
        assertEquals("神社", removeCursorSegment("神社、白丝", trailing).text)

        val leading = extractCursorSegment("白丝、神社", TextRange(2))!!
        assertEquals("神社", removeCursorSegment("白丝、神社", leading).text)

        val middleIdeographic = extractCursorSegment("神社、白丝、樱花", TextRange(5))!!
        assertEquals("神社、樱花", removeCursorSegment("神社、白丝、樱花", middleIdeographic).text)

        val middleEnglish = extractCursorSegment("shrine, 白丝, sakura", TextRange(10))!!
        assertEquals("shrine, sakura", removeCursorSegment("shrine, 白丝, sakura", middleEnglish).text)
    }

    @Test
    fun `formatSuggestionSecondary highlights matched alias when zh does not contain query`() {
        val whiteSilk = PromptTagSuggestion("white thighhighs", "白色过膝袜", listOf("白丝", "过膝白丝"))
        assertEquals("白色过膝袜 · 白丝", formatSuggestionSecondary(whiteSilk, "白丝"))
        assertEquals("白色过膝袜", formatSuggestionSecondary(whiteSilk, "过膝袜"))
        assertEquals("白色过膝袜", formatSuggestionSecondary(whiteSilk, "white"))

        val aliasOnly = PromptTagSuggestion("custom_tag", "", listOf("测试别名"))
        assertEquals("测试别名", formatSuggestionSecondary(aliasOnly, "别名"))
    }
}
