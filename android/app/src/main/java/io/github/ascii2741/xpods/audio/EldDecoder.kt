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

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.io.Closeable
import java.nio.ByteBuffer

/**
 * Synchronous decoder for the AirPods AAC-ELD stream. Run on an IO dispatcher.
 *
 * Decoder hiccups never throw: an access unit without a free input buffer is dropped, a final
 * drain that times out ends quietly, and output in an unexpected format is skipped and reported
 * through [formatMismatch]. Audio already written to [output] is never discarded.
 */
internal class EldDecoder(private val output: PcmSink) : Closeable {
    private val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val info = MediaCodec.BufferInfo()
    private var timestampUs = 0L

    /** Set when the decoder produced output that is not mono PCM16; that output was skipped. */
    @Volatile
    var formatMismatch = false

    init {
        try {
            // AudioSpecificConfig for the AirPods AAC-ELD stream. csd-0 `F8 E6 30 00` (AAC-ELD,
            // 48 kHz, mono, 480-sample frames) is authoritative; the rate and channel count passed
            // here are only hints and match it.
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 48_000, 1)
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectELD)
            format.setByteBuffer("csd-0", ByteBuffer.wrap(byteArrayOf(0xF8.toByte(), 0xE6.toByte(), 0x30, 0)))
            codec.configure(format, null, null, 0)
            codec.start()
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    fun decode(unit: ByteArray) {
        queue(unit, 0)
        // One 480-sample AAC-ELD access unit at 48 kHz per 10 ms.
        timestampUs += 10_000
        drain(finishing = false)
    }

    fun finish() {
        if (timestampUs == 0L) return
        queue(byteArrayOf(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(finishing = true)
    }

    private fun queue(unit: ByteArray, flags: Int) {
        var index = codec.dequeueInputBuffer(10_000)
        if (index < 0) {
            drain(finishing = false)
            index = codec.dequeueInputBuffer(100_000)
        }
        // The decoder is stuck for now: drop this access unit rather than the whole recording.
        if (index < 0) return
        checkNotNull(codec.getInputBuffer(index)).put(unit)
        codec.queueInputBuffer(index, 0, unit.size, timestampUs, flags)
    }

    private fun drain(finishing: Boolean) {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (finishing) 500_000 else 0)
            // While finishing, a timeout means the end-of-stream buffer is not coming; keep what we have.
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) return
            if (index < 0) continue
            try {
                if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    write(index)
                }
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
            } finally {
                codec.releaseOutputBuffer(index, false)
            }
        }
    }

    private fun write(index: Int) {
        val format = codec.getOutputFormat(index)
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE, 0)
        if (format.getInteger(MediaFormat.KEY_CHANNEL_COUNT, 0) != 1 || sampleRate <= 0) {
            formatMismatch = true
            return
        }
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT
        ) {
            formatMismatch = true
            return
        }
        val data = codec.getOutputBuffer(index) ?: return
        output.write(data, sampleRate)
    }

    override fun close() = codec.release()
}
