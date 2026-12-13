package com.cs22study.cm2explorer.core.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScrollbarCalculatorTest {

    @Test
    fun `never throws when trackHeightPx is zero or smaller than minThumbPx`() {
        val zeroTrack = ScrollbarCalculator.compute(
            trackHeightPx = 0f,
            minThumbPx = 108f,
            viewportHeightPx = 0f,
            estimatedContentHeightPx = 900f,
            currentScrollOffsetPx = 0f,
        )
        assertFalse(zeroTrack.visible)

        val tinyTrack = ScrollbarCalculator.compute(
            trackHeightPx = 1f,
            minThumbPx = 108f,
            viewportHeightPx = 1f,
            estimatedContentHeightPx = 900f,
            currentScrollOffsetPx = 0f,
        )
        assertFalse(tinyTrack.visible)

        val shortLandscapeTrack = ScrollbarCalculator.compute(
            trackHeightPx = 40f,
            minThumbPx = 108f,
            viewportHeightPx = 40f,
            estimatedContentHeightPx = 900f,
            currentScrollOffsetPx = 430f,
        )
        assertTrue(shortLandscapeTrack.visible)
        assertTrue(shortLandscapeTrack.thumbHeightPx in 1f..40f)
        assertEquals(0f, shortLandscapeTrack.thumbTopPx)
    }

    @Test
    fun `computes proportional thumb height and offset for normal portrait viewport`() {
        val metrics = ScrollbarCalculator.compute(
            trackHeightPx = 600f,
            minThumbPx = 108f,
            viewportHeightPx = 600f,
            estimatedContentHeightPx = 1800f,
            currentScrollOffsetPx = 600f,
        )
        assertTrue(metrics.visible)
        assertEquals(200f, metrics.thumbHeightPx, 0.1f)
        assertEquals(200f, metrics.thumbTopPx, 0.1f)
    }
}
