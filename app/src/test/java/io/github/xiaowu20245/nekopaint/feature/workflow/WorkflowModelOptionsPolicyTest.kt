package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterConstraints
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.data.repository.ModelFolderResult
import io.github.xiaowu20245.nekopaint.data.repository.ModelFolderSnapshot
import io.github.xiaowu20245.nekopaint.data.repository.ModelSource
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkflowModelOptionsPolicyTest {

    @Test
    fun preserveOptionsKeepsFreshLoraListAcrossPresetReplace() {
        val loaded = template(
            loraValue = """[{"lora":"old.safetensors","name":"old.safetensors","weight":1.0,"text_encoder_weight":1.0}]""",
            loraOptions = listOf("old.safetensors", "brand_new.safetensors"),
            loraSource = "NETWORK",
            ckptValue = "base.safetensors",
            ckptOptions = listOf("base.safetensors", "v2.safetensors"),
            ckptSource = "NETWORK",
        )
        // 模拟切换预设后磁盘返回的模板：值已更新，但 constraints.options 仍是旧快照或空列表。
        val fromDisk = template(
            loraValue = "[]",
            loraOptions = listOf("old.safetensors"),
            loraSource = null,
            ckptValue = "v3.safetensors",
            ckptOptions = emptyList(),
            ckptSource = null,
        )

        val merged = WorkflowModelOptionsPolicy.preserveOptions(loaded, fromDisk)
        val lora = merged.candidates.first { it.id == "10:lora_str" }
        val ckpt = merged.candidates.first { it.id == "4:ckpt_name" }

        assertEquals("[]", lora.value)
        assertEquals(listOf("old.safetensors", "brand_new.safetensors"), lora.constraints.options)
        assertEquals("NETWORK", lora.constraints.optionsSource)

        assertEquals("v3.safetensors", ckpt.value)
        assertEquals(
            listOf("v3.safetensors", "base.safetensors", "v2.safetensors"),
            ckpt.constraints.options,
        )
        assertEquals("NETWORK", ckpt.constraints.optionsSource)
    }

    @Test
    fun applyResultReplacesLoraStackOptionsWithoutInjectingJsonValue() {
        val current = template(
            loraValue = """[{"lora":"a.safetensors","name":"a.safetensors","weight":1.0,"text_encoder_weight":1.0}]""",
            loraOptions = listOf("a.safetensors"),
            loraSource = "CACHE",
            ckptValue = "base.safetensors",
            ckptOptions = emptyList(),
            ckptSource = null,
        )
        val result = ModelFolderResult(
            mapOf(
                "loras" to ModelFolderSnapshot(
                    models = listOf("a.safetensors", "fresh.safetensors"),
                    source = ModelSource.NETWORK,
                ),
                "checkpoints" to ModelFolderSnapshot(
                    models = listOf("other.safetensors"),
                    source = ModelSource.NETWORK,
                ),
            ),
        )

        val updated = WorkflowModelOptionsPolicy.applyResult(
            template = current,
            folderByCandidate = WorkflowModelOptionsPolicy.foldersFor(current),
            result = result,
        )
        val lora = updated.candidates.first { it.id == "10:lora_str" }
        val ckpt = updated.candidates.first { it.id == "4:ckpt_name" }

        assertEquals(listOf("a.safetensors", "fresh.safetensors"), lora.constraints.options)
        assertEquals("NETWORK", lora.constraints.optionsSource)
        assertEquals(listOf("base.safetensors", "other.safetensors"), ckpt.constraints.options)
        assertEquals("NETWORK", ckpt.constraints.optionsSource)
    }

    @Test
    fun applyResultKeepsExistingOptionsWhenRemoteEmpty() {
        val current = template(
            loraValue = "[]",
            loraOptions = listOf("cached.safetensors"),
            loraSource = "CACHE",
            ckptValue = "base.safetensors",
            ckptOptions = listOf("base.safetensors"),
            ckptSource = "CACHE",
        )
        val result = ModelFolderResult(
            mapOf(
                "loras" to ModelFolderSnapshot(emptyList(), ModelSource.ERROR),
            ),
        )

        val updated = WorkflowModelOptionsPolicy.applyResult(
            template = current,
            folderByCandidate = WorkflowModelOptionsPolicy.foldersFor(current),
            result = result,
        )
        val lora = updated.candidates.first { it.id == "10:lora_str" }

        assertEquals(listOf("cached.safetensors"), lora.constraints.options)
        assertEquals("ERROR", lora.constraints.optionsSource)
    }

    @Test
    fun applyResultAutoFillsBlankCheckpointWithPreferredModel() {
        val current = template(
            loraValue = "[]",
            loraOptions = emptyList(),
            loraSource = null,
            ckptValue = "",
            ckptOptions = emptyList(),
            ckptSource = null,
        )
        val result = ModelFolderResult(
            mapOf(
                "checkpoints" to ModelFolderSnapshot(
                    models = listOf(
                        """Anima_1.0\sam3.1_multiplex_fp16.safetensors""",
                        "sdpose_wholebody_fp16.safetensors",
                        "waiIllustriousSDXL_v170.safetensors",
                    ),
                    source = ModelSource.NETWORK,
                ),
            ),
        )

        val updated = WorkflowModelOptionsPolicy.applyResult(
            template = current,
            folderByCandidate = WorkflowModelOptionsPolicy.foldersFor(current),
            result = result,
        )
        val ckpt = updated.candidates.first { it.id == "4:ckpt_name" }
        assertEquals("waiIllustriousSDXL_v170.safetensors", ckpt.value)
    }

    @Test
    fun fillsBlankSplitDiffusionModelsWhenRemoteFoldersArrive() {
        val splitTemplate = WorkflowTemplate(
            id = "tpl-split",
            name = "split",
            sourceFileName = "builtin_txt2img.diffusion.json",
            sourceHash = "hash-split",
            importedAt = 1L,
            nodeCount = 6,
            reachableNodeCount = 6,
            candidates = listOf(
                ParameterCandidate(
                    id = "4:unet_name",
                    nodeId = "4",
                    inputName = "unet_name",
                    label = "UNet 模型",
                    type = ParameterType.ENUM,
                    group = ParameterGroup.MODEL,
                    value = "",
                    constraints = ParameterConstraints(),
                    classType = "UNETLoader",
                ),
                ParameterCandidate(
                    id = "40:clip_name",
                    nodeId = "40",
                    inputName = "clip_name",
                    label = "CLIP 模型",
                    type = ParameterType.ENUM,
                    group = ParameterGroup.MODEL,
                    value = "",
                    constraints = ParameterConstraints(),
                    classType = "CLIPLoader",
                ),
                ParameterCandidate(
                    id = "41:vae_name",
                    nodeId = "41",
                    inputName = "vae_name",
                    label = "VAE",
                    type = ParameterType.ENUM,
                    group = ParameterGroup.MODEL,
                    value = "",
                    constraints = ParameterConstraints(),
                    classType = "VAELoader",
                ),
            ),
        )
        val result = ModelFolderResult(
            mapOf(
                "diffusion_models" to ModelFolderSnapshot(
                    models = listOf("anima_baseV10.safetensors"),
                    source = ModelSource.NETWORK,
                ),
                "text_encoders" to ModelFolderSnapshot(
                    models = listOf("qwen_3_06b_base.safetensors"),
                    source = ModelSource.NETWORK,
                ),
                "vae" to ModelFolderSnapshot(
                    models = listOf("pixel_space", "qwen_image_vae.safetensors"),
                    source = ModelSource.NETWORK,
                ),
            ),
        )
        val updated = WorkflowModelOptionsPolicy.applyResult(
            template = splitTemplate,
            folderByCandidate = WorkflowModelOptionsPolicy.foldersFor(splitTemplate),
            result = result,
        )
        assertEquals("anima_baseV10.safetensors", updated.candidates.first { it.id == "4:unet_name" }.value)
        assertEquals("qwen_3_06b_base.safetensors", updated.candidates.first { it.id == "40:clip_name" }.value)
        assertEquals("qwen_image_vae.safetensors", updated.candidates.first { it.id == "41:vae_name" }.value)
    }

    private fun template(
        loraValue: String,
        loraOptions: List<String>,
        loraSource: String?,
        ckptValue: String,
        ckptOptions: List<String>,
        ckptSource: String?,
    ): WorkflowTemplate = WorkflowTemplate(
        id = "tpl-1",
        name = "test",
        sourceFileName = "test.json",
        sourceHash = "hash-1",
        importedAt = 1L,
        nodeCount = 2,
        reachableNodeCount = 2,
        candidates = listOf(
            ParameterCandidate(
                id = "10:lora_str",
                nodeId = "10",
                inputName = "lora_str",
                label = "LoRA",
                type = ParameterType.LORA_STACK,
                group = ParameterGroup.MODEL,
                value = loraValue,
                constraints = ParameterConstraints(
                    options = loraOptions,
                    optionsSource = loraSource,
                ),
                classType = "WeiLinPromptUI",
            ),
            ParameterCandidate(
                id = "4:ckpt_name",
                nodeId = "4",
                inputName = "ckpt_name",
                label = "大模型",
                type = ParameterType.ENUM,
                group = ParameterGroup.MODEL,
                value = ckptValue,
                constraints = ParameterConstraints(
                    options = ckptOptions,
                    optionsSource = ckptSource,
                ),
                classType = "CheckpointLoaderSimple",
            ),
        ),
    )
}
