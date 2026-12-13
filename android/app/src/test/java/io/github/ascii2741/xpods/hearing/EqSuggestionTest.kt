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
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EqSuggestionTest {
    private val frequencies = listOf(250, 500, 1000, 2000, 4000, 8000)

    private fun flat(db: Int): Map<Int, Int> = frequencies.associateWith { db }

    /** -60 dB up to 2 kHz, [highDb] at 4 and 8 kHz. */
    private fun withHighs(highDb: Int): Map<Int, Int> =
        mapOf(250 to -60, 500 to -60, 1000 to -60, 2000 to -60, 4000 to highDb, 8000 to highDb)

    @Test
    fun flatThresholdsGiveAFlatEq() {
        assertEquals(Triple(50, 50, 50), EqSuggestion.suggest(flat(-60), flat(-60)))
        assertEquals(Triple(50, 50, 50), EqSuggestion.suggest(flat(-25), flat(-25)))
    }

    @Test
    fun flatEarsAtDifferentLevelsStayFlat() {
        assertEquals(Triple(50, 50, 50), EqSuggestion.suggest(flat(-75), flat(-45)))
    }

    @Test
    fun worseHighsRaiseHighAndNotLow() {
        val (low, mid, high) = EqSuggestion.suggest(withHighs(-40), withHighs(-40))
        assertTrue("high $high", high > 50)
        assertTrue("low $low", low <= 50)
        // Bands -60, -60, -40 around a mean of -53.3.
        assertEquals(Triple(43, 43, 63), Triple(low, mid, high))
    }

    @Test
    fun betterHighsLowerHigh() {
        val (low, mid, high) = EqSuggestion.suggest(withHighs(-80), withHighs(-80))
        assertTrue("high $high", high < 50)
        assertTrue("low $low", low >= 50)
        assertEquals(Triple(57, 57, 37), Triple(low, mid, high))
    }

    @Test
    fun offsetsAreClampedToTwenty() {
        val thresholds = mapOf(250 to -80, 500 to -80, 1000 to -80, 2000 to -80, 4000 to -10, 8000 to -10)
        assertEquals(Triple(30, 30, 70), EqSuggestion.suggest(thresholds, thresholds))
    }

    @Test
    fun earsAreAveragedPerFrequency() {
        // -30 and -50 at the highs average to -40.
        assertEquals(
            EqSuggestion.suggest(withHighs(-40), withHighs(-40)),
            EqSuggestion.suggest(withHighs(-30), withHighs(-50))
        )
    }

    @Test
    fun oneEarAloneIsUsed() {
        assertEquals(Triple(43, 43, 63), EqSuggestion.suggest(withHighs(-40), emptyMap()))
        assertEquals(Triple(43, 43, 63), EqSuggestion.suggest(emptyMap(), withHighs(-40)))
    }

    @Test
    fun noThresholdsGiveAFlatEq() {
        assertEquals(Triple(50, 50, 50), EqSuggestion.suggest(emptyMap(), emptyMap()))
    }

    @Test
    fun bandWithoutDataStaysNeutral() {
        val thresholds = mapOf(250 to -50, 500 to -50, 1000 to -60, 2000 to -60)
        assertEquals(Triple(55, 45, 50), EqSuggestion.suggest(thresholds, thresholds))
    }

    @Test
    fun frequenciesOutsideTheBandsAreIgnored() {
        val thresholds = flat(-60) + mapOf(125 to -10, 3000 to -90)
        assertEquals(Triple(50, 50, 50), EqSuggestion.suggest(thresholds, thresholds))
    }

    @Test
    fun valuesStayOnTheCustomEqScale() {
        val random = Random(7)
        repeat(500) {
            val left = frequencies.associateWith { -90 + random.nextInt(81) }
            val right = frequencies.associateWith { -90 + random.nextInt(81) }
            val (low, mid, high) = EqSuggestion.suggest(left, right)
            for (value in listOf(low, mid, high)) {
                assertTrue("value $value", value in 30..70)
            }
        }
    }
}
