package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowArchitecture
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowArchitectureSupport
import io.github.xiaowu20245.nekopaint.core.workflow.BuiltinWorkflowCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinWorkflowSelectionPolicyTest {

    @Test
    fun `resolveBuiltinSelections preserves order across architectures`() {
        val txt2img = BuiltinWorkflowCatalog.all.first { it.id == "builtin_txt2img" }
        val inpaint = BuiltinWorkflowCatalog.all.first { it.id == "builtin_inpaint" }
        val key1 = BuiltinWorkflowArchitectureSupport.sourceFileNameFor(
            txt2img,
            BuiltinWorkflowArchitecture.CHECKPOINT,
        )
        val key2 = BuiltinWorkflowArchitectureSupport.sourceFileNameFor(
            inpaint,
            BuiltinWorkflowArchitecture.SPLIT_DIFFUSION,
        )

        val selections = resolveBuiltinSelections(
            selectedKeys = listOf(key2, key1, "missing_key"),
        ) { spec, arch ->
            if (arch == BuiltinWorkflowArchitecture.SPLIT_DIFFUSION) "${spec.id}-diffusion" else spec.id
        }

        assertEquals(2, selections.size)
        assertEquals(inpaint.id, selections[0].spec.id)
        assertEquals(BuiltinWorkflowArchitecture.SPLIT_DIFFUSION, selections[0].architecture)
        assertEquals("${inpaint.id}-diffusion", selections[0].displayName)
        assertEquals(txt2img.id, selections[1].spec.id)
        assertEquals(BuiltinWorkflowArchitecture.CHECKPOINT, selections[1].architecture)
    }

    @Test
    fun `quick action selects only unadded when partial exist, then clears current tab`() {
        val tabKeys = listOf("a.api.json", "b.api.json", "c.api.json")
        val existing = setOf("a.api.json")

        assertEquals(
            BuiltinTabQuickAction.SELECT_UNADDED,
            resolveBuiltinTabQuickAction(tabKeys, existing, emptyList()),
        )

        // 先全选未添加，同时保留另一个架构标签页的已勾选项目
        val afterSelect = applyBuiltinTabQuickAction(
            selectedKeys = listOf("other.diffusion.json"),
            tabSourceFileNames = tabKeys,
            existingSourceFileNames = existing,
        )
        assertEquals(
            listOf("other.diffusion.json", "b.api.json", "c.api.json"),
            afterSelect,
        )
        assertEquals(
            BuiltinTabQuickAction.CLEAR_TAB,
            resolveBuiltinTabQuickAction(tabKeys, existing, afterSelect),
        )

        // 取消本页时只清理当前标签页，保留另一架构勾选
        val afterClear = applyBuiltinTabQuickAction(
            selectedKeys = afterSelect,
            tabSourceFileNames = tabKeys,
            existingSourceFileNames = existing,
        )
        assertEquals(listOf("other.diffusion.json"), afterClear)
    }

    @Test
    fun `quick action falls back to select all tab when all items are already added`() {
        val tabKeys = listOf("a.api.json", "b.api.json")
        val existing = tabKeys.toSet()

        assertEquals(
            BuiltinTabQuickAction.SELECT_ALL_TAB,
            resolveBuiltinTabQuickAction(tabKeys, existing, emptyList()),
        )

        val selected = applyBuiltinTabQuickAction(
            selectedKeys = emptyList(),
            tabSourceFileNames = tabKeys,
            existingSourceFileNames = existing,
        )
        assertEquals(tabKeys, selected)
        assertEquals(
            BuiltinTabQuickAction.CLEAR_TAB,
            resolveBuiltinTabQuickAction(tabKeys, existing, selected),
        )
    }

    @Test
    fun `toggleBuiltinSelectionKey toggles membership cleanly`() {
        val added = toggleBuiltinSelectionKey(listOf("x"), "y")
        assertEquals(listOf("x", "y"), added)
        val removed = toggleBuiltinSelectionKey(added, "x")
        assertTrue(removed == listOf("y"))
    }
}
