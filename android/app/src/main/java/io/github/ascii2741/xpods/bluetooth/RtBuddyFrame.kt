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
import java.io.IOException

/**
 * Structure of an AACP buddy command (opcode 0x17) frame:
 * bytes 0-3 `04 00 04 00`, 4-5 `17 00`, 6-9 descriptor (u32 LE), 10-11 message length (u16 LE),
 * then a SensorDataWX protobuf message.
 *
 * Only offsets and service numbers are kept. Payload bytes are never copied.
 */
internal data class RtBuddyFrame(
    val descriptor: Int,
    val messageOffset: Int,
    val messageSize: Int,
    val sequence: Int?,
    val fieldNumbers: List<Int>,
    val commandService: Int?,
    val commandPayloadOffset: Int,   // offset inside the AACP packet, -1 when absent
    val commandPayloadSize: Int,
    val ackServices: List<Int>,        // fields 9 and 12
    val descriptorServices: List<Int>  // field 5
) {
    val isSensorReport: Boolean get() = commandService != null

    /** Structure only. Never prints heart-rate payload[1] or motion values. */
    fun describe(packet: ByteArray): String = buildString {
        append("rtbuddy len=").append(messageSize)
        append(" fields=").append(fieldNumbers)
        append(" ack=").append(ackServices)
        append(" desc=").append(descriptorServices)
        val service = commandService ?: return@buildString
        val payloadPresent = commandPayloadOffset >= 0 &&
            commandPayloadOffset + commandPayloadSize <= packet.size
        when {
            service in MOTION_SERVICES -> {
                append(" svc=").append(service)
                append(" payload=").append(commandPayloadSize)
                val reportAt = commandPayloadOffset + MOTION_SERVICE_HEADER_SIZE
                append(" reportAt=").append(reportAt)
                append(" v=")
                if (payloadPresent && commandPayloadSize > MOTION_SERVICE_HEADER_SIZE) {
                    append(packet[reportAt].toInt() and 0xff)
                } else {
                    append('?')
                }
            }

            service in HEART_RATE_SERVICES && payloadPresent &&
                commandPayloadSize == HEART_RATE_PAYLOAD_SIZE -> {
                // payload[1] is the reading itself and is deliberately never read here.
                fun payload(index: Int) = packet[commandPayloadOffset + index].toInt() and 0xff
                append(" svc=").append(service)
                append(" payload=").append(commandPayloadSize)
                append(" conf=").append(payload(2))
                append(" ctr=").append(payload(3))
                append(" tail=").append("%02X%02X%02X".format(payload(15), payload(16), payload(17)))
            }

            else -> {
                append(" svc=").append(service)
                append(" payload=").append(commandPayloadSize)
            }
        }
    }

    companion object {
        const val SENSOR_DATA_WX = 0x00100000

        private const val HEADER_SIZE = 12
        private const val OPCODE: Byte = 0x17
        private const val MOTION_SERVICE_HEADER_SIZE = 9
        private const val HEART_RATE_PAYLOAD_SIZE = 18
        private val MOTION_SERVICES = setOf(14, 15, 16)
        private val HEART_RATE_SERVICES = setOf(19, 20)

        private const val WIRE_VARINT = 0
        private const val WIRE_LENGTH_DELIMITED = 2

        fun parse(packet: ByteArray): RtBuddyFrame? {
            if (packet.size < HEADER_SIZE) return null
            if (packet[0] != 0x04.toByte() || packet[1] != 0x00.toByte() ||
                packet[2] != 0x04.toByte() || packet[3] != 0x00.toByte()
            ) return null
            if (packet[4] != OPCODE || packet[5] != 0x00.toByte()) return null

            fun u8(index: Int) = packet[index].toInt() and 0xff
            val descriptor = u8(6) or (u8(7) shl 8) or (u8(8) shl 16) or (u8(9) shl 24)
            val length = u8(10) or (u8(11) shl 8)
            if (length > packet.size - HEADER_SIZE) return null

            val input = CodedInputStream.newInstance(packet, HEADER_SIZE, length)
            return try {
                var sequence: Int? = null
                val fields = ArrayList<Int>()
                var commandService: Int? = null
                var payloadOffset = -1
                var payloadSize = 0
                val acks = ArrayList<Int>()
                val descriptors = ArrayList<Int>()

                while (!input.isAtEnd) {
                    val tag = input.readTag()
                    val field = tag ushr 3
                    val wireType = tag and 0x7
                    fields += field
                    when {
                        field == 1 && wireType == WIRE_VARINT -> sequence = input.readInt32()

                        field == 5 && wireType == WIRE_LENGTH_DELIMITED ->
                            readNested(input) { nestedField ->
                                if (nestedField == 1) descriptors += input.readInt32()
                                nestedField == 1
                            }

                        field == 7 && wireType == WIRE_LENGTH_DELIMITED -> {
                            // proto3 omits service 0, so a command without field 1 is service 0.
                            var service = 0
                            readNested(input) { nestedField ->
                                when (nestedField) {
                                    1 -> {
                                        service = input.readInt32()
                                        true
                                    }
                                    3 -> {
                                        val size = input.readRawVarint32()
                                        payloadOffset = HEADER_SIZE + input.totalBytesRead
                                        payloadSize = size
                                        input.skipRawBytes(size)
                                        true
                                    }
                                    else -> false
                                }
                            }
                            commandService = service
                        }

                        (field == 9 || field == 12) && wireType == WIRE_LENGTH_DELIMITED ->
                            readNested(input) { nestedField ->
                                if (nestedField == 1) acks += input.readInt32()
                                nestedField == 1
                            }

                        else -> if (!input.skipField(tag)) return null
                    }
                }

                RtBuddyFrame(
                    descriptor = descriptor,
                    messageOffset = HEADER_SIZE,
                    messageSize = length,
                    sequence = sequence,
                    fieldNumbers = fields,
                    commandService = commandService,
                    commandPayloadOffset = payloadOffset,
                    commandPayloadSize = if (payloadOffset >= 0) payloadSize else 0,
                    ackServices = acks,
                    descriptorServices = descriptors
                )
            } catch (_: Exception) {
                // InvalidProtocolBufferException (an IOException) for truncated or malformed data.
                null
            }
        }

        /**
         * Reads one length-delimited sub-message. [handle] receives each nested field number
         * whose wire type matches what it expects, and returns true when it consumed the value.
         */
        private inline fun readNested(
            input: CodedInputStream,
            handle: (field: Int) -> Boolean
        ) {
            val size = input.readRawVarint32()
            val limit = input.pushLimit(size)
            while (!input.isAtEnd) {
                val tag = input.readTag()
                val field = tag ushr 3
                val wireType = tag and 0x7
                val expected = when (field) {
                    1 -> WIRE_VARINT
                    3 -> WIRE_LENGTH_DELIMITED
                    else -> -1
                }
                if (wireType == expected && handle(field)) continue
                if (!input.skipField(tag)) throw IOException("Unexpected end group")
            }
            input.popLimit(limit)
        }
    }
}
