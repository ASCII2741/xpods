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

package io.github.ascii2741.xpods.announce

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log

private const val TAG = "Announcer"

/** Longest wait for the text-to-speech engine to start. */
private const val INIT_TIMEOUT_MS = 10_000L

/** Speech watchdog: base plus a generous allowance per char (300 chars give about 51 s). */
private const val SPEECH_BASE_MS = 15_000L
private const val SPEECH_PER_CHAR_MS = 120L

/** The engine is released after this long without announcements. */
private const val IDLE_RELEASE_MS = 60_000L

/**
 * Speaks one announcement at a time with the default text-to-speech engine (created on first
 * use), under transient ducking audio focus. Nothing is spoken unless the sound would go to a
 * Bluetooth headset, so notification content never plays through the phone speaker; nothing is
 * spoken during a call. When Android refuses audio focus (for example the Android 17 background
 * audio hardening after a boot start) the announcement is skipped with `announce skipped: focus`.
 *
 * Main thread only. The callback of [speak] always runs later on the main thread, exactly once:
 * true when the text was spoken to the end. The text is never logged.
 */
internal class Announcer(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audioManager: AudioManager? = appContext.getSystemService(AudioManager::class.java)
    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private var engine: TextToSpeech? = null
    private var engineReady = false

    /** Bumped whenever the engine is released, so a late init callback of an old engine is ignored. */
    private var generation = 0
    private var utteranceCounter = 0
    private var shutDown = false

    /** Waiting for the engine to start. */
    private var waiting: Request? = null

    /** Being spoken. */
    private var speaking: Request? = null

    private val releaseIdle = Runnable {
        if (waiting == null && speaking == null) releaseEngine()
    }

    private inner class Request(val text: String, val onDone: (Boolean) -> Unit) {
        val utteranceId = "xpods-announce-${++utteranceCounter}"
        var focus: AudioFocusRequest? = null
        var finished = false
        val watchdog = Runnable {
            if (finished) return@Runnable
            Log.w(TAG, "announce skipped: tts timeout")
            // The engine never started or stopped answering: build a fresh one next time.
            releaseEngine()
            finish(this@Request, false)
        }
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            main.post { onUtteranceEnded(utteranceId, true) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            main.post { onUtteranceEnded(utteranceId, false) }
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            main.post { onUtteranceEnded(utteranceId, false) }
        }
    }

    /** Speaks [text] unless another announcement is in progress; see the class comment. */
    fun speak(text: String, onDone: (Boolean) -> Unit) {
        val request = Request(text, onDone)
        if (shutDown) {
            finish(request, false)
            return
        }
        if (waiting != null || speaking != null) {
            Log.i(TAG, "announce skipped: busy")
            finish(request, false)
            return
        }
        main.removeCallbacks(releaseIdle)
        if (engine != null && engineReady) {
            start(request)
            return
        }
        waiting = request
        main.postDelayed(request.watchdog, INIT_TIMEOUT_MS)
        if (engine == null) createEngine()
    }

    /** Stops speaking and releases the engine. Pending callbacks get false. */
    fun shutdown() {
        if (shutDown) return
        shutDown = true
        main.removeCallbacks(releaseIdle)
        waiting?.let { finish(it, false) }
        speaking?.let { finish(it, false) }
        releaseEngine()
    }

    private fun createEngine() {
        val created = ++generation
        engineReady = false
        val tts = try {
            TextToSpeech(appContext) { status -> main.post { onEngineInit(created, status) } }
        } catch (e: RuntimeException) {
            Log.w(TAG, "announce skipped: tts ${e.javaClass.simpleName}")
            null
        }
        engine = tts
        if (tts == null) {
            waiting?.let { finish(it, false) }
            return
        }
        tts.setOnUtteranceProgressListener(progress)
    }

    private fun onEngineInit(created: Int, status: Int) {
        if (created != generation) return
        val tts = engine ?: return
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "announce skipped: tts init")
            releaseEngine()
            waiting?.let { finish(it, false) }
            return
        }
        engineReady = true
        tts.setAudioAttributes(attributes)
        val request = waiting
        if (request == null) {
            scheduleIdleRelease()
            return
        }
        waiting = null
        main.removeCallbacks(request.watchdog)
        start(request)
    }

    private fun start(request: Request) {
        val tts = engine
        val audio = audioManager
        if (tts == null || audio == null) {
            Log.w(TAG, "announce skipped: tts")
            finish(request, false)
            return
        }
        if (audio.mode != AudioManager.MODE_NORMAL) {
            Log.i(TAG, "announce skipped: call")
            finish(request, false)
            return
        }
        if (!routedToHeadset(audio)) {
            Log.i(TAG, "announce skipped: route")
            finish(request, false)
            return
        }
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ change -> onFocusChange(request, change) }, main)
            .build()
        val granted = try {
            audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (e: RuntimeException) {
            false
        }
        if (!granted) {
            Log.i(TAG, "announce skipped: focus")
            finish(request, false)
            return
        }
        request.focus = focus
        speaking = request
        val queued = try {
            tts.speak(request.text, TextToSpeech.QUEUE_FLUSH, null, request.utteranceId) == TextToSpeech.SUCCESS
        } catch (e: RuntimeException) {
            false
        }
        if (!queued) {
            Log.w(TAG, "announce skipped: tts")
            // A dead engine keeps failing; the next announcement starts a new one.
            releaseEngine()
            finish(request, false)
            return
        }
        main.postDelayed(request.watchdog, SPEECH_BASE_MS + SPEECH_PER_CHAR_MS * request.text.length)
    }

    /** The current route for assistant speech, as Android would play it now. */
    private fun routedToHeadset(audio: AudioManager): Boolean {
        val devices = try {
            audio.getAudioDevicesForAttributes(attributes)
        } catch (e: RuntimeException) {
            return false
        }
        return devices.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
    }

    private fun onFocusChange(request: Request, change: Int) {
        // A call or another app taking focus for good ends the announcement; ducking does not.
        if (change != AudioManager.AUDIOFOCUS_LOSS && change != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) return
        if (speaking !== request || request.finished) return
        runCatching { engine?.stop() }
        finish(request, false)
    }

    private fun onUtteranceEnded(utteranceId: String?, completed: Boolean) {
        val request = speaking ?: return
        if (request.utteranceId != utteranceId) return
        finish(request, completed)
    }

    private fun finish(request: Request, success: Boolean) {
        if (request.finished) return
        request.finished = true
        main.removeCallbacks(request.watchdog)
        request.focus?.let { focus -> runCatching { audioManager?.abandonAudioFocusRequest(focus) } }
        request.focus = null
        if (speaking === request) speaking = null
        if (waiting === request) waiting = null
        if (!shutDown) scheduleIdleRelease()
        main.post {
            try {
                request.onDone(success)
            } catch (e: RuntimeException) {
                Log.w(TAG, "announce callback failed: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun scheduleIdleRelease() {
        main.removeCallbacks(releaseIdle)
        main.postDelayed(releaseIdle, IDLE_RELEASE_MS)
    }

    private fun releaseEngine() {
        generation++
        engineReady = false
        val tts = engine ?: return
        engine = null
        runCatching { tts.stop() }
        runCatching { tts.shutdown() }
    }
}
