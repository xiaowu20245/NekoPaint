package io.github.xiaowu20245.nekopaint.data.repository.chat

import android.content.Context
import io.github.xiaowu20245.nekopaint.core.common.AtomicFileWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Neko I 会话的按会话 JSON 文件存储。
 *
 * 每个会话一个文件（文件名为 sessionId 的 SHA-256），保存时只重写当前会话；
 * 删除会话时保留墓碑文件，避免在途旧保存把已删除会话复活。
 *
 * 所有 ChatHistoryStore 实例共享同一个 fileStore，因此锁也放在这里，
 * 保证跨 ViewModel 的读-改-写不会并发覆盖同一会话。
 */
class ChatSessionFileStore(
    private val dir: File,
) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, "chat_sessions"))

    private val mutex = Mutex()

    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }

    suspend fun read(sessionId: String): String? = withContext(Dispatchers.IO) {
        val file = fileFor(sessionId)
        if (!file.isFile) return@withContext null
        runCatching { file.readText() }.getOrNull()
    }

    suspend fun readAll(): List<String> = withContext(Dispatchers.IO) {
        dir.listFiles()
            ?.filter { it.isFile && it.extension == "json" }
            ?.mapNotNull { file -> runCatching { file.readText() }.getOrNull() }
            .orEmpty()
    }

    suspend fun write(sessionId: String, raw: String) = withContext(Dispatchers.IO) {
        AtomicFileWriter.writeText(fileFor(sessionId), raw)
    }

    suspend fun delete(sessionId: String) = withContext(Dispatchers.IO) {
        fileFor(sessionId).delete()
        Unit
    }

    suspend fun isMigrated(): Boolean = withContext(Dispatchers.IO) {
        File(dir, MIGRATION_MARKER).isFile
    }

    suspend fun markMigrated() = withContext(Dispatchers.IO) {
        AtomicFileWriter.writeText(File(dir, MIGRATION_MARKER), "1")
    }

    private fun fileFor(sessionId: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sessionId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$digest.json")
    }

    private companion object {
        const val MIGRATION_MARKER = ".migrated"
    }
}
