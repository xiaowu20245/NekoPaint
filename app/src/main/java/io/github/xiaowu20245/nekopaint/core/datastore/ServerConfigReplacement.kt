package io.github.xiaowu20245.nekopaint.core.datastore

import io.github.xiaowu20245.nekopaint.core.model.ArchivedServer
import io.github.xiaowu20245.nekopaint.core.model.ServerProfile

data class ServerConfigReplacement(
    val servers: List<ServerProfile>,
    val archivedServers: List<ArchivedServer>,
    val activeId: String?,
)

/**
 * Pure list editing used by [ServerConfigStore].
 *
 * Keeping this logic outside DataStore makes replacement/archiving/active-id
 * behavior testable on the JVM and guarantees that the caller can write all
 * three keys in one transaction.
 */
object ServerConfigReplacementPlanner {

    fun replace(
        servers: List<ServerProfile>,
        archivedServers: List<ArchivedServer>,
        oldProfile: ServerProfile,
        newProfile: ServerProfile,
        activeId: String?,
        activate: Boolean,
    ): Result<ServerConfigReplacement> {
        if (oldProfile.id == newProfile.id) {
            return Result.failure(ServerConfigException(ServerConfigFailure.NewServerIdMustDiffer, "new server id must differ from old id"))
        }
        val index = servers.indexOfFirst { it.id == oldProfile.id }
        if (index < 0) {
            return Result.failure(ServerConfigException(ServerConfigFailure.ReplaceTargetMissing, "replace target missing"))
        }
        val persisted = servers[index]
        if (persisted.endpointKey != oldProfile.endpointKey) {
            return Result.failure(
                ServerConfigException(ServerConfigFailure.EndpointChanged, "replace target endpoint changed"),
            )
        }
        if (servers.any { it.id == newProfile.id }) {
            return Result.failure(ServerConfigException(ServerConfigFailure.NewServerIdExists, "new server id already exists"))
        }
        val updated = servers.toMutableList().apply {
            removeAt(index)
            add(newProfile)
        }
        val archived = upsertArchive(archivedServers, ArchivedServer.from(persisted))
        val activeExists = activeId != null && updated.any { it.id == activeId }
        val nextActiveId = when {
            activeId == oldProfile.id -> newProfile.id
            activate -> newProfile.id
            activeExists -> activeId
            else -> updated.firstOrNull()?.id
        }
        return Result.success(
            ServerConfigReplacement(
                servers = updated,
                archivedServers = archived,
                activeId = nextActiveId,
            ),
        )
    }

    /**
     * 同一物理服务器因局域网 IP/端口变动而就地更新地址：保留原 serverId、列表顺序与历史归档，
     * 不新增只读归档主机。
     */
    fun updateEndpointInPlace(
        servers: List<ServerProfile>,
        archivedServers: List<ArchivedServer>,
        oldProfile: ServerProfile,
        updatedProfile: ServerProfile,
        activeId: String?,
        activate: Boolean,
    ): Result<ServerConfigReplacement> {
        if (oldProfile.id != updatedProfile.id) {
            return Result.failure(
                ServerConfigException(
                    ServerConfigFailure.ServerIdMismatch,
                    "in-place endpoint update must keep server id",
                ),
            )
        }
        val index = servers.indexOfFirst { it.id == oldProfile.id }
        if (index < 0) {
            return Result.failure(
                ServerConfigException(
                    ServerConfigFailure.ReplaceTargetMissing,
                    "replace target missing",
                ),
            )
        }
        val persisted = servers[index]
        if (persisted.endpointKey != oldProfile.endpointKey) {
            return Result.failure(
                ServerConfigException(
                    ServerConfigFailure.EndpointChanged,
                    "replace target endpoint changed",
                ),
            )
        }
        val updated = servers.toMutableList().apply {
            set(index, updatedProfile)
        }
        val activeExists = activeId != null && updated.any { it.id == activeId }
        val nextActiveId = when {
            activeId == oldProfile.id -> updatedProfile.id
            activate -> updatedProfile.id
            activeExists -> activeId
            else -> updated.firstOrNull()?.id
        }
        return Result.success(
            ServerConfigReplacement(
                servers = updated,
                archivedServers = archivedServers,
                activeId = nextActiveId,
            ),
        )
    }

    fun delete(
        servers: List<ServerProfile>,
        archivedServers: List<ArchivedServer>,
        id: String,
        activeId: String?,
    ): Result<ServerConfigReplacement> {
        val profile = servers.firstOrNull { it.id == id }
            ?: return Result.failure(ServerConfigException(ServerConfigFailure.DeleteTargetMissing, "delete target missing"))
        val remaining = servers.filterNot { it.id == id }
        val archived = upsertArchive(archivedServers, ArchivedServer.from(profile))
        val nextActiveId = when {
            activeId != null && remaining.any { it.id == activeId } -> activeId
            else -> remaining.firstOrNull()?.id
        }
        return Result.success(
            ServerConfigReplacement(
                servers = remaining,
                archivedServers = archived,
                activeId = nextActiveId,
            ),
        )
    }

    private fun upsertArchive(
        archived: List<ArchivedServer>,
        entry: ArchivedServer,
    ): List<ArchivedServer> =
        archived.filterNot { it.id == entry.id } + entry
}
