package com.eink.launcher.domain

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

data class MoonInfo(
    val phaseName: String,
    /** Normalized cycle position from 0.0 (New) -> 0.5 (Full) -> 1.0 (New). */
    val cycleFraction: Float,
    /** Illumination ratio 0.0 (New) -> 1.0 (Full). */
    val illumination: Float,
    val moonrise: String,
    val moonset: String
)

object MoonCalculator {
    private const val SYNODIC_MONTH = 29.53058867
    // Reference New Moon: 2000-01-06 18:14 UTC
    private const val REF_NEW_MOON_DAYS = 10962.7597222 // days since 1970-01-01T00:00Z

    fun calculate(date: LocalDate): MoonInfo {
        val noonSeconds = date.atTime(12, 0).toEpochSecond(ZoneOffset.UTC)
        val epochDays = noonSeconds / 86400.0
        val daysSinceRef = epochDays - REF_NEW_MOON_DAYS
        val cycles = daysSinceRef / SYNODIC_MONTH
        val fraction = (cycles - floor(cycles)).toFloat().coerceIn(0f, 1f)
        val ageDays = fraction * SYNODIC_MONTH

        val illumination = ((1.0 - cos(2.0 * Math.PI * fraction)) / 2.0).toFloat().coerceIn(0f, 1f)

        val phaseName = when {
            ageDays < 1.84566 -> "New moon"
            ageDays < 5.53699 -> "Waxing crescent"
            ageDays < 9.22831 -> "First quarter"
            ageDays < 12.91963 -> "Waxing gibbous"
            ageDays < 16.61096 -> "Full moon"
            ageDays < 20.30228 -> "Waning gibbous"
            ageDays < 23.99361 -> "Last quarter"
            ageDays < 27.68493 -> "Waning crescent"
            else -> "New moon"
        }

        // Approximate mean lunar transit/rise/set times based on lunar age
        val riseHours = (6.0 + fraction * 24.0) % 24.0
        val setHours = (18.0 + fraction * 24.0) % 24.0

        return MoonInfo(
            phaseName = phaseName,
            cycleFraction = fraction,
            illumination = illumination,
            moonrise = formatHours(riseHours),
            moonset = formatHours(setHours)
        )
    }

    private fun formatHours(hours: Double): String {
        val totalMinutes = (hours * 60.0).roundToInt() % (24 * 60)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return "%02d:%02d".format(h, m)
    }
}
