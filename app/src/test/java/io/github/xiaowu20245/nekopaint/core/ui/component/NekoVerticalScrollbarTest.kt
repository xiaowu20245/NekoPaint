package io.github.xiaowu20245.nekopaint.core.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NekoVerticalScrollbarTest {

    @Test
    fun `empty or non-scrollable list returns null`() {
        assertNull(
            computeLazyScrollbarMetrics(
                viewportHeightPx = 1000f,
                topPaddingPx = 10f,
                bottomPaddingPx = 20f,
                minThumbHeightPx = 40f,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                visibleItemsTotalSizePx = 0,
                visibleItemCount = 0,
                totalItemCount = 0,
                mainAxisItemSpacingPx = 12,
                beforeContentPaddingPx = 0,
                afterContentPaddingPx = 0,
            ),
        )

        // 总高度 3 * 200 + 2 * 12 = 624 <= 1000，无需滚动条
        assertNull(
            computeLazyScrollbarMetrics(
                viewportHeightPx = 1000f,
                topPaddingPx = 10f,
                bottomPaddingPx = 20f,
                minThumbHeightPx = 40f,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                visibleItemsTotalSizePx = 600,
                visibleItemCount = 3,
                totalItemCount = 3,
                mainAxisItemSpacingPx = 12,
                beforeContentPaddingPx = 0,
                afterContentPaddingPx = 0,
            ),
        )
    }

    @Test
    fun `at top aligns thumbTop with topPadding`() {
        val metrics = computeLazyScrollbarMetrics(
            viewportHeightPx = 1000f,
            topPaddingPx = 16f,
            bottomPaddingPx = 84f,
            minThumbHeightPx = 32f,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleItemsTotalSizePx = 800,
            visibleItemCount = 4,
            totalItemCount = 10,
            mainAxisItemSpacingPx = 20,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
        )

        assertNotNull(metrics)
        assertEquals(16f, metrics!!.thumbTopPx, 0.01f)
        assertTrue(metrics.thumbHeightPx >= 32f)
    }

    @Test
    fun `middle scroll moves thumb down along track`() {
        val top = computeLazyScrollbarMetrics(
            viewportHeightPx = 1000f,
            topPaddingPx = 10f,
            bottomPaddingPx = 10f,
            minThumbHeightPx = 32f,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleItemsTotalSizePx = 1000,
            visibleItemCount = 5,
            totalItemCount = 15,
            mainAxisItemSpacingPx = 0,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
        )!!
        val middle = computeLazyScrollbarMetrics(
            viewportHeightPx = 1000f,
            topPaddingPx = 10f,
            bottomPaddingPx = 10f,
            minThumbHeightPx = 32f,
            firstVisibleItemIndex = 5,
            firstVisibleItemScrollOffset = 0,
            visibleItemsTotalSizePx = 1000,
            visibleItemCount = 5,
            totalItemCount = 15,
            mainAxisItemSpacingPx = 0,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
        )!!

        // 15*200 - 1000 = 2000 maxScroll，idx=5 => 1000 => 50% 行程
        assertEquals(top.thumbHeightPx, middle.thumbHeightPx, 0.01f)
        val expectedMiddleTop = 10f + ((980f - middle.thumbHeightPx) * 0.5f)
        assertEquals(expectedMiddleTop, middle.thumbTopPx, 0.5f)
    }

    @Test
    fun `at bottom aligns thumb bottom with viewport minus bottomPadding`() {
        val metrics = computeLazyScrollbarMetrics(
            viewportHeightPx = 1000f,
            topPaddingPx = 10f,
            bottomPaddingPx = 90f,
            minThumbHeightPx = 32f,
            firstVisibleItemIndex = 10,
            firstVisibleItemScrollOffset = 0,
            visibleItemsTotalSizePx = 1000,
            visibleItemCount = 5,
            totalItemCount = 15,
            mainAxisItemSpacingPx = 0,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
            atBottom = true,
        )!!

        assertEquals(1000f - 90f, metrics.thumbTopPx + metrics.thumbHeightPx, 0.01f)
    }

    @Test
    fun `huge list clamps thumb height to minThumbHeightPx`() {
        val metrics = computeLazyScrollbarMetrics(
            viewportHeightPx = 1000f,
            topPaddingPx = 10f,
            bottomPaddingPx = 10f,
            minThumbHeightPx = 48f,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleItemsTotalSizePx = 1000,
            visibleItemCount = 5,
            totalItemCount = 1000,
            mainAxisItemSpacingPx = 10,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
        )!!

        assertEquals(48f, metrics.thumbHeightPx, 0.01f)
    }

    @Test
    fun `grid scrollbar returns null when empty or fits in viewport`() {
        assertNull(
            computeLazyGridScrollbarMetrics(
                viewportHeightPx = 1000f,
                topPaddingPx = 8f,
                bottomPaddingPx = 24f,
                minThumbHeightPx = 32f,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                visibleRowHeightsPx = listOf(300, 300),
                visibleItemCount = 4,
                totalItemCount = 4,
                mainAxisItemSpacingPx = 10,
                beforeContentPaddingPx = 0,
                afterContentPaddingPx = 0,
            ),
        )
    }

    @Test
    fun `grid scrollbar advances from top to middle to bottom including date headers`() {
        // 混合 1 个跨列日期头(80px) 与 2 行 2 列卡片(各 300px)，共 5 个可见 item 占 3 行
        val top = computeLazyGridScrollbarMetrics(
            viewportHeightPx = 700f,
            topPaddingPx = 8f,
            bottomPaddingPx = 24f,
            minThumbHeightPx = 32f,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleRowHeightsPx = listOf(80, 300, 300),
            visibleItemCount = 5,
            totalItemCount = 20,
            mainAxisItemSpacingPx = 10,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
        )
        val middle = computeLazyGridScrollbarMetrics(
            viewportHeightPx = 700f,
            topPaddingPx = 8f,
            bottomPaddingPx = 24f,
            minThumbHeightPx = 32f,
            firstVisibleItemIndex = 10,
            firstVisibleItemScrollOffset = 0,
            visibleRowHeightsPx = listOf(300, 300, 80),
            visibleItemCount = 5,
            totalItemCount = 20,
            mainAxisItemSpacingPx = 10,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
        )
        val bottom = computeLazyGridScrollbarMetrics(
            viewportHeightPx = 700f,
            topPaddingPx = 8f,
            bottomPaddingPx = 24f,
            minThumbHeightPx = 32f,
            firstVisibleItemIndex = 15,
            firstVisibleItemScrollOffset = 0,
            visibleRowHeightsPx = listOf(300, 300, 80),
            visibleItemCount = 5,
            totalItemCount = 20,
            mainAxisItemSpacingPx = 10,
            beforeContentPaddingPx = 0,
            afterContentPaddingPx = 0,
            atBottom = true,
        )

        assertNotNull(top)
        assertNotNull(middle)
        assertNotNull(bottom)
        assertEquals(8f, top!!.thumbTopPx, 0.01f)
        assertTrue(middle!!.thumbTopPx > top.thumbTopPx)
        assertTrue(bottom!!.thumbTopPx > middle.thumbTopPx)
        assertEquals(700f - 24f, bottom.thumbTopPx + bottom.thumbHeightPx, 0.01f)
    }
}
