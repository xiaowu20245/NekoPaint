package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import kotlinx.serialization.json.JsonPrimitive

enum class BuiltinWorkflowCategory {
    FROM_SCRATCH,
    EDIT_REWORK,
    ENHANCE,
}

enum class BuiltinWorkflowDifficulty {
    BEGINNER,
    INTERMEDIATE,
}

data class BuiltinWorkflowSpec(
    val id: String,
    val sourceFileName: String,
    val category: BuiltinWorkflowCategory,
    val difficulty: BuiltinWorkflowDifficulty,
    val mode: WorkflowMode,
    val recommendedSketch: Boolean = false,
    val recommendedMask: Boolean = false,
    val recommendedOutpaint: Boolean = false,
    val recommendedArea: Boolean = false,
    val extraSelectedCandidateIds: Set<String> = emptySet(),
    val deselectedCandidateIds: Set<String> = emptySet(),
    val labelOverrides: Map<String, String> = emptyMap(),
    val buildApiJson: (checkpointName: String) -> String,
)

/**
 * 预置常用基础工作流目录：全部仅依赖 ComfyUI 原生内置节点，不依赖第三方插件或外置放大模型。
 */
object BuiltinWorkflowCatalog {

    val all: List<BuiltinWorkflowSpec> = listOf(
        BuiltinWorkflowSpec(
            id = "builtin_txt2img",
            sourceFileName = "builtin_txt2img.api.json",
            category = BuiltinWorkflowCategory.FROM_SCRATCH,
            difficulty = BuiltinWorkflowDifficulty.BEGINNER,
            mode = WorkflowMode.TEXT_TO_IMAGE,
            deselectedCandidateIds = setOf("3:denoise"),
            buildApiJson = ::buildTxt2ImgJson,
        ),
        BuiltinWorkflowSpec(
            id = "builtin_txt2img_hires",
            sourceFileName = "builtin_txt2img_hires.api.json",
            category = BuiltinWorkflowCategory.FROM_SCRATCH,
            difficulty = BuiltinWorkflowDifficulty.BEGINNER,
            mode = WorkflowMode.TEXT_TO_IMAGE,
            extraSelectedCandidateIds = setOf("10:scale_by"),
            deselectedCandidateIds = setOf("3:denoise"),
            buildApiJson = ::buildTxt2ImgHiresJson,
        ),
        BuiltinWorkflowSpec(
            id = "builtin_area_composition",
            sourceFileName = "builtin_area_composition.api.json",
            category = BuiltinWorkflowCategory.FROM_SCRATCH,
            difficulty = BuiltinWorkflowDifficulty.INTERMEDIATE,
            mode = WorkflowMode.TEXT_TO_IMAGE,
            recommendedArea = true,
            extraSelectedCandidateIds = setOf(
                "12:x",
                "12:y",
                "12:width",
                "12:height",
                "12:strength",
                "13:x",
                "13:y",
                "13:width",
                "13:height",
                "13:strength",
            ),
            deselectedCandidateIds = setOf("3:denoise"),
            labelOverrides = mapOf(
                "6:text" to "全局正面提示词",
                "10:text" to "区域 A 提示词（左 / 上）",
                "11:text" to "区域 B 提示词（右 / 下）",
                "7:text" to "负面提示词",
            ),
            buildApiJson = ::buildAreaCompositionApiJson,
        ),
        BuiltinWorkflowSpec(
            id = "builtin_img2img_sketch",
            sourceFileName = "builtin_img2img_sketch.api.json",
            category = BuiltinWorkflowCategory.EDIT_REWORK,
            difficulty = BuiltinWorkflowDifficulty.BEGINNER,
            mode = WorkflowMode.IMAGE_TO_IMAGE,
            recommendedSketch = true,
            buildApiJson = ::buildImg2ImgSketchJson,
        ),
        BuiltinWorkflowSpec(
            id = "builtin_inpaint",
            sourceFileName = "builtin_inpaint.api.json",
            category = BuiltinWorkflowCategory.EDIT_REWORK,
            difficulty = BuiltinWorkflowDifficulty.INTERMEDIATE,
            mode = WorkflowMode.MASK_INPAINT,
            recommendedMask = true,
            buildApiJson = ::buildInpaintJson,
        ),
        BuiltinWorkflowSpec(
            id = "builtin_outpaint",
            sourceFileName = "builtin_outpaint.api.json",
            category = BuiltinWorkflowCategory.EDIT_REWORK,
            difficulty = BuiltinWorkflowDifficulty.BEGINNER,
            mode = WorkflowMode.MASK_INPAINT,
            recommendedOutpaint = true,
            extraSelectedCandidateIds = setOf("11:feathering"),
            buildApiJson = ::buildOutpaintApiJson,
        ),
        BuiltinWorkflowSpec(
            id = "builtin_upscale",
            sourceFileName = "builtin_upscale.api.json",
            category = BuiltinWorkflowCategory.ENHANCE,
            difficulty = BuiltinWorkflowDifficulty.BEGINNER,
            mode = WorkflowMode.IMAGE_TO_IMAGE,
            extraSelectedCandidateIds = setOf("11:scale_by"),
            buildApiJson = ::buildUpscaleJson,
        ),
    )

