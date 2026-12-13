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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvertisedCapabilitiesTest {
    @Test
    fun parsesTheAirPodsPro3List() {
        val capabilities = AdvertisedCapabilities.parse(PRO_3)

        assertNotNull(capabilities)
        capabilities!!
        assertEquals(41, capabilities.values.size)
        assertTrue(capabilities.complete)
        assertTrue(capabilities.has(AdvertisedCapabilities.HEART_RATE_MONITOR))
        assertTrue(capabilities.has(AdvertisedCapabilities.CAMERA_CONTROL))
        assertTrue(capabilities.has(AdvertisedCapabilities.PREFERENCE_EQ))
        assertTrue(capabilities.has(AdvertisedCapabilities.HEARING_TEST))
        assertEquals(false, capabilities.supports(AdvertisedCapabilities.EXTENDED_CLICK_HOLD))
        assertEquals(true, capabilities.supports(AdvertisedCapabilities.SLEEP_DETECTION))
        // Four-byte little-endian values.
        assertEquals(4L, capabilities.values[0x06])
        assertEquals(1L, capabilities.values[0x04])
        assertEquals(2L, capabilities.values[0x03])
        assertEquals(1L, capabilities.values[0x30])
        // One-byte values.
        assertEquals(14L, capabilities.values[0x01])
        assertEquals(3L, capabilities.values[0x18])
        assertEquals(2L, capabilities.values[0xD0])
    }

    @Test
    fun stopsAtAnUnknownIdAndKeepsWhatWasRead() {
        val packet = PRO_3.copyOf()
        assertEquals(0x0A.toByte(), packet[30])
        packet[30] = 0x05 // no value size is known for 0x05

        val capabilities = AdvertisedCapabilities.parse(packet)!!

        assertFalse(capabilities.complete)
        assertEquals(listOf(0x01, 0x02, 0x04, 0x10, 0x40, 0x03, 0x06), capabilities.values.keys.toList())
        assertEquals(4L, capabilities.values[0x06])
        assertEquals(true, capabilities.supports(0x06))
        // Later ids are unknown, not unsupported.
        assertNull(capabilities.supports(AdvertisedCapabilities.HEART_RATE_MONITOR))
        assertNull(capabilities.supports(AdvertisedCapabilities.EXTENDED_CLICK_HOLD))
    }

    @Test
    fun aTruncatedListIsIncomplete() {
        val capabilities = AdvertisedCapabilities.parse(PRO_3.copyOf(PRO_3.size - 1))!!

        assertFalse(capabilities.complete)
        assertEquals(40, capabilities.values.size)
        assertNull(capabilities.supports(AdvertisedCapabilities.EXTENDED_CLICK_HOLD))
    }

    @Test
    fun aCountShorterThanTheDataIsIncomplete() {
        val packet = PRO_3.copyOf()
        packet[6] = 40

        val capabilities = AdvertisedCapabilities.parse(packet)!!

        assertEquals(40, capabilities.values.size)
        assertFalse(capabilities.complete)
    }

    @Test
    fun rejectsOtherOpcodes() {
        assertNull(AdvertisedCapabilities.parse("040004000400".hexToByteArray()))
        assertNull(AdvertisedCapabilities.parse("04000400040003".hexToByteArray()))
        assertNull(AdvertisedCapabilities.parse(ByteArray(0)))
    }

    @Test
    fun anEmptyCompleteListSupportsNothing() {
        val capabilities = AdvertisedCapabilities.parse("04000400020000".hexToByteArray())!!

        assertTrue(capabilities.complete)
        assertEquals(false, capabilities.supports(AdvertisedCapabilities.CASE_SOUND))
    }

    @Test
    fun namesEveryIdOfTheProList() {
        val capabilities = AdvertisedCapabilities.parse(PRO_3)!!
        for (id in capabilities.values.keys) {
            assertNotNull("0x%02X".format(id), AdvertisedCapabilities.NAMES[id])
        }
        assertEquals("HEART_RATE_MONITOR", AdvertisedCapabilities.NAMES[0x26])
    }

    private companion object {
        /** Opcode 0x02 as sent by AirPods Pro 3 (A3064, firmware 9). */
        val PRO_3 = (
            "04 00 04 00 02 00 29 01 0E 02 02 04 01 00 00 00 10 02 40 01 03 02 00 00 00 " +
                "06 04 00 00 00 0A 01 0F 01 09 01 0B 01 07 01 00 00 00 30 01 00 00 00 50 02 " +
                "A0 02 90 01 B0 01 18 03 C0 02 D0 02 60 01 11 01 F0 01 E0 02 12 01 13 01 " +
                "14 01 15 01 17 01 23 01 24 01 25 01 21 01 22 01 19 01 28 01 26 01 29 01 " +
                "31 01 36 01 37 01"
            ).replace(" ", "").hexToByteArray()
    }
}
