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
 * Figures of one workout: average and highest heart rate, time in five heart-rate zones, and the
 * active time without pauses. Pure Kotlin: the caller passes every time, so the rules are tested
 * without clocks. Safe to use from several threads.
 *
 * Zones start at 50, 60, 70, 80 and 90 % of [maxHeartRate]. Zone 5 has no upper limit, and a
 * reading below 50 % is in no zone.
 *
 * Zone time comes from the interval between consecutive counted readings (for the first one, the
 * interval since the start), measured in active time and capped at [MAX_ZONE_CREDIT_MS] per
 * reading. It goes to the zone of the reading that ends the interval, because a reading describes
 * the beats just before it. The cap keeps a gap in the readings (a bud out of the ear, the sensor
 * searching again) from being counted in a zone.
 *
 * Ignored readings: while paused, older than [startMillis] or the last resume, not newer than the
 * previous counted reading, or outside 1..300 bpm.
 *
 * bpm values are health data: nothing here logs them, and toString leaves them out.
 */
class WorkoutStats(
    val startMillis: Long,
    val maxHeartRate: Int = DEFAULT_MAX_HEART_RATE
) {
    init {
        require(maxHeartRate > 0) { "maxHeartRate must be positive" }
    }

    // Everything below is guarded by this object's monitor.
    private var count = 0
    private var sum = 0L
    private var highest = 0
    private val zoneMillis = LongArray(ZONES)
    private var lastReadingAt = Long.MIN_VALUE
    private var lastReadingActive = 0L
    private var pausedTotal = 0L
    private var pausedAt: Long? = null
    private var resumedAt = startMillis

    /** Number of counted readings. */
    val sampleCount: Int
        @Synchronized get() = count

    /** Rounded mean of the counted readings; 0 before the first one. */
    val average: Int
        @Synchronized get() = if (count == 0) 0 else ((sum + count / 2) / count).toInt()

    /** Highest counted reading; 0 before the first one. */
    val max: Int
        @Synchronized get() = highest

    /** When the current pause began, or null while the workout runs. */
    val pausedSince: Long?
        @Synchronized get() = pausedAt

    val paused: Boolean
        @Synchronized get() = pausedAt != null

    /** Counts one reading taken at [atMillis]. Returns false when it was ignored (see the class comment). */
    @Synchronized
    fun add(bpm: Int, atMillis: Long): Boolean {
        if (bpm !in MIN_BPM..MAX_BPM) return false
        if (pausedAt != null || atMillis < resumedAt || atMillis <= lastReadingAt) return false
        // Every pause ended before the last resume, and atMillis is not older than that resume.
        val active = (atMillis - startMillis - pausedTotal).coerceAtLeast(0L)
        val zone = zoneOf(bpm)
        if (zone > 0) {
            zoneMillis[zone - 1] += (active - lastReadingActive).coerceIn(0L, MAX_ZONE_CREDIT_MS)
        }
        lastReadingAt = atMillis
        lastReadingActive = active
        count++
        sum += bpm
        if (bpm > highest) highest = bpm
        return true
    }

    /** Whole seconds spent in zones 1 to 5; index 0 is zone 1. A new array on every call. */
    @Synchronized
    fun zoneSeconds(): IntArray = IntArray(ZONES) { (zoneMillis[it] / 1_000).toInt() }

    /** Time since [startMillis] without the pauses. Stands still while paused. */
    @Synchronized
    fun activeMillis(now: Long): Long {
        val end = pausedAt ?: now
        return (end - startMillis - pausedTotal).coerceAtLeast(0L)
    }

    /** Stops the active time. Does nothing while already paused. */
    @Synchronized
    fun pause(now: Long) {
        if (pausedAt != null) return
        pausedAt = maxOf(now, resumedAt)
    }

    /** Continues the active time. Does nothing while running. */
    @Synchronized
    fun resume(now: Long) {
        val since = pausedAt ?: return
        val end = maxOf(now, since)
        pausedTotal += end - since
        pausedAt = null
        resumedAt = end
    }

    /** Zone 1 to 5 for [bpm], or 0 when it is below 50 % of [maxHeartRate]. */
    fun zoneOf(bpm: Int): Int {
        for (zone in ZONES downTo 1) {
            // Zone n starts at (n + 4) * 10 % of the maximum.
            if (bpm.toLong() * 10 >= (zone + 4).toLong() * maxHeartRate) return zone
        }
        return 0
    }

    /** The lowest bpm in [zone] (1 to 5). */
    fun zoneStart(zone: Int): Int {
        require(zone in 1..ZONES) { "zone must be in 1..$ZONES" }
        return (((zone + 4).toLong() * maxHeartRate + 9) / 10).toInt()
    }

    @Synchronized
    override fun toString(): String = "WorkoutStats(startMillis=$startMillis, readings=$count)"

    companion object {
        const val DEFAULT_MAX_HEART_RATE = 190
        const val ZONES = 5
        /** The most zone time a single reading can add. */
        const val MAX_ZONE_CREDIT_MS = 5_000L

        /** Health Connect's accepted range for a heart-rate sample. */
        private const val MIN_BPM = 1
        private const val MAX_BPM = 300
    }
}
