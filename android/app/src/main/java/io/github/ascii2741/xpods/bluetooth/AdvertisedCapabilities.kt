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
 * Feature list the AirPods send with AACP opcode 0x02: `[count] ([id u8][value])*`.
 * Values are one byte, except ids 0x03, 0x04, 0x06, 0x07 and 0x30 (four bytes, little endian).
 *
 * [complete] is false when parsing stopped at an id with an unknown value size, so a
 * missing id only means "unsupported" when the list was read to the end.
 */
class AdvertisedCapabilities(val values: Map<Int, Long>, val complete: Boolean) {
    fun has(id: Int): Boolean = values.containsKey(id)

    /** true when listed; false only when the list is complete and lacks the id; null when unknown. */
    fun supports(id: Int): Boolean? = when {
        has(id) -> true
        complete -> false
        else -> null
    }

    override fun toString(): String =
        "AdvertisedCapabilities(${values.size} entries, complete=$complete, ids=" +
            values.keys.joinToString(",") { NAMES[it] ?: "0x%02X".format(it) } + ")"

    companion object {
        const val CASE_SOUND = 0x12
        const val EAR_TIP_FIT_TEST = 0x17
        const val SLEEP_DETECTION = 0x21
        const val HEARING_AID = 0x22
        const val CAMERA_CONTROL = 0x23
        const val FAR_FIELD_UPLINK = 0x25
        const val HEART_RATE_MONITOR = 0x26
        const val HEARING_PROTECTION_PPE = 0x28
        const val DYNAMIC_END_OF_CHARGE = 0x29
        const val PREFERENCE_EQ = 0x37
        const val EXTENDED_CLICK_HOLD = 0x38
        const val HEARING_TEST = 0xD0

        private const val OPCODE: Byte = 0x02
        private val FOUR_BYTE_VALUES = setOf(0x03, 0x04, 0x06, 0x07, 0x30)

        /** Capability names keyed by unsigned ID. */
        val NAMES: Map<Int, String> = mapOf(
            0x01 to "UNKNOWN_01",
            0x02 to "UNKNOWN_02",
            0x03 to "UNKNOWN_03",
            0x04 to "SELECTIVE_SPEECH_LISTENING",
            0x06 to "ENHANCED_TRANSPARENCY_VERSION",
            0x07 to "UNKNOWN_07",
            0x09 to "UNKNOWN_09",
            0x0A to "UNKNOWN_0A",
            0x0B to "UNKNOWN_0B",
            0x0F to "UNKNOWN_0F",
            0x10 to "UNKNOWN_10",
            0x11 to "PERSONAL_MEDICAL_EQUIPMENT",
            0x12 to "CASE_SOUND",
            0x13 to "HIDE_OFF_LISTENING_MODE",
            0x14 to "UNKNOWN_14",
            0x15 to "SIRI_MULTITONE",
            0x16 to "HIDE_EAR_DETECTION",
            0x17 to "EAR_TIP_FIT_TEST",
            0x18 to "AUTO_ANC",
            0x19 to "UNKNOWN_PAUSE_MEDIA_ON_SLEEP",
            0x20 to "WIRED_LOSSLESS_AUDIO",
            0x21 to "SLEEP_DETECTION",
            0x22 to "HEARING_AID",
            0x23 to "CAMERA_CONTROL",
            0x24 to "OVAD_STREAMING",
            0x25 to "FAR_FIELD_UPLINK",
            0x26 to "HEART_RATE_MONITOR",
            0x28 to "HEARING_PROTECTION_PPE",
            0x29 to "DYNAMIC_END_OF_CHARGE",
            0x30 to "HEARING_PROTECTION",
            0x31 to "HEARING_AID_V2",
            0x34 to "UNKNOWN_WIRED_LOSSLESS_AUDIO_2",
            0x35 to "SMART_ROUTING_VERSION",
            0x36 to "FAR_FIELD_UPLINK_MODERN",
            0x37 to "PREFERENCE_EQ",
            0x38 to "EXTENDED_CLICK_HOLD",
            0x40 to "UNKNOWN_SPATIAL_AUDIO_SUPPORT",
            0x50 to "UNKNOWN_CALL_MANAGEMENT",
            0x60 to "UNKNOWN_60",
            0x90 to "UNKNOWN_ADAPTIVE_VOLUME",
            0xA0 to "UNKNOWN_A0",
            0xB0 to "UNKNOWN_AUTO_ANC_2",
            0xC0 to "UNKNOWN_HEARING_AID_2",
            0xD0 to "HEARING_TEST",
            0xE0 to "UNKNOWN_SENSOR_DATA_2",
            0xF0 to "BOBBLE"
        )

        /** Parses a complete AACP 0x02 packet. Returns null when it is not a capabilities packet. */
        fun parse(packet: ByteArray): AdvertisedCapabilities? {
            if (packet.size < 7) return null
            if (packet[4] != OPCODE || packet[5] != 0x00.toByte()) return null

            val count = packet[6].toInt() and 0xff
            val values = LinkedHashMap<Int, Long>()
            var offset = 7
            var read = 0
            while (read < count && offset < packet.size) {
                val id = packet[offset].toInt() and 0xff
                // An id with an unknown value size makes the rest of the list unreadable.
                if (id !in NAMES) break
                val size = if (id in FOUR_BYTE_VALUES) 4 else 1
                if (offset + 1 + size > packet.size) break
                var value = 0L
                for (i in 0 until size) {
                    value = value or ((packet[offset + 1 + i].toLong() and 0xff) shl (8 * i))
                }
                values[id] = value
                offset += 1 + size
                read++
            }
            val complete = read == count && offset == packet.size
            return AdvertisedCapabilities(values, complete)
        }
    }
}
