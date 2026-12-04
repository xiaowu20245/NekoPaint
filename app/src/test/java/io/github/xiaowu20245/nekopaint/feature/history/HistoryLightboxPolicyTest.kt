package io.github.xiaowu20245.nekopaint.feature.history

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryLightboxPolicyTest {

    @Test
    fun buildSessionFlattensBatchesAndLocatesTargetImage() {
        val batch1 = entry(
            promptId = "p1",
            images = listOf(image("a1.png"), image("a2.png")),
        )
        val batch2 = entry(
            promptId = "p2",
            images = listOf(image("b1.png"), image("temp.png", type = "temp")),
        )
        val batch3 = entry(
            promptId = "p3",
            images = listOf(image("c1.png")),
        )

        val session = HistoryLightboxPolicy.buildSession(
            entries = listOf(batch1, batch2, batch3),
            showTempImages = false,
            targetEntry = batch2,
            targetImage = image("b1.png"),
        )

        assertEquals(4, session.items.size)
        assertEquals(listOf("a1.png", "a2.png", "b1.png", "c1.png"), session.items.map { it.image.filename })
        assertEquals(2, session.initialIndex)
    }

    @Test
    fun buildSessionPrependsFallbackWhenTargetNotInFilteredList() {
        val other = entry(promptId = "p1", images = listOf(image("a1.png")))
        val target = entry(promptId = "p2", images = listOf(image("temp.png", type = "temp")))

        val session = HistoryLightboxPolicy.buildSession(
            entries = listOf(other),
            showTempImages = false,
            targetEntry = target,
            targetImage = image("temp.png", type = "temp"),
        )

        assertEquals(0, session.initialIndex)
        assertEquals("temp.png", session.items.first().image.filename)
        assertEquals(2, session.items.size)
    }

    @Test
    fun saveCooldownBlocksRapidRepeatForSameImageAndAllowsOtherImageAfterGlobalDebounce() {
        var now = 10_000L
        val gate = ImageSaveCooldownGate(
            perImageCooldownMs = 3_000L,
            globalCooldownMs = 600L,
            now = { now },
        )
        val urlA = "http://127.0.0.1:8188/view?filename=a.png"
        val urlB = "http://127.0.0.1:8188/view?filename=b.png"

        assertEquals(0L, gate.remainingMs(urlA))
        gate.recordSuccess(urlA)

        // 刚保存完 200ms：同图和异图都在全局防抖内
        now += 200L
        assertTrue(gate.remainingMs(urlA) > 0L)
        assertTrue(gate.remainingMs(urlB) > 0L)

        // 700ms 后：异图允许保存，同图仍在 3s 冷却内
        now += 500L
        assertEquals(0L, gate.remainingMs(urlB))
        assertTrue(gate.remainingMs(urlA) > 0L)

        // 超过 3s 后：同图恢复可保存
        now += 2_500L
        assertEquals(0L, gate.remainingMs(urlA))
    }

    @Test
    fun maxPanOffsetClampsLandscapeImageToActualRenderedBounds() {
        // 16:9 横图在 1080x2400 竖屏下按 Fit 渲染为 1080x607.5；
        // 放大 2 倍后高度 1215 仍小于屏幕高度 2400，因此纵向不允许拖出黑边（maxY == 0）。
        val (maxX2x, maxY2x) = HistoryLightboxPolicy.maxPanOffset(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 1600f,
            imageHeight = 900f,
            scale = 2f,
        )
        assertEquals(540f, maxX2x, 0.5f)
        assertEquals(0f, maxY2x, 0.01f)

        // 放大 4 倍后高度 2430 超出屏幕 30px，纵向只允许拖动 ±15px 到图片边缘。
        val (maxX4x, maxY4x) = HistoryLightboxPolicy.maxPanOffset(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 1600f,
            imageHeight = 900f,
            scale = 4f,
        )
        assertEquals(1620f, maxX4x, 0.5f)
        assertEquals(15f, maxY4x, 0.5f)
    }

    @Test
    fun maxPanOffsetReturnsZeroAtUnzoomedScale() {
        val (maxX, maxY) = HistoryLightboxPolicy.maxPanOffset(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 1600f,
            imageHeight = 900f,
            scale = 1f,
        )
        assertEquals(0f, maxX, 0.01f)
        assertEquals(0f, maxY, 0.01f)
    }

    @Test
    fun doubleTapTargetOffsetZoomsTowardTapAndClampsToImageBounds() {
        val offset = HistoryLightboxPolicy.doubleTapTargetOffset(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 1600f,
            imageHeight = 900f,
            tapX = 900f,
            tapY = 1200f,
            targetScale = 2.5f,
        )
        assertTrue(offset.x < 0f)
        assertEquals(0f, offset.y, 0.01f)
    }

    private fun image(filename: String, type: String = "output") = HistoryImage(
        filename = filename,
        subfolder = "",
        type = type,
        url = "http://127.0.0.1:8188/view?filename=$filename&type=$type",
    )

    private fun entry(promptId: String, images: List<HistoryImage>) = HistoryEntry(
        promptId = promptId,
        serverId = "s1",
        status = "success",
        completed = true,
        timestamp = 1L,
        startedAt = 1L,
        finishedAt = 1L,
        images = images,
        errorNodeId = null,
        errorMessage = null,
    )
}
