package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraInputNames

/**
 * 工作流参数 → ComfyUI 模型目录。
 *
 * 只映射已知的加载器；未知自定义节点保持文本输入，不猜测目录。
 */
object ModelInputResolver {

    private val CLIP_MULTI_INPUTS = setOf("clip_name1", "clip_name2", "clip_name3", "clip_name4")

    fun folderFor(classType: String, inputName: String): String? {
        // LoRA 堆/固定槽位：文件字段都指向 loras 目录。
        if (LoraInputNames.isLoraName(inputName)) return "loras"
        if (LoraInputNames.isStackString(inputName) &&
            (classType == "WeiLinPromptUI" ||
                classType == "WeiLinPromptUIOnlyLoraStack" ||
                classType.contains("lora", ignoreCase = true))
        ) {
            return "loras"
        }
        return when (classType) {
            "CheckpointLoaderSimple", "ImageOnlyCheckpointLoader" ->
                if (inputName == "ckpt_name") "checkpoints" else null
            "UNETLoader" -> if (inputName == "unet_name") "diffusion_models" else null
            "CLIPLoader" -> if (inputName == "clip_name") "text_encoders" else null
            "DualCLIPLoader", "TripleCLIPLoader", "QuadrupleCLIPLoader" ->
                if (inputName in CLIP_MULTI_INPUTS) "text_encoders" else null
            "VAELoader" -> if (inputName == "vae_name") "vae" else null
            "LoraLoader", "LoraLoaderModelOnly" -> if (inputName == "lora_name") "loras" else null
            "ControlNetLoader", "DiffControlNetLoader" ->
                if (inputName == "control_net_name") "controlnet" else null
            "UpscaleModelLoader" -> if (inputName == "model_name") "upscale_models" else null
            "StyleModelLoader" -> if (inputName == "style_model_name") "style_models" else null
            "CLIPVisionLoader" -> if (inputName == "clip_name") "clip_vision" else null
            "HypernetworkLoader" -> if (inputName == "hypernetwork_name") "hypernetworks" else null
            "GLIGENLoader" -> if (inputName == "gligen_name") "gligen" else null
            "IPAdapterModelLoader" -> if (inputName == "ipadapter_file") "ipadapter" else null
            else -> null
        }
    }
}
