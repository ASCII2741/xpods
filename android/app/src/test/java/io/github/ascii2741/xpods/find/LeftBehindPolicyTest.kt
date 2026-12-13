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

package io.github.ascii2741.xpods.find

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LeftBehindPolicyTest {
    @Test
    fun disabledNeverAlerts() {
        assertFalse(LeftBehindPolicy.shouldAlert(enabled = false, wasWearing = true, inCase = false, reconnected = false))
        assertFalse(LeftBehindPolicy.shouldAlert(enabled = false, wasWearing = false, inCase = false, reconnected = false))
    }

    @Test
    fun inCaseDoesNotAlert() {
        assertFalse(LeftBehindPolicy.shouldAlert(enabled = true, wasWearing = false, inCase = true, reconnected = false))
    }

    @Test
    fun reconnectedDoesNotAlert() {
        assertFalse(LeftBehindPolicy.shouldAlert(enabled = true, wasWearing = true, inCase = false, reconnected = true))
        assertFalse(LeftBehindPolicy.shouldAlert(enabled = true, wasWearing = false, inCase = false, reconnected = true))
    }

    @Test
    fun wearingAndNotReconnectedAlerts() {
        assertTrue(LeftBehindPolicy.shouldAlert(enabled = true, wasWearing = true, inCase = false, reconnected = false))
    }

    @Test
    fun outOfCaseNotWearingAlerts() {
        assertTrue(LeftBehindPolicy.shouldAlert(enabled = true, wasWearing = false, inCase = false, reconnected = false))
    }
}

class NearbySignalTest {
    private val now = 1_000_000L

    @Test
    fun unknownRssiIsNotDetected() {
        assertEquals(0, NearbySignal.bars(rssi = 0, seenAtMillis = now, nowMillis = now))
    }

    @Test
    fun staleAdvertIsNotDetected() {
        assertEquals(0, NearbySignal.bars(-40, now - NearbySignal.STALE_MS - 1, now))
        assertEquals(5, NearbySignal.bars(-40, now - NearbySignal.STALE_MS, now))
    }

    @Test
    fun stepsFollowTheThresholds() {
        assertEquals(5, NearbySignal.bars(-40, now, now))
        assertEquals(5, NearbySignal.bars(-50, now, now))
        assertEquals(4, NearbySignal.bars(-51, now, now))
        assertEquals(4, NearbySignal.bars(-60, now, now))
        assertEquals(3, NearbySignal.bars(-61, now, now))
        assertEquals(3, NearbySignal.bars(-70, now, now))
        assertEquals(2, NearbySignal.bars(-71, now, now))
        assertEquals(2, NearbySignal.bars(-80, now, now))
        assertEquals(1, NearbySignal.bars(-81, now, now))
        assertEquals(1, NearbySignal.bars(-110, now, now))
    }
}

class TonePatternTest {
    private val rampFrames = TonePattern.RAMP_MS * TonePattern.SAMPLE_RATE / 1000
    private val periodFrames = ((TonePattern.BEEP_MS + TonePattern.GAP_MS) * TonePattern.SAMPLE_RATE / 1000).toLong()
    private val beepFrames = (TonePattern.BEEP_MS * TonePattern.SAMPLE_RATE / 1000).toLong()

    @Test
    fun gainRampsFromFivePercentToFullOverTenSeconds() {
        assertEquals(TonePattern.START_GAIN, TonePattern.gain(0), 1e-6f)
        assertEquals((TonePattern.START_GAIN + 1f) / 2, TonePattern.gain(rampFrames / 2), 1e-3f)
        assertEquals(1f, TonePattern.gain(rampFrames), 1e-6f)
        assertEquals(1f, TonePattern.gain(rampFrames * 3), 1e-6f)
    }

    @Test
    fun beepsAlternateBetweenOneAndTwoKilohertzWithGaps() {
        assertEquals(TonePattern.LOW_HZ, TonePattern.frequency(0))
        assertEquals(TonePattern.LOW_HZ, TonePattern.frequency(beepFrames - 1))
        assertNull(TonePattern.frequency(beepFrames))
        assertNull(TonePattern.frequency(periodFrames - 1))
        assertEquals(TonePattern.HIGH_HZ, TonePattern.frequency(periodFrames))
        assertEquals(TonePattern.LOW_HZ, TonePattern.frequency(periodFrames * 2))
        assertEquals(0, TonePattern.sample(beepFrames + 10).toInt())
    }

    @Test
    fun loudnessFollowsTheRamp() {
        val firstBeep = (0 until beepFrames).maxOf { abs(TonePattern.sample(it).toInt()) }
        // First beep: gain is at most about 7 % of full scale.
        assertTrue(firstBeep > 0)
        assertTrue(firstBeep < Short.MAX_VALUE * 0.08)
        // A beep after the ramp reaches close to full scale.
        val start = (rampFrames / periodFrames + 1) * periodFrames
        val later = (start until start + beepFrames).maxOf { abs(TonePattern.sample(it).toInt()) }
        assertTrue(later > Short.MAX_VALUE * 0.95)
    }

    @Test
    fun sidesSilenceTheOtherChannel() {
        val frames = 512
        val start = 1_000L // inside the first beep, past the fade-in

        val left = ShortArray(frames * TonePattern.CHANNELS)
        TonePattern.fill(left, start, FindMyTone.Side.LEFT)
        assertTrue((0 until frames).any { left[it * 2] != 0.toShort() })
        assertTrue((0 until frames).all { left[it * 2 + 1] == 0.toShort() })

        val right = ShortArray(frames * TonePattern.CHANNELS)
        TonePattern.fill(right, start, FindMyTone.Side.RIGHT)
        assertTrue((0 until frames).all { right[it * 2] == 0.toShort() })
        assertTrue((0 until frames).any { right[it * 2 + 1] != 0.toShort() })

        val both = ShortArray(frames * TonePattern.CHANNELS)
        TonePattern.fill(both, start, FindMyTone.Side.BOTH)
        assertTrue((0 until frames).all { both[it * 2] == both[it * 2 + 1] })
        assertTrue((0 until frames).all { both[it * 2] == left[it * 2] && both[it * 2 + 1] == right[it * 2 + 1] })
    }
}
