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

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface HeartRateState {
    data object Idle : HeartRateState
    data object Starting : HeartRateState
    data object Acquiring : HeartRateState
    data class Reading(val bpm: Int, val atMillis: Long) : HeartRateState
    data class Unavailable(val reason: Reason) : HeartRateState {
        enum class Reason { NOT_CONNECTED, NO_RESPONSE, IN_USE }
    }
}

/**
 * The heart-rate sensor of the connected AirPods. One session at a time owns it; share a session
 * through [HeartRateHub]. No samples are kept after a session. Never log the readings.
 */
internal class HeartRateStream(
    private val send: (ByteArray) -> Boolean,
    private val timing: Timing = Timing(),
    private val clock: () -> Long = System::currentTimeMillis
) {
    data class Timing(
        val retryMs: Long = 10_000,
        val giveUpMs: Long = 60_000,
        val gapMs: Long = 5_000,
        val reviveMs: Long = 30_000
    )

    private val mutex = Mutex()
    private val events = AtomicReference<Channel<HeartRateProtocol.Event>?>()
    private val sequence = AtomicInteger()
    private val rejected = ConcurrentHashMap<Int, Int>()

    /** Status tails of rejected reports and how often each was seen. Never holds heart rates. */
    val rejectedTails: Map<Int, Int> get() = HashMap(rejected)

    fun onPacket(packet: ByteArray) {
        val event = HeartRateProtocol.parse(packet) ?: return
        if (event is HeartRateProtocol.Event.Rejected &&
            (rejected.size < MAX_REJECTED_TAILS || rejected.containsKey(event.tail))
        ) {
            rejected.merge(event.tail, 1) { old, one -> old + one }
        }
        events.get()?.trySend(event)
    }

    /** Ends the active session with NOT_CONNECTED. No stop command: the socket is gone. */
    fun disconnected() {
        events.getAndSet(null)?.close()
    }

    /**
     * Cold flow. Emits Starting first. Ends with Unavailable only on disconnect, send failure,
     * IN_USE, or no ACK/sample within giveUpMs of the start. Cancelling sends the stop command.
     * Collect on an IO dispatcher: it writes to the socket.
     */
    fun session(firmware: String?): Flow<HeartRateState> = flow {
        val service = HeartRateProtocol.commandService(firmware)
        val channel = Channel<HeartRateProtocol.Event>(Channel.UNLIMITED)
        if (!mutex.tryLock()) {
            emit(HeartRateState.Unavailable(HeartRateState.Unavailable.Reason.IN_USE))
            return@flow
        }
        var started = false
        try {
            // Listen before the start goes out: the ACK can arrive within 10 ms.
            events.set(channel)
            emit(HeartRateState.Starting)
            started = send(HeartRateProtocol.createPacket(service, true, nextSequence()))
            if (!started) {
                emit(HeartRateState.Unavailable(HeartRateState.Unavailable.Reason.NOT_CONNECTED))
                return@flow
            }
            val logic = HeartRateSessionLogic(timing, clock())
            var timeout = logic.initialTimeoutMs
            while (true) {
                val result = withTimeoutOrNull(timeout) { channel.receiveCatching() }
                val step = if (result == null) {
                    logic.onTimeout(clock())
                } else {
                    // Only disconnected() closes the channel while the session runs.
                    val event = result.getOrNull() ?: run {
                        emit(HeartRateState.Unavailable(HeartRateState.Unavailable.Reason.NOT_CONNECTED))
                        return@flow
                    }
                    logic.onEvent(event, clock())
                }
                step.emit?.let { emit(it) }
                if (step.finished) return@flow
                if (step.resendStart &&
                    !send(HeartRateProtocol.createPacket(service, true, nextSequence()))
                ) {
                    emit(HeartRateState.Unavailable(HeartRateState.Unavailable.Reason.NOT_CONNECTED))
                    return@flow
                }
                timeout = step.nextTimeoutMs
            }
        } finally {
            channel.close()
            // After a disconnect the socket may belong to a different pair of AirPods.
            if (events.compareAndSet(channel, null) && started) {
                runCatching { send(HeartRateProtocol.createStopPacket(service, nextSequence())) }
            }
            mutex.unlock()
        }
    }

    /** Sends one disable command when no session is active, e.g. after a crash mid-session. */
    fun stopStale(firmware: String?): Boolean {
        if (mutex.isLocked) return false
        val service = HeartRateProtocol.commandService(firmware)
        return send(HeartRateProtocol.createStopPacket(service, nextSequence()))
    }

    private fun nextSequence(): Int = sequence.getAndIncrement() and Int.MAX_VALUE

    private companion object {
        const val MAX_REJECTED_TAILS = 64
    }
}
