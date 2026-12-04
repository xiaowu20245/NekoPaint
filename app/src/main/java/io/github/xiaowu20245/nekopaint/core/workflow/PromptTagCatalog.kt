package io.github.xiaowu20245.nekopaint.core.workflow

/**
 * 提示词编辑器的本地联想词库。
 *
 * 只负责编辑体验与中文提示；标签组仍是用户数据，按工作流持久化。
 */
data class PromptTagSuggestion(
    val tag: String,
    val zh: String,
    val aliases: List<String> = emptyList(),
)

data class CustomPromptTag(
    val tag: String,
    val zh: String = "",
    val aliases: List<String> = emptyList(),
)

private const val MAX_CUSTOM_ALIAS_ITEMS = 12
private val customAliasSplitter = Regex("[,，、;；\\n]+")

/**
 * 解析用户输入的搜索别名字符串。
 *
 * 仅按中英文逗号、顿号、分号或换行拆词，保留英文短语内部空格；并去除与中文主释义重复的项。
 */
fun parseCustomAliases(raw: String, excludeZh: String = ""): List<String> {
    val excluded = excludeZh.trim()
    return raw.split(customAliasSplitter)
        .map { it.trim() }
        .filter { token ->
            token.isNotBlank() && (excluded.isEmpty() || !token.equals(excluded, ignoreCase = true))
        }
        .distinctBy { it.lowercase() }
        .take(MAX_CUSTOM_ALIAS_ITEMS)
}

object PromptTagCatalog {

    val builtInSuggestions: List<PromptTagSuggestion> = listOf(
        PromptTagSuggestion("masterpiece", "杰作", listOf("画质", "高质量")),
        PromptTagSuggestion("best quality", "最佳质量", listOf("画质")),
        PromptTagSuggestion("very aesthetic", "高美感", listOf("美感")),
        PromptTagSuggestion("absurdres", "极高分辨率", listOf("分辨率")),
        PromptTagSuggestion("1girl", "1个女孩", listOf("女孩", "单人")),
        PromptTagSuggestion("1boy", "1个男孩", listOf("男孩")),
        PromptTagSuggestion("solo", "单人"),
        PromptTagSuggestion("silver hair", "银发", listOf("白发")),
        PromptTagSuggestion("long hair", "长发"),
        PromptTagSuggestion("short hair", "短发"),
        PromptTagSuggestion("red eyes", "红瞳", listOf("红眼")),
        PromptTagSuggestion("fox ears", "狐狸耳朵", listOf("兽耳", "狐耳")),
        PromptTagSuggestion("fox tail", "狐狸尾巴", listOf("尾巴")),
        PromptTagSuggestion("kemomimi-chan \\(naga u\\)", "兽耳酱", listOf("kemomimi")),
        PromptTagSuggestion("white thighhighs", "白色过膝袜", listOf("白丝")),
        PromptTagSuggestion("dress", "连衣裙"),
        PromptTagSuggestion("school uniform", "校服"),
        PromptTagSuggestion("sitting", "坐姿"),
        PromptTagSuggestion("standing", "站姿"),
        PromptTagSuggestion("looking at viewer", "看向镜头"),
        PromptTagSuggestion("smile", "微笑"),
        PromptTagSuggestion("cherry blossoms", "樱花"),
        PromptTagSuggestion("shrine", "神社"),
        PromptTagSuggestion("cinematic lighting", "电影感光影", listOf("电影光")),
        PromptTagSuggestion("soft lighting", "柔和光影", listOf("柔光")),
        PromptTagSuggestion("detailed eyes", "精细眼睛"),
        PromptTagSuggestion("depth of field", "景深"),
        PromptTagSuggestion("from above", "俯视"),
        PromptTagSuggestion("from below", "仰视"),
        PromptTagSuggestion("original", "原创"),
    )

    /** 外部导入词与自定义覆盖层；由 PromptLexiconRepository 在启动、导入和编辑后写入。 */
    @Volatile
    private var mergedSuggestions: List<PromptTagSuggestion> = builtInSuggestions

    @Volatile
    private var externalSuggestions: List<PromptTagSuggestion> = emptyList()

