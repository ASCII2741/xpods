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
import org.junit.Assert.assertNull
import org.junit.Test

class HeartRateProtocolTest {
    @Test
    fun selectsCommandUsingFirmwareGeneration() {
        assertEquals(0x13, HeartRateProtocol.commandService(null))
        assertEquals(0x13, HeartRateProtocol.commandService("unknown"))
        assertEquals(0x13, HeartRateProtocol.commandService("8454371"))
        assertEquals(0x54, HeartRateProtocol.commandService("9441861"))
        assertEquals(0x54, HeartRateProtocol.commandService("9503472")) // AirPods Pro 3, 0x9102F0
        assertEquals(0x54, HeartRateProtocol.commandService("9A348"))
        assertEquals(0x54, HeartRateProtocol.commandService("10485760"))
    }

    @Test
    fun startsAtOneSecondUsingTheCapturedLegacyRequest() {
        // Captured legacy request, sequence 9059 (protobuf varint e3 46).
        assertArrayEquals(
            "170000001000100008e346420b081310021a050140420f00".hexToByteArray(),
            HeartRateProtocol.createPacket(0x13, enabled = true, sequence = 9059)
        )
    }

    @Test
    fun setsAndClearsTheIntervalOnTheFirmwareNineCommandService() {
        assertArrayEquals(
            "1700000010000d00420b085410021a050140420f00".hexToByteArray(),
            HeartRateProtocol.createPacket(0x54, enabled = true, sequence = 0)
        )
        assertArrayEquals(
            "1700000010000f000801420b085410021a050100000000".hexToByteArray(),
            HeartRateProtocol.createPacket(0x54, enabled = false, sequence = 1)
        )
        assertArrayEquals(
            HeartRateProtocol.createPacket(0x54, enabled = false, sequence = 7),
            HeartRateProtocol.createStopPacket(0x54, sequence = 7)
        )
    }

    @Test
    fun decodesUnsignedReadingsFromBothReportServices() {
        assertEquals(193, HeartRateProtocol.parseBpm(frame(command(bpm = 193))))
        assertEquals(72, HeartRateProtocol.parseBpm(frame(command(service = 0x14))))
        assertEquals(HeartRateProtocol.Event.Sample(72), HeartRateProtocol.parse(frame(command(service = 0x14))))
    }

    @Test
    fun acceptsTheCapturedLockedTail() {
        // Captured readings end with 10 00 00 once the sensor locks on.
        assertEquals(
            HeartRateProtocol.Event.Sample(72),
            HeartRateProtocol.parse(frame(command(status = "100000")))
        )
    }

    @Test
    fun rejectsReportsWhoseLastByteIsSet() {
        assertEquals(
            HeartRateProtocol.Event.Rejected(0x100080, lowConfidence = false),
            HeartRateProtocol.parse(frame(command(status = "100080")))
        )
        assertEquals(
            HeartRateProtocol.Event.Rejected(0x208280, lowConfidence = false),
            HeartRateProtocol.parse(frame(command(service = 0x14, status = "208280")))
        )
        assertNull(HeartRateProtocol.parseBpm(frame(command(status = "208280"))))
    }

    @Test
    fun rejectsWarmupReportsBelowTheConfidenceGate() {
        // Byte 2 reads 20 (0x14) through warm-up even when the BPM looks plausible.
        assertEquals(
            HeartRateProtocol.Event.Rejected(0x100000, lowConfidence = true),
            HeartRateProtocol.parse(frame(command(bpm = 169, confidence = 0x14)))
        )
        assertEquals(
            HeartRateProtocol.Event.Rejected(0x100080, lowConfidence = true),
            HeartRateProtocol.parse(frame(command(confidence = 0x7f, status = "100080")))
        )
        assertEquals(HeartRateProtocol.Event.Sample(72), HeartRateProtocol.parse(frame(command(confidence = 0x80))))
    }

    @Test
    fun rejectsReadingsOutsideThePlausibleRange() {
        assertEquals(HeartRateProtocol.Event.Rejected(0x100000, false), HeartRateProtocol.parse(frame(command(bpm = 0))))
        assertEquals(HeartRateProtocol.Event.Rejected(0x100000, false), HeartRateProtocol.parse(frame(command(bpm = 29))))
        assertEquals(HeartRateProtocol.Event.Rejected(0x100000, false), HeartRateProtocol.parse(frame(command(bpm = 221))))
        assertEquals(HeartRateProtocol.Event.Rejected(0x100000, false), HeartRateProtocol.parse(frame(command(bpm = 255))))
        assertEquals(30, HeartRateProtocol.parseBpm(frame(command(bpm = 30))))
        assertEquals(220, HeartRateProtocol.parseBpm(frame(command(bpm = 220))))
    }

