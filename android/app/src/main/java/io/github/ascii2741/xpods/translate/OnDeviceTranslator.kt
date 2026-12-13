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
import android.icu.util.ULocale
import android.media.AudioAttributes
import android.os.CancellationSignal
import android.speech.tts.TextToSpeech
import android.view.translation.TranslationCapability
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationResponse
import android.view.translation.TranslationResponseValue
import android.view.translation.TranslationSpec
import android.view.translation.Translator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/** Callbacks run on the binder thread that delivers them; they only resume a continuation. */
private val DIRECT = Executor { it.run() }

/** Longest wait for the translation service to create a translator or answer a request. */
private const val SERVICE_TIMEOUT_MS = 10_000L

/** Runs [block]; any failure except cancellation gives null. */
private inline fun <T> guarded(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/**
 * On-device text translation through the platform TranslationManager (API 31). On phones whose
 * translation service reports no language pairs, [capabilities] is empty and Live Translation
 * shows a transcript only. Every platform call is guarded: a failure gives an empty list or null.
 * Text is never logged.
 */
class OnDeviceTranslator(context: Context) : AutoCloseable {
    private val manager: TranslationManager? = try {
        context.getSystemService(TranslationManager::class.java)
    } catch (_: RuntimeException) {
        null
    }

    /** Serializes translations, so they finish in the order they were asked for. */
    private val mutex = Mutex()
    private var translator: Translator? = null // guarded by mutex
    private var translatorPair: Pair<String, String>? = null // guarded by mutex

    @Volatile
    private var closed = false

    /**
     * (source, target) BCP-47 tag pairs the on-device service can translate text between, sorted.
     * Pairs the service reports as not available are left out. Empty on failure.
     */
    suspend fun capabilities(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val service = manager ?: return@withContext emptyList()
        guarded {
            // @WorkerThread: this call blocks on the translation service.
            service.getOnDeviceTranslationCapabilities(TranslationSpec.DATA_FORMAT_TEXT, TranslationSpec.DATA_FORMAT_TEXT)
                .filter { it.state != TranslationCapability.STATE_NOT_AVAILABLE }
                .map { it.sourceSpec.locale.toLanguageTag() to it.targetSpec.locale.toLanguageTag() }
                .filter { (source, target) -> isUsable(source) && isUsable(target) && source != target }
                .distinct()
                .sortedWith(compareBy<Pair<String, String>>({ it.first }, { it.second }))
        } ?: emptyList()
    }

    /** [text] translated from [source] to [target] (BCP-47 tags), or null when that failed. */
    suspend fun translate(text: String, source: String, target: String): String? {
        if (text.isBlank()) return null
        try {
            return mutex.withLock {
                if (closed) return@withLock null
                guarded {
                    val active = translatorFor(source, target) ?: return@guarded null
                    withTimeoutOrNull(SERVICE_TIMEOUT_MS) { request(active, text) }
                }
            }
        } finally {
            // close() could not take the lock while this translation held it, so the release is
            // done here, after the lock is free: also when the caller was cancelled (the screen
            // was left mid-request), which otherwise leaves the service's translator alive.
            if (closed) close()
        }
    }

    /**
     * Destroys the cached translator; a translation still running finishes first and then
     * releases it. Idempotent.
     */
    override fun close() {
        closed = true
        if (mutex.tryLock()) {
            try {
                release()
            } finally {
                mutex.unlock()
            }
        }
    }

    /** One translator is kept for the last pair; a new pair replaces it. Call with [mutex] held. */
    private suspend fun translatorFor(source: String, target: String): Translator? {
        val pair = source to target
        val current = translator
        if (current != null && translatorPair == pair && !current.isDestroyed) return current
        release()
        val service = manager ?: return null
        val created = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { create(service, source, target) } ?: return null
        translator = created
        translatorPair = pair
        return created
    }

    private suspend fun create(service: TranslationManager, source: String, target: String): Translator? =
        suspendCancellableCoroutine { continuation ->
            val translationContext = TranslationContext.Builder(textSpec(source), textSpec(target)).build()
            // The callback receives null when the service cannot create a translator.
            service.createOnDeviceTranslator(translationContext, DIRECT) { created ->
                if (continuation.isActive) continuation.resume(created) else created?.destroy()
            }
        }

    private suspend fun request(active: Translator, text: String): String? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation {
                try {
                    signal.cancel()
                } catch (_: RuntimeException) {
                }
            }
            val query = TranslationRequest.Builder()
                .setTranslationRequestValues(listOf(TranslationRequestValue.forText(text)))
                .build()
            active.translate(query, signal, DIRECT) { response ->
                if (continuation.isActive) continuation.resume(textOf(response))
            }
        }

    private fun textOf(response: TranslationResponse?): String? {
        if (response == null || response.translationStatus != TranslationResponse.TRANSLATION_STATUS_SUCCESS) return null
        val values = response.translationResponseValues
        if (values.size() == 0) return null
        val value = values.valueAt(0) ?: return null
        if (value.statusCode != TranslationResponseValue.STATUS_SUCCESS) return null
        return value.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun release() {
        val current = translator
        translator = null
        translatorPair = null
        try {
            current?.destroy()
        } catch (_: RuntimeException) {
        }
    }

    private fun textSpec(tag: String) = TranslationSpec(ULocale.forLanguageTag(tag), TranslationSpec.DATA_FORMAT_TEXT)

    private fun isUsable(tag: String) = tag.isNotEmpty() && tag != "und"
}

/**
 * Speaks translations with the default text-to-speech engine as assistant audio, which Android
 * routes to the AirPods while they are connected. Main thread only. Spoken text is never logged.
 */
class TranslationSpeaker(context: Context) {
    private var ready = false
    private var shutDown = false
    private var utterances = 0
    private val tts = TextToSpeech(context) { status -> ready = status == TextToSpeech.SUCCESS && !shutDown }

    init {
        try {
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        } catch (_: RuntimeException) {
        }
    }

    /**
     * Queues [text], read in the language of [languageTag]. Returns false only when no voice is
     * installed for that language; text arriving before the engine is ready is skipped.
     */
    fun speak(text: String, languageTag: String): Boolean {
        if (!ready || shutDown) return true
        return try {
            val support = tts.setLanguage(Locale.forLanguageTag(languageTag))
            if (support == TextToSpeech.LANG_MISSING_DATA || support == TextToSpeech.LANG_NOT_SUPPORTED) {
                false
            } else {
                val utterance = "xpods-translation-${utterances++}"
                tts.speak(text.take(TextToSpeech.getMaxSpeechInputLength()), TextToSpeech.QUEUE_ADD, null, utterance)
                true
            }
        } catch (_: RuntimeException) {
            true
        }
    }

    /** Stops speaking and drops queued text. */
    fun stop() {
        if (!ready) return
        try {
            tts.stop()
        } catch (_: RuntimeException) {
        }
    }

    /** Releases the engine. Idempotent; the speaker cannot be used afterwards. */
    fun shutdown() {
        if (shutDown) return
        shutDown = true
        ready = false
        try {
            tts.stop()
            tts.shutdown()
        } catch (_: RuntimeException) {
        }
    }
}
