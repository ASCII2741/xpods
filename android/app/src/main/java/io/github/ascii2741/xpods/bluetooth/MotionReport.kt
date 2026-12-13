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
 * Locates the Apple motion report inside an RTBuddy SensorDataWX command
 * (services 14 ACTIVITY, 15 CMA and 16 DEVMOTION6).
 *
 * The command payload starts with a 9-byte service header followed by the report.
 * Version 3 reports are 49 bytes long. Version 4 and later reports are 47 bytes long.
 * Report offsets used by callers are relative to report[0].
 */
internal object MotionReport {
    /**
     * Fixed report offset the app used before the protobuf frame was parsed.
     *
     * A 58-byte version-3 payload gives message length 0x44 with a
     * one-byte sequence varint (report at 31) and 0x45 with a two-byte one (report at 32).
     * The old fixed offset 32 is kept only as a fallback; capture E1 settles it.
     */
    const val LEGACY_FALLBACK_OFFSET = 32

    val SERVICES: Set<Int> = setOf(14, 15, 16)

    private const val SERVICE_HEADER_SIZE = 9
    private const val LEGACY_VERSION = 3
    private const val LEGACY_REPORT_SIZE = 49
    private const val COMPACT_REPORT_SIZE = 47
    private const val GESTURE_END = 23 // report + 21 is the last s16 read

    private val LEGACY_PREFIX = byteArrayOf(
        0x04, 0x00, 0x04, 0x00, 0x17, 0x00, 0x00, 0x00, 0x10, 0x00
    )

    /** Offset of report[0] inside the AACP packet, or null when this is not a motion report. */
    fun reportOffset(packet: ByteArray): Int? = reportOffset(packet, RtBuddyFrame.parse(packet))

    /** Same as [reportOffset] for a caller that already parsed [frame] from [packet]. */
    internal fun reportOffset(packet: ByteArray, frame: RtBuddyFrame?): Int? {
        locate(packet, frame)?.let { return it }
        return if (isLegacyShape(packet)) LEGACY_FALLBACK_OFFSET else null
    }

    fun version(packet: ByteArray): Int? {
        val base = reportOffset(packet) ?: return null
        return packet[base].toInt() and 0xff
    }

    /** Little-endian signed 16-bit value. */
    fun s16(packet: ByteArray, offset: Int): Int =
        ((packet[offset + 1].toInt() shl 8) or (packet[offset].toInt() and 0xff)).toShort().toInt()

    /** (horizontal, vertical) = s16 at report+19 and report+21. */
    fun gestureAxes(packet: ByteArray): Pair<Int, Int>? {
        val base = reportOffset(packet) ?: return null
        if (base + GESTURE_END > packet.size) return null
        return Pair(s16(packet, base + 19), s16(packet, base + 21))
    }

    private fun locate(packet: ByteArray, frame: RtBuddyFrame?): Int? {
        if (frame == null || frame.descriptor != RtBuddyFrame.SENSOR_DATA_WX) return null
        val service = frame.commandService ?: return null
        if (service !in SERVICES) return null
        if (frame.commandPayloadOffset < 0 || frame.commandPayloadSize < SERVICE_HEADER_SIZE + 1) {
            return null
        }
        if (frame.commandPayloadOffset + frame.commandPayloadSize > packet.size) return null
        val base = frame.commandPayloadOffset + SERVICE_HEADER_SIZE
        val reportSize = frame.commandPayloadSize - SERVICE_HEADER_SIZE
        val version = packet[base].toInt() and 0xff
        val valid = (version == LEGACY_VERSION && reportSize == LEGACY_REPORT_SIZE) ||
            (version >= 4 && reportSize == COMPACT_REPORT_SIZE)
        return if (valid) base else null
    }

    /** The check the app used before (J/data/Packets.kt isHeadTrackingData). */
    private fun isLegacyShape(packet: ByteArray): Boolean {
        if (packet.size <= 60) return false
        for (i in LEGACY_PREFIX.indices) {
            if (packet[i] != LEGACY_PREFIX[i]) return false
        }
        if (packet[10] != 0x44.toByte() && packet[10] != 0x45.toByte()) return false
        return packet[11] == 0x00.toByte()
    }
}
