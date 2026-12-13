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

package io.github.ascii2741.xpods.presentation.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.audio.capturePcm
import io.github.ascii2741.xpods.presentation.components.ConfirmationDialog
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.translate.OnDeviceTranslator
import io.github.ascii2741.xpods.translate.PcmPipe
import io.github.ascii2741.xpods.translate.RecognizerSession
import io.github.ascii2741.xpods.translate.TranslationSpeaker
import java.util.Locale

private const val TAG = "LiveTranslation"

/** Time the AirPods microphone gets, after Start, to show that it feeds the recognizer. */
private const val AIRPODS_CHECK_MS = 10_000L

/**
 * Audio (bytes of 16 kHz PCM16, 4 s) that must have been captured, and taken by the recognizer's
 * pipes, by that check. Twice the pipe capacity, so a recognizer that never reads cannot reach it.
 */
private const val AIRPODS_MIN_BYTES = 4L * RecognizerSession.SAMPLE_RATE * 2

/** Older lines are dropped from the transcript beyond this. */
private const val MAX_TRANSCRIPT_LINES = 200

private val TRANSCRIPT_HEIGHT = 320.dp

/** Spoken languages offered besides the phone's own. */
private val LIVE_TRANSLATION_LANGUAGES = listOf(
    "en-US", "es-ES", "fr-FR", "de-DE", "it-IT", "pt-BR", "hi-IN", "ja-JP", "ko-KR", "zh-CN"
)

private enum class LiveMicSource { PHONE, AIRPODS }

private enum class LiveCaptureEnd { ENDED, BLOCKED, FAILED }

/** One recognized sentence and its translation. Kept in memory only while the screen is open. */
private class LiveTranscriptLine(val id: Long, val text: String) {
    var translation by mutableStateOf<String?>(null)
    var failed by mutableStateOf(false)
}

/**
 * Live transcription, plus translation where the phone's on-device translation service reports
 * language pairs. Speech is recognized on the phone (phone microphone by default, AirPods
 * microphone as an option) only while this screen is visible. Nothing is saved or logged.
 */
