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

import android.Manifest
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Process
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.services.AirPodsService
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val TAG = "AirPodsRecorder"

/** Recording stops by itself after 60 minutes (about 345 MB of PCM). */
private const val MAX_SECONDS = 60 * 60

/** Free cache space required before recording starts; a full 60-minute clip needs about 345 MB. */
private const val MIN_FREE_BYTES = 400L * 1024 * 1024

/** File names of saved and exported clips, e.g. "AirPods 2026-05-01 14.03.27". */
private val NAME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss", Locale.ROOT)

private fun recordingName(startedAtMillis: Long): String =
    "AirPods " + LocalDateTime.ofInstant(Instant.ofEpochMilli(startedAtMillis), ZoneId.systemDefault()).format(NAME_FORMAT)

/** [onSaved] runs on the main thread after a clip was saved to the in-app [RecordingLibrary]. */
@Composable
fun AirPodsRecorder(service: AirPodsService, onSaved: () -> Unit = {}) {
    var open by remember(service) { mutableStateOf(false) }
    // Description under the title, so the row keeps its chevron and reads as tappable.
    StyledListItem(
        name = stringResource(R.string.airpods_recorder),
        description = stringResource(R.string.airpods_recorder_experimental),
        onClick = { open = true },
        orientation = ListItemOrientation.Vertical,
        leadingContent = {
            Icon(
                imageVector = XpodsIcons.Mic,
                contentDescription = null,
                tint = Xpods.colors.accentText,
                modifier = Modifier.size(XpodsDimens.iconSize)
            )
        }
    )
    if (open) RecorderDialog(service, onSaved = onSaved, onClose = { open = false })
}

@Composable
private fun RecorderDialog(service: AirPodsService, onSaved: () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnSaved by rememberUpdatedState(onSaved)
    var allowed by remember { mutableStateOf(service.hasMicPermission()) }
    var stop by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var clip by remember { mutableStateOf<WavRecording?>(null) }
    var saving by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(-1) }
    var error by remember { mutableIntStateOf(0) }
    var startedAt by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycle, service) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> stop?.complete(Unit)
                Lifecycle.Event.ON_RESUME -> allowed = service.hasMicPermission()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stop?.complete(Unit)
            clip?.close()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        error = if (it) 0 else R.string.airpods_recorder_permission_error
    }
    // Export… writes a copy wherever the user picks; leaving the dialog then closes the clip.
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        val audio = clip
        if (uri != null && audio != null) {
            saving = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        checkNotNull(service.contentResolver.openOutputStream(uri, "wt")).use(audio::export)
                    }
                    onClose()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error = R.string.airpods_recorder_save_error
                } finally {
                    saving = false
                }
            }
        }
    }

    // Save keeps the clip in the in-app library. On failure the clip stays open so the user can
    // still use Export… or Discard; every way out of the dialog closes it (see onDispose above).
    fun saveToLibrary() {
        val audio = clip ?: return
        if (saving) return
        saving = true
        error = 0
        val name = recordingName(startedAt)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { RecordingLibrary(service).save(audio, name) }
                clip = null
                audio.close()
                currentOnSaved()
                onClose()
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                error = R.string.recordings_no_space
            } catch (_: Exception) {
                error = R.string.airpods_recorder_save_error
            } finally {
                saving = false
            }
        }
    }

    fun start() {
        if (lifecycle.currentState != Lifecycle.State.RESUMED || stop != null) return
        if (service.cacheDir.usableSpace < MIN_FREE_BYTES) {
            error = R.string.airpods_recorder_no_space
            return
        }
        val signal = CompletableDeferred<Unit>()
        stop = signal
        seconds = -1
        error = 0
        startedAt = System.currentTimeMillis()
        scope.launch {
            var temporary: WavRecording? = null
            try {
                withContext(Dispatchers.IO) {
                    val output = WavRecording(service.cacheDir)
                    temporary = output
                    service.capturePcm(signal, output, onProgress = {
                        // Stay on "Waiting for audio" until the first samples are decoded.
                        if (output.hasAudio) {
                            seconds = output.seconds
                            if (output.seconds >= MAX_SECONDS) signal.complete(Unit)
                        }
                    })
                }
                val recorded = temporary
                if (recorded != null && recorded.hasAudio) {
                    seconds = recorded.seconds
                    clip = recorded
                    temporary = null
                } else {
                    error = R.string.airpods_recorder_no_audio
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                error = R.string.airpods_recorder_permission_error
            } catch (_: Exception) {
                // A late failure keeps everything captured until then.
                val partial = temporary
                if (partial != null && partial.hasAudio) {
                    seconds = partial.seconds
                    clip = partial
                    temporary = null
                    error = R.string.airpods_recorder_ended_early
                } else {
                    error = R.string.airpods_recorder_failed
                }
            } finally {
                temporary?.close()
                stop = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (stop != null) stop?.complete(Unit)
            else if (!saving && clip == null) onClose()
        },
        modifier = Modifier.border(1.dp, Xpods.colors.hairline, XpodsShapes.card),
        title = { Text(stringResource(R.string.airpods_recorder), style = Xpods.type.cardTitle) },
        text = {
            Text(style = Xpods.type.body, text = when {
                saving -> stringResource(R.string.airpods_recorder_saving)
                clip != null -> {
                    val ready = stringResource(R.string.airpods_recorder_ready, seconds)
                    if (error != 0) ready + "\n" + stringResource(error) else ready
                }
                error != 0 -> stringResource(error)
                stop == null -> stringResource(R.string.airpods_recorder_intro)
                seconds < 0 -> stringResource(R.string.airpods_recorder_waiting)
                else -> stringResource(R.string.airpods_recorder_active, seconds / 60, seconds % 60)
            })
        },
        confirmButton = {
            when {
                stop != null -> DialogButton(R.string.airpods_recorder_stop, onClick = { stop?.complete(Unit) })
                clip != null -> DialogButton(R.string.recordings_save, enabled = !saving, onClick = ::saveToLibrary)
                !allowed -> DialogButton(
                    R.string.airpods_recorder_permission,
                    onClick = { permission.launch(Manifest.permission.RECORD_AUDIO) }
                )
                else -> DialogButton(R.string.airpods_recorder_start, onClick = ::start)
            }
        },
        dismissButton = {
            if (stop == null && !saving) {
                DialogButton(
                    if (clip == null) android.R.string.cancel else R.string.airpods_recorder_discard,
                    onClick = onClose
                )
                if (clip != null) {
                    DialogButton(R.string.recordings_export, onClick = {
                        try {
                            export.launch("${recordingName(startedAt)}.wav")
                        } catch (_: ActivityNotFoundException) {
                            error = R.string.airpods_recorder_save_error
                        }
                    })
                }
            }
        },
        shape = XpodsShapes.card,
        containerColor = Xpods.colors.surface,
        titleContentColor = Xpods.colors.text,
        textContentColor = Xpods.colors.textSecondary,
        tonalElevation = 0.dp
    )
}

@Composable
private fun DialogButton(@StringRes label: Int,enabled: Boolean = true, onClick: () -> Unit) {
    // Compact height as in ConfirmationDialog: the full 56dp left a band of empty space under the text buttons.
    StyledButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = XpodsDimens.buttonHeightCompact),
        enabled = enabled,
        materialButtonStyle = MaterialButtonStyle.Normal
    ) {
        Text(stringResource(label), style = Xpods.type.buttonCompact)
    }
}

