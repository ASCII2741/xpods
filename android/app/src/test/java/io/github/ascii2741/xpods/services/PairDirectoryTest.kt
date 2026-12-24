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

import io.github.ascii2741.xpods.find.LastSeen
import io.github.ascii2741.xpods.find.lastSeenKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairDirectoryTest {
    // Made-up test addresses.
    private val a = "0A:1B:2C:3D:4E:5F"
    private val b = "6A:7B:8C:9D:AE:BF"
    private val c = "11:22:33:44:55:66"
    private val d = "22:33:44:55:66:77"
    private val e = "33:44:55:66:77:88"

    private fun build(
        vararg bonded: String,
        prefs: Map<String, Any?> = emptyMap(),
        bluetoothName: String? = null,
        saved: String = a,
        connected: String? = null,
        linked: Set<String> = emptySet(),
        seenAt: Map<String, Long> = emptyMap()
    ) = PairDirectory.build(prefs, bonded.map { it to bluetoothName }, saved, connected, linked) { address ->
        seenAt[address]?.let { LastSeen(it, null, null, null, wasWearing = false, inCase = false) }
    }

    @Test
    fun theSavedPairIsActiveAndUsesTheLiveValues() {
        val prefs = mapOf("name" to "Pro 3", "airpods_model_number" to "A3064")
        val pair = build(a, prefs = prefs).single()
        assertTrue(pair.active)
        assertEquals("Pro 3", pair.name)
        assertEquals("A3064", pair.modelNumber)
    }

    @Test
    fun anotherPairUsesItsSavedValues() {
        val prefs = mapOf(
            "name" to "Pro 3",
            PairPrefs.slot(b, "name") to "Gym",
            PairPrefs.slot(b, "airpods_model_number") to "A2698"
        )
        val pair = build(a, b, prefs = prefs).single { it.id == b }
        assertFalse(pair.active)
        assertEquals("Gym", pair.name)
        assertEquals("A2698", pair.modelNumber)
    }

    @Test
    fun aMissingOrBlankNameFallsBackToTheBluetoothName() {
        assertEquals("Pro 2", build(b, bluetoothName = "Pro 2").single().name)
        // The rename screen saves while the user types, so the stored name can be empty.
        assertEquals("Pro 2", build(a, prefs = mapOf("name" to ""), bluetoothName = "Pro 2").single().name)
        assertEquals("AirPods", build(a).single().name)
    }

    @Test
    fun connectedComesFirstThenLinkedThenTheLatestSeen() {
        val pairs = build(
            a, b, c, d, e,
            connected = e,
            linked = setOf(d, e),
            seenAt = mapOf(b to 100L, c to 200L)
        )
        assertEquals(listOf(e, d, c, b, a), pairs.map { it.id })
    }

    @Test
    fun savedValuesOfAPairThatIsNotBondedAreIgnored() {
        val pairs = build(a, prefs = mapOf(PairPrefs.slot(b, "name") to "Gym"))
        assertEquals(listOf(a), pairs.map { it.id })
    }

    @Test
    fun addressesCompareWithoutCase() {
        val pair = build(a, saved = a.lowercase(), connected = a.lowercase(), linked = setOf(a.lowercase())).single()
        assertTrue(pair.active)
        assertTrue(pair.connected)
        assertTrue(pair.linked)
    }

    @Test
    fun onlyTheConnectedAddressIsConnected() {
        val pairs = build(a, b, connected = b, linked = setOf(a, b))
        assertEquals(listOf(b), pairs.filter { it.connected }.map { it.id })
    }

    @Test
    fun aPairsLastSeenKeyEndsInItsUpperCaseAddress() {
        assertEquals("last_seen_at:AA:BB", lastSeenKey("last_seen_at", "aa:bb"))
    }
}