@Composable
fun LiveTranslationScreen(service: AirPodsService) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val connected by service.connected.collectAsState()

    // Choices survive recreation of the screen; the transcript does not.
    val source = rememberSaveable { mutableStateOf(LiveMicSource.PHONE) }
    val language = rememberSaveable { mutableStateOf(deviceLanguageTag()) }
    val target = rememberSaveable { mutableStateOf<String?>(null) }
    val speak = rememberSaveable { mutableStateOf(false) }

    val translator = remember(appContext) { OnDeviceTranslator(appContext) }
    val controller = remember(service, translator) {
        LiveTranslationController(appContext, service, scope, translator, source, language, target, speak)
    }
    val available = remember(appContext) { RecognizerSession.isAvailable(appContext) }
    val onDevice = remember(appContext) { RecognizerSession.isOnDevice(appContext) }
    val languages = remember { (listOf(deviceLanguageTag(), language.value) + LIVE_TRANSLATION_LANGUAGES).distinct() }

    val showDisclosure = remember { mutableStateOf(false) }
    var showLanguages by remember { mutableStateOf(false) }
    var showTargets by remember { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            !granted -> controller.showPermissionDenied()
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> controller.start()
            else -> controller.startWhenResumed = true
        }
    }

    DisposableEffect(lifecycle, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val allowed = hasMicPermission(context)
                    if (allowed) controller.onMicrophoneAllowed()
                    if (controller.startWhenResumed) {
                        controller.startWhenResumed = false
                        if (allowed) controller.start()
                    }
                }
                // The microphone and the recognizer run only while the screen is visible.
                Lifecycle.Event.ON_PAUSE -> controller.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.dispose()
            translator.close()
        }
    }

    val listening = controller.listening
    DisposableEffect(view, listening) {
        view.keepScreenOn = listening
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(controller) { controller.loadTranslation() }
    val pairs = controller.pairs
    LaunchedEffect(controller, pairs, language.value) { controller.dropInvalidTarget() }

    val speakerWanted = !pairs.isNullOrEmpty() && target.value != null && speak.value
    DisposableEffect(controller, speakerWanted) {
        if (speakerWanted) controller.openSpeaker()
        onDispose { controller.closeSpeaker() }
    }

    fun toggleListening() {
        when {
            controller.listening -> controller.stop()
            !available -> Unit
            hasMicPermission(context) -> controller.start()
            else -> showDisclosure.value = true
        }
    }

    val colors = Xpods.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .xpodsCard(live = listening)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(
                    when {
                        !available -> R.string.live_translation_unavailable
                        !listening -> R.string.live_translation_intro
                        controller.activeSource == LiveMicSource.AIRPODS -> R.string.live_translation_listening_airpods
                        else -> R.string.live_translation_listening_phone
                    }
                ),
                style = Xpods.type.rowTitle,
                color = if (listening) colors.accentText else colors.text,
                textAlign = TextAlign.Center
            )
            val message = controller.message
            if (message != 0) {
                Text(
                    text = if (message == R.string.live_translation_error_generic) {
                        stringResource(message, controller.messageCode)
                    } else {
                        stringResource(message)
                    },
                    style = Xpods.type.body,
                    // While listening this is a note about a switch to the phone microphone.
                    color = if (listening) colors.textSecondary else colors.error,
                    textAlign = TextAlign.Center
                )
            }
            if (controller.offerDownload) {
                StyledButton(
                    onClick = { controller.requestDownload() },
                    materialButtonStyle = MaterialButtonStyle.Normal
                ) {
                    Text(stringResource(R.string.live_translation_download_language))
                }
            }
            if (controller.offerSettings) {
                StyledButton(
                    onClick = { openAppDetails(context) },
                    materialButtonStyle = MaterialButtonStyle.Normal
                ) {
                    Text(stringResource(R.string.live_translation_open_settings))
                }
            }
        }

        val buttonEnabled = listening || available
        StyledButton(
            onClick = { toggleListening() },
            modifier = Modifier.fillMaxWidth(),
            maxScale = 0.05f,
            // Start is the screen's primary action; Stop is quieter and says so in its label.
            materialButtonStyle = if (listening) MaterialButtonStyle.Tonal else MaterialButtonStyle.Filled,
            enabled = buttonEnabled
        ) {
            Text(stringResource(if (listening) R.string.live_translation_stop else R.string.live_translation_start))
        }

        StyledList(
            title = stringResource(R.string.live_translation_source_title),
            description = stringResource(R.string.live_translation_airpods_mic_note)
        ) {
            StyledListItem(
                name = stringResource(R.string.live_translation_source_phone),
                selected = source.value == LiveMicSource.PHONE,
                enabled = !listening,
                onClick = { source.value = LiveMicSource.PHONE }
            )
            StyledListItem(
                name = stringResource(R.string.live_translation_source_airpods),
                description = if (connected) null else stringResource(R.string.live_translation_source_not_connected),
                selected = source.value == LiveMicSource.AIRPODS,
                enabled = !listening && connected,
                onClick = { source.value = LiveMicSource.AIRPODS }
            )
        }

        StyledList(title = stringResource(R.string.live_translation_language_title)) {
            StyledListItem(
                name = stringResource(R.string.live_translation_language),
                description = languageName(language.value),
                enabled = !listening,
                onClick = { showLanguages = true }
            )
        }

        if (pairs != null) {
            if (pairs.isEmpty()) {
                LiveFootnote(stringResource(R.string.live_translation_transcript_only))
            } else {
                val targets = controller.targetsFor(language.value)
                val chosen = target.value
                StyledList(
                    title = stringResource(R.string.live_translation_translation_title),
                    description = if (controller.noVoice) stringResource(R.string.live_translation_no_voice) else null
                ) {
                    StyledListItem(
                        name = stringResource(R.string.live_translation_target),
                        description = when {
                            targets.isEmpty() -> stringResource(R.string.live_translation_target_none)
                            chosen == null -> stringResource(R.string.live_translation_target_off)
                            else -> languageName(chosen)
                        },
                        enabled = targets.isNotEmpty(),
                        onClick = { showTargets = true }
                    )
                    StyledToggle(
                        label = stringResource(R.string.live_translation_speak),
                        description = stringResource(R.string.live_translation_speak_description),
                        checked = speak.value,
                        enabled = chosen != null,
                        onCheckedChange = { speak.value = it }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .xpodsCard()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.live_translation_transcript_title),
                    style = Xpods.type.cardTitle,
                    color = colors.text,
                    modifier = Modifier.weight(1f)
                )
                StyledButton(
                    onClick = { controller.clear() },
                    enabled = controller.lines.isNotEmpty() || controller.partial.isNotEmpty(),
                    materialButtonStyle = MaterialButtonStyle.Normal
                ) {
                    Text(stringResource(R.string.live_translation_clear))
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TRANSCRIPT_HEIGHT)
                    // Reversed: the newest line stays in view as the transcript grows.
                    .verticalScroll(rememberScrollState(), reverseScrolling = true)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (controller.lines.isEmpty() && controller.partial.isEmpty()) {
                    Text(
                        text = stringResource(R.string.live_translation_transcript_empty),
                        style = Xpods.type.body,
                        color = colors.textTertiary
                    )
                }
                controller.lines.forEach { line ->
                    key(line.id) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.text
                            )
                            val translation = line.translation
                            if (translation != null) {
                                Text(
                                    text = translation,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.accentText
                                )
                            } else if (line.failed) {
                                Text(
                                    text = stringResource(R.string.live_translation_translation_failed),
                                    style = Xpods.type.description,
                                    color = colors.error
                                )
                            }
                        }
                    }
                }
                val partial = controller.partial
                if (partial.isNotEmpty()) {
                    Text(
                        text = partial,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textTertiary
                    )
                }
            }
        }

        LiveFootnote(
            stringResource(if (onDevice) R.string.live_translation_privacy else R.string.live_translation_privacy_default_service)
        )
    }

    ConfirmationDialog(
        showDialog = showDisclosure,
        title = stringResource(R.string.live_translation_permission_title),
        message = stringResource(R.string.live_translation_permission_disclosure),
        confirmText = stringResource(R.string.live_translation_permission_continue),
        dismissText = stringResource(android.R.string.cancel),
        onConfirm = {
            showDisclosure.value = false
            permission.launch(Manifest.permission.RECORD_AUDIO)
        },
        onDismiss = { showDisclosure.value = false }
    )

    if (showLanguages) {
        LiveChoiceDialog(
            title = stringResource(R.string.live_translation_language),
            options = languages.map { it to languageName(it) },
            selected = language.value,
            onSelect = { tag ->
                showLanguages = false
                if (tag != null) language.value = tag
            },
            onDismiss = { showLanguages = false }
        )
    }

    if (showTargets) {
        val options = listOf<Pair<String?, String>>(null to stringResource(R.string.live_translation_target_off)) +
            controller.targetsFor(language.value).map { it to languageName(it) }
        LiveChoiceDialog(
            title = stringResource(R.string.live_translation_target),
            options = options,
            selected = target.value,
            onSelect = { tag ->
                showTargets = false
                target.value = tag
            },
            onDismiss = { showTargets = false }
        )
    }
}