    fun findById(id: String): BuiltinWorkflowSpec? = all.firstOrNull { it.id == id }

    private fun checkpointLiteral(checkpointName: String): String =
        JsonPrimitive(checkpointName).toString()

    private fun buildTxt2ImgJson(checkpointName: String): String {
        val ckpt = checkpointLiteral(checkpointName)
        return """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": $ckpt
            },
            "_meta": { "title": "加载大模型" }
          },
          "5": {
            "class_type": "EmptyLatentImage",
            "inputs": {
              "width": 832,
              "height": 1216,
              "batch_size": 1
            },
            "_meta": { "title": "空潜空间画布" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "masterpiece, best quality, 1girl, solo, soft lighting",
              "clip": ["4", 1]
            },
            "_meta": { "title": "正向提示词" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "lowres, bad anatomy, bad hands, worst quality, low quality, blurry",
              "clip": ["4", 1]
            },
            "_meta": { "title": "负向提示词" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["5", 0],
              "seed": 123456789,
              "steps": 24,
              "cfg": 7.0,
              "sampler_name": "euler_ancestral",
              "scheduler": "normal",
              "denoise": 1.0
            },
            "_meta": { "title": "采样器" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["3", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "VAE 解码" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "images": ["8", 0],
              "filename_prefix": "NekoPaint_Txt2Img"
            },
            "_meta": { "title": "保存图像" }
          }
        }
        """.trimIndent()
    }

    private fun buildTxt2ImgHiresJson(checkpointName: String): String {
        val ckpt = checkpointLiteral(checkpointName)
        return """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": $ckpt
            },
            "_meta": { "title": "加载大模型" }
          },
          "5": {
            "class_type": "EmptyLatentImage",
            "inputs": {
              "width": 832,
              "height": 1216,
              "batch_size": 1
            },
            "_meta": { "title": "空潜空间画布" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "masterpiece, best quality, 1girl, solo, soft lighting",
              "clip": ["4", 1]
            },
            "_meta": { "title": "正向提示词" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "lowres, bad anatomy, bad hands, worst quality, low quality, blurry",
              "clip": ["4", 1]
            },
            "_meta": { "title": "负向提示词" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["5", 0],
              "seed": 123456789,
              "steps": 24,
              "cfg": 7.0,
              "sampler_name": "euler_ancestral",
              "scheduler": "normal",
              "denoise": 1.0
            },
            "_meta": { "title": "一阶段采样" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["3", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "一阶段解码" }
          },
          "10": {
            "class_type": "ImageScaleBy",
            "inputs": {
              "image": ["8", 0],
              "upscale_method": "lanczos",
              "scale_by": 1.5
            },
            "_meta": { "title": "高清放大" }
          },
          "11": {
            "class_type": "VAEEncode",
            "inputs": {
              "pixels": ["10", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "二阶段编码" }
          },
          "12": {
            "class_type": "KSampler",
            "inputs": {
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["11", 0],
              "seed": 123456789,
              "steps": 16,
              "cfg": 6.5,
              "sampler_name": "euler_ancestral",
              "scheduler": "normal",
              "denoise": 0.45
            },
            "_meta": { "title": "二阶段高清修复" }
          },
          "13": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["12", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "二阶段解码" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "images": ["13", 0],
              "filename_prefix": "NekoPaint_Hires"
            },
            "_meta": { "title": "保存图像" }
          }
        }
        """.trimIndent()
    }

    private fun buildImg2ImgSketchJson(checkpointName: String): String {
        val ckpt = checkpointLiteral(checkpointName)
        return """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": $ckpt
            },
            "_meta": { "title": "加载大模型" }
          },
          "10": {
            "class_type": "LoadImage",
            "inputs": {
              "image": ""
            },
            "_meta": { "title": "底图 / 色块草图" }
          },
          "11": {
            "class_type": "VAEEncode",
            "inputs": {
              "pixels": ["10", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "底图编码" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "masterpiece, best quality, detailed illustration, rich lighting",
              "clip": ["4", 1]
            },
            "_meta": { "title": "正向提示词" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "lowres, bad anatomy, bad hands, worst quality, low quality, blurry",
              "clip": ["4", 1]
            },
            "_meta": { "title": "负向提示词" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["11", 0],
              "seed": 123456789,
              "steps": 24,
              "cfg": 7.0,
              "sampler_name": "euler_ancestral",
              "scheduler": "normal",
              "denoise": 0.8
            },
            "_meta": { "title": "采样器" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["3", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "VAE 解码" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "images": ["8", 0],
              "filename_prefix": "NekoPaint_Img2Img"
            },
            "_meta": { "title": "保存图像" }
          }
        }
        """.trimIndent()
    }

