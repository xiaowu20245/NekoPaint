package io.github.xiaowu20245.nekopaint.data.repository

import android.content.Context
import android.graphics.Bitmap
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
import io.github.xiaowu20245.nekopaint.core.workflow.NodeCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.ParameterDetector
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowCompatibilityAnalyzer
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowNodeSummaryPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParseResult
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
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
     * 把画布导出的蒙版 PNG 上传到服务器，供 LoadImageMask.image 使用。
     */
    suspend fun uploadMask(bitmap: Bitmap): Result<UploadedImageRef> = withContext(Dispatchers.IO) {
        val bytes = ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        if (bytes.size > WorkflowRepository.MAX_UPLOAD_BYTES) {
            return@withContext Result.failure(
                IllegalStateException("蒙版超过 ${WorkflowRepository.MAX_UPLOAD_BYTES / 1024 / 1024} MB"),
            )
        }
        val part = MultipartBody.Part.createFormData(
            "image",
            buildUploadName("mask.png"),
            bytes.toRequestBody("image/png".toMediaTypeOrNull()),
        )
        uploadPart(part)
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
            if (size != null && size > WorkflowRepository.MAX_FILE_BYTES) {
                return@withContext WorkflowImportResult.Error(
                    NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_FILE_TOO_LARGE),
                )
            }
            val resolver = appContext?.contentResolver
                ?: return@withContext WorkflowImportResult.Error(
                    NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_ENV_UNSUPPORTED),
                )
            val raw = resolver.openInputStream(uri)?.use {
                readLimited(it, WorkflowRepository.MAX_FILE_BYTES)
            } ?: return@withContext WorkflowImportResult.Error(
                NekoMessage(NekoMessageKey.WORKFLOW_IMPORT_READ_FAILED),
            )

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

    private fun readLimited(input: InputStream, maxBytes: Int): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("文件超过 10 MB 限制")
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private fun String.toTemplateName(): String {
        val base = substringAfterLast('/').substringAfterLast('\\')
        return base
            .removeSuffix(".json")
            .removeSuffix(".api")
            .ifBlank { "未命名工作流" }
    }

    private fun String.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }


}
