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
import io.github.ascii2741.xpods.data.isHeadTrackingData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionReportTest {
    @Test
    fun locatesAVersion3ReportAfterAOneByteSequence() {
        val packet = motionFrame(sequence = 5, report = report(version = 3, size = 49))

        // The layout the old fixed-offset check matched: message length 0x44.
        assertEquals(0x44, packet[10].toInt())
        assertEquals(31, MotionReport.reportOffset(packet))
        assertEquals(3, MotionReport.version(packet))
        assertTrue(isHeadTrackingData(packet))
    }

    @Test
    fun locatesAVersion3ReportAfterATwoByteSequence() {
        val packet = motionFrame(sequence = 300, report = report(version = 3, size = 49))

        assertEquals(0x45, packet[10].toInt())
        assertEquals(32, MotionReport.reportOffset(packet))
    }

    @Test
    fun locatesACompactReportAndReadsTheGestureAxes() {
        val compact = report(version = 4, size = 47)
        putS16(compact, 19, -1234)
        putS16(compact, 21, 567)
        val packet = motionFrame(sequence = 5, report = compact, logType = null)

        // 12 header + 08 05 + 3a 3c + 08 10 + 1a 38 + 9-byte service header.
        assertEquals(29, MotionReport.reportOffset(packet))
        assertEquals(4, MotionReport.version(packet))
        assertEquals(Pair(-1234, 567), MotionReport.gestureAxes(packet))
    }

    @Test
    fun acceptsEveryMotionService() {
        for (service in listOf(14, 15, 16)) {
            // No log type field: 12 header + 08 05 + 3a 3c + 08 xx + 1a 38 + 9-byte service header.
            val packet = motionFrame(sequence = 5, report = report(version = 5, size = 47), service = service, logType = null)
            assertEquals("service $service", 29, MotionReport.reportOffset(packet))
        }
    }

    @Test
    fun rejectsAReportWhoseSizeDoesNotMatchItsVersion() {
        val packet = motionFrame(sequence = 5, report = report(version = 3, size = 47), logType = null)

        assertTrue(packet[10] != 0x44.toByte() && packet[10] != 0x45.toByte())
        assertNull(MotionReport.reportOffset(packet))
        assertNull(MotionReport.gestureAxes(packet))
        assertFalse(isHeadTrackingData(packet))
    }

    @Test
    fun fallsBackToTheLegacyOffsetWhenTheProtobufDoesNotParse() {
        val packet = "04000400170000001000".hexToByteArray() + byteArrayOf(0x44, 0x00) + ByteArray(0x44)
        val horizontal = -321
        val vertical = 4321
        putS16(packet, 32 + 19, horizontal)
        putS16(packet, 32 + 21, vertical)

        assertNull(RtBuddyFrame.parse(packet))
        assertEquals(MotionReport.LEGACY_FALLBACK_OFFSET, MotionReport.reportOffset(packet))
        assertEquals(Pair(horizontal, vertical), MotionReport.gestureAxes(packet))
    }

    @Test
    fun ignoresHeartRateReports() {
        val payload = byteArrayOf(0, 72, 185.toByte(), 4) + ByteArray(11) + "100000".hexToByteArray()
        val command = encode { writeInt32(1, 20); writeByteArray(3, payload) }
        val packet = frame(encode { writeInt32(1, 5); writeByteArray(7, command) })

        assertNull(MotionReport.reportOffset(packet))
        assertNull(MotionReport.version(packet))
        assertNull(MotionReport.gestureAxes(packet))
        assertFalse(isHeadTrackingData(packet))
    }

    @Test
    fun ignoresAcknowledgementsAndShortPackets() {
        assertNull(MotionReport.reportOffset(frame("080510014a020810".hexToByteArray())))
        assertNull(MotionReport.reportOffset("040004001700".hexToByteArray()))
        assertNull(MotionReport.reportOffset(ByteArray(0)))
    }

    @Test
    fun readsLittleEndianSignedValues() {
        val bytes = byteArrayOf(0x34, 0x12, 0xFE.toByte(), 0xFF.toByte(), 0x00, 0x80.toByte())
        assertEquals(0x1234, MotionReport.s16(bytes, 0))
        assertEquals(-2, MotionReport.s16(bytes, 2))
        assertEquals(-32768, MotionReport.s16(bytes, 4))
    }

    private fun report(version: Int, size: Int) = ByteArray(size).also { it[0] = version.toByte() }

    /** A SensorDataWX command for [service]: 9-byte service header, then [report]. */
    private fun motionFrame(
        sequence: Int,
        report: ByteArray,
        service: Int = 16,
        logType: Int? = 1
    ): ByteArray {
        val payload = ByteArray(9) + report
        val command = encode { writeInt32(1, service); writeByteArray(3, payload) }
        val message = encode {
            writeInt32(1, sequence)
            if (logType != null) writeInt32(2, logType)
            writeByteArray(7, command)
        }
        return frame(message)
    }

    private fun putS16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value shr 8).toByte()
    }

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
