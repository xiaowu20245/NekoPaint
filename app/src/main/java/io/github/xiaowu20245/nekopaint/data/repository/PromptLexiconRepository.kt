package io.github.xiaowu20245.nekopaint.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.xiaowu20245.nekopaint.core.common.AtomicFileWriter
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.workflow.CustomPromptTag
import io.github.xiaowu20245.nekopaint.core.workflow.PromptLexiconEntry
import io.github.xiaowu20245.nekopaint.core.workflow.PromptLexiconParser
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class PromptLexiconState(
    val externalCount: Int = 0,
    val customCount: Int = 0,
    val customTags: List<CustomPromptTag> = emptyList(),
    val fileName: String = "",
    val importedAt: Long = 0L,
) {
    val hasExternal: Boolean
        get() = externalCount > 0

    val totalCount: Int
        get() = PromptTagCatalog.builtInCount + externalCount + customCount
}

data class PromptImportResult(
    val fileName: String,
    val addedCount: Int,
)

/**
 * 外部词库与用户自定义标签的本地持久化与应用。
 *
 * 保存在应用私有目录下的 JSON，启动时加载并写入 PromptTagCatalog；
 * 导入/清空外部词表或编辑自定义标签后立即刷新覆盖层，无需重启应用。
 */
class PromptLexiconRepository private constructor(
    private val appContext: Context?,
    filesDir: File,
    private val json: Json,
) {

    constructor(
        context: Context,
        json: Json,
    ) : this(
        appContext = context.applicationContext,
        filesDir = context.applicationContext.filesDir,
        json = json,
    )

    internal constructor(
        filesDir: File,
        json: Json,
    ) : this(
        appContext = null,
        filesDir = filesDir,
        json = json,
    )

    private val file = File(filesDir, "prompt_lexicon/external_lexicon.json")
    private val mutex = Mutex()
    private var stored = StoredLexicon()

    private val _state = MutableStateFlow(PromptLexiconState())
    val state: StateFlow<PromptLexiconState> = _state.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!file.exists()) {
                stored = StoredLexicon()
                applyStored(stored)
                return@withLock
            }
            runCatching {
                json.decodeFromString<StoredLexicon>(file.readText())
            }.onSuccess { loaded ->
                stored = loaded
                applyStored(loaded)
            }.onFailure {
                // 文件损坏时保持内置词库可用，不阻塞应用启动。
                stored = StoredLexicon()
                applyStored(stored)
            }
        }
    }

    suspend fun import(uri: Uri): Result<PromptImportResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val context = appContext ?: error("缺少上下文")
                val displayName = queryDisplayName(uri)
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "外部词表"
                val content = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: error("无法读取所选文件")
                if (content.length > MAX_FILE_CHARS) {
                    error("文件过大，请选择小于 20 MB 的词表")
                }
                val entries = PromptLexiconParser.parse(content, displayName).getOrThrow()
                val importedAt = System.currentTimeMillis()
                stored = stored.copy(
                    version = 2,
                    fileName = displayName,
                    importedAt = importedAt,
                    entries = entries.map { entry ->
                        StoredEntry(
                            tag = entry.tag,
                            zh = entry.zh,
                            aliases = entry.aliases,
                            category = entry.category,
                        )
                    },
                )
                persist()
                applyStored(stored)
                PromptImportResult(fileName = displayName, addedCount = entries.size)
            }
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                // 只清空导入的外部词表，保留用户自定义标签。
                stored = stored.copy(
                    version = 2,
                    fileName = "",
                    importedAt = 0L,
                    entries = emptyList(),
                )
                persist()
                applyStored(stored)
            }
        }
    }

    suspend fun addCustomTag(
        tag: String,
        zh: String = "",
        aliases: List<String> = emptyList(),
    ): Result<CustomPromptTag> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val value = tag.trim()
                require(value.isNotBlank()) { "标签不能为空" }
                require(value.length <= MAX_CUSTOM_TAG_LENGTH) {
                    "标签不能超过 $MAX_CUSTOM_TAG_LENGTH 个字符"
                }
                require(stored.customEntries.size < MAX_CUSTOM_TAGS) {
                    "自定义标签已达到上限"
                }
                require(
                    stored.customEntries.none { it.tag.equals(value, ignoreCase = true) },
                ) {
                    "自定义标签已存在"
                }
                val normalizedZh = zh.trim()
                val normalizedAliases = normalizeCustomAliases(aliases, normalizedZh)
                stored = stored.copy(
                    version = 2,
                    customEntries = stored.customEntries + StoredEntry(
                        tag = value,
                        zh = normalizedZh,
                        aliases = normalizedAliases,
                        category = "custom",
                    ),
                )
                persist()
                applyStored(stored)
                CustomPromptTag(tag = value, zh = normalizedZh, aliases = normalizedAliases)
            }
        }
    }

    suspend fun updateCustomTag(
        originalTag: String,
        newTag: String,
        zh: String = "",
        aliases: List<String> = emptyList(),
    ): Result<CustomPromptTag> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val original = originalTag.trim()
                val value = newTag.trim()
                require(value.isNotBlank()) { "标签不能为空" }
                require(value.length <= MAX_CUSTOM_TAG_LENGTH) {
                    "标签不能超过 $MAX_CUSTOM_TAG_LENGTH 个字符"
                }
                val targetIndex = stored.customEntries.indexOfFirst {
                    it.tag.equals(original, ignoreCase = true)
                }
                require(targetIndex >= 0) { "未找到要编辑的标签" }
                require(
                    stored.customEntries.withIndex().none { (index, entry) ->
                        index != targetIndex && entry.tag.equals(value, ignoreCase = true)
                    },
                ) {
                    "自定义标签已存在"
                }
                val normalizedZh = zh.trim()
                val normalizedAliases = normalizeCustomAliases(aliases, normalizedZh)
                val updatedEntries = stored.customEntries.toMutableList()
                updatedEntries[targetIndex] = StoredEntry(
                    tag = value,
                    zh = normalizedZh,
                    aliases = normalizedAliases,
                    category = "custom",
                )
                stored = stored.copy(
                    version = 2,
                    customEntries = updatedEntries,
                )
                persist()
                applyStored(stored)
                CustomPromptTag(tag = value, zh = normalizedZh, aliases = normalizedAliases)
            }
        }
    }

    suspend fun removeCustomTag(tag: String): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                stored = stored.copy(
                    version = 2,
                    customEntries = stored.customEntries.filterNot {
                        it.tag.equals(tag.trim(), ignoreCase = true)
                    },
                )
                persist()
                applyStored(stored)
            }
        }
    }

    suspend fun exportTagGroups(
        uri: Uri,
        groups: List<PromptTagGroup>,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val context = appContext ?: error("缺少上下文")
            if (groups.isEmpty()) error("没有可导出的标签组")
            val backup = TagGroupBackup(
                exportedAt = System.currentTimeMillis(),
                groups = groups.map { group ->
                    StoredTagGroup(name = group.name, tags = group.tags)
                },
            )
            context.contentResolver.openOutputStream(uri)
                ?.bufferedWriter(Charsets.UTF_8)
                ?.use { it.write(json.encodeToString(backup)) }
                ?: error("无法写入所选位置")
            groups.size
        }
    }

    private fun apply(
        externalEntries: List<PromptLexiconEntry>,
        customEntries: List<PromptLexiconEntry>,
        fileName: String,
        importedAt: Long,
    ) {
        val externalSuggestions = externalEntries.map { entry ->
            PromptTagSuggestion(
                tag = entry.tag,
                zh = entry.zh,
                aliases = entry.aliases,
            )
        }
        val customSuggestions = customEntries.map { entry ->
            PromptTagSuggestion(
                tag = entry.tag,
                zh = entry.zh,
                aliases = entry.aliases,
            )
        }
        PromptTagCatalog.setOverlaySuggestions(
            external = externalSuggestions,
            custom = customSuggestions,
        )
        _state.value = PromptLexiconState(
            externalCount = externalEntries.size,
            customCount = customEntries.size,
            customTags = customEntries.map { entry ->
                CustomPromptTag(
                    tag = entry.tag,
                    zh = entry.zh,
                    aliases = entry.aliases,
                )
            },
            fileName = fileName,
            importedAt = importedAt,
        )
    }

    private fun normalizeCustomAliases(aliases: List<String>, excludeZh: String): List<String> =
        aliases.map { it.trim() }
            .filter { token ->
                token.isNotBlank() &&
                    (excludeZh.isEmpty() || !token.equals(excludeZh, ignoreCase = true))
            }
            .distinctBy { it.lowercase() }
            .take(MAX_CUSTOM_ALIASES)

    private fun persist() {
        val hasContent = stored.entries.isNotEmpty() || stored.customEntries.isNotEmpty()
        if (!hasContent) {
            file.delete()
            return
        }
        AtomicFileWriter.writeText(file, json.encodeToString(stored))
    }

    private fun queryDisplayName(uri: Uri): String? {
        val context = appContext ?: return null
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    @Serializable
    private data class StoredLexicon(
        val version: Int = 2,
        val fileName: String = "",
        val importedAt: Long = 0L,
        val entries: List<StoredEntry> = emptyList(),
        val customEntries: List<StoredEntry> = emptyList(),
    )

    @Serializable
    private data class StoredEntry(
        val tag: String,
        val zh: String = "",
        val aliases: List<String> = emptyList(),
        val category: String = "",
    )

    private fun applyStored(lexicon: StoredLexicon) = apply(
        externalEntries = lexicon.entries.map {
            PromptLexiconEntry(it.tag, it.zh, it.aliases, it.category)
        },
        customEntries = lexicon.customEntries.map {
            PromptLexiconEntry(it.tag, it.zh, it.aliases, it.category)
        },
        fileName = lexicon.fileName,
        importedAt = lexicon.importedAt,
    )

    @Serializable
    private data class TagGroupBackup(
        val version: Int = 1,
        val exportedAt: Long = 0L,
        val groups: List<StoredTagGroup> = emptyList(),
    )

    @Serializable
    private data class StoredTagGroup(
        val name: String,
        val tags: List<String> = emptyList(),
    )

    private companion object {
        const val MAX_FILE_CHARS = 20 * 1024 * 1024
        const val MAX_CUSTOM_TAGS = 200
        const val MAX_CUSTOM_TAG_LENGTH = 64
        const val MAX_CUSTOM_ALIASES = 12
    }
}
