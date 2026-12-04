package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkflowTemplateProfileCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `cache hits when files are unchanged and reloads when files change`() {
        val dir = tempFolder.newFolder("tpl-1")
        val profileFile = File(dir, "profile.json").apply { writeText("""{"v":1}""") }
        val apiFile = File(dir, "api.json").apply { writeText("""{"1":{}}""") }
        val cache = WorkflowTemplateProfileCache()

        var loadCalls = 0
        val templateV1 = WorkflowTemplate(
            id = "tpl-1",
            name = "模板一",
            sourceFileName = "a.json",
            sourceHash = "h1",
            importedAt = 1L,
            nodeCount = 1,
            reachableNodeCount = 1,
        )
        val first = cache.getOrLoad(dir) {
            loadCalls += 1
            templateV1
        }
        val second = cache.getOrLoad(dir) {
            loadCalls += 1
            templateV1.copy(name = "不应重读")
        }

        assertEquals(1, loadCalls)
        assertEquals(templateV1, first)
        assertEquals(templateV1, second)

        // 修改 profile.json 内容（长度变化）应自动失效重读
        profileFile.writeText("""{"v":2,"updated":true}""")
        val templateV2 = templateV1.copy(name = "模板二")
        val third = cache.getOrLoad(dir) {
            loadCalls += 1
            templateV2
        }
        assertEquals(2, loadCalls)
        assertEquals(templateV2, third)

        // 删除 api.json 或修改时间戳应自动失效重读
        apiFile.writeText("""{"1":{},"2":{}}""")
        val templateV3 = templateV1.copy(name = "模板三")
        val fourth = cache.getOrLoad(dir) {
            loadCalls += 1
            templateV3
        }
        assertEquals(3, loadCalls)
        assertEquals(templateV3, fourth)
    }

    @Test
    fun `explicit invalidate forces reload and missing profile returns null`() {
        val dir = tempFolder.newFolder("tpl-2")
        val profileFile = File(dir, "profile.json").apply { writeText("""{"v":1}""") }
        val cache = WorkflowTemplateProfileCache()
        var loadCalls = 0

        cache.getOrLoad(dir) {
            loadCalls += 1
            WorkflowTemplate(
                id = "tpl-2",
                name = "初始",
                sourceFileName = "b.json",
                sourceHash = "h2",
                importedAt = 2L,
                nodeCount = 1,
                reachableNodeCount = 1,
            )
        }
        cache.invalidate("tpl-2")
        cache.getOrLoad(dir) {
            loadCalls += 1
            WorkflowTemplate(
                id = "tpl-2",
                name = "重载后",
                sourceFileName = "b.json",
                sourceHash = "h2",
                importedAt = 2L,
                nodeCount = 1,
                reachableNodeCount = 1,
            )
        }
        assertEquals(2, loadCalls)

        profileFile.delete()
        val deleted = cache.getOrLoad(dir) {
            loadCalls += 1
            null
        }
        assertNull(deleted)
    }
}
