package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingWorkflowRefillStoreTest {

    @Test
    fun `refill values are consumed only once`() {
        val store = PendingWorkflowRefillStore()
        store.put("template-a", mapOf("1:text" to "fox ears"))

        assertEquals(
            mapOf("1:text" to "fox ears"),
            store.consume("template-a"),
        )
        assertNull(store.consume("template-a"))
    }

    @Test
    fun `empty values are ignored`() {
        val store = PendingWorkflowRefillStore()

        store.put("template-a", emptyMap())

        assertNull(store.consume("template-a"))
    }

    @Test
    fun putImageSendStoresAndConsumesOnce() {
        val store = PendingWorkflowRefillStore()
        val image = HistoryImage(
            filename = "out.png",
            subfolder = "",
            type = "output",
            url = "http://127.0.0.1:8188/view?filename=out.png&subfolder=&type=output",
        )

        store.putImageSend(
            templateId = "tpl-1",
            image = image,
            candidateId = "10:image",
        )

        val consumed = store.consumeRefill("tpl-1")
        assertEquals(image, consumed?.pendingImage)
        assertEquals("10:image", consumed?.targetImageCandidateId)
        assertNull(store.consumeRefill("tpl-1"))
    }

    @Test
    fun putImageSendIgnoresBlankTemplateOrMissingUrl() {
        val store = PendingWorkflowRefillStore()
        val missingUrl = HistoryImage(
            filename = "out.png",
            subfolder = "",
            type = "output",
            url = null,
        )
        val valid = missingUrl.copy(
            url = "http://127.0.0.1:8188/view?filename=out.png&subfolder=&type=output",
        )

        store.putImageSend("tpl-1", missingUrl)
        store.putImageSend("   ", valid)

        assertNull(store.consumeRefill("tpl-1"))
        assertNull(store.consumeRefill("   "))
    }
}
