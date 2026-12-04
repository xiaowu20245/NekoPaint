package io.github.xiaowu20245.nekopaint.data.repository

import android.content.Context
import io.github.xiaowu20245.nekopaint.core.common.AtomicFileWriter
import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigStore
import io.github.xiaowu20245.nekopaint.core.model.workflow.HistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 历史元数据的本地缓存，按服务器隔离。
 *
 * 服务器历史仍是最终事实来源；这里只保存最近一次成功拉取的结果，
 * 让 App 重启或临时离线时仍能打开历史列表。图片本身由 Coil 缓存。
 */
class HistoryStore private constructor(
    private val rootDir: File,
    private val legacyDir: File,
    private val json: Json,
) {

    constructor(context: Context, json: Json) : this(
        rootDir = File(context.applicationContext.filesDir, "servers"),
        legacyDir = File(context.applicationContext.filesDir, "history"),
        json = json,
    )

    internal constructor(filesDir: File, json: Json) : this(
        rootDir = File(filesDir, "servers"),
        legacyDir = File(filesDir, "history"),
        json = json,
    )

    private val mutex = Mutex()

    suspend fun load(serverId: String): List<HistoryEntry> = withContext(Dispatchers.IO) {
        val file = fileFor(serverId)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            json.decodeFromString<List<HistoryEntry>>(file.readText())
                .map { entry -> entry.copy(serverId = serverId) }
        }.getOrDefault(emptyList())
    }

    /**
     * 读取所有主机的本地历史归档，按 serverId 标记来源。
     */
    suspend fun loadAll(): List<HistoryEntry> = withContext(Dispatchers.IO) {
        val ids = rootDir.listFiles()
            .orEmpty()
            .filter { it.isDirectory }
            .map { it.name }
            .toMutableSet()
        ids += ServerConfigStore.DEFAULT_SERVER_ID
        val result = mutableListOf<HistoryEntry>()
        ids.forEach { id -> result += load(id) }
        result
            .distinctBy { entry -> entry.serverId to entry.promptId }
            .sortedByDescending { entry ->
                entry.timestamp ?: entry.finishedAt ?: entry.startedAt ?: 0L
            }
    }

    suspend fun save(serverId: String, entries: List<HistoryEntry>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = fileFor(serverId)
            AtomicFileWriter.writeText(
                target = file,
                text = json.encodeToString(entries.take(MAX_HISTORY_ARCHIVE_ENTRIES)),
            )
        }
    }

    /** 同机更换地址后重写该服务器本地缓存历史的图片 URL，仅在内容有变化时写盘。 */
    suspend fun rewriteImageUrls(serverId: String, baseUrl: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = fileFor(serverId)
            if (!file.exists()) return@withLock
            val existing = runCatching {
                json.decodeFromString<List<HistoryEntry>>(file.readText())
                    .map { entry -> entry.copy(serverId = serverId) }
            }.getOrDefault(emptyList())
            val rewritten = HistoryImageUrlRewriter.rewrite(existing, baseUrl)
            if (rewritten != existing) {
                AtomicFileWriter.writeText(
                    target = file,
                    text = json.encodeToString(rewritten.take(MAX_HISTORY_ARCHIVE_ENTRIES)),
                )
            }
        }
    }

    private fun fileFor(serverId: String): File {
        val dir = File(rootDir, "$serverId/history")
        if (serverId == ServerConfigStore.DEFAULT_SERVER_ID &&
            !dir.exists() &&
            legacyDir.exists()
        ) {
            dir.parentFile?.mkdirs()
            if (!legacyDir.renameTo(dir)) {
                legacyDir.copyRecursively(dir, overwrite = false)
                legacyDir.deleteRecursively()
            }
        }
        return File(dir, "history.json")
    }
}
