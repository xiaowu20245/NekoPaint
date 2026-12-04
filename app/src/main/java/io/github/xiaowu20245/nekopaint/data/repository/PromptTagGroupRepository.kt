package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.common.AtomicFileWriter
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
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
import java.util.UUID

@Serializable
private data class StoredGlobalTagGroups(
    val version: Int = 1,
    val migratedFromTemplates: Boolean = false,
    val groups: List<PromptTagGroup> = emptyList(),
)

/**
 * 全局共享的提示词标签组持久化仓库。
 *
 * 保存在 `prompt_tag_groups/groups.json`，首次加载时自动从历史工作流模板
 * 迁移已有标签组，保证所有工作流共用同一份标签组并可跨工作流展开。
 */
class PromptTagGroupRepository(
    rootDir: File,
    private val json: Json,
    private val legacyGroupsProvider: suspend () -> List<PromptTagGroup> = { emptyList() },
) {

    private val file = File(rootDir, "groups.json")
    private val mutex = Mutex()
    private var loaded = false
    private var stored = StoredGlobalTagGroups()

    private val _groups = MutableStateFlow<List<PromptTagGroup>>(emptyList())
    val groups: StateFlow<List<PromptTagGroup>> = _groups.asStateFlow()

    suspend fun ensureLoaded(): List<PromptTagGroup> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
        }
    }

    suspend fun saveGroup(
        id: String? = null,
        name: String,
        tags: List<String>,
    ): Result<PromptTagGroup> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                loadLocked()
                val groupName = name.trim().removePrefix("#").trim()
                require(groupName.isNotEmpty()) { "标签组名不能为空" }
                require(!groupName.any { it == ',' || it == '，' || it == '、' }) {
                    "标签组名不能包含逗号或顿号"
                }
                val cleanTags = tags.map { it.trim() }.filter { it.isNotBlank() }
                require(cleanTags.isNotEmpty()) { "标签组至少包含一个词条" }

                val current = stored.groups
                val savedGroup: PromptTagGroup
                val nextGroups = if (id != null) {
                    val targetIndex = current.indexOfFirst { it.id == id }
                    require(targetIndex >= 0) { "标签组不存在" }
                    require(
                        current.none { it.id != id && it.name.equals(groupName, ignoreCase = true) },
                    ) { "已存在同名标签组" }
                    savedGroup = current[targetIndex].copy(name = groupName, tags = cleanTags)
                    current.mapIndexed { index, group ->
                        if (index == targetIndex) savedGroup else group
                    }
                } else {
                    val existingIndex = current.indexOfFirst {
                        it.name.equals(groupName, ignoreCase = true)
                    }
                    if (existingIndex >= 0) {
                        savedGroup = current[existingIndex].copy(name = groupName, tags = cleanTags)
                        current.mapIndexed { index, group ->
                            if (index == existingIndex) savedGroup else group
                        }
                    } else {
                        savedGroup = PromptTagGroup(
                            id = UUID.randomUUID().toString(),
                            name = groupName,
                            tags = cleanTags,
                        )
                        current + savedGroup
                    }
                }

                persistLocked(
                    stored.copy(
                        migratedFromTemplates = true,
                        groups = nextGroups,
                    ),
                )
                savedGroup
            }
        }
    }

    suspend fun deleteGroup(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                loadLocked()
                val nextGroups = stored.groups.filterNot { it.id == id }
                persistLocked(
                    stored.copy(
                        migratedFromTemplates = true,
                        groups = nextGroups,
                    ),
                )
            }
        }
    }

    private suspend fun loadLocked(): List<PromptTagGroup> {
        if (loaded) return stored.groups

        val decoded = if (file.exists()) {
            runCatching { json.decodeFromString<StoredGlobalTagGroups>(file.readText()) }
                .getOrElse { StoredGlobalTagGroups() }
        } else {
            StoredGlobalTagGroups()
        }

        if (!decoded.migratedFromTemplates) {
            val legacy = runCatching { legacyGroupsProvider() }.getOrDefault(emptyList())
            val merged = mergeGroups(existing = decoded.groups, legacy = legacy)
            val migrated = StoredGlobalTagGroups(
                version = 1,
                migratedFromTemplates = true,
                groups = merged,
            )
            runCatching { persistLocked(migrated) }
            stored = migrated
            _groups.value = migrated.groups
        } else {
            stored = decoded
            _groups.value = decoded.groups
        }
        loaded = true
        return stored.groups
    }

    private fun persistLocked(next: StoredGlobalTagGroups) {
        AtomicFileWriter.writeText(file, json.encodeToString(next))
        stored = next
        _groups.value = next.groups
    }

    private fun mergeGroups(
        existing: List<PromptTagGroup>,
        legacy: List<PromptTagGroup>,
    ): List<PromptTagGroup> {
        val byLowerName = LinkedHashMap<String, PromptTagGroup>()
        val usedIds = HashSet<String>()
        (existing + legacy).forEach { candidate ->
            val cleanName = candidate.name.trim().removePrefix("#").trim()
            val cleanTags = candidate.tags.map { it.trim() }.filter { it.isNotBlank() }
            if (cleanName.isEmpty() || cleanTags.isEmpty()) return@forEach
            val key = cleanName.lowercase()
            val previous = byLowerName[key]
            if (previous == null) {
                val safeId = candidate.id.takeIf { it.isNotBlank() && usedIds.add(it) }
                    ?: UUID.randomUUID().toString().also(usedIds::add)
                byLowerName[key] = PromptTagGroup(
                    id = safeId,
                    name = cleanName,
                    tags = cleanTags.distinct(),
                )
            } else {
                byLowerName[key] = previous.copy(
                    tags = (previous.tags + cleanTags).distinct(),
                )
            }
        }
        return byLowerName.values.toList()
    }
}
