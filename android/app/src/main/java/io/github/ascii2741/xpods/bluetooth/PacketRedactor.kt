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
 * The only way AACP packets reach logcat or the packet log.
 *
 * Payloads are printed only for the opcodes in [PLAIN], which are known to carry no keys, serial
 * numbers, names or addresses. Every other opcode, including ones never seen before, shows its
 * header and length only: layouts change with firmware and state (on firmware 9, 0x2B came as 17
 * bytes in one session and as 51 bytes holding the phone's own Bluetooth address in another).
 * Packets with addresses at a documented place (0x0C, 0x0E, 0x2E) have the addresses masked and
 * anything past the documented layout hidden. Sensor readings and microphone audio are never
 * printed.
 */
internal object PacketRedactor {
    private const val NON_AACP_LIMIT = 16
    private const val MICROPHONE_CONTROL_LIMIT = 24
    private const val MASK = "XX"

    /**
     * Printed in full: capabilities (0x02), battery (0x04), ear detection (0x06), bud role (0x08),
     * control commands (0x09, a 4-byte value), the notification request (0x0F), stem presses
     * (0x19), the fixed EQ-enable packet the app sends (0x29), conversation awareness (0x4B),
     * feature flags (0x4D), proximity-card status (0x4E), headphone accommodation EQ (0x53),
     * opcode 0x55 and Custom EQ (0x63).
     *
     * Deliberately absent, so their payloads are hidden: key material (0x30, 0x31, 0x32), names
     * (0x1A), device information with serial numbers (0x1D), smart routing (0x10, 0x11), host
     * lists (0x0B, 0x14, 0x16, 0x44), stream state (0x2B) and bud swap (0x47 to 0x4A).
     */
    private val PLAIN = setOf(
        0x02, 0x04, 0x06, 0x08, 0x09, 0x0F, 0x19, 0x29, 0x4B, 0x4D, 0x4E, 0x53, 0x55, 0x63
    )

    /** Hex dump safe for logcat and the packet log. */
    fun toLogString(packet: ByteArray): String {
        if (!hasAacpHeader(packet)) return hex(packet, limit = NON_AACP_LIMIT)
        return when (packet[4].toInt() and 0xff) {
            in PLAIN -> hex(packet)
            // [6-byte address][2 info bytes] at offset 6.
            0x0C -> addressLayout(packet, layoutEnd = 14) { it in 6..11 }
            // [6-byte address][source type] at offset 6.
            0x0E -> addressLayout(packet, layoutEnd = 13) { it in 6..11 }
            // Connected devices: [count] at offset 8, then [6-byte address][2 info bytes] per device.
            0x2E -> {
                val count = packet.getOrNull(8)?.toInt()?.and(0xff) ?: 0
                addressLayout(packet, layoutEnd = 9 + 8 * count) { it >= 9 && (it - 9) % 8 < 6 }
            }
            0x17 -> {
                val frame = RtBuddyFrame.parse(packet)
                if (frame?.isSensorReport == true) {
                    "17 <sensor report: ${frame.describe(packet)}>"
                } else {
                    hex(packet)
                }
            }
            0x58 -> if (packet.size >= 8 && packet[6] == 0x01.toByte() && packet[7] == 0x00.toByte()) {
                "58 <audio ${packet.size - 6} bytes>"
            } else {
                hex(packet, limit = MICROPHONE_CONTROL_LIMIT)
            }
            else -> redactPayload(packet)
        }
    }

    /** e.g. "op=0x1D len=187"; never payload bytes. */
    fun summary(packet: ByteArray): String =
        if (packet.size > 4) {
            "op=0x%02X len=%d".format(packet[4].toInt() and 0xff, packet.size)
        } else {
            "op=? len=${packet.size}"
        }

    private fun hasAacpHeader(packet: ByteArray): Boolean =
        packet.size >= 6 &&
            packet[0] == 0x04.toByte() && packet[1] == 0x00.toByte() &&
            packet[2] == 0x04.toByte() && packet[3] == 0x00.toByte()

    private fun redactPayload(packet: ByteArray): String =
        bytes(packet, 6) { false } + " <redacted ${packet.size - 6} bytes>"

    /**
     * The first [layoutEnd] bytes with [masked] positions hidden; bytes past the documented layout
     * are not printed, so a longer packet (a second address, say) cannot leak through.
     */
    private fun addressLayout(packet: ByteArray, layoutEnd: Int, masked: (Int) -> Boolean): String {
        val end = minOf(packet.size, layoutEnd)
        val text = bytes(packet, end, masked)
        return if (end < packet.size) "$text <redacted ${packet.size - end} bytes>" else text
    }

    /** Hex of the first [limit] bytes; a truncated dump says how many bytes were left out. */
    private fun hex(
        packet: ByteArray,
        limit: Int = Int.MAX_VALUE,
        masked: (Int) -> Boolean = { false }
    ): String {
        val end = minOf(packet.size, limit)
        val text = bytes(packet, end, masked)
        return if (end < packet.size) "$text (+${packet.size - end} bytes)" else text
    }

    private fun bytes(packet: ByteArray, end: Int, masked: (Int) -> Boolean): String {
        val builder = StringBuilder(end * 3)
        for (i in 0 until end) {
            if (i > 0) builder.append(' ')
            if (masked(i)) builder.append(MASK) else builder.append("%02X".format(packet[i]))
        }
        return builder.toString()
    }
}
