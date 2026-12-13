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

import android.util.Log
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * AACP microphone commands and access-unit framing.
 * The socket reader never waits on the decoder or the filesystem: when the consumer falls
 * behind, the oldest queued access units are dropped and counted in [droppedUnits].
 *
 * [log] receives debug lines about non-audio 0x58 frames (length and two header bytes only).
 */
class MicrophoneStream internal constructor(
    private val sendData: (ByteArray) -> Boolean,
    private val log: (String) -> Unit
) {
    constructor(sendData: (ByteArray) -> Boolean) : this(sendData, { Log.d(TAG, it) })

    companion object {
        const val OPCODE: Byte = 0x58
        internal const val CAPACITY = 256
        private const val TAG = "MicrophoneStream"
        private val START = byteArrayOf(
            OPCODE, 0, 0, 0, 9, 0, 0, 1, 0x82.toByte(), 0, 0, 0, 4, 0x96.toByte(), 0
        )
        private val STOP = byteArrayOf(OPCODE, 0, 0, 0, 2, 0, 3, 1)
        private val AUDIO_PREFIX = byteArrayOf(4, 0, 4, 0, OPCODE, 0, 1, 0)

        internal fun parseFrames(packet: ByteArray): List<ByteArray> {
            if (packet.size < 22 || AUDIO_PREFIX.indices.any { packet[it] != AUDIO_PREFIX[it] }) {
                return emptyList()
            }
            val frames = mutableListOf<ByteArray>()
            var offset = 22
            while (offset + 5 <= packet.size) {
                // Each access unit has a 32-bit timestamp followed by its unsigned length.
                val size = packet[offset + 4].toInt() and 0xff
                offset += 5
                if (offset + size > packet.size) break
                if (size > 0) frames += packet.copyOfRange(offset, offset + size)
                offset += size
            }
            return frames
        }
    }

    private val active = AtomicReference<Channel<ByteArray>?>()
    private val dropped = AtomicInteger()

    /** Access units dropped because the consumer fell behind, since the current or last capture began. */
    val droppedUnits: Int get() = dropped.get()

    fun onPacket(packet: ByteArray) {
        val units = parseFrames(packet)
        if (units.isEmpty()) {
            // Acknowledgments and other control frames on the microphone opcode. Structure only.
            if (packet.size >= 8) {
                log("mic control frame len=${packet.size} b6=0x%02X b7=0x%02X".format(packet[6], packet[7]))
            }
            return
        }
        val frames = active.get() ?: return
        for (unit in units) {
            if (!offer(frames, unit)) break
        }
    }

    /** Queues [unit], dropping the oldest queued unit when full. Returns false once the session closed. */
    private fun offer(frames: Channel<ByteArray>, unit: ByteArray): Boolean {
        val first = frames.trySend(unit)
        if (first.isSuccess) return true
        if (first.isClosed) return false
        // Full: drop the oldest unit so the newest audio is kept. Only the socket reader sends.
        if (frames.tryReceive().isSuccess) dropped.incrementAndGet()
        val second = frames.trySend(unit)
        if (second.isClosed) return false
        if (second.isFailure) dropped.incrementAndGet()
        return true
    }

    fun disconnected() {
        active.getAndSet(null)?.close()
    }

    internal suspend fun capture(stop: Deferred<Unit>, consume: (ByteArray) -> Unit) {
        val frames = Channel<ByteArray>(CAPACITY)
        check(active.compareAndSet(null, frames)) { "Microphone already in use" }
        dropped.set(0)
        val stopHandler = stop.invokeOnCompletion { frames.close() }
        var started = false
        try {
            currentCoroutineContext().ensureActive()
            if (stop.isCompleted) return
            started = sendData(START)
            if (!started) throw IOException("Microphone stream unavailable")
            while (!stop.isCompleted) {
                val result = withTimeoutOrNull(5_000) { frames.receiveCatching() } ?: break
                result.exceptionOrNull()?.let { throw it }
                consume(result.getOrNull() ?: break)
            }
        } finally {
            stopHandler.dispose()
            frames.cancel()
            if (active.compareAndSet(frames, null) && started) sendData(STOP)
        }
    }
}
