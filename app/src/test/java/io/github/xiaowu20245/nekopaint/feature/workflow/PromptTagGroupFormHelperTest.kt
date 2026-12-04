package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class PromptTagGroupFormHelperTest {

    private val existing = listOf(
        PromptTagGroup(id = "1", name = "画质", tags = listOf("masterpiece")),
        PromptTagGroup(id = "2", name = "狐娘", tags = listOf("fox ears")),
    )

    @Test
    fun `validateTagGroupName checks blank commas overwrite and edit conflicts`() {
        assertEquals(TagGroupNameValidation.BLANK, validateTagGroupName(" #  ", existing, null))
        assertEquals(TagGroupNameValidation.CONTAINS_COMMA, validateTagGroupName("a,b", existing, null))
        assertEquals(TagGroupNameValidation.CONTAINS_COMMA, validateTagGroupName("a、b", existing, null))
        assertEquals(TagGroupNameValidation.CONTAINS_COMMA, validateTagGroupName("a，b", existing, null))
        assertEquals(TagGroupNameValidation.WILL_OVERWRITE, validateTagGroupName("#画质", existing, null))
        assertEquals(TagGroupNameValidation.VALID, validateTagGroupName("画质", existing, editingGroupId = "1"))
        assertEquals(
            TagGroupNameValidation.DUPLICATE_CONFLICT,
            validateTagGroupName("画质", existing, editingGroupId = "2"),
        )
        assertEquals(TagGroupNameValidation.VALID, validateTagGroupName("光影氛围", existing, null))
    }

    @Test
    fun `parseTagGroupTags handles chinese delimiters and compound weights`() {
        assertEquals(
            listOf("1girl", "(red eyes, smile:1.2)", "fox ears", "fox tail"),
            parseTagGroupTags("1girl，(red eyes, smile:1.2)、fox ears, fox tail"),
        )
    }

    @Test
    fun `extractSelectablePromptTags excludes existing groups and duplicates`() {
        val parts = listOf("#画质", "1girl", "silver hair", "1girl", "#未定义组", "fox ears")
        assertEquals(
            listOf("1girl", "silver hair", "fox ears"),
            extractSelectablePromptTags(parts, existing),
        )
    }

    @Test
    fun `replacePromptPartsWithGroup replaces picked tags in place at first occurrence`() {
        val parts = listOf("#画质", "1girl", "silver hair", "fox ears", "looking at viewer")
        val updated = replacePromptPartsWithGroup(
            promptParts = parts,
            pickedTags = listOf("silver hair", "fox ears"),
            groupName = "#白发狐娘",
        )
        assertEquals("#画质, 1girl, #白发狐娘, looking at viewer", updated)
    }

    @Test
    fun `renameGroupReferenceInPrompt updates standalone placeholder only`() {
        val prompt = "#画质, #起手画质组, #画质_扩展, 1girl, #画质"
        assertEquals(
            "#高清画质, #起手画质组, #画质_扩展, 1girl, #高清画质",
            renameGroupReferenceInPrompt(prompt, "画质", "高清画质"),
        )
    }

    @Test
    fun `filterTagGroups matches group names and inner tags case insensitively`() {
        assertEquals(2, filterTagGroups(existing, "").size)
        assertEquals(listOf("2"), filterTagGroups(existing, "FOX").map { it.id })
        assertEquals(listOf("1"), filterTagGroups(existing, "画质").map { it.id })
        assertEquals(emptyList<PromptTagGroup>(), filterTagGroups(existing, "none"))
    }
}