    private fun buildInpaintJson(checkpointName: String): String {
        val ckpt = checkpointLiteral(checkpointName)
        return """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": $ckpt
            },
            "_meta": { "title": "加载大模型" }
          },
          "13": {
            "class_type": "DifferentialDiffusion",
            "inputs": {
              "model": ["4", 0]
            },
            "_meta": { "title": "差分扩散边缘融合" }
          },
          "10": {
            "class_type": "LoadImage",
            "inputs": {
              "image": ""
            },
            "_meta": { "title": "输入底图" }
          },
          "11": {
            "class_type": "LoadImageMask",
            "inputs": {
              "image": "",
              "channel": "red"
            },
            "_meta": { "title": "输入蒙版" }
          },
          "12": {
            "class_type": "VAEEncode",
            "inputs": {
              "pixels": ["10", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "原图潜空间编码" }
          },
          "14": {
            "class_type": "SetLatentNoiseMask",
            "inputs": {
              "samples": ["12", 0],
              "mask": ["11", 0]
            },
            "_meta": { "title": "绑定潜空间蒙版" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "masterpiece, best quality, detailed",
              "clip": ["4", 1]
            },
            "_meta": { "title": "正向提示词" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "lowres, bad anatomy, bad hands, worst quality, low quality, blurry",
              "clip": ["4", 1]
            },
            "_meta": { "title": "负向提示词" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "model": ["13", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["14", 0],
              "seed": 123456789,
              "steps": 24,
              "cfg": 7.0,
              "sampler_name": "euler_ancestral",
              "scheduler": "normal",
              "denoise": 0.8
            },
            "_meta": { "title": "采样器" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["3", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "VAE 解码" }
          },
          "15": {
            "class_type": "ImageCompositeMasked",
            "inputs": {
              "destination": ["10", 0],
              "source": ["8", 0],
              "x": 0,
              "y": 0,
              "resize_source": true,
              "mask": ["11", 0]
            },
            "_meta": { "title": "羽化融合回贴原图" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "images": ["15", 0],
              "filename_prefix": "NekoPaint_Inpaint"
            },
            "_meta": { "title": "保存图像" }
          }
        }
        """.trimIndent()
    }

    private fun buildUpscaleJson(checkpointName: String): String {
        val ckpt = checkpointLiteral(checkpointName)
        return """
        {
          "4": {
            "class_type": "CheckpointLoaderSimple",
            "inputs": {
              "ckpt_name": $ckpt
            },
            "_meta": { "title": "加载大模型" }
          },
          "10": {
            "class_type": "LoadImage",
            "inputs": {
              "image": ""
            },
            "_meta": { "title": "待放大图片" }
          },
          "11": {
            "class_type": "ImageScaleBy",
            "inputs": {
              "image": ["10", 0],
              "upscale_method": "lanczos",
              "scale_by": 1.5
            },
            "_meta": { "title": "高清放大" }
          },
          "12": {
            "class_type": "VAEEncode",
            "inputs": {
              "pixels": ["11", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "图像编码" }
          },
          "6": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "masterpiece, best quality, sharp focus, intricate details",
              "clip": ["4", 1]
            },
            "_meta": { "title": "正向提示词" }
          },
          "7": {
            "class_type": "CLIPTextEncode",
            "inputs": {
              "text": "lowres, blurry, artifacts, jpeg artifacts, worst quality",
              "clip": ["4", 1]
            },
            "_meta": { "title": "负向提示词" }
          },
          "3": {
            "class_type": "KSampler",
            "inputs": {
              "model": ["4", 0],
              "positive": ["6", 0],
              "negative": ["7", 0],
              "latent_image": ["12", 0],
              "seed": 123456789,
              "steps": 20,
              "cfg": 6.5,
              "sampler_name": "euler_ancestral",
              "scheduler": "normal",
              "denoise": 0.35
            },
            "_meta": { "title": "重绘细化" }
          },
          "8": {
            "class_type": "VAEDecode",
            "inputs": {
              "samples": ["3", 0],
              "vae": ["4", 2]
            },
            "_meta": { "title": "VAE 解码" }
          },
          "9": {
            "class_type": "SaveImage",
            "inputs": {
              "images": ["8", 0],
              "filename_prefix": "NekoPaint_Upscale"
            },
            "_meta": { "title": "保存图像" }
          }
        }
        """.trimIndent()
    }
}
