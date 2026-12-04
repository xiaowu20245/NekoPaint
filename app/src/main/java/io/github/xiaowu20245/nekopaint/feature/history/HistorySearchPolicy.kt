package io.github.xiaowu20245.nekopaint.feature.history

import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import io.github.xiaowu20245.nekopaint.core.model.workflow.TaskRecord

/**
 * 历史页筛选芯片与多关键词搜索联合过滤。
 *
 * 多词以空白分隔且按 AND 匹配；任一词可命中工作流名、提示词、模型、采样器、种子或文件名。
 */
object HistorySearchPolicy {

    fun filterEntries(
        entries: List<HistoryEntry>,
        tasksById: Map<String, TaskRecord>,
        filter: HistoryFilter,
        favoriteIds: Set<String>,
        query: String,
    ): List<HistoryEntry> {
        val filterMatched = when (filter) {
            HistoryFilter.ALL -> entries
            HistoryFilter.OUTPUTS -> entries.filter { entry ->
                entry.images.any { it.type == "output" }
            }
            HistoryFilter.TEMP -> entries.filter { entry ->
                entry.images.any { it.type == "temp" }
            }
            HistoryFilter.FAVORITES -> entries.filter { entry ->
                entry.promptId in favoriteIds
            }
        }
        val tokens = query.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return filterMatched
        return filterMatched.filter { entry ->
            matchesTokens(entry, tasksById[entry.promptId], tokens)
        }
    }

    private fun matchesTokens(
        entry: HistoryEntry,
        task: TaskRecord?,
        tokens: List<String>,
    ): Boolean {
        val metadata = HistoryMetadataExtractor.extract(task, entry)
        val haystacks = buildList {
            add(entry.promptId)
            task?.templateName?.let(::add)
            metadata.prompt?.let(::add)
            metadata.model?.let(::add)
            metadata.samplerText?.let(::add)
            metadata.seed?.let(::add)
            entry.images.forEach { image -> add(image.filename) }
            task?.values?.values?.forEach(::add)
        }
        return tokens.all { token ->
            haystacks.any { field -> field.contains(token, ignoreCase = true) }
        }
    }
}
