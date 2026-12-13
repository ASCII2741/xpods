/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2026 notice.

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.ascii2741.xpods.hearing

import kotlin.math.roundToInt

/**
 * Turns hearing-check thresholds into a Custom EQ suggestion (low, mid, high on the AirPods'
 * 0..100 scale, 50 = flat).
 *
 * The values are relative only. They compare the listener's own bands with each other: a band
 * that needed louder tones than the listener's average is raised, a band heard better is
 * lowered. They say nothing about how well someone hears, and equal thresholds everywhere
 * always give a flat EQ. Pure.
 */
object EqSuggestion {
    const val NEUTRAL = 50
    const val MAX_OFFSET = 20

    val LOW_BAND = listOf(250, 500)
    val MID_BAND = listOf(1000, 2000)
    val HIGH_BAND = listOf(4000, 8000)

    /**
     * [left] and [right] map frequency (Hz) to threshold (dB below full scale; higher means a
     * louder tone was needed). Each frequency is averaged over the ears that have it; each band is
     * the mean of its frequencies. Band value = 50 + clamp(band - mean of the bands, -20, 20),
     * rounded and kept within 0..100. A band without any data stays at 50.
     */
    fun suggest(left: Map<Int, Int>, right: Map<Int, Int>): Triple<Int, Int, Int> {
        fun frequencyMean(frequency: Int): Double? =
            listOfNotNull(left[frequency], right[frequency]).takeIf { it.isNotEmpty() }?.average()

        fun bandMean(band: List<Int>): Double? =
            band.mapNotNull(::frequencyMean).takeIf { it.isNotEmpty() }?.average()

        val bands = listOf(bandMean(LOW_BAND), bandMean(MID_BAND), bandMean(HIGH_BAND))
        val known = bands.filterNotNull()
        if (known.isEmpty()) return Triple(NEUTRAL, NEUTRAL, NEUTRAL)
        val overall = known.average()

        fun value(band: Double?): Int {
            if (band == null) return NEUTRAL
            val offset = (band - overall).coerceIn(-MAX_OFFSET.toDouble(), MAX_OFFSET.toDouble())
            return (NEUTRAL + offset).roundToInt().coerceIn(0, 100)
        }

        return Triple(value(bands[0]), value(bands[1]), value(bands[2]))
    }
}
