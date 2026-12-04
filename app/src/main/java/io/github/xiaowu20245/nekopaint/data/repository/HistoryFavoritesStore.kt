package io.github.xiaowu20245.nekopaint.data.repository

import android.content.Context
import io.github.xiaowu20245.nekopaint.core.common.AtomicFileWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 历史记录星标收藏持久化，保存已收藏的 `promptId` 集合。
 */
class HistoryFavoritesStore internal constructor(
    rootDir: File,
    private val json: Json,
) {

    constructor(context: Context, json: Json) : this(
        rootDir = File(context.applicationContext.filesDir, "history_favorites"),
        json = json,
    )

    private val storeFile = File(rootDir, "favorites.json")

    private val mutex = Mutex()
    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    @Volatile
    private var loaded = false

    suspend fun ensureLoaded() {
        if (loaded) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (loaded) return@withLock
                val restored = if (storeFile.exists()) {
                    runCatching {
                        json.decodeFromString<List<String>>(storeFile.readText()).toSet()
                    }.getOrDefault(emptySet())
                } else {
                    emptySet()
                }
                _favorites.value = restored
                loaded = true
            }
        }
    }

    /** 切换收藏状态；返回更新后是否为已收藏。 */
    suspend fun toggle(promptId: String): Boolean {
        if (promptId.isBlank()) return false
        ensureLoaded()
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                val current = _favorites.value
                val next = if (promptId in current) {
                    current - promptId
                } else {
                    current + promptId
                }
                persistLocked(next)
                _favorites.value = next
                loaded = true
                promptId in next
            }
        }
    }

    suspend fun removeAll(promptIds: Collection<String>) {
        if (promptIds.isEmpty()) return
        ensureLoaded()
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val current = _favorites.value
                val next = current - promptIds.toSet()
                if (next != current) {
                    persistLocked(next)
                    _favorites.value = next
                }
            }
        }
    }

    private fun persistLocked(ids: Set<String>) {
        AtomicFileWriter.writeText(
            target = storeFile,
            text = json.encodeToString(ids.toList()),
        )
    }
}
