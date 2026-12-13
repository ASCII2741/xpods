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

package io.github.ascii2741.xpods.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketLogTest {
    private val header = byteArrayOf(0x04, 0x00, 0x04, 0x00)

    /** A battery-style packet (opcode 0x04) that the redactor prints in full. */
    private fun battery(marker: Int) = header + byteArrayOf(0x04, 0x00, 0x01, marker.toByte())

    private fun log(capacity: Int = 1000) = PacketLog(capacity = capacity, clock = { 0L })

    @Test
    fun keepsTheNewestEntriesInArrivalOrder() {
        val log = log(capacity = 3)
        for (i in 1..5) log.add("AirPods", battery(i))

        val entries = log.entries.value.toList()
        assertEquals(3, entries.size)
        assertTrue(entries[0], entries[0].startsWith("#3 "))
        assertTrue(entries[1], entries[1].startsWith("#4 "))
        assertTrue(entries[2], entries[2].startsWith("#5 "))
        entries.forEach { assertTrue(it, it.contains(" AirPods: ")) }
    }

    @Test
    fun recordsBothDirections() {
        val log = log()
        log.add("Phone", battery(1))
        log.add("AirPods", battery(2))

        val entries = log.entries.value.toList()
        assertTrue(entries[0], entries[0].contains(" Phone: "))
        assertTrue(entries[1], entries[1].contains(" AirPods: "))
    }

    @Test
    fun identicalPacketsStayDistinct() {
        val log = log()
        log.add("AirPods", battery(7))
        log.add("AirPods", battery(7))

        val entries = log.entries.value.toList()
        assertEquals(2, entries.size)
        assertNotEquals(entries[0], entries[1])
    }

    @Test
    fun proximityKeysAreRedacted() {
        // Planted key bytes: every one has an F nibble, so no fixed text or timestamp can match.
        val planted = ByteArray(16) { (0xF0 + it).toByte() }
        val packet = header + byteArrayOf(0x31, 0x00, 0x02, 0x01, 0x00, 0x10, 0x00) + planted
        val log = log()
        log.add("AirPods", packet)

        val entry = log.entries.value.single()
        assertTrue(entry, entry.contains("<redacted"))
        for (i in 0 until planted.size - 1) {
            val a = "%02X".format(planted[i])
            val b = "%02X".format(planted[i + 1])
            for (form in listOf("$a $b", "$a$b")) {
                assertFalse("$form leaked: $entry", entry.contains(form, ignoreCase = true))
            }
        }
    }

    @Test
    fun clearEmptiesTheFlow() {
        val log = log()
        log.add("Phone", battery(1))
        log.add("AirPods", battery(2))
        log.clear()

        assertTrue(log.entries.value.isEmpty())
    }
}
