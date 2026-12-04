package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 解析后的单个提示词片段。
 *
 * [text] 为去掉外层权重括号后的核心词条，[weight] 为换算后的总权重。
 */
data class ParsedPromptPart(
    val raw: String,
    val text: String,
    val weight: Float,
    val hasWeightSyntax: Boolean,
) {
    val hasCustomWeight: Boolean
        get() = abs(weight - PromptPartWeightCodec.DEFAULT_WEIGHT) >= PromptPartWeightCodec.WEIGHT_EPSILON
}

sealed interface PromptPartSpecialKind {
    data object Normal : PromptPartSpecialKind
    data class Embedding(val name: String) : PromptPartSpecialKind
    data class InlineLora(
        val name: String,
        val modelWeight: Float,
        val clipWeight: Float? = null,
    ) : PromptPartSpecialKind
    data class DynamicChoice(val optionCount: Int) : PromptPartSpecialKind
    data class Artist(val name: String) : PromptPartSpecialKind
    data class Character(val name: String) : PromptPartSpecialKind
    data object BreakToken : PromptPartSpecialKind
}

/**
 * ComfyUI 提示词条拆分与显式/叠括号权重编解码。
 *
 * 仅拆分顶层英文逗号，保护 `(red eyes, smile:1.2)`、`{a|b}` 等复合语法；
 * `\( \)` 视为字面括号，不参与权重剥离。
 */
object PromptPartWeightCodec {

    const val DEFAULT_WEIGHT = 1.0f
    const val MIN_WEIGHT = 0.1f
    const val MAX_WEIGHT = 2.0f
    const val WEIGHT_STEP = 0.1f
    const val WEIGHT_EPSILON = 0.005f

    val WEIGHT_PRESETS: List<Float> = listOf(0.8f, 1.0f, 1.2f, 1.4f)

    private val numberPattern = Regex("^\\d*(?:\\.\\d+)?$")

