package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowCapability
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowMode
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate

data class ImageWorkflowTarget(
    val template: WorkflowTemplate,
    val candidateId: String,
    val slotLabel: String,
)

/**
 * 为历史生成图匹配并排序支持图片输入的工作流目标。
 */
object WorkflowImageSendPolicy {

    fun pickDefaultImageCandidate(template: WorkflowTemplate): ParameterCandidate? {
        val imageCandidates = template.candidates.filter {
            !it.readOnly && it.type == ParameterType.IMAGE
        }
        if (imageCandidates.isEmpty()) return null
        val maskNodeIds = template.compatibility
            ?.maskSlots
            ?.map { it.nodeId }
            ?.toSet()
            .orEmpty()
        val nonMaskCandidates = imageCandidates.filterNot { it.nodeId in maskNodeIds }
        val imageSlots = template.compatibility?.imageSlots.orEmpty()
        for (slot in imageSlots) {
            if (slot.nodeId in maskNodeIds) continue
            val matched = nonMaskCandidates.firstOrNull {
                it.nodeId == slot.nodeId && it.inputName == slot.inputName
            } ?: nonMaskCandidates.firstOrNull { it.nodeId == slot.nodeId }
            if (matched != null) return matched
        }
        return nonMaskCandidates.firstOrNull() ?: imageCandidates.first()
    }

    fun findCompatibleTargets(templates: List<WorkflowTemplate>): List<ImageWorkflowTarget> =
        templates
            .asSequence()
            .filterNot { it.repairRequired }
            .mapNotNull { template ->
                val candidate = pickDefaultImageCandidate(template) ?: return@mapNotNull null
                ImageWorkflowTarget(
                    template = template,
                    candidateId = candidate.id,
                    slotLabel = candidate.label,
                )
            }
            .sortedWith(
                compareBy<ImageWorkflowTarget> { priorityRank(it.template) }
                    .thenByDescending { it.template.importedAt },
            )
            .toList()

    private fun priorityRank(template: WorkflowTemplate): Int {
        val compat = template.compatibility
        val mode = compat?.mode
        val capabilities = compat?.capabilities.orEmpty()
        return when {
            mode == WorkflowMode.IMAGE_TO_IMAGE ||
                mode == WorkflowMode.MASK_INPAINT ||
                mode == WorkflowMode.AUTO_DETAIL ||
                WorkflowCapability.UPSCALE in capabilities -> 0

            WorkflowCapability.CONTROL_NET in capabilities ||
                mode == WorkflowMode.VIDEO -> 1

            else -> 2
        }
    }
}
