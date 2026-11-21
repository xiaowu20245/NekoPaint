package io.github.xiaowu20245.nekopaint.feature.workflow

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowBottomBarLayoutPolicyTest {

    @Test
    fun normalFontKeepsSingleRow() {
        assertFalse(useStackedWorkflowBottomBar(0.85f))
        assertFalse(useStackedWorkflowBottomBar(1.0f))
        assertFalse(useStackedWorkflowBottomBar(1.3f))
        assertFalse(useStackedWorkflowBottomBar(1.49f))
    }

    @Test
    fun largeFontStacksIntoTwoRows() {
        assertTrue(useStackedWorkflowBottomBar(1.5f))
        assertTrue(useStackedWorkflowBottomBar(1.8f))
        assertTrue(useStackedWorkflowBottomBar(2.0f))
    }
}
