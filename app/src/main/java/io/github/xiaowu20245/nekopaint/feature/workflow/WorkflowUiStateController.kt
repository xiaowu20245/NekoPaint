package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.data.repository.WorkflowRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class WorkflowUiStateController(
    private val templateId: String,
    private val state: MutableStateFlow<WorkflowDetailUiState>,
    private val repository: WorkflowRepository,
    private val scope: CoroutineScope,
) {

    fun showRawJson() {
        scope.launch {
            val raw = runCatching { repository.readApiJson(templateId) }.getOrNull()
            state.update { it.copy(rawJsonVisible = true, rawJson = raw) }
        }
    }

    fun dismissRawJson() {
        state.update { it.copy(rawJsonVisible = false) }
    }

    fun clearSubmission() {
        state.update { it.copy(submission = null) }
    }

    fun clearSubmitError() {
        state.update { it.copy(submitError = null, fieldErrors = emptyMap()) }
    }

    fun clearSaved() {
        state.update { it.copy(saved = false) }
    }

    fun clearSavedNotice() {
        state.update { it.copy(savedNotice = false) }
    }

    fun clearError() {
        state.update { it.copy(errorRes = null) }
    }
}
