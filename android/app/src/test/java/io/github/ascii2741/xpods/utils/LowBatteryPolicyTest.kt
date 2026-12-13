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

package io.github.ascii2741.xpods.utils

import io.github.ascii2741.xpods.data.BatteryComponent.CASE
import io.github.ascii2741.xpods.data.BatteryComponent.LEFT
import io.github.ascii2741.xpods.data.BatteryComponent.RIGHT
import io.github.ascii2741.xpods.data.BatteryStatus.CHARGING
import io.github.ascii2741.xpods.data.BatteryStatus.DISCONNECTED
import io.github.ascii2741.xpods.data.BatteryStatus.NOT_CHARGING
import io.github.ascii2741.xpods.data.BatteryStatus.OPTIMIZED_CHARGING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LowBatteryPolicyTest {

    /** Runs the levels through [policy] for [component] while discharging; returns each result. */
    private fun discharge(policy: LowBatteryPolicy, component: Int, vararg levels: Int): List<Int?> =
        levels.map { policy.evaluate(component, it, NOT_CHARGING) }

    @Test
    fun crossingTwentyFiresTwenty() {
        val policy = LowBatteryPolicy()
        assertEquals(listOf(null, 20), discharge(policy, LEFT, 25, 20))
    }

    @Test
    fun levelsBelowTwentyDoNotFireAgain() {
        val policy = LowBatteryPolicy()
        assertEquals(listOf(null, 20, null, null), discharge(policy, LEFT, 25, 20, 19, 18))
    }

    @Test
    fun crossingTenFiresTenOnce() {
        val policy = LowBatteryPolicy()
        assertEquals(
            listOf(null, 20, null, null, 10, null, null),
            discharge(policy, LEFT, 25, 20, 19, 18, 10, 9, 5)
        )
    }

    @Test
    fun chargingClearsTheMemory() {
        val policy = LowBatteryPolicy()
        assertEquals(20, policy.evaluate(LEFT, 20, NOT_CHARGING))
        assertNull(policy.evaluate(LEFT, 20, CHARGING))
        assertEquals(20, policy.evaluate(LEFT, 20, NOT_CHARGING))
    }

    @Test
    fun optimizedChargingClearsTheMemory() {
        val policy = LowBatteryPolicy()
        assertEquals(10, policy.evaluate(RIGHT, 10, NOT_CHARGING))
        assertNull(policy.evaluate(RIGHT, 12, OPTIMIZED_CHARGING))
        assertEquals(20, policy.evaluate(RIGHT, 20, NOT_CHARGING))
    }

    @Test
    fun chargingNeverFires() {
        val policy = LowBatteryPolicy()
        assertNull(policy.evaluate(CASE, 5, CHARGING))
        assertNull(policy.evaluate(CASE, 5, OPTIMIZED_CHARGING))
    }

    @Test
    fun jitterAroundTheThresholdFiresOnce() {
        val policy = LowBatteryPolicy()
        assertEquals(listOf(null, 20, null, null), discharge(policy, LEFT, 21, 20, 21, 20))
    }

    @Test
    fun recoveringFivePointsAboveTheHighestThresholdClearsTheMemory() {
        val policy = LowBatteryPolicy()
        assertEquals(listOf(20, null, null), discharge(policy, LEFT, 20, 24, 20))
        assertEquals(listOf(null, 20), discharge(policy, LEFT, 25, 20))
    }

    @Test
    fun disconnectedWithLevelZeroNeverFires() {
        val policy = LowBatteryPolicy()
        assertNull(policy.evaluate(LEFT, 0, DISCONNECTED))
        assertNull(policy.evaluate(RIGHT, 0, DISCONNECTED))
        assertNull(policy.evaluate(CASE, 0, DISCONNECTED))
        assertNull(policy.evaluate(LEFT, 0, NOT_CHARGING))
        assertNull(policy.evaluate(LEFT, -1, NOT_CHARGING))
    }

    @Test
    fun disconnectedKeepsTheMemory() {
        val policy = LowBatteryPolicy()
        assertEquals(20, policy.evaluate(LEFT, 20, NOT_CHARGING))
        // A disconnected reading, even with a high stale level, changes nothing.
        assertNull(policy.evaluate(LEFT, 80, DISCONNECTED))
        assertNull(policy.evaluate(LEFT, 0, DISCONNECTED))
        assertNull(policy.evaluate(LEFT, 19, NOT_CHARGING))
        assertEquals(10, policy.evaluate(LEFT, 10, NOT_CHARGING))
    }

    @Test
    fun droppingStraightBelowTenFiresOnlyTen() {
        val policy = LowBatteryPolicy()
        assertEquals(listOf(null, 10, null, null), discharge(policy, CASE, 30, 8, 15, 7))
    }

    @Test
    fun componentsAreIndependent() {
        val policy = LowBatteryPolicy()
        assertEquals(20, policy.evaluate(LEFT, 20, NOT_CHARGING))
        assertEquals(20, policy.evaluate(RIGHT, 19, NOT_CHARGING))
        assertEquals(20, policy.evaluate(CASE, 18, NOT_CHARGING))
        assertNull(policy.evaluate(RIGHT, 20, CHARGING))
        assertNull(policy.evaluate(LEFT, 17, NOT_CHARGING))
        assertEquals(20, policy.evaluate(RIGHT, 20, NOT_CHARGING))
    }

    @Test
    fun unknownStatusDoesNotFire() {
        val policy = LowBatteryPolicy()
        assertNull(policy.evaluate(LEFT, 15, 0))
        assertEquals(20, policy.evaluate(LEFT, 15, NOT_CHARGING))
    }

    @Test
    fun resetClearsEveryComponent() {
        val policy = LowBatteryPolicy()
        assertEquals(20, policy.evaluate(LEFT, 20, NOT_CHARGING))
        assertEquals(10, policy.evaluate(CASE, 10, NOT_CHARGING))
        policy.reset()
        assertEquals(20, policy.evaluate(LEFT, 20, NOT_CHARGING))
        assertEquals(10, policy.evaluate(CASE, 10, NOT_CHARGING))
    }

    @Test
    fun customThresholdsAreSortedAndUseTheirOwnHysteresis() {
        val policy = LowBatteryPolicy(listOf(10, 30, 20))
        assertEquals(listOf(30, null, 20, 10), discharge(policy, LEFT, 30, 25, 20, 10))
        assertEquals(listOf(null, null), discharge(policy, LEFT, 34, 30))
        assertEquals(listOf(null, 30), discharge(policy, LEFT, 35, 30))
    }

    @Test
    fun noThresholdsNeverFires() {
        val policy = LowBatteryPolicy(emptyList())
        assertEquals(listOf(null, null), discharge(policy, LEFT, 20, 1))
    }
}
