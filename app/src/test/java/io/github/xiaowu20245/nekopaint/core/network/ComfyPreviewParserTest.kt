package io.github.xiaowu20245.nekopaint.core.network

import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComfyPreviewParserTest {

    @Test
    fun parsesJpegPreviewFrame() {
        val image = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        val parsed = parseComfyPreview(frame(eventType = 1, imageType = 1, image = image))
        assertEquals("image/jpeg", parsed?.mimeType)
        assertArrayEquals(image, parsed?.bytes)
    }

    @Test
    fun parsesPngPreviewFrame() {
        val image = byteArrayOf(0x55, 0x66)
        val parsed = parseComfyPreview(frame(eventType = 1, imageType = 2, image = image))
        assertEquals("image/png", parsed?.mimeType)
        assertArrayEquals(image, parsed?.bytes)
    }

    @Test
    fun rejectsShortFrame() {
        assertNull(parseComfyPreview(ByteArray(8)))
        assertNull(parseComfyPreview(ByteArray(3)))
    }

    @Test
    fun rejectsNonPreviewEvent() {
        val frame = frame(eventType = 2, imageType = 1, image = byteArrayOf(1))
        assertNull(parseComfyPreview(frame))
    }

    @Test
    fun rejectsUnknownImageType() {
        val frame = frame(eventType = 1, imageType = 9, image = byteArrayOf(1))
        assertNull(parseComfyPreview(frame))
    }

    private fun frame(eventType: Int, imageType: Int, image: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + image.size)
            .putInt(eventType)
            .putInt(imageType)
            .put(image)
            .array()
}
