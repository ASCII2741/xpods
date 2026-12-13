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

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import io.github.ascii2741.xpods.bluetooth.HeartRateState.Unavailable.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real coroutines with short timings. Asserts the order of states and sent packets only,
 * never elapsed time; the timing rules themselves are covered by HeartRateSessionLogicTest.
 */
class HeartRateStreamTest {
    private val timing = HeartRateStream.Timing(retryMs = 100, giveUpMs = 1_000, gapMs = 200, reviveMs = 400)
    private val firmware = FakeHeartRateBuds.FIRMWARE_9

    @Test
    fun firstEmissionIsStarting(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        assertEquals(HeartRateState.Starting, buds.stream.session(firmware).first())
        assertTrue(buds.sent.isEmpty())
        // The aborted session released the sensor.
        assertEquals(HeartRateState.Starting, buds.stream.session(firmware).first())
    }

    @Test
    fun withoutAnyReplyTheStartIsResentAndTheSessionGivesUp(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        val states = buds.stream.session(firmware).toList()
        assertEquals(
            listOf(HeartRateState.Starting, HeartRateState.Unavailable(Reason.NO_RESPONSE)),
            states
        )
        val kinds = buds.kinds()
        assertTrue("starts: $kinds", kinds.count { it == FakeHeartRateBuds.START } >= 2)
        assertEquals(1, kinds.count { it == FakeHeartRateBuds.STOP })
        assertEquals(FakeHeartRateBuds.STOP, kinds.last())
        assertFalse(kinds.contains(FakeHeartRateBuds.OTHER))
    }

    @Test
    fun anAckThenASampleShowAcquiringThenReading(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        buds.onStart = { stream ->
            stream.onPacket(FakeHeartRateBuds.ack())
            stream.onPacket(FakeHeartRateBuds.report(bpm = 72))
        }
        val states = buds.stream.session(firmware).take(3).toList()
        assertEquals(HeartRateState.Starting, states[0])
        assertEquals(HeartRateState.Acquiring, states[1])
        assertEquals(72, (states[2] as HeartRateState.Reading).bpm)
        assertEquals(listOf(FakeHeartRateBuds.START, FakeHeartRateBuds.STOP), buds.kinds())
    }

    @Test
    fun cancellingTheCollectorSendsExactlyOneStop(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        buds.onStart = { it.onPacket(FakeHeartRateBuds.ack()) }
        val states = CopyOnWriteArrayList<HeartRateState>()
        val job = launch { buds.stream.session(firmware).collect { states += it } }
        buds.started.await()
        job.cancelAndJoin()
        assertEquals(listOf(HeartRateState.Starting, HeartRateState.Acquiring), states.toList())
        assertEquals(listOf(FakeHeartRateBuds.START, FakeHeartRateBuds.STOP), buds.kinds())
    }

    @Test
    fun aDisconnectEndsTheSessionAsNotConnectedWithoutAStop(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        buds.onStart = { it.onPacket(FakeHeartRateBuds.ack()) }
        val session = async { buds.stream.session(firmware).toList() }
        buds.started.await()
        buds.stream.disconnected()
        assertEquals(
            listOf(
                HeartRateState.Starting,
                HeartRateState.Acquiring,
                HeartRateState.Unavailable(Reason.NOT_CONNECTED)
            ),
            session.await()
        )
        assertEquals(listOf(FakeHeartRateBuds.START), buds.kinds())
    }

    @Test
    fun aSecondConcurrentSessionIsInUse(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        buds.onStart = { it.onPacket(FakeHeartRateBuds.ack()) }
        val first = launch { buds.stream.session(firmware).collect {} }
        buds.started.await()
        assertEquals(
            listOf(HeartRateState.Unavailable(Reason.IN_USE)),
            buds.stream.session(firmware).toList()
        )
        first.cancelAndJoin()
        assertEquals(listOf(FakeHeartRateBuds.START, FakeHeartRateBuds.STOP), buds.kinds())
        assertEquals(HeartRateState.Starting, buds.stream.session(firmware).first())
    }

