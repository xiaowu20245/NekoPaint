package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.data.repository.PendingWorkflowRefill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/**
 * 动态参考图（色块 / 底图重绘）状态管理，不改写原始 `api.json`。
 */
internal class WorkflowReferenceController(
    private val state: MutableStateFlow<WorkflowDetailUiState>,
) {

    fun add() {
        updateConfig { current -> current ?: DynamicReferenceImageConfig() }
    }

    fun remove() {
        updateConfig { null }
    }

    fun setEnabled(enabled: Boolean) {
        updateConfig { current ->
            (current ?: DynamicReferenceImageConfig()).copy(enabled = enabled)
        }
    }

    fun setDenoise(denoise: Double) {
        if (!denoise.isFinite()) return
        val clamped = ((denoise.coerceIn(0.05, 1.0)) * 100.0).roundToInt() / 100.0
        updateConfig { current ->
            (current ?: DynamicReferenceImageConfig()).copy(denoise = clamped)
        }
    }

    fun clearImage() {
        updateConfig { current -> current?.copy(image = "") }
    }

    private fun updateConfig(
        transform: (DynamicReferenceImageConfig?) -> DynamicReferenceImageConfig?,
    ) {
        state.update { current ->
            val template = current.template ?: return@update current
            if (template.compatibility?.dynamicReferenceTarget == null) return@update current
            val next = transform(template.dynamicReferenceImage)
            if (next == template.dynamicReferenceImage) return@update current
            current.copy(
                template = template.copy(dynamicReferenceImage = next),
                dirty = true,
                saved = false,
                fieldErrors = current.fieldErrors - DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID,
                submission = null,
                submitError = null,
            )
        }
    }
}

internal fun applyPendingRefillToTemplate(
    loaded: WorkflowTemplate,
    refill: PendingWorkflowRefill,
    pendingImageTargetId: String?,
): WorkflowTemplate = loaded.copy(
    candidates = loaded.candidates.map { candidate ->
        val value = refill.values[candidate.id]
        when {
            value != null && !candidate.readOnly ->
                candidate.copy(value = value, selected = true)

            candidate.id == pendingImageTargetId && !candidate.readOnly ->
                candidate.copy(selected = true)

            else -> candidate
        }
    },
    dynamicLoras = if (refill.dynamicLoras.isNotEmpty() || loaded.compatibility?.dynamicLoraTarget != null) {
        refill.dynamicLoras
    } else {
        loaded.dynamicLoras
    },
    dynamicReferenceImage = if (
        refill.referencePatch != null &&
        loaded.compatibility?.dynamicReferenceTarget != null
    ) {
        refill.referencePatch.value
    } else {
        loaded.dynamicReferenceImage
    },
    // 历史参数/图片发送是临时回填，不应继续显示为某个已保存预设。
    activePresetId = null,
)
