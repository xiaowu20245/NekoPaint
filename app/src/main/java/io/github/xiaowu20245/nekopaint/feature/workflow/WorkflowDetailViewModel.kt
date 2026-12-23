package io.github.xiaowu20245.nekopaint.feature.workflow

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.common.toNekoMessage
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.network.ServerEndpointValidator
import io.github.xiaowu20245.nekopaint.core.workflow.AreaCompositionPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowCandidateSafety
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowImageSendPolicy
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraAction
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraStackCodec
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowPresetMatcher
import io.github.xiaowu20245.nekopaint.data.operation.OperationCenter
import io.github.xiaowu20245.nekopaint.data.operation.OperationStatus
import io.github.xiaowu20245.nekopaint.data.operation.SubmissionOperationState
import io.github.xiaowu20245.nekopaint.data.repository.ModelsRepository
import io.github.xiaowu20245.nekopaint.data.repository.NodeInstallRepository
import io.github.xiaowu20245.nekopaint.data.repository.PendingWorkflowRefillStore
import io.github.xiaowu20245.nekopaint.data.repository.PromptTagGroupRepository
import io.github.xiaowu20245.nekopaint.data.repository.TaskManager
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowRepository
import io.github.xiaowu20245.nekopaint.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


class WorkflowDetailViewModel(
    private val templateId: String,
    private val repository: WorkflowRepository,
    private val promptTagGroupRepository: PromptTagGroupRepository,
    private val operationCenter: OperationCenter,
    private val modelsRepository: ModelsRepository,
    private val taskManager: TaskManager,
    private val pendingRefillStore: PendingWorkflowRefillStore,
    private val nodeInstallRepository: NodeInstallRepository,
    private val maskExportScope: CoroutineScope,
    private val activeServerBaseUrl: Flow<String?> = emptyFlow(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkflowDetailUiState())
    val uiState: StateFlow<WorkflowDetailUiState> = _uiState.asStateFlow()

    val promptTagGroups: StateFlow<List<PromptTagGroup>> = promptTagGroupRepository.groups

    private val _nodeInstallState = MutableStateFlow(NodeInstallUiState())
    val nodeInstallState: StateFlow<NodeInstallUiState> = _nodeInstallState.asStateFlow()

    private val _maskExportState = MutableStateFlow(MaskExportState())
    val maskExportState: StateFlow<MaskExportState> = _maskExportState.asStateFlow()

    private val _sketchExportState = MutableStateFlow(SketchExportState())
    val sketchExportState: StateFlow<SketchExportState> = _sketchExportState.asStateFlow()

    /**
     * 蒙版来源图只在打开蒙版编辑器时订阅，避免历史刷新触发表单整页重组。
     * 本次刚上传的 LoadImage 原图优先于历史输出图。
     */
    val maskSourceImages: StateFlow<List<HistoryImage>> = combine(
        _uiState.map { it.uploadedImageSources }.distinctUntilChanged(),
        taskManager.history,
    ) { uploaded, entries ->
        mergeMaskSourceImages(uploaded, entries)
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private var compatibilityFresh = false
    private var activeOperationId: String? = null

    private val modelOptionsController = WorkflowModelOptionsController(
        state = _uiState,
        modelsRepository = modelsRepository,
        scope = viewModelScope,
        initialDelayMs = INITIAL_SETTLE_DELAY_MS,
    )

    init {
        viewModelScope.launch {
            promptTagGroupRepository.ensureLoaded()
        }
        viewModelScope.launch {
            activeServerBaseUrl.collect { baseUrl ->
                _uiState.update { it.copy(serverBaseUrl = baseUrl) }
            }
        }
        viewModelScope.launch {
            val loaded = runCatching { repository.getTemplate(templateId) }.getOrNull()
                ?.let { current ->
                    current.copy(
                        candidates = current.candidates.map { candidate ->
                            if (candidate.value.isBlank() && candidate.defaultValue.isNotBlank()) {
                                candidate.copy(value = candidate.defaultValue)
                            } else {
                                candidate
                            }
                        },
                    )
                }
            val refill = loaded?.let { pendingRefillStore.consumeRefill(templateId) }
            val pendingImageTargetId = if (loaded != null && refill?.pendingImage != null) {
                refill.targetImageCandidateId?.takeIf { targetId ->
                    loaded.candidates.any {
                        it.id == targetId && !it.readOnly && it.type == ParameterType.IMAGE
                    }
                } ?: WorkflowImageSendPolicy.pickDefaultImageCandidate(loaded)?.id
            } else {
                null
            }
            val template = if (loaded != null && refill != null) {
                applyPendingRefillToTemplate(loaded, refill, pendingImageTargetId)
            } else {
                loaded
            }
            val hasRefillEdits = refill != null &&
                (refill.values.isNotEmpty() || refill.dynamicLoras.isNotEmpty() || refill.referencePatch != null)
            _uiState.update {
                it.copy(
                    loading = false,
                    template = template,
                    seedStrategy = template?.seedStrategy ?: it.seedStrategy,
                    dirty = hasRefillEdits && template != null,
                    errorRes = if (template == null) R.string.workflow_error_generic else null,
                )
            }
            if (template != null && refill?.pendingImage != null && pendingImageTargetId != null) {
                imageController.uploadHistoryImage(pendingImageTargetId, refill.pendingImage)
            }
            template?.let { modelOptionsController.loadInitial(it) }
            // 服务器可能切换过，旧模板的缺失节点缓存不一定适用于当前主机；每次打开都复核一次。
            template?.let { refreshCompatibility(it) }
        }
        taskManager.refreshSilently()
        viewModelScope.launch {
            operationCenter.states
                .map { states ->
                    states.values
                        .filter { it.templateId == templateId }
                        .maxByOrNull { it.updatedAt }
                }
                .distinctUntilChanged()
                .collect { operation ->
                    if (operation == null) return@collect
                    val active = activeOperationId
                    if (operation.operationId != active &&
                        !(active == null && operation.status == OperationStatus.RUNNING)
                    ) {
                        return@collect
                    }
                    if (operation.operationId != active) {
                        activeOperationId = operation.operationId
                        operationCenter.claimDetailOwner(operation.operationId)
                    }
                    applyOperationState(operation)
                    if (operation.isTerminal) {
                        operationCenter.acknowledge(operation.operationId)
                        activeOperationId = null
                    }
                }
        }
    }

    private fun refreshCompatibility(template: WorkflowTemplate) {
        compatibilityFresh = false
        viewModelScope.launch {
            // 避开页面进入动画；模板内容先稳定绘制，再开始兼容性复核。
            delay(INITIAL_SETTLE_DELAY_MS)
            _uiState.update { it.copy(checkingNodes = true) }
            try {
                val analyzed = repository.analyzeCompatibility(template) ?: return@launch
                // 未连接服务器时 catalogChecked 为 false，不能把“无法检查”写成“没有缺失”。
                if (!analyzed.catalogChecked) return@launch
                val saved = repository.saveCompatibility(template.id, analyzed) ?: analyzed
                compatibilityFresh = true
                var gainedDynamicLora = false
                _uiState.update { state ->
                    val current = state.template ?: return@update state
                    if (current.id != saved.id) return@update state
                    gainedDynamicLora = current.compatibility?.dynamicLoraTarget == null &&
                        saved.compatibility?.dynamicLoraTarget != null
                    state.copy(
                        template = current.copy(
                            missingNodeTypes = saved.missingNodeTypes,
                            catalogChecked = saved.catalogChecked,
                            compatibility = saved.compatibility,
                        ),
                    )
                }
                if (gainedDynamicLora) {
                    modelOptionsController.refresh()
                }
            } finally {
                _uiState.update { it.copy(checkingNodes = false) }
            }
        }
    }

    /**
     * 立即重新从当前 ComfyUI 拉取工作流涉及的模型与 LoRA 列表。
     * 用于新增模型/LoRA 后在不退出页面的情况下刷新候选项。
     */
    fun refreshModelOptions() {
        modelOptionsController.refresh()
    }

    fun setAdvanced(value: Boolean) {
        _uiState.update {
            it.copy(
                advanced = value,
                editing = false,
                editSnapshotIds = emptySet(),
            )
        }
    }

    fun toggleMode() {
        _uiState.update {
            it.copy(
                advanced = !it.advanced,
                editing = false,
                editSnapshotIds = emptySet(),
            )
        }
    }

    fun startEditing() {
        val state = _uiState.value
        val template = state.template ?: return
        _uiState.update {
            it.copy(
                editing = true,
                editSnapshotIds = template.selectedCandidates.map { candidate -> candidate.id }.toSet(),
            )
        }
    }

    fun finishEditing() {
        _uiState.update {
            it.copy(
                editing = false,
                editSnapshotIds = emptySet(),
                dirty = true,
                saved = false,
            )
        }
    }

    fun toggleCandidate(candidateId: String) {
        val template = _uiState.value.template ?: return
        val updated = template.copy(
            candidates = template.candidates.map { candidate ->
                if (candidate.id == candidateId && !candidate.readOnly) {
                    candidate.copy(selected = !candidate.selected)
                } else {
                    candidate
                }
            },
        )
        _uiState.update {
            it.copy(
                template = updated,
                dirty = true,
                saved = false,
                submission = null,
                submitError = null,
            )
        }
    }

    fun setPrimaryPrompt(candidateId: String?) {
        val template = _uiState.value.template ?: return
        if (candidateId != null) {
            val valid = template.candidates.any { candidate ->
                candidate.id == candidateId &&
                    candidate.group == ParameterGroup.PROMPT &&
                    !candidate.readOnly &&
                    !candidate.label.contains("负")
            }
            if (!valid) return
        }
        _uiState.update { it.copy(errorRes = null) }
        viewModelScope.launch {
            repository.patchPrimaryPrompt(template.id, candidateId)
                .onSuccess { saved ->
                    _uiState.update { state ->
                        state.copy(
                            template = state.template?.copy(
                                primaryPromptCandidateId = saved.primaryPromptCandidateId,
                            ) ?: saved,
                            errorRes = null,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { state ->
                        state.copy(errorRes = R.string.workflow_error_generic)
                    }
                }
        }
    }

    fun onValueChange(candidateId: String, value: String) {
        onBatchValueChange(mapOf(candidateId to value))
    }

    fun onBatchValueChange(updates: Map<String, String>) {
        if (updates.isEmpty()) return
        val template = _uiState.value.template ?: return
        val effectiveUpdates = AreaCompositionPolicy.syncForCanvasResize(
            candidates = template.candidates,
            incomingUpdates = updates,
        )
        val updated = template.copy(
            candidates = template.candidates.map { candidate ->
                val next = effectiveUpdates[candidate.id]
                if (next != null) candidate.copy(value = next) else candidate
            },
        )
        _uiState.update {
            it.copy(
                template = updated,
                dirty = true,
                saved = false,
                fieldErrors = it.fieldErrors - effectiveUpdates.keys,
                submission = null,
                submitError = null,
            )
        }
    }

    private val loraController = WorkflowLoraController(_uiState)

    /** LoRA 编辑器的增删/排序/权重修改；只改现有输入值，不修改节点图。 */
    fun applyLoraAction(sectionId: String, action: LoraAction) =
        loraController.apply(sectionId, action)

    /**
     * 选图后上传到服务器，并直接把返回的文件名写入对应参数。
     *
     * 上传和参数编辑共用同一个 dirty/save 流程：离开前保存或提交即可持久化。
     */
    private val imageController = WorkflowImageController(
        repository = repository,
        state = _uiState,
        maskState = _maskExportState,
        sketchState = _sketchExportState,
        maskScope = maskExportScope,
        uploadScope = viewModelScope,
    )

    fun uploadImage(candidateId: String, uri: Uri) = imageController.uploadImage(candidateId, uri)

    fun uploadHistoryImage(candidateId: String, image: HistoryImage) =
        imageController.uploadHistoryImage(candidateId, image)

    fun exportMask(
        candidateId: String,
        strokes: List<MaskStroke>,
        sourceWidth: Int,
        sourceHeight: Int,
        inverted: Boolean = false,
        featherRatio: Float = 0f,
    ) = imageController.exportMask(candidateId, strokes, sourceWidth, sourceHeight, inverted, featherRatio)

    fun resetMaskExportState() = imageController.resetMaskExportState()

    fun exportSketch(
        candidateId: String,
        strokes: List<SketchStroke>,
        width: Int,
        height: Int,
        backgroundArgb: Int,
        softBlur: Boolean,
        baseImageUrl: String? = null,
    ) = imageController.exportSketch(
        candidateId = candidateId,
        strokes = strokes,
        width = width,
        height = height,
        backgroundArgb = backgroundArgb,
        softBlur = softBlur,
        baseImageUrl = baseImageUrl,
    )

    fun resetSketchExportState() = imageController.resetSketchExportState()

    fun clearImageUploadNotice() = imageController.clearImageUploadNotice()

    private val referenceController = WorkflowReferenceController(_uiState)

    fun addDynamicReferenceImage() = referenceController.add()

    fun removeDynamicReferenceImage() = referenceController.remove()

    fun setDynamicReferenceEnabled(enabled: Boolean) = referenceController.setEnabled(enabled)

    fun setDynamicReferenceDenoise(denoise: Double) = referenceController.setDenoise(denoise)

    fun clearDynamicReferenceImage() = referenceController.clearImage()

    private val uiStateController = WorkflowUiStateController(
        templateId = templateId,
        state = _uiState,
        repository = repository,
        scope = viewModelScope,
    )

    fun showRawJson() = uiStateController.showRawJson()

    fun dismissRawJson() = uiStateController.dismissRawJson()

    fun clearSubmission() = uiStateController.clearSubmission()

    fun clearSubmitError() = uiStateController.clearSubmitError()

    fun clearSaved() = uiStateController.clearSaved()

    fun clearSavedNotice() = uiStateController.clearSavedNotice()

    fun clearError() = uiStateController.clearError()

    fun stepBatchCount(delta: Int) {
        _uiState.update { state ->
            state.copy(batchCount = (state.batchCount + delta).coerceIn(1, 16))
        }
    }

    fun cycleSeedStrategy() {
        var nextStrategy: SeedStrategy? = null
        _uiState.update { state ->
            val next = when (state.seedStrategy) {
                SeedStrategy.RANDOM -> SeedStrategy.INCREMENT
                SeedStrategy.INCREMENT -> SeedStrategy.FIXED
                SeedStrategy.FIXED -> SeedStrategy.RANDOM
            }
            nextStrategy = next
            state.copy(
                seedStrategy = next,
                template = state.template?.copy(seedStrategy = next),
            )
        }
        nextStrategy?.let { strategy ->
            viewModelScope.launch { repository.patchSeedStrategy(templateId, strategy) }
        }
    }

    /**
     * 切换参数预设。
     * `presetId == null` 表示切回工作流初始默认参数；
     * 非空时使用 `WorkflowPresetMatcher` 按精确节点 ID + 语义签名双重匹配回填。
     */
    private val presetController = WorkflowPresetController(_uiState, repository, viewModelScope)

    fun selectPreset(presetId: String?) = presetController.selectPreset(presetId)

    fun saveNewPreset(name: String) {
        val current = _uiState.value.template ?: return
        val errors = WorkflowParameterValidator.validateForSave(current)
        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    fieldErrors = errors,
                    errorRes = R.string.workflow_validation_failed,
                )
            }
            return
        }
        presetController.saveNewPreset(name)
    }

    fun renameActivePreset(newName: String) = presetController.renameActivePreset(newName)

    fun renamePreset(presetId: String, newName: String) =
        presetController.renamePreset(presetId, newName)

    fun deleteActivePreset() = presetController.deleteActivePreset()

    fun deletePreset(presetId: String) = presetController.deletePreset(presetId)

    fun clearPresetNotice() = presetController.clearPresetNotice()

    /**
     * 新增或更新提示词标签组。名称不带 `#`，在提示词文本中以 `#名称` 引用。
     * 标签组随工作流模板持久化，因此这里立即写盘，避免只存在于弹窗内存中。
     */
    fun addManualCandidate(
        nodeId: String,
        inputName: String,
        label: String,
        type: ParameterType,
        group: ParameterGroup,
        value: String,
    ) {
        val current = _uiState.value.template ?: return
        if (nodeId.isBlank() || inputName.isBlank() || label.isBlank()) {
            _uiState.update { it.copy(errorRes = R.string.workflow_manual_binding_required) }
            return
        }
        viewModelScope.launch {
            repository.addManualCandidate(
                templateId = current.id,
                nodeId = nodeId,
                inputName = inputName,
                label = label,
                type = type,
                group = group,
                value = value,
            ).onSuccess { updated ->
                _uiState.update { state ->
                    val currentCandidates = state.template?.candidates.orEmpty()
                    val mergedCandidates = updated.candidates.map { candidate ->
                        val existing = currentCandidates.firstOrNull { it.id == candidate.id }
                        if (existing != null &&
                            WorkflowCandidateSafety.canReuseValue(existing, candidate)
                        ) {
                            candidate.copy(value = existing.value, selected = existing.selected)
                        } else {
                            candidate
                        }
                    }
                    state.copy(
                        template = WorkflowModelOptionsPolicy.preserveOptions(
                            previous = state.template,
                            incoming = updated.copy(candidates = mergedCandidates),
                        ),
                        errorRes = null,
                    )
                }
                modelOptionsController.refresh()
            }.onFailure {
                _uiState.update {
                    it.copy(errorRes = R.string.workflow_manual_binding_failed)
                }
            }
        }
    }

    fun savePromptTagGroup(
        editingId: String?,
        name: String,
        tags: List<String>,
    ) {
        viewModelScope.launch {
            promptTagGroupRepository.saveGroup(id = editingId, name = name, tags = tags)
                .onSuccess {
                    _uiState.update { it.copy(errorRes = null) }
                }
                .onFailure {
                    _uiState.update { it.copy(errorRes = R.string.workflow_error_generic) }
                }
        }
    }

    fun deletePromptTagGroup(id: String) {
        viewModelScope.launch {
            promptTagGroupRepository.deleteGroup(id)
                .onSuccess {
                    _uiState.update { it.copy(errorRes = null) }
                }
                .onFailure {
                    _uiState.update { it.copy(errorRes = R.string.workflow_error_generic) }
                }
        }
    }

    private val nodeInstallController = WorkflowNodeInstallController(
        templateId = templateId,
        state = _uiState,
        nodeState = _nodeInstallState,
        repository = repository,
        nodeInstallRepository = nodeInstallRepository,
        compatibilityFresh = { compatibilityFresh },
        scope = viewModelScope,
    )

    fun openNodeInstall() = nodeInstallController.openNodeInstall()

    fun dismissNodeInstall() = nodeInstallController.dismissNodeInstall()

    fun setRestartAfterInstall(value: Boolean) = nodeInstallController.setRestartAfterInstall(value)

    fun confirmNodeInstall() = nodeInstallController.confirmNodeInstall()

    fun recheckNodeInstall() = nodeInstallController.recheckNodeInstall()

    fun repairTemplate() {
        val state = _uiState.value
        if (state.repairing) return
        val template = state.template ?: return
        _uiState.update { it.copy(repairing = true, repairError = null) }
        viewModelScope.launch {
            repository.repairTemplate(template.id)
                .onSuccess { repaired ->
                    _uiState.update {
                        it.copy(
                            template = WorkflowModelOptionsPolicy.preserveOptions(
                                previous = it.template,
                                incoming = repaired,
                            ),
                            dirty = false,
                            repairing = false,
                            repairError = null,
                        )
                    }
                    modelOptionsController.refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            repairing = false,
                            repairError = error.toWorkflowMessage(
                                NekoMessageKey.WORKFLOW_REPAIR_FAILED,
                            ),
                        )
                    }
                }
        }
    }

    fun save(onSaved: (() -> Unit)? = null) {
        val current = _uiState.value.template ?: return
        if (_uiState.value.saving) return
        val errors = WorkflowParameterValidator.validateForSave(current)
        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    fieldErrors = errors,
                    errorRes = R.string.workflow_validation_failed,
                )
            }
            return
        }
        val activeId = current.activePresetId
        val activePresetName = current.presets.firstOrNull { it.id == activeId }?.name
        val templateToSave = if (activeId != null) {
            val freshEntries = WorkflowPresetMatcher.buildEntries(current.candidates)
            current.copy(
                presets = current.presets.map { preset ->
                    if (preset.id == activeId) {
                        preset.copy(
                            entries = freshEntries,
                            dynamicLoras = current.dynamicLoras,
                            dynamicReferenceImage = current.dynamicReferenceImage,
                            updatedAt = System.currentTimeMillis(),
                        )
                    } else {
                        preset
                    }
                },
            )
        } else {
            current
        }
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true, errorRes = null) }
            val result = runCatching { repository.updateTemplate(templateToSave) }
            _uiState.update {
                it.copy(
                    template = if (result.isSuccess) templateToSave else it.template,
                    saving = false,
                    dirty = result.isFailure,
                    saved = result.isSuccess && activePresetName == null,
                    savedNotice = result.isSuccess && activePresetName == null,
                    presetNotice = if (result.isSuccess && activePresetName != null) {
                        PresetNotice.Updated(activePresetName)
                    } else {
                        it.presetNotice
                    },
                    errorRes = if (result.isFailure) R.string.workflow_error_generic else null,
                )
            }
            if (result.isSuccess) {
                onSaved?.invoke()
            }
        }
    }

    /** 返回键/顶部返回箭头询问：当前模板是否仍有后台提交在运行。 */
    fun hasActiveSubmission(): Boolean =
        operationCenter.stateFor(templateId)?.status == OperationStatus.RUNNING

    fun submit() {
        val state = _uiState.value
        val template = state.template ?: return
        if (state.submitting) return

        val errors = WorkflowParameterValidator.validateForSubmit(template)
        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    fieldErrors = errors,
                    submitError = SubmitErrorUi(
                        messageRes = R.string.workflow_validation_failed,
                    ),
                )
            }
            return
        }

        val totalRuns = state.batchCount.coerceIn(1, 16)
        val strategy = state.seedStrategy
        val started = operationCenter.start(template, totalRuns, strategy, ownedByDetail = true)
        started.onFailure { error ->
            _uiState.update {
                it.copy(
                    submitError = SubmitErrorUi(
                        message = error.toWorkflowMessage(NekoMessageKey.OPERATION_START_FAILED),
                    ),
                )
            }
        }.onSuccess { operationId ->
            activeOperationId = operationId
            _uiState.update {
                it.copy(
                    submitting = true,
                    fieldErrors = emptyMap(),
                    submitError = null,
                    submission = null,
                )
            }
            operationCenter.stateFor(templateId)
                ?.takeIf { it.operationId == operationId }
                ?.let { operation ->
                    applyOperationState(operation)
                    if (operation.isTerminal) {
                        operationCenter.acknowledge(operation.operationId)
                        activeOperationId = null
                    }
                }
        }
    }

    override fun onCleared() {
        activeOperationId?.let(operationCenter::releaseDetailOwner)
        super.onCleared()
    }

    private fun applyOperationState(operation: SubmissionOperationState) {
        var needsCompatibilityRefresh = false
        _uiState.update { current ->
            val mapped = WorkflowDetailOperationPolicy.apply(current, operation)
            needsCompatibilityRefresh = mapped.refreshCompatibility
            mapped.state
        }
        if (needsCompatibilityRefresh) {
            _uiState.value.template?.let(::refreshCompatibility)
        }
    }

    companion object {
        private const val INITIAL_SETTLE_DELAY_MS = 250L

        fun factory(
            container: AppContainer,
            templateId: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                WorkflowDetailViewModel(
                    templateId = templateId,
                    repository = container.workflowRepository,
                    promptTagGroupRepository = container.promptTagGroupRepository,
                    operationCenter = container.operationCenter,
                    modelsRepository = container.modelsRepository,
                    taskManager = container.taskManager,
                    pendingRefillStore = container.pendingWorkflowRefillStore,
                    nodeInstallRepository = container.nodeInstallRepository,
                    maskExportScope = container.operationScope,
                    activeServerBaseUrl = container.serverConfigStore.config
                        .map { config ->
                            config?.let { ServerEndpointValidator.parse(it).getOrNull()?.baseUrl }
                        }
                        .distinctUntilChanged(),
                )
            }
        }
    }
}
