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
import io.github.ascii2741.xpods.data.BatteryComponent.CASE
import io.github.ascii2741.xpods.data.BatteryComponent.LEFT
import io.github.ascii2741.xpods.data.BatteryComponent.RIGHT
import io.github.ascii2741.xpods.data.BatteryStatus.CHARGING
import io.github.ascii2741.xpods.data.BatteryStatus.DISCONNECTED
import io.github.ascii2741.xpods.data.BatteryStatus.NOT_CHARGING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryEstimatorTest {
    private val estimator = BatteryEstimator()

    private fun sample(minute: Int, level: Int?) = estimator.onSample(minute * 60_000L, level)

    private fun assertRate(expected: Float) = assertEquals(expected, estimator.minutesPerPercent!!, 0.001f)

    @Test
    fun fivePointsGiveARateAndLaterOnesAreSmoothed() {
        assertFalse(sample(0, 80))
        assertTrue(sample(20, 75))
        assertRate(4.0f)
        assertTrue(sample(45, 70)) // 5.0 minutes per point
        assertRate(4.3f)
    }

    @Test
    fun aSmallDropGivesNoRate() {
        sample(0, 80)
        assertFalse(sample(5, 79))
        assertNull(estimator.minutesPerPercent)
    }

    @Test
    fun aDropThatIsTooFastIsRejectedAndMovesTheAnchor() {
        sample(0, 80)
        assertFalse(sample(1, 60))
        assertNull(estimator.minutesPerPercent)
        assertTrue(sample(21, 55))
        assertRate(4.0f)
    }

    @Test
    fun aDropThatIsTooSlowIsRejected() {
        sample(0, 80)
        for (points in 1..5) assertFalse(sample(points * 30, 80 - points))
        assertNull(estimator.minutesPerPercent)
    }

    @Test
    fun theOtherBudComingOutOfTheCaseIsNotADischarge() {
        sample(0, 80)
        sample(4, 79)
        sample(8, 78)
        sample(12, 77)
        // The other bud has 68 %: 12 points in 13 minutes would pass for a drain of 1.1.
        assertFalse(sample(13, 68))
        assertNull(estimator.minutesPerPercent)
        assertTrue(sample(33, 63))
        assertRate(4.0f)
    }

    @Test
    fun aPointLostRightAfterAPacketStillCounts() {
        sample(0, 80)
        for (points in 1..5) {
            // The other bud's packet comes a second earlier and still has the old lowest level.
            assertFalse(estimator.onSample(points * 240_000L - 1_000, 81 - points))
            assertEquals(points == 5, sample(points * 4, 80 - points))
        }
        assertRate(4.0f)
    }

    @Test
    fun aClosedConnectionForgetsTheAnchor() {
        sample(0, 80)
        assertFalse(sample(10, null))
        assertFalse(sample(20, 75))
    }

    @Test
    fun aRisingLevelMovesTheAnchor() {
        sample(0, 50)
        assertFalse(sample(10, 70))
        assertTrue(sample(30, 65))
        assertRate(4.0f)
    }

    @Test
    fun aLongGapMovesTheAnchor() {
        sample(0, 80)
        assertFalse(sample(90, 75))
        assertNull(estimator.minutesPerPercent)
    }

    @Test
    fun resetToTheCurrentRateKeepsTheAnchor() {
        sample(0, 80)
        sample(20, 75)
        estimator.reset(4.0f)
        assertTrue(sample(40, 70))
        assertRate(4.0f)
    }

    @Test
    fun resetForgetsRateAndAnchor() {
        sample(0, 80)
        sample(20, 75)
        estimator.reset(null)
        assertFalse(sample(40, 70))
        assertNull(estimator.minutesPerPercent)
    }

    @Test
    fun measurableLevelIsTheLowestBudOutOfTheCase() {
        val left = Battery(LEFT, 40, NOT_CHARGING)
        val right = Battery(RIGHT, 60, NOT_CHARGING)
        fun level(vararg batteries: Battery) = BatteryEstimator.measurableLevel(batteries.toList(), wearing = true)

        assertEquals(40, level(left, right))
        assertEquals(40, level(left, Battery(RIGHT, 60, CHARGING)))
        assertEquals(60, level(Battery(LEFT, 40, CHARGING), right))
        assertEquals(60, level(Battery(LEFT, -1, NOT_CHARGING), right))
        assertEquals(40, level(left, right, Battery(CASE, 10, NOT_CHARGING)))
        assertNull(level(Battery(LEFT, 0, DISCONNECTED), Battery(RIGHT, 0, DISCONNECTED)))
        assertNull(BatteryEstimator.measurableLevel(listOf(left, right), wearing = false))
    }

    @Test
    fun minutesLeftIsTheLowestLevelTimesTheRate() {
        val buds = listOf(Battery(LEFT, 40, NOT_CHARGING), Battery(RIGHT, 60, NOT_CHARGING))
        assertEquals(160, BatteryEstimator.minutesLeft(buds, 4.0f))
        assertNull(BatteryEstimator.minutesLeft(buds, null))
        assertNull(BatteryEstimator.minutesLeft(emptyList(), 4.0f))
    }
}
