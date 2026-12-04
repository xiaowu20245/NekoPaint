package io.github.xiaowu20245.nekopaint.feature.server

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.ServerConfig
import io.github.xiaowu20245.nekopaint.core.model.ServerEditPlan
import io.github.xiaowu20245.nekopaint.core.model.ServerEditPlanner
import io.github.xiaowu20245.nekopaint.core.model.ServerProfile
import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigException
import io.github.xiaowu20245.nekopaint.core.datastore.ServerConfigFailure
import io.github.xiaowu20245.nekopaint.core.network.ServerEndpointValidator
import io.github.xiaowu20245.nekopaint.data.repository.ServerAvatarStore
import io.github.xiaowu20245.nekopaint.data.repository.ServerConnectionFailure
import io.github.xiaowu20245.nekopaint.data.repository.ServerRepository
import io.github.xiaowu20245.nekopaint.data.repository.StagedAvatar
import io.github.xiaowu20245.nekopaint.data.repository.toServerConnectionFailure
import io.github.xiaowu20245.nekopaint.di.AppContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class ServerViewModel(
    private val repository: ServerRepository,
    private val avatarStore: ServerAvatarStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ServerUiState())
    val uiState: StateFlow<ServerUiState> = _uiState.asStateFlow()
    private val probes = ServerProbeTracker()
    private val avatarMutex = Mutex()

    init {
        viewModelScope.launch {
            combine(repository.servers, repository.activeServerId) { servers, activeId ->
                servers to activeId
            }.collect { (servers, activeId) ->
                _uiState.update { state ->
                    val existing = state.cards.associateBy { it.profile.id }
                    val cards = servers.map { profile ->
                        mergeServerCard(
                            existing = existing[profile.id],
                            profile = profile,
                            isActive = profile.id == activeId,
                        )
                    }
                    state.copy(
                        isLoading = false,
                        cards = cards,
                        expandedId = state.expandedId
                            ?.takeIf { id -> cards.any { it.profile.id == id } },
                    )
                }
            }
        }
    }

    fun refreshActive(silent: Boolean = true): Boolean {
        val card = _uiState.value.activeCard ?: return false
        if (card.isTesting) return false
        // InvalidConfig 不自动重试，避免无效地址每 5 秒发一次请求。
        if (card.error == ServerError.InvalidConfig) return false
        refreshCard(card.profile.id, silent = silent)
        return true
    }

    fun refreshCard(id: String, silent: Boolean = false) {
        val card = _uiState.value.cards.firstOrNull { it.profile.id == id } ?: return
        refreshProfile(card.profile, silent)
    }

    fun freeMemory(id: String) {
        val card = _uiState.value.cards.firstOrNull { it.profile.id == id } ?: return
        if (_uiState.value.freeingServerId != null) return
        _uiState.update { it.copy(freeingServerId = id) }
        viewModelScope.launch {
            val result = repository.freeMemory(card.profile.toConfig())
            _uiState.update {
                it.copy(
                    freeingServerId = null,
                    noticeRes = if (result.isSuccess) {
                        R.string.server_free_vram_success
                    } else {
                        R.string.server_free_vram_failed
                    },
                )
            }
            if (result.isSuccess) {
                refreshCard(id, silent = true)
            }
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(noticeRes = null) }
    }

    /**
     * Probes the given profile directly instead of reading [_uiState.cards].
     *
     * This matters after saving: DataStore's `combine` may not have merged the
     * new profile into the UI state yet, and probing the old invalid profile
     * would leave `InvalidConfig` stuck on the card.
     */
    private fun refreshProfile(profile: ServerProfile, silent: Boolean) {
        val config = profile.toConfig()
        if (ServerEndpointValidator.parse(config).isFailure) {
            probes.invalidate(profile.id)
            _uiState.update { state ->
                state.copy(
                    cards = state.cards.map {
                        if (it.profile.id == profile.id) {
                            it.copy(
                                isTesting = false,
                                snapshot = null,
                                error = ServerError.InvalidConfig,
                                lastUpdatedAt = null,
                            )
                        } else {
                            it
                        }
                    },
                )
            }
            return
        }
        val generation = probes.start(profile.id, profile.endpointKey) ?: return
        val card = _uiState.value.cards.firstOrNull { it.profile.id == profile.id }
        // 静默刷新保留徽章与按钮状态；只有手动刷新或首次探测（尚无结果）才显示“检测中”。
        // 已经失败过的卡片不能在每次后台轮询时清空 error，否则会与“离线”标志来回闪烁。
        val showTesting = ServerRefreshPolicy.showTesting(card, silent)
        val testingStartedAt = System.currentTimeMillis()
        if (showTesting) {
            _uiState.update { state ->
                state.copy(
                    cards = state.cards.map {
                        if (it.profile.id == profile.id) {
                            it.copy(isTesting = true, error = null)
                        } else {
                            it
                        }
                    },
                )
            }
        }
        viewModelScope.launch {
            try {
                val result = repository.check(config)
                if (showTesting) {
                    // 连接失败可能几十毫秒就返回；给“检测中”一个最短可见时间，
                    // 避免徽章只闪一下就被“离线”覆盖。
                    val remaining = ServerRefreshPolicy.remainingTestingMs(
                        startedAt = testingStartedAt,
                        now = System.currentTimeMillis(),
                    )
                    if (remaining > 0) delay(remaining)
                }
                if (!probes.isCurrent(profile.id, generation)) return@launch
                result
                    .onSuccess { snapshot ->
                        _uiState.update { state ->
                            state.copy(
                                cards = state.cards.map {
                                    if (it.profile.id == profile.id) {
                                        it.copy(
                                            isTesting = false,
                                            snapshot = snapshot,
                                            error = null,
                                            lastUpdatedAt = snapshot.checkedAt,
                                        )
                                    } else {
                                        it
                                    }
                                },
                            )
                        }
                    }
                    .onFailure { throwable ->
                        _uiState.update { state ->
                            state.copy(
                                cards = state.cards.map {
                                    if (it.profile.id == profile.id) {
                                        it.copy(
                                            isTesting = false,
                                            error = throwable.toServerError(),
                                        )
                                    } else {
                                        it
                                    }
                                },
                            )
                        }
                    }
            } finally {
                probes.finish(profile.id, profile.endpointKey)
            }
        }
    }

    fun toggleExpanded(id: String) {
        val card = _uiState.value.cards.firstOrNull { it.profile.id == id } ?: return
        val willExpand = _uiState.value.expandedId != id
        _uiState.update { it.copy(expandedId = if (willExpand) id else null) }
        if (willExpand && !card.isTesting) {
            refreshCard(id, silent = card.snapshot != null)
        }
    }

    fun startAdd() {
        _uiState.update {
            it.copy(
                formMode = ServerFormMode.Add,
                editingId = null,
                formTargetId = UUID.randomUUID().toString(),
                form = ServerForm(),
                formTesting = false,
                formSaving = false,
                formSnapshot = null,
                formError = null,
                pendingEndpointChange = null,
            )
        }
    }

    fun startEdit(profile: ServerProfile) {
        _uiState.update {
            it.copy(
                formMode = ServerFormMode.Edit,
                editingId = profile.id,
                formTargetId = profile.id,
                form = ServerForm.fromProfile(profile),
                formTesting = false,
                formSaving = false,
                formSnapshot = null,
                formError = null,
                pendingEndpointChange = null,
            )
        }
    }

    fun cancelForm() {
        if (_uiState.value.formSaving) return
        val targetId = _uiState.value.formTargetId
        if (targetId != null) {
            viewModelScope.launch { avatarStore.deleteDraft(targetId) }
        }
        _uiState.update {
            it.copy(
                formMode = ServerFormMode.None,
                editingId = null,
                formTargetId = null,
                formTesting = false,
                formSaving = false,
                formSnapshot = null,
                formError = null,
                pendingEndpointChange = null,
            )
        }
    }

    fun onNameChange(value: String) = updateForm { it.copy(name = value) }

    fun onHostChange(value: String) = updateForm {
        it.copy(host = value, hostError = null)
    }

    fun onPortChange(value: String) = updateForm {
        it.copy(port = value.filter { char -> char.isDigit() }, portError = null)
    }

    fun onSchemeChange(value: String) = updateForm {
        it.copy(scheme = if (value == "https") "https" else "http")
    }

    fun setFormAvatar(bitmap: Bitmap) {
        val targetId = _uiState.value.formTargetId ?: return
        viewModelScope.launch {
            avatarStore.saveDraft(targetId, bitmap)
                .onSuccess { path ->
                    updateForm { it.copy(avatarUri = path) }
                }
                .onFailure {
                    _uiState.update { state ->
                        state.copy(formError = ServerError.AvatarFailed)
                    }
                }
        }
    }

    fun clearFormAvatar() {
        val state = _uiState.value
        val shouldDeleteDraft = avatarStore.isDraft(state.form.avatarUri)
        val targetId = state.formTargetId
        updateForm { it.copy(avatarUri = null) }
        if (shouldDeleteDraft && targetId != null) {
            viewModelScope.launch { avatarStore.deleteDraft(targetId) }
        }
    }

    fun setAvatar(serverId: String, bitmap: Bitmap) {
        val profile = _uiState.value.cards
            .firstOrNull { it.profile.id == serverId }
            ?.profile
            ?: return
        viewModelScope.launch {
            avatarMutex.withLock {
            val staged = avatarStore.stageBitmap(serverId, bitmap).getOrElse {
                markAvatarFailure(serverId)
                return@withLock
            }
            repository.saveServer(
                profile = profile.copy(avatarUri = staged.uri),
                activate = false,
            ).onSuccess {
                avatarStore.commitStaged(staged).onFailure {
                    markAvatarFailure(serverId)
                }
            }.onFailure { error ->
                val failure = if (error.isCacheIdentityFailure()) {
                    ServerError.CacheIdentityUnknown
                } else {
                    ServerError.AvatarFailed
                }
                avatarStore.rollbackStaged(staged).onFailure {
                    markAvatarFailure(serverId, failure)
                }
                markAvatarFailure(serverId, failure)
            }
            }
        }
    }

    private fun markAvatarFailure(
        serverId: String,
        error: ServerError = ServerError.AvatarFailed,
    ) {
        _uiState.update { state ->
            state.copy(
                cards = state.cards.map { card ->
                    if (card.profile.id == serverId) {
                        card.copy(error = error)
                    } else {
                        card
                    }
                },
            )
        }
    }

    fun testFormConnection() {
        val config = validateForm() ?: return
        if (_uiState.value.formTesting) return
        _uiState.update { it.copy(formTesting = true, formError = null, formSnapshot = null) }
        viewModelScope.launch {
            repository.check(config)
                .onSuccess { snapshot ->
                    _uiState.update {
                        it.copy(formTesting = false, formSnapshot = snapshot, formError = null)
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            formTesting = false,
                            formSnapshot = null,
                            formError = throwable.toServerError(),
                        )
                    }
                }
        }
    }

    fun saveAndConnect() {
        val config = validateForm() ?: return
        if (_uiState.value.formSaving) return
        val state = _uiState.value
        val editingId = state.editingId
        val oldProfile = editingId?.let { id ->
            state.cards.firstOrNull { it.profile.id == id }?.profile
        }
        val baseProfile = ServerProfile.fromConfig(
            config = config,
            id = editingId ?: state.formTargetId ?: UUID.randomUUID().toString(),
        )
        val formTargetId = state.formTargetId
        val activate = editingId == null || state.activeCard?.profile?.id == editingId
        if (oldProfile != null && ServerEditPlanner.plan(oldProfile, config) == ServerEditPlan.NEW_ID) {
            _uiState.update {
                it.copy(
                    formError = null,
                    pendingEndpointChange = PendingEndpointChange(
                        oldProfile = oldProfile,
                        newProfile = baseProfile.copy(id = UUID.randomUUID().toString()),
                        activate = activate,
                        formTargetId = formTargetId,
                    ),
                )
            }
            return
        }
        commitProfile(
            oldProfile = oldProfile,
            baseProfile = baseProfile,
            activate = activate,
            commitMode = ServerCommitMode.SAVE,
        )
    }

    /** 同一台电脑因 IP/端口变动而就地更新地址：保留原 serverId、任务与历史记录。 */
    fun confirmUpdateEndpointInPlace() {
        val pending = _uiState.value.pendingEndpointChange ?: return
        _uiState.update { it.copy(pendingEndpointChange = null) }
        commitProfile(
            oldProfile = pending.oldProfile,
            baseProfile = pending.newProfile.copy(id = pending.oldProfile.id),
            activate = pending.activate,
            commitMode = ServerCommitMode.UPDATE_ENDPOINT_IN_PLACE,
        )
    }

    /** 换了另一台主机：生成新 serverId 并归档旧主机（D-063 缓存隔离）。 */
    fun confirmEndpointChange() {
        val pending = _uiState.value.pendingEndpointChange ?: return
        _uiState.update { it.copy(pendingEndpointChange = null) }
        commitProfile(
            oldProfile = pending.oldProfile,
            baseProfile = pending.newProfile,
            activate = pending.activate,
            commitMode = ServerCommitMode.REPLACE_ENDPOINT_NEW_ID,
        )
    }

    fun cancelEndpointChange() {
        if (_uiState.value.pendingEndpointChange == null) return
        _uiState.update { it.copy(pendingEndpointChange = null) }
    }

    private fun commitProfile(
        oldProfile: ServerProfile?,
        baseProfile: ServerProfile,
        activate: Boolean,
        commitMode: ServerCommitMode,
    ) {
        val replaceWithNewId = commitMode == ServerCommitMode.REPLACE_ENDPOINT_NEW_ID &&
            oldProfile != null
        _uiState.update { it.copy(formSaving = true, formError = null) }
        viewModelScope.launch {
            avatarMutex.withLock {
            var stagedAvatar: StagedAvatar? = null
            runCatching {
                val formAvatar = baseProfile.avatarUri
                val isDraft = formAvatar != null && avatarStore.isDraft(formAvatar)
                val staged = if (formAvatar != null && (replaceWithNewId || isDraft)) {
                    avatarStore.stageForSave(baseProfile.id, formAvatar, isDraft)
                        .getOrElse { error ->
                            throw AvatarPreparationException(
                                "无法准备服务器头像",
                                error,
                            )
                        }
                } else {
                    null
                }
                stagedAvatar = staged
                val resolvedAvatar = staged?.uri ?: formAvatar
                val profile = baseProfile.copy(avatarUri = resolvedAvatar)
                when (commitMode) {
                    ServerCommitMode.REPLACE_ENDPOINT_NEW_ID -> {
                        repository.replaceServerEndpoint(
                            oldProfile = requireNotNull(oldProfile),
                            newProfile = profile,
                            activate = activate,
                        ).getOrThrow()
                    }
                    ServerCommitMode.UPDATE_ENDPOINT_IN_PLACE -> {
                        repository.updateServerEndpointInPlace(
                            oldProfile = requireNotNull(oldProfile),
                            updatedProfile = profile,
                            activate = activate,
                        ).getOrThrow()
                    }
                    ServerCommitMode.SAVE -> {
                        repository.saveServer(profile, activate = activate).getOrThrow()
                    }
                }
                profile
            }.onSuccess { profile ->
                // Config is durable now; avatar cleanup stays inside the same
                // mutex so a following setAvatar cannot race with old deletes.
                val cleanupFailed = stagedAvatar?.let {
                    avatarStore.commitStaged(it).isFailure
                } ?: false
                if (profile.avatarUri == null) {
                    avatarStore.delete(profile.id)
                }
                if (replaceWithNewId) {
                    avatarStore.delete(oldProfile.id)
                }
                _uiState.update { state ->
                    val cardsWithoutOld = if (replaceWithNewId) {
                        state.cards.filterNot { it.profile.id == oldProfile.id }
                    } else {
                        state.cards
                    }
                    val existingCard = cardsWithoutOld.firstOrNull { it.profile.id == profile.id }
                    val updatedCard = (existingCard ?: ServerCardUi(
                        profile = profile,
                        isActive = activate,
                    )).copy(
                        profile = profile,
                        isActive = existingCard?.isActive == true || activate,
                        isTesting = false,
                        snapshot = null,
                        error = null,
                        lastUpdatedAt = null,
                    )
                    val cards = if (existingCard == null) {
                        cardsWithoutOld + updatedCard
                    } else {
                        cardsWithoutOld.map { card ->
                            if (card.profile.id == profile.id) updatedCard else card
                        }
                    }
                    state.copy(
                        cards = cards,
                        formSaving = false,
                        formMode = ServerFormMode.None,
                        editingId = null,
                        formTargetId = null,
                        formSnapshot = null,
                        formError = if (cleanupFailed) {
                            ServerError.AvatarFailed
                        } else {
                            null
                        },
                        pendingEndpointChange = null,
                        expandedId = profile.id,
                    )
                }
                // DataStore/combine may not have merged this profile yet. Probe
                // the newly saved endpoint directly so a corrected config can
                // recover without waiting for another UI event.
                refreshProfile(profile, silent = true)
            }.onFailure { error ->
                stagedAvatar?.let { staged ->
                    avatarStore.rollbackStaged(staged).onFailure {
                        _uiState.update { state ->
                            state.copy(formError = ServerError.AvatarFailed)
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        formSaving = false,
                        formError = when {
                            error is AvatarPreparationException -> ServerError.AvatarFailed
                            error.isCacheIdentityFailure() -> ServerError.CacheIdentityUnknown
                            else -> ServerError.Unknown
                        },
                        pendingEndpointChange = null,
                    )
                }
            }
            }
        }
    }

    fun setActive(profile: ServerProfile) {
        viewModelScope.launch {
            repository.setActive(profile.id)
            refreshCard(profile.id)
        }
    }

    fun delete(profile: ServerProfile) {
        viewModelScope.launch {
            avatarMutex.withLock {
                repository.deleteServer(profile.id)
                avatarStore.delete(profile.id)
            }
            _uiState.update {
                if (it.expandedId == profile.id) it.copy(expandedId = null) else it
            }
        }
    }

    private fun validateForm(): ServerConfig? {
        val form = _uiState.value.form
        val validation = ServerFormPolicy.validate(form)
        _uiState.update {
            it.copy(
                form = form.copy(
                    hostError = validation.hostError,
                    portError = validation.portError,
                ),
                formError = null,
            )
        }
        return validation.config
    }

    private fun updateForm(transform: (ServerForm) -> ServerForm) {
        _uiState.update {
            it.copy(form = transform(it.form), formError = null, formSnapshot = null)
        }
    }

    private fun Throwable.toServerError(): ServerError =
        when (this) {
            is ServerConfigException -> when (failure) {
                ServerConfigFailure.CacheIdentityConflict,
                ServerConfigFailure.CacheIdentityMismatch,
                -> ServerError.CacheIdentityUnknown
                else -> ServerError.Unknown
            }
            else -> when (toServerConnectionFailure()) {
                ServerConnectionFailure.INVALID_CONFIG -> ServerError.InvalidConfig
                ServerConnectionFailure.UNREACHABLE -> ServerError.Unreachable
                ServerConnectionFailure.TIMEOUT -> ServerError.Timeout
                ServerConnectionFailure.HTTP -> ServerError.Http
                ServerConnectionFailure.PARSE -> ServerError.Parse
                ServerConnectionFailure.INVALID_RESPONSE -> ServerError.InvalidResponse
                ServerConnectionFailure.UNKNOWN -> ServerError.Unknown
            }
        }

    private fun Throwable.isCacheIdentityFailure(): Boolean =
        this is ServerConfigException &&
            (failure == ServerConfigFailure.CacheIdentityConflict ||
                failure == ServerConfigFailure.CacheIdentityMismatch)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ServerViewModel(
                    repository = container.serverRepository,
                    avatarStore = container.serverAvatarStore,
                )
            }
        }
    }
}

private class AvatarPreparationException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
