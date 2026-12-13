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
 * One heart-rate reading. bpm is health data: never log it. toString leaves it out so the
 * value cannot reach logcat by accident.
 */
data class HeartRateSample(val timeMillis: Long, val bpm: Int) {
    override fun toString(): String = "HeartRateSample(timeMillis=$timeMillis)"
}

/**
 * The samples of one closed window, in arrival order. startMillis is the first sample time,
 * endMillis is the last sample time + 1 (exclusive), so a batch always has a positive length.
 */
data class HeartRateBatch(
    val startMillis: Long,
    val endMillis: Long,
    val samples: List<HeartRateSample>
) {
    override fun toString(): String =
        "HeartRateBatch(startMillis=$startMillis, endMillis=$endMillis, samples=${samples.size})"
}

/**
 * Groups live readings into windows of [windowMs] so Health Connect gets one record per
 * window instead of one per reading. Pure Kotlin; the caller supplies the times.
 *
 * A window starts at its first sample. A sample that arrives [windowMs] or more after the
 * window start (this includes a long gap) closes the window, which add() returns, and opens
 * the next one. A sample older than the previous one (the clock went backwards) also closes
 * the window, so a batch never covers samples out of order.
 */
class HeartRateBatcher(private val windowMs: Long = 60_000) {

    init {
        require(windowMs > 0) { "windowMs must be positive" }
    }

    private val samples = ArrayList<HeartRateSample>()
    private var windowStart = 0L

    /** Adds one reading. Returns the window this sample closed, if any. */
    @Synchronized
    fun add(timeMillis: Long, bpm: Int): HeartRateBatch? {
        val closed = if (
            samples.isNotEmpty() &&
            (timeMillis - windowStart >= windowMs || timeMillis < samples.last().timeMillis)
        ) {
            close()
        } else {
            null
        }
        if (samples.isEmpty()) windowStart = timeMillis
        samples.add(HeartRateSample(timeMillis, bpm))
        return closed
    }

    /** Closes and returns the open window, or null when it holds no samples. */
    @Synchronized
    fun flush(): HeartRateBatch? = if (samples.isEmpty()) null else close()

    private fun close(): HeartRateBatch {
        val batch = HeartRateBatch(
            startMillis = samples.first().timeMillis,
            endMillis = samples.last().timeMillis + 1,
            samples = samples.toList()
        )
        samples.clear()
        return batch
    }
}
