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

package io.github.ascii2741.xpods.find

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A rising find tone played through the connected AirPods over A2DP. This is not Apple's
 * "Play Sound": no protocol command is involved, so it works only while the AirPods are
 * connected to this phone as the media output, and at the current media volume.
 */
object FindMyTone {
    enum class Side { BOTH, LEFT, RIGHT }

    /** Returned by [start] when nothing plays (no A2DP output or no audio track). */
    object Unavailable : AutoCloseable {
        override fun close() = Unit
    }

    private const val TAG = "FindMyTone"

    /**
     * Starts the tone on [side] and returns its handle; close() stops it at once and releases the
     * track. Returns [Unavailable] when no A2DP output exists or the track cannot be created.
     * [onEnded] runs once on the main thread when the tone stops by itself (the output left the
     * AirPods, a write failed, or [TonePattern.MAX_PLAY_MS] passed); never after close().
     */
    fun start(context: Context, side: Side, onEnded: () -> Unit = {}): AutoCloseable {
        val audio = context.getSystemService(AudioManager::class.java)
        val output = audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        if (output == null) {
            Log.i(TAG, "No A2DP output; tone not started")
            return Unavailable
        }
        val track = try {
            val frameBytes = TonePattern.CHANNELS * 2
            val minimum = AudioTrack.getMinBufferSize(
                TonePattern.SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT
            )
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(TonePattern.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minimum, 2 * TonePattern.CHUNK_FRAMES * frameBytes))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "Audio track unavailable: ${e.javaClass.simpleName}")
            return Unavailable
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            Log.w(TAG, "Audio track not initialized")
            track.release()
            return Unavailable
        }
        if (!track.setPreferredDevice(output)) Log.w(TAG, "Preferred A2DP output refused")
        return Playback(track, side, context.mainExecutor, onEnded).also { it.start() }
    }

    /**
     * Owns the track. A daemon thread writes the tone and is the only thread that releases the
     * track, so release never races a blocking write; close() only pauses and flushes, which
     * silences the output at once and wakes the writer.
     */
    private class Playback(
        private val track: AudioTrack,
        private val side: Side,
        private val mainExecutor: Executor,
        private val onEnded: () -> Unit
    ) : AutoCloseable {
        private val closed = AtomicBoolean(false)
        private val thread = Thread({ writeLoop() }, TAG).apply { isDaemon = true }

        fun start() = thread.start()

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching {
                track.pause()
                track.flush()
            }
        }

        private fun writeLoop() {
            var endedByItself = false
            try {
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
                if (closed.get()) return
                track.play()
                val chunk = ShortArray(TonePattern.CHUNK_FRAMES * TonePattern.CHANNELS)
                var frame = 0L
                var offRouteFrames = 0
                var idleWrites = 0
                while (!closed.get()) {
                    if (frame >= TonePattern.MAX_PLAY_FRAMES) {
                        Log.i(TAG, "Tone reached its time limit")
                        endedByItself = true
                        break
                    }
                    TonePattern.fill(chunk, frame, side)
                    var offset = 0
                    while (offset < chunk.size && !closed.get()) {
                        val written = track.write(chunk, offset, chunk.size - offset)
                        when {
                            written > 0 -> {
                                offset += written
                                idleWrites = 0
                            }
                            written == 0 -> {
                                // Interrupted without close(); give up if it keeps happening.
                                if (++idleWrites > MAX_IDLE_WRITES) throw IllegalStateException("track stalled")
                                Thread.sleep(IDLE_SLEEP_MS)
                            }
                            else -> throw IllegalStateException("write error $written")
                        }
                    }
                    frame += TonePattern.CHUNK_FRAMES

                    // A preferred device is only a hint: stop rather than ring the phone speaker
                    // once the output has moved off the AirPods for a while.
                    val routed = track.routedDevice
                    offRouteFrames = if (routed != null && routed.type != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
                        offRouteFrames + TonePattern.CHUNK_FRAMES
                    } else 0
                    if (offRouteFrames >= OFF_ROUTE_LIMIT_FRAMES) {
                        Log.i(TAG, "Output left the AirPods; tone stopped")
                        endedByItself = true
                        break
                    }
                }
            } catch (_: InterruptedException) {
                endedByItself = true
            } catch (e: Exception) {
                if (!closed.get()) Log.w(TAG, "Tone failed: ${e.javaClass.simpleName}")
                endedByItself = true
            } finally {
                runCatching { track.stop() }
                track.release()
                // compareAndSet: exactly one of close() and a self-stop wins, so onEnded never
                // runs after the caller closed the handle.
                if (endedByItself && closed.compareAndSet(false, true)) {
                    mainExecutor.execute { onEnded() }
                }
            }
        }

        private companion object {
            const val MAX_IDLE_WRITES = 100
            const val IDLE_SLEEP_MS = 20L
            const val OFF_ROUTE_LIMIT_FRAMES = TonePattern.SAMPLE_RATE // one second
        }
    }
}

