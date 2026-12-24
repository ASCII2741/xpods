/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors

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

package io.github.ascii2741.xpods.insights

import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryComponent
import io.github.ascii2741.xpods.data.BatteryStatus
import kotlin.math.roundToInt

/** After a longer time without an event nobody knows whether the AirPods were still worn. */
internal const val MAX_GAP_MS = 45 * 60_000L

/**
 * Learns how fast the AirPods drain while they are worn, from the level of the lowest bud. Each drop
 * of [MIN_POINTS] gives one measurement. Pure and not thread-safe; callers serialise access.
 */
class BatteryEstimator(initial: Float? = null) {
    private class Sample(val atMs: Long, val level: Int)

    /** Minutes of wear per battery percent; null until one discharge of 5 points was seen. */
    var minutesPerPercent: Float? = initial
        private set

    /** Start of the drop being measured. */
    private var anchor: Sample? = null
    private var last: Sample? = null

    /** Feed on every AACP battery packet, and with null when the connection closes. True when the rate changed. */
    fun onSample(nowElapsedMs: Long, level: Int?): Boolean {
        val sample = level?.let { Sample(nowElapsedMs, it) }
        val from = anchor
        val previous = last
        last = sample
        if (sample == null || from == null || previous == null ||
            sample.level > from.level || !continues(previous, sample)
        ) {
            anchor = sample
            return false
        }
        val points = from.level - sample.level
        if (points < MIN_POINTS) return false
        anchor = sample
        val measured = (sample.atMs - from.atMs) / 60_000f / points
        if (measured !in PLAUSIBLE) return false
        minutesPerPercent = minutesPerPercent?.let { 0.7f * it + 0.3f * measured } ?: measured
        return true
    }

    private fun continues(previous: Sample, sample: Sample): Boolean {
        val gapMs = sample.atMs - previous.atMs
        val points = previous.level - sample.level
        // Several points gone faster than any discharge: the other, emptier bud came out of the case.
        return gapMs <= MAX_GAP_MS && (points < 2 || gapMs >= points * 60_000L * PLAUSIBLE.start)
    }

    /** Takes [value] as the rate and forgets the anchor. Does nothing when [value] equals the current rate. */
    fun reset(value: Float?) {
        if (value == minutesPerPercent) return
        minutesPerPercent = value
        anchor = null
    }

    companion object {
        /** Float in the "settings" file, one per pair of AirPods. */
        const val PREF_KEY = "drain_min_per_pct"

        private const val MIN_POINTS = 5

        /** Minutes per percent: a full charge lasts between 1 h 40 min and 33 h (AirPods Max: 20 h and more). */
        private val PLAUSIBLE = 1f..20f

        /** Lowest level of the buds that are out of the case; null when not [wearing] or when none reports a level. */
        fun measurableLevel(batteries: List<Battery>, wearing: Boolean): Int? {
            if (!wearing) return null
            return batteries.filter {
                it.component != BatteryComponent.CASE && it.status == BatteryStatus.NOT_CHARGING && it.level in 1..100
            }.minOfOrNull { it.level }
        }

        /** Until the first bud is empty, worn or not; null while the rate is unknown or no bud is out of the case. */
        fun minutesLeft(batteries: List<Battery>, minutesPerPercent: Float?): Int? {
            val level = measurableLevel(batteries, wearing = true) ?: return null
            return minutesPerPercent?.let { (level * it).roundToInt() }
        }
    }
}
