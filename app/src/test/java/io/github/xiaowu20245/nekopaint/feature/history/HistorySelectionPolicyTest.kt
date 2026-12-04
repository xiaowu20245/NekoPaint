package io.github.xiaowu20245.nekopaint.feature.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySelectionPolicyTest {

    @Test
    fun pruneAndToggleOnlyWithinSelectable() {
        val selectable = setOf("a", "b", "c")
        val pruned = HistorySelectionPolicy.prune(setOf("a", "hidden"), selectable)

        assertEquals(setOf("a"), pruned)
        assertEquals(
            setOf("a", "b"),
            HistorySelectionPolicy.toggle(pruned, "b", selectable),
        )
        assertEquals(
            setOf("a"),
            HistorySelectionPolicy.toggle(setOf("a", "b"), "b", selectable),
        )
        assertEquals(
            setOf("a"),
            HistorySelectionPolicy.toggle(setOf("a"), "hidden", selectable),
        )
    }

    @Test
    fun selectAllTogglesOnlyVisible() {
        val selectable = setOf("a", "b")
        val selected = HistorySelectionPolicy.toggleAll(emptySet(), selectable)

        assertEquals(setOf("a", "b"), selected)
        assertTrue(HistorySelectionPolicy.allSelected(selected, selectable))
        assertEquals(
            emptySet<String>(),
            HistorySelectionPolicy.toggleAll(selected, selectable),
        )
        assertFalse(HistorySelectionPolicy.allSelected(emptySet(), selectable))
        assertFalse(HistorySelectionPolicy.allSelected(emptySet(), emptySet()))
    }

    @Test
    fun applyDragRangeSelectsForwardReverseAndBacktracks() {
        val ordered = listOf("a", "b", "c", "d", "e")
        val selectable = setOf("a", "b", "c", "d", "e")

        val forward = HistorySelectionPolicy.applyDragRange(
            baseSelected = emptySet(),
            orderedPromptIds = ordered,
            startIndex = 1,
            endIndex = 3,
            select = true,
            selectable = selectable,
        )
        assertEquals(setOf("b", "c", "d"), forward)

        val backtrack = HistorySelectionPolicy.applyDragRange(
            baseSelected = emptySet(),
            orderedPromptIds = ordered,
            startIndex = 1,
            endIndex = 2,
            select = true,
            selectable = selectable,
        )
        assertEquals(setOf("b", "c"), backtrack)

        val reverse = HistorySelectionPolicy.applyDragRange(
            baseSelected = setOf("e"),
            orderedPromptIds = ordered,
            startIndex = 3,
            endIndex = 1,
            select = true,
            selectable = selectable,
        )
        assertEquals(setOf("b", "c", "d", "e"), reverse)
    }

    @Test
    fun applyDragRangeDeselectsAndBacktracksAndRespectsSelectable() {
        val ordered = listOf("a", "a", "readonly", "b", "c")
        val selectable = setOf("a", "b", "c")
        val base = setOf("a", "b", "c")

        val deselected = HistorySelectionPolicy.applyDragRange(
            baseSelected = base,
            orderedPromptIds = ordered,
            startIndex = 1,
            endIndex = 3,
            select = false,
            selectable = selectable,
        )
        assertEquals(setOf("c"), deselected)

        val deselectedBacktrack = HistorySelectionPolicy.applyDragRange(
            baseSelected = base,
            orderedPromptIds = ordered,
            startIndex = 1,
            endIndex = 1,
            select = false,
            selectable = selectable,
        )
        assertEquals(setOf("b", "c"), deselectedBacktrack)

        val selectedAcrossReadOnly = HistorySelectionPolicy.applyDragRange(
            baseSelected = emptySet(),
            orderedPromptIds = ordered,
            startIndex = 0,
            endIndex = 4,
            select = true,
            selectable = selectable,
        )
        assertEquals(setOf("a", "b", "c"), selectedAcrossReadOnly)
    }

    @Test
    fun applyDragRangeHandlesEmptyAndOutOfBoundsIndices() {
        val empty = HistorySelectionPolicy.applyDragRange(
            baseSelected = setOf("x"),
            orderedPromptIds = emptyList(),
            startIndex = 0,
            endIndex = 5,
            select = true,
            selectable = setOf("x"),
        )
        assertEquals(setOf("x"), empty)

        val clamped = HistorySelectionPolicy.applyDragRange(
            baseSelected = emptySet(),
            orderedPromptIds = listOf("a", "b"),
            startIndex = -2,
            endIndex = 99,
            select = true,
            selectable = setOf("a", "b"),
        )
        assertEquals(setOf("a", "b"), clamped)
    }
}