/**
 * Runs one Live Translation screen: the recognizer, the optional AirPods capture, translation
 * and speech. Main thread only. Text lives only in [lines] and [partial] and is never logged.
 */
private class LiveTranslationController(
    private val context: Context,
    private val service: AirPodsService,
    private val scope: CoroutineScope,
    private val translator: OnDeviceTranslator,
    private val source: MutableState<LiveMicSource>,
    private val language: MutableState<String>,
    private val target: MutableState<String?>,
    private val speak: MutableState<Boolean>
) {
    var listening by mutableStateOf(false)
        private set
    var activeSource by mutableStateOf(LiveMicSource.PHONE)
        private set

    /** Status or error text, 0 for none; [messageCode] fills live_translation_error_generic. */
    var message by mutableIntStateOf(0)
        private set
    var messageCode by mutableIntStateOf(0)
        private set
    var offerDownload by mutableStateOf(false)
        private set
    var offerSettings by mutableStateOf(false)
        private set
    var partial by mutableStateOf("")
        private set

    /** (source, target) translation pairs: null until loaded, empty for transcript only. */
    var pairs by mutableStateOf<List<Pair<String, String>>?>(null)
        private set
    var noVoice by mutableStateOf(false)
        private set
    val lines = mutableStateListOf<LiveTranscriptLine>()

    /** Set when the permission was granted before the screen resumed; Start runs on resume. */
    var startWhenResumed = false

    private var run = 0
    private var nextLineId = 0L
    private var session: RecognizerSession? = null
    private var downloader: RecognizerSession? = null
    private var pipe: PcmPipe? = null
    private var captureStop: CompletableDeferred<Unit>? = null
    private var captureJob: Job? = null
    private var watchdog: Job? = null
    private var speaker: TranslationSpeaker? = null

    fun start() {
        if (listening) return
        listening = true
        run++
        clearMessage()
        partial = ""
        when {
            source.value != LiveMicSource.AIRPODS -> startPhone()
            service.connected.value -> startAirPods()
            else -> {
                source.value = LiveMicSource.PHONE
                show(R.string.live_translation_airpods_unavailable)
                startPhone()
            }
        }
    }

    /** Stops listening and speaking. Safe to call at any time. */
    fun stop() {
        speaker?.stop()
        if (!listening) return
        listening = false
        partial = ""
        releaseRecognition()
    }

    fun dispose() {
        stop()
        downloader?.stop()
        downloader = null
        closeSpeaker()
    }

    fun clear() {
        lines.clear()
        partial = ""
    }

    fun showPermissionDenied() {
        show(R.string.live_translation_permission_denied)
        offerSettings = true
    }

    /** Drops the permission message once access was granted, e.g. in the app settings. */
    fun onMicrophoneAllowed() {
        if (message == R.string.live_translation_permission_denied) clearMessage()
    }

    fun requestDownload() {
        downloader?.stop()
        val helper = RecognizerSession(context, language.value, null, {}, {}, {})
        downloader = helper
        show(
            if (helper.requestLanguageDownload()) {
                R.string.live_translation_download_requested
            } else {
                R.string.live_translation_download_failed
            }
        )
    }

    suspend fun loadTranslation() {
        pairs = translator.capabilities()
        if (target.value == null) target.value = defaultTarget() else dropInvalidTarget()
    }

    /** Clears or replaces a target the spoken language cannot be translated to. */
    fun dropInvalidTarget() {
        if (pairs == null) return
        val chosen = target.value ?: return
        if (chosen !in targetsFor(language.value)) target.value = defaultTarget()
    }

    fun targetsFor(languageTag: String): List<String> =
        pairs.orEmpty().filter { sameLanguage(it.first, languageTag) }.map { it.second }.distinct()

    fun openSpeaker() {
        if (speaker == null) speaker = TranslationSpeaker(context)
    }

    fun closeSpeaker() {
        speaker?.shutdown()
        speaker = null
        noVoice = false
    }

    private fun startPhone() {
        activeSource = LiveMicSource.PHONE
        session = newSession(null).also { it.start() }
    }

    private fun startAirPods() {
        activeSource = LiveMicSource.AIRPODS
        val id = run
        val audio = PcmPipe()
        val stop = CompletableDeferred<Unit>()
        pipe = audio
        captureStop = stop
        val previous = captureJob
        captureJob = scope.launch {
            // The AirPods microphone serves one capture at a time; let the last one end first.
            previous?.join()
            val end = try {
                withContext(Dispatchers.IO) { service.capturePcm(stop, audio.sink) }
                LiveCaptureEnd.ENDED
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                LiveCaptureEnd.BLOCKED
            } catch (e: Exception) {
                Log.d(TAG, "AirPods microphone failed: ${e.javaClass.simpleName}")
                LiveCaptureEnd.FAILED
            } finally {
                audio.close()
            }
            if (id == run && listening && pipe === audio) onCaptureEnded(end, audio)
        }
        session = newSession(audio::open).also { it.start() }
        watchdog = scope.launch {
            delay(AIRPODS_CHECK_MS)
            if (id == run && listening && pipe === audio) checkAirPodsAudio(audio)
        }
    }

    private fun newSession(audio: (() -> ParcelFileDescriptor)?): RecognizerSession {
        val id = run
        return RecognizerSession(
            context = context,
            languageTag = language.value,
            audioFactory = audio,
            onPartial = { text -> if (id == run && listening) partial = text },
            onFinal = { text -> if (id == run && listening) addLine(text) },
            onError = { error -> if (id == run && listening) onRecognizerError(error) }
        )
    }

    private fun onCaptureEnded(end: LiveCaptureEnd, audio: PcmPipe) {
        when (end) {
            LiveCaptureEnd.BLOCKED -> {
                stop()
                if (hasMicPermission(context)) show(R.string.live_translation_mic_blocked) else showPermissionDenied()
            }
            LiveCaptureEnd.FAILED -> fallBackToPhone(R.string.live_translation_airpods_unavailable)
            LiveCaptureEnd.ENDED -> fallBackToPhone(
                if (audio.produced == 0L) R.string.live_translation_airpods_no_audio else R.string.live_translation_airpods_stopped
            )
        }
    }

    private fun checkAirPodsAudio(audio: PcmPipe) {
        when {
            audio.produced < AIRPODS_MIN_BYTES -> fallBackToPhone(R.string.live_translation_airpods_no_audio)
            // A recognizer that ignores EXTRA_AUDIO_SOURCE never drains the pipe: it listens to
            // the phone microphone instead, whatever it transcribes.
            audio.accepted < AIRPODS_MIN_BYTES -> fallBackToPhone(R.string.live_translation_pipe_unsupported)
        }
    }

    private fun onRecognizerError(error: Int) {
        if (activeSource == LiveMicSource.AIRPODS &&
            (error == SpeechRecognizer.ERROR_AUDIO || error == SpeechRecognizer.ERROR_CLIENT)
        ) {
            // The recognizer could not use the AirPods audio.
            fallBackToPhone(R.string.live_translation_pipe_unsupported)
            return
        }
        stop()
        when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> showPermissionDenied()
            // The phone microphone could not be opened: muted, or taken by a call or another app.
            SpeechRecognizer.ERROR_AUDIO -> show(R.string.live_translation_mic_blocked)
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> show(R.string.live_translation_error_language_unsupported)
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                show(R.string.live_translation_error_language_unavailable)
                offerDownload = RecognizerSession.isOnDevice(context)
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> show(R.string.live_translation_error_busy)
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> show(R.string.live_translation_error_network)
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> show(R.string.live_translation_error_service)
            else -> {
                show(R.string.live_translation_error_generic)
                messageCode = error
            }
        }
    }

    private fun fallBackToPhone(@StringRes reason: Int) {
        Log.d(TAG, "switching to the phone microphone")
        releaseRecognition()
        source.value = LiveMicSource.PHONE
        partial = ""
        show(reason)
        startPhone()
    }

    private fun releaseRecognition() {
        watchdog?.cancel()
        watchdog = null
        session?.stop()
        session = null
        captureStop?.complete(Unit)
        captureStop = null
        pipe?.close()
        pipe = null
    }

    private fun addLine(text: String) {
        partial = ""
        val line = LiveTranscriptLine(nextLineId++, text)
        lines.add(line)
        while (lines.size > MAX_TRANSCRIPT_LINES) lines.removeAt(0)
        val pair = translationPair() ?: return
        scope.launch {
            val translated = translator.translate(text, pair.first, pair.second)
            if (translated == null) {
                line.failed = true
                return@launch
            }
            line.translation = translated
            // Spoken in the AirPods for the person at the phone microphone only: with the AirPods
            // microphone, or without AirPods, the speech would be picked up and translated again.
            if (speak.value && listening && activeSource == LiveMicSource.PHONE && service.connected.value) {
                speaker?.let { noVoice = !it.speak(translated, pair.second) }
            }
        }
    }

    private fun translationPair(): Pair<String, String>? {
        val chosen = target.value ?: return null
        return pairs.orEmpty().firstOrNull { sameLanguage(it.first, language.value) && it.second == chosen }
    }

    /** The phone's language, when the spoken language can be translated to it. */
    private fun defaultTarget(): String? {
        val device = deviceLanguageTag()
        if (sameLanguage(device, language.value)) return null
        return targetsFor(language.value).firstOrNull { sameLanguage(it, device) }
    }

    private fun show(@StringRes text: Int) {
        message = text
        messageCode = 0
        offerDownload = false
        offerSettings = false
    }

    private fun clearMessage() {
        message = 0
        messageCode = 0
        offerDownload = false
        offerSettings = false
    }
}

