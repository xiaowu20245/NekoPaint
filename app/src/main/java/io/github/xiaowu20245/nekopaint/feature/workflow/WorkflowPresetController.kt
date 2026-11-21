package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowPreset
import io.github.xiaowu20245.nekopaint.core.workflow.WorkflowPresetMatcher
import io.github.xiaowu20245.nekopaint.data.repository.WorkflowRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal class WorkflowPresetController(
    private val state: MutableStateFlow<WorkflowDetailUiState>,
    private val repository: WorkflowRepository,
    private val scope: CoroutineScope,
) {

    fun selectPreset(presetId: String?) {
        val current = state.value.template ?: return
        val nextCandidates = if (presetId == null) {
            WorkflowPresetMatcher.resetToDefault(current.candidates)
        } else {
            val preset = current.presets.firstOrNull { it.id == presetId } ?: return
            WorkflowPresetMatcher.applyPreset(current.candidates, preset)
        }
        state.update {
            it.copy(
                fieldErrors = emptyMap(),
                submission = null,
                submitError = null,
                errorRes = null,
            )
        }
        scope.launch {
            repository.patchApplyPreset(current.id, nextCandidates, presetId)
                .onSuccess { saved ->
                    val flags = WorkflowDirtyPolicy.selectPreset()
                    state.update {
                        it.copy(
                            template = saved,
                            dirty = flags.dirty,
                            saved = flags.saved,
                            fieldErrors = emptyMap(),
                            submission = null,
                            submitError = null,
                        )
                    }
                }
                .onFailure {
                    state.update { state ->
                        state.copy(errorRes = R.string.workflow_error_generic)
                    }
                }
        }
    }

    fun saveNewPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val current = state.value.template ?: return
        val newPreset = WorkflowPreset(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            entries = WorkflowPresetMatcher.buildEntries(current.candidates),
            updatedAt = System.currentTimeMillis(),
        )
        scope.launch {
            repository.patchSavePreset(current.id, newPreset, current.candidates)
                .onSuccess { saved ->
                    val flags = WorkflowDirtyPolicy.saveNewPreset()
                    state.update {
                        it.copy(
                            template = saved,
                            dirty = flags.dirty,
                            saved = flags.saved,
                            presetNotice = PresetNotice.Saved(trimmed),
                            errorRes = null,
                        )
                    }
                }
                .onFailure {
                    state.update { state ->
                        state.copy(errorRes = R.string.workflow_error_generic)
                    }
                }
        }
    }

    fun renameActivePreset(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val current = state.value.template ?: return
        val activeId = current.activePresetId ?: return
        val updatedPreset = current.presets.firstOrNull { it.id == activeId }
            ?.copy(name = trimmed, updatedAt = System.currentTimeMillis())
            ?: return
        scope.launch {
            repository.patchPreset(current.id, updatedPreset)
                .onSuccess { saved ->
                    state.update { state ->
                        state.copy(
                            template = state.template?.copy(
                                presets = saved.presets,
                                activePresetId = saved.activePresetId,
                            ) ?: saved,
                            presetNotice = PresetNotice.Updated(trimmed),
                        )
                    }
                }
                .onFailure {
                    state.update { state ->
                        state.copy(errorRes = R.string.workflow_error_generic)
                    }
                }
        }
    }

    fun deleteActivePreset() {
        val current = state.value.template ?: return
        val activeId = current.activePresetId ?: return
        scope.launch {
            repository.deletePreset(current.id, activeId)
                .onSuccess { saved ->
                    state.update { state ->
                        state.copy(
                            template = state.template?.copy(
                                presets = saved.presets,
                                activePresetId = saved.activePresetId,
                            ) ?: saved,
                            presetNotice = PresetNotice.Deleted,
                        )
                    }
                }
                .onFailure {
                    state.update { state ->
                        state.copy(errorRes = R.string.workflow_error_generic)
                    }
                }
        }
    }

    fun clearPresetNotice() {
        state.update { it.copy(presetNotice = null) }
    }

}