private fun Context.hasMicPermission() =
    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun AudioManager.blocksCapture() = isMicrophoneMute || mode != AudioManager.MODE_NORMAL

/**
 * Mono PCM16 from the AirPods microphone. Throws SecurityException without RECORD_AUDIO or when
 * the mic is muted (or a call is active). Decoding runs on [Dispatchers.IO]; [sink] and
 * [onProgress] are called on that thread, [onProgress] after each decoded access unit and once
 * more after the decoder is flushed. Returns normally when [stop] completes, when audio stops
 * arriving, or when the permission is revoked or the mic muted mid-stream.
 */
internal suspend fun AirPodsService.capturePcm(
    stop: CompletableDeferred<Unit>,
    sink: PcmSink,
    onProgress: () -> Unit = {}
) {
    // The Bluetooth stream bypasses AudioRecord, so report access and honor mute explicitly.
    val audio = checkNotNull(getSystemService(AudioManager::class.java))
    val ops = checkNotNull(getSystemService(AppOpsManager::class.java))
    val op = AppOpsManager.OPSTR_RECORD_AUDIO
    val uid = Process.myUid()
    if (!hasMicPermission() || audio.blocksCapture()) throw SecurityException()
    val mode = ops.startOpNoThrow(op, uid, packageName, attributionTag, getString(R.string.airpods_recorder))
    if (mode != AppOpsManager.MODE_ALLOWED) throw SecurityException()
    try {
        val microphone = aacpManager.microphone
        withContext(Dispatchers.IO) {
            EldDecoder(sink).use { decoder ->
                try {
                    microphone.capture(stop) { frame ->
                        if (!hasMicPermission() || audio.blocksCapture()) {
                            stop.complete(Unit)
                        } else {
                            decoder.decode(frame)
                            onProgress()
                        }
                    }
                    decoder.finish()
                    onProgress()
                } finally {
                    // Counts only; never audio content.
                    if (decoder.formatMismatch) Log.w(TAG, "decoder output was not mono PCM16; skipped")
                    val dropped = microphone.droppedUnits
                    if (dropped > 0) Log.d(TAG, "dropped $dropped access units")
                }
            }
        }
    } finally {
        ops.finishOp(op, uid, packageName, attributionTag)
    }
}
