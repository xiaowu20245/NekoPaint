package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigStore
import io.github.xiaowu20245.nekopaint.core.model.ConnectionSnapshot
import io.github.xiaowu20245.nekopaint.core.model.ServerConfig
import io.github.xiaowu20245.nekopaint.core.model.ServerProfile
import io.github.xiaowu20245.nekopaint.core.network.ComfyApiFactory
import io.github.xiaowu20245.nekopaint.core.network.FreeMemoryRequestDto
import io.github.xiaowu20245.nekopaint.core.network.ServerEndpointValidator
import io.github.xiaowu20245.nekopaint.data.mapper.toDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class InvalidComfyResponseException : IllegalStateException("Response is not ComfyUI system_stats")

class ServerRepository(
    private val store: ServerConfigStore,
    private val apiFactory: ComfyApiFactory,
    private val managerApiFactory: ComfyApiFactory? = null,
    private val historyStore: HistoryStore? = null,
) {

    val servers = store.servers
    val archivedServers = store.archivedServers
    val activeServerId = store.activeServerId
    val activeServer = store.activeServer

    suspend fun loadConfig(): ServerConfig? = store.config.first()

    suspend fun saveServer(profile: ServerProfile, activate: Boolean = false): Result<Unit> =
        store.saveServer(profile, activate).onSuccess {
            // 地址或配置可能已变化，丢弃缓存的 Retrofit，下一次按新 endpoint 重建。
            apiFactory.clear()
            managerApiFactory?.clear()
        }

    suspend fun replaceServerEndpoint(
        oldProfile: ServerProfile,
        newProfile: ServerProfile,
        activate: Boolean,
    ): Result<Unit> =
        store.replaceServerEndpoint(oldProfile, newProfile, activate).onSuccess {
            apiFactory.clear()
            managerApiFactory?.clear()
        }

    /**
     * 同一服务器因局域网 IP 变动就地更新地址：保留原 serverId，并重写本地历史缓存中的图片 URL。
     */
    suspend fun updateServerEndpointInPlace(
        oldProfile: ServerProfile,
        updatedProfile: ServerProfile,
        activate: Boolean,
    ): Result<Unit> =
        store.updateServerEndpointInPlace(oldProfile, updatedProfile, activate).onSuccess {
            apiFactory.clear()
            managerApiFactory?.clear()
            val baseUrl = ServerEndpointValidator.parse(updatedProfile.toConfig())
                .getOrNull()
                ?.baseUrl
            if (baseUrl != null) {
                runCatching { historyStore?.rewriteImageUrls(updatedProfile.id, baseUrl) }
            }
        }

    suspend fun deleteServer(id: String) {
        store.deleteServer(id)
        apiFactory.clear()
        managerApiFactory?.clear()
    }

    suspend fun setActive(id: String) {
        store.setActive(id)
    }

    suspend fun check(config: ServerConfig): Result<ConnectionSnapshot> = withContext(Dispatchers.IO) {
        val startedAt = System.nanoTime()
        runCatching {
            val api = apiFactory.create(config)
            val stats = api.systemStats()
            if (stats.system == null && stats.devices.isEmpty()) {
                throw InvalidComfyResponseException()
            }
            val queue = runCatching { api.queue() }.getOrNull()
            val latencyMs = (System.nanoTime() - startedAt) / 1_000_000
            ConnectionSnapshot(
                stats = stats.toDomain(),
                latencyMs = latencyMs,
                checkedAt = System.currentTimeMillis(),
                runningCount = queue?.running?.size ?: 0,
                pendingCount = queue?.pending?.size ?: 0,
            )
        }
    }

    suspend fun freeMemory(config: ServerConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val response = apiFactory.create(config).freeMemory(
                FreeMemoryRequestDto(unloadModels = true, freeMemory = true),
            )
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code()}")
            }
        }
    }
}
