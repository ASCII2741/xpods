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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HeartRateBatcherTest {
    private val base = 1_765_000_000_000L

    @Test
    fun oneSecondSamplesCloseOneBatchPerMinute() {
        val batcher = HeartRateBatcher(windowMs = 60_000)
        val closed = (0 until 130).mapNotNull { i -> batcher.add(base + i * 1_000L, 60 + i % 40) }

        assertEquals(2, closed.size)
        assertEquals(60, closed[0].samples.size)
        assertEquals(base, closed[0].startMillis)
        assertEquals(base + 59_000 + 1, closed[0].endMillis)
        assertEquals(60, closed[1].samples.size)
        assertEquals(base + 60_000, closed[1].startMillis)
        assertEquals(base + 119_000 + 1, closed[1].endMillis)

        val rest = batcher.flush()
        assertNotNull(rest)
        assertEquals(10, rest!!.samples.size)
        assertEquals(base + 120_000, rest.startMillis)
        assertEquals(base + 129_000 + 1, rest.endMillis)
        assertNull(batcher.flush())
    }

    @Test
    fun batchesKeepEverySampleInOrder() {
        val batcher = HeartRateBatcher(windowMs = 60_000)
        val input = (0 until 130).map { i -> HeartRateSample(base + i * 1_000L, 50 + i) }
        val output = ArrayList<HeartRateSample>()
        input.forEach { sample -> batcher.add(sample.timeMillis, sample.bpm)?.let { output += it.samples } }
        batcher.flush()?.let { output += it.samples }

        assertEquals(input.map { it.timeMillis }, output.map { it.timeMillis })
        assertEquals(input.map { it.bpm }, output.map { it.bpm })
    }

    @Test
    fun aGapOfFiveMinutesClosesTheOpenWindow() {
        val batcher = HeartRateBatcher(windowMs = 60_000)
        for (i in 0 until 10) assertNull(batcher.add(base + i * 1_000L, 70))

        val closed = batcher.add(base + 5 * 60_000L, 72)
        assertNotNull(closed)
        assertEquals(10, closed!!.samples.size)
        assertEquals(base, closed.startMillis)
        assertEquals(base + 9_000 + 1, closed.endMillis)

        val next = batcher.flush()
        assertNotNull(next)
        assertEquals(1, next!!.samples.size)
        assertEquals(base + 5 * 60_000L, next.startMillis)
        assertEquals(base + 5 * 60_000L + 1, next.endMillis)
    }

    @Test
    fun flushOnEmptyReturnsNull() {
        assertNull(HeartRateBatcher().flush())
    }

    @Test
    fun theWindowEndIsExclusive() {
        val batcher = HeartRateBatcher(windowMs = 60_000)
        assertNull(batcher.add(base, 80))
        assertNull(batcher.add(base + 59_999, 81))
        val closed = batcher.add(base + 60_000, 82)
        assertNotNull(closed)
        assertEquals(2, closed!!.samples.size)
        assertEquals(base + 60_000, closed.endMillis)
    }

    @Test
    fun aSingleSampleStillHasAPositiveLength() {
        val batcher = HeartRateBatcher()
        batcher.add(base, 90)
        val batch = batcher.flush()!!
        assertEquals(base, batch.startMillis)
        assertEquals(base + 1, batch.endMillis)
    }

    @Test
    fun aClockGoingBackwardsClosesTheWindow() {
        val batcher = HeartRateBatcher(windowMs = 60_000)
        assertNull(batcher.add(base, 75))
        assertNull(batcher.add(base + 10_000, 76))

        val closed = batcher.add(base - 3_600_000, 77)
        assertNotNull(closed)
        assertEquals(2, closed!!.samples.size)
        assertEquals(base + 10_000 + 1, closed.endMillis)

        val next = batcher.flush()!!
        assertEquals(base - 3_600_000, next.startMillis)
        assertEquals(1, next.samples.size)
    }

    @Test
    fun textFormsDoNotContainTheHeartRate() {
        val batcher = HeartRateBatcher()
        batcher.add(base, 187)
        val batch = batcher.flush()!!
        assertFalse(batch.toString().contains("187"))
        assertFalse(batch.samples.single().toString().contains("187"))
    }
}
