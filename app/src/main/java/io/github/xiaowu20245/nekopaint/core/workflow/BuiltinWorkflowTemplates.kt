package io.github.xiaowu20245.nekopaint.core.workflow

import kotlinx.serialization.json.JsonPrimitive

internal fun buildOutpaintApiJson(checkpointName: String): String {
    val ckpt = JsonPrimitive(checkpointName).toString()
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
        "_meta": { "title": "待扩图原图" }
      },
      "11": {
        "class_type": "ImagePadForOutpaint",
        "inputs": {
          "image": ["10", 0],
          "left": 256,
          "top": 0,
          "right": 256,
          "bottom": 0,
          "feathering": 40
        },
        "_meta": { "title": "四周扩图边距" }
      },
      "12": {
        "class_type": "VAEEncodeForInpaint",
        "inputs": {
          "pixels": ["11", 0],
          "vae": ["4", 2],
          "mask": ["11", 1],
          "grow_mask_by": 6
        },
        "_meta": { "title": "扩图编码" }
      },
      "6": {
        "class_type": "CLIPTextEncode",
        "inputs": {
          "text": "masterpiece, best quality, seamless extended scenery, consistent lighting",
          "clip": ["4", 1]
        },
        "_meta": { "title": "正向提示词" }
      },
      "7": {
        "class_type": "CLIPTextEncode",
        "inputs": {
          "text": "lowres, bad anatomy, seam, border, frame, worst quality, blurry",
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
          "filename_prefix": "NekoPaint_Outpaint"
        },
        "_meta": { "title": "保存图像" }
      }
    }
    """.trimIndent()
}

internal fun buildAreaCompositionApiJson(checkpointName: String): String {
    val ckpt = JsonPrimitive(checkpointName).toString()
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
          "width": 1152,
          "height": 896,
          "batch_size": 1
        },
        "_meta": { "title": "空潜空间画布" }
      },
      "6": {
        "class_type": "CLIPTextEncode",
        "inputs": {
          "text": "masterpiece, best quality, 2girls, anime illustration, soft lighting, detailed background",
          "clip": ["4", 1]
        },
        "_meta": { "title": "全局正面提示词" }
      },
      "7": {
        "class_type": "CLIPTextEncode",
        "inputs": {
          "text": "lowres, bad anatomy, bad hands, worst quality, low quality, blurry",
          "clip": ["4", 1]
        },
        "_meta": { "title": "负向提示词" }
      },
      "10": {
        "class_type": "CLIPTextEncode",
        "inputs": {
          "text": "1girl, red hair, blue dress, smiling, standing on the left",
          "clip": ["4", 1]
        },
        "_meta": { "title": "区域 A 提示词（左 / 上）" }
      },
      "11": {
        "class_type": "CLIPTextEncode",
        "inputs": {
          "text": "1girl, white hair, black jacket, waving, standing on the right",
          "clip": ["4", 1]
        },
        "_meta": { "title": "区域 B 提示词（右 / 下）" }
      },
      "12": {
        "class_type": "ConditioningSetArea",
        "inputs": {
          "conditioning": ["10", 0],
          "width": 640,
          "height": 896,
          "x": 0,
          "y": 0,
          "strength": 1.0
        },
        "_meta": { "title": "区域 A 范围" }
      },
      "13": {
        "class_type": "ConditioningSetArea",
        "inputs": {
          "conditioning": ["11", 0],
          "width": 640,
          "height": 896,
          "x": 512,
          "y": 0,
          "strength": 1.0
        },
        "_meta": { "title": "区域 B 范围" }
      },
      "14": {
        "class_type": "ConditioningCombine",
        "inputs": {
          "conditioning_1": ["12", 0],
          "conditioning_2": ["13", 0]
        },
        "_meta": { "title": "合并区域 A/B" }
      },
      "15": {
        "class_type": "ConditioningCombine",
        "inputs": {
          "conditioning_1": ["6", 0],
          "conditioning_2": ["14", 0]
        },
        "_meta": { "title": "合并全局与区域" }
      },
      "3": {
        "class_type": "KSampler",
        "inputs": {
          "model": ["4", 0],
          "positive": ["15", 0],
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
          "filename_prefix": "NekoPaint_Area"
        },
        "_meta": { "title": "保存图像" }
      }
    }
    """.trimIndent()
}
