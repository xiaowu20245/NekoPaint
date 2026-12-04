package io.github.xiaowu20245.nekopaint.core.workflow

/**
 * 提示词联想的子串索引。
 *
 * 按 tag/中文/alias 中出现过的所有字符分桶，保留完整 contains 召回，
 * 又避免每次输入都全量扫描；空输入返回空列表，[search] 上限 50，[searchAll] 返回全部匹配项供滚动列表展示。
 */
class PromptLexiconIndex(
    suggestions: List<PromptTagSuggestion>,
) {

    // 按“所有出现过的字符”分桶，既保留 contains 召回，又避免每次全量扫描。
    private val buckets: Map<Char, List<PromptTagSuggestion>> = buildMap<Char, MutableList<PromptTagSuggestion>> {
        suggestions.forEach { suggestion ->
            val keys = buildSet {
                suggestion.tag.lowercase().forEach(::add)
                suggestion.zh.lowercase().forEach(::add)
                suggestion.aliases.forEach { alias ->
                    alias.lowercase().forEach(::add)
                }
            }
            keys.forEach { key -> getOrPut(key) { mutableListOf() }.add(suggestion) }
        }
    }

    fun search(query: String, limit: Int = DEFAULT_LIMIT): List<PromptTagSuggestion> =
        matchAll(query).take(limit.coerceIn(1, MAX_LIMIT))

    fun searchAll(query: String): List<PromptTagSuggestion> = matchAll(query)

    private fun matchAll(query: String): List<PromptTagSuggestion> {
        val keyword = query.trim().lowercase()
        if (keyword.isEmpty()) return emptyList()
        val candidates = buckets[keyword.first()].orEmpty()
        val exactMatches = mutableListOf<PromptTagSuggestion>()
        val prefixMatches = mutableListOf<PromptTagSuggestion>()
        val containsMatches = mutableListOf<PromptTagSuggestion>()
        candidates.forEach { suggestion ->
            val tagLower = suggestion.tag.lowercase()
            val zhLower = suggestion.zh.lowercase()
            val aliases = suggestion.aliases
            when {
                tagLower == keyword ||
                    zhLower == keyword ||
                    aliases.any { it.equals(keyword, ignoreCase = true) } -> {
                    exactMatches.add(suggestion)
                }
                tagLower.startsWith(keyword) ||
                    zhLower.startsWith(keyword) ||
                    aliases.any { it.startsWith(keyword, ignoreCase = true) } -> {
                    prefixMatches.add(suggestion)
                }
                tagLower.contains(keyword) ||
                    zhLower.contains(keyword) ||
                    aliases.any { it.contains(keyword, ignoreCase = true) } -> {
                    containsMatches.add(suggestion)
                }
            }
        }
        return exactMatches + prefixMatches + containsMatches
    }

    companion object {
        const val DEFAULT_LIMIT = 8
        const val MAX_LIMIT = 50
    }
}
