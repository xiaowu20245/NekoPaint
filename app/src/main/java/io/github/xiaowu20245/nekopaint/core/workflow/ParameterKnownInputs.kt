package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.DetectionConfidence
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterConstraints
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType

internal val latentSizeNodeTypes = setOf(
    "EmptyLatentImage",
    "EmptySD3LatentImage",
    "EmptyFlux2LatentImage",
    "EmptyHunyuanLatentVideo",
    "EmptyLTXVLatentVideo",
    "WanImageToVideo",
)

internal val promptEncodeInputNames = mapOf(
    "CLIPTextEncode" to "text",
    "TextEncodeQwenImageEdit" to "prompt",
)

internal data class KnownInput(
    val label: String,
    val type: ParameterType,
    val group: ParameterGroup,
    val confidence: DetectionConfidence = DetectionConfidence.HIGH,
    val selected: Boolean = true,
    val constraints: ParameterConstraints? = null,
)

private fun samplingLabel(label: String, stageLabel: String?): String =
    if (!stageLabel.isNullOrBlank()) "$stageLabel $label" else label

internal fun resolveKnownInput(
    classType: String,
    inputName: String,
    stageLabel: String?,
    nodeTitle: String,
): KnownInput? = when (classType) {
    "KSampler" -> when (inputName) {
        "seed" -> KnownInput(
            samplingLabel("种子", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0),
        )
        "steps" -> KnownInput(
            samplingLabel("步数", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 1.0, max = 10000.0, step = 1.0),
        )
        "cfg" -> KnownInput(
            samplingLabel("CFG", stageLabel),
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0, max = 100.0, step = 0.5),
        )
        "sampler_name" -> KnownInput(
            samplingLabel("采样器", stageLabel),
            ParameterType.ENUM,
            ParameterGroup.SAMPLING,
            selected = false,
        )
        "scheduler" -> KnownInput(
            samplingLabel("调度器", stageLabel),
            ParameterType.ENUM,
            ParameterGroup.SAMPLING,
            selected = false,
        )
        "denoise" -> KnownInput(
            samplingLabel("重绘幅度", stageLabel),
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0, max = 1.0, step = 0.05),
        )
        else -> null
    }

    "KSamplerAdvanced" -> when (inputName) {
        "noise_seed" -> KnownInput(
            samplingLabel("种子", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0),
        )
        "steps" -> KnownInput(
            samplingLabel("步数", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 1.0, max = 10000.0, step = 1.0),
        )
        "cfg" -> KnownInput(
            samplingLabel("CFG", stageLabel),
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0, max = 100.0, step = 0.5),
        )
        "sampler_name" -> KnownInput(
            samplingLabel("采样器", stageLabel),
            ParameterType.ENUM,
            ParameterGroup.SAMPLING,
            selected = false,
        )
        "scheduler" -> KnownInput(
            samplingLabel("调度器", stageLabel),
            ParameterType.ENUM,
            ParameterGroup.SAMPLING,
            selected = false,
        )
        "start_at_step" -> KnownInput(
            samplingLabel("起始步", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 10000.0, step = 1.0),
        )
        "end_at_step" -> KnownInput(
            samplingLabel("结束步", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 10000.0, step = 1.0),
        )
        else -> null
    }

    "RandomNoise" -> if (inputName == "noise_seed") {
        KnownInput(
            samplingLabel("种子", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0),
        )
    } else null

    "BasicScheduler" -> when (inputName) {
        "steps" -> KnownInput(
            samplingLabel("步数", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 1.0, max = 10000.0, step = 1.0),
        )
        "denoise" -> KnownInput(
            samplingLabel("重绘幅度", stageLabel),
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0, max = 1.0, step = 0.05),
        )
        "scheduler" -> KnownInput(
            samplingLabel("调度器", stageLabel),
            ParameterType.ENUM,
            ParameterGroup.SAMPLING,
            selected = false,
        )
        else -> null
    }

    "Flux2Scheduler" -> when (inputName) {
        "steps" -> KnownInput(
            samplingLabel("步数", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 1.0, max = 10000.0, step = 1.0),
        )
        // 宽高通常由 EmptyFlux2LatentImage 主导，调度器宽高保持未勾选防止简化模式重复展示
        "width" -> KnownInput(
            "调度器宽度",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 16.0, max = 16384.0, step = 8.0),
        )
        "height" -> KnownInput(
            "调度器高度",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 16.0, max = 16384.0, step = 8.0),
        )
        else -> null
    }

    "LTXVScheduler" -> if (inputName == "steps") {
        KnownInput(
            samplingLabel("步数", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 1.0, max = 10000.0, step = 1.0),
        )
    } else null

    "SamplerCustom" -> when (inputName) {
        "noise_seed" -> KnownInput(
            samplingLabel("种子", stageLabel),
            ParameterType.INT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0),
        )
        "cfg" -> KnownInput(
            samplingLabel("CFG", stageLabel),
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0, max = 100.0, step = 0.5),
        )
        "add_noise" -> KnownInput(
            samplingLabel("添加噪声", stageLabel),
            ParameterType.BOOLEAN,
            ParameterGroup.SAMPLING,
            selected = false,
        )
        else -> null
    }

    "KSamplerSelect" -> if (inputName == "sampler_name") {
        KnownInput(
            samplingLabel("采样器", stageLabel),
            ParameterType.ENUM,
            ParameterGroup.SAMPLING,
            selected = false,
        )
    } else null

    "FluxGuidance" -> if (inputName == "guidance") {
        KnownInput(
            "引导强度",
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0, max = 100.0, step = 0.5),
        )
    } else null

    "CFGGuider" -> if (inputName == "cfg") {
        KnownInput(
            samplingLabel("CFG", stageLabel),
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.0, max = 100.0, step = 0.5),
        )
    } else null

    "EmptyLatentImage", "EmptySD3LatentImage", "EmptyFlux2LatentImage" -> when (inputName) {
        "width" -> KnownInput(
            "宽度",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 16.0, max = 16384.0, step = 8.0),
        )
        "height" -> KnownInput(
            "高度",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 16.0, max = 16384.0, step = 8.0),
        )
        "batch_size" -> KnownInput(
            "批次",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            selected = false,
            constraints = ParameterConstraints(min = 1.0, max = 4096.0, step = 1.0),
        )
        else -> null
    }

    "EmptyHunyuanLatentVideo", "EmptyLTXVLatentVideo", "WanImageToVideo" -> when (inputName) {
        "width" -> KnownInput(
            "宽度",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 16.0, max = 16384.0, step = 8.0),
        )
        "height" -> KnownInput(
            "高度",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 16.0, max = 16384.0, step = 8.0),
        )
        "length" -> KnownInput(
            "帧数",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 1.0, max = 4096.0, step = 1.0),
        )
        "batch_size" -> KnownInput(
            "批次",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            selected = false,
            constraints = ParameterConstraints(min = 1.0, max = 4096.0, step = 1.0),
        )
        else -> null
    }

    "EmptyLatentAudio", "EmptyAceStepLatentAudio" -> when (inputName) {
        "seconds" -> KnownInput(
            "时长（秒）",
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            constraints = ParameterConstraints(min = 0.1, max = 600.0, step = 0.5),
        )
        "batch_size" -> KnownInput(
            "批次",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 1.0, max = 64.0, step = 1.0),
        )
        else -> null
    }

    "TextEncodeAceStepAudio" -> when (inputName) {
        "tags" -> KnownInput("音乐标签", ParameterType.MULTILINE_TEXT, ParameterGroup.PROMPT)
        "lyrics" -> KnownInput("歌词", ParameterType.MULTILINE_TEXT, ParameterGroup.PROMPT)
        "lyrics_strength" -> KnownInput(
            "歌词强度",
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 10.0, step = 0.05),
        )
        else -> null
    }

    "CheckpointLoaderSimple", "ImageOnlyCheckpointLoader" -> if (inputName == "ckpt_name") {
        KnownInput("模型", ParameterType.ENUM, ParameterGroup.MODEL)
    } else null

    "UNETLoader" -> when (inputName) {
        "unet_name" -> KnownInput("UNet 模型", ParameterType.ENUM, ParameterGroup.MODEL)
        "weight_dtype" -> KnownInput("权重精度", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        else -> null
    }

    "CLIPLoader" -> when (inputName) {
        "clip_name" -> KnownInput("CLIP 模型", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        "type" -> KnownInput("CLIP 类型", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        else -> null
    }

    "DualCLIPLoader", "TripleCLIPLoader", "QuadrupleCLIPLoader" -> when (inputName) {
        "clip_name1" -> KnownInput("CLIP 模型 1", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        "clip_name2" -> KnownInput("CLIP 模型 2", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        "clip_name3" -> KnownInput("CLIP 模型 3", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        "clip_name4" -> KnownInput("CLIP 模型 4", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        else -> null
    }

    "VAELoader" -> if (inputName == "vae_name") {
        KnownInput("VAE", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
    } else null

    "LoraLoader", "LoraLoaderModelOnly" -> when (inputName) {
        "lora_name" -> KnownInput("LoRA", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
        "strength_model" -> KnownInput("LoRA 模型强度", ParameterType.FLOAT, ParameterGroup.MODEL, selected = false)
        "strength_clip" -> KnownInput("LoRA CLIP 强度", ParameterType.FLOAT, ParameterGroup.MODEL, selected = false)
        else -> null
    }

    "LoadImage" -> if (inputName == "image") {
        KnownInput("输入图片", ParameterType.IMAGE, ParameterGroup.IMAGE)
    } else null

    "LoadImageMask" -> if (inputName == "image") {
        KnownInput("输入蒙版", ParameterType.IMAGE, ParameterGroup.IMAGE)
    } else null

    "SaveImage" -> if (inputName == "filename_prefix") {
        KnownInput(
            "输出前缀",
            ParameterType.TEXT,
            ParameterGroup.OTHER,
            confidence = DetectionConfidence.MEDIUM,
            selected = false,
        )
    } else null

    "ImageResizeKJv2" -> when (inputName) {
        "width" -> KnownInput(
            "最终宽度",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 2.0),
        )
        "height" -> KnownInput(
            "最终高度",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 2.0),
        )
        "upscale_method" -> KnownInput(
            "缩放算法",
            ParameterType.ENUM,
            ParameterGroup.IMAGE,
            confidence = DetectionConfidence.MEDIUM,
            selected = false,
        )
        else -> null
    }

    "ImageScaleBy" -> when (inputName) {
        "scale_by" -> KnownInput(
            "放大倍数",
            ParameterType.FLOAT,
            ParameterGroup.IMAGE,
            selected = false,
            constraints = ParameterConstraints(min = 0.01, max = 8.0, step = 0.05),
        )
        "upscale_method" -> KnownInput(
            "放大算法",
            ParameterType.ENUM,
            ParameterGroup.IMAGE,
            confidence = DetectionConfidence.MEDIUM,
            selected = false,
        )
        else -> null
    }

    "ControlNetApply", "ControlNetApplyAdvanced", "ControlNetApplySD3" -> if (inputName == "strength") {
        KnownInput(
            "ControlNet 强度",
            ParameterType.FLOAT,
            ParameterGroup.SAMPLING,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 10.0, step = 0.05),
        )
    } else null

    "DiffControlNetLoader" -> if (inputName == "control_net_name") {
        KnownInput("ControlNet 模型", ParameterType.ENUM, ParameterGroup.MODEL, selected = false)
    } else null

    "ImagePadForOutpaint" -> when (inputName) {
        "left" -> KnownInput(
            "左扩边",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 8.0),
        )
        "top" -> KnownInput(
            "上扩边",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 8.0),
        )
        "right" -> KnownInput(
            "右扩边",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 8.0),
        )
        "bottom" -> KnownInput(
            "下扩边",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 8.0),
        )
        "feathering" -> KnownInput(
            "边缘羽化",
            ParameterType.INT,
            ParameterGroup.IMAGE,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 1.0),
        )
        else -> null
    }

    "ConditioningSetArea" -> when (inputName) {
        "width" -> KnownInput(
            "区域宽度",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 64.0, max = 16384.0, step = 8.0),
        )
        "height" -> KnownInput(
            "区域高度",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 64.0, max = 16384.0, step = 8.0),
        )
        "x" -> KnownInput(
            "区域 X",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 8.0),
        )
        "y" -> KnownInput(
            "区域 Y",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 16384.0, step = 8.0),
        )
        "strength" -> KnownInput(
            "区域强度",
            ParameterType.FLOAT,
            ParameterGroup.ADVANCED,
            selected = false,
            constraints = ParameterConstraints(min = 0.0, max = 10.0, step = 0.05),
        )
        else -> null
    }

    "WeiLinPromptUI", "WeiLinPromptUIWithoutLora" -> when (inputName) {
        "positive" -> KnownInput("提示词", ParameterType.MULTILINE_TEXT, ParameterGroup.PROMPT)
        "lora_str" -> KnownInput("LoRA", ParameterType.LORA_STACK, ParameterGroup.MODEL)
        else -> null
    }

    "WeiLinPromptUIOnlyLoraStack" -> if (inputName == "lora_str") {
        KnownInput("LoRA", ParameterType.LORA_STACK, ParameterGroup.MODEL)
    } else null

    "CR Text" -> if (inputName == "text") {
        KnownInput(
            nodeTitle.ifBlank { "文本" },
            ParameterType.MULTILINE_TEXT,
            ParameterGroup.PROMPT,
            selected = false,
        )
    } else null

    "INTConstant" -> if (inputName == "value") {
        KnownInput(
            "整数常量",
            ParameterType.INT,
            ParameterGroup.ADVANCED,
            confidence = DetectionConfidence.LOW,
            selected = false,
        )
    } else null

    "PrimitiveInt" -> if (inputName == "value") {
        KnownInput("整数", ParameterType.INT, ParameterGroup.ADVANCED, confidence = DetectionConfidence.MEDIUM, selected = false)
    } else null

    "PrimitiveFloat" -> if (inputName == "value") {
        KnownInput("小数", ParameterType.FLOAT, ParameterGroup.ADVANCED, confidence = DetectionConfidence.MEDIUM, selected = false)
    } else null

    "PrimitiveString" -> if (inputName == "value") {
        KnownInput("文本", ParameterType.MULTILINE_TEXT, ParameterGroup.ADVANCED, confidence = DetectionConfidence.MEDIUM, selected = false)
    } else null

    "PrimitiveBoolean" -> if (inputName == "value") {
        KnownInput("开关", ParameterType.BOOLEAN, ParameterGroup.ADVANCED, confidence = DetectionConfidence.MEDIUM, selected = false)
    } else null

    // 其他自定义 LoRA 堆：只识别结构，具体格式由 LoRA 适配层决定；
    // 解析失败时仍回退为普通文本，不阻塞导入。
    else -> if (inputName == "lora_str" && classType.contains("lora", ignoreCase = true)) {
        KnownInput("LoRA", ParameterType.LORA_STACK, ParameterGroup.MODEL)
    } else null
}
