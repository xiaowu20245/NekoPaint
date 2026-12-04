package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraAction
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraEditorPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * LoRA 编辑动作统一入口。
 *
 * 适配层只改现有输入值（例如 WeiLin 的 lora_str、rgthree 的槽位），
 * 不插入、删除或重接节点，保持 D-031 的只读节点图约束。
 */
internal class WorkflowLoraController(
    private val state: MutableStateFlow<WorkflowDetailUiState>,
) {

    fun apply(sectionId: String, action: LoraAction) {
        val template = state.value.template ?: return
        if (sectionId.startsWith("${LoraEditorPolicy.DYNAMIC_LORA_ADAPTER_ID}:")) {
            val updatedDynamic = LoraEditorPolicy.applyDynamic(template.dynamicLoras, action) ?: return
            state.update { current ->
                current.copy(
                    template = template.copy(dynamicLoras = updatedDynamic),
                    dirty = true,
                    saved = false,
                    submission = null,
                    submitError = null,
                )
            }
            return
        }
        val updated = LoraEditorPolicy.apply(template.candidates, sectionId, action) ?: return
        val changedIds = template.candidates
            .zip(updated)
            .filter { (old, new) -> old.value != new.value }
            .mapTo(mutableSetOf()) { (old, _) -> old.id }
        state.update { current ->
            current.copy(
                template = template.copy(candidates = updated),
                dirty = true,
                saved = false,
                fieldErrors = current.fieldErrors - changedIds,
                submission = null,
                submitError = null,
            )
        }
    }
}
