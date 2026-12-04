package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCapability
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCompatibility
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowGraph
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowInputSlot
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowIssue
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowIssueSeverity
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowSlotKind
import io.github.xiaowu20245.nekopaint.core.workflow.lora.DynamicLoraInjector
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 只读的兼容性检查：判断工作流需要什么外部输入、缺什么必需连接、是否依赖 UI 状态。
 *
 * 不修改节点图；所有结论都基于原始 API JSON。
 */
object WorkflowCompatibilityAnalyzer {

    const val CURRENT_VERSION = 8

    private val videoOutputTypes = setOf(
        "SaveVideo",
        "VHS_VideoCombine",
        "SaveAnimatedWEBP",
        "SaveAnimatedPNG",
        "SaveWEBM",
    )

    private val audioOutputTypes = setOf(
        "SaveAudio",
        "PreviewAudio",
        "SaveAudioMP3",
        "SaveAudioOpus",
        "SaveAudioFLAC",
    )

    private val threeDOutputTypes = setOf(
        "SaveGLB",
        "Preview3D",
        "SaveMesh",
        "Hy3DExportMesh",
    )

    private val imageOutputTypes = setOf(
        "SaveImage",
        "PreviewImage",
    )

    private val textOnlyOutputTypes = setOf(
        "ShowText",
        "ShowText|pysssss",
        "SaveText",
        "PreviewAny",
        "easy showAnything",
    )

    private val detailerClassNames = setOf(
        "DetailerForEach",
        "DetailerForEachDebug",
        "FaceDetailer",
        "SAM3_Detect",
        "MaskToSEGS",
        "INPAINT_ExpandMask",
    )

    private val upscaleClassNames = setOf(
        "ImageUpscaleWithModel",
        "UltimateSDUpscale",
        "UpscaleModelLoader",
        "ESRGAN",
        "SwinIR",
    )

    private val uiOnlyNodes = setOf(
        "GroupIgnoreManager",
        "Image Comparer (rgthree)",
        "PreviewBridge",
    )

    private val textConsumingInputs = setOf(
        "text",
        "positive",
        "negative",
        "opt_text",
        "temp_str",
        "wildcard",
    )

