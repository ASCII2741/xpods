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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ThresholdSearchTest {
    /** Answers with [hears] for each presented level until the search has a result. */
    private fun runToResult(search: ThresholdSearch, hears: (Int) -> Boolean): Int {
        while (search.result == null) {
            search.onResponse(hears(search.currentDb))
        }
        return search.result!!
    }

    @Test
    fun listenerAtMinus55ConvergesWithinFiveDb() {
        val search = ThresholdSearch()
        val result = runToResult(search) { level -> level >= -55 }
        assertTrue("result $result", abs(result - -55) <= 5)
        assertFalse(search.notHeard)
        assertTrue(search.presentations <= ThresholdSearch.MAX_PRESENTATIONS)
    }

    @Test
    fun followsDownTenUpFive() {
        val search = ThresholdSearch()
        val levels = mutableListOf<Int>()
        while (search.result == null) {
            levels += search.currentDb
            search.onResponse(search.currentDb >= -55)
        }
        // Heard, heard, heard, missed, heard going up, missed, missed, heard going up again.
        assertEquals(listOf(-30, -40, -50, -60, -55, -65, -60, -55), levels)
        assertEquals(-55, search.result)
        assertEquals(8, search.presentations)
    }

    @Test
    fun everyListenerInRangeConvergesWithinFiveDb() {
        for (threshold in -95..-10) {
            val search = ThresholdSearch()
            val result = runToResult(search) { level -> level >= threshold }
            assertFalse("threshold $threshold gave up", search.notHeard)
            assertTrue("threshold $threshold gave $result", abs(result - threshold) <= 5)
            assertTrue(
                "threshold $threshold took ${search.presentations} presentations",
                search.presentations <= ThresholdSearch.MAX_PRESENTATIONS
            )
        }
    }

    @Test
    fun neverHeardEndsAtMaxDbAfterTwelvePresentations() {
        val search = ThresholdSearch()
        repeat(ThresholdSearch.MAX_PRESENTATIONS - 1) {
            search.onResponse(false)
            assertNull(search.result)
            assertTrue(search.currentDb in search.minDb..search.maxDb)
        }
        search.onResponse(false)
        assertEquals(search.maxDb, search.result)
        assertTrue(search.notHeard)
        assertEquals(12, search.presentations)
    }

    @Test
    fun alwaysHeardEndsAtTheFloor() {
        val search = ThresholdSearch()
        assertEquals(search.minDb, runToResult(search) { true })
        assertFalse(search.notHeard)
        assertEquals(8, search.presentations)
    }

    @Test
    fun givingUpKeepsTheLowestLevelHeardGoingUp() {
        // A listener at -80 dB who misses the second ascending tone at -80, the twelfth one.
        val search = ThresholdSearch()
        listOf(true, true, true, true, true, true, false, false, true, false, false, false)
            .forEach { search.onResponse(it) }
        assertEquals(-80, search.result)
        assertFalse(search.notHeard)
        assertEquals(12, search.presentations)
    }

    @Test
    fun levelsStayWithinBounds() {
        val random = Random(42)
        val ranges = listOf(Triple(-30, -90, -10), Triple(-20, -40, -10), Triple(-90, -90, -10), Triple(-10, -90, -10))
        for ((start, min, max) in ranges) {
            repeat(500) {
                val search = ThresholdSearch(start, min, max)
                while (search.result == null) {
                    assertTrue(search.currentDb in min..max)
                    search.onResponse(random.nextBoolean())
                }
                assertTrue(search.result!! in min..max)
                assertTrue(search.presentations <= ThresholdSearch.MAX_PRESENTATIONS)
            }
        }
    }

    @Test
    fun answersAfterTheResultAreIgnored() {
        val search = ThresholdSearch()
        runToResult(search) { level -> level >= -55 }
        val presentations = search.presentations
        val level = search.currentDb
        search.onResponse(true)
        search.onResponse(false)
        assertEquals(-55, search.result)
        assertEquals(presentations, search.presentations)
        assertEquals(level, search.currentDb)
    }

    @Test(expected = IllegalArgumentException::class)
    fun startOutsideTheRangeIsRejected() {
        ThresholdSearch(startDb = -5)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyRangeIsRejected() {
        ThresholdSearch(startDb = -30, minDb = -30, maxDb = -30)
    }
}
