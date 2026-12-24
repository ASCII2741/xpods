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

package io.github.ascii2741.xpods.services

import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.StemPressType
import io.github.ascii2741.xpods.data.StemAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StemPolicyTest {
    @Test
    fun aMissingOrUnknownNameGivesTheDefaultOfThePress() {
        assertEquals(StemAction.NEXT_TRACK, StemPolicy.parse(null, StemPressType.DOUBLE_PRESS))
        assertEquals(StemAction.CYCLE_NOISE_CONTROL_MODES, StemPolicy.parse("NOPE", StemPressType.LONG_PRESS))
        assertEquals(StemAction.PREVIOUS_TRACK, StemPolicy.parse("VOLUME_UP", StemPressType.TRIPLE_PRESS))
    }

    @Test
    fun storedNamesAreRead() {
        assertEquals(StemAction.NONE, StemPolicy.parse("NONE", StemPressType.TRIPLE_PRESS))
        assertEquals(StemAction.SAY_BATTERY, StemPolicy.parse("SAY_BATTERY", StemPressType.LONG_PRESS))
        // Version 1.0.5 wrote these to the settings.
        val names = listOf("PLAY_PAUSE", "PREVIOUS_TRACK", "NEXT_TRACK", "DIGITAL_ASSISTANT", "CYCLE_NOISE_CONTROL_MODES")
        for (name in names) assertEquals(name, StemAction.fromString(name)?.name)
    }

    @Test
    fun everyPrefKeyBelongsToOnePair() {
        assertEquals("left_triple_press_action", StemPolicy.prefKey(true, StemPressType.TRIPLE_PRESS))
        val keys = listOf(true, false).flatMap { left -> StemPressType.entries.map { StemPolicy.prefKey(left, it) } }
        assertEquals(8, keys.distinct().size)
        for (key in keys) assertTrue(key, key in PairPrefs.KEYS)
    }

    @Test
    fun rawEventsAreNeededOnceEitherAirPodOrTheCameraUsesThePress() {
        val next = StemAction.NEXT_TRACK
        val press = StemPressType.DOUBLE_PRESS
        assertFalse(StemPolicy.customised(next, next, press, null, inCall = false))
        assertTrue(StemPolicy.customised(next, StemAction.NONE, press, null, inCall = false))
        assertTrue(StemPolicy.customised(StemAction.NONE, next, press, null, inCall = false))
        assertTrue(StemPolicy.customised(next, next, press, press, inCall = false))
        assertFalse(StemPolicy.customised(next, next, press, StemPressType.LONG_PRESS, inCall = false))
        // The AirPods answer and hang up themselves; the camera remote still gets its press.
        assertFalse(StemPolicy.customised(next, StemAction.NONE, press, null, inCall = true))
        assertTrue(StemPolicy.customised(next, next, press, press, inCall = true))
    }

    @Test
    fun aSinglePressCannotBeChanged() {
        assertEquals(listOf(StemAction.PLAY_PAUSE), StemPolicy.choices(StemPressType.SINGLE_PRESS, true))
    }

    @Test
    fun theOtherPressesOfferEveryActionTheAirPodsSupport() {
        for (type in StemPolicy.REMAPPABLE) {
            assertEquals(StemAction.entries.toSet(), StemPolicy.choices(type, true).toSet())
        }
        val withoutConversationAwareness = StemPolicy.choices(StemPressType.LONG_PRESS, false)
        assertFalse(StemAction.TOGGLE_CONVERSATION_AWARENESS in withoutConversationAwareness)
        assertTrue(StemAction.SAY_BATTERY in withoutConversationAwareness)
    }
}
