package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.PromptTagGroup
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PromptTagGroupRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `ensureLoaded migrates legacy template groups once and deduplicates by name`() = runTest {
        val dir = tempFolder.newFolder("tag_groups")
        var legacyCalls = 0
        val legacy = listOf(
            PromptTagGroup(id = "g1", name = "画质", tags = listOf("masterpiece", "best quality")),
            PromptTagGroup(id = "g2", name = "画质", tags = listOf("best quality", "absurdres")),
            PromptTagGroup(id = "g3", name = "#光影", tags = listOf("cinematic lighting")),
        )
        val repo = PromptTagGroupRepository(
            rootDir = dir,
            json = json,
            legacyGroupsProvider = {
                legacyCalls++
                legacy
            },
        )

        val migrated = repo.ensureLoaded()
        assertEquals(1, legacyCalls)
        assertEquals(2, migrated.size)
        assertEquals("画质", migrated[0].name)
        assertEquals(listOf("masterpiece", "best quality", "absurdres"), migrated[0].tags)
        assertEquals("光影", migrated[1].name)

        // 删除全部后重新加载，不应重复迁移旧模板标签组。
        migrated.forEach { assertTrue(repo.deleteGroup(it.id).isSuccess) }
        val reloaded = PromptTagGroupRepository(
            rootDir = dir,
            json = json,
            legacyGroupsProvider = {
                legacyCalls++
                legacy
            },
        ).ensureLoaded()
        assertEquals(1, legacyCalls)
        assertTrue(reloaded.isEmpty())
    }

    @Test
    fun `saveGroup supports create overwrite rename validation and delete across reloads`() = runTest {
        val dir = tempFolder.newFolder("tag_groups_crud")
        val repo = PromptTagGroupRepository(rootDir = dir, json = json)
        repo.ensureLoaded()

        val first = repo.saveGroup(name = "#起手", tags = listOf("masterpiece", "best quality")).getOrThrow()
        assertEquals("起手", first.name)

        // 同名新建覆盖保留原 id。
        val overwritten = repo.saveGroup(name = "起手", tags = listOf("very aesthetic")).getOrThrow()
        assertEquals(first.id, overwritten.id)
        assertEquals(listOf("very aesthetic"), overwritten.tags)

        val second = repo.saveGroup(name = "狐娘", tags = listOf("fox ears", "fox tail")).getOrThrow()

        // 按 id 编辑改名若撞名需拒绝。
        val conflict = repo.saveGroup(id = second.id, name = "起手", tags = listOf("fox ears"))
        assertTrue(conflict.isFailure)

        // 正常按 id 改名并持久化。
        val renamed = repo.saveGroup(id = second.id, name = "狐狸特征", tags = listOf("fox ears")).getOrThrow()
        assertEquals("狐狸特征", renamed.name)

        val reloaded = PromptTagGroupRepository(rootDir = dir, json = json).ensureLoaded()
        assertEquals(listOf("起手", "狐狸特征"), reloaded.map { it.name })

        assertTrue(repo.deleteGroup(first.id).isSuccess)
        val afterDelete = PromptTagGroupRepository(rootDir = dir, json = json).ensureLoaded()
        assertEquals(listOf("狐狸特征"), afterDelete.map { it.name })
    }
}
