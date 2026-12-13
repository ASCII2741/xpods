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

import io.github.ascii2741.xpods.health.HeartRateAlertPolicy.Alert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeartRateAlertPolicyTest {

    private val policy = HeartRateAlertPolicy(sustainMs = 60_000, cooldownMs = 600_000)

    /** Feeds one reading per second from [fromMs] to [toMs] inclusive and returns the alerts with their times. */
    private fun feed(
        bpm: Int,
        fromMs: Long,
        toMs: Long,
        high: Int? = HIGH,
        low: Int? = LOW
    ): List<Pair<Long, Alert>> {
        val alerts = mutableListOf<Pair<Long, Alert>>()
        var now = fromMs
        while (now <= toMs) {
            policy.evaluate(bpm, now, high, low)?.let { alerts += now to it }
            now += 1_000
        }
        return alerts
    }

    @Test
    fun noAlertBeforeSustain() {
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(150, 0, 59_000))
    }

    @Test
    fun oneAlertAfterSustain() {
        assertEquals(listOf(60_000L to Alert.HIGH), feed(150, 0, 60_000))
    }

    @Test
    fun lowReadingsGiveLowAlert() {
        assertEquals(listOf(60_000L to Alert.LOW), feed(40, 0, 90_000))
    }

    @Test
    fun noSecondAlertInsideCooldown() {
        // Stays high for the whole cooldown: the next alert comes exactly when it ends.
        assertEquals(
            listOf(60_000L to Alert.HIGH, 660_000L to Alert.HIGH),
            feed(150, 0, 700_000)
        )
    }

    @Test
    fun noSecondAlertAfterReturningInsideCooldown() {
        assertEquals(listOf(60_000L to Alert.HIGH), feed(150, 0, 60_000))
        feed(80, 61_000, 120_000)
        // High again for well over a minute, still inside the 10-minute cooldown.
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(150, 121_000, 400_000))
    }

    @Test
    fun droppingBackInRangeResetsTimer() {
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(150, 0, 50_000))
        assertNull(policy.evaluate(80, 51_000, HIGH, LOW))
        // The minute counts again from 52 s.
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(150, 52_000, 111_000))
        assertEquals(Alert.HIGH, policy.evaluate(150, 112_000, HIGH, LOW))
    }

    @Test
    fun readingExactlyAtThresholdIsInRange() {
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(HIGH, 0, 120_000))
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(LOW, 121_000, 240_000))
    }

    @Test
    fun nullThresholdsNeverAlert() {
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(220, 0, 1_200_000, high = null, low = null))
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(30, 1_201_000, 2_400_000, high = null, low = null))
    }

    @Test
    fun gapInReadingsRestartsTimer() {
        assertNull(policy.evaluate(150, 0, HIGH, LOW))
        // 40 s without a reading: the time in between does not count.
        assertNull(policy.evaluate(150, 40_000, HIGH, LOW))
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(150, 41_000, 99_000))
        assertEquals(Alert.HIGH, policy.evaluate(150, 100_000, HIGH, LOW))
    }

    @Test
    fun changedThresholdRestartsTimer() {
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(150, 0, 50_000, high = 140))
        assertEquals(emptyList<Pair<Long, Alert>>(), feed(150, 51_000, 110_000, high = 130))
        assertEquals(Alert.HIGH, policy.evaluate(150, 111_000, 130, LOW))
    }

    @Test
    fun resetClearsCooldown() {
        assertEquals(listOf(60_000L to Alert.HIGH), feed(150, 0, 60_000))
        policy.reset()
        assertEquals(listOf(121_000L to Alert.HIGH), feed(150, 61_000, 130_000))
    }

    private companion object {
        const val HIGH = 140
        const val LOW = 50
    }
}
