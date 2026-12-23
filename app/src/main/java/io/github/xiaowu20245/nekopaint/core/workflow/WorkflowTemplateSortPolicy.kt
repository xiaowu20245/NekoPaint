package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate

/**
 * 工作流列表排序策略：置顶优先，其次按最近使用时间倒序（未用过按导入时间兜底）。
 */
object WorkflowTemplateSortPolicy {

    private val comparator = compareByDescending<WorkflowTemplate> { it.pinned }
        .thenByDescending { it.effectiveLastUsedAt }
        .thenByDescending { it.importedAt }
        .thenBy { it.name.lowercase() }

    fun sort(templates: List<WorkflowTemplate>): List<WorkflowTemplate> =
        templates.sortedWith(comparator)
}
