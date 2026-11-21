package io.github.xiaowu20245.nekopaint.data.repository.chat

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.aiChatHistoryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ai_chat_history",
)

/**
 * Neko I 会话的原始 JSON 持久化与进程内串行化。
 *
 * 只负责读写 DataStore 和加锁，不理解会话结构；模型编解码仍由 feature 层
 * [io.github.xiaowu20245.nekopaint.feature.chat.ChatHistoryStore] 完成，
 * 从而避免 `di -> feature` 反向依赖。
 */
class ChatSessionDataStore(context: Context) {

    private val dataStore = context.applicationContext.aiChatHistoryDataStore
    private val mutex = Mutex()

    suspend fun read(): String? = mutex.withLock {
        dataStore.data.first()[SessionsKey]
    }

    /**
     * 在同一个写锁内读取旧值、计算新值并写回。
     *
     * [transform] 返回“待写入 JSON（null 表示删除）”和调用方需要的结果。
     */
    suspend fun <T> update(transform: (String?) -> Pair<String?, T>): T {
        var value: T? = null
        mutex.withLock {
            dataStore.edit { preferences ->
                val (encoded, result) = transform(preferences[SessionsKey])
                if (encoded == null) {
                    preferences.remove(SessionsKey)
                } else {
                    preferences[SessionsKey] = encoded
                }
                value = result
            }
        }
        @Suppress("UNCHECKED_CAST")
        return value as T
    }

    suspend fun clear() {
        mutex.withLock {
            dataStore.edit { preferences ->
                preferences.remove(SessionsKey)
            }
        }
    }

    private companion object {
        val SessionsKey = stringPreferencesKey("conversation_json")
    }
}
