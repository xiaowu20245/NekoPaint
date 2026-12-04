package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicLoraItem
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferencePatch
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryImage
import java.util.concurrent.ConcurrentHashMap

data class PendingWorkflowRefill(
    val values: Map<String, String> = emptyMap(),
    val dynamicLoras: List<DynamicLoraItem> = emptyList(),
    val referencePatch: DynamicReferencePatch? = null,
    val pendingImage: HistoryImage? = null,
    val targetImageCandidateId: String? = null,
)

/**
 * 历史页“回填至工作流 / 发送图片至工作流”的一次性中转。
 *
 * 只把历史参数或目标图片带入详情页供用户确认，不直接覆盖已保存模板；
 * 用户在工作流详情页主动保存后才会真正落盘。
 */
class PendingWorkflowRefillStore {

    private val pending = ConcurrentHashMap<String, PendingWorkflowRefill>()

    fun put(
        templateId: String,
        values: Map<String, String>,
        dynamicLoras: List<DynamicLoraItem> = emptyList(),
        referencePatch: DynamicReferencePatch? = null,
    ) {
        if (templateId.isBlank() || (values.isEmpty() && dynamicLoras.isEmpty() && referencePatch == null)) return
        pending[templateId] = PendingWorkflowRefill(
            values = values.toMap(),
            dynamicLoras = dynamicLoras.toList(),
            referencePatch = referencePatch,
        )
    }

    fun putImageSend(
        templateId: String,
        image: HistoryImage,
        candidateId: String? = null,
    ) {
        if (templateId.isBlank() || image.url.isNullOrBlank()) return
        pending[templateId] = PendingWorkflowRefill(
            pendingImage = image,
            targetImageCandidateId = candidateId,
        )
    }

    fun consume(templateId: String): Map<String, String>? =
        consumeRefill(templateId)?.values

    fun consumeRefill(templateId: String): PendingWorkflowRefill? =
        pending.remove(templateId)
}
