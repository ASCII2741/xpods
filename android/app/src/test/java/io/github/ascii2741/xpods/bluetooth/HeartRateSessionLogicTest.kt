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

package io.github.ascii2741.xpods.bluetooth

import io.github.ascii2741.xpods.bluetooth.HeartRateProtocol.Event
import io.github.ascii2741.xpods.bluetooth.HeartRateState.Unavailable.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Timing rules with explicit times and the default Timing; no clock and no coroutines. */
class HeartRateSessionLogicTest {
    private val timing = HeartRateStream.Timing()

    @Test
    fun resendsTheStartEveryTenSecondsAndGivesUpAtSixtyWithoutAResponse() {
        val logic = HeartRateSessionLogic(timing, startedAt = 0)
        assertEquals(10_000L, logic.initialTimeoutMs)
        for (now in 10_000L..50_000L step 10_000L) {
            val step = logic.onTimeout(now)
            assertNull(step.emit)
            assertTrue(step.resendStart)
            assertFalse(step.finished)
            assertEquals(10_000L, step.nextTimeoutMs)
        }
        val last = logic.onTimeout(60_000)
        assertEquals(HeartRateState.Unavailable(Reason.NO_RESPONSE), last.emit)
        assertTrue(last.finished)
        assertFalse(last.resendStart)
    }

    @Test
    fun givesUpOnTimeWhenTimeoutsFireLate() {
        val logic = HeartRateSessionLogic(timing, startedAt = 1_000)
        assertTrue(logic.onTimeout(11_040).resendStart)
        assertTrue(logic.onTimeout(21_080).resendStart)
        assertTrue(logic.onTimeout(31_120).resendStart)
        assertTrue(logic.onTimeout(41_160).resendStart)
        val beforeLimit = logic.onTimeout(55_000)
        assertTrue(beforeLimit.resendStart)
        assertEquals(6_000L, beforeLimit.nextTimeoutMs)
        val atLimit = logic.onTimeout(61_000)
        assertTrue(atLimit.finished)
        assertEquals(HeartRateState.Unavailable(Reason.NO_RESPONSE), atLimit.emit)
    }

    @Test
    fun anAckAtTwelveSecondsKeepsTheSessionAliveAndRevivesTheStartAboutEveryThirtySeconds() {
        val logic = HeartRateSessionLogic(timing, startedAt = 0)
        assertTrue(logic.onTimeout(10_000).resendStart)
        val ack = logic.onEvent(Event.Ack(0x14), 12_000)
        assertEquals(HeartRateState.Acquiring, ack.emit)
        assertFalse(ack.finished)
        assertFalse(ack.resendStart)
        assertEquals(5_000L, ack.nextTimeoutMs)

        val starts = mutableListOf(0L, 10_000L)
        var now = 12_000L
        var next = ack.nextTimeoutMs
        while (now < 12_000L + 600_000L) {
            now += next
            val step = logic.onTimeout(now)
            assertFalse("gave up at $now", step.finished)
            assertNull("Acquiring is shown once", step.emit)
            if (step.resendStart) starts += now
            next = step.nextTimeoutMs
        }
        assertTrue(starts.size >= 20)
        starts.drop(1).zipWithNext { previous, start -> start - previous }.forEach {
            assertTrue("resend interval $it", it in 30_000L..35_000L)
        }
    }

    @Test
    fun aSampleEmitsAReading() {
        val logic = HeartRateSessionLogic(timing, startedAt = 0)
        val first = logic.onEvent(Event.Sample(72), 1_500)
        assertEquals(HeartRateState.Reading(72, 1_500), first.emit)
        assertFalse(first.resendStart)
        assertFalse(first.finished)
        assertEquals(5_000L, first.nextTimeoutMs)
        assertEquals(HeartRateState.Reading(74, 2_500), logic.onEvent(Event.Sample(74), 2_500).emit)
    }

    @Test
    fun afterSamplesAFiveSecondGapEmitsAcquiringAndThirtySecondsOfSilenceResendsTheStart() {
        val logic = HeartRateSessionLogic(timing, startedAt = 0)
        logic.onEvent(Event.Ack(0x14), 500)
        logic.onEvent(Event.Sample(72), 1_500)
        val last = logic.onEvent(Event.Sample(74), 2_500)

        val gap = logic.onTimeout(2_500 + last.nextTimeoutMs)
        assertEquals(HeartRateState.Acquiring, gap.emit)
        assertFalse(gap.resendStart)
        assertFalse(gap.finished)
        assertEquals(5_000L, gap.nextTimeoutMs)

        for (now in 12_500L..27_500L step 5_000L) {
            val quiet = logic.onTimeout(now)
            assertNull(quiet.emit)
            assertFalse(quiet.resendStart)
        }
        val revive = logic.onTimeout(32_500)
        assertTrue(revive.resendStart)
        assertFalse(revive.finished)
        assertFalse(logic.onTimeout(37_500).resendStart)
    }

    @Test
    fun aRejectedReportBetweenSamplesKeepsTheReadingUntilItIsStale() {
        val logic = HeartRateSessionLogic(timing, startedAt = 0)
        logic.onEvent(Event.Sample(72), 1_000)
        val rejected = logic.onEvent(Event.Rejected(0x100080, lowConfidence = false), 2_000)
        assertNull(rejected.emit)
        assertEquals(4_000L, rejected.nextTimeoutMs)
        assertNull(logic.onEvent(Event.Rejected(0x100080, lowConfidence = false), 3_000).emit)

        val stale = logic.onTimeout(6_000)
        assertEquals(HeartRateState.Acquiring, stale.emit)
        val more = logic.onEvent(Event.Rejected(0x100080, lowConfidence = false), 7_000)
        assertNull(more.emit)
        assertEquals(5_000L, more.nextTimeoutMs)
        assertEquals(HeartRateState.Reading(70, 8_000), logic.onEvent(Event.Sample(70), 8_000).emit)
    }

    @Test
    fun aRejectedReportCountsAsAResponse() {
        val logic = HeartRateSessionLogic(timing, startedAt = 0)
        val warmup = logic.onEvent(Event.Rejected(0x100000, lowConfidence = true), 3_000)
        assertEquals(HeartRateState.Acquiring, warmup.emit)
        assertEquals(5_000L, warmup.nextTimeoutMs)
        val late = logic.onTimeout(120_000)
        assertFalse(late.finished)
        assertTrue(late.resendStart)
        assertNull(late.emit)
    }

    @Test
    fun repeatedAcknowledgementsEmitAcquiringOnce() {
        val logic = HeartRateSessionLogic(timing, startedAt = 0)
        assertEquals(HeartRateState.Acquiring, logic.onEvent(Event.Ack(0x14), 100).emit)
        assertNull(logic.onEvent(Event.Ack(0x14), 200).emit)
        assertNull(logic.onEvent(Event.Ack(0x54), 300).emit)
    }
}
