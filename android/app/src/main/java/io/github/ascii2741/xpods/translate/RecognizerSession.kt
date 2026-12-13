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

package io.github.ascii2741.xpods.translate

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import io.github.ascii2741.xpods.audio.PcmSink
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "LiveTranslation"

/** Largest single pipe write; writes up to PIPE_BUF are atomic, so samples never split. */
private const val MAX_WRITE_BYTES = 4096

/** Linux fcntl command (F_LINUX_SPECIFIC_BASE + 7); not in OsConstants. */
private const val F_SETPIPE_SZ = 1031

/** Pipe capacity: 2 s of 16 kHz PCM16, whatever the kernel page size. */
private const val PIPE_CAPACITY = 64 * 1024

/**
 * Continuous speech recognition for Live Translation. Main thread only.
 *
 * Uses the on-device recognizer when the phone has one, otherwise the default recognizer asked to
 * stay offline. Without [audioFactory] the recognizer listens to the phone microphone. With it,
 * the recognizer reads 16 kHz mono PCM16 from a pipe (EXTRA_AUDIO_SOURCE) in a segmented session,
 * and [audioFactory] is called for a fresh read end on every (re)start. A recognizer that does not
 * support the extra silently listens to the phone microphone instead.
 *
 * Partial results go to [onPartial], final ones (segments or whole utterances) to [onFinal].
 * Listening restarts after each utterance, at the end of a segmented session, after silence
 * (ERROR_SPEECH_TIMEOUT) and after ERROR_NO_MATCH, until [stop]; restarts are at most one per
 * second. ERROR_RECOGNIZER_BUSY and ERROR_CLIENT get three quick retries, refilled by any result.
 * Any other error ends the session through [onError]. No callback runs after [stop].
 * Recognized text is never logged.
 */
