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

package io.github.ascii2741.xpods.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.Spatializer
import android.os.Build
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.translation.TranslationCapability
import android.view.translation.TranslationManager
import android.view.translation.TranslationSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One platform capability, e.g. `speech_on_device_available=true`. Never contains user data. */
data class ProbeResult(val name: String, val value: String)

/**
 * Read-only checks of what this phone offers to later features (capture E10): speech recognition,
 * on-device translation, Health Connect, the spatializer, companion devices, TTS engines and an
 * AAC-ELD decoder. A failing probe reports `error:<exception class>` instead of a value.
 */
object PlatformProbes {
    private const val TAG = "XpodsProbe"
    private const val MAX_TRANSLATION_PAIRS = 20
    private const val TRANSLATION_COUNT = "translation_on_device_capabilities"
    private const val TRANSLATION_PAIRS = "translation_on_device_pairs"

    // The AirPods microphone stream's AudioSpecificConfig (F8 E6 30 00, see EldDecoder) is AAC-ELD, 48 kHz, mono.
    private const val ELD_SAMPLE_RATE = 48_000

    /**
     * Runs every probe, logs each as `name=value` with tag XpodsProbe, never throws.
     * Probes run on Dispatchers.Default; only cancellation of the calling coroutine propagates.
     */
    suspend fun run(context: Context): List<ProbeResult> = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext ?: context
        val results = ArrayList<ProbeResult>()
        fun record(result: ProbeResult) {
            Log.d(TAG, "${result.name}=${result.value}")
            results.add(result)
        }

        record(probe("android_sdk") { Build.VERSION.SDK_INT })
        record(probe("speech_recognition_available") { SpeechRecognizer.isRecognitionAvailable(appContext) })
        record(probe("speech_on_device_available") { SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext) })
        translationProbes(appContext).forEach { record(it) }
        record(probe("health_connect_available") {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                appContext.getSystemService(Context.HEALTHCONNECT_SERVICE) != null
        })
        record(probe("spatializer_available") { spatializer(appContext)?.isAvailable ?: NO_SERVICE })
        record(probe("spatializer_enabled") { spatializer(appContext)?.isEnabled ?: NO_SERVICE })
        record(probe("spatializer_immersive_level") {
            spatializer(appContext)?.immersiveAudioLevel?.let { immersiveLevelName(it) } ?: NO_SERVICE
        })
        // minSdk is 33, so isHeadTrackerAvailable (API 33) needs no version check.
        record(probe("spatializer_head_tracker_available") {
            spatializer(appContext)?.isHeadTrackerAvailable ?: NO_SERVICE
        })
        record(probe("companion_device_setup") {
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
        })
        // Needs the TTS_SERVICE <queries> entry in the manifest; without it the count is 0.
        record(probe("tts_engine_count") {
            appContext.packageManager.queryIntentServices(
                Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),
                PackageManager.ResolveInfoFlags.of(0)
            ).size
        })
        record(probe("aac_eld_decoder") {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, ELD_SAMPLE_RATE, 1)
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectELD)
            MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) ?: "none"
        })
        results
    }

    private const val NO_SERVICE = "no_service"

    /** Runs [block] and reports its value, or the exception class name. No suspension inside. */
    private inline fun probe(name: String, block: () -> Any?): ProbeResult {
        val value = try {
            block()?.toString() ?: "null"
        } catch (t: Throwable) {
            errorValue(t)
        }
        return ProbeResult(name, value)
    }

    private fun errorValue(t: Throwable): String =
        "error:" + t.javaClass.name.substringAfterLast('.')

    private fun spatializer(context: Context): Spatializer? =
        context.getSystemService(AudioManager::class.java)?.spatializer

    private fun immersiveLevelName(level: Int): String = when (level) {
        Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE -> "none"
        Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> "multichannel"
        Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_OTHER -> "other"
        else -> level.toString()
    }

    /** Count of on-device text-to-text translation pairs and up to 20 of them, on-device ones first. */
    private fun translationProbes(context: Context): List<ProbeResult> {
        val capabilities = try {
            val manager = context.getSystemService(TranslationManager::class.java)
                ?: return listOf(ProbeResult(TRANSLATION_COUNT, NO_SERVICE), ProbeResult(TRANSLATION_PAIRS, NO_SERVICE))
            // @WorkerThread: blocks on the translation service; run() is already off the main thread.
            manager.getOnDeviceTranslationCapabilities(TranslationSpec.DATA_FORMAT_TEXT, TranslationSpec.DATA_FORMAT_TEXT)
        } catch (t: Throwable) {
            val error = errorValue(t)
            return listOf(ProbeResult(TRANSLATION_COUNT, error), ProbeResult(TRANSLATION_PAIRS, error))
        }
        val count = ProbeResult(TRANSLATION_COUNT, capabilities.size.toString())
        val pairs = probe(TRANSLATION_PAIRS) {
            capabilities
                .sortedWith(
                    compareBy<TranslationCapability>(
                        { translationStateRank(it.state) },
                        { it.sourceSpec.locale.toLanguageTag() },
                        { it.targetSpec.locale.toLanguageTag() }
                    )
                )
                .take(MAX_TRANSLATION_PAIRS)
                .joinToString(", ") {
                    "${it.sourceSpec.locale.toLanguageTag()}->${it.targetSpec.locale.toLanguageTag()} " +
                        "(${translationStateName(it.state)})"
                }
                .ifEmpty { "none" }
        }
        return listOf(count, pairs)
    }

    private fun translationStateName(state: Int): String = when (state) {
        TranslationCapability.STATE_ON_DEVICE -> "on_device"
        TranslationCapability.STATE_DOWNLOADING -> "downloading"
        TranslationCapability.STATE_AVAILABLE_TO_DOWNLOAD -> "available_to_download"
        TranslationCapability.STATE_NOT_AVAILABLE -> "not_available"
        else -> state.toString()
    }

    private fun translationStateRank(state: Int): Int = when (state) {
        TranslationCapability.STATE_ON_DEVICE -> 0
        TranslationCapability.STATE_DOWNLOADING -> 1
        TranslationCapability.STATE_AVAILABLE_TO_DOWNLOAD -> 2
        TranslationCapability.STATE_NOT_AVAILABLE -> 3
        else -> 4
    }
}