    @Test
    fun decodesAcknowledgementsForHeartRateServices() {
        // Captured ACK format is 08 <seq> 10 01 4a 02 08 <service>.
        assertEquals(HeartRateProtocol.Event.Ack(0x14), HeartRateProtocol.parse(frame("080510014a020814".hexToByteArray())))
        assertEquals(HeartRateProtocol.Event.Ack(0x13), HeartRateProtocol.parse(frame("080b10014a020813".hexToByteArray())))
        assertEquals(HeartRateProtocol.Event.Ack(0x54), HeartRateProtocol.parse(frame("4a04085418016202080e".hexToByteArray())))
        assertEquals(HeartRateProtocol.Event.Ack(0x14), HeartRateProtocol.parse(frame("62020814".hexToByteArray())))
        assertNull(HeartRateProtocol.parseBpm(frame("080510014a020814".hexToByteArray())))
    }

    @Test
    fun ignoresAcknowledgementsForOtherServices() {
        assertNull(HeartRateProtocol.parse(frame("080510014a020810".hexToByteArray())))
        assertNull(HeartRateProtocol.parse(frame("080510016202080e".hexToByteArray())))
        assertNull(HeartRateProtocol.parse(frame("080510014a00".hexToByteArray())))
    }

    @Test
    fun anUnparsableServiceListDoesNotHideACommand() {
        // Field 12 written as a packed list of services 16-19 instead of a nested message.
        val packed = "620410111213".hexToByteArray()
        assertNull(HeartRateProtocol.parse(frame(packed)))
        assertEquals(HeartRateProtocol.Event.Sample(72), HeartRateProtocol.parse(frame(command() + packed)))
    }

    @Test
    fun prefersTheCommandWhenAFrameAlsoCarriesAnAcknowledgement() {
        val body = "08e3461001".hexToByteArray() + command() + "62020813".hexToByteArray()
        assertEquals(HeartRateProtocol.Event.Sample(72), HeartRateProtocol.parse(frame(body)))
        val rejected = "4a020814".hexToByteArray() + command(confidence = 20)
        assertEquals(HeartRateProtocol.Event.Rejected(0x100000, true), HeartRateProtocol.parse(frame(rejected)))
        // A motion command next to a heart-rate ACK is not a heart-rate frame.
        val motion = "4a020814".hexToByteArray() + command(service = 0x10)
        assertNull(HeartRateProtocol.parse(frame(motion)))
    }

    @Test
    fun toleratesUnknownFieldsAndVariableLengthSequenceNumbers() {
        val body = "08e3461001".hexToByteArray() + command() + "62020813".hexToByteArray()
        assertEquals(72, HeartRateProtocol.parseBpm(frame(body)))
    }

    @Test
    fun ignoresMotionCommandsAndDescriptors() {
        assertNull(HeartRateProtocol.parse(frame(command(service = 0x10))))
        assertNull(HeartRateProtocol.parse(frame(command(service = 0x54))))
        val embedded = command()
        assertNull(HeartRateProtocol.parse(frame(byteArrayOf(0x2a, embedded.size.toByte()) + embedded)))
    }

    @Test
    fun ignoresReportsWithTheWrongPayloadSize() {
        val short = byteArrayOf(0x3a, 21, 0x08, 0x13, 0x1a, 17) + ByteArray(17) { 0x7f }
        assertNull(HeartRateProtocol.parse(frame(short)))
    }

    @Test
    fun rejectsAFrameWithOneTrailingByte() {
        assertNull(HeartRateProtocol.parse(frame(command()) + byteArrayOf(0)))
        assertNull(HeartRateProtocol.parse(frame("080510014a020814".hexToByteArray()) + byteArrayOf(0)))
    }

    @Test
    fun validatesEveryPartOfTheFrameHeader() {
        val packet = frame(command())
        for (offset in 0 until 12) {
            val damaged = packet.copyOf()
            damaged[offset] = (damaged[offset].toInt() xor 1).toByte()
            assertNull(HeartRateProtocol.parse(damaged))
        }
        for (length in 0 until packet.size) {
            assertNull(HeartRateProtocol.parse(packet.copyOf(length)))
        }
    }

    @Test
    fun rejectsMalformedOrAmbiguousProtobufMessages() {
        val body = command()
        for (length in body.indices) {
            assertNull(HeartRateProtocol.parse(frame(body.copyOf(length))))
        }
        assertNull(HeartRateProtocol.parse(frame(body + body)))
        assertNull(HeartRateProtocol.parse(frame(body + byteArrayOf(0x08))))
        assertNull(HeartRateProtocol.parse(frame(body.copyOf().apply { this[5] = 17 })))
        assertNull(HeartRateProtocol.parse(frame("3affffffff0f".hexToByteArray())))
        assertNull(HeartRateProtocol.parse(frame("4a0308".hexToByteArray())))
    }

    private fun command(
        service: Int = 0x13,
        bpm: Int = 72,
        confidence: Int = 185,
        status: String = "100000"
    ) = byteArrayOf(0x3a, 22, 0x08, service.toByte(), 0x1a, 18) +
        byteArrayOf(0, bpm.toByte(), confidence.toByte(), 4) + ByteArray(11) + status.hexToByteArray()

    private fun frame(message: ByteArray) = "04000400170000001000".hexToByteArray() +
        byteArrayOf(message.size.toByte(), (message.size ushr 8).toByte()) + message
}
