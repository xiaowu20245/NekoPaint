package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate

/**
 * 预置工作流的模型自动匹配与默认参数筛选规则。
 */
object BuiltinWorkflowModelMatcher {

    private val auxiliaryPattern = Regex(
        """(^|[^a-z])(sam\d*|sdpose|pose|yolo|bbox|seg|depth|controlnet|vae|clip|upscale)([^a-z]|$)""",
        RegexOption.IGNORE_CASE,
    )

    private val preferredHints = listOf(
        "sdxl",
        "illustrious",
        "ill",
        "pony",
        "noob",
        "xl",
        "anime",
    )

    /**
     * 从服务器 checkpoints 列表中自动挑选适合通用生图的主模型，
     * 尽量跳过误放在 checkpoints 目录下的 SAM/Pose/Depth 等辅助权重。
     */
    private val preferredUnetHints = listOf(
        "anima",
        "qwen",
        "moss",
        "flux",
        "sd3",
        "lumina",
        "chroma",
        "wan",
    )

    private val preferredVaeHints = listOf(
        "qwen_image_vae",
        "qwen",
        "moss",
        "ae",
        "sdxl",
        "vae",
    )

    private val specialNoneValues = setOf("none", "pixel_space")

    fun pickPreferredCheckpoint(options: List<String>): String? {
        val valid = validOptions(options)
        if (valid.isEmpty()) return null

        val nonAuxiliary = valid.filterNot(::isAuxiliaryWeight)
        val pool = nonAuxiliary.ifEmpty { valid }

        val hinted = pool.firstOrNull { option ->
            val lower = option.lowercase()
            preferredHints.any { hint -> lower.contains(hint) }
        }
        return hinted ?: pool.first()
    }

    fun pickPreferredUnet(options: List<String>): String? {
        val valid = validOptions(options)
        if (valid.isEmpty()) return null
        val nonAuxiliary = valid.filterNot(::isAuxiliaryWeight)
        val pool = nonAuxiliary.ifEmpty { valid }
        for (hint in preferredUnetHints) {
            val match = pool
                .filter { it.lowercase().contains(hint) }
                .minByOrNull(::pathDepth)
            if (match != null) return match
        }
        return pool.minByOrNull(::pathDepth) ?: pool.first()
    }

    fun pickPreferredClip(
        options: List<String>,
        preferredUnet: String? = null,
    ): String? {
        val valid = validOptions(options)
        if (valid.isEmpty()) return null
        val unetLower = preferredUnet.orEmpty().lowercase()
        val hints = when {
            "anima" in unetLower -> listOf("qwen_3", "qwen", "t5", "clip")
            "moss" in unetLower -> listOf("moss", "qwen", "clip")
            "qwen" in unetLower -> listOf("qwen", "t5", "clip")
            "flux" in unetLower -> listOf("t5", "clip_l", "mistral", "qwen")
            "sd3" in unetLower -> listOf("t5", "clip_g", "clip_l")
            else -> listOf("qwen", "t5", "umt5", "clip")
        }
        for (hint in hints) {
            val match = valid
                .filter { it.lowercase().contains(hint) }
                .minByOrNull(::pathDepth)
            if (match != null) return match
        }
        return valid.minByOrNull(::pathDepth) ?: valid.first()
    }

    fun pickPreferredClipType(
        options: List<String>,
        preferredUnet: String? = null,
        preferredClip: String? = null,
    ): String {
        val valid = validOptions(options)
        val unetLower = preferredUnet.orEmpty().lowercase()
        val clipLower = preferredClip.orEmpty().lowercase()

        fun firstAvailable(vararg candidates: String): String? =
            candidates.firstOrNull { candidate -> valid.any { it.equals(candidate, ignoreCase = true) } }
                ?.let { candidate -> valid.first { it.equals(candidate, ignoreCase = true) } }

        // Anima 虽然使用 qwen_3 文本编码器，但 ComfyUI 中需走 stable_diffusion 类型。
        if ("anima" in unetLower) {
            return firstAvailable("stable_diffusion") ?: valid.firstOrNull() ?: "stable_diffusion"
        }
        if ("moss" in unetLower || "moss" in clipLower) {
            return firstAvailable("moss_image", "qwen_image", "stable_diffusion")
                ?: valid.firstOrNull()
                ?: "stable_diffusion"
        }
        if ("qwen" in unetLower) {
            return firstAvailable("qwen_image", "stable_diffusion")
                ?: valid.firstOrNull()
                ?: "stable_diffusion"
        }
        if ("flux2" in unetLower) {
            return firstAvailable("flux2", "flux", "stable_diffusion")
                ?: valid.firstOrNull()
                ?: "stable_diffusion"
        }
        if ("sd3" in unetLower) {
            return firstAvailable("sd3", "stable_diffusion")
                ?: valid.firstOrNull()
                ?: "stable_diffusion"
        }
        if ("lumina" in unetLower) {
            return firstAvailable("lumina2", "stable_diffusion")
                ?: valid.firstOrNull()
                ?: "stable_diffusion"
        }
        if ("chroma" in unetLower) {
            return firstAvailable("chroma", "stable_diffusion")
                ?: valid.firstOrNull()
                ?: "stable_diffusion"
        }
        return firstAvailable("stable_diffusion") ?: valid.firstOrNull() ?: "stable_diffusion"
    }