class RecognizerSession(
    private val context: Context,
    private val languageTag: String,
    private val audioFactory: (() -> ParcelFileDescriptor)?,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (Int) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var onDevice = false
    private var running = false

    /** This process's copy of the read end handed to the recognizer; closed once it has its own. */
    private var readEnd: ParcelFileDescriptor? = null
    private var cycleStartedAt = 0L
    private var cycleEnded = true
    private var segmentsThisCycle = false

    /** Quick retries left after ERROR_RECOGNIZER_BUSY or ERROR_CLIENT; refilled by any result. */
    private var retries = MAX_RETRIES

    private val listener = object : RecognitionListener {
        // Any callback means the recognizer received the start request, pipe included.
        override fun onReadyForSpeech(params: Bundle?) {
            if (running) closeReadEnd()
        }

        override fun onBeginningOfSpeech() {
            if (running) closeReadEnd()
        }

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (!running) return
            closeReadEnd()
            retries = MAX_RETRIES
            firstResult(partialResults)?.let(onPartial)
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            if (!running) return
            closeReadEnd()
            retries = MAX_RETRIES
            segmentsThisCycle = true
            firstResult(segmentResults)?.let(onFinal)
        }

        override fun onResults(results: Bundle?) {
            if (!running) return
            closeReadEnd()
            retries = MAX_RETRIES
            // A segmented session already delivered its text segment by segment.
            if (!segmentsThisCycle) firstResult(results)?.let(onFinal)
            endCycle()
        }

        override fun onEndOfSegmentedSession() {
            if (running) endCycle()
        }

        override fun onError(error: Int) {
            if (!running) return
            closeReadEnd()
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> endCycle()
                // A restart can reach the service before it has let go of the last session.
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> retry(error)
                else -> fail(error)
            }
        }
    }

    fun start() {
        if (running) return
        handler.removeCallbacksAndMessages(null)
        releaseRecognizer()
        running = true
        retries = MAX_RETRIES
        val created = try {
            onDevice = isOnDevice(context)
            val instance = if (onDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            instance.setRecognitionListener(listener)
            instance
        } catch (e: RuntimeException) {
            Log.d(TAG, "recognizer unavailable: ${e.javaClass.simpleName}")
            null
        }
        if (created == null) {
            fail(SpeechRecognizer.ERROR_CLIENT)
            return
        }
        recognizer = created
        listen()
    }

    /** Ends recognition and releases the recognizer. Safe to call at any time and more than once. */
    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        releaseRecognizer()
    }

    /**
     * Asks the on-device recognizer to download [languageTag]; the system may show a prompt.
     * Keeps a recognizer until [stop]. Returns false when there is no on-device recognizer, this
     * session is listening, or the request could not be sent.
     */
    fun requestLanguageDownload(): Boolean {
        if (running || !isOnDevice(context)) return false
        return try {
            val target = recognizer ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { recognizer = it }
            onDevice = true
            target.triggerModelDownload(baseIntent())
            true
        } catch (e: RuntimeException) {
            Log.d(TAG, "language download not started: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun listen() {
        val active = recognizer ?: return
        if (!running) return
        closeReadEnd()
        val intent = baseIntent()
        val factory = audioFactory
        if (factory != null) {
            val source = try {
                factory()
            } catch (e: Exception) {
                Log.d(TAG, "audio pipe unavailable: ${e.javaClass.simpleName}")
                fail(SpeechRecognizer.ERROR_AUDIO)
                return
            }
            readEnd = source
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, source)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            // One session until the pipe closes, with results through onSegmentResults.
            intent.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
        }
        cycleStartedAt = SystemClock.elapsedRealtime()
        cycleEnded = false
        segmentsThisCycle = false
        try {
            active.startListening(intent)
        } catch (e: RuntimeException) {
            Log.d(TAG, "startListening failed: ${e.javaClass.simpleName}")
            fail(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    private fun baseIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        // Matters only for a recognizer that could go online; the on-device one never does.
        if (!onDevice) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }

    /** One listening cycle ended normally (results, end of session, silence, no match): listen again. */
    private fun endCycle() {
        if (!running || cycleEnded) return
        cycleEnded = true
        closeReadEnd()
        // At most one restart per second, so a recognizer that ends every cycle at once cannot spin.
        val elapsed = SystemClock.elapsedRealtime() - cycleStartedAt
        val delay = (MIN_CYCLE_MS - elapsed).coerceIn(RESTART_DELAY_MS, MIN_CYCLE_MS)
        handler.postDelayed({ if (running) listen() }, delay)
    }

    private fun retry(error: Int) {
        if (retries <= 0) {
            fail(error)
            return
        }
        retries--
        cycleEnded = true
        handler.postDelayed({ if (running) listen() }, RETRY_DELAY_MS)
    }

    /** Ends the session and reports [error] asynchronously, unless [stop] is called first. */
    private fun fail(error: Int) {
        running = false
        handler.removeCallbacksAndMessages(null)
        releaseRecognizer()
        // The error code only; never recognized text.
        Log.d(TAG, "recognition ended with error $error")
        handler.post { onError(error) }
    }

    private fun releaseRecognizer() {
        closeReadEnd()
        val current = recognizer ?: return
        recognizer = null
        try {
            current.cancel()
        } catch (_: RuntimeException) {
        }
        try {
            current.destroy()
        } catch (_: RuntimeException) {
        }
    }

    private fun closeReadEnd() {
        val current = readEnd ?: return
        readEnd = null
        closeQuietly(current)
    }

    private fun firstResult(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    companion object {
        /** Sample rate of the PCM16 mono audio [audioFactory] pipes must carry. */
        const val SAMPLE_RATE = 16_000

        private const val MIN_CYCLE_MS = 1_000L
        private const val RESTART_DELAY_MS = 100L
        private const val RETRY_DELAY_MS = 500L
        private const val MAX_RETRIES = 3

        /** True when the phone has any speech recognizer. */
        fun isAvailable(context: Context): Boolean = isOnDevice(context) || try {
            SpeechRecognizer.isRecognitionAvailable(context)
        } catch (_: RuntimeException) {
            false
        }

        /** True when speech can be recognized on this phone without a network service. */
        fun isOnDevice(context: Context): Boolean = try {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } catch (_: RuntimeException) {
            false
        }
    }
}

/**
 * Carries AirPods microphone PCM to a [RecognizerSession]: resamples it to 16 kHz with
 * [Pcm16Resampler] and writes little-endian PCM16 to the newest pipe from [open].
 *
 * [sink] runs on the capture thread; [open] and [close] may run on any thread. The write end is
 * non-blocking, so audio the recognizer does not take in time is dropped: a recognizer that stops
 * reading, or never reads because it ignores EXTRA_AUDIO_SOURCE, can never stall the capture.
 * [accepted] then stays at the pipe capacity, which is how the screen notices.
 */
internal class PcmPipe {
    private val lock = Any()
    private var writeEnd: ParcelFileDescriptor? = null // guarded by lock
    private var closed = false // guarded by lock

    // Capture thread only.
    private var resampler: Pcm16Resampler? = null
    private var resamplerRate = 0
    private var buffer = ByteArray(0)

    private val producedBytes = AtomicLong()
    private val acceptedBytes = AtomicLong()

    /** Bytes of 16 kHz audio made from the capture so far. */
    val produced: Long get() = producedBytes.get()

    /** Bytes the recognizer's pipes took so far. */
    val accepted: Long get() = acceptedBytes.get()

    val sink = PcmSink { data, sampleRate -> write(data, sampleRate) }

    /** A fresh pipe: returns the read end for the recognizer and retires the previous write end. */
    fun open(): ParcelFileDescriptor {
        val ends = ParcelFileDescriptor.createPipe()
        val read = ends[0]
        val write = ends[1]
        try {
            val descriptor = write.fileDescriptor
            val flags = Os.fcntlInt(descriptor, OsConstants.F_GETFL, 0)
            Os.fcntlInt(descriptor, OsConstants.F_SETFL, flags or OsConstants.O_NONBLOCK)
        } catch (e: ErrnoException) {
            closeQuietly(read)
            closeQuietly(write)
            throw IOException("Could not make the audio pipe non-blocking", e)
        }
        try {
            // Same capacity on 4 KiB and 16 KiB page kernels; the default then is 16 pages.
            Os.fcntlInt(write.fileDescriptor, F_SETPIPE_SZ, PIPE_CAPACITY)
        } catch (_: ErrnoException) {
            // Keep the default capacity.
        }
        var previous: ParcelFileDescriptor? = null
        val accepting = synchronized(lock) {
            if (!closed) {
                previous = writeEnd
                writeEnd = write
            }
            !closed
        }
        if (!accepting) {
            closeQuietly(read)
            closeQuietly(write)
            throw IOException("Audio pipe closed")
        }
        previous?.let { closeQuietly(it) }
        return read
    }

    /** Retires the current write end; later [open] calls fail. Safe to call more than once. */
    fun close() {
        val previous = synchronized(lock) {
            closed = true
            writeEnd.also { writeEnd = null }
        }
        previous?.let { closeQuietly(it) }
    }

    private fun write(data: ByteBuffer, sampleRate: Int) {
        if (sampleRate <= 0) return
        val converter = resampler?.takeIf { resamplerRate == sampleRate }
            ?: Pcm16Resampler(sampleRate, RecognizerSession.SAMPLE_RATE).also {
                resampler = it
                resamplerRate = sampleRate
            }
        val input = ShortArray(data.remaining() / 2)
        data.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer().get(input)
        val output = converter.process(input)
        if (output.isEmpty()) return
        val size = output.size * 2
        if (buffer.size < size) buffer = ByteArray(size)
        ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(output)
        producedBytes.addAndGet(size.toLong())
        var offset = 0
        while (offset < size) {
            val length = minOf(MAX_WRITE_BYTES, size - offset)
            if (!offer(offset, length)) return
            offset += length
        }
    }

    /** Writes buffer[offset, offset + length) to the current pipe. False when it was not taken. */
    private fun offer(offset: Int, length: Int): Boolean {
        synchronized(lock) {
            val target = writeEnd ?: return false
            return try {
                acceptedBytes.addAndGet(Os.write(target.fileDescriptor, buffer, offset, length).toLong())
                true
            } catch (e: ErrnoException) {
                // EAGAIN: the recognizer is not reading right now, so this audio is dropped. Anything
                // else (EPIPE once the recognizer closed its end) retires the pipe until the next open().
                if (e.errno != OsConstants.EAGAIN) {
                    writeEnd = null
                    closeQuietly(target)
                }
                false
            } catch (_: InterruptedIOException) {
                false
            }
        }
    }
}

private fun closeQuietly(descriptor: ParcelFileDescriptor) {
    try {
        descriptor.close()
    } catch (_: IOException) {
    }
}