@Composable
private fun LiveChoiceDialog(
    title: String,
    options: List<Pair<String?, String>>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, Xpods.colors.hairline, XpodsShapes.card),
        title = { Text(title, style = Xpods.type.cardTitle) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                StyledList {
                    options.forEach { (value, label) ->
                        StyledListItem(
                            name = label,
                            selected = value == selected,
                            onClick = { onSelect(value) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            StyledButton(onClick = onDismiss, materialButtonStyle = MaterialButtonStyle.Normal) {
                Text(stringResource(android.R.string.cancel))
            }
        },
        shape = XpodsShapes.card,
        containerColor = Xpods.colors.surface,
        tonalElevation = 0.dp
    )
}

@Composable
private fun LiveFootnote(text: String) {
    Text(
        text = text,
        style = Xpods.type.description,
        color = Xpods.colors.textTertiary,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

private fun hasMicPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun openAppDetails(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    } catch (_: ActivityNotFoundException) {
    }
}

/** The phone's language as language-region, without the Unicode extensions regional preferences add. */
private fun deviceLanguageTag(): String {
    val locale = Locale.getDefault()
    val tag = try {
        Locale.Builder().setLanguage(locale.language).setRegion(locale.country).build().toLanguageTag()
    } catch (_: RuntimeException) {
        ""
    }
    return if (tag.isEmpty() || tag == "und") "en-US" else tag
}

private fun languageName(tag: String): String {
    val display = Locale.getDefault()
    val name = Locale.forLanguageTag(tag).getDisplayName(display)
    if (name.isBlank()) return tag
    return name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(display) else it.toString() }
}

private fun sameLanguage(first: String, second: String): Boolean {
    val language = Locale.forLanguageTag(first).language
    return language.isNotEmpty() && language == Locale.forLanguageTag(second).language
}