    @Test
    fun aFailedStartEndsAsNotConnectedWithoutAStop(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing).apply { connected = false }
        assertEquals(
            listOf(HeartRateState.Starting, HeartRateState.Unavailable(Reason.NOT_CONNECTED)),
            buds.stream.session(firmware).toList()
        )
        assertTrue(buds.sent.isEmpty())
    }

    @Test
    fun afterAResponseTheSessionOutlivesTheGiveUpTimeAndResendsTheStart(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        var acknowledged = false
        buds.onStart = {
            if (!acknowledged) {
                acknowledged = true
                it.onPacket(FakeHeartRateBuds.ack())
            }
        }
        val states = CopyOnWriteArrayList<HeartRateState>()
        val job = launch { buds.stream.session(firmware).collect { states += it } }
        delay(timing.giveUpMs + 500)
        assertTrue(job.isActive)
        job.cancelAndJoin()
        assertEquals(listOf(HeartRateState.Starting, HeartRateState.Acquiring), states.toList())
        val kinds = buds.kinds()
        assertTrue("starts: $kinds", kinds.count { it == FakeHeartRateBuds.START } >= 2)
        assertEquals(1, kinds.count { it == FakeHeartRateBuds.STOP })
        assertEquals(FakeHeartRateBuds.STOP, kinds.last())
    }

    @Test
    fun countsRejectedTailsButNotAcceptedReadings() {
        val buds = FakeHeartRateBuds(timing)
        buds.stream.onPacket(FakeHeartRateBuds.report(bpm = 169, confidence = 20))
        buds.stream.onPacket(FakeHeartRateBuds.report(status = "100080"))
        buds.stream.onPacket(FakeHeartRateBuds.report(status = "100080"))
        buds.stream.onPacket(FakeHeartRateBuds.report())
        buds.stream.onPacket(FakeHeartRateBuds.ack())
        assertEquals(mapOf(0x100000 to 1, 0x100080 to 2), buds.stream.rejectedTails)
    }

    @Test
    fun stopStaleSendsOneStopOnlyWhenNoSessionRuns(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing)
        assertTrue(buds.stream.stopStale(firmware))
        assertEquals(listOf(FakeHeartRateBuds.STOP), buds.kinds())
        val job = launch { buds.stream.session(firmware).collect {} }
        buds.started.await()
        assertFalse(buds.stream.stopStale(firmware))
        job.cancelAndJoin()
        assertEquals(
            listOf(FakeHeartRateBuds.STOP, FakeHeartRateBuds.START, FakeHeartRateBuds.STOP),
            buds.kinds()
        )
    }
}

/** Records what the phone sends and lets a test answer like the AirPods would. */
internal class FakeHeartRateBuds(timing: HeartRateStream.Timing) {
    val sent = CopyOnWriteArrayList<ByteArray>()
    val started = CompletableDeferred<Unit>()
    @Volatile var connected = true
    /** Runs inside send() after every start command, on the session's thread. */
    @Volatile var onStart: (HeartRateStream) -> Unit = {}

    val stream = HeartRateStream({ packet -> send(packet) }, timing)

    private fun send(packet: ByteArray): Boolean {
        if (!connected) return false
        sent += packet
        if (kind(packet) == START) {
            started.complete(Unit)
            onStart(stream)
        }
        return true
    }

    fun kinds(): List<String> = sent.map { kind(it) }

    companion object {
        const val FIRMWARE_9 = "9503472"
        const val START = "start"
        const val STOP = "stop"
        const val OTHER = "other"

        // SensorServiceSetting for service 0x54: setting 2, interval 1 s or 0.
        private val START_SETTING = "085410021a050140420f00".hexToByteArray()
        private val STOP_SETTING = "085410021a050100000000".hexToByteArray()

        fun kind(packet: ByteArray): String = when {
            packet.endsWith(START_SETTING) -> START
            packet.endsWith(STOP_SETTING) -> STOP
            else -> OTHER
        }

        /** Consecutive duplicates removed, so resends of one start count once. */
        fun collapse(kinds: List<String>): List<String> =
            kinds.fold(mutableListOf<String>()) { result, item ->
                if (result.lastOrNull() != item) result += item
                result
            }

        fun ack(service: Int = 0x14): ByteArray = frame(byteArrayOf(0x08, 0x05, 0x10, 0x01, 0x4a, 0x02, 0x08, service.toByte()))

        fun report(bpm: Int = 72, confidence: Int = 185, status: String = "100000"): ByteArray = frame(
            byteArrayOf(0x3a, 22, 0x08, 0x14, 0x1a, 18) +
                byteArrayOf(0, bpm.toByte(), confidence.toByte(), 4) + ByteArray(11) + status.hexToByteArray()
        )

        private fun frame(message: ByteArray) = "04000400170000001000".hexToByteArray() +
            byteArrayOf(message.size.toByte(), (message.size ushr 8).toByte()) + message

        private fun ByteArray.endsWith(suffix: ByteArray): Boolean =
            size >= suffix.size && copyOfRange(size - suffix.size, size).contentEquals(suffix)
    }
}
