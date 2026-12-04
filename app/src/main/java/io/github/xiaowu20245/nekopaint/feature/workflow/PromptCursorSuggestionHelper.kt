package io.github.xiaowu20245.nekopaint.feature.workflow

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagSuggestion

internal val PROMPT_SEGMENT_DELIMITERS = charArrayOf(',', '，', '、')

internal data class PromptCursorSegment(
    val segmentStart: Int,
    val segmentEnd: Int,
    val query: String,
    val hasFollowingDelimiter: Boolean,
)

/**
 * 按当前光标位置提取所在分隔符（`,`、`、`）区间，用于跟随光标触发提示词联想。
 * 跨分隔符框选时返回 null，避免误替换多段内容。
 */
internal fun extractCursorSegment(text: String, selection: TextRange): PromptCursorSegment? {
    val start = selection.min.coerceIn(0, text.length)
    val end = selection.max.coerceIn(0, text.length)
    if (start != end && text.substring(start, end).any { it in PROMPT_SEGMENT_DELIMITERS }) {
        return null
    }

    var prevDelimiter = -1
    for (index in (start - 1) downTo 0) {
        if (text[index] in PROMPT_SEGMENT_DELIMITERS) {
            prevDelimiter = index
            break
        }
    }

    var nextDelimiter = -1
    for (index in end until text.length) {
        if (text[index] in PROMPT_SEGMENT_DELIMITERS) {
            nextDelimiter = index
            break
        }
    }

    val segmentStart = prevDelimiter + 1
    val segmentEnd = if (nextDelimiter >= 0) nextDelimiter else text.length
    val query = text.substring(segmentStart, segmentEnd).trim()
    return PromptCursorSegment(
        segmentStart = segmentStart,
        segmentEnd = segmentEnd,
        query = query,
        hasFollowingDelimiter = nextDelimiter >= 0,
    )
}

/** 用选中的提示词原地替换光标所在词段，并把光标停在插入词段后方。 */
internal fun replaceCursorSegment(
    text: String,
    segment: PromptCursorSegment,
    insert: String,
): TextFieldValue {
    val before = text.substring(0, segment.segmentStart)
    val after = text.substring(segment.segmentEnd)
    val leadingSpace = if (before.isNotEmpty() && !before.endsWith(' ')) " " else ""
    val trailingSeparator = if (segment.hasFollowingDelimiter) "" else ", "
    val insertedPart = "$leadingSpace$insert$trailingSeparator"
    val nextText = before + insertedPart + after
    val cursor = before.length + insertedPart.length
    return TextFieldValue(
        text = nextText,
        selection = TextRange(cursor.coerceIn(0, nextText.length)),
    )
}

/** 从辅助输入框移除已通过词库联想直接加入主框的词段。 */
internal fun removeCursorSegment(
    text: String,
    segment: PromptCursorSegment,
): TextFieldValue {
    val beforeRaw = text.substring(0, segment.segmentStart)
    val afterRaw = text.substring(segment.segmentEnd)
    val before: String
    val after: String
    when {
        afterRaw.isNotEmpty() && afterRaw.first() in PROMPT_SEGMENT_DELIMITERS -> {
            before = beforeRaw
            after = afterRaw.drop(1).trimStart()
        }
        beforeRaw.isNotEmpty() && beforeRaw.last() in PROMPT_SEGMENT_DELIMITERS -> {
            before = beforeRaw.dropLast(1).trimEnd()
            after = afterRaw.trimStart()
        }
        else -> {
            before = beforeRaw.trimEnd()
            after = afterRaw.trimStart()
        }
    }
    val (nextText, rawCursor) = if (before.endsWith(',') && after.isNotEmpty()) {
        "$before $after" to (before.length + 1)
    } else {
        (before + after).trim() to before.length
    }
    return TextFieldValue(
        text = nextText,
        selection = TextRange(rawCursor.coerceIn(0, nextText.length)),
    )
}

/** 命中别名且主中文释义未包含关键词时，在副文案标出命中的别名。 */
internal fun formatSuggestionSecondary(
    suggestion: PromptTagSuggestion,
    query: String,
): String {
    val keyword = query.trim()
    if (keyword.isNotEmpty() && !suggestion.zh.contains(keyword, ignoreCase = true)) {
        val aliases = suggestion.aliases
        val matchedAlias = aliases.firstOrNull { it.equals(keyword, ignoreCase = true) }
            ?: aliases.firstOrNull { it.startsWith(keyword, ignoreCase = true) }
            ?: aliases.firstOrNull { it.contains(keyword, ignoreCase = true) }
        if (!matchedAlias.isNullOrBlank()) {
            return if (suggestion.zh.isNotBlank()) {
                "${suggestion.zh} · $matchedAlias"
            } else {
                matchedAlias
            }
        }
    }
    return suggestion.zh.ifBlank { suggestion.aliases.firstOrNull().orEmpty() }
}