    fun analyze(
        graph: WorkflowGraph,
        catalog: NodeCatalog?,
        missingNodeTypes: List<String> = emptyList(),
    ): WorkflowCompatibility {
        val reachable = graph.reachableNodeIds
        val consumers = buildConsumers(graph)

        val imageSlots = mutableListOf<WorkflowInputSlot>()
        val maskSlots = mutableListOf<WorkflowInputSlot>()
        val issues = mutableListOf<WorkflowIssue>()

        for (node in graph.nodes.values) {
            val isLoadImage = isImageLoader(node.classType)
            val isLoadMask = isMaskLoader(node.classType)
            if (node.id !in reachable) {
                if (isLoadImage || isLoadMask) {
                    issues += WorkflowIssue(
                        severity = WorkflowIssueSeverity.WARNING,
                        nodeId = node.id,
                        message = "节点 ${node.id}（${node.classType}）没有接入输出链路",
                    )
                }
                continue
            }

            if (isLoadMask) {
                val current = (node.inputs["image"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                maskSlots += WorkflowInputSlot(
                    nodeId = node.id,
                    inputName = "image",
                    title = node.title,
                    kind = WorkflowSlotKind.MASK,
                    currentValue = current,
                )
                if (consumers[node.id].isNullOrEmpty()) {
                    issues += WorkflowIssue(
                        severity = WorkflowIssueSeverity.WARNING,
                        nodeId = node.id,
                        message = "LoadImageMask 节点 ${node.id} 没有下游消费者",
                    )
                }
            } else if (isLoadImage) {
                val usedSlots = consumers[node.id].orEmpty().map { it.slot }.toSet()
                val current = (node.inputs["image"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val usesImage = 0 in usedSlots
                val usesMask = 1 in usedSlots
                if (usesImage) {
                    imageSlots += WorkflowInputSlot(
                        nodeId = node.id,
                        inputName = "image",
                        title = node.title,
                        kind = WorkflowSlotKind.IMAGE,
                        currentValue = current,
                    )
                }
                if (usesMask) {
                    maskSlots += WorkflowInputSlot(
                        nodeId = node.id,
                        inputName = "image",
                        title = node.title,
                        kind = WorkflowSlotKind.MASK,
                        currentValue = current,
                    )
                }
                if (!usesImage && !usesMask) {
                    issues += WorkflowIssue(
                        severity = WorkflowIssueSeverity.WARNING,
                        nodeId = node.id,
                        message = "LoadImage 节点 ${node.id} 没有下游消费者",
                    )
                }
            }

            if (node.classType == "DanbooruGalleryNode") {
                val promptBridges = consumers[node.id].orEmpty().filter { it.slot == 1 }
                val textTargets = promptBridges.flatMap { bridge ->
                    consumers[bridge.nodeId].orEmpty()
                        .filter { it.inputName in textConsumingInputs }
                        .map { bridge to it }
                }
                if (textTargets.isNotEmpty()) {
                    val path = textTargets.joinToString {
                        "节点 ${it.first.nodeId} → 节点 ${it.second.nodeId}.${it.second.inputName}"
                    }
                    issues += WorkflowIssue(
                        severity = WorkflowIssueSeverity.ERROR,
                        nodeId = node.id,
                        message = "D站画廊包含外部提示词，并接入生成链路：$path",
                    )
                } else {
                    issues += WorkflowIssue(
                        severity = WorkflowIssueSeverity.WARNING,
                        nodeId = node.id,
                        message = "D站画廊包含外部提示词/图片数据，可能依赖外部网络",
                    )
                }
            }

            if (node.classType in uiOnlyNodes) {
                issues += WorkflowIssue(
                    severity = WorkflowIssueSeverity.INFO,
                    nodeId = node.id,
                    message = "节点 ${node.id}（${node.classType}）可能依赖 ComfyUI 页面状态",
                )
            }

            for ((inputName, inputValue) in node.inputs) {
                val text = (inputValue as? JsonPrimitive)?.contentOrNull.orEmpty()
                if (text.startsWith("$") &&
                    inputName in setOf("image", "images", "mask", "model", "clip")
                ) {
                    issues += WorkflowIssue(
                        severity = WorkflowIssueSeverity.ERROR,
                        nodeId = node.id,
                        message = "节点 ${node.id} 的 $inputName 使用了 UI 占位值 `$text`",
                    )
                }
                if (inputName == "rgthree_comparer") {
                    issues += WorkflowIssue(
                        severity = WorkflowIssueSeverity.INFO,
                        nodeId = node.id,
                        message = "节点 ${node.id} 包含 UI 比较器配置，API 中可能只是占位",
                    )
                }
            }

            if (catalog != null) {
                val required = catalog.requiredInputNames(node.classType)
                for (inputName in required) {
                    if (inputName !in node.inputs) {
                        issues += WorkflowIssue(
                            severity = WorkflowIssueSeverity.ERROR,
                            nodeId = node.id,
                            message = "节点 ${node.id}（${node.classType}）缺少必需输入 `$inputName`",
                        )
                    }
                }
            }
        }

        missingNodeTypes.forEach { type ->
            issues += WorkflowIssue(
                severity = WorkflowIssueSeverity.ERROR,
                message = "服务器缺少节点类型 `$type`",
            )
        }

        if (catalog == null) {
            issues += WorkflowIssue(
                severity = WorkflowIssueSeverity.WARNING,
                message = "未连接服务器，未检查必需输入和节点类型",
            )
        }

        val reachableNodes = graph.nodes.values.filter { it.id in reachable }
        val hasAutoDetail = reachableNodes.any { isDetailer(it.classType) }
        val hasLatent = reachableNodes.any { isLatentGenerator(it.classType) }
        val hasVideo = reachableNodes.any { isVideoNode(it.classType, catalog) }
        val hasAudio = reachableNodes.any { isAudioNode(it.classType, catalog) }
        val hasThreeD = reachableNodes.any { isThreeDNode(it.classType, catalog) }
        val hasAudioOutput = reachableNodes.any { it.classType in audioOutputTypes }
        val hasImageOutput = reachableNodes.any { it.classType in imageOutputTypes }
        val hasTextOnlyOutput = !hasImageOutput && !hasVideo && !hasAudio && !hasThreeD && !hasLatent &&
            reachableNodes.any { it.classType in textOnlyOutputTypes }
        val hasMaskInput = reachableNodes.any { node ->
            node.inputs.any { (name, value) ->
                name.contains("mask", ignoreCase = true) &&
                    value.asNodeLink(graph.nodes.keys) != null
            }
        }
        val hasControlNet = reachableNodes.any {
            it.classType.contains("controlnet", ignoreCase = true)
        }
        val hasUpscale = reachableNodes.any {
            it.classType in upscaleClassNames ||
                it.classType.contains("upscale", ignoreCase = true) ||
                it.classType.contains("esrgan", ignoreCase = true) ||
                it.classType.contains("swinir", ignoreCase = true)
        }
        val capabilities = buildSet {
            if (hasControlNet) add(WorkflowCapability.CONTROL_NET)
            if (hasUpscale) add(WorkflowCapability.UPSCALE)
            if (hasAutoDetail) add(WorkflowCapability.DETAILER)
            if (hasVideo) add(WorkflowCapability.VIDEO)
            if (hasAudio) add(WorkflowCapability.AUDIO)
            if (hasThreeD) add(WorkflowCapability.THREE_D)
        }
        val mode = when {
            hasVideo -> WorkflowMode.VIDEO
            hasThreeD -> WorkflowMode.THREE_D
            hasAudio && (hasAudioOutput || !hasLatent) -> WorkflowMode.AUDIO
            // 不含 latent 生成器的细节修复工作流，以既有图片为输入，主分类仍是自动重绘。
            hasAutoDetail && !hasLatent -> WorkflowMode.AUTO_DETAIL
            maskSlots.isNotEmpty() || (hasMaskInput && imageSlots.isNotEmpty()) ->
                WorkflowMode.MASK_INPAINT
            imageSlots.isNotEmpty() -> WorkflowMode.IMAGE_TO_IMAGE
            hasLatent -> WorkflowMode.TEXT_TO_IMAGE
            hasAudio -> WorkflowMode.AUDIO
            hasTextOnlyOutput -> WorkflowMode.OTHER
            else -> WorkflowMode.UNKNOWN
        }

        for (node in reachableNodes) {
            if (isUnsupportedMediaLoader(node.classType)) {
                issues += WorkflowIssue(
                    severity = WorkflowIssueSeverity.WARNING,
                    nodeId = node.id,
                    message = "节点 ${node.id}（${node.classType}）需要外部非图片文件输入，移动端暂不支持上传，将沿用模板中已有文件名",
                )
            }
        }
        if (mode.isNonImageMode) {
            val modeIssueMessage = when (mode) {
                WorkflowMode.VIDEO ->
                    "检测到视频生成工作流：可在高级模式调整标量参数并提交，历史页暂不支持内置播放，请在电脑端 ComfyUI 查看结果"
                WorkflowMode.AUDIO ->
                    "检测到音频生成工作流：可在高级模式调整标量参数并提交，历史页暂不支持内置播放，请在电脑端 ComfyUI 查看结果"
                WorkflowMode.THREE_D ->
                    "检测到 3D 生成工作流：可在高级模式调整标量参数并提交，历史页暂不支持 3D 预览，请在电脑端 ComfyUI 查看结果"
                WorkflowMode.OTHER ->
                    "检测到非生图工作流：可在高级模式调整参数并提交，历史页仅展示输出摘要，请在电脑端 ComfyUI 查看完整结果"
                else -> null
            }
            modeIssueMessage?.let { message ->
                issues += WorkflowIssue(
                    severity = WorkflowIssueSeverity.WARNING,
                    message = message,
                )
            }
        }

        return WorkflowCompatibility(
            mode = mode,
            capabilities = capabilities,
            imageSlots = imageSlots,
            maskSlots = maskSlots,
            issues = issues.distinct(),
            catalogChecked = catalog != null,
            analyzerVersion = CURRENT_VERSION,
            dynamicLoraTarget = DynamicLoraInjector.detectTarget(graph, mode),
            dynamicReferenceTarget = DynamicReferenceImageInjector.detectTarget(
                graph = graph,
                mode = mode,
                imageSlots = imageSlots,
                maskSlots = maskSlots,
            ),
        )
    }

    private fun isMaskLoader(classType: String): Boolean =
        classType.contains("LoadImageMask", ignoreCase = true)

    private fun isImageLoader(classType: String): Boolean =
        !isMaskLoader(classType) &&
            (classType.contains("LoadImage", ignoreCase = true) ||
                classType.contains("ImageLoader", ignoreCase = true))

    private fun isDetailer(classType: String): Boolean =
        classType in detailerClassNames ||
            classType.contains("Detailer", ignoreCase = true)

    private fun isLatentGenerator(classType: String): Boolean {
        if (isVideoNode(classType, catalog = null) ||
            isAudioNode(classType, catalog = null) ||
            isThreeDNode(classType, catalog = null)
        ) {
            return false
        }
        val lower = classType.lowercase()
        return lower.contains("empty") && lower.contains("latent")
    }

    private fun isVideoNode(classType: String, catalog: NodeCatalog?): Boolean {
        if (classType in videoOutputTypes) return true
        if (catalog != null && catalogHasAnyType(catalog, classType, videoCatalogTypes)) {
            return true
        }
        val lower = classType.lowercase()
        return videoNodeKeywords.any { it in lower }
    }

    private fun isAudioNode(classType: String, catalog: NodeCatalog?): Boolean {
        if (classType in audioOutputTypes) return true
        if (catalog != null && catalogHasAnyType(catalog, classType, audioCatalogTypes)) {
            return true
        }
        val lower = classType.lowercase()
        return audioNodeKeywords.any { it in lower }
    }

    private fun isThreeDNode(classType: String, catalog: NodeCatalog?): Boolean {
        if (classType in threeDOutputTypes) return true
        if (catalog != null && catalogHasAnyType(catalog, classType, threeDCatalogTypes)) {
            return true
        }
        val lower = classType.lowercase()
        return threeDNodeKeywords.any { it in lower }
    }

    private fun isUnsupportedMediaLoader(classType: String): Boolean {
        val lower = classType.lowercase()
        return unsupportedMediaLoaderKeywords.any { it in lower }
    }

    private fun catalogHasAnyType(
        catalog: NodeCatalog,
        classType: String,
        targets: Set<String>,
    ): Boolean {
        val types = catalog.outputTypes(classType) + catalog.inputTypes(classType)
        return types.any { declared ->
            targets.any { target -> declared == target || declared.contains(target) }
        }
    }

    private val videoCatalogTypes = setOf("VIDEO", "VHS_VIDEO")
    private val audioCatalogTypes = setOf("AUDIO")
    private val threeDCatalogTypes = setOf("MESH", "VOXEL", "3D", "TRIMESH", "POINTCLOUD")

    private val videoNodeKeywords = listOf(
        "loadvideo",
        "videoloader",
        "wanimagetovideo",
        "wanvideo",
        "svd",
        "hunyuanvideo",
        "latentvideo",
        "ltxv",
        "cogvideo",
        "mochi",
        "animatediff",
        "videocombine",
        "savevideo",
    )

    private val audioNodeKeywords = listOf(
        "loadaudio",
        "audioloader",
        "saveaudio",
        "previewaudio",
        "stableaudio",
        "audioldm",
        "acestep",
        "ace_step",
        "audiolatent",
        "emptylatentaudio",
        "latentaudio",
        "latent_audio",
        "vaedecodeaudio",
        "encodeaudio",
        "f5tts",
        "cosyvoice",
        "kokoro",
        "bark",
        "whisper",
    )

    private val threeDNodeKeywords = listOf(
        "saveglb",
        "preview3d",
        "savemesh",
        "exportmesh",
        "load3d",
        "hunyuan3d",
        "hy3d",
        "triposr",
        "tripo3d",
        "instantmesh",
        "zero123",
        "trellis",
    )

    private val unsupportedMediaLoaderKeywords = listOf(
        "loadvideo",
        "videoloader",
        "loadaudio",
        "audioloader",
        "load3d",
    )

    private fun buildConsumers(
        graph: WorkflowGraph,
    ): Map<String, List<Consumer>> {
        val result = mutableMapOf<String, MutableList<Consumer>>()
        val nodeIds = graph.nodes.keys
        for (node in graph.nodes.values) {
            for ((inputName, value) in node.inputs) {
                val link = value.asNodeLink(nodeIds) ?: continue
                result.getOrPut(link.first) { mutableListOf() }
                    .add(Consumer(nodeId = node.id, inputName = inputName, slot = link.second))
            }
        }
        return result
    }

    private data class Consumer(
        val nodeId: String,
        val inputName: String,
        val slot: Int,
    )
}
