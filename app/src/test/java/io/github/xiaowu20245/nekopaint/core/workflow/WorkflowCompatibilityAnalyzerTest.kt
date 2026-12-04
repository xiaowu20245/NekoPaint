package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCapability
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowIssueSeverity
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.network.NodeInfoDto
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowCompatibilityAnalyzerTest {

    private fun graphOf(raw: String) =
        (WorkflowParser.parse(raw) as WorkflowParseResult.Success).graph

    @Test
    fun detectsTextToImage() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "EmptyLatentImage", "inputs": {"width": 512, "height": 512, "batch_size": 1}},
              "2": {"class_type": "KSampler", "inputs": {"latent_image": ["1", 0]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.TEXT_TO_IMAGE, result.mode)
        assertTrue(result.imageSlots.isEmpty())
        assertTrue(result.maskSlots.isEmpty())
        assertTrue(result.issues.any { it.message.contains("未连接服务器") })
    }

    @Test
    fun detectsConnectedLoadImage() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "input.png"}},
              "2": {"class_type": "SaveImage", "inputs": {"images": ["1", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.IMAGE_TO_IMAGE, result.mode)
        assertEquals("1", result.imageSlots.single().nodeId)
        assertEquals("input.png", result.imageSlots.single().currentValue)
    }

    @Test
    fun detectsImageAndMaskSlots() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "input.png"}},
              "2": {"class_type": "MaskConsumer", "inputs": {"image": ["1", 0], "mask": ["1", 1]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.MASK_INPAINT, result.mode)
        assertEquals(1, result.imageSlots.size)
        assertEquals(1, result.maskSlots.size)
        assertEquals("1", result.maskSlots.single().nodeId)
    }

    @Test
    fun reportsMissingRequiredInput() {
        val catalog = NodeCatalog(
            mapOf(
                "DetailerForEach" to Json.decodeFromString<NodeInfoDto>(
                    """
                    {"input":{"required":{"image":["IMAGE"],"segs":["SEGS"]}}}
                    """.trimIndent(),
                ),
            ),
        )
        val graph = graphOf(
            """
            {
              "1": {"class_type": "DetailerForEach", "inputs": {"segs": ["2", 0]}},
              "2": {"class_type": "SaveImage", "inputs": {"images": ["1", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog)

        assertTrue(
            result.issues.any {
                it.severity == WorkflowIssueSeverity.ERROR &&
                    it.message.contains("缺少必需输入 `image`")
            },
        )
    }

    @Test
    fun detectsDanbooruPromptFlowingIntoTextInput() {
        val graph = graphOf(
            """
            {
              "561": {"class_type": "DanbooruGalleryNode", "inputs": {"selection_data": "{\"selections\":[{\"prompt\":\"external\"}]}" }},
              "405": {"class_type": "PreviewAny", "inputs": {"source": ["561", 1]}},
              "96": {"class_type": "WeiLinPromptUIWithoutLora", "inputs": {"positive": "my prompt", "opt_text": ["405", 0]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["96", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertTrue(
            result.issues.any {
                it.severity == WorkflowIssueSeverity.ERROR &&
                    it.message.contains("D站画廊包含外部提示词") &&
                    it.message.contains("96.opt_text")
            },
        )
    }

    @Test
    fun reportsOrphanLoadImageAndUiPlaceholder() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "orphan.png"}},
              "2": {"class_type": "PreviewBridge", "inputs": {"image": "$2-0"}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertTrue(
            result.issues.any {
                it.nodeId == "1" && it.message.contains("没有接入输出链路")
            },
        )
        assertTrue(
            result.issues.any {
                it.nodeId == "2" && it.severity == WorkflowIssueSeverity.ERROR &&
                    it.message.contains("UI 占位值")
            },
        )
    }

    @Test
    fun detectsSd3LatentAsTextToImage() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "EmptySD3LatentImage", "inputs": {"width": 1024, "height": 1024}},
              "2": {"class_type": "KSampler", "inputs": {"latent_image": ["1", 0]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.TEXT_TO_IMAGE, result.mode)
    }

    @Test
    fun detectsLoadImageOutputAsExternalImage() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImageOutput", "inputs": {"image": "output.png"}},
              "2": {"class_type": "SaveImage", "inputs": {"images": ["1", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.IMAGE_TO_IMAGE, result.mode)
        assertEquals("1", result.imageSlots.single().nodeId)
    }

    @Test
    fun detectsGeneratedMaskInputAsInpaint() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "input.png"}},
              "2": {"class_type": "ImageToMask", "inputs": {"image": ["1", 0]}},
              "3": {"class_type": "InpaintConsumer", "inputs": {"image": ["1", 0], "mask": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.MASK_INPAINT, result.mode)
        assertEquals(1, result.imageSlots.size)
    }

    @Test
    fun detectsVideoWorkflow() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "EmptyHunyuanLatentVideo", "inputs": {"width": 720, "height": 1280}},
              "2": {"class_type": "WanVideoSampler", "inputs": {"latent": ["1", 0]}},
              "3": {"class_type": "SaveVideo", "inputs": {"video": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.VIDEO, result.mode)
        assertTrue(WorkflowCapability.VIDEO in result.capabilities)
    }

    @Test
    fun detectsDetailerOnlyWorkflow() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "FaceDetailer", "inputs": {}},
              "2": {"class_type": "SaveImage", "inputs": {"images": ["1", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.AUTO_DETAIL, result.mode)
        assertTrue(WorkflowCapability.DETAILER in result.capabilities)
    }

    @Test
    fun textToImageWithDetailerKeepsTextModeButAddsCapability() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "EmptyLatentImage", "inputs": {"width": 512, "height": 512}},
              "2": {"class_type": "KSampler", "inputs": {"latent_image": ["1", 0]}},
              "3": {"class_type": "FaceDetailer", "inputs": {"image": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.TEXT_TO_IMAGE, result.mode)
        assertTrue(WorkflowCapability.DETAILER in result.capabilities)
    }

    @Test
    fun loadImageMaskOnlyCreatesMaskSlot() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImageMask", "inputs": {"image": "mask.png", "channel": "red"}},
              "2": {"class_type": "MaskConsumer", "inputs": {"mask": ["1", 0]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.MASK_INPAINT, result.mode)
        assertTrue(result.imageSlots.isEmpty())
        assertEquals("1", result.maskSlots.single().nodeId)
        assertEquals("mask.png", result.maskSlots.single().currentValue)
    }

    @Test
    fun loadImageMaskNeverCreatesImageSlotEvenWhenSlotZeroIsConsumedAsImage() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImageMask", "inputs": {"image": "mask.png", "channel": "red"}},
              "2": {"class_type": "ImageConsumer", "inputs": {"image": ["1", 0]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertTrue(result.imageSlots.isEmpty())
        assertEquals("1", result.maskSlots.single().nodeId)
    }

    @Test
    fun loadImageMaskUnreachableStillWarns() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImageMask", "inputs": {"image": "orphan-mask.png", "channel": "red"}},
              "2": {"class_type": "EmptyLatentImage", "inputs": {"width": 512, "height": 512}},
              "3": {"class_type": "KSampler", "inputs": {"latent_image": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertTrue(
            result.issues.any {
                it.nodeId == "1" && it.message.contains("没有接入输出链路")
            },
        )
        assertTrue(result.maskSlots.isEmpty())
    }

    @Test
    fun loadImageWithOnlyMaskConsumerCreatesMaskSlotOnly() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "input.png"}},
              "2": {"class_type": "MaskConsumer", "inputs": {"mask": ["1", 1]}},
              "3": {"class_type": "SaveImage", "inputs": {"images": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.MASK_INPAINT, result.mode)
        assertTrue(result.imageSlots.isEmpty())
        assertEquals("1", result.maskSlots.single().nodeId)
    }

    @Test
    fun detectsControlNetAndUpscaleCapabilities() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "EmptyLatentImage", "inputs": {"width": 512, "height": 512}},
              "2": {"class_type": "ControlNetApplyAdvanced", "inputs": {"latent": ["1", 0]}},
              "3": {"class_type": "ImageUpscaleWithModel", "inputs": {"image": ["2", 0]}},
              "4": {"class_type": "SaveImage", "inputs": {"images": ["3", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.TEXT_TO_IMAGE, result.mode)
        assertTrue(WorkflowCapability.CONTROL_NET in result.capabilities)
        assertTrue(WorkflowCapability.UPSCALE in result.capabilities)
    }

    @Test
    fun imageToVideoWithLoadImageClassifiesAsVideoRatherThanImg2Img() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "ref.png"}},
              "2": {"class_type": "WanImageToVideo", "inputs": {"start_image": ["1", 0]}},
              "3": {"class_type": "SaveVideo", "inputs": {"video": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.VIDEO, result.mode)
        assertTrue(WorkflowCapability.VIDEO in result.capabilities)
        assertTrue(result.issues.any { it.severity == WorkflowIssueSeverity.WARNING })
    }

    @Test
    fun detectsAudioWorkflowAndWarnsUnsupportedAudioLoader() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadAudio", "inputs": {"audio": "bgm.wav"}},
              "2": {"class_type": "SaveAudio", "inputs": {"audio": ["1", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.AUDIO, result.mode)
        assertTrue(WorkflowCapability.AUDIO in result.capabilities)
        assertTrue(result.issues.any { it.nodeId == "1" && it.message.contains("非图片文件") })
        assertTrue(result.issues.any { it.message.contains("音频生成工作流") })
    }

    @Test
    fun detectsThreeDWorkflowFromMeshNodeAndSaveGLB() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "obj.png"}},
              "2": {"class_type": "Hunyuan3DMeshGen", "inputs": {"image": ["1", 0]}},
              "3": {"class_type": "SaveGLB", "inputs": {"mesh": ["2", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.THREE_D, result.mode)
        assertTrue(WorkflowCapability.THREE_D in result.capabilities)
    }

    @Test
    fun detectsFutureNonImageWorkflowViaCatalogOutputType() {
        val catalog = NodeCatalog(
            mapOf(
                "FutureBrandNewNode" to Json.decodeFromString<NodeInfoDto>(
                    """{"input":{"required":{"prompt":["STRING"]}},"output":["AUDIO"]}""",
                ),
            ),
        )
        val graph = graphOf(
            """
            {
              "1": {"class_type": "FutureBrandNewNode", "inputs": {"prompt": "rain"}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog)

        assertEquals(WorkflowMode.AUDIO, result.mode)
        assertTrue(WorkflowCapability.AUDIO in result.capabilities)
    }

    @Test
    fun detectsTextOnlyWorkflowAsOther() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "PrimitiveString", "inputs": {"value": "hello"}},
              "2": {"class_type": "ShowText", "inputs": {"text": ["1", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.OTHER, result.mode)
    }

    @Test
    fun detectsStableAudioWithEmptyLatentAudioAsAudio() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "EmptyLatentAudio", "inputs": {"seconds": 47.6}},
              "2": {"class_type": "KSampler", "inputs": {"latent_image": ["1", 0]}},
              "3": {"class_type": "VAEDecodeAudio", "inputs": {"samples": ["2", 0]}},
              "4": {"class_type": "SaveAudio", "inputs": {"audio": ["3", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.AUDIO, result.mode)
        assertTrue(WorkflowCapability.AUDIO in result.capabilities)
        assertTrue(result.issues.any { it.message.contains("音频生成工作流") })
    }

    @Test
    fun detectsAudioOutputEvenWithUnknownLatentNodeAsAudio() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "CustomEmptyLatent", "inputs": {"width": 16}},
              "2": {"class_type": "SaveAudio", "inputs": {"audio": ["1", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.AUDIO, result.mode)
        assertTrue(WorkflowCapability.AUDIO in result.capabilities)
    }

    @Test
    fun detectsCommunityHy3dWorkflowAsThreeD() {
        val graph = graphOf(
            """
            {
              "1": {"class_type": "LoadImage", "inputs": {"image": "sofa.png"}},
              "2": {"class_type": "Hy3DModelLoader", "inputs": {"model": "hy3d.safetensors"}},
              "3": {"class_type": "Hy3DGenerateMesh", "inputs": {"image": ["1", 0], "pipeline": ["2", 0]}},
              "4": {"class_type": "Hy3DExportMesh", "inputs": {"trimesh": ["3", 0]}}
            }
            """.trimIndent(),
        )

        val result = WorkflowCompatibilityAnalyzer.analyze(graph, catalog = null)

        assertEquals(WorkflowMode.THREE_D, result.mode)
        assertTrue(WorkflowCapability.THREE_D in result.capabilities)
    }
}
