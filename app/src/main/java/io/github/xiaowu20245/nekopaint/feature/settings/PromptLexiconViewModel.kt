package io.github.xiaowu20245.nekopaint.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.workflow.CustomPromptTag
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import io.github.xiaowu20245.nekopaint.core.workflow.parseCustomAliases
import io.github.xiaowu20245.nekopaint.data.repository.PromptLexiconRepository
import io.github.xiaowu20245.nekopaint.data.repository.PromptTagGroupRepository
import io.github.xiaowu20245.nekopaint.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PromptLexiconNotice {
    data class Imported(val fileName: String, val count: Int) : PromptLexiconNotice
    data object Cleared : PromptLexiconNotice
    data class Exported(val count: Int) : PromptLexiconNotice
    data class CustomTagAdded(val tag: String) : PromptLexiconNotice
    data class CustomTagUpdated(val tag: String) : PromptLexiconNotice
    data class CustomTagRemoved(val tag: String) : PromptLexiconNotice
    data class TagGroupSaved(val name: String) : PromptLexiconNotice
    data class TagGroupDeleted(val name: String) : PromptLexiconNotice
    data class Failed(val message: String) : PromptLexiconNotice
}

data class PromptLexiconUiState(
    val builtInCount: Int = PromptTagCatalog.builtInCount,
    val externalCount: Int = 0,
    val customCount: Int = 0,
    val customTags: List<CustomPromptTag> = emptyList(),
    val tagGroups: List<PromptTagGroup> = emptyList(),
    val fileName: String = "",
    val importing: Boolean = false,
    val clearing: Boolean = false,
    val exporting: Boolean = false,
    val savingCustom: Boolean = false,
    val removingCustomTag: String? = null,
    val notice: PromptLexiconNotice? = null,
)

class PromptLexiconViewModel(
    private val repository: PromptLexiconRepository,
    private val promptTagGroupRepository: PromptTagGroupRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PromptLexiconUiState())
    val uiState: StateFlow<PromptLexiconUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            promptTagGroupRepository.ensureLoaded()
        }
        viewModelScope.launch {
            promptTagGroupRepository.groups.collect { groups ->
                _uiState.update { it.copy(tagGroups = groups) }
            }
        }
        viewModelScope.launch {
            repository.state.collect { state ->
                _uiState.update {
                    it.copy(
                        builtInCount = PromptTagCatalog.builtInCount,
                        externalCount = state.externalCount,
                        customCount = state.customCount,
                        customTags = state.customTags,
                        fileName = state.fileName,
                    )
                }
            }
        }
    }

    fun import(uri: Uri) {
        if (_uiState.value.importing) return
        viewModelScope.launch {
            _uiState.update { it.copy(importing = true) }
            repository.import(uri)
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            importing = false,
                            notice = PromptLexiconNotice.Imported(
                                fileName = result.fileName,
                                count = result.addedCount,
                            ),
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            importing = false,
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "导入失败",
                            ),
                        )
                    }
                }
        }
    }

    fun clearExternal() {
        if (_uiState.value.clearing) return
        viewModelScope.launch {
            _uiState.update { it.copy(clearing = true) }
            runCatching { repository.clear() }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            clearing = false,
                            notice = PromptLexiconNotice.Cleared,
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            clearing = false,
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "清空失败",
                            ),
                        )
                    }
                }
        }
    }

    fun addCustomTag(tag: String, zh: String, aliasesRaw: String = "") {
        if (_uiState.value.savingCustom) return
        val value = tag.trim()
        if (value.isBlank()) {
            _uiState.update {
                it.copy(notice = PromptLexiconNotice.Failed("标签不能为空"))
            }
            return
        }
        if (_uiState.value.customTags.any { it.tag.equals(value, ignoreCase = true) }) {
            _uiState.update {
                it.copy(notice = PromptLexiconNotice.Failed("标签已存在"))
            }
            return
        }
        val aliases = parseCustomAliases(aliasesRaw, excludeZh = zh.trim())
        viewModelScope.launch {
            _uiState.update { it.copy(savingCustom = true) }
            repository.addCustomTag(value, zh, aliases)
                .onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            savingCustom = false,
                            notice = PromptLexiconNotice.CustomTagAdded(saved.tag),
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            savingCustom = false,
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "添加标签失败",
                            ),
                        )
                    }
                }
        }
    }

    fun updateCustomTag(
        originalTag: String,
        newTag: String,
        zh: String,
        aliasesRaw: String = "",
    ) {
        if (_uiState.value.savingCustom) return
        val original = originalTag.trim()
        val value = newTag.trim()
        if (value.isBlank()) {
            _uiState.update {
                it.copy(notice = PromptLexiconNotice.Failed("标签不能为空"))
            }
            return
        }
        val hasDuplicate = _uiState.value.customTags.any { entry ->
            !entry.tag.equals(original, ignoreCase = true) &&
                entry.tag.equals(value, ignoreCase = true)
        }
        if (hasDuplicate) {
            _uiState.update {
                it.copy(notice = PromptLexiconNotice.Failed("标签已存在"))
            }
            return
        }
        val aliases = parseCustomAliases(aliasesRaw, excludeZh = zh.trim())
        viewModelScope.launch {
            _uiState.update { it.copy(savingCustom = true) }
            repository.updateCustomTag(original, value, zh, aliases)
                .onSuccess { saved ->
                    _uiState.update {
                        it.copy(
                            savingCustom = false,
                            notice = PromptLexiconNotice.CustomTagUpdated(saved.tag),
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            savingCustom = false,
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "保存标签失败",
                            ),
                        )
                    }
                }
        }
    }

    fun removeCustomTag(tag: String) {
        if (_uiState.value.removingCustomTag != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(removingCustomTag = tag) }
            repository.removeCustomTag(tag)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            removingCustomTag = null,
                            notice = PromptLexiconNotice.CustomTagRemoved(tag),
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            removingCustomTag = null,
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "删除标签失败",
                            ),
                        )
                    }
                }
        }
    }

    fun exportTagGroups(uri: Uri) {
        if (_uiState.value.exporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(exporting = true) }
            val groups = runCatching {
                promptTagGroupRepository.ensureLoaded()
            }.getOrDefault(emptyList())
            repository.exportTagGroups(uri, groups)
                .onSuccess { count ->
                    _uiState.update {
                        it.copy(
                            exporting = false,
                            notice = PromptLexiconNotice.Exported(count),
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            exporting = false,
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "导出失败",
                            ),
                        )
                    }
                }
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun saveTagGroup(
        editingId: String?,
        name: String,
        tags: List<String>,
    ) {
        viewModelScope.launch {
            promptTagGroupRepository.saveGroup(id = editingId, name = name, tags = tags)
                .onSuccess { saved ->
                    _uiState.update {
                        it.copy(notice = PromptLexiconNotice.TagGroupSaved(saved.name))
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "保存标签组失败",
                            ),
                        )
                    }
                }
        }
    }

    fun deleteTagGroup(group: PromptTagGroup) {
        viewModelScope.launch {
            promptTagGroupRepository.deleteGroup(group.id)
                .onSuccess {
                    _uiState.update {
                        it.copy(notice = PromptLexiconNotice.TagGroupDeleted(group.name))
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            notice = PromptLexiconNotice.Failed(
                                throwable.message ?: "删除标签组失败",
                            ),
                        )
                    }
                }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PromptLexiconViewModel(
                    repository = container.promptLexiconRepository,
                    promptTagGroupRepository = container.promptTagGroupRepository,
                )
            }
        }
    }
}