    @Volatile
    private var customSuggestions: List<PromptTagSuggestion> = emptyList()

    @Volatile
    private var searchIndex = PromptLexiconIndex(builtInSuggestions)

    val suggestions: List<PromptTagSuggestion>
        get() = mergedSuggestions

    val builtInCount: Int
        get() = builtInSuggestions.size

    val externalCount: Int
        get() = externalSuggestions.size

    val customCount: Int
        get() = customSuggestions.size

    @Synchronized
    fun setExternalSuggestions(external: List<PromptTagSuggestion>) {
        setOverlaySuggestions(external = external, custom = customSuggestions)
    }

    /**
     * 按 `自定义 > 内置 > 外部` 优先级重建词库联想与中文释义索引。
     *
     * 自定义条目的中文留空时自动沿用底层（内置/外部）释义，搜索别名与底层合并，
     * 便于用户在不丢失原有词条信息的前提下微调翻译或补充中文别名。
     */
    @Synchronized
    fun setOverlaySuggestions(
        external: List<PromptTagSuggestion>,
        custom: List<PromptTagSuggestion>,
    ) {
        externalSuggestions = external
        customSuggestions = custom
        val baseMap = LinkedHashMap<String, PromptTagSuggestion>()
        builtInSuggestions.forEach { entry ->
            baseMap.putIfAbsent(entry.tag.lowercase(), entry)
        }
        external.forEach { entry ->
            val key = entry.tag.lowercase()
            if (key !in baseMap) {
                baseMap[key] = entry
            }
        }

        val uniqueCustom = custom.distinctBy { it.tag.lowercase() }
        val customKeys = uniqueCustom.mapTo(HashSet()) { it.tag.lowercase() }
        val customMerged = uniqueCustom.map { entry ->
            val base = baseMap[entry.tag.lowercase()]
            val effectiveZh = entry.zh.trim().ifBlank { base?.zh.orEmpty() }
            val effectiveAliases = (entry.aliases + base?.aliases.orEmpty())
                .map { it.trim() }
                .filter { alias ->
                    alias.isNotBlank() &&
                        (effectiveZh.isEmpty() || !alias.equals(effectiveZh, ignoreCase = true))
                }
                .distinctBy { it.lowercase() }
            PromptTagSuggestion(
                tag = entry.tag,
                zh = effectiveZh,
                aliases = effectiveAliases,
            )
        }

        mergedSuggestions = customMerged + baseMap.values.filter {
            it.tag.lowercase() !in customKeys
        }
        searchIndex = PromptLexiconIndex(mergedSuggestions)
    }

    /** 查找底层（内置或外部）词条，用于识别自定义标签是否在覆盖已有词条。 */
    fun findBaseSuggestion(tag: String): PromptTagSuggestion? {
        val trimmed = tag.trim()
        if (trimmed.isBlank()) return null
        return builtInSuggestions.firstOrNull { it.tag.equals(trimmed, ignoreCase = true) }
            ?: externalSuggestions.firstOrNull { it.tag.equals(trimmed, ignoreCase = true) }
    }

    fun search(query: String, limit: Int = PromptLexiconIndex.DEFAULT_LIMIT): List<PromptTagSuggestion> =
        searchIndex.search(query, limit)

    fun searchAll(query: String): List<PromptTagSuggestion> =
        searchIndex.searchAll(query)

    fun zhFor(tag: String): String? =
        suggestions.firstOrNull { it.tag.equals(tag.trim(), ignoreCase = true) }
            ?.zh
            ?.takeIf { it.isNotBlank() }

    /**
     * 本地词库中文/别名 -> 英文 tag。全部词条命中才返回，否则交给 AI 兜底。
     */
    fun translateChinese(input: String): String? {
        val parts = input.split(Regex("[,，、\\s]+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (parts.isEmpty()) return null
        val mapped = parts.map { part ->
            suggestions.firstOrNull { suggestion ->
                suggestion.zh == part ||
                    suggestion.aliases.any { alias -> alias == part }
            }?.tag
        }
        if (mapped.any { it == null }) return null
        return mapped.filterNotNull().joinToString(", ")
    }
}
