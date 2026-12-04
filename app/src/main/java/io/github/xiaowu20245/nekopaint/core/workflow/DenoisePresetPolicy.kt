package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import kotlin.math.abs

enum class DenoisePresetKind {
    SUBTLE,
    LIGHT,
    REWORK,
    SKETCH,
    FULL,
}

data class DenoisePreset(
    val kind: DenoisePresetKind,
    val valueText: String,
    val value: Double,
)

/**
 * 采样组重绘幅度（denoise）的常用档位快捷条。
 */
object DenoisePresetPolicy {

    val DEFAULT_PRESETS: List<DenoisePreset> = listOf(
        DenoisePreset(kind = DenoisePresetKind.SUBTLE, valueText = "0.35", value = 0.35),
        DenoisePreset(kind = DenoisePresetKind.LIGHT, valueText = "0.55", value = 0.55),
        DenoisePreset(kind = DenoisePresetKind.REWORK, valueText = "0.75", value = 0.75),
        DenoisePreset(kind = DenoisePresetKind.SKETCH, valueText = "0.85", value = 0.85),
        DenoisePreset(kind = DenoisePresetKind.FULL, valueText = "1.0", value = 1.0),
    )

    fun findTargetCandidate(candidates: List<ParameterCandidate>): ParameterCandidate? {
        val matches = candidates.filter {
            !it.readOnly &&
                it.type == ParameterType.FLOAT &&
                it.inputName == "denoise"
        }
        if (matches.isEmpty()) return null
        if (matches.size == 1) return matches.first()
        return matches.firstOrNull { candidate ->
            val numeric = candidate.value.trim().toDoubleOrNull()
            numeric != null && numeric < 0.99
        } ?: matches.last()
    }

    fun matchesPreset(
        candidate: ParameterCandidate,
        preset: DenoisePreset,
    ): Boolean {
        val current = candidate.value.trim().toDoubleOrNull() ?: return false
        return abs(current - preset.value) < 0.005
    }
}
