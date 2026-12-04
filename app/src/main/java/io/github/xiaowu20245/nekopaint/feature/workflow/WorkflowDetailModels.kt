package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.annotation.StringRes
import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import io.github.xiaowu20245.nekopaint.core.model.workflow.NodeInstallPlan
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.SeedStrategy
import io.github.xiaowu20245.nekopaint.core.model.workflow.ServerBinding
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.data.repository.NodeErrorInfo
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowSubmitResult

sealed interface FieldError {
    data class Local(@param:StringRes val messageRes: Int) : FieldError
    data class Server(val message: String) : FieldError
}

data class BatchSubmitStats(
    val success: Int,
    val failed: Int,
    val unknown: Int,
    val skipped: Int,
    val unknownOutcome: Boolean = false,
)

data class SubmitErrorUi(
    @param:StringRes val messageRes: Int? = null,
    val message: NekoMessage? = null,
    val extraMessages: List<NekoMessage> = emptyList(),
    val nodeErrors: List<NodeErrorInfo> = emptyList(),
    val batchStats: BatchSubmitStats? = null,
)

sealed interface PresetNotice {
    data class Saved(val name: String) : PresetNotice
    data class Updated(val name: String) : PresetNotice
    data object Deleted : PresetNotice
}

data class WorkflowDetailUiState(
    val loading: Boolean = true,
    val template: WorkflowTemplate? = null,
    val advanced: Boolean = false,
    val editing: Boolean = false,
    val editSnapshotIds: Set<String> = emptySet(),
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    /** 仅显式“保存配置”成功时置 true，用于一次性 Snackbar。 */
    val savedNotice: Boolean = false,
    val submitting: Boolean = false,
    val batchCount: Int = 1,
    val seedStrategy: SeedStrategy = SeedStrategy.RANDOM,
    val submittedBatchCount: Int = 1,
    val presetNotice: PresetNotice? = null,
    val fieldErrors: Map<String, FieldError> = emptyMap(),
    val submitError: SubmitErrorUi? = null,
    val submission: WorkflowSubmitResult.Success? = null,
    val uploadingCandidateId: String? = null,
    val uploadedImageName: String? = null,
    val uploadedImageSources: List<HistoryImage> = emptyList(),
    val imageUploadError: NekoMessage? = null,
    val serverBaseUrl: String? = null,
    val rawJsonVisible: Boolean = false,
    val rawJson: String? = null,
    val checkingNodes: Boolean = false,
    val refreshingModels: Boolean = false,
    val repairing: Boolean = false,
    val repairError: NekoMessage? = null,
    val dynamicLoraOptions: List<String> = emptyList(),
    val dynamicLoraOptionsSource: String? = null,
    @param:StringRes val errorRes: Int? = null,
) {
    val visibleCandidates: List<ParameterCandidate>
        get() = template?.let { current ->
            when {
                advanced -> current.candidates
                editing -> current.candidates.filter { it.id in editSnapshotIds }
                else -> current.selectedCandidates
            }
        }.orEmpty()
}

data class MaskExportState(
    val rendering: Boolean = false,
    val uploading: Boolean = false,
    val error: NekoMessage? = null,
    val success: Boolean = false,
) {
    val busy: Boolean
        get() = rendering || uploading
}

data class NodeInstallUiState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val plan: NodeInstallPlan? = null,
    val binding: ServerBinding? = null,
    val error: NekoMessage? = null,
    val installing: Boolean = false,
    val progress: String? = null,
    val restartAfterInstall: Boolean = true,
    val result: String? = null,
    val remainingMissing: List<String> = emptyList(),
)

/** install 后 plan 会被清空，recheck 必须使用安装时保存的 binding。 */
internal fun NodeInstallUiState.recheckBinding(): ServerBinding? = binding ?: plan?.binding
