package com.cs22study.cm2explorer.core.gesture

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GestureRecognizerTest {

    private val recognizer = GestureRecognizer()

    @Test
    fun `recognizes horizontal line 一 from left to right and right to left`() {
        val ltr = (0..20).map { i -> GesturePoint(100f + i * 15f, 300f + (i % 3) * 2f) }
        val rtl = ltr.reversed()

        val resLtr = recognizer.recognize(ltr)
        val resRtl = recognizer.recognize(rtl)

        assertTrue(resLtr is GestureMatchResult.BuiltIn && resLtr.gesture == BuiltInGesture.HORIZONTAL_LINE)
        assertTrue(resRtl is GestureMatchResult.BuiltIn && resRtl.gesture == BuiltInGesture.HORIZONTAL_LINE)
    }

    @Test
    fun `recognizes circle O clockwise and counter-clockwise`() {
        val cw = (0..36).map { i ->
            val theta = (i / 36.0) * 2.0 * PI
            GesturePoint(400f + (120.0 * cos(theta)).toFloat(), 400f + (120.0 * sin(theta)).toFloat())
        }
        val ccw = cw.reversed()

        val resCw = recognizer.recognize(cw)
        val resCcw = recognizer.recognize(ccw)

        assertTrue(resCw is GestureMatchResult.BuiltIn && resCw.gesture == BuiltInGesture.CIRCLE)
        assertTrue(resCcw is GestureMatchResult.BuiltIn && resCcw.gesture == BuiltInGesture.CIRCLE)
    }

    @Test
    fun `rejects short noise and vertical line as Unrecognized`() {
        val tinyTap = listOf(GesturePoint(10f, 10f), GesturePoint(20f, 12f))
        val vertical = (0..20).map { i -> GesturePoint(200f, 100f + i * 15f) }

        assertEquals(GestureMatchResult.Unrecognized, recognizer.recognize(tinyTap))
        assertEquals(GestureMatchResult.Unrecognized, recognizer.recognize(vertical))
    }

    @Test
    fun `recognizes custom L gesture template`() {
        val lStroke = listOf(
            GesturePoint(100f, 100f),
            GesturePoint(100f, 200f),
            GesturePoint(100f, 300f),
            GesturePoint(200f, 300f),
            GesturePoint(280f, 300f),
        )
        val template = GestureRecognizer.createTemplate("custom_l", "備份目前進度", lStroke)
        val customRecognizer = GestureRecognizer(customTemplates = listOf(template))

        val testL = listOf(
            GesturePoint(150f, 120f),
            GesturePoint(150f, 220f),
            GesturePoint(150f, 320f),
            GesturePoint(250f, 320f),
            GesturePoint(330f, 320f),
        )
        val match = customRecognizer.recognize(testL)
        assertTrue(match is GestureMatchResult.Custom && match.template.id == "custom_l")
    }
}
