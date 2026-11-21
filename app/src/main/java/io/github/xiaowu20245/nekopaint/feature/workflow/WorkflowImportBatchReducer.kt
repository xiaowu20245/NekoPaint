package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowImportResult

/** 批量导入的汇总；重复项在用户选择覆盖/副本后才会从 [duplicates] 转入 [imported]。 */
data class WorkflowImportSummary(
    val imported: Int = 0,
    val duplicates: Int = 0,
    val uiFormat: Int = 0,
    val failed: Int = 0,
)

/** 保留重复结果与来源（Uri）的对应关系，供批量重复弹窗解析后重新导入。 */
data class DuplicateImportSource<T>(
    val source: T,
    val duplicate: WorkflowImportResult.Duplicate,
)

/**
 * 批量导入的纯状态机：把“逐文件结果”折叠为汇总、待处理重复和首个错误。
 * ViewModel 只负责 Uri 与 repository 调用，便于在 JVM 单测中覆盖所有分支。
 */
data class WorkflowImportBatchState<T>(
    val summary: WorkflowImportSummary = WorkflowImportSummary(),
    val duplicates: List<DuplicateImportSource<T>> = emptyList(),
    val firstError: NekoMessage? = null,
) {

    fun record(source: T, result: WorkflowImportResult): WorkflowImportBatchState<T> =
        when (result) {
            is WorkflowImportResult.Success -> copy(
                summary = summary.copy(imported = summary.imported + 1),
            )

            is WorkflowImportResult.Duplicate -> copy(
                summary = summary.copy(duplicates = summary.duplicates + 1),
                duplicates = duplicates + DuplicateImportSource(source, result),
            )

            WorkflowImportResult.UiFormat -> copy(
                summary = summary.copy(uiFormat = summary.uiFormat + 1),
            )

            is WorkflowImportResult.Error -> copy(
                summary = summary.copy(failed = summary.failed + 1),
                firstError = firstError ?: result.message,
            )
        }

    /**
     * 按用户选择的覆盖/副本策略重新导入待处理重复项。
     *
     * [results] 与 [duplicates] 按顺序一一对应；缺失的结果按失败处理，避免静默丢文件。
     * 带策略后仍返回 Duplicate 属于异常情况，也计入失败而不是再次弹出重复确认。
     */
    fun resolveDuplicates(results: List<WorkflowImportResult>): WorkflowImportBatchState<T> {
        val missing = (duplicates.size - results.size).coerceAtLeast(0)
        var resolved = copy(
            summary = summary.copy(
                duplicates = 0,
                failed = summary.failed + missing,
            ),
            duplicates = emptyList(),
        )
        results.take(duplicates.size).forEach { result ->
            resolved = resolved.recordResolved(result)
        }
        return resolved
    }

    /** 用户取消批量重复处理：保留重复计数，只清空待处理列表。 */
    fun skipDuplicates(): WorkflowImportBatchState<T> = copy(duplicates = emptyList())

    private fun recordResolved(result: WorkflowImportResult): WorkflowImportBatchState<T> =
        when (result) {
            is WorkflowImportResult.Success -> copy(
                summary = summary.copy(imported = summary.imported + 1),
            )

            is WorkflowImportResult.Duplicate -> copy(
                summary = summary.copy(failed = summary.failed + 1),
            )

            WorkflowImportResult.UiFormat -> copy(
                summary = summary.copy(uiFormat = summary.uiFormat + 1),
            )

            is WorkflowImportResult.Error -> copy(
                summary = summary.copy(failed = summary.failed + 1),
                firstError = firstError ?: result.message,
            )
        }
}

/** 只有“单选且成功”才自动进入详情；多选批量导入始终留在列表页。 */
internal fun autoOpenImportedTemplateId(
    selectionCount: Int,
    result: WorkflowImportResult,
): String? = if (selectionCount == 1 && result is WorkflowImportResult.Success) {
    result.template.id
} else {
    null
}
