package com.cs22study.cm2explorer.core.time

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Calendar
import java.util.TimeZone

class TaipeiClockHelperTest {

    private fun taipeiEpoch(hour: Int, minute: Int, second: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Taipei")).apply {
            set(2026, Calendar.DECEMBER, 13, hour, minute, second)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun `formats 24-hour Taipei time and maps color tiers accurately`() {
        val midnight = TaipeiClockHelper.snapshot(taipeiEpoch(0, 5, 9))
        assertEquals("00:05:09", midnight.formattedTime)
        assertEquals(0, midnight.hour24)
        assertEquals(TaipeiTimeTier.NORMAL_YELLOW, midnight.tier)

        val before22 = TaipeiClockHelper.snapshot(taipeiEpoch(21, 59, 59))
        assertEquals("21:59:59", before22.formattedTime)
        assertEquals(TaipeiTimeTier.NORMAL_YELLOW, before22.tier)

        val at22 = TaipeiClockHelper.snapshot(taipeiEpoch(22, 0, 0))
        assertEquals("22:00:00", at22.formattedTime)
        assertEquals(TaipeiTimeTier.WARNING_ORANGE, at22.tier)

        val before23 = TaipeiClockHelper.snapshot(taipeiEpoch(22, 59, 59))
        assertEquals("22:59:59", before23.formattedTime)
        assertEquals(TaipeiTimeTier.WARNING_ORANGE, before23.tier)

        val at23 = TaipeiClockHelper.snapshot(taipeiEpoch(23, 0, 0))
        assertEquals("23:00:00", at23.formattedTime)
        assertEquals(TaipeiTimeTier.URGENT_RED, at23.tier)

        val endOfDay = TaipeiClockHelper.snapshot(taipeiEpoch(23, 59, 59))
        assertEquals("23:59:59", endOfDay.formattedTime)
        assertEquals(TaipeiTimeTier.URGENT_RED, endOfDay.tier)
    }
}
