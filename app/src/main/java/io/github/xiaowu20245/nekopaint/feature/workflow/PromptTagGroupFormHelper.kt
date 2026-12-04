package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import io.github.xiaowu20245.nekopaint.core.workflow.PromptPartWeightCodec

internal enum class TagGroupNameValidation {
    VALID,
    BLANK,
    CONTAINS_COMMA,
    DUPLICATE_CONFLICT,
    WILL_OVERWRITE,
}

internal fun normalizeTagGroupName(raw: String): String =
    raw.trim().removePrefix("#").trim()

internal fun validateTagGroupName(
    rawName: String,
    existingGroups: List<PromptTagGroup>,
    editingGroupId: String?,
): TagGroupNameValidation {
    val clean = normalizeTagGroupName(rawName)
    if (clean.isEmpty()) return TagGroupNameValidation.BLANK
    if (clean.any { it == ',' || it == '，' || it == '、' }) {
        return TagGroupNameValidation.CONTAINS_COMMA
    }
    val match = existingGroups.firstOrNull { it.name.equals(clean, ignoreCase = true) }
    return when {
        match == null -> TagGroupNameValidation.VALID
        editingGroupId != null && match.id == editingGroupId -> TagGroupNameValidation.VALID
        editingGroupId != null -> TagGroupNameValidation.DUPLICATE_CONFLICT
        else -> TagGroupNameValidation.WILL_OVERWRITE
    }
}

internal fun parseTagGroupTags(raw: String): List<String> =
    PromptPartWeightCodec.splitPromptParts(normalizePromptCommas(raw))

internal fun extractSelectablePromptTags(
    promptParts: List<String>,
    existingGroups: List<PromptTagGroup>,
): List<String> {
    val groupNames = existingGroups.mapTo(HashSet()) { "#${it.name.lowercase()}" }
    return promptParts
        .map { it.trim() }
        .filter { part ->
            part.isNotEmpty() &&
                !part.startsWith("#") &&
                part.lowercase() !in groupNames
        }
        .distinct()
}

internal fun replacePromptPartsWithGroup(
    promptParts: List<String>,
    pickedTags: List<String>,
    groupName: String,
): String {
    val cleanName = normalizeTagGroupName(groupName)
    if (cleanName.isEmpty() || pickedTags.isEmpty()) {
        return promptParts.joinToString(", ")
    }
    val placeholder = "#$cleanName"
    val pickedSet = pickedTags.mapTo(HashSet()) { it.trim() }
    val result = mutableListOf<String>()
    var groupAdded = false
    promptParts.forEach { part ->
        val trimmed = part.trim()
        when {
            trimmed == placeholder -> {
                if (!groupAdded) {
                    result.add(placeholder)
                    groupAdded = true
                }
            }
            trimmed in pickedSet -> {
                if (!groupAdded) {
                    result.add(placeholder)
                    groupAdded = true
                }
            }
            trimmed.isNotEmpty() -> result.add(trimmed)
        }
    }
    return result.joinToString(", ")
}

internal fun renameGroupReferenceInPrompt(
    promptValue: String,
    oldName: String,
    newName: String,
): String {
    val cleanOld = normalizeTagGroupName(oldName)
    val cleanNew = normalizeTagGroupName(newName)
    if (cleanOld.isEmpty() || cleanNew.isEmpty() || cleanOld == cleanNew) {
        return promptValue
    }
    val regex = Regex(
        "(?<![#\\p{L}\\p{N}_])#" +
            Regex.escape(cleanOld) +
            "(?![\\p{L}\\p{N}_])",
    )
    return regex.replace(promptValue) { "#$cleanNew" }
}

internal fun filterTagGroups(
    groups: List<PromptTagGroup>,
    query: String,
): List<PromptTagGroup> {
    val keyword = query.trim()
    if (keyword.isEmpty()) return groups
    return groups.filter { group ->
        group.name.contains(keyword, ignoreCase = true) ||
            group.tags.any { it.contains(keyword, ignoreCase = true) }
    }
}
