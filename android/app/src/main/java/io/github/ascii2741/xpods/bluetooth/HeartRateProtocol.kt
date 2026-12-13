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

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN

/** RTBuddy SensorDataWX, shared with the motion stream on AACP opcode 0x17. */
internal object HeartRateProtocol {
    private const val AACP_HEADER = 0x00040004
    private const val BUDDY_COMMAND: Short = 0x17
    private const val SENSOR_DATA_WX = 0x00100000
    private const val HEART_RATE = 0x13
    private const val HEART_RATE_V2 = 0x14
    private const val HEART_RATE_COMMAND = 0x54
    private const val PAYLOAD_SIZE = 18
    private const val MIN_CONFIDENCE = 0x80
    private val BPM_RANGE = 30..220

    /** What a heart-rate related RTBuddy frame means for a measuring session. */
    sealed interface Event {
        /** The buds accepted a sensor setting. Replies use 6-bit ids, so 0x14 is the usual value. */
        data class Ack(val service: Int) : Event

        data class Sample(val bpm: Int) : Event

        /**
         * A complete report that is not a trusted reading. [tail] holds payload bytes 15-17
         * (status, never the heart rate). [lowConfidence] marks the warm-up gate on byte 2.
         */
        data class Rejected(val tail: Int, val lowConfidence: Boolean) : Event
    }

    /** Firmware 9 uses a distinct command service, but replies on service 0x14. */
    fun commandService(version3: String?): Int {
        val version = version3?.trim().orEmpty()
        // Information packets carry a decimal packed version, e.g. 9441861 = 0x901245.
        val packed = version.toIntOrNull()
        val major = if (packed != null && packed >= 0x100000) {
            packed ushr 20
        } else {
            version.takeWhile { it.isDigit() }.toIntOrNull()
        }
        return if ((major ?: 8) >= 9) HEART_RATE_COMMAND else HEART_RATE
    }

    /** Returns the bytes after the AACP header, ready for AACPManager.sendDataPacket. */
    fun createPacket(service: Int, enabled: Boolean, sequence: Int): ByteArray {
        require(service == HEART_RATE || service == HEART_RATE_COMMAND)
        require(sequence >= 0)
        val configuration = ByteBuffer.allocate(5).order(LITTLE_ENDIAN)
            .put(0x01)
            .putInt(if (enabled) 1_000_000 else 0) // Report interval in microseconds
            .array()
        val settings = encode {
            writeUInt32(1, service)
            writeUInt32(2, 2) // Set report interval
            writeByteArray(3, configuration)
        }
        val message = encode {
            if (sequence != 0) writeUInt32(1, sequence)
            writeByteArray(8, settings)
        }
        return ByteBuffer.allocate(8 + message.size).order(LITTLE_ENDIAN)
            .putShort(BUDDY_COMMAND)
            .putInt(SENSOR_DATA_WX)
            .putShort(message.size.toShort())
            .put(message)
            .array()
    }

    /** Clears the report interval, which stops the sensor. */
    fun createStopPacket(service: Int, sequence: Int): ByteArray = createPacket(service, false, sequence)

    private inline fun encode(write: CodedOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        CodedOutputStream.newInstance(bytes).apply(write).flush()
        return bytes.toByteArray()
    }

    /** Only trusted readings; see [parse]. */
    fun parseBpm(packet: ByteArray): Int? = (parse(packet) as? Event.Sample)?.bpm

    /**
     * Reads a complete AACP frame. Motion reports, descriptors, malformed or ambiguous frames
     * return null. When a frame carries both an acknowledgement and a command, the command wins.
     */
    fun parse(packet: ByteArray): Event? {
        if (packet.size < 12) return null
        val frame = ByteBuffer.wrap(packet).order(LITTLE_ENDIAN)
        if (frame.int != AACP_HEADER || frame.short != BUDDY_COMMAND || frame.int != SENSOR_DATA_WX) {
            return null
        }
        val size = frame.short.toInt() and 0xffff
        if (size != frame.remaining()) return null

        val input = CodedInputStream.newInstance(packet, frame.position(), size)
        return try {
            var command: Event? = null
            var ack: Event.Ack? = null
            while (!input.isAtEnd) {
                when (val tag = input.readTag()) {
                    0x3a -> { // SensorDataWX.command, field 7
                        if (command != null) return null
                        val limit = input.pushLimit(input.readUInt32())
                        // Motion and unknown services are not ours, even next to a heart-rate ACK.
                        command = readCommand(input) ?: return null
                        input.popLimit(limit)
                    }
                    0x4a, 0x62 -> { // Acknowledged services, fields 9 and 12
                        val service = ackService(input.readByteArray())
                        if (ack == null && service.isHeartRateService()) ack = Event.Ack(service)
                    }
                    else -> if (!input.skipField(tag)) return null
                }
            }
            command ?: ack
        } catch (_: IOException) {
            null
        }
    }

    private fun Int.isHeartRateService() =
        this == HEART_RATE || this == HEART_RATE_V2 || this == HEART_RATE_COMMAND

    /**
     * Field 1 of an acknowledgement entry, or -1. An entry that does not parse as a message
     * (for example a packed service list) is ignored rather than hiding a command.
     */
    private fun ackService(entry: ByteArray): Int {
        val input = CodedInputStream.newInstance(entry)
        return try {
            var service = -1
            while (!input.isAtEnd) {
                when (val tag = input.readTag()) {
                    0x08 -> service = input.readUInt32()
                    else -> if (!input.skipField(tag)) return -1
                }
            }
            service
        } catch (_: IOException) {
            -1
        }
    }

    /** Null for other services, duplicate fields or a payload that is not 18 bytes long. */
    private fun readCommand(input: CodedInputStream): Event? {
        var service: Int? = null
        var payload: ByteArray? = null
        while (!input.isAtEnd) {
            when (val tag = input.readTag()) {
                0x08 -> { // SensorCommand.service
                    if (service != null) return null
                    service = input.readUInt32()
                    if (service != HEART_RATE && service != HEART_RATE_V2) return null
                }
                0x1a -> { // SensorCommand.payload
                    if (payload != null) return null
                    payload = input.readByteArray()
                }
                else -> if (!input.skipField(tag)) return null
            }
        }
        if (service == null || payload == null || payload.size != PAYLOAD_SIZE) return null

        val tail = ((payload[15].toInt() and 0xff) shl 16) or
            ((payload[16].toInt() and 0xff) shl 8) or (payload[17].toInt() and 0xff)
        // In AirPods Pro 3 captures, byte 2 is around 20 during warm-up even when the BPM
        // looks plausible. Once the sensor locks on, byte 2 rises to 185–238.
        if ((payload[2].toInt() and 0xff) < MIN_CONFIDENCE) return Event.Rejected(tail, lowConfidence = true)
        // A non-zero final status byte invalidates even a high-confidence report.
        if (payload[17].toInt() != 0) return Event.Rejected(tail, lowConfidence = false)
        val bpm = payload[1].toInt() and 0xff
        return if (bpm in BPM_RANGE) Event.Sample(bpm) else Event.Rejected(tail, lowConfidence = false)
    }
}
