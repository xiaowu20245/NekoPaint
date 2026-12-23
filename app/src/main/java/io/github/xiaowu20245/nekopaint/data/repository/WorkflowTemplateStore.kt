package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.common.AtomicFileWriter
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferencePatch
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowPreset
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.workflow.NodeCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.ParameterDetector
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowCandidateSafety
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowCompatibilityAnalyzer
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowJsonApplier
import io.github.xiaowu20245.nekopaint.core.workflow.ManualBindingError
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowManualBindingPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowNodeSummaryPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParseResult
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowParser
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowTemplateSortPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * 工作流模板的磁盘存储与修复合并逻辑。
 *
 * 不依赖 Android Context，测试可注入临时目录。所有读写入口在同一个 [Mutex] 内串行化，
 * 避免同名 profile/api.json 的更新、修复、复制和批量刷新互相覆盖。
 */
internal sealed interface TemplateImportStoreResult {
    data class Saved(val template: WorkflowTemplate, val replaced: Boolean) :
        TemplateImportStoreResult

    data class Duplicate(val existing: WorkflowTemplate) : TemplateImportStoreResult
}

internal class WorkflowTemplateStore(
    private val rootDir: File,
    private val json: Json,
) {

    private val mutex = Mutex()
    private val profileCache = WorkflowTemplateProfileCache()

    suspend fun listTemplates(): List<WorkflowTemplate> = withContext(Dispatchers.IO) {
        mutex.withLock { listTemplatesUnlocked() }
    }

    suspend fun getTemplate(id: String): WorkflowTemplate? = withContext(Dispatchers.IO) {
        mutex.withLock { readProfile(File(rootDir, id)) }
    }

    suspend fun readApiJson(id: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = File(File(rootDir, id), "api.json")
            if (file.exists()) file.readText() else null
        }
    }

    suspend fun saveTemplate(template: WorkflowTemplate, rawJson: String) =
        withContext(Dispatchers.IO) {
            mutex.withLock { saveTemplateUnlocked(template, rawJson) }
        }

    /**
     * 在 store mutex 内再次检查 sourceHash / 同名模板，避免并发导入产生重复。
     * OVERWRITE 保留原 ID/名称；COPY 生成新 ID 和名称后缀。
     */
    suspend fun importTemplate(
        template: WorkflowTemplate,
        rawJson: String,
        policy: DuplicateImportPolicy?,
    ): TemplateImportStoreResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val all = listTemplatesUnlocked()
            val existing = all.firstOrNull { it.sourceHash == template.sourceHash }
                ?: all.firstOrNull { it.name == template.name }
            if (existing == null) {
                saveTemplateUnlocked(template, rawJson)
                return@withLock TemplateImportStoreResult.Saved(template, replaced = false)
            }
            when (policy) {
                null -> TemplateImportStoreResult.Duplicate(existing)
                DuplicateImportPolicy.OVERWRITE -> {
                    val sanitizedPresets = WorkflowCandidateSafety.sanitizePresets(existing.presets, template.candidates)
                    val merged = template.copy(
                        id = existing.id,
                        name = existing.name,
                        pinned = existing.pinned,
                        lastUsedAt = maxOf(existing.lastUsedAt, template.importedAt),
                        promptTagGroups = existing.promptTagGroups,
                        seedStrategy = existing.seedStrategy,
                        primaryPromptCandidateId = existing.primaryPromptCandidateId?.takeIf { id ->
                            template.candidates.any { it.id == id && WorkflowCandidateSafety.isPrimaryPromptCandidate(it) }
                        },
                        presets = sanitizedPresets,
                        activePresetId = existing.activePresetId?.takeIf { id -> sanitizedPresets.any { it.id == id } },
                    )
                    saveTemplateUnlocked(merged, rawJson)
                    TemplateImportStoreResult.Saved(merged, replaced = true)
                }

                DuplicateImportPolicy.COPY -> {
                    val existingNames = all.mapTo(HashSet()) { it.name }
                    val sanitizedPresets = WorkflowCandidateSafety.sanitizePresets(existing.presets, template.candidates)
                    val copied = template.copy(
                        id = UUID.randomUUID().toString(),
                        name = buildCopyTemplateName(template.name, existingNames),
                        pinned = false,
                        lastUsedAt = 0L,
                        promptTagGroups = existing.promptTagGroups,
                        seedStrategy = existing.seedStrategy,
                        primaryPromptCandidateId = existing.primaryPromptCandidateId?.takeIf { id ->
                            template.candidates.any { it.id == id && WorkflowCandidateSafety.isPrimaryPromptCandidate(it) }
                        },
                        presets = sanitizedPresets,
                        activePresetId = existing.activePresetId?.takeIf { id -> sanitizedPresets.any { it.id == id } },
                    )
                    saveTemplateUnlocked(copied, rawJson)
                    TemplateImportStoreResult.Saved(copied, replaced = false)
                }
            }
        }
    }

    /**
     * 手动绑定参数：必须以当前模板的 api.json 校验节点/输入存在与类型，
     * catalog 只补充 schema。校验失败不写 profile，也不修改 api.json。
     */
    suspend fun addManualCandidate(
        templateId: String,
        nodeId: String,
        inputName: String,
        label: String,
        requestedType: ParameterType,
        group: ParameterGroup,
        value: String,
        catalog: NodeCatalog?,
    ): Result<WorkflowTemplate> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (label.isBlank()) error(ManualBindingError.LABEL_BLANK.name)
                val dir = File(rootDir, templateId)
                val stored = readStoredProfile(dir) ?: error("模板不存在或 profile 损坏")
                val raw = readApiJsonUnlocked(templateId) ?: error("api.json 不存在")
                if (raw.sha256() != stored.sourceHash) {
                    error("api.json 已变化，请先修复模板")
                }
                val parsed = WorkflowParser.parse(raw) as? WorkflowParseResult.Success
                    ?: error("api.json 无法解析")
                val safeNodeId = nodeId.trim()
                val safeInputName = inputName.trim()
                val node = parsed.graph.nodes[safeNodeId]
                val input = node?.inputs?.get(safeInputName)
                val schema = node?.let { catalog?.inputSchema(it.classType, safeInputName) }
                val inferredType = WorkflowManualBindingPolicy.inferType(input, schema)
                if (requestedType != ParameterType.UNKNOWN &&
                    inferredType != ParameterType.UNKNOWN &&
                    requestedType != inferredType
                ) {
                    error(ManualBindingError.VALUE_INVALID.name)
                }
                val effectiveType = requestedType.takeIf {
                    it != ParameterType.UNKNOWN
                } ?: inferredType
                val candidate = WorkflowManualBindingPolicy.buildCandidate(
                    nodeId = safeNodeId,
                    inputName = safeInputName,
                    label = label,
                    type = effectiveType,
                    group = group,
                    value = value,
                    classType = node?.classType.orEmpty(),
                )
                val error = WorkflowManualBindingPolicy.validate(
                    nodeExists = node != null,
                    inputExists = node?.inputs?.containsKey(safeInputName) == true,
                    existingIds = stored.candidates.mapTo(HashSet()) { it.id },
                    candidate = candidate,
                    schema = schema,
                )
                if (error != null) error(error.name)
                val updated = stored.copy(candidates = stored.candidates + candidate)
                writeProfile(dir, updated)
                readProfile(dir) ?: updated
            }
        }
    }

    suspend fun updateTemplate(template: WorkflowTemplate) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dir = File(rootDir, template.id)
            if (!dir.exists()) error("Template not found")
            val stored = readStoredProfile(dir) ?: error("Template profile invalid")
            val currentView = readProfile(dir)
            val reference = (stored.candidates + currentView?.candidates.orEmpty())
                .distinctBy { it.id }
            WorkflowCandidateSafety.validate(template.candidates, reference)
            val repairRequired = WorkflowRepairFlag.effective(
                stored = stored.repairRequired,
                incoming = template.repairRequired,
                currentView = currentView?.repairRequired,
            )
            val primary = template.primaryPromptCandidateId?.takeIf { id ->
                template.candidates.any { candidate ->
                    candidate.id == id &&
                        WorkflowCandidateSafety.isPrimaryPromptCandidate(candidate)
                }
            }
            val presets = WorkflowCandidateSafety.sanitizePresets(
                template.presets,
                template.candidates,
            )
            val activePreset = template.activePresetId?.takeIf { id ->
                presets.any { it.id == id }
            }
            writeProfile(
                dir,
                template.copy(
                    repairRequired = repairRequired,
                    primaryPromptCandidateId = primary,
                    presets = presets,
                    activePresetId = activePreset,
                    lastUsedAt = maxOf(stored.lastUsedAt, template.lastUsedAt, System.currentTimeMillis()),
                ),
            )
        }
    }

    suspend fun patchPrimaryPrompt(
        id: String,
        candidateId: String?,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        val primary = candidateId?.takeIf { requested ->
            template.candidates.any { candidate ->
                candidate.id == requested &&
                    WorkflowCandidateSafety.isPrimaryPromptCandidate(candidate)
            }
        }
        template.copy(primaryPromptCandidateId = primary)
    }

    suspend fun patchPreset(
        id: String,
        preset: WorkflowPreset,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        val presets = WorkflowCandidateSafety.sanitizePresets(
            template.presets.filterNot { it.id == preset.id } + preset,
            template.candidates,
        )
        template.copy(
            presets = presets,
            activePresetId = template.activePresetId?.takeIf { active ->
                presets.any { it.id == active }
            },
        )
    }

    suspend fun deletePreset(
        id: String,
        presetId: String,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        val presets = template.presets.filterNot { it.id == presetId }
        template.copy(
            presets = presets,
            activePresetId = template.activePresetId?.takeIf { it != presetId },
        )
    }

    suspend fun patchActivePreset(
        id: String,
        presetId: String?,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        template.copy(
            activePresetId = presetId?.takeIf { requested ->
                template.presets.any { it.id == requested }
            },
        )
    }

    suspend fun patchPromptTagGroups(
        id: String,
        groups: List<PromptTagGroup>,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        template.copy(promptTagGroups = groups)
    }

    suspend fun patchSeedStrategy(
        id: String,
        seedStrategy: SeedStrategy,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        template.copy(seedStrategy = seedStrategy)
    }

    suspend fun patchExecutionValues(
        id: String,
        candidateSnapshot: List<ParameterCandidate>,
        dynamicLoras: List<DynamicLoraItem>? = null,
        referencePatch: DynamicReferencePatch? = null,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        template.copy(
            candidates = applyCandidateSnapshot(template, candidateSnapshot),
            dynamicLoras = dynamicLoras ?: template.dynamicLoras,
            dynamicReferenceImage = if (referencePatch != null) referencePatch.value else template.dynamicReferenceImage,
        )
    }

    suspend fun patchApplyPreset(
        id: String,
        candidateSnapshot: List<ParameterCandidate>,
        presetId: String?,
        dynamicLoras: List<DynamicLoraItem>? = null,
        referencePatch: DynamicReferencePatch? = null,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        val candidates = applyCandidateSnapshot(template, candidateSnapshot)
        template.copy(
            candidates = candidates,
            dynamicLoras = dynamicLoras ?: template.dynamicLoras,
            dynamicReferenceImage = if (referencePatch != null) referencePatch.value else template.dynamicReferenceImage,
            activePresetId = presetId?.takeIf { requested -> template.presets.any { it.id == requested } },
        )
    }

    suspend fun patchSavePreset(
        id: String,
        preset: WorkflowPreset,
        candidateSnapshot: List<ParameterCandidate>,
        dynamicLoras: List<DynamicLoraItem>? = null,
        referencePatch: DynamicReferencePatch? = null,
    ): Result<WorkflowTemplate> = patch(id) { template ->
        val candidates = applyCandidateSnapshot(template, candidateSnapshot)
        val nextDynamicLoras = dynamicLoras ?: template.dynamicLoras
        val nextRef = if (referencePatch != null) referencePatch.value else template.dynamicReferenceImage
        val presets = WorkflowCandidateSafety.sanitizePresets(
            template.presets.filterNot { it.id == preset.id } + preset,
            candidates,
        )
        template.copy(
            candidates = candidates,
            dynamicLoras = nextDynamicLoras,
            dynamicReferenceImage = nextRef,
            presets = presets,
            activePresetId = preset.id.takeIf { requested -> presets.any { it.id == requested } },
        )
    }

    suspend fun togglePinned(id: String): Result<WorkflowTemplate> =
        patch(id, touchLastUsed = false) { it.copy(pinned = !it.pinned) }

    suspend fun markUsed(id: String, usedAt: Long = System.currentTimeMillis()): Result<WorkflowTemplate> =
        patch(id, touchLastUsed = false) { it.copy(lastUsedAt = maxOf(it.lastUsedAt, usedAt)) }

    private suspend fun patch(
        id: String,
        touchLastUsed: Boolean = true,
        transform: (WorkflowTemplate) -> WorkflowTemplate,
    ): Result<WorkflowTemplate> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val dir = File(rootDir, id)
                val stored = readProfile(dir) ?: error("找不到工作流模板")
                val updated = transform(stored)
                WorkflowCandidateSafety.validate(updated.candidates, stored.candidates)
                val primary = updated.primaryPromptCandidateId?.takeIf { candidateId ->
                    updated.candidates.any { candidate ->
                        candidate.id == candidateId &&
                            WorkflowCandidateSafety.isPrimaryPromptCandidate(candidate)
                    }
                }
                val presets = WorkflowCandidateSafety.sanitizePresets(
                    updated.presets,
                    updated.candidates,
                )
                val active = updated.activePresetId?.takeIf { presetId ->
                    presets.any { it.id == presetId }
                }
                val safe = updated.copy(
                    repairRequired = stored.repairRequired,
                    primaryPromptCandidateId = primary,
                    presets = presets,
                    activePresetId = active,
                    lastUsedAt = if (touchLastUsed) {
                        maxOf(updated.lastUsedAt, System.currentTimeMillis())
                    } else {
                        updated.lastUsedAt
                    },
                )
                writeProfile(dir, safe)
                safe
            }
        }
    }

    private fun applyCandidateSnapshot(
        template: WorkflowTemplate,
        snapshot: List<ParameterCandidate>,
    ): List<ParameterCandidate> {
        val byId = snapshot.associateBy { it.id }
        return template.candidates.map { candidate ->
            val incoming = byId[candidate.id] ?: return@map candidate
            candidate.copy(
                value = incoming.value,
                selected = incoming.selected && !candidate.readOnly,
            )
        }
    }

    /**
     * 从 api.json 重建检测派生字段。只有这条路径允许清除 repairRequired。
     */
    suspend fun repairTemplate(
        id: String,
        catalog: NodeCatalog?,
    ): Result<WorkflowTemplate> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val dir = File(rootDir, id)
                val stored = readStoredProfile(dir) ?: error("模板不存在或 profile 损坏")
                val raw = File(dir, "api.json").takeIf { it.exists() }?.readText()
                    ?: error("api.json 不存在")
                val parsed = WorkflowParser.parse(raw) as? WorkflowParseResult.Success
                    ?: error("api.json 无法解析")
                val detection = ParameterDetector.detect(parsed.graph, catalog)
                val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                    graph = parsed.graph,
                    catalog = catalog,
                    missingNodeTypes = detection.missingNodeTypes,
                )
                val mergedCandidates = detection.candidates.map { candidate ->
                    val old = stored.candidates.firstOrNull {
                        it.id == candidate.id ||
                            (it.nodeId == candidate.nodeId && it.inputName == candidate.inputName)
                    }
                    if (old != null && WorkflowCandidateSafety.canReuseValue(old, candidate)) {
                        candidate.copy(value = old.value, selected = old.selected)
                    } else {
                        candidate
                    }
                }
                val primary = stored.primaryPromptCandidateId?.takeIf { storedId ->
                    mergedCandidates.any {
                        it.id == storedId &&
                            WorkflowCandidateSafety.isPrimaryPromptCandidate(it)
                    }
                }
                val presets = WorkflowCandidateSafety.sanitizePresets(
                    stored.presets,
                    mergedCandidates,
                )
                val activePreset = stored.activePresetId?.takeIf { presetId ->
                    presets.any { it.id == presetId }
                }
                val repaired = stored.copy(
                    sourceHash = raw.sha256(),
                    nodeCount = parsed.graph.nodes.size,
                    reachableNodeCount = parsed.graph.reachableNodeIds.size,
                    outputNodeIds = parsed.graph.outputNodeIds.sorted(),
                    nodeSummaries = WorkflowNodeSummaryPolicy.from(
                        parsed.graph,
                        detection.missingNodeTypes,
                    ),
                    missingNodeTypes = detection.missingNodeTypes,
                    catalogChecked = detection.catalogChecked,
                    candidates = mergedCandidates,
                    primaryPromptCandidateId = primary,
                    presets = presets,
                    activePresetId = activePreset,
                    compatibility = compatibility,
                    repairRequired = false,
                )
                writeProfile(dir, repaired)
                repaired
            }
        }
    }

    suspend fun renameTemplate(id: String, newName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val trimmed = newName.trim()
                if (trimmed.isEmpty()) {
                    return@withLock Result.failure(IllegalArgumentException("名称不能为空"))
                }
                runCatching {
                    val dir = File(rootDir, id)
                    val template = readProfile(dir) ?: error("找不到工作流模板")
                    writeProfile(dir, template.copy(name = trimmed))
                }
            }
        }

    suspend fun copyTemplate(id: String): Result<WorkflowTemplate> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val sourceDir = File(rootDir, id)
                    val source = readProfile(sourceDir) ?: error("找不到工作流模板")
                    val raw = readApiJsonUnlocked(id) ?: error("找不到工作流 JSON")
                    val existingNames = listTemplatesUnlocked().map { it.name }.toSet()
                    val copyName = buildCopyTemplateName(source.name, existingNames)
                    val copied = source.copy(
                        id = UUID.randomUUID().toString(),
                        name = copyName,
                        importedAt = System.currentTimeMillis(),
                        pinned = false,
                        lastUsedAt = 0L,
                    )
                    saveTemplateUnlocked(copied, raw)
                    copied
                }
            }
        }

    suspend fun deleteTemplate(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            File(rootDir, id).deleteRecursively()
            profileCache.invalidate(id)
        }
    }

    suspend fun saveCompatibility(
        templateId: String,
        analyzed: WorkflowTemplate,
        bindingGuard: (suspend () -> Boolean)? = null,
    ): WorkflowTemplate? = withContext(Dispatchers.IO) {
        mutex.lock()
        try {
            if (bindingGuard != null && !bindingGuard()) return@withContext null
            val dir = File(rootDir, templateId)
            val stored = readProfile(dir) ?: return@withContext null
            if (stored.repairRequired) return@withContext stored
            val updated = stored.copy(
                missingNodeTypes = analyzed.missingNodeTypes,
                catalogChecked = analyzed.catalogChecked,
                compatibility = analyzed.compatibility,
            )
            if (updated != stored) {
                if (bindingGuard != null && !bindingGuard()) return@withContext null
                writeProfile(dir, updated)
            }
            updated
        } finally {
            mutex.unlock()
        }
    }

    suspend fun reanalyzeAndSave(
        templateId: String,
        catalog: NodeCatalog,
        bindingGuard: (suspend () -> Boolean)? = null,
    ): WorkflowTemplate? = withContext(Dispatchers.IO) {
        mutex.lock()
        try {
            if (bindingGuard != null && !bindingGuard()) return@withContext null
            val dir = File(rootDir, templateId)
            val template = readProfile(dir) ?: return@withContext null
            if (template.repairRequired) return@withContext template
            val raw = readApiJsonUnlocked(templateId) ?: return@withContext null
            val parsed = WorkflowParser.parse(raw) as? WorkflowParseResult.Success
                ?: return@withContext null
            val detection = ParameterDetector.detect(parsed.graph, catalog)
            val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                graph = parsed.graph,
                catalog = catalog,
                missingNodeTypes = detection.missingNodeTypes,
            )
            val updated = template.copy(
                nodeSummaries = WorkflowNodeSummaryPolicy.from(
                    parsed.graph,
                    detection.missingNodeTypes,
                ),
                missingNodeTypes = detection.missingNodeTypes,
                catalogChecked = detection.catalogChecked,
                compatibility = compatibility,
            )
            if (bindingGuard != null && !bindingGuard()) return@withContext null
            writeProfile(dir, updated)
            updated
        } finally {
            mutex.unlock()
        }
    }

    /**
     * 先完成全部解析/分析，再统一写回。写入前紧邻复核 [guard]；身份变化时
     * 返回 null 且不写任何模板，避免切服务器后把旧 catalog 兼容性落盘。
     */
    suspend fun refreshAllCompatibility(
        catalog: NodeCatalog,
        guard: (suspend () -> Boolean)? = null,
    ): List<WorkflowTemplate>? = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureRoot()
            val entries = rootDir.listFiles()
                .orEmpty()
                .filter { it.isDirectory }
                .mapNotNull { dir -> readProfile(dir)?.let { dir to it } }
            val updates = mutableListOf<Pair<File, WorkflowTemplate>>()
            val preserved = mutableListOf<WorkflowTemplate>()
            entries.forEach { (dir, template) ->
                if (template.repairRequired) {
                    preserved += template
                    return@forEach
                }
                val raw = readApiJsonUnlocked(template.id)
                val parsed = raw?.let { WorkflowParser.parse(it) as? WorkflowParseResult.Success }
                if (raw == null || parsed == null) {
                    preserved += template
                    return@forEach
                }
                val detection = ParameterDetector.detect(parsed.graph, catalog)
                val compatibility = WorkflowCompatibilityAnalyzer.analyze(
                    graph = parsed.graph,
                    catalog = catalog,
                    missingNodeTypes = detection.missingNodeTypes,
                )
                updates += dir to template.copy(
                    nodeSummaries = WorkflowNodeSummaryPolicy.from(
                        parsed.graph,
                        detection.missingNodeTypes,
                    ),
                    missingNodeTypes = detection.missingNodeTypes,
                    catalogChecked = detection.catalogChecked,
                    compatibility = compatibility,
                )
            }
            if (guard != null && !guard()) return@withLock null
            updates.forEach { (dir, updated) ->
                // 每个模板写回前立即复核身份，切换后不再继续写旧 catalog。
                if (guard != null && !guard()) return@withLock null
                val current = readProfile(dir) ?: return@forEach
                if (current != updated) writeProfile(dir, updated)
            }
            WorkflowTemplateSortPolicy.sort(updates.map { (_, updated) -> updated } + preserved)
        }
    }

    private suspend fun listTemplatesUnlocked(): List<WorkflowTemplate> {
        ensureRoot()
        return WorkflowTemplateSortPolicy.sort(
            rootDir.listFiles()
                .orEmpty()
                .filter { it.isDirectory }
                .mapNotNull { dir -> readProfile(dir) },
        )
    }

    private fun saveTemplateUnlocked(template: WorkflowTemplate, rawJson: String) {
        val dir = File(rootDir, template.id)
        dir.mkdirs()
        AtomicFileWriter.writeText(File(dir, "api.json"), rawJson)
        writeProfile(dir, template)
    }

    private fun writeProfile(dir: File, template: WorkflowTemplate) {
        AtomicFileWriter.writeText(File(dir, "profile.json"), json.encodeToString(WorkflowTemplate.serializer(), template))
        profileCache.invalidate(dir.name)
    }

    private fun readProfile(dir: File): WorkflowTemplate? =
        profileCache.getOrLoad(dir) { readProfileFromDisk(dir) }

    private fun readProfileFromDisk(dir: File): WorkflowTemplate? {
        val template = readStoredProfile(dir) ?: return null
        val raw = File(dir, "api.json").takeIf { it.exists() }?.readText()
            ?: return template.copy(candidates = emptyList(), repairRequired = true)
        if (raw.sha256() != template.sourceHash) {
            val parsed = WorkflowParser.parse(raw) as? WorkflowParseResult.Success
            if (parsed != null) {
                val detection = ParameterDetector.detect(parsed.graph, null)
                val candidates = detection.candidates.map { candidate ->
                    val old = template.candidates.firstOrNull {
                        it.id == candidate.id ||
                            (it.nodeId == candidate.nodeId && it.inputName == candidate.inputName)
                    }
                    if (old != null && WorkflowCandidateSafety.canReuseValue(old, candidate)) {
                        candidate.copy(value = old.value, selected = old.selected)
                    } else {
                        candidate
                    }
                }
                val primary = template.primaryPromptCandidateId?.takeIf { id ->
                    candidates.any {
                        it.id == id &&
                            WorkflowCandidateSafety.isPrimaryPromptCandidate(it)
                    }
                }
                val presets = WorkflowCandidateSafety.sanitizePresets(
                    template.presets,
                    candidates,
                )
                val activePreset = template.activePresetId?.takeIf { id ->
                    presets.any { it.id == id }
                }
                return template.copy(
                    sourceHash = raw.sha256(),
                    nodeCount = parsed.graph.nodes.size,
                    reachableNodeCount = parsed.graph.reachableNodeIds.size,
                    outputNodeIds = parsed.graph.outputNodeIds.sorted(),
                    nodeSummaries = WorkflowNodeSummaryPolicy.from(parsed.graph, detection.missingNodeTypes),
                    missingNodeTypes = detection.missingNodeTypes,
                    catalogChecked = detection.catalogChecked,
                    candidates = candidates,
                    primaryPromptCandidateId = primary,
                    presets = presets,
                    activePresetId = activePreset,
                    compatibility = WorkflowCompatibilityAnalyzer.analyze(
                        graph = parsed.graph,
                        catalog = null,
                        missingNodeTypes = detection.missingNodeTypes,
                    ),
                    repairRequired = true,
                )
            }
            // api.json 不可解析时 fail-closed：不展示/提交旧 profile 的候选。
            return template.copy(candidates = emptyList(), repairRequired = true)
        }

        val safeCandidates = WorkflowJsonApplier.safeCandidates(raw, template.candidates)
        if (template.repairRequired) {
            return template.copy(candidates = safeCandidates, repairRequired = true)
        }
        val withSummaries = if (template.nodeSummaries.isEmpty()) {
            val parsed = WorkflowParser.parse(raw) as? WorkflowParseResult.Success
            if (parsed != null) {
                template.copy(nodeSummaries = WorkflowNodeSummaryPolicy.from(parsed.graph, template.missingNodeTypes))
            } else {
                template
            }
        } else {
            template
        }

        // 分析器升级后，读取旧模板时按当前版本重算分类与能力标签，避免必须重新导入。
        val compatibility = template.compatibility
        if (compatibility != null &&
            compatibility.analyzerVersion < WorkflowCompatibilityAnalyzer.CURRENT_VERSION
        ) {
            val parsed = WorkflowParser.parse(raw) as? WorkflowParseResult.Success
            if (parsed != null) {
                val refreshed = WorkflowCompatibilityAnalyzer.analyze(
                    graph = parsed.graph,
                    catalog = null,
                    missingNodeTypes = template.missingNodeTypes,
                ).copy(
                    issues = compatibility.issues,
                    catalogChecked = compatibility.catalogChecked,
                )
                // 只返回刷新后的视图，不隐藏写回；显式保存/修复路径负责持久化。
                return withSummaries.copy(
                    candidates = safeCandidates,
                    compatibility = refreshed,
                )
            }
        }
        return withSummaries.copy(candidates = safeCandidates)
    }

    private fun readStoredProfile(dir: File): WorkflowTemplate? {
        val file = File(dir, "profile.json")
        if (!file.exists()) return null
        return runCatching { json.decodeFromString(WorkflowTemplate.serializer(), file.readText()) }.getOrNull()
    }

    private fun readApiJsonUnlocked(id: String): String? {
        val file = File(File(rootDir, id), "api.json")
        return if (file.exists()) file.readText() else null
    }

    private fun ensureRoot() {
        if (!rootDir.exists()) rootDir.mkdirs()
    }

    private fun String.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
