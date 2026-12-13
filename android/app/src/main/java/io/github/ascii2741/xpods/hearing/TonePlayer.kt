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

package io.github.ascii2741.xpods.hearing

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import android.util.Log
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plays hearing-check tones in one ear through the AirPods (A2DP).
 *
 * A tone is three bursts of a sine with 20 ms raised-cosine ramps (300 ms bursts and 150 ms gaps
 * for the default 1200 ms), as 16-bit stereo PCM at 44.1 kHz with the other channel silent. The
 * peak amplitude is 10^(levelDb / 20) of full scale, so levels are relative to this phone at the
 * current media volume, not calibrated hearing levels. Spatial audio is turned off for the track
 * so the tone stays in the selected ear.
 *
 * [play] blocks until the tone has been played, so call it off the main thread. [stop] and
 * [release] may be called from any thread; they silence the tone at once.
 */
class TonePlayer(context: Context, preferredAddress: String? = null) {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val address = preferredAddress?.takeIf { it.isNotBlank() }
    private val lock = Any()
    private var current: AudioTrack? = null
    private var released = false

    /**
     * Plays one tone and returns true when it was played to the end on a Bluetooth A2DP output.
     * Returns false when there is no A2DP output, the track cannot be created, the tone was cut by
     * [stop], [release] or a thread interrupt, or it did not finish in time. Never throws for
     * playback failures.
     */
    fun play(frequencyHz: Int, levelDb: Int, rightEar: Boolean, durationMs: Int = DEFAULT_DURATION_MS): Boolean {
        val output = findOutput(audio, address) ?: return false
        val pcm = synthesize(frequencyHz, levelDb, rightEar, durationMs)
        // Done once only the trailing silence is left, so a head position that stops a little
        // short of the end on some devices neither fails the tone nor cuts a burst.
        val audibleFrames = pcm.size / CHANNELS - frames(TAIL_MS)
        val track = synchronized(lock) {
            if (released) return false
            current?.let { silence(it) }
            createTrack(pcm.size * BYTES_PER_SAMPLE)?.also { current = it }
        } ?: return false
        try {
            if (track.write(pcm, 0, pcm.size) != pcm.size) return false
            if (!track.setPreferredDevice(output)) Log.w(TAG, "Preferred output refused")
            synchronized(lock) {
                // stop() or release() came in while the data was copied.
                if (current !== track) return false
                track.play()
            }
            val deadline = SystemClock.elapsedRealtime() + LEAD_IN_MS + durationMs + END_SLACK_MS
            while (track.playbackHeadPosition < audibleFrames) {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) return false
                if (SystemClock.elapsedRealtime() > deadline) {
                    Log.w(TAG, "Tone did not finish in time")
                    return false
                }
                Thread.sleep(POLL_MS)
            }
            val routed = track.routedDevice
            return routed == null || routed.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return false
        } catch (e: RuntimeException) {
            Log.w(TAG, "Tone failed: ${e.javaClass.simpleName}")
            return false
        } finally {
            synchronized(lock) { if (current === track) current = null }
            runCatching { track.stop() }
            track.release()
        }
    }

    /** Cuts the tone that is playing, if any. Later tones still play. */
    fun stop() {
        synchronized(lock) {
            current?.let { silence(it) }
            current = null
        }
    }

    /** Cuts the tone that is playing and refuses every later [play]. */
    fun release() {
        synchronized(lock) {
            released = true
            current?.let { silence(it) }
            current = null
        }
    }

    /** Only the thread inside [play] releases its track; this just silences it and ends its wait. */
    private fun silence(track: AudioTrack) {
        runCatching { track.pause() }
    }

    private fun createTrack(sizeInBytes: Int): AudioTrack? = try {
        val track = AudioTrack.Builder()
            .setAudioAttributes(ATTRIBUTES)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(sizeInBytes)
            .build()
        if (track.state == AudioTrack.STATE_UNINITIALIZED) {
            track.release()
            Log.w(TAG, "Tone track not initialized")
            null
        } else track
    } catch (e: Exception) {
        Log.w(TAG, "Tone track unavailable: ${e.javaClass.simpleName}")
        null
    }

    companion object {
        private const val TAG = "HearingCheckTone"

        const val SAMPLE_RATE = 44_100
        const val DEFAULT_DURATION_MS = 1_200

        private const val CHANNELS = 2
        private const val BYTES_PER_SAMPLE = 2
        private const val BURSTS = 3
        private const val RAMP_MS = 20

        /** Silence before the first burst, so a Bluetooth stream waking from standby does not clip it. */
        const val LEAD_IN_MS = 250

        /** Silence after the last burst; stopping the track inside it is inaudible. */
        const val TAIL_MS = 100

        /** Extra time allowed for the output to start before a tone counts as failed. */
        private const val END_SLACK_MS = 3_000
        private const val POLL_MS = 20L

        /** Media usage with spatialization off; also used for the check's audio focus request. */
        val ATTRIBUTES: AudioAttributes by lazy {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setSpatializationBehavior(AudioAttributes.SPATIALIZATION_BEHAVIOR_NEVER)
                .build()
        }

        /** The AirPods' A2DP output: the one with [address] when it is listed, else any A2DP output. */
        fun findOutput(audio: AudioManager?, address: String? = null): AudioDeviceInfo? {
            val outputs = audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                ?: return null
            return outputs.firstOrNull { address != null && it.address.equals(address, ignoreCase = true) }
                ?: outputs.firstOrNull()
        }

        /**
         * Interleaved stereo PCM (left, right) for one tone: [LEAD_IN_MS] of silence, three bursts
         * of durationMs / 4 separated by gaps of durationMs / 8, then [TAIL_MS] of silence. Only
         * the selected channel carries signal; the other stays exactly zero. Triangular dither of
         * +-1 LSB inside the bursts keeps the quietest tones free of quantisation harmonics.
         * Pure apart from [random].
         */
        internal fun synthesize(
            frequencyHz: Int,
            levelDb: Int,
            rightEar: Boolean,
            durationMs: Int = DEFAULT_DURATION_MS,
            random: Random = Random.Default
        ): ShortArray {
            require(frequencyHz in 20..20_000) { "frequency out of range: $frequencyHz" }
            require(durationMs > 0) { "duration must be positive: $durationMs" }
            val burst = frames(durationMs / 4)
            val gap = frames(durationMs / 8)
            val lead = frames(LEAD_IN_MS)
            val ramp = min(frames(RAMP_MS), burst / 2).coerceAtLeast(1)
            val total = lead + BURSTS * burst + (BURSTS - 1) * gap + frames(TAIL_MS)
            val pcm = ShortArray(total * CHANNELS)
            val peak = 10.0.pow(levelDb.coerceAtMost(0) / 20.0) * Short.MAX_VALUE
            val step = 2.0 * PI * frequencyHz / SAMPLE_RATE
            val channel = if (rightEar) 1 else 0
            val limit = Short.MAX_VALUE.toInt()
            for (b in 0 until BURSTS) {
                val start = lead + b * (burst + gap)
                for (i in 0 until burst) {
                    val edge = min(i, burst - 1 - i)
                    val envelope = if (edge < ramp) 0.5 - 0.5 * cos(PI * edge / ramp) else 1.0
                    val dither = random.nextDouble() - random.nextDouble()
                    val value = (peak * envelope * sin(step * i) + dither).roundToInt()
                    pcm[(start + i) * CHANNELS + channel] = value.coerceIn(-limit, limit).toShort()
                }
            }
            return pcm
        }

        private fun frames(ms: Int): Int = (ms.toLong() * SAMPLE_RATE / 1000).toInt()
    }
}
