package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptPartWeightCodecTest {

    @Test
    fun `splitPromptParts protects compound weights braces lora and escaped parens`() {
        val raw = "1girl, (red eyes, smile:1.2), {red|blue, green} hair, <lora:test:0.8>, kemomimi-chan \\(naga u\\)"
        assertEquals(
            listOf(
                "1girl",
                "(red eyes, smile:1.2)",
                "{red|blue, green} hair",
                "<lora:test:0.8>",
                "kemomimi-chan \\(naga u\\)",
            ),
            PromptPartWeightCodec.splitPromptParts(raw),
        )
    }

    @Test
    fun `parsePart resolves bare weighted stacked escaped and colon tags`() {
        val bare = PromptPartWeightCodec.parsePart("fox ears")
        assertEquals("fox ears", bare.text)
        assertEquals(1.0f, bare.weight, 0.001f)
        assertFalse(bare.hasCustomWeight)

        val explicit = PromptPartWeightCodec.parsePart("(fox ears:1.2)")
        assertEquals("fox ears", explicit.text)
        assertEquals(1.2f, explicit.weight, 0.001f)
        assertTrue(explicit.hasCustomWeight)

        val reduced = PromptPartWeightCodec.parsePart("(fox ears:0.8)")
        assertEquals("fox ears", reduced.text)
        assertEquals(0.8f, reduced.weight, 0.001f)
        assertTrue(reduced.hasCustomWeight)

        val singleImplicit = PromptPartWeightCodec.parsePart("(fox ears)")
        assertEquals("fox ears", singleImplicit.text)
        assertEquals(1.1f, singleImplicit.weight, 0.001f)
        assertTrue(singleImplicit.hasCustomWeight)

        val doubleImplicit = PromptPartWeightCodec.parsePart("((fox ears))")
        assertEquals("fox ears", doubleImplicit.text)
        assertEquals(1.21f, doubleImplicit.weight, 0.001f)

        val unitExplicit = PromptPartWeightCodec.parsePart("(fox ears:1.0)")
        assertEquals("fox ears", unitExplicit.text)
        assertEquals(1.0f, unitExplicit.weight, 0.001f)
        assertFalse(unitExplicit.hasCustomWeight)

        val escapedParenWeighted = PromptPartWeightCodec.parsePart("(kemomimi-chan \\(naga u\\):1.3)")
        assertEquals("kemomimi-chan \\(naga u\\)", escapedParenWeighted.text)
        assertEquals(1.3f, escapedParenWeighted.weight, 0.001f)

        val artistWeighted = PromptPartWeightCodec.parsePart("(artist:foo:1.2)")
        assertEquals("artist:foo", artistWeighted.text)
        assertEquals(1.2f, artistWeighted.weight, 0.001f)

        val artistImplicit = PromptPartWeightCodec.parsePart("(artist:foo)")
        assertEquals("artist:foo", artistImplicit.text)
        assertEquals(1.1f, artistImplicit.weight, 0.001f)

        val bareArtist = PromptPartWeightCodec.parsePart("artist:foo")
        assertEquals("artist:foo", bareArtist.text)
        assertEquals(1.0f, bareArtist.weight, 0.001f)
        assertFalse(bareArtist.hasWeightSyntax)

        val twoWrappedGroups = PromptPartWeightCodec.parsePart("(a:1.2) (b:1.3)")
        assertEquals("(a:1.2) (b:1.3)", twoWrappedGroups.text)
        assertFalse(twoWrappedGroups.hasWeightSyntax)

        val embeddingWeighted = PromptPartWeightCodec.parsePart("(embedding:EasyNegative:1.1)")
        assertEquals("embedding:EasyNegative", embeddingWeighted.text)
        assertEquals(1.1f, embeddingWeighted.weight, 0.001f)
    }

    @Test
    fun `formatPart strips parens at 1_0 and clamps out of bounds`() {
        assertEquals("fox ears", PromptPartWeightCodec.formatPart(" fox ears ", 1.0f))
        assertEquals("(fox ears:1.2)", PromptPartWeightCodec.formatPart("fox ears", 1.2f))
        assertEquals("(fox ears:0.8)", PromptPartWeightCodec.formatPart("fox ears", 0.8f))
        assertEquals("(fox ears:0.1)", PromptPartWeightCodec.formatPart("fox ears", 0.01f))
        assertEquals("(fox ears:2.0)", PromptPartWeightCodec.formatPart("fox ears", 3.5f))
        assertEquals("", PromptPartWeightCodec.formatPart("   ", 1.2f))
    }

    @Test
    fun `stepWeight snaps to tenths within bounds`() {
        assertEquals(1.1f, PromptPartWeightCodec.stepWeight(1.0f, 0.1f), 0.001f)
        assertEquals(1.3f, PromptPartWeightCodec.stepWeight(1.21f, 0.1f), 0.001f)
        assertEquals(0.1f, PromptPartWeightCodec.stepWeight(0.1f, -0.1f), 0.001f)
        assertEquals(2.0f, PromptPartWeightCodec.stepWeight(2.0f, 0.1f), 0.001f)
    }

    @Test
    fun `movePart swaps cleanly and ignores out of bounds`() {
        val parts = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), PromptPartWeightCodec.movePart(parts, 1, -1))
        assertEquals(listOf("a", "c", "b"), PromptPartWeightCodec.movePart(parts, 1, 1))
        assertEquals(parts, PromptPartWeightCodec.movePart(parts, 0, -1))
        assertEquals(parts, PromptPartWeightCodec.movePart(parts, 2, 1))
    }

    @Test
    fun `expandGroupPart replaces placeholder with group tags`() {
        val parts = listOf("1girl", "#画质组", "smile")
        val group = PromptTagGroup(id = "1", name = "画质组", tags = listOf("masterpiece", "best quality"))
        assertEquals(
            listOf("1girl", "masterpiece", "best quality", "smile"),
            PromptPartWeightCodec.expandGroupPart(parts, 1, group),
        )
    }

    @Test
    fun `classifyPart recognizes embedding inline lora dynamic choice artist character and BREAK`() {
        assertEquals(
            PromptPartSpecialKind.Embedding("EasyNegative"),
            PromptPartWeightCodec.classifyPart("embedding:EasyNegative"),
        )
        assertEquals(
            PromptPartSpecialKind.Embedding("bad-hands"),
            PromptPartWeightCodec.classifyPart("Embedding: bad-hands"),
        )

        assertEquals(
            PromptPartSpecialKind.InlineLora("anime_style", 0.8f, null),
            PromptPartWeightCodec.classifyPart("<lora:anime_style:0.8>"),
        )
        assertEquals(
            PromptPartSpecialKind.InlineLora("sub/style", 0.9f, 0.6f),
            PromptPartWeightCodec.classifyPart("<lora:sub/style:0.9:0.6>"),
        )
        assertEquals(
            PromptPartSpecialKind.InlineLora("default_lora", 1.0f, null),
            PromptPartWeightCodec.classifyPart("<lora:default_lora>"),
        )

        assertEquals(
            PromptPartSpecialKind.DynamicChoice(3),
            PromptPartWeightCodec.classifyPart("{red|blue|white} hair"),
        )
        assertEquals(
            PromptPartSpecialKind.Normal,
            PromptPartWeightCodec.classifyPart("{onlyone}"),
        )

        assertEquals(
            PromptPartSpecialKind.Artist("naga_u"),
            PromptPartWeightCodec.classifyPart("artist:naga_u"),
        )
        assertEquals(
            PromptPartSpecialKind.Character("rem"),
            PromptPartWeightCodec.classifyPart("character:rem"),
        )
        assertEquals(
            PromptPartSpecialKind.BreakToken,
            PromptPartWeightCodec.classifyPart("BREAK"),
        )
        assertEquals(
            PromptPartSpecialKind.Normal,
            PromptPartWeightCodec.classifyPart("break"),
        )
        assertEquals(
            PromptPartSpecialKind.Normal,
            PromptPartWeightCodec.classifyPart("fox ears"),
        )
    }

    @Test
    fun `formatInlineLora supports single dual clamping and blank names`() {
        assertEquals(
            "<lora:anime_style:1.2>",
            PromptPartWeightCodec.formatInlineLora(" anime_style ", 1.2f),
        )
        assertEquals(
            "<lora:sub/style:1.1:0.6>",
            PromptPartWeightCodec.formatInlineLora("sub/style", 1.1f, 0.6f),
        )
        assertEquals(
            "<lora:test:2.0>",
            PromptPartWeightCodec.formatInlineLora("test", 5.0f),
        )
        assertEquals("", PromptPartWeightCodec.formatInlineLora("  ", 1.0f))
    }
}
