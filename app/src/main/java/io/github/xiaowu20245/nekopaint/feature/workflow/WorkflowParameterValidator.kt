package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.R
import io.github.xiaowu20245.nekopaint.core.model.workflow.DynamicReferenceImageConfig
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterCandidate
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import io.github.xiaowu20245.nekopaint.core.workflow.lora.LoraStackCodec

/**
 * 工作流表单数值与必填校验的唯一入口（提交与保存/存预设共用）。
 *
 * - 统一过滤 `NaN` / `Infinity` 与超限约束，防止非法浮点写入 JSON。
 * - 高级模式下的 [ParameterType.UNKNOWN] 若原始默认值为整数或小数，也按数值校验。
 */
internal object WorkflowParameterValidator {

    fun validateForSubmit(template: WorkflowTemplate): Map<String, FieldError> {
        val errors = mutableMapOf<String, FieldError>()
        for (candidate in template.selectedCandidates) {
            if (candidate.readOnly) continue
            validateSelectedCandidate(candidate)?.let { errors[candidate.id] = it }
        }
        validateDynamicReference(template, requireImage = true)?.let {
            errors[DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID] = it
        }
        return errors
    }

    fun validateForSave(template: WorkflowTemplate): Map<String, FieldError> {
        val errors = mutableMapOf<String, FieldError>()
        for (candidate in template.candidates) {
            if (candidate.readOnly) continue
            val value = candidate.value.trim()
            val error = if (candidate.selected) {
                when (candidate.type) {
                    ParameterType.IMAGE -> null
                    ParameterType.ENUM -> if (
                        value.isNotEmpty() &&
                        candidate.constraints.options.isNotEmpty() &&
                        value !in candidate.constraints.options
                    ) {
                        FieldError.Local(R.string.workflow_invalid_enum)
                    } else {
                        null
                    }
                    else -> validateSelectedCandidate(candidate)
                }
            } else if (value.isNotEmpty()) {
                validateNonBlankScalar(candidate, value)
            } else {
                null
            }
            if (error != null) {
                errors[candidate.id] = error
            }
        }
        validateDynamicReference(template, requireImage = false)?.let {
            errors[DynamicReferenceImageConfig.VIRTUAL_CANDIDATE_ID] = it
        }
        return errors
    }

    private fun validateDynamicReference(
        template: WorkflowTemplate,
        requireImage: Boolean,
    ): FieldError? {
        if (template.compatibility?.dynamicReferenceTarget == null) return null
        val ref = template.dynamicReferenceImage ?: return null
        if (!ref.denoise.isFinite() || ref.denoise !in 0.01..1.0) {
            return FieldError.Local(R.string.workflow_invalid_float)
        }
        if (requireImage && ref.enabled && ref.image.isBlank()) {
            return FieldError.Local(R.string.workflow_dynamic_ref_image_required)
        }
        return null
    }

    private fun validateSelectedCandidate(candidate: ParameterCandidate): FieldError? {
        val value = candidate.value.trim()
        return when (candidate.type) {
            ParameterType.INT -> validateInt(candidate, value)
            ParameterType.FLOAT -> validateFloat(candidate, value)
            ParameterType.ENUM -> when {
                value.isEmpty() -> FieldError.Local(R.string.workflow_field_required)
                candidate.constraints.options.isNotEmpty() &&
                    value !in candidate.constraints.options ->
                    FieldError.Local(R.string.workflow_invalid_enum)
                else -> null
            }

            ParameterType.IMAGE -> if (value.isEmpty()) {
                FieldError.Local(R.string.workflow_field_required)
            } else {
                null
            }

            ParameterType.LORA_STACK -> if (value.isNotEmpty() && !LoraStackCodec.isValid(value)) {
                FieldError.Local(R.string.workflow_lora_invalid_stack)
            } else {
                null
            }

            ParameterType.UNKNOWN -> validateUnknownIfNumeric(candidate, value)

            ParameterType.BOOLEAN,
            ParameterType.TEXT,
            ParameterType.MULTILINE_TEXT,
            -> null
        }
    }

    private fun validateNonBlankScalar(
        candidate: ParameterCandidate,
        value: String,
    ): FieldError? = when (candidate.type) {
        ParameterType.INT -> if (value.toLongOrNull() == null) {
            FieldError.Local(R.string.workflow_invalid_int)
        } else {
            null
        }

        ParameterType.FLOAT -> if (value.toDoubleOrNull()?.isFinite() != true) {
            FieldError.Local(R.string.workflow_invalid_float)
        } else {
            null
        }

        ParameterType.LORA_STACK -> if (!LoraStackCodec.isValid(value)) {
            FieldError.Local(R.string.workflow_lora_invalid_stack)
        } else {
            null
        }

        ParameterType.UNKNOWN -> validateUnknownIfNumeric(candidate, value)

        ParameterType.BOOLEAN,
        ParameterType.TEXT,
        ParameterType.MULTILINE_TEXT,
        ParameterType.ENUM,
        ParameterType.IMAGE,
        -> null
    }

    private fun validateInt(candidate: ParameterCandidate, value: String): FieldError? {
        val number = value.toLongOrNull() ?: return FieldError.Local(R.string.workflow_invalid_int)
        val min = candidate.constraints.min?.takeIf { it.isFinite() }
        val max = candidate.constraints.max?.takeIf { it.isFinite() }
        return when {
            min != null && number < min -> FieldError.Local(R.string.workflow_out_of_range)
            max != null && number > max -> FieldError.Local(R.string.workflow_out_of_range)
            else -> null
        }
    }

    private fun validateFloat(candidate: ParameterCandidate, value: String): FieldError? {
        val number = value.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: return FieldError.Local(R.string.workflow_invalid_float)
        val min = candidate.constraints.min?.takeIf { it.isFinite() }
        val max = candidate.constraints.max?.takeIf { it.isFinite() }
        return when {
            min != null && number < min -> FieldError.Local(R.string.workflow_out_of_range)
            max != null && number > max -> FieldError.Local(R.string.workflow_out_of_range)
            else -> null
        }
    }

    private fun validateUnknownIfNumeric(candidate: ParameterCandidate, value: String): FieldError? {
        val baseline = candidate.defaultValue.trim()
        if (baseline.isEmpty()) return null
        return when {
            baseline.toLongOrNull() != null -> if (value.toLongOrNull() == null) {
                FieldError.Local(R.string.workflow_invalid_int)
            } else {
                null
            }

            baseline.toDoubleOrNull()?.isFinite() == true -> {
                if (value.toDoubleOrNull()?.isFinite() != true) {
                    FieldError.Local(R.string.workflow_invalid_float)
                } else {
                    null
                }
            }

            else -> null
        }
    }
}