    fun splitPromptParts(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        var parenDepth = 0
        var braceDepth = 0
        var angleDepth = 0
        var escaped = false
        var start = 0

        for (index in text.indices) {
            val ch = text[index]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            when (ch) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '{' -> braceDepth++
                '}' -> if (braceDepth > 0) braceDepth--
                '<' -> angleDepth++
                '>' -> if (angleDepth > 0) angleDepth--
                ',' -> if (parenDepth == 0 && braceDepth == 0 && angleDepth == 0) {
                    val segment = text.substring(start, index).trim()
                    if (segment.isNotEmpty()) {
                        result.add(segment)
                    }
                    start = index + 1
                }
            }
        }
        val tail = text.substring(start).trim()
        if (tail.isNotEmpty()) {
            result.add(tail)
        }
        return result
    }

    fun parsePart(raw: String): ParsedPromptPart {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedPromptPart(
                raw = "",
                text = "",
                weight = DEFAULT_WEIGHT,
                hasWeightSyntax = false,
            )
        }

        var current = trimmed
        var multiplier = DEFAULT_WEIGHT
        var hasWeight = false
        var resolvedWeight = DEFAULT_WEIGHT

        while (isWrappedBySingleOuterParens(current)) {
            val inner = current.substring(1, current.length - 1).trim()
            if (inner.isEmpty()) break

            val colonIndex = findLastTopLevelColon(inner)
            if (colonIndex in 1 until inner.lastIndex) {
                val beforeColon = inner.substring(0, colonIndex).trim()
                val afterColon = inner.substring(colonIndex + 1).trim()
                val explicit = parsePositiveWeight(afterColon)
                if (explicit != null && beforeColon.isNotEmpty()) {
                    resolvedWeight = roundWeight(explicit * multiplier)
                    current = beforeColon
                    hasWeight = true
                    break
                }
            }

            multiplier *= 1.1f
            resolvedWeight = roundWeight(multiplier)
            current = inner
            hasWeight = true
        }

        return ParsedPromptPart(
            raw = trimmed,
            text = current,
            weight = if (hasWeight) resolvedWeight else DEFAULT_WEIGHT,
            hasWeightSyntax = hasWeight,
        )
    }

    fun formatWeightLabel(weight: Float): String {
        val hundredths = (weight * 100f).roundToInt()
        val rounded = hundredths / 100f
        return if (hundredths % 10 == 0) {
            String.format(Locale.US, "%.1f", rounded)
        } else {
            String.format(Locale.US, "%.2f", rounded)
        }
    }

    fun formatPart(text: String, weight: Float): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val clamped = roundWeight(weight.coerceIn(MIN_WEIGHT, MAX_WEIGHT))
        if (abs(clamped - DEFAULT_WEIGHT) < WEIGHT_EPSILON) {
            return trimmed
        }
        return "($trimmed:${formatWeightLabel(clamped)})"
    }

    fun stepWeight(current: Float, delta: Float): Float {
        val nextTenths = (current * 10f).roundToInt() + (delta * 10f).roundToInt()
        return (nextTenths / 10f).coerceIn(MIN_WEIGHT, MAX_WEIGHT)
    }

    fun movePart(parts: List<String>, index: Int, delta: Int): List<String> {
        val target = index + delta
        if (index !in parts.indices || target !in parts.indices || index == target) {
            return parts
        }
        return parts.toMutableList().apply {
            val tmp = this[index]
            this[index] = this[target]
            this[target] = tmp
        }
    }

    fun expandGroupPart(parts: List<String>, index: Int, group: PromptTagGroup): List<String> {
        if (index !in parts.indices) return parts
        val expanded = group.tags.map { it.trim() }.filter { it.isNotEmpty() }
        return buildList(parts.size + expanded.size) {
            parts.forEachIndexed { idx, value ->
                if (idx == index) {
                    addAll(expanded)
                } else {
                    add(value)
                }
            }
        }
    }

    fun classifyPart(partText: String): PromptPartSpecialKind {
        val trimmed = partText.trim()
        if (trimmed.isEmpty()) return PromptPartSpecialKind.Normal
        if (trimmed == "BREAK") return PromptPartSpecialKind.BreakToken

        if (trimmed.length > 7 &&
            trimmed.startsWith("<lora:", ignoreCase = true) &&
            trimmed.endsWith(">")
        ) {
            parseInlineLoraBody(trimmed.substring(6, trimmed.length - 1))?.let { return it }
        }

        extractPrefixedName(trimmed, "embedding:")?.let {
            return PromptPartSpecialKind.Embedding(it)
        }
        extractPrefixedName(trimmed, "artist:")?.let {
            return PromptPartSpecialKind.Artist(it)
        }
        extractPrefixedName(trimmed, "character:")?.let {
            return PromptPartSpecialKind.Character(it)
        }

        val dynamicCount = countFirstDynamicChoiceOptions(trimmed)
        if (dynamicCount >= 2) {
            return PromptPartSpecialKind.DynamicChoice(dynamicCount)
        }
        return PromptPartSpecialKind.Normal
    }

    fun formatInlineLora(
        name: String,
        modelWeight: Float,
        clipWeight: Float? = null,
    ): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ""
        val clampedModel = roundWeight(modelWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT))
        return if (clipWeight != null) {
            val clampedClip = roundWeight(clipWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT))
            "<lora:$trimmed:${formatWeightLabel(clampedModel)}:${formatWeightLabel(clampedClip)}>"
        } else {
            "<lora:$trimmed:${formatWeightLabel(clampedModel)}>"
        }
    }

    private fun parseInlineLoraBody(body: String): PromptPartSpecialKind.InlineLora? {
        val segments = body.split(':')
        if (segments.size >= 3) {
            val clip = parsePositiveWeight(segments.last().trim())
            val model = parsePositiveWeight(segments[segments.size - 2].trim())
            val name = segments.dropLast(2).joinToString(":").trim()
            if (clip != null && model != null && name.isNotEmpty()) {
                return PromptPartSpecialKind.InlineLora(
                    name = name,
                    modelWeight = roundWeight(model),
                    clipWeight = roundWeight(clip),
                )
            }
        }
        if (segments.size >= 2) {
            val model = parsePositiveWeight(segments.last().trim())
            val name = segments.dropLast(1).joinToString(":").trim()
            if (model != null && name.isNotEmpty()) {
                return PromptPartSpecialKind.InlineLora(
                    name = name,
                    modelWeight = roundWeight(model),
                    clipWeight = null,
                )
            }
        }
        val name = body.trim()
        return if (name.isNotEmpty()) {
            PromptPartSpecialKind.InlineLora(name = name, modelWeight = DEFAULT_WEIGHT, clipWeight = null)
        } else {
            null
        }
    }

    private fun extractPrefixedName(text: String, prefix: String): String? {
        if (!text.startsWith(prefix, ignoreCase = true)) return null
        val name = text.substring(prefix.length).trim()
        return name.takeIf { it.isNotEmpty() }
    }

    private fun countFirstDynamicChoiceOptions(text: String): Int {
        var braceDepth = 0
        var escaped = false
        var openIndex = -1
        for (index in text.indices) {
            val ch = text[index]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            when (ch) {
                '{' -> {
                    if (braceDepth == 0) openIndex = index
                    braceDepth++
                }
                '}' -> if (braceDepth > 0) {
                    braceDepth--
                    if (braceDepth == 0 && openIndex >= 0) {
                        val inner = text.substring(openIndex + 1, index)
                        val count = countTopLevelPipeOptions(inner)
                        if (count >= 2) return count
                        openIndex = -1
                    }
                }
            }
        }
        return 0
    }

    private fun countTopLevelPipeOptions(inner: String): Int {
        var depth = 0
        var escaped = false
        var start = 0
        var count = 0
        for (index in inner.indices) {
            val ch = inner[index]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            when (ch) {
                '{' -> depth++
                '}' -> if (depth > 0) depth--
                '|' -> if (depth == 0) {
                    if (inner.substring(start, index).isNotBlank()) count++
                    start = index + 1
                }
            }
        }
        if (inner.substring(start).isNotBlank()) count++
        return count
    }

    private fun isWrappedBySingleOuterParens(text: String): Boolean {
        if (text.length < 2 || text.first() != '(' || text.last() != ')') return false
        var depth = 0
        var escaped = false
        for (index in text.indices) {
            val ch = text[index]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            when (ch) {
                '(' -> depth++
                ')' -> depth--
            }
            if (depth == 0 && index < text.lastIndex) {
                return false
            }
            if (depth < 0) {
                return false
            }
        }
        return depth == 0 && !escaped
    }

    private fun findLastTopLevelColon(text: String): Int {
        var parenDepth = 0
        var braceDepth = 0
        var angleDepth = 0
        var escaped = false
        var lastColon = -1
        for (index in text.indices) {
            val ch = text[index]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            when (ch) {
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth--
                '{' -> braceDepth++
                '}' -> if (braceDepth > 0) braceDepth--
                '<' -> angleDepth++
                '>' -> if (angleDepth > 0) angleDepth--
                ':' -> if (parenDepth == 0 && braceDepth == 0 && angleDepth == 0) {
                    lastColon = index
                }
            }
        }
        return lastColon
    }

    private fun parsePositiveWeight(value: String): Float? {
        if (value.isEmpty() || !value.any { it.isDigit() } || !numberPattern.matches(value)) {
            return null
        }
        val parsed = value.toFloatOrNull() ?: return null
        return if (parsed.isFinite() && parsed > 0f) parsed else null
    }

    private fun roundWeight(weight: Float): Float =
        (weight * 100f).roundToInt() / 100f
}
