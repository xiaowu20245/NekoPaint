package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.workflow.PromptTagCatalog
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PromptLexiconRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @After
    fun resetCatalog() {
        PromptTagCatalog.setOverlaySuggestions(emptyList(), emptyList())
    }

    @Test
    fun `addCustomTag persists zh and aliases and reloads`() = runTest {
        val dir = tempFolder.newFolder("lexicon_persist")
        val repo = PromptLexiconRepository(filesDir = dir, json = json)
        repo.load()

        val added = repo.addCustomTag(
            tag = "cat_ears",
            zh = "猫耳",
            aliases = listOf("喵耳", "猫耳", "cat ears"),
        ).getOrThrow()

        assertEquals("cat_ears", added.tag)
        assertEquals("猫耳", added.zh)
        assertEquals(listOf("喵耳", "cat ears"), added.aliases)

        val reloaded = PromptLexiconRepository(filesDir = dir, json = json)
        reloaded.load()

        assertEquals(1, reloaded.state.value.customCount)
        assertEquals("猫耳", PromptTagCatalog.zhFor("cat_ears"))
        assertEquals("cat_ears", PromptTagCatalog.translateChinese("喵耳"))
    }

    @Test
    fun `custom tag can override built in entry and restores on delete`() = runTest {
        val dir = tempFolder.newFolder("lexicon_override")
        val repo = PromptLexiconRepository(filesDir = dir, json = json)
        repo.load()

        val added = repo.addCustomTag(
            tag = "fox ears",
            zh = "九尾狐耳",
            aliases = listOf("毛绒狐耳"),
        )
        assertTrue(added.isSuccess)
        assertEquals("九尾狐耳", PromptTagCatalog.zhFor("fox ears"))
        assertEquals("fox ears", PromptTagCatalog.translateChinese("毛绒狐耳"))

        assertTrue(repo.removeCustomTag("fox ears").isSuccess)
        assertEquals("狐狸耳朵", PromptTagCatalog.zhFor("fox ears"))
    }

    @Test
    fun `updateCustomTag edits fields in place and rejects conflicting renames`() = runTest {
        val dir = tempFolder.newFolder("lexicon_update")
        val repo = PromptLexiconRepository(filesDir = dir, json = json)
        repo.load()

        assertTrue(repo.addCustomTag("alpha_tag", "甲", listOf("a1")).isSuccess)
        assertTrue(repo.addCustomTag("beta_tag", "乙", listOf("b1")).isSuccess)

        val updated = repo.updateCustomTag(
            originalTag = "alpha_tag",
            newTag = "alpha_renamed",
            zh = "甲新",
            aliases = listOf("a2", "甲新"),
        ).getOrThrow()

        assertEquals("alpha_renamed", updated.tag)
        assertEquals(
            listOf("alpha_renamed", "beta_tag"),
            repo.state.value.customTags.map { it.tag },
        )
        assertEquals("甲新", PromptTagCatalog.zhFor("alpha_renamed"))
        assertEquals("alpha_renamed", PromptTagCatalog.translateChinese("a2"))

        val conflict = repo.updateCustomTag(
            originalTag = "alpha_renamed",
            newTag = "BETA_TAG",
            zh = "冲突",
        )
        assertTrue(conflict.isFailure)
        assertTrue(repo.addCustomTag("BETA_TAG", "重复").isFailure)
    }
}
