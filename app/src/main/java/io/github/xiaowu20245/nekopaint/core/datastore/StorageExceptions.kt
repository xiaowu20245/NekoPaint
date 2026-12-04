package io.github.xiaowu20245.nekopaint.core.datastore

/** Typed reasons for server configuration persistence failures. */
enum class ServerConfigFailure {
    SaveFailed,
    CacheIdentityConflict,
    CacheIdentityMismatch,
    EndpointChanged,
    ArchivedServer,
    ReplaceTargetMissing,
    NewServerIdExists,
    DeleteTargetMissing,
    NewServerIdMustDiffer,
    ServerIdMismatch,
}

class ServerConfigException(
    val failure: ServerConfigFailure,
    message: String,
) : IllegalStateException(message)

internal class AiAssistantStorageException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