/**
 * The find tone as 16-bit interleaved stereo PCM at 44.1 kHz: 200 ms beeps alternating between
 * 1 kHz and 2 kHz with 50 ms gaps, fading in from 5 % to full scale over the first 10 s.
 * The unused channel is silent for [FindMyTone.Side.LEFT] and [FindMyTone.Side.RIGHT]. Pure.
 */
internal object TonePattern {
    const val SAMPLE_RATE = 44_100
    const val CHANNELS = 2

    /** 50 ms per write keeps the writer responsive to close(). */
    const val CHUNK_FRAMES = SAMPLE_RATE / 20

    const val START_GAIN = 0.05f
    const val RAMP_MS = 10_000L
    const val BEEP_MS = 200
    const val GAP_MS = 50
    const val LOW_HZ = 1_000
    const val HIGH_HZ = 2_000

    /** Safety stop so a forgotten tone does not play for ever. */
    const val MAX_PLAY_MS = 3 * 60_000L
    const val MAX_PLAY_FRAMES = MAX_PLAY_MS * SAMPLE_RATE / 1000

    private const val RAMP_FRAMES = RAMP_MS * SAMPLE_RATE / 1000
    private const val BEEP_FRAMES = BEEP_MS * SAMPLE_RATE / 1000
    private const val PERIOD_FRAMES = (BEEP_MS + GAP_MS) * SAMPLE_RATE / 1000

    /** 5 ms fade at both ends of each beep avoids clicks. */
    private const val EDGE_FRAMES = 5 * SAMPLE_RATE / 1000

    /** Overall loudness at [frame]: [START_GAIN] rising linearly to 1 over [RAMP_MS]. */
    fun gain(frame: Long): Float =
        START_GAIN + (1f - START_GAIN) * min(1f, frame.toFloat() / RAMP_FRAMES)

    /** Beep frequency at [frame], or null inside a gap. */
    fun frequency(frame: Long): Int? {
        val position = (frame % PERIOD_FRAMES).toInt()
        if (position >= BEEP_FRAMES) return null
        return if ((frame / PERIOD_FRAMES) % 2 == 0L) LOW_HZ else HIGH_HZ
    }

    /** One 16-bit sample of the mono tone at [frame]. */
    fun sample(frame: Long): Short {
        val hz = frequency(frame) ?: return 0
        val position = (frame % PERIOD_FRAMES).toInt()
        val edge = min(1f, min(position, BEEP_FRAMES - 1 - position).toFloat() / EDGE_FRAMES)
        val phase = 2.0 * PI * hz * (frame.toDouble() / SAMPLE_RATE)
        val value = sin(phase) * gain(frame) * edge * Short.MAX_VALUE
        return value.roundToInt().coerceIn(-Short.MAX_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    /** Fills [buffer] (interleaved left, right) with the frames starting at [startFrame]. */
    fun fill(buffer: ShortArray, startFrame: Long, side: FindMyTone.Side) {
        val silent: Short = 0
        val frames = buffer.size / CHANNELS
        for (i in 0 until frames) {
            val value = sample(startFrame + i)
            buffer[i * CHANNELS] = if (side == FindMyTone.Side.RIGHT) silent else value
            buffer[i * CHANNELS + 1] = if (side == FindMyTone.Side.LEFT) silent else value
        }
    }
}
