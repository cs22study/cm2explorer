package com.cs22study.cm2explorer.core.gesture

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class GesturePoint(val x: Float, val y: Float)

enum class BuiltInGesture(val symbol: String, val description: String) {
    HORIZONTAL_LINE("一", "跳轉至帳號分類母資料夾"),
    CIRCLE("O", "跳轉至遊戲目標 files 資料夾"),
}

data class CustomGestureTemplate(
    val id: String,
    val label: String,
    val resampledPoints: List<GesturePoint>,
)

sealed class GestureMatchResult {
    data class BuiltIn(val gesture: BuiltInGesture, val confidence: Float) : GestureMatchResult()
    data class Custom(val template: CustomGestureTemplate, val confidence: Float) : GestureMatchResult()
    data object Unrecognized : GestureMatchResult()
}

/**
 * Pure Kotlin geometric stroke recognizer supporting:
 * - Built-in '一' (horizontal line: left-to-right or right-to-left)
 * - Built-in 'O' (closed loop / circle: clockwise or counter-clockwise)
 * - Custom resampled 1-dollar templates
 */
class GestureRecognizer(
    private val minStrokeLengthPx: Float = 60f,
    private val customTemplates: List<CustomGestureTemplate> = emptyList(),
) {

    fun recognize(rawPoints: List<GesturePoint>): GestureMatchResult {
        if (rawPoints.size < 2) return GestureMatchResult.Unrecognized

        val totalLen = pathLength(rawPoints)
        if (totalLen < minStrokeLengthPx) return GestureMatchResult.Unrecognized

        checkHorizontalLine(rawPoints, totalLen)?.let { return it }
        checkCircle(rawPoints, totalLen)?.let { return it }
        checkCustomTemplates(rawPoints)?.let { return it }

        return GestureMatchResult.Unrecognized
    }

    private fun checkHorizontalLine(points: List<GesturePoint>, totalLen: Float): GestureMatchResult.BuiltIn? {
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }

        val width = maxX - minX
        val height = maxY - minY
        if (width < minStrokeLengthPx) return null

        val directSpan = hypot(
            (points.last().x - points.first().x).toDouble(),
            (points.last().y - points.first().y).toDouble(),
        ).toFloat()

        // Ensure stroke actually travels horizontally without folding back on itself
        if (directSpan < width * 0.80f) return null
        if (totalLen > directSpan * 1.35f) return null

        val verticalRatio = height / width
        if (verticalRatio > 0.30f) return null

        val confidence = (1f - verticalRatio).coerceIn(0.70f, 1.0f)
        return GestureMatchResult.BuiltIn(BuiltInGesture.HORIZONTAL_LINE, confidence)
    }

    private fun checkCircle(points: List<GesturePoint>, totalLen: Float): GestureMatchResult.BuiltIn? {
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }

        val width = maxX - minX
        val height = maxY - minY
        val diag = hypot(width.toDouble(), height.toDouble()).toFloat()
        if (diag < minStrokeLengthPx) return null

        val aspectRatio = min(width, height) / max(width, height)
        if (aspectRatio < 0.45f) return null

        val gap = hypot(
            (points.last().x - points.first().x).toDouble(),
            (points.last().y - points.first().y).toDouble(),
        ).toFloat()
        if (gap > diag * 0.42f) return null

        // Measure cumulative signed angular sweep around bounding-box centroid
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        var sweep = 0.0
        var prevAngle = atan2((points.first().y - cy).toDouble(), (points.first().x - cx).toDouble())
        for (i in 1 until points.size) {
            val angle = atan2((points[i].y - cy).toDouble(), (points[i].x - cx).toDouble())
            var delta = angle - prevAngle
            while (delta > PI) delta -= 2.0 * PI
            while (delta < -PI) delta += 2.0 * PI
            sweep += delta
            prevAngle = angle
        }

        val absSweep = abs(sweep)
        if (absSweep < 4.4) return null // ~252 degrees minimum closed loop
        // Guard against tight scribbles with excessive path length relative to perimeter
        val approxPerimeter = (PI * ((width + height) / 2.0)).toFloat()
        if (totalLen > approxPerimeter * 1.65f) return null

        val closureScore = 1f - (gap / (diag * 0.42f)) * 0.25f
        return GestureMatchResult.BuiltIn(BuiltInGesture.CIRCLE, closureScore.coerceIn(0.75f, 1.0f))
    }

    private fun checkCustomTemplates(rawPoints: List<GesturePoint>): GestureMatchResult.Custom? {
        if (customTemplates.isEmpty()) return null
        val normalized = normalizePoints(rawPoints)
        var bestTemplate: CustomGestureTemplate? = null
        var bestDistance = Float.MAX_VALUE

        for (template in customTemplates) {
            if (template.resampledPoints.size != normalized.size) continue
            val dist = averagePointDistance(normalized, template.resampledPoints)
            if (dist < bestDistance) {
                bestDistance = dist
                bestTemplate = template
            }
        }

        val match = bestTemplate ?: return null
        // Normalized unit square [-0.5, 0.5] max useful match threshold
        if (bestDistance > 0.28f) return null
        val confidence = (1f - bestDistance / 0.28f * 0.4f).coerceIn(0.60f, 1.0f)
        return GestureMatchResult.Custom(match, confidence)
    }

    companion object {
        const val RESAMPLE_COUNT = 32

        fun createTemplate(id: String, label: String, rawPoints: List<GesturePoint>): CustomGestureTemplate {
            require(rawPoints.size >= 2) { "Template requires at least 2 points" }
            return CustomGestureTemplate(
                id = id,
                label = label,
                resampledPoints = normalizePoints(rawPoints),
            )
        }

        fun normalizePoints(rawPoints: List<GesturePoint>, n: Int = RESAMPLE_COUNT): List<GesturePoint> {
            val resampled = resample(rawPoints, n)
            val minX = resampled.minOf { it.x }
            val maxX = resampled.maxOf { it.x }
            val minY = resampled.minOf { it.y }
            val maxY = resampled.maxOf { it.y }
            val scale = max(maxX - minX, maxY - minY).coerceAtLeast(1f)
            val cx = resampled.map { it.x }.average().toFloat()
            val cy = resampled.map { it.y }.average().toFloat()
            return resampled.map { p ->
                GesturePoint((p.x - cx) / scale, (p.y - cy) / scale)
            }
        }

        private fun resample(points: List<GesturePoint>, n: Int): List<GesturePoint> {
            val src = points.toMutableList()
            val totalLen = pathLength(src)
            if (totalLen == 0f) return List(n) { src.first() }
            val step = totalLen / (n - 1)
            var accumulated = 0f
            val result = mutableListOf(src.first())
            var i = 1
            while (i < src.size) {
                val prev = src[i - 1]
                val curr = src[i]
                val d = hypot((curr.x - prev.x).toDouble(), (curr.y - prev.y).toDouble()).toFloat()
                if (accumulated + d >= step && d > 0f) {
                    val t = (step - accumulated) / d
                    val nx = prev.x + t * (curr.x - prev.x)
                    val ny = prev.y + t * (curr.y - prev.y)
                    val interpolated = GesturePoint(nx, ny)
                    result.add(interpolated)
                    src.add(i, interpolated)
                    accumulated = 0f
                    i++
                } else {
                    accumulated += d
                    i++
                }
            }
            while (result.size < n) {
                result.add(src.last())
            }
            return result.take(n)
        }

        private fun pathLength(points: List<GesturePoint>): Float {
            var sum = 0f
            for (i in 1 until points.size) {
                sum += hypot(
                    (points[i].x - points[i - 1].x).toDouble(),
                    (points[i].y - points[i - 1].y).toDouble(),
                ).toFloat()
            }
            return sum
        }

        private fun averagePointDistance(a: List<GesturePoint>, b: List<GesturePoint>): Float {
            var sum = 0f
            for (i in a.indices) {
                sum += hypot((a[i].x - b[i].x).toDouble(), (a[i].y - b[i].y).toDouble()).toFloat()
            }
            return sum / a.size
        }
    }
}
