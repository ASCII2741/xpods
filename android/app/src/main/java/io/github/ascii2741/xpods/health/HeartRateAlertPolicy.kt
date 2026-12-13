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

package io.github.ascii2741.xpods.health

/**
 * Decides when a high or low heart-rate alert is due. Pure: the caller passes every reading
 * with its time, so the rules are tested without a clock. Not thread-safe; call it from one
 * thread or under a lock.
 *
 * An alert fires when the readings stay above `high` (or below `low`) for [sustainMs], and at
 * most once per [cooldownMs] for each kind. A reading back in range restarts the timer. So
 * does a gap of more than [maxGapMs] between two readings (the sensor lost contact, so the
 * time in between proves nothing) and a change of the threshold.
 */
class HeartRateAlertPolicy(
    private val sustainMs: Long = 60_000,
    private val cooldownMs: Long = 600_000,
    private val maxGapMs: Long = 30_000
) {
    enum class Alert { HIGH, LOW }

    private class Tracker {
        var threshold: Int? = null
        var outsideSince: Long? = null
        var lastAlertAt: Long? = null
    }

    private val high = Tracker()
    private val low = Tracker()
    private var lastReadingAt: Long? = null

    /**
     * Feeds one reading. [high] and [low] are the current limits, null when that alert is off.
     * Returns the alert to show now, or null.
     */
    fun evaluate(bpm: Int, nowMillis: Long, high: Int?, low: Int?): Alert? {
        val previous = lastReadingAt
        val gap = previous != null && (nowMillis - previous > maxGapMs || nowMillis < previous)
        lastReadingAt = nowMillis
        // The settings keep the two ranges apart (high >= 120, low <= 60), so at most one fires.
        val highDue = this.high.update(high, high != null && bpm > high, nowMillis, gap)
        val lowDue = this.low.update(low, low != null && bpm < low, nowMillis, gap)
        return when {
            highDue -> Alert.HIGH
            lowDue -> Alert.LOW
            else -> null
        }
    }

    /** Forgets every timer and cooldown, e.g. when a new measurement starts. */
    fun reset() {
        for (tracker in listOf(high, low)) {
            tracker.threshold = null
            tracker.outsideSince = null
            tracker.lastAlertAt = null
        }
        lastReadingAt = null
    }

    private fun Tracker.update(limit: Int?, outside: Boolean, now: Long, gap: Boolean): Boolean {
        if (limit != threshold) {
            threshold = limit
            outsideSince = null
        }
        if (!outside) {
            outsideSince = null
            return false
        }
        val since = outsideSince?.takeUnless { gap } ?: now
        outsideSince = since
        if (now - since < sustainMs) return false
        val last = lastAlertAt
        if (last != null && now >= last && now - last < cooldownMs) return false
        lastAlertAt = now
        return true
    }
}
