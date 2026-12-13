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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutStatsTest {
    private val start = 1_765_000_000_000L

    /** The wall-clock time [seconds] after the start. */
    private fun at(seconds: Int): Long = start + seconds * 1_000L

    @Test
    fun averageAndMax() {
        val stats = WorkoutStats(start)
        assertEquals(0, stats.sampleCount)
        assertEquals(0, stats.average)
        assertEquals(0, stats.max)

        assertTrue(stats.add(100, at(1)))
        assertTrue(stats.add(121, at(2)))
        assertTrue(stats.add(110, at(3)))
        assertEquals(3, stats.sampleCount)
        assertEquals(110, stats.average) // 331 / 3 = 110.3
        assertEquals(121, stats.max)

        assertTrue(stats.add(118, at(4)))
        assertEquals(112, stats.average) // 449 / 4 = 112.25
        assertEquals(121, stats.max)
    }

    @Test
    fun averageRoundsHalfUp() {
        val stats = WorkoutStats(start)
        stats.add(100, at(1))
        stats.add(101, at(2))
        assertEquals(101, stats.average) // 100.5
    }

    @Test
    fun zonesStartAtFiftyToNinetyPercentOfTheMaximum() {
        val stats = WorkoutStats(start, maxHeartRate = 190)
        assertEquals(listOf(95, 114, 133, 152, 171), (1..5).map { stats.zoneStart(it) })
        assertEquals(0, stats.zoneOf(94))
        assertEquals(1, stats.zoneOf(95))
        assertEquals(1, stats.zoneOf(113))
        assertEquals(2, stats.zoneOf(114))
        assertEquals(3, stats.zoneOf(133))
        assertEquals(4, stats.zoneOf(152))
        assertEquals(4, stats.zoneOf(170))
        assertEquals(5, stats.zoneOf(171))
        assertEquals(5, stats.zoneOf(240))
    }

    @Test
    fun zoneStartIsTheFirstBpmOfItsZone() {
        for (max in listOf(150, 187, 190, 203, 220)) {
            val stats = WorkoutStats(start, max)
            for (zone in 1..WorkoutStats.ZONES) {
                val first = stats.zoneStart(zone)
                assertEquals("max $max zone $zone", zone, stats.zoneOf(first))
                assertEquals("max $max below zone $zone", zone - 1, stats.zoneOf(first - 1))
            }
        }
    }

    @Test
    fun oneSecondReadingsAddOneSecondToTheirZone() {
        // Zones from 100, 120, 140, 160 and 180 bpm.
        val stats = WorkoutStats(start, maxHeartRate = 200)
        val readings = listOf(90, 90, 110, 110, 130, 130, 130, 150, 170, 190, 185)
        readings.forEachIndexed { i, bpm -> assertTrue(stats.add(bpm, at(i + 1))) }

        // The two readings below zone 1 add no zone time.
        assertArrayEquals(intArrayOf(2, 3, 1, 1, 2), stats.zoneSeconds())
        assertEquals(11_000L, stats.activeMillis(at(11)))
    }

    @Test
    fun pauseExcludesTime() {
        val stats = WorkoutStats(start, maxHeartRate = 200)
        for (s in 1..9) assertTrue(stats.add(130, at(s)))

        stats.pause(at(10))
        assertTrue(stats.paused)
        assertEquals(at(10), stats.pausedSince)
        // The active time stands still and readings are not counted while paused.
        assertEquals(10_000L, stats.activeMillis(at(40)))
        assertFalse(stats.add(150, at(30)))
        // A second pause does not move the start of the pause.
        stats.pause(at(50))
        assertEquals(at(10), stats.pausedSince)

        stats.resume(at(70))
        assertFalse(stats.paused)
        assertNull(stats.pausedSince)
        for (s in 71..75) assertTrue(stats.add(130, at(s)))

        // 75 s on the clock minus the 60 s pause.
        assertEquals(15_000L, stats.activeMillis(at(75)))
        // 9 s before the pause; 2 s for the first reading after it (active time 9 s to 11 s),
        // then 1 s for each of the next four. The paused minute adds nothing.
        assertArrayEquals(intArrayOf(0, 15, 0, 0, 0), stats.zoneSeconds())
        assertEquals(14, stats.sampleCount)
        assertEquals(130, stats.max)

        // Resume while running changes nothing.
        stats.resume(at(76))
        assertEquals(16_000L, stats.activeMillis(at(76)))
    }

    @Test
    fun readingsFromBeforeAResumeAreIgnored() {
        val stats = WorkoutStats(start)
        stats.pause(at(10))
        stats.resume(at(20))
        assertFalse(stats.add(120, at(15)))
        assertTrue(stats.add(120, at(21)))
        assertEquals(1, stats.sampleCount)
    }

    @Test
    fun aSixtySecondGapAddsAtMostFiveSeconds() {
        val stats = WorkoutStats(start, maxHeartRate = 200)
        stats.add(130, at(1))
        stats.add(130, at(2))
        // The next reading, in zone 3, arrives after a 60 s gap.
        stats.add(150, at(62))
        assertArrayEquals(intArrayOf(0, 2, 5, 0, 0), stats.zoneSeconds())

        stats.add(150, at(63))
        assertArrayEquals(intArrayOf(0, 2, 6, 0, 0), stats.zoneSeconds())
    }

    @Test
    fun theFirstReadingAddsAtMostFiveSeconds() {
        val stats = WorkoutStats(start, maxHeartRate = 200)
        // The sensor needed 40 s to find a pulse.
        stats.add(130, at(40))
        assertArrayEquals(intArrayOf(0, 5, 0, 0, 0), stats.zoneSeconds())
    }

    @Test
    fun invalidAndOutOfOrderReadingsAreIgnored() {
        val stats = WorkoutStats(start)
        assertFalse(stats.add(120, start - 1)) // before the start
        assertTrue(stats.add(120, at(1)))
        assertFalse(stats.add(125, at(1))) // the same reading again
        assertFalse(stats.add(125, at(1) - 500)) // older than the last one
        assertFalse(stats.add(0, at(2)))
        assertFalse(stats.add(301, at(3)))

        assertEquals(1, stats.sampleCount)
        assertEquals(120, stats.average)
        assertEquals(120, stats.max)
    }

    @Test
    fun activeTimeNeverGoesBelowZero() {
        val stats = WorkoutStats(start)
        assertEquals(0L, stats.activeMillis(start - 5_000))
        assertEquals(0L, stats.activeMillis(start))
        assertEquals(3_000L, stats.activeMillis(at(3)))
    }

    @Test
    fun zoneSecondsReturnsACopy() {
        val stats = WorkoutStats(start, maxHeartRate = 200)
        stats.add(130, at(1))
        stats.zoneSeconds()[1] = 99
        assertEquals(1, stats.zoneSeconds()[1])
    }

    @Test
    fun textFormDoesNotContainTheHeartRate() {
        val stats = WorkoutStats(start)
        stats.add(187, at(1))
        assertFalse(stats.toString().contains("187"))
    }
}
