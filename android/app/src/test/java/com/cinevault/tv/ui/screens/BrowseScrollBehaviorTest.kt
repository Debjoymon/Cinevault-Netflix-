package com.cinevault.tv.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseScrollBehaviorTest {

    @Test
    fun shouldAnimateBrowseGridToTop_detectsIndexAndResidualOffset() {
        assertFalse(shouldAnimateBrowseGridToTop(0, 0))
        assertTrue(shouldAnimateBrowseGridToTop(0, 1))
        assertTrue(shouldAnimateBrowseGridToTop(0, 48))
        assertTrue(shouldAnimateBrowseGridToTop(1, 0))
        assertTrue(shouldAnimateBrowseGridToTop(42, 120))
    }

    @Test
    fun computeAdaptiveGridColumns_handlesStandardAndEdgeWidths() {
        assertEquals(1, computeAdaptiveGridColumns(0f, 150f, 16f))
        assertEquals(1, computeAdaptiveGridColumns(800f, 0f, 16f))
        assertEquals(5, computeAdaptiveGridColumns(868f, 142f, 15f))
        assertEquals(5, computeAdaptiveGridColumns(1152f, 184f, 20f))
        assertEquals(1, computeAdaptiveGridColumns(100f, 160f, 16f))
    }

    @Test
    fun isBrowseFirstPosterRow_prefersVisibleRowAndFallsBackToColumns() {
        assertFalse(isBrowseFirstPosterRow(gridItemIndex = 0, visibleItemRow = 0, fallbackColumns = 5))
        assertTrue(isBrowseFirstPosterRow(gridItemIndex = 1, visibleItemRow = 1, fallbackColumns = 5))
        assertTrue(isBrowseFirstPosterRow(gridItemIndex = 5, visibleItemRow = 1, fallbackColumns = 5))
        assertFalse(isBrowseFirstPosterRow(gridItemIndex = 6, visibleItemRow = 2, fallbackColumns = 5))
        assertFalse(isBrowseFirstPosterRow(gridItemIndex = 120, visibleItemRow = 24, fallbackColumns = 5))

        // Multi-column fallback when visibleItemRow is unavailable
        assertTrue(isBrowseFirstPosterRow(gridItemIndex = 1, visibleItemRow = null, fallbackColumns = 5))
        assertTrue(isBrowseFirstPosterRow(gridItemIndex = 5, visibleItemRow = null, fallbackColumns = 5))
        assertFalse(isBrowseFirstPosterRow(gridItemIndex = 6, visibleItemRow = null, fallbackColumns = 5))
        assertFalse(isBrowseFirstPosterRow(gridItemIndex = 65, visibleItemRow = null, fallbackColumns = 5))
    }

    @Test
    fun calculateBrowseBringIntoViewDistance_keepsFilterAndPostersClearOfTopNav() {
        val container = 540f
        val topClearance = 90f // topNavBarHeight (74) + 16px breathing room
        val bottomPad = 16f

        // Fully visible inside safe band -> zero scroll (no jitter)
        assertEquals(
            0f,
            calculateBrowseBringIntoViewDistance(
                offset = 92f,
                size = 38f,
                containerSize = container,
                topClearancePx = topClearance,
                bottomPaddingPx = bottomPad
            ),
            0.001f
        )

        // Filter bar partly hidden under top nav (positive offset, but < safeTop)
        assertEquals(
            -40f,
            calculateBrowseBringIntoViewDistance(
                offset = 50f,
                size = 38f,
                containerSize = container,
                topClearancePx = topClearance,
                bottomPaddingPx = bottomPad
            ),
            0.001f
        )

        // Poster row above viewport top
        assertEquals(
            -110f,
            calculateBrowseBringIntoViewDistance(
                offset = -20f,
                size = 210f,
                containerSize = container,
                topClearancePx = topClearance,
                bottomPaddingPx = bottomPad
            ),
            0.001f
        )

        // Poster row clipped at bottom edge
        assertEquals(
            36f,
            calculateBrowseBringIntoViewDistance(
                offset = 350f,
                size = 210f,
                containerSize = container,
                topClearancePx = topClearance,
                bottomPaddingPx = bottomPad
            ),
            0.001f
        )

        // Oversized item taller than safe viewport aligns its top with safeTop
        assertEquals(
            -30f,
            calculateBrowseBringIntoViewDistance(
                offset = 60f,
                size = 500f,
                containerSize = container,
                topClearancePx = topClearance,
                bottomPaddingPx = bottomPad
            ),
            0.001f
        )

        // Zero container size safely returns 0
        assertEquals(
            0f,
            calculateBrowseBringIntoViewDistance(
                offset = 40f,
                size = 100f,
                containerSize = 0f,
                topClearancePx = topClearance,
                bottomPaddingPx = bottomPad
            ),
            0.001f
        )
    }
}