    fun pickPreferredVae(
        options: List<String>,
        preferredUnet: String? = null,
    ): String? {
        val valid = validOptions(options, excludePixelSpace = true)
        if (valid.isEmpty()) return null
        val unetLower = preferredUnet.orEmpty().lowercase()
        val hints = when {
            "anima" in unetLower || "qwen" in unetLower -> listOf("qwen_image_vae", "qwen", "ae", "sdxl", "vae")
            "moss" in unetLower -> listOf("moss", "qwen_image_vae", "qwen", "ae", "vae")
            "flux" in unetLower -> listOf("ae", "flux", "sdxl", "vae")
            else -> preferredVaeHints
        }
        for (hint in hints) {
            val match = valid
                .filter { it.lowercase().contains(hint) }
                .minByOrNull(::pathDepth)
            if (match != null) return match
        }
        return valid.minByOrNull(::pathDepth) ?: valid.first()
    }

    fun resolveSplitDiffusionModels(catalog: NodeCatalog?): SplitDiffusionModelSelection {
        val unetOptions = catalog?.inputSchema("UNETLoader", "unet_name")?.constraints?.options.orEmpty()
        val clipOptions = catalog?.inputSchema("CLIPLoader", "clip_name")?.constraints?.options.orEmpty()
        val clipTypeOptions = catalog?.inputSchema("CLIPLoader", "type")?.constraints?.options.orEmpty()
        val vaeOptions = catalog?.inputSchema("VAELoader", "vae_name")?.constraints?.options.orEmpty()
        return resolveSplitDiffusionModels(
            unetOptions = unetOptions,
            clipOptions = clipOptions,
            clipTypeOptions = clipTypeOptions,
            vaeOptions = vaeOptions,
        )
    }

    fun resolveSplitDiffusionModels(
        unetOptions: List<String>,
        clipOptions: List<String>,
        clipTypeOptions: List<String>,
        vaeOptions: List<String>,
    ): SplitDiffusionModelSelection {
        val unet = pickPreferredUnet(unetOptions).orEmpty()
        val clip = pickPreferredClip(clipOptions, preferredUnet = unet).orEmpty()
        val clipType = pickPreferredClipType(
            options = clipTypeOptions,
            preferredUnet = unet,
            preferredClip = clip,
        )
        val vae = pickPreferredVae(vaeOptions, preferredUnet = unet).orEmpty()
        return SplitDiffusionModelSelection(
            unetName = unet,
            clipName = clip,
            clipType = clipType,
            vaeName = vae,
        )
    }

    fun applyPresetCandidateSelection(
        candidates: List<ParameterCandidate>,
        spec: BuiltinWorkflowSpec,
        architecture: BuiltinWorkflowArchitecture = BuiltinWorkflowArchitecture.CHECKPOINT,
    ): List<ParameterCandidate> {
        val extraSelected = spec.extraSelectedCandidateIds + BuiltinWorkflowArchitectureSupport.extraSelectedFor(architecture)
        if (extraSelected.isEmpty() &&
            spec.deselectedCandidateIds.isEmpty() &&
            spec.labelOverrides.isEmpty()
        ) {
            return candidates
        }
        return candidates.map { candidate ->
            val updatedLabel = spec.labelOverrides[candidate.id] ?: candidate.label
            val updatedSelected = when {
                candidate.id in extraSelected && !candidate.readOnly -> true
                candidate.id in spec.deselectedCandidateIds -> false
                else -> candidate.selected
            }
            if (updatedLabel != candidate.label || updatedSelected != candidate.selected) {
                candidate.copy(label = updatedLabel, selected = updatedSelected)
            } else {
                candidate
            }
        }
    }

    private fun validOptions(
        options: List<String>,
        excludePixelSpace: Boolean = false,
    ): List<String> = options
        .map { it.trim() }
        .filter { option ->
            if (option.isEmpty()) return@filter false
            val lower = option.lowercase()
            if (lower == "none") return@filter false
            if (excludePixelSpace && lower in specialNoneValues) return@filter false
            true
        }

    private fun pathDepth(path: String): Int =
        path.count { it == '/' || it == '\\' }

    private fun isAuxiliaryWeight(option: String): Boolean =
        auxiliaryPattern.containsMatchIn(option)
}
