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
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketRedactorTest {
    // Bytes that appear nowhere in the headers or in the redaction markers.
    private val secret = "C7B9D3E5F1A2B4C6D8E9F7A3B5C1D2E4".hexToByteArray()
    private val address = "A1B2C3D4E5F6".hexToByteArray()

    @Test
    fun hidesKeyMaterialAndEverythingAfterTheOpcode() {
        for (opcode in listOf(0x31, 0x30, 0x32, 0x1D, 0x1A, 0x10, 0x11)) {
            val packet = aacp(opcode, byteArrayOf(0x02, 0x01, 0x00, 0x10, 0x00) + secret)
            val text = PacketRedactor.toLogString(packet)

            val header = "04 00 04 00 %02X 00".format(opcode)
            assertEquals("$header <redacted ${packet.size - 6} bytes>", text)
            assertNoBytes(text, secret)
        }
    }

    @Test
    fun hidesStreamStateInfo() {
        val packet = aacp(0x2B, byteArrayOf(0x00, 0x00) + secret)
        assertEquals("04 00 04 00 2B 00 <redacted ${packet.size - 6} bytes>", PacketRedactor.toLogString(packet))
    }

    @Test
    fun hidesOpcodesThatAreNotKnownToBeSafe() {
        // Host lists, smart routing v2, bud swap, events without a known layout, and an opcode
        // no firmware has sent yet: none may print payload bytes.
        val opcodes = listOf(
            0x0B, 0x14, 0x16, 0x44, 0x45, 0x47, 0x48, 0x49, 0x4A, 0x4C, 0x57, 0x59, 0x60, 0x7F
        )
        for (opcode in opcodes) {
            val packet = aacp(opcode, secret + address)
            val text = PacketRedactor.toLogString(packet)

            val header = "04 00 04 00 %02X 00".format(opcode)
            assertEquals("$header <redacted ${packet.size - 6} bytes>", text)
            assertNoBytes(text, secret)
            assertNoBytes(text, address)
        }
    }

    @Test
    fun redactsAShortProximityKeyPacket() {
        assertEquals(
            "04 00 04 00 31 00 <redacted 0 bytes>",
            PacketRedactor.toLogString("040004003100".hexToByteArray())
        )
    }

    @Test
    fun masksTheAddressInSingleAddressPackets() {
        val mac = aacp(0x0C, address + byteArrayOf(0x01, 0x02))
        val macText = PacketRedactor.toLogString(mac)
        assertEquals("04 00 04 00 0C 00 XX XX XX XX XX XX 01 02", macText)
        assertNoBytes(macText, address)

        val source = aacp(0x0E, address + byteArrayOf(0x01))
        val sourceText = PacketRedactor.toLogString(source)
        assertEquals("04 00 04 00 0E 00 XX XX XX XX XX XX 01", sourceText)
        assertNoBytes(sourceText, address)
    }

    @Test
    fun hidesBytesPastTheDocumentedAddressLayout() {
        // A firmware that appends a second address must not get it printed.
        val second = "9A8B7C6D5E4F".hexToByteArray()

        val mac = aacp(0x0C, address + byteArrayOf(0x01, 0x02) + second)
        val macText = PacketRedactor.toLogString(mac)
        assertEquals("04 00 04 00 0C 00 XX XX XX XX XX XX 01 02 <redacted 6 bytes>", macText)
        assertNoBytes(macText, address)
        assertNoBytes(macText, second)

        val source = aacp(0x0E, address + byteArrayOf(0x00) + second)
        val sourceText = PacketRedactor.toLogString(source)
        assertEquals("04 00 04 00 0E 00 XX XX XX XX XX XX 00 <redacted 6 bytes>", sourceText)
        assertNoBytes(sourceText, address)
        assertNoBytes(sourceText, second)
    }

    @Test
    fun hidesConnectedDevicesBeyondTheirCount() {
        val second = "9A8B7C6D5E4F".hexToByteArray()
        // The count says one device, but two entries follow.
        val packet = aacp(0x2E, byteArrayOf(0x01, 0x00, 0x01) + address + byteArrayOf(0x02, 0x02) + second + byteArrayOf(0x01, 0x02))
        val text = PacketRedactor.toLogString(packet)

        assertEquals("04 00 04 00 2E 00 01 00 01 XX XX XX XX XX XX 02 02 <redacted 8 bytes>", text)
        assertNoBytes(text, address)
        assertNoBytes(text, second)
    }

    @Test
    fun masksEveryConnectedDeviceAddress() {
        val second = "9A8B7C6D5E4F".hexToByteArray()
        val packet = aacp(0x2E, byteArrayOf(0x01, 0x00, 0x02) + address + byteArrayOf(0x02, 0x02) + second + byteArrayOf(0x01, 0x02))
        val text = PacketRedactor.toLogString(packet)

        assertEquals(
            "04 00 04 00 2E 00 01 00 02 XX XX XX XX XX XX 02 02 XX XX XX XX XX XX 01 02",
            text
        )
        assertNoBytes(text, address)
        assertNoBytes(text, second)
    }

    @Test
    fun masksATrailingPartialAddress() {
        val packet = aacp(0x2E, byteArrayOf(0x01, 0x00, 0x01) + address.copyOf(3))
        assertEquals("04 00 04 00 2E 00 01 00 01 XX XX XX", PacketRedactor.toLogString(packet))
    }

    @Test
    fun describesSensorReportsWithoutTheirValues() {
        val payload = byteArrayOf(0, 0xAD.toByte(), 185.toByte(), 4) + ByteArray(11) + "100000".hexToByteArray()
        val command = encode { writeInt32(1, 20); writeByteArray(3, payload) }
        val packet = frame(encode { writeInt32(1, 5); writeByteArray(7, command) })

        val text = PacketRedactor.toLogString(packet)

        assertTrue(text, text.startsWith("17 <sensor report: rtbuddy len="))
        assertFalse(text, text.contains("AD"))
        assertFalse(text, text.contains("173"))
    }

    @Test
    fun printsAcknowledgementsInFull() {
        val packet = frame("080510014a020814".hexToByteArray())
        assertEquals(
            "04 00 04 00 17 00 00 00 10 00 08 00 08 05 10 01 4A 02 08 14",
            PacketRedactor.toLogString(packet)
        )
    }

    @Test
    fun hidesMicrophoneAudio() {
        val packet = aacp(0x58, byteArrayOf(0x01, 0x00) + secret)
        val text = PacketRedactor.toLogString(packet)

        assertEquals("58 <audio ${packet.size - 6} bytes>", text)
        assertNoBytes(text, secret)
    }

    @Test
    fun truncatesMicrophoneControlFrames() {
        val packet = aacp(0x58, byteArrayOf(0x00, 0x00) + secret + secret)
        val text = PacketRedactor.toLogString(packet)

        assertTrue(text, text.startsWith("04 00 04 00 58 00 00 00 C7"))
        assertEquals(24, text.substringBefore(" (+").split(' ').size)
        assertTrue(text, text.endsWith("(+${packet.size - 24} bytes)"))
    }

    @Test
    fun printsPacketsKnownToBeSafeInFull() {
        // Ear detection, battery, a control command and Custom EQ.
        for (hex in listOf(
            "0400040006000000",
            "040004000400030401640201020164020108010004",
            "04000400090039010000000000",
            "04000400630005000101323232"
        )) {
            val packet = hex.hexToByteArray()
            assertEquals(packet.joinToString(" ") { "%02X".format(it) }, PacketRedactor.toLogString(packet))
        }
    }

    @Test
    fun truncatesPacketsWithoutTheMessageHeader() {
        val packet = "01000400850001000300".hexToByteArray() + secret
        val text = PacketRedactor.toLogString(packet)

        assertEquals(16, text.substringBefore(" (+").split(' ').size)
        assertTrue(text, text.startsWith("01 00 04 00 85 00"))
        assertTrue(text, text.endsWith("(+${packet.size - 16} bytes)"))
    }

    @Test
    fun summaryHasOnlyTheOpcodeAndLength() {
        val packet = aacp(0x1D, secret)
        assertEquals("op=0x1D len=${packet.size}", PacketRedactor.summary(packet))
        assertEquals("op=? len=2", PacketRedactor.summary(byteArrayOf(4, 0)))
    }

    private fun assertNoBytes(text: String, bytes: ByteArray) {
        for (byte in bytes) {
            val hex = "%02X".format(byte)
            assertFalse("$hex in $text", text.contains(hex))
        }
    }

    private fun aacp(opcode: Int, payload: ByteArray) =
        byteArrayOf(0x04, 0x00, 0x04, 0x00, opcode.toByte(), 0x00) + payload

    private fun encode(write: CodedOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        CodedOutputStream.newInstance(bytes).apply(write).flush()
        return bytes.toByteArray()
    }

    private fun frame(message: ByteArray): ByteArray =
        byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x17, 0x00) +
            ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(RtBuddyFrame.SENSOR_DATA_WX)
                .putShort(message.size.toShort())
                .array() +
            message
}
