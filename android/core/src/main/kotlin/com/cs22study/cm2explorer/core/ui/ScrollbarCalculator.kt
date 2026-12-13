package com.cs22study.cm2explorer.core.ui

data class ScrollbarMetrics(
    val visible: Boolean,
    val thumbHeightPx: Float,
    val thumbTopPx: Float,
    val maxThumbTravelPx: Float,
)

/**
 * Pure math helper for computing vertical scrollbar thumb size and offset safely
 * across extreme viewport heights (including 0px / short landscape emulator windows).
 */
object ScrollbarCalculator {

    fun compute(
        trackHeightPx: Float,
        minThumbPx: Float,
        viewportHeightPx: Float,
        estimatedContentHeightPx: Float,
        currentScrollOffsetPx: Float,
    ): ScrollbarMetrics {
        if (!trackHeightPx.isFinite() || trackHeightPx < 8f) {
            return ScrollbarMetrics(visible = false, thumbHeightPx = 0f, thumbTopPx = 0f, maxThumbTravelPx = 1f)
        }
        if (!viewportHeightPx.isFinite() || viewportHeightPx <= 0f ||
            !estimatedContentHeightPx.isFinite() || estimatedContentHeightPx <= viewportHeightPx
        ) {
            return ScrollbarMetrics(visible = false, thumbHeightPx = 0f, thumbTopPx = 0f, maxThumbTravelPx = 1f)
        }

        val safeMinThumbPx = if (minThumbPx.isFinite() && minThumbPx > 0f) {
            minOf(minThumbPx, trackHeightPx)
        } else {
            minOf(16f, trackHeightPx)
        }

        val rawThumbHeight = (viewportHeightPx / estimatedContentHeightPx) * trackHeightPx
        val thumbHeightPx = rawThumbHeight.coerceIn(safeMinThumbPx, trackHeightPx)
        val maxScrollOffsetPx = (estimatedContentHeightPx - viewportHeightPx).coerceAtLeast(1f)
        val safeScrollOffset = if (currentScrollOffsetPx.isFinite()) currentScrollOffsetPx.coerceAtLeast(0f) else 0f
        val scrollFraction = (safeScrollOffset / maxScrollOffsetPx).coerceIn(0f, 1f)
        val maxThumbTravelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbTopPx = (scrollFraction * (trackHeightPx - thumbHeightPx)).coerceIn(0f, maxThumbTravelPx)

        return ScrollbarMetrics(
            visible = true,
            thumbHeightPx = thumbHeightPx,
            thumbTopPx = thumbTopPx,
            maxThumbTravelPx = maxThumbTravelPx,
        )
    }
}
