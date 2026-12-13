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

/**
 * Battery levels reported by the charging case in its own BLE advert.
 * A level is null when the case reported it as unknown (0xFF).
 */
data class CaseStatus(
    val caseBattery: Int?,
    val leftBattery: Int?,
    val rightBattery: Int?,
    val caseCharging: Boolean,
    val seenAtMillis: Long
)

/**
 * The charging case's own advert: Apple manufacturer data (company 0x004C) holding a TLV of
 * kind 0x07 whose payload starts with subtype 0x06, followed by one AES-128 block encrypted
 * with the proximity encryption key.
 */
internal object CaseAdvertisement {
    private const val PROXIMITY_KIND = 0x07
    private const val CASE_SUBTYPE: Byte = 0x06
    private const val BLOCK_SIZE = 16
    private const val LENGTH_MASK = 0x1F
    private const val UNKNOWN_LEVEL = 0xFF
    private const val CASE_INDEX = 3
    private const val LEFT_INDEX = 4
    private const val RIGHT_INDEX = 5

    /** The 16 encrypted bytes of a case advert inside 0x004C manufacturer data, or null. */
    fun encryptedBlock(manufacturerData: ByteArray): ByteArray? {
        val data = manufacturerData
        var offset = 0
        while (offset + 2 <= data.size) {
            val kind = data[offset].toInt() and 0xFF
            val length = (data[offset + 1].toInt() and 0xFF) and LENGTH_MASK
            val start = offset + 2
            val end = start + length
            if (end > data.size) break
            if (kind == PROXIMITY_KIND && length >= BLOCK_SIZE + 1 && data[start] == CASE_SUBTYPE) {
                return data.copyOfRange(start + 1, start + 1 + BLOCK_SIZE)
            }
            offset = end
        }
        return null
    }

    /**
     * A valid block has 16 bytes, byte 1 == 0x20, byte 15 == 0 and battery levels of 0xFF or
     * at most 100. These checks help reject blocks decrypted with the wrong key.
     */
    fun parse(plaintext: ByteArray, nowMillis: Long): CaseStatus? {
        if (plaintext.size != BLOCK_SIZE) return null
        if (plaintext[1] != 0x20.toByte() || plaintext[15] != 0.toByte()) return null
        val valid = (CASE_INDEX..RIGHT_INDEX).all { index ->
            val raw = plaintext[index].toInt() and 0xFF
            raw == UNKNOWN_LEVEL || (raw and 0x7F) <= 100
        }
        if (!valid) return null

        val caseRaw = plaintext[CASE_INDEX].toInt() and 0xFF
        return CaseStatus(
            caseBattery = level(plaintext[CASE_INDEX]),
            leftBattery = level(plaintext[LEFT_INDEX]),
            rightBattery = level(plaintext[RIGHT_INDEX]),
            caseCharging = caseRaw != UNKNOWN_LEVEL && (caseRaw and 0x80) != 0,
            seenAtMillis = nowMillis
        )
    }

    private fun level(byte: Byte): Int? {
        val raw = byte.toInt() and 0xFF
        if (raw == UNKNOWN_LEVEL) return null
        val level = raw and 0x7F
        return if (level > 100) null else level
    }
}
