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

package io.github.ascii2741.xpods.audio

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MicrophoneStreamTest {
    @get:Rule val directory = TemporaryFolder()

    private val header = byteArrayOf(4, 0, 4, 0, 0x58, 0, 1, 0) + ByteArray(14)
    private fun frame(sequence: Int, data: ByteArray) =
        byteArrayOf(sequence.toByte(), 0, 0, 0, data.size.toByte()) + data

    @Test
    fun parsesMultipleUnitsInArrivalOrderWithUnsignedSizes() {
        val first = ByteArray(255) { it.toByte() }
        val second = byteArrayOf(42)
        val packet = header + frame(10, first) + frame(4, second)
        val units = MicrophoneStream.parseFrames(packet)
        assertEquals(2, units.size)
        assertArrayEquals(first, units[0])
        assertArrayEquals(second, units[1])
    }

    @Test
    fun ignoresOtherOpcodesAcknowledgmentsAndIncompleteFrames() {
        val packet = header + frame(1, byteArrayOf(1, 2))
        for (size in 0 until packet.size) {
            assertTrue(MicrophoneStream.parseFrames(packet.copyOf(size)).isEmpty())
        }
        for (offset in 0..7) {
            val wrongHeader = packet.clone()
            wrongHeader[offset]++
            assertTrue(MicrophoneStream.parseFrames(wrongHeader).isEmpty())
        }
        val withJunk = packet + frame(2, byteArrayOf()) + frame(3, byteArrayOf(3)).dropLast(1)
        assertArrayEquals(byteArrayOf(1, 2), MicrophoneStream.parseFrames(withJunk).single())
    }

    @Test
    fun cancellationStopsMicrophoneAndDisconnectionEndsCapture() = runBlocking {
        val requests = mutableListOf<ByteArray>()
        val stream = MicrophoneStream { requests.add(it) }
        fun start() = launch(start = CoroutineStart.UNDISPATCHED) {
            stream.capture(CompletableDeferred()) { error("Not expecting any data") }
        }
        start().cancelAndJoin()
        assertEquals(2, requests.size)
        assertArrayEquals(
            byteArrayOf(0x58, 0, 0, 0, 9, 0, 0, 1, -126, 0, 0, 0, 4, -106, 0),
            requests[0]
        )
        assertArrayEquals(byteArrayOf(0x58, 0, 0, 0, 2, 0, 3, 1), requests[1])
        val next = start()
        stream.disconnected()
        next.join()
        assertEquals(3, requests.size)
    }

    @Test
    fun sendFailureReleasesSessionAndStopDiscardsUnsolicitedAudio() = runBlocking {
        var connected = false
        val stream = MicrophoneStream { connected }
        val stop = CompletableDeferred<Unit>()
        val result = runCatching { stream.capture(stop) {} }
        assertTrue(result.exceptionOrNull() is IOException)
        connected = true
        stream.onPacket(header + frame(1, byteArrayOf(0)))
        val worker = launch(start = CoroutineStart.UNDISPATCHED) {
            stream.capture(stop) {
                assertArrayEquals(byteArrayOf(42), it)
                stop.complete(Unit)
            }
        }
        stream.onPacket(header + frame(2, byteArrayOf(42)))
        worker.join()
        assertTrue(stop.isCompleted)
    }

    @Test
    fun backlogDropsOldestUnitsAndCaptureKeepsTheNewest() = runBlocking {
        fun unit(index: Int) = byteArrayOf(index.toByte(), (index shr 8).toByte())
        val requests = mutableListOf<ByteArray>()
        lateinit var stream: MicrophoneStream
        stream = MicrophoneStream { packet ->
            requests += packet
            // Nothing is consuming yet while the start command goes out, so all 300 units queue up.
            if (requests.size == 1) repeat(300) { stream.onPacket(header + frame(it, unit(it))) }
            true
        }
        val stop = CompletableDeferred<Unit>()
        val received = mutableListOf<ByteArray>()
        stream.capture(stop) {
            received += it
            if (it.contentEquals(unit(299))) stop.complete(Unit)
        }
        assertEquals(300 - MicrophoneStream.CAPACITY, stream.droppedUnits)
        assertEquals(44, stream.droppedUnits)
        assertEquals(256, received.size)
        received.forEachIndexed { offset, data -> assertArrayEquals(unit(44 + offset), data) }
        assertEquals(2, requests.size)
        assertArrayEquals(byteArrayOf(0x58, 0, 0, 0, 2, 0, 3, 1), requests[1])
    }

    @Test
    fun logsOnlyTheShapeOfNonAudioFrames() {
        val lines = mutableListOf<String>()
        val stream = MicrophoneStream({ true }, { lines += it })
        stream.onPacket(byteArrayOf(4, 0, 4, 0, 0x58, 0, 2, 0x81.toByte(), 0x33))
        stream.onPacket(byteArrayOf(4, 0, 4, 0, 0x58, 0, 1))
        stream.onPacket(header + frame(1, byteArrayOf(7)))
        assertEquals(listOf("mic control frame len=9 b6=0x02 b7=0x81"), lines)
    }

    @Test
    fun writesMonoPcm16WithDecoderRateAndSupportsExportRetry() {
        val pcm = ByteArray(96_000) { it.toByte() }
        WavRecording(directory.root).use { recording ->
            val sink: PcmSink = recording
            sink.write(ByteBuffer.wrap(pcm), 48_000)
            assertEquals(1, recording.seconds)
            repeat(2) {
                val bytes = ByteArrayOutputStream().also(recording::export).toByteArray()
                val wav = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                assertEquals("RIFF", bytes.decodeToString(0, 4))
                assertEquals(bytes.size - 8, wav.getInt(4))
                assertEquals("WAVEfmt ", bytes.decodeToString(8, 16))
                assertEquals(1, wav.getShort(22).toInt())
                assertEquals(48_000, wav.getInt(24))
                assertEquals(96_000, wav.getInt(28))
                assertEquals(16, wav.getShort(34).toInt())
                assertEquals("data", bytes.decodeToString(36, 40))
                assertEquals(pcm.size, wav.getInt(40))
                assertArrayEquals(pcm, bytes.copyOfRange(44, bytes.size))
            }
        }
        assertTrue(directory.root.listFiles()!!.isEmpty())
    }
}
