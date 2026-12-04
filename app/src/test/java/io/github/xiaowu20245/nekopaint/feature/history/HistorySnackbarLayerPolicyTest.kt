package io.github.xiaowu20245.nekopaint.feature.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySnackbarLayerPolicyTest {

    @Test
    fun selectsScreenWhenNoOverlayIsOpen() {
        assertEquals(
            HistorySnackbarLayer.SCREEN,
            HistorySnackbarLayerPolicy.activeLayer(
                hasActionSheet = false,
                hasLightbox = false,
                hasDetailSheet = false,
            ),
        )
    }

    @Test
    fun prefersDetailSheetOverScreen() {
        assertEquals(
            HistorySnackbarLayer.DETAIL_SHEET,
            HistorySnackbarLayerPolicy.activeLayer(
                hasActionSheet = false,
                hasLightbox = false,
                hasDetailSheet = true,
            ),
        )
    }

    @Test
    fun prefersLightboxOverDetailSheet() {
        assertEquals(
            HistorySnackbarLayer.LIGHTBOX,
            HistorySnackbarLayerPolicy.activeLayer(
                hasActionSheet = false,
                hasLightbox = true,
                hasDetailSheet = true,
            ),
        )
    }

    @Test
    fun prefersActionSheetOverAllLowerLayers() {
        assertEquals(
            HistorySnackbarLayer.ACTION_SHEET,
            HistorySnackbarLayerPolicy.activeLayer(
                hasActionSheet = true,
                hasLightbox = true,
                hasDetailSheet = true,
            ),
        )
    }

    @Test
    fun dismissesStaleSnackbarWhenLeavingDetailSheetOrLightbox() {
        assertTrue(
            HistorySnackbarLayerPolicy.shouldDismissOnTransition(
                previous = HistorySnackbarLayer.DETAIL_SHEET,
                current = HistorySnackbarLayer.SCREEN,
            ),
        )
        assertTrue(
            HistorySnackbarLayerPolicy.shouldDismissOnTransition(
                previous = HistorySnackbarLayer.LIGHTBOX,
                current = HistorySnackbarLayer.DETAIL_SHEET,
            ),
        )
        assertTrue(
            HistorySnackbarLayerPolicy.shouldDismissOnTransition(
                previous = HistorySnackbarLayer.SCREEN,
                current = HistorySnackbarLayer.DETAIL_SHEET,
            ),
        )
    }

    @Test
    fun preservesSnackbarWhenDismissingActionSheetToShowResultOnParent() {
        assertFalse(
            HistorySnackbarLayerPolicy.shouldDismissOnTransition(
                previous = HistorySnackbarLayer.ACTION_SHEET,
                current = HistorySnackbarLayer.DETAIL_SHEET,
            ),
        )
        assertFalse(
            HistorySnackbarLayerPolicy.shouldDismissOnTransition(
                previous = HistorySnackbarLayer.DETAIL_SHEET,
                current = HistorySnackbarLayer.DETAIL_SHEET,
            ),
        )
    }
}
