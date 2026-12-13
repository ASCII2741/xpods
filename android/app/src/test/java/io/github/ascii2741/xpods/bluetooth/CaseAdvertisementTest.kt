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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseAdvertisementTest {
    private val block = hex("101112131415161718191A1B1C1D1E1F")

    @Test
    fun encryptedBlockReturnsTheSixteenBytesAfterTheSubtype() {
        val data = hex("07 11 06") + block

        assertArrayEquals(block, CaseAdvertisement.encryptedBlock(data))
    }

    @Test
    fun encryptedBlockSkipsALeadingUnrelatedTlv() {
        val data = hex("10 05 01 02 03 04 05") + hex("07 11 06") + block

        assertArrayEquals(block, CaseAdvertisement.encryptedBlock(data))
    }

    @Test
    fun encryptedBlockMasksTheLengthToFiveBits() {
        val data = hex("07 31 06") + block

        assertArrayEquals(block, CaseAdvertisement.encryptedBlock(data))
    }

    @Test
    fun encryptedBlockIgnoresExtraBytesAfterTheBlock() {
        val data = hex("07 13 06") + block + hex("AA BB")

        assertArrayEquals(block, CaseAdvertisement.encryptedBlock(data))
    }

    @Test
    fun budsAdvertHasNoCaseBlock() {
        val buds = hex("07 19 01 27 20") + ByteArray(22)

        assertNull(CaseAdvertisement.encryptedBlock(buds))
    }

    @Test
    fun truncatedAdvertHasNoCaseBlock() {
        assertNull(CaseAdvertisement.encryptedBlock(hex("07 11 06") + block.copyOf(10)))
        assertNull(CaseAdvertisement.encryptedBlock(hex("07")))
        assertNull(CaseAdvertisement.encryptedBlock(ByteArray(0)))
    }

    @Test
    fun shortProximityPayloadHasNoCaseBlock() {
        // Length 16 leaves only 15 bytes after the subtype.
        assertNull(CaseAdvertisement.encryptedBlock(hex("07 10 06") + block.copyOf(15)))
    }

    @Test
    fun parseDecodesLevelsAndChargingFlag() {
        val parsed = CaseAdvertisement.parse(plaintext(case = 0x55, left = 0xBC, right = 0x46), 1234L)

        assertNotNull(parsed)
        val status = parsed!!
        assertEquals(85, status.caseBattery)
        assertEquals(60, status.leftBattery)
        assertEquals(70, status.rightBattery)
        assertFalse(status.caseCharging)
        assertEquals(1234L, status.seenAtMillis)
    }

    @Test
    fun parseReportsTheCaseChargingFlag() {
        val status = CaseAdvertisement.parse(plaintext(case = 0xB2, left = 0x46, right = 0x46), 0L)!!

        assertEquals(50, status.caseBattery)
        assertTrue(status.caseCharging)
    }

    @Test
    fun parseAcceptsAFullChargingCase() {
        val status = CaseAdvertisement.parse(plaintext(case = 0xE4, left = 0x64, right = 0x64), 0L)!!

        assertEquals(100, status.caseBattery)
        assertTrue(status.caseCharging)
        assertEquals(100, status.leftBattery)
        assertEquals(100, status.rightBattery)
    }

    @Test
    fun parseRejectsWrongMarkerByte() {
        val pt = plaintext(case = 0x55, left = 0x46, right = 0x46)
        pt[1] = 0x21

        assertNull(CaseAdvertisement.parse(pt, 0L))
    }

    @Test
    fun parseRejectsNonZeroLastByte() {
        val pt = plaintext(case = 0x55, left = 0x46, right = 0x46)
        pt[15] = 0x01

        assertNull(CaseAdvertisement.parse(pt, 0L))
    }

    @Test
    fun parseRejectsWrongSize() {
        val pt = plaintext(case = 0x55, left = 0x46, right = 0x46)

        assertNull(CaseAdvertisement.parse(pt.copyOf(15), 0L))
        assertNull(CaseAdvertisement.parse(pt.copyOf(17), 0L))
    }

    @Test
    fun unknownLevelIsNull() {
        val status = CaseAdvertisement.parse(plaintext(case = 0xFF, left = 0xFF, right = 0x46), 0L)!!

        assertNull(status.caseBattery)
        assertFalse(status.caseCharging)
        assertNull(status.leftBattery)
        assertEquals(70, status.rightBattery)
    }

    @Test
    fun parseRejectsLevelAboveHundred() {
        // One impossible level rejects the whole block, which helps detect a wrong key.
        assertNull(CaseAdvertisement.parse(plaintext(case = 0x65, left = 0x46, right = 0x46), 0L))
        assertNull(CaseAdvertisement.parse(plaintext(case = 0x46, left = 0xE5, right = 0x46), 0L))
    }

    private fun plaintext(case: Int, left: Int, right: Int): ByteArray =
        ByteArray(16).also {
            it[1] = 0x20
            it[3] = case.toByte()
            it[4] = left.toByte()
            it[5] = right.toByte()
        }

    private fun hex(value: String): ByteArray =
        value.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
