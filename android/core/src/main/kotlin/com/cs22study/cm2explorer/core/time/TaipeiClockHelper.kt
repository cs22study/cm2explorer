package com.cs22study.cm2explorer.core.time

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class TaipeiTimeTier {
    NORMAL_YELLOW,
    WARNING_ORANGE,
    URGENT_RED,
}

data class TaipeiClockSnapshot(
    val formattedTime: String,
    val hour24: Int,
    val tier: TaipeiTimeTier,
)

/**
 * Pure JDK helper (API 21+ compatible, no java.time) for Taipei (UTC+8) 24-hour clock
 * and event-countdown color tiers.
 */
object TaipeiClockHelper {

    private val TAIPEI_TZ: TimeZone = TimeZone.getTimeZone("Asia/Taipei")

    fun tierForHour(hour24: Int): TaipeiTimeTier {
        return when {
            hour24 >= 23 -> TaipeiTimeTier.URGENT_RED
            hour24 >= 22 -> TaipeiTimeTier.WARNING_ORANGE
            else -> TaipeiTimeTier.NORMAL_YELLOW
        }
    }

    fun snapshot(epochMillis: Long = System.currentTimeMillis()): TaipeiClockSnapshot {
        val cal = Calendar.getInstance(TAIPEI_TZ).apply {
            timeInMillis = epochMillis
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = TAIPEI_TZ
        }
        return TaipeiClockSnapshot(
            formattedTime = fmt.format(Date(epochMillis)),
            hour24 = hour,
            tier = tierForHour(hour),
        )
    }
}
