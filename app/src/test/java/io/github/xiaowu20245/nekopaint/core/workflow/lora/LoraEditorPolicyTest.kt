package io.github.xiaowu20245.nekopaint.core.workflow.lora

import io.github.xiaowu20245.nekopaint.core.model.workflow.BindingSource
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraTarget
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterConstraints
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoraEditorPolicyTest {

    @Test
    fun detectsWeiLinStackAndSupportsAddRemoveMove() {
        var candidates = listOf(
            candidate("8", "WeiLinPromptUIOnlyLoraStack", "lora_str", "", ParameterType.LORA_STACK),
        )
        var editor = LoraEditorPolicy.detect(candidates)
        val section = editor.sections.single()
        assertEquals("weilin-stack:8", section.id)
        assertTrue(section.entries.isEmpty())
        assertTrue(section.canAdd)
        assertTrue(section.canRemove)
        assertTrue(section.supportsClipStrength)
        assertEquals(setOf("8:lora_str"), editor.consumedCandidateIds)

        candidates = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Add("a.safetensors"))!!
        candidates = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Add("b.safetensors"))!!
        editor = LoraEditorPolicy.detect(candidates)
        assertEquals(listOf("a.safetensors", "b.safetensors"), editor.sections.single().entries.map { it.file })

        candidates = LoraEditorPolicy.apply(candidates, section.id, LoraAction.ModelStrength("0", "0.7"))!!
        candidates = LoraEditorPolicy.apply(candidates, section.id, LoraAction.ClipStrength("0", "0.5"))!!
        candidates = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Move("0", 1))!!
        val items = LoraStackCodec.parse(candidates.single().value)!!
        assertEquals("b.safetensors", items[0].file)
        assertEquals("a.safetensors", items[1].file)
        assertEquals(0.7, items[1].modelStrength, 0.0001)
        assertEquals(0.5, items[1].clipStrength, 0.0001)

        candidates = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Remove("0"))!!
        assertEquals("a.safetensors", LoraStackCodec.parse(candidates.single().value)!!.single().file)
    }

    @Test
    fun rgthreeStackFillsEmptySlotsAndClearsThem() {
        val candidates = listOf(
            enumCandidate("3", "Lora Loader Stack (rgthree)", "lora_01", "None"),
            floatCandidate("3", "Lora Loader Stack (rgthree)", "strength_01", "1.0"),
            enumCandidate("3", "Lora Loader Stack (rgthree)", "lora_02", "None"),
            floatCandidate("3", "Lora Loader Stack (rgthree)", "strength_02", "1.0"),
            enumCandidate("3", "Lora Loader Stack (rgthree)", "lora_03", "x.safetensors"),
            floatCandidate("3", "Lora Loader Stack (rgthree)", "strength_03", "0.8"),
            enumCandidate("3", "Lora Loader Stack (rgthree)", "lora_04", "None"),
            floatCandidate("3", "Lora Loader Stack (rgthree)", "strength_04", "1.0"),
        )
        val editor = LoraEditorPolicy.detect(candidates)
        val section = editor.sections.single()
        assertEquals(listOf("x.safetensors"), section.entries.map { it.file })
        assertFalse(section.supportsClipStrength)
        assertTrue(section.canAdd)

        val added = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Add("a.safetensors"))!!
        assertEquals("a.safetensors", added.value("3", "lora_01"))
        assertEquals("1.0", added.value("3", "strength_01"))

        val removed = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Remove("3"))!!
        assertEquals("None", removed.value("3", "lora_03"))

        val strength = LoraEditorPolicy.apply(candidates, section.id, LoraAction.ModelStrength("3", "0.5"))!!
        assertEquals("0.5", strength.value("3", "strength_03"))
    }

    @Test
    fun crStackUsesSwitchAndSwapClipStrength() {
        val candidates = listOf(
            enumCandidate("6", "CR LoRA Stack", "switch_1", "On"),
            enumCandidate("6", "CR LoRA Stack", "lora_name_1", "x.safetensors"),
            floatCandidate("6", "CR LoRA Stack", "model_weight_1", "1.0"),
            floatCandidate("6", "CR LoRA Stack", "clip_weight_1", "1.0"),
            enumCandidate("6", "CR LoRA Stack", "switch_2", "Off"),
            enumCandidate("6", "CR LoRA Stack", "lora_name_2", "y.safetensors"),
            floatCandidate("6", "CR LoRA Stack", "model_weight_2", "1.0"),
            floatCandidate("6", "CR LoRA Stack", "clip_weight_2", "1.0"),
            enumCandidate("6", "CR LoRA Stack", "switch_3", "Off"),
            enumCandidate("6", "CR LoRA Stack", "lora_name_3", "z.safetensors"),
            floatCandidate("6", "CR LoRA Stack", "model_weight_3", "1.0"),
            floatCandidate("6", "CR LoRA Stack", "clip_weight_3", "1.0"),
        )
        val editor = LoraEditorPolicy.detect(candidates)
        val section = editor.sections.single()
        assertEquals(listOf("x.safetensors"), section.entries.map { it.file })
        assertTrue(section.supportsClipStrength)

        val added = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Add("a.safetensors"))!!
        assertEquals("On", added.value("6", "switch_2"))
        assertEquals("a.safetensors", added.value("6", "lora_name_2"))

        val clip = LoraEditorPolicy.apply(candidates, section.id, LoraAction.ClipStrength("1", "0.4"))!!
        assertEquals("0.4", clip.value("6", "clip_weight_1"))

        val removed = LoraEditorPolicy.apply(candidates, section.id, LoraAction.Remove("1"))!!
        assertEquals("Off", removed.value("6", "switch_1"))
    }

    @Test
    fun standardLoraLoaderIsEditableButNotExtendable() {
        val candidates = listOf(
            enumCandidate("4", "LoraLoader", "lora_name", "x.safetensors"),
            floatCandidate("4", "LoraLoader", "strength_model", "1.0"),
            floatCandidate("4", "LoraLoader", "strength_clip", "1.0"),
        )
        val editor = LoraEditorPolicy.detect(candidates)
        val section = editor.sections.single()
        assertEquals("standard-lora:4", section.id)
        assertFalse(section.canAdd)
        assertFalse(section.canRemove)
        assertEquals(LoraEditorNote.STANDARD_CHAIN, section.note)

        val renamed = LoraEditorPolicy.apply(
            candidates,
            section.id,
            LoraAction.Rename("0", "y.safetensors"),
        )!!
        assertEquals("y.safetensors", renamed.value("4", "lora_name"))

        assertNull(
            LoraEditorPolicy.apply(candidates, section.id, LoraAction.Add("z.safetensors")),
        )
    }

    @Test
    fun unknownLoraNodeStaysOutOfTheEditor() {
        val candidates = listOf(
            candidate("9", "MysteryLoraStack", "lora_str", "", ParameterType.LORA_STACK),
        )
        val editor = LoraEditorPolicy.detect(candidates)
        assertTrue(editor.sections.isEmpty())
        assertTrue(editor.consumedCandidateIds.isEmpty())
    }

    @Test
    fun collectsOptionsAndSourceFromLoraInputs() {
        val candidates = listOf(
            candidate(
                "8",
                "WeiLinPromptUIOnlyLoraStack",
                "lora_str",
                "",
                ParameterType.LORA_STACK,
                options = listOf("a.safetensors", "b.safetensors"),
                source = "NETWORK",
            ),
            enumCandidate(
                "4",
                "LoraLoader",
                "lora_name",
                "c.safetensors",
                options = listOf("None", "c.safetensors"),
                source = "CACHE",
            ),
        )
        val editor = LoraEditorPolicy.detect(candidates)
        assertEquals(listOf("a.safetensors", "b.safetensors", "c.safetensors"), editor.options)
        assertEquals("NETWORK", editor.optionsSource)
    }

    @Test
    fun ignoresNonFiniteStrengthEditsAcrossAdapters() {
        val weiLinCandidates = listOf(
            candidate(
                "10",
                "WeiLinPromptUI",
                "lora_str",
                """[{"lora":"a.safetensors","weight":0.8,"text_encoder_weight":0.8}]""",
                ParameterType.LORA_STACK,
            ),
        )
        val weiLinEditor = LoraEditorPolicy.detect(weiLinCandidates)
        val weiLinPatch = LoraEditorPolicy.apply(
            weiLinCandidates,
            weiLinEditor.sections.single().id,
            LoraAction.ModelStrength("0", "NaN"),
        )
        assertNull(weiLinPatch)

        val standardCandidates = listOf(
            enumCandidate("20", "LoraLoader", "lora_name", "a.safetensors"),
            floatCandidate("20", "LoraLoader", "strength_model", "0.8"),
            floatCandidate("20", "LoraLoader", "strength_clip", "0.8"),
        )
        val standardEditor = LoraEditorPolicy.detect(standardCandidates)
        val standardPatch = LoraEditorPolicy.apply(
            standardCandidates,
            standardEditor.sections.single().id,
            LoraAction.ClipStrength("standard", "1e500"),
        )
        assertNull(standardPatch)
    }

    @Test
    fun detectsDynamicLoraSectionMergesExtraOptionsAndAppliesActions() {
        val target = DynamicLoraTarget(
            sourceNodeId = "4",
            sourceClassType = "CheckpointLoaderSimple",
            supportsClip = true,
        )
        val initial = LoraEditorPolicy.detect(
            candidates = emptyList(),
            dynamicLoraTarget = target,
            dynamicLoras = emptyList(),
            extraOptions = listOf("None", "styleA.safetensors", "detailB.safetensors"),
            extraOptionsSource = "NETWORK",
        )
        val section = initial.sections.single()
        assertEquals("dynamic-lora:4", section.id)
        assertEquals("LoRA", section.title)
        assertTrue(section.canAdd)
        assertTrue(section.canRemove)
        assertTrue(section.canReorder)
        assertTrue(section.supportsClipStrength)
        assertNull(section.note)
        assertEquals(listOf("styleA.safetensors", "detailB.safetensors"), initial.options)
        assertEquals("NETWORK", initial.optionsSource)

        var list = emptyList<DynamicLoraItem>()
        list = LoraEditorPolicy.applyDynamic(list, LoraAction.Add("styleA.safetensors"))!!
        list = LoraEditorPolicy.applyDynamic(list, LoraAction.Add("detailB.safetensors"))!!
        list = LoraEditorPolicy.applyDynamic(list, LoraAction.ModelStrength("0", "0.75"))!!
        list = LoraEditorPolicy.applyDynamic(list, LoraAction.ClipStrength("0", "0.5"))!!
        list = LoraEditorPolicy.applyDynamic(list, LoraAction.Move("0", 1))!!
        assertEquals("detailB.safetensors", list[0].file)
        assertEquals("styleA.safetensors", list[1].file)
        assertEquals(0.75, list[1].modelStrength, 0.0001)
        assertEquals(0.5, list[1].clipStrength, 0.0001)

        assertNull(LoraEditorPolicy.applyDynamic(list, LoraAction.ModelStrength("0", "NaN")))
        assertNull(LoraEditorPolicy.applyDynamic(list, LoraAction.Add("")))

        val renamed = LoraEditorPolicy.applyDynamic(list, LoraAction.Rename("0", "styleC.safetensors"))!!
        assertEquals("styleC.safetensors", renamed[0].file)
        val removed = LoraEditorPolicy.applyDynamic(renamed, LoraAction.Remove("0"))!!
        assertEquals(1, removed.size)
        assertEquals("styleA.safetensors", removed.single().file)
    }

    @Test
    fun suppressesDynamicLoraSectionWhenExistingStackPresent() {
        val target = DynamicLoraTarget(
            sourceNodeId = "1",
            sourceClassType = "CheckpointLoaderSimple",
            supportsClip = true,
        )
        val weiLinCandidates = listOf(
            candidate("8", "WeiLinPromptUIOnlyLoraStack", "lora_str", "", ParameterType.LORA_STACK),
        )
        val editor = LoraEditorPolicy.detect(
            candidates = weiLinCandidates,
            dynamicLoraTarget = target,
        )
        assertEquals(1, editor.sections.size)
        assertEquals("weilin-stack:8", editor.sections.single().id)

        val standardCandidates = listOf(
            enumCandidate("4", "LoraLoader", "lora_name", "x.safetensors"),
            floatCandidate("4", "LoraLoader", "strength_model", "1.0"),
            floatCandidate("4", "LoraLoader", "strength_clip", "1.0"),
        )
        val combined = LoraEditorPolicy.detect(
            candidates = standardCandidates,
            dynamicLoraTarget = target.copy(sourceNodeId = "1"),
        )
        assertEquals(2, combined.sections.size)
        assertEquals("standard-lora:4", combined.sections[0].id)
        assertEquals("dynamic-lora:1", combined.sections[1].id)
        assertEquals("附加 LoRA", combined.sections[1].title)
    }

    private fun candidate(
        nodeId: String,
        classType: String,
        inputName: String,
        value: String,
        type: ParameterType,
        options: List<String> = emptyList(),
        source: String? = null,
    ) = ParameterCandidate(
        id = "$nodeId:$inputName",
        nodeId = nodeId,
        inputName = inputName,
        label = inputName,
        type = type,
        group = ParameterGroup.MODEL,
        value = value,
        constraints = ParameterConstraints(options = options, optionsSource = source),
        source = BindingSource.DIRECT,
        classType = classType,
    )

    private fun enumCandidate(
        nodeId: String,
        classType: String,
        inputName: String,
        value: String,
        options: List<String> = listOf("None", value),
        source: String? = null,
    ) = candidate(
        nodeId = nodeId,
        classType = classType,
        inputName = inputName,
        value = value,
        type = ParameterType.ENUM,
        options = options,
        source = source,
    )

    private fun floatCandidate(
        nodeId: String,
        classType: String,
        inputName: String,
        value: String,
    ) = candidate(
        nodeId = nodeId,
        classType = classType,
        inputName = inputName,
        value = value,
        type = ParameterType.FLOAT,
    )

    private fun List<ParameterCandidate>.value(nodeId: String, inputName: String): String =
        first { it.nodeId == nodeId && it.inputName == inputName }.value
}
