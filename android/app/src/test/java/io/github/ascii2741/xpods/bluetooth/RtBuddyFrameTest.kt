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

import com.google.protobuf.CodedOutputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RtBuddyFrameTest {
    @Test
    fun parsesAnAcknowledgementWithoutACommand() {
        val packet = frame("080510014a020814".hexToByteArray())
        val parsed = RtBuddyFrame.parse(packet)

        assertNotNull(parsed)
        parsed!!
        assertEquals(RtBuddyFrame.SENSOR_DATA_WX, parsed.descriptor)
        assertEquals(12, parsed.messageOffset)
        assertEquals(8, parsed.messageSize)
        assertEquals(5, parsed.sequence)
        assertEquals(listOf(1, 2, 9), parsed.fieldNumbers)
        assertEquals(listOf(20), parsed.ackServices)
        assertEquals(emptyList<Int>(), parsed.descriptorServices)
        assertNull(parsed.commandService)
        assertEquals(-1, parsed.commandPayloadOffset)
        assertFalse(parsed.isSensorReport)
    }

    @Test
    fun collectsCommandAcknowledgementsAndDescriptors() {
        val message = encode {
            writeInt32(1, 7)
            writeByteArray(5, encode { writeInt32(1, 19); writeByteArray(2, byteArrayOf(1, 2, 3)) })
            writeByteArray(12, encode { writeInt32(1, 84) })
        }
        val parsed = RtBuddyFrame.parse(frame(message))!!

        assertEquals(listOf(19), parsed.descriptorServices)
        assertEquals(listOf(84), parsed.ackServices)
        assertEquals(listOf(1, 5, 12), parsed.fieldNumbers)
        assertFalse(parsed.isSensorReport)
    }

    @Test
    fun locatesTheCommandPayloadOfAHeartRateReport() {
        val payload = heartRatePayload(bpm = 173, confidence = 185, counter = 4)
        val command = encode { writeInt32(1, 20); writeByteArray(3, payload) }
        val message = encode { writeInt32(1, 5); writeByteArray(7, command) }
        val packet = frame(message)

        val parsed = RtBuddyFrame.parse(packet)!!

        assertTrue(parsed.isSensorReport)
        assertEquals(20, parsed.commandService)
        assertEquals(18, parsed.commandPayloadSize)
        // 12 header + 08 05 + 3a 16 + 08 14 + 1a 12
        assertEquals(20, parsed.commandPayloadOffset)
        assertEquals(
            payload.toList(),
            packet.copyOfRange(parsed.commandPayloadOffset, parsed.commandPayloadOffset + 18).toList()
        )
    }

    @Test
    fun describeNeverPrintsTheHeartRateValue() {
        val payload = heartRatePayload(bpm = 173, confidence = 185, counter = 4)
        val command = encode { writeInt32(1, 20); writeByteArray(3, payload) }
        val packet = frame(encode { writeInt32(1, 5); writeByteArray(7, command) })

        val text = RtBuddyFrame.parse(packet)!!.describe(packet)

        assertTrue(text, text.startsWith("rtbuddy len=26 fields=[1, 7] ack=[] desc=[]"))
        assertTrue(text, text.contains("svc=20 payload=18 conf=185 ctr=4 tail=100000"))
        assertFalse(text, text.contains("173"))
        assertFalse(text, text.contains("AD"))
    }

    @Test
    fun describesMotionReportsByOffsetAndVersion() {
        val payload = ByteArray(9 + 47).also { it[9] = 4 }
        val command = encode { writeInt32(1, 16); writeByteArray(3, payload) }
        val packet = frame(encode { writeInt32(1, 5); writeByteArray(7, command) })

        val text = RtBuddyFrame.parse(packet)!!.describe(packet)

        // 12 header + 08 05 + 3a 3c + 08 10 + 1a 38 -> payload at 20, report at 29.
        assertTrue(text, text.endsWith("svc=16 payload=56 reportAt=29 v=4"))
    }

    @Test
    fun commandWithoutServiceIsStillASensorReport() {
        // proto3 omits service 0 on the wire.
        val command = encode { writeByteArray(3, byteArrayOf(1, 2)) }
        val parsed = RtBuddyFrame.parse(frame(encode { writeByteArray(7, command) }))!!

        assertEquals(0, parsed.commandService)
        assertTrue(parsed.isSensorReport)
    }

    @Test
    fun rejectsTruncatedFrames() {
        val command = encode { writeInt32(1, 20); writeByteArray(3, heartRatePayload()) }
        val message = encode { writeInt32(1, 5); writeByteArray(7, command) }
        val packet = frame(message)

        // Declared length longer than the bytes that follow.
        assertNull(RtBuddyFrame.parse(packet.copyOf(packet.size - 1)))
        // Declared length matching a protobuf message cut short.
        for (length in 1 until message.size) {
            if (length == 2) continue // `08 05` alone is a complete message
            assertNull("length $length", RtBuddyFrame.parse(frame(message.copyOf(length))))
        }
        assertNull(RtBuddyFrame.parse(packet.copyOf(11)))
    }

    @Test
    fun rejectsOtherHeadersAndOpcodes() {
        val packet = frame("080510014a020814".hexToByteArray())
        for (index in 0 until 6) {
            val damaged = packet.copyOf()
            damaged[index] = (damaged[index].toInt() xor 0x01).toByte()
            assertNull("byte $index", RtBuddyFrame.parse(damaged))
        }
    }

    @Test
    fun keepsTheDescriptorOfOtherBuddyServices() {
        val parsed = RtBuddyFrame.parse(frame("0805".hexToByteArray(), descriptor = 0x00000800))!!
        assertEquals(0x00000800, parsed.descriptor)
    }

    private fun heartRatePayload(bpm: Int = 72, confidence: Int = 185, counter: Int = 4) =
        byteArrayOf(0, bpm.toByte(), confidence.toByte(), counter.toByte()) + ByteArray(11) +
            "100000".hexToByteArray()

    private fun encode(write: CodedOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        CodedOutputStream.newInstance(bytes).apply(write).flush()
        return bytes.toByteArray()
    }

    private fun frame(message: ByteArray, descriptor: Int = RtBuddyFrame.SENSOR_DATA_WX): ByteArray =
        byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x17, 0x00) +
            ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(descriptor)
                .putShort(message.size.toShort())
                .array() +
            message
}
