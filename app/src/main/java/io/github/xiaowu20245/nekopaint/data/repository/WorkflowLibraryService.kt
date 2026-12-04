package io.github.xiaowu20245.nekopaint.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.model.ServerConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.ServerBinding
import io.github.xiaowu20245.nekopaint.core.model.workflow.UploadedImageRef
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.network.ComfyApiFactory
import io.github.xiaowu20245.nekopaint.core.network.ComfyImageUrlBuilder
import io.github.xiaowu20245.nekopaint.core.network.ContentUriRequestBody
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowArchitecture
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowArchitectureSupport
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowModelMatcher
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowSpec
import io.github.xiaowu20245.nekopaint.core.workflow.NodeCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.ParameterDetector
import io.github.xiaowu20245.nekopaint.core.workflow.PngWorkflowExtractResult
import io.github.xiaowu20245.nekopaint.core.workflow.PngWorkflowExtractor
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowCompatibilityAnalyzer
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowNodeSummaryPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParseResult
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * 工作流导入/图片上传/兼容性分析。
 *
 * 从 WorkflowRepository 抽出，保持原有行为；服务器切换守卫和目录缓存由宿主注入。
 */
internal class WorkflowLibraryService(
    private val appContext: android.content.Context?,
    private val templateStore: WorkflowTemplateStore,
    private val configProvider: suspend () -> io.github.xiaowu20245.nekopaint.core.model.ServerConfig?,
    private val apiFactory: ComfyApiFactory,
    private val catalogProvider: suspend (Boolean) -> NodeCatalog?,
    private val bindingMatches: suspend (ServerBinding) -> Boolean,
    private val imageHttpClient: OkHttpClient? = null,
) {

    suspend fun uploadImage(uri: Uri): Result<UploadedImageRef> = withContext(Dispatchers.IO) {
        val (displayName, size) = queryFileMeta(uri)
        if (size != null && size > WorkflowRepository.MAX_UPLOAD_BYTES) {
            return@withContext Result.failure(
                IllegalStateException("图片超过 ${WorkflowRepository.MAX_UPLOAD_BYTES / 1024 / 1024} MB"),
            )
        }
        val resolver = appContext?.contentResolver
            ?: return@withContext Result.failure(IllegalStateException("当前环境不支持图片上传"))
        val mediaType = resolver.getType(uri)?.toMediaTypeOrNull()
        val part = MultipartBody.Part.createFormData(
            "image",
            buildUploadName(displayName),
            ContentUriRequestBody(resolver, uri, mediaType, size),
        )
        uploadPart(part)
    }

    /**
     * 拉取历史记录中的图片并重新上传到 ComfyUI `input/` 目录，返回可直接写入 LoadImage.image 的引用。
     */
    suspend fun uploadImageFromUrl(
        url: String,
        displayName: String?,
    ): Result<UploadedImageRef> = withContext(Dispatchers.IO) {
        val (bytes, mediaType) = downloadImageBytes(url, displayName)
            .getOrElse { return@withContext Result.failure(it) }
        val part = MultipartBody.Part.createFormData(
            "image",
            buildUploadName(displayName),
            bytes.toRequestBody(mediaType),
        )
        uploadPart(part)
    }

    /** 下载已有图片并按长边预算采样解码，供草图画板作为底图二次编辑。 */
    suspend fun downloadImageBitmap(
        url: String,
        maxSide: Int = 1536,
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        val (bytes, _) = downloadImageBytes(url, displayName = "base.png")
            .getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (longest / sampleSize > maxSide * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: error("无法解码底图")
        }
    }

    private fun downloadImageBytes(
        url: String,
        displayName: String?,
    ): Result<Pair<ByteArray, MediaType?>> {
        val parsedUrl = runCatching { url.toHttpUrl() }.getOrNull()
            ?: return Result.failure(IllegalStateException("图片地址无效"))
        val client = imageHttpClient ?: OkHttpClient()
        val request = Request.Builder().url(parsedUrl).build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("读取图片失败 (HTTP ${response.code})")
                }
                val body = response.body
                val bytes = body.byteStream().use { stream ->
                    readLimitedBytes(stream, WorkflowRepository.MAX_UPLOAD_BYTES)
                }
                if (bytes.isEmpty()) {
                    error("图片内容为空")
                }
                val mediaType = body.contentType()
                    ?: ImageSaveNaming.mimeFor(displayName.orEmpty()).toMediaTypeOrNull()
                    ?: "image/png".toMediaTypeOrNull()
                bytes to mediaType
            }
        }
    }

    private fun readLimitedBytes(input: InputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("图片超过 ${maxBytes / 1024 / 1024} MB")
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    /**
     * 把画布导出的蒙版 PNG 上传到服务器，供 LoadImageMask.image 使用。
     */
    suspend fun uploadMask(bitmap: Bitmap): Result<UploadedImageRef> =
        uploadBitmap(bitmap = bitmap, defaultFileName = "mask.png", label = "蒙版")

    /**
     * 把画布导出的彩色草图/色块 PNG 上传到服务器，供 LoadImage.image 使用。
     */
    suspend fun uploadSketch(bitmap: Bitmap): Result<UploadedImageRef> =
        uploadBitmap(bitmap = bitmap, defaultFileName = "sketch.png", label = "草图")

    private suspend fun uploadBitmap(
        bitmap: Bitmap,
        defaultFileName: String,
        label: String,
    ): Result<UploadedImageRef> = withContext(Dispatchers.IO) {
        val bytes = ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        if (bytes.size > WorkflowRepository.MAX_UPLOAD_BYTES) {
            return@withContext Result.failure(
                IllegalStateException("${label}超过 ${WorkflowRepository.MAX_UPLOAD_BYTES / 1024 / 1024} MB"),
            )
        }
        val part = MultipartBody.Part.createFormData(
            "image",
            buildUploadName(defaultFileName),
            bytes.toRequestBody("image/png".toMediaTypeOrNull()),
        )
        uploadPart(part)
    }

    /**
     * 按当前已连接服务器的模型目录自动匹配主模型后，生成并保存预置工作流模板。
     */
    suspend fun importBuiltinWorkflow(
        spec: BuiltinWorkflowSpec,
        displayName: String,
        architecture: BuiltinWorkflowArchitecture = BuiltinWorkflowArchitecture.CHECKPOINT,
    ): WorkflowImportResult = withContext(Dispatchers.IO) {
        try {
            val catalog = catalogProvider(false)
            val raw = when (architecture) {
                BuiltinWorkflowArchitecture.CHECKPOINT -> {
                    val ckptOptions = catalog
                        ?.inputSchema("CheckpointLoaderSimple", "ckpt_name")
                        ?.constraints
                        ?.options
                        .orEmpty()
                    val preferredCheckpoint = BuiltinWorkflowModelMatcher
                        .pickPreferredCheckpoint(ckptOptions)
                        .orEmpty()
                    spec.buildApiJson(preferredCheckpoint)
                }

                BuiltinWorkflowArchitecture.SPLIT_DIFFUSION -> {
                    val models = BuiltinWorkflowModelMatcher.resolveSplitDiffusionModels(catalog)
                    BuiltinWorkflowArchitectureSupport.convertCheckpointJsonToSplitDiffusion(
                        rawJson = spec.buildApiJson(""),
                        models = models,
                    )
                }
            }
            when (val parsed = WorkflowParser.parse(raw)) {
                WorkflowParseResult.UiFormat -> WorkflowImportResult.UiFormat
                is WorkflowParseResult.Invalid -> WorkflowImportResult.Error(
                    NekoMessage(
                        NekoMessageKey.BUILTIN_WORKFLOW_ADD_FAILED,
                        listOf(parsed.reason),
                    ),
                )

                is WorkflowParseResult.Success -> {
                    val detection = ParameterDetector.detect(parsed.graph, catalog)
                    val candidates = BuiltinWorkflowModelMatcher.applyPresetCandidateSelection(
                        candidates = detection.candidates,
                        spec = spec,
                        architecture = architecture,
                    )
                    val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                        graph = parsed.graph,
                        catalog = catalog,
                        missingNodeTypes = detection.missingNodeTypes,
                    )
                    val template = WorkflowTemplate(
                        id = UUID.randomUUID().toString(),
                        name = displayName.ifBlank { spec.id },
                        sourceFileName = BuiltinWorkflowArchitectureSupport.sourceFileNameFor(spec, architecture),
                        sourceHash = raw.sha256(),
                        importedAt = System.currentTimeMillis(),
                        nodeCount = parsed.graph.nodes.size,
                        reachableNodeCount = parsed.graph.reachableNodeIds.size,
                        outputNodeIds = parsed.graph.outputNodeIds.sorted(),
                        nodeSummaries = WorkflowNodeSummaryPolicy.from(
                            parsed.graph,
                            detection.missingNodeTypes,
                        ),
                        missingNodeTypes = detection.missingNodeTypes,
                        catalogChecked = detection.catalogChecked,
                        candidates = candidates,
                        compatibility = compatibility,
                    )
                    when (val saved = templateStore.importTemplate(
                        template = template,
                        rawJson = raw,
                        policy = DuplicateImportPolicy.COPY,
                    )) {
                        is TemplateImportStoreResult.Saved ->
                            WorkflowImportResult.Success(saved.template)

                        is TemplateImportStoreResult.Duplicate ->
                            WorkflowImportResult.Duplicate(
                                existingId = saved.existing.id,
                                existingName = saved.existing.name,
                                incomingHash = template.sourceHash,
                            )
                    }
                }
            }
        } catch (throwable: Throwable) {
            WorkflowImportResult.Error(
                NekoMessage(
                    NekoMessageKey.BUILTIN_WORKFLOW_ADD_FAILED,
                    listOf(throwable.message ?: throwable.javaClass.simpleName),
                ),
            )
        }
    }

    private suspend fun uploadPart(part: MultipartBody.Part): Result<UploadedImageRef> {
        val config = runCatching { configProvider() }.getOrNull()
            ?: return Result.failure(IllegalStateException("请先配置服务器"))
        return runCatching {
            val response = apiFactory.create(config).uploadImage(
                image = part,
                type = "input".toRequestBody(WorkflowRepository.TEXT_PLAIN),
                overwrite = "false".toRequestBody(WorkflowRepository.TEXT_PLAIN),
            )
            if (response.name.isBlank()) {
                error("服务器没有返回文件名")
            }
            UploadedImageRef(
                reference = if (response.subfolder.isBlank()) {
                    response.name
                } else {
                    "${response.subfolder}/${response.name}"
                },
                fileName = response.name,
                subfolder = response.subfolder,
                url = ComfyImageUrlBuilder.build(
                    baseUrl = config.baseUrl,
                    filename = response.name,
                    subfolder = response.subfolder,
                    type = response.type.ifBlank { "input" },
                ),
            )
        }
    }

    private fun buildUploadName(displayName: String?): String =
        buildUploadFileName(displayName)

    suspend fun import(
        uri: Uri,
        duplicatePolicy: DuplicateImportPolicy? = null,
    ): WorkflowImportResult = withContext(Dispatchers.IO) {
        try {
            val (displayName, size) = queryFileMeta(uri)
            val resolver = appContext?.contentResolver
                ?: return@withContext WorkflowImportResult.Error(
                    NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_ENV_UNSUPPORTED),
                )
            val mimeType = resolver.getType(uri)
            val isPngHint = displayName?.endsWith(".png", ignoreCase = true) == true ||
                mimeType?.equals("image/png", ignoreCase = true) == true
            val maxReadBytes = if (isPngHint) {
                MAX_PNG_IMPORT_BYTES
            } else {
                WorkflowRepository.MAX_FILE_BYTES.toLong()
            }
            if (size != null && size > maxReadBytes) {
                return@withContext WorkflowImportResult.Error(
                    NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_FILE_TOO_LARGE),
                )
            }
            val bytes = resolver.openInputStream(uri)?.use {
                readLimitedBytes(it, maxReadBytes)
            } ?: return@withContext WorkflowImportResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_READ_FAILED),
            )
            val raw = when (val extracted = PngWorkflowExtractor.extract(bytes)) {
                PngWorkflowExtractResult.NotPng -> {
                    if (bytes.size > WorkflowRepository.MAX_FILE_BYTES) {
                        return@withContext WorkflowImportResult.Error(
                            NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_FILE_TOO_LARGE),
                        )
                    }
                    bytes.toString(Charsets.UTF_8)
                }

                is PngWorkflowExtractResult.ApiPromptFound -> extracted.promptJson
                PngWorkflowExtractResult.UiWorkflowOnly -> return@withContext WorkflowImportResult.UiFormat
                PngWorkflowExtractResult.NoWorkflowMetadata -> {
                    return@withContext WorkflowImportResult.Error(
                        NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_PNG_NO_METADATA),
                    )
                }
            }

            when (val parsed = WorkflowParser.parse(raw)) {
                WorkflowParseResult.UiFormat -> WorkflowImportResult.UiFormat
                is WorkflowParseResult.Invalid -> WorkflowImportResult.Error(
                    NekoMessage(
                        NekoMessageKey.WORKFLOW_IMPORT_FAILED,
                        listOf(parsed.reason),
                    ),
                )
                is WorkflowParseResult.Success -> {
                    val catalog = catalogProvider(false)
                    val detection = ParameterDetector.detect(parsed.graph, catalog)
                    val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                        graph = parsed.graph,
                        catalog = catalog,
                        missingNodeTypes = detection.missingNodeTypes,
                    )
                    val template = WorkflowTemplate(
                        id = UUID.randomUUID().toString(),
                        name = (displayName ?: "workflow.json").toTemplateName(),
                        sourceFileName = displayName ?: "workflow.json",
                        sourceHash = raw.sha256(),
                        importedAt = System.currentTimeMillis(),
                        nodeCount = parsed.graph.nodes.size,
                        reachableNodeCount = parsed.graph.reachableNodeIds.size,
                        outputNodeIds = parsed.graph.outputNodeIds.sorted(),
                        nodeSummaries = WorkflowNodeSummaryPolicy.from(
                            parsed.graph,
                            detection.missingNodeTypes,
                        ),
                        missingNodeTypes = detection.missingNodeTypes,
                        catalogChecked = detection.catalogChecked,
                        candidates = detection.candidates,
                        compatibility = compatibility,
                    )
                    when (val import = templateStore.importTemplate(
                        template = template,
                        rawJson = raw,
                        policy = duplicatePolicy,
                    )) {
                        is TemplateImportStoreResult.Duplicate -> WorkflowImportResult.Duplicate(
                            existingId = import.existing.id,
                            existingName = import.existing.name,
                            incomingHash = template.sourceHash,
                        )

                        is TemplateImportStoreResult.Saved -> WorkflowImportResult.Success(
                            import.template,
                        )
                    }
                }
            }
        } catch (throwable: Throwable) {
            WorkflowImportResult.Error(
                NekoMessage(
                    NekoMessageKey.WORKFLOW_IMPORT_FAILED,
                    listOf(throwable.message ?: throwable.javaClass.simpleName),
                ),
            )
        }
    }


    /**
     * 对旧模板或未连接服务器时导入的模板补做兼容性分析。
     */
    suspend fun analyzeCompatibility(
        template: WorkflowTemplate,
        binding: ServerBinding? = null,
    ): WorkflowTemplate? =
        withContext(Dispatchers.IO) {
            if (binding != null && !bindingMatches(binding)) return@withContext null
            val raw = templateStore.readApiJson(template.id) ?: return@withContext null
            val parsed = WorkflowParser.parse(raw) as? WorkflowParseResult.Success
                ?: return@withContext null
            val catalog = catalogProvider(false)
            val detection = ParameterDetector.detect(parsed.graph, catalog)
            val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                graph = parsed.graph,
                catalog = catalog,
                missingNodeTypes = detection.missingNodeTypes,
            )
            if (binding != null && !bindingMatches(binding)) return@withContext null
            // 不在这里回写整个模板，避免覆盖用户刚修改的参数值；
            // 新导入的模板已在 import() 时保存兼容性。
            template.copy(
                missingNodeTypes = detection.missingNodeTypes,
                catalogChecked = detection.catalogChecked,
                compatibility = compatibility,
            )
        }

    /**
     * 只回写兼容性字段，不改动参数值或预设。
     */
    suspend fun saveCompatibility(
        templateId: String,
        analyzed: WorkflowTemplate,
        binding: ServerBinding? = null,
    ): WorkflowTemplate? {
        val guard: (suspend () -> Boolean)? = binding?.let { expected ->
            { bindingMatches(expected) }
        }
        return templateStore.saveCompatibility(templateId, analyzed, guard)
    }

    /**
     * 节点安装/重启后重新拉取 object_info 并保存缺失节点结果。
     *
     * 服务器尚未恢复或工作流文件不可读时返回 null，避免把“无法检查”误存成“没有缺失”。
     */
    suspend fun reanalyzeAndSave(
        templateId: String,
        binding: ServerBinding? = null,
    ): WorkflowTemplate? {
        if (binding != null && !bindingMatches(binding)) return null
        val template = templateStore.getTemplate(templateId) ?: return null
        if (template.repairRequired) return template
        // 节点安装/重启后的“重新检查”必须绕过 5 分钟缓存。
        val catalog = catalogProvider(true) ?: return null
        if (binding != null && !bindingMatches(binding)) return null
        val guard: (suspend () -> Boolean)? = binding?.let { expected ->
            { bindingMatches(expected) }
        }
        return templateStore.reanalyzeAndSave(templateId, catalog, guard)
    }


    private fun queryFileMeta(uri: Uri): Pair<String?, Long?> {
        var name: String? = null
        var size: Long? = null
        appContext?.contentResolver?.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) name = cursor.getString(nameIndex)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
            }
        }
        return name to size
    }

    private fun String.toTemplateName(): String {
        val base = substringAfterLast('/').substringAfterLast('\\')
        return base
            .removeSuffix(".json")
            .removeSuffix(".JSON")
            .removeSuffix(".api")
            .removeSuffix(".png")
            .removeSuffix(".PNG")
            .ifBlank { "未命名工作流" }
    }

    private fun String.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_PNG_IMPORT_BYTES = 25L * 1024L * 1024L
    }
}

/**
 * 生成不会覆盖服务器已有文件的名称，同时保留扩展名便于 ComfyUI 识别。
 */
internal fun buildUploadFileName(
    displayName: String?,
    timestamp: Long = System.currentTimeMillis(),
): String {
    val raw = displayName.orEmpty()
        .substringAfterLast('/')
        .substringAfterLast('\\')
    if (raw.isBlank()) {
        return "nekopaint_${timestamp}_image.png"
    }
    val sanitized = raw
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .ifBlank { "image.png" }
    val extension = sanitized
        .substringAfterLast('.', "")
        .takeIf { it.isNotBlank() && it.length <= 8 }
        ?.let { ".$it" }
        .orEmpty()
    val base = sanitized
        .removeSuffix(extension)
        .take(48)
        .ifBlank { "image" }
    return "nekopaint_${timestamp}_$base$extension"
}

internal fun buildCopyTemplateName(
    baseName: String,
    existingNames: Set<String>,
): String {
    var candidate = "$baseName 副本"
    var index = 2
    while (candidate in existingNames) {
        candidate = "$baseName 副本 $index"
        index++
    }
    return candidate
}
