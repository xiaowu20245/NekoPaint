package io.github.xiaowu20245.nekopaint.core.workflow.lora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoraStackCodecTest {

    @Test
    fun parsesEmptyValues() {
        assertEquals(emptyList<LoraStackCodec.Item>(), LoraStackCodec.parse(""))
        assertEquals(emptyList<LoraStackCodec.Item>(), LoraStackCodec.parse("[]"))
    }

    @Test
    fun parsesArrayAndObjectForms() {
        val array = LoraStackCodec.parse(
            """[{"lora":"Anima\\x.safetensors","name":"x.safetensors","weight":0.8,"text_encoder_weight":0.6,"paused":true}]""",
        )
        assertNotNull(array)
        val item = array!!.single()
        assertEquals("Anima\\x.safetensors", item.file)
        assertEquals("x.safetensors", item.name)
        assertEquals(0.8, item.modelStrength, 0.0001)
        assertEquals(0.6, item.clipStrength, 0.0001)

        val objectForm = LoraStackCodec.parse(
            """{"lora":[{"lora":"x.safetensors","weight":1}],"temp_lora":[]}""",
        )
        assertEquals("x.safetensors", objectForm!!.single().file)
    }

    @Test
    fun preservesUnknownFieldsWhenEncoding() {
        val parsed = LoraStackCodec.parse(
            """[{"lora":"x.safetensors","name":"x","weight":1,"text_encoder_weight":1,"paused":true}]""",
        )!!.single()
        val encoded = LoraStackCodec.encode(listOf(parsed))
        assertTrue(encoded.contains("\"paused\":true"))
        val roundTrip = LoraStackCodec.parse(encoded)!!.single()
        assertEquals("x.safetensors", roundTrip.file)
    }

    @Test
    fun rejectsMalformedValues() {
        assertNull(LoraStackCodec.parse("not json"))
        assertNull(LoraStackCodec.parse("""[{"weight":1}]"""))
        assertNull(LoraStackCodec.parse("""{"lora":"x"}"""))
    }

    @Test
    fun createsAndEncodesNewItem() {
        val encoded = LoraStackCodec.encode(
            listOf(LoraStackCodec.newItem("Anima\\x.safetensors")),
        )
        val item = LoraStackCodec.parse(encoded)!!.single()
        assertEquals("Anima\\x.safetensors", item.file)
        assertEquals(1.0, item.modelStrength, 0.0001)
        assertEquals(1.0, item.clipStrength, 0.0001)
        assertEquals(false, item.hidden)
    }

    @Test
    fun sanitizesNonFiniteWeightsInParseAndEncode() {
        val parsed = LoraStackCodec.parse(
            """[{"lora":"x.safetensors","weight":"NaN","text_encoder_weight":"1e500"}]""",
        )!!.single()
        assertEquals(1.0, parsed.modelStrength, 0.0001)
        assertEquals(1.0, parsed.clipStrength, 0.0001)

        val encoded = LoraStackCodec.encode(
            listOf(
                LoraStackCodec.newItem("x.safetensors").copy(
                    modelStrength = Double.NaN,
                    clipStrength = Double.POSITIVE_INFINITY,
                ),
            ),
        )
        val roundTrip = LoraStackCodec.parse(encoded)!!.single()
        assertEquals(1.0, roundTrip.modelStrength, 0.0001)
        assertEquals(1.0, roundTrip.clipStrength, 0.0001)
    }
}
