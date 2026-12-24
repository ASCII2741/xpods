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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairPrefsTest {
    // Made-up test addresses.
    private val a = "0A:1B:2C:3D:4E:5F"
    private val b = "6A:7B:8C:9D:AE:BF"
    private val c = "11:22:33:44:55:66"

    /** Live values of a pair whose info packet came from [address]. */
    private fun live(address: String, name: String, longPressByte: Int, offMode: Boolean) = mapOf(
        "airpods_info_mac" to address,
        "name" to name,
        "airpods_serial_number" to "SERIAL-$name",
        "IRK" to "irk-$name",
        "long_press_byte" to longPressByte,
        "off_listening_mode" to offMode,
        "left_long_press_action" to "CYCLE_NOISE_CONTROL_MODES"
    )

    /** Applies [edits] the way the service's editor does: null removes. */
    private fun apply(all: Map<String, Any?>, edits: Map<String, Any?>): Map<String, Any?> {
        val result = all.toMutableMap()
        for ((key, value) in edits) if (value == null) result.remove(key) else result[key] = value
        return result
    }

    @Test
    fun switchingToANewPairSavesTheOldOneAndClearsTheLiveKeys() {
        val all = live(a, "Pro 3", 7, true) + mapOf("mac_address" to a, "theme_mode" to "dark")
        val after = apply(all, PairPrefs.planSwitch(all, a, b))

        assertEquals("Pro 3", after[PairPrefs.slot(a, "name")])
        assertEquals(7, after[PairPrefs.slot(a, "long_press_byte")])
        assertEquals("irk-Pro 3", after[PairPrefs.slot(a, "IRK")])
        for (key in PairPrefs.KEYS) assertNull(key, after[key])
        assertEquals(b, after["mac_address"])
        assertEquals("dark", after["theme_mode"])
    }

    @Test
    fun switchingBackRestoresTypedValuesAndSavesTheOtherPair() {
        val start = live(a, "Pro 3", 7, true) + mapOf("mac_address" to a)
        val onB = apply(start, PairPrefs.planSwitch(start, a, b))
        // B's own session writes its values.
        val usedB = onB + live(b, "Pro 2", 3, false)
        val backOnA = apply(usedB, PairPrefs.planSwitch(usedB, b, a))

        for ((key, value) in live(a, "Pro 3", 7, true)) assertEquals(key, value, backOnA[key])
        assertEquals(7, backOnA["long_press_byte"])
        assertEquals(true, backOnA["off_listening_mode"])
        assertEquals("Pro 2", backOnA[PairPrefs.slot(b, "name")])
        assertEquals(false, backOnA[PairPrefs.slot(b, "off_listening_mode")])
        assertEquals(a, backOnA["mac_address"])
    }

    @Test
    fun theBatteryDrainAndTheOpenRoutineChangesMoveWithTheirPair() {
        val all = live(a, "Pro 3", 7, true) + mapOf(
            "mac_address" to a, "drain_min_per_pct" to 4.5f, "routine_pending" to "CALL;2;3;-1;-1"
        )
        val onB = apply(all, PairPrefs.planSwitch(all, a, b))
        assertEquals(4.5f, onB[PairPrefs.slot(a, "drain_min_per_pct")])
        assertNull(onB["drain_min_per_pct"])
        assertNull(onB["routine_pending"])
        val backOnA = apply(onB, PairPrefs.planSwitch(onB, b, a))
        assertEquals(4.5f, backOnA["drain_min_per_pct"])
        assertEquals("CALL;2;3;-1;-1", backOnA["routine_pending"])
    }

    @Test
    fun aKeyTheOldPairLacksRemovesItsStaleSlot() {
        val all = mapOf("airpods_info_mac" to a, "mac_address" to a, PairPrefs.slot(a, "camera_remote_gesture") to "SINGLE_PRESS")
        val edits = PairPrefs.planSwitch(all, a, b)
        assertTrue(edits.containsKey(PairPrefs.slot(a, "camera_remote_gesture")))
        assertNull(edits[PairPrefs.slot(a, "camera_remote_gesture")])
    }

    @Test
    fun theSamePairOnlySetsTheAddress() {
        val all = live(a, "Pro 3", 7, true) + mapOf("mac_address" to a)
        assertEquals(mapOf("mac_address" to a.lowercase()), PairPrefs.planSwitch(all, a, a.lowercase()))
        // No info packet yet: the saved address owns the live values.
        assertEquals(mapOf("mac_address" to a), PairPrefs.planSwitch(mapOf("name" to "x"), a, a))
    }

    @Test
    fun noSavedPairKeepsTheLiveValues() {
        val defaults = mapOf<String, Any?>("name" to "AirPods", "long_press_byte" to 7)
        assertEquals(mapOf("mac_address" to b), PairPrefs.planSwitch(defaults, null, b))
        assertEquals(mapOf("mac_address" to b), PairPrefs.planSwitch(defaults, " ", b))
        assertEquals(mapOf("mac_address" to b), PairPrefs.planSwitch(defaults + ("airpods_info_mac" to ""), "", b))
    }

    @Test
    fun liveValuesOfTheTargetPairAreKeptWhenTheSavedAddressMovedWithoutThem() {
        // An older build set mac_address to B while every live value still belongs to A.
        val all = live(a, "Pro 3", 7, true) + mapOf("mac_address" to b)
        assertEquals(mapOf("mac_address" to a), PairPrefs.planSwitch(all, b, a))
    }

    @Test
    fun liveValuesOfAThirdPairAreSavedUnderThatPair() {
        val all = live(c, "Max", 5, false) + mapOf("mac_address" to b, PairPrefs.slot(a, "name") to "Pro 3")
        val after = apply(all, PairPrefs.planSwitch(all, b, a))
        assertEquals("Max", after[PairPrefs.slot(c, "name")])
        assertEquals(5, after[PairPrefs.slot(c, "long_press_byte")])
        assertFalse(after.keys.any { it.startsWith("pair:${b.uppercase()}:") })
        assertEquals("Pro 3", after["name"])
        assertNull(after["airpods_serial_number"])
    }

    @Test
    fun theSavedPairConnectingSavesLiveValuesOfAnotherPairFirst() {
        // mac_address already names B, but the live values are A's: A's are saved, B starts clean.
        val all = live(a, "Pro 3", 7, true) + mapOf("mac_address" to b)
        val after = apply(all, PairPrefs.planSwitch(all, b, b))
        assertEquals("Pro 3", after[PairPrefs.slot(a, "name")])
        assertEquals(7, after[PairPrefs.slot(a, "long_press_byte")])
        for (key in PairPrefs.KEYS) assertNull(key, after[key])
        assertEquals(b, after["mac_address"])
    }

    @Test
    fun anUnpairedOwnerGetsNoSlotsAndLosesStaleOnes() {
        val all = live(a, "Pro 3", 7, true) + mapOf("mac_address" to a, PairPrefs.slot(a, "ENC_KEY") to "old")
        val after = apply(all, PairPrefs.planSwitch(all, a, b) { !it.equals(a, ignoreCase = true) })
        assertFalse(after.keys.any { it.startsWith("pair:") })
        for (key in PairPrefs.KEYS) assertNull(key, after[key])
        assertEquals(b, after["mac_address"])
    }

    @Test
    fun addressCaseDoesNotMakeASecondSlotSet() {
        val all = live(a.lowercase(), "Pro 3", 7, true) + mapOf("mac_address" to a.lowercase())
        val onB = apply(all, PairPrefs.planSwitch(all, a.lowercase(), b))
        val backOnA = apply(onB, PairPrefs.planSwitch(onB, b, a))
        assertEquals("Pro 3", backOnA["name"])
        assertTrue(onB.keys.filter { it.startsWith("pair:") }.all { it.startsWith("pair:${a.uppercase()}:") })
    }

    @Test
    fun slotsOfListsOnlyThatPairsSlots() {
        val keys = listOf(PairPrefs.slot(a, "IRK"), PairPrefs.slot(a, "name"), PairPrefs.slot(b, "IRK"), "IRK", "mac_address")
        assertEquals(listOf(PairPrefs.slot(a, "IRK"), PairPrefs.slot(a, "name")), PairPrefs.slotsOf(keys, a.lowercase()))
        assertTrue(PairPrefs.slotsOf(keys, c).isEmpty())
    }

    @Test
    fun globalKeysAreNeverTouched() {
        val all = live(a, "Pro 3", 7, true) + mapOf("mac_address" to a, "theme_mode" to "dark", "takeover_when_music" to true)
        val edits = PairPrefs.planSwitch(all, a, b)
        assertFalse(edits.containsKey("theme_mode"))
        assertFalse(edits.containsKey("takeover_when_music"))
        assertTrue(edits.keys.all { it == "mac_address" || it in PairPrefs.KEYS || it.startsWith("pair:") })
    }
}
