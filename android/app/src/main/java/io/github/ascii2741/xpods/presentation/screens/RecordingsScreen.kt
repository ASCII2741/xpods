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

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.audio.AirPodsRecorder
import io.github.ascii2741.xpods.audio.RecordingEntry
import io.github.ascii2741.xpods.audio.RecordingLibrary
import io.github.ascii2741.xpods.presentation.components.ConfirmationDialog
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledIconButton
import io.github.ascii2741.xpods.presentation.components.StyledInputField
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.services.AirPodsService
import java.io.File
import java.util.Locale

@Composable
fun RecordingsScreen(service: AirPodsService) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val library = remember(service) { RecordingLibrary(service) }
    val playback = remember { RecordingPlayback(context.applicationContext) }

    var entries by remember { mutableStateOf<List<RecordingEntry>>(emptyList()) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var loaded by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf<RecordingEntry?>(null) }
    var deleting by remember { mutableStateOf<RecordingEntry?>(null) }
    val showDelete = remember { mutableStateOf(false) }
    // Row click handlers may outlive a recomposition; they look the entry up by position here.
    val latestEntries by rememberUpdatedState(entries)

    LaunchedEffect(library, version) {
        val (files, bytes) = withContext(Dispatchers.IO) {
            try {
                library.list().let { list -> list to list.sumOf { it.file.length() } }
            } catch (_: Exception) {
                emptyList<RecordingEntry>() to 0L
            }
        }
        entries = files
        totalBytes = bytes
        loaded = true
    }

    // Playback never continues in the background.
    DisposableEffect(lifecycle, playback) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) playback.stop()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            playback.stop()
        }
    }

    fun toast(@StringRes message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun togglePlayback(entry: RecordingEntry) {
        if (!playback.toggle(entry.file)) toast(R.string.recordings_play_error)
    }

    /** Runs a file change off the main thread, then reloads the list. */
    fun change(entry: RecordingEntry, @StringRes error: Int, action: (RecordingEntry) -> Boolean) {
        if (playback.file == entry.file) playback.stop()
        scope.launch {
            val done = try {
                withContext(Dispatchers.IO) { action(entry) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (!done) toast(error)
            version++
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            AirPodsRecorder(service) { version++ }

            Spacer(modifier = Modifier.height(16.dp))

            if (entries.isEmpty()) {
                if (loaded) RecordingsFootnote(stringResource(R.string.recordings_empty))
            } else {
                StyledList(title = stringResource(R.string.recordings_saved)) {
                    entries.forEachIndexed { index, entry ->
                        val details = stringResource(
                            R.string.recordings_entry,
                            formatRecordingDuration(entry.durationSeconds),
                            DateUtils.formatDateTime(
                                context,
                                entry.modifiedMillis,
                                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
                            )
                        )
                        val description = when {
                            playback.file != entry.file -> details
                            playback.paused -> stringResource(R.string.recordings_paused, details)
                            else -> stringResource(R.string.recordings_playing, details)
                        }
                        StyledListItem(
                            name = entry.name,
                            description = description,
                            orientation = ListItemOrientation.Vertical,
                            onClick = { latestEntries.getOrNull(index)?.let(::togglePlayback) },
                            trailingContent = {
                                RecordingActions(
                                    onShare = {
                                        if (!shareRecording(context, entry)) toast(R.string.recordings_share_error)
                                    },
                                    onRename = { renaming = entry },
                                    onDelete = {
                                        deleting = entry
                                        showDelete.value = true
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                RecordingsFootnote(
                    stringResource(R.string.recordings_total_size, Formatter.formatShortFileSize(context, totalBytes))
                )
            }
        }

        ConfirmationDialog(
            showDialog = showDelete,
            title = stringResource(R.string.recordings_delete_title),
            message = stringResource(R.string.recordings_delete_message, deleting?.name.orEmpty()),
            confirmText = stringResource(R.string.recordings_delete),
            dismissText = stringResource(android.R.string.cancel),
            onConfirm = {
                showDelete.value = false
                deleting?.let { target -> change(target, R.string.recordings_delete_error, library::delete) }
            },
            onDismiss = { showDelete.value = false }
        )
    }

    renaming?.let { target ->
        RenameRecordingDialog(
            entry = target,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                renaming = null
                change(target, R.string.recordings_rename_error) { library.rename(it, name); true }
            }
        )
    }
}

@Composable
private fun RecordingsFootnote(text: String) {
    Text(
        text = text,
        style = Xpods.type.description,
        color = Xpods.colors.textTertiary,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun RecordingActions(onShare: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = Xpods.colors
    Box {
        // XpodsIcons has no overflow icon yet, so the Material one stands in.
        StyledIconButton(
            icon = Icons.Default.MoreVert,
            onClick = { expanded = true },
            contentDescription = stringResource(R.string.recordings_actions)
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = XpodsShapes.control,
            containerColor = colors.surfaceHigh,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, colors.hairline)
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.recordings_share)) },
                onClick = {
                    expanded = false
                    onShare()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.recordings_rename)) },
                onClick = {
                    expanded = false
                    onRename()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.recordings_delete)) },
                onClick = {
                    expanded = false
                    onDelete()
                }
            )
        }
    }
}

@Composable
private fun RenameRecordingDialog(entry: RecordingEntry, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val input = rememberTextFieldState(initialText = entry.name)
    val focusRequester = remember { FocusRequester() }
    val text = input.text.toString()
    val hasSeparator = text.any { it == '/' || it == '\\' }
    val valid = text.isNotBlank() && !hasSeparator
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, Xpods.colors.hairline, XpodsShapes.card),
        title = { Text(stringResource(R.string.recordings_rename_title), style = Xpods.type.cardTitle) },
        text = {
            Column {
                StyledInputField(
                    inputState = input,
                    focusRequester = focusRequester,
                    placeholder = stringResource(R.string.recordings_name_hint)
                )
                if (hasSeparator) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.recordings_name_invalid),
                        style = Xpods.type.description,
                        color = Xpods.colors.error
                    )
                }
            }
        },
        confirmButton = {
            StyledButton(
                onClick = { if (valid) onConfirm(text.trim()) },
                enabled = valid,
                materialButtonStyle = MaterialButtonStyle.Filled
            ) {
                Text(stringResource(R.string.recordings_rename), style = Xpods.type.buttonCompact)
            }
        },
        dismissButton = {
            StyledButton(onClick = onDismiss, materialButtonStyle = MaterialButtonStyle.Tonal) {
                Text(stringResource(android.R.string.cancel), style = Xpods.type.buttonCompact)
            }
        },
        shape = XpodsShapes.card,
        containerColor = Xpods.colors.surface,
        tonalElevation = 0.dp
    )
}

private fun formatRecordingDuration(seconds: Int): String =
    String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)

/** Opens the system share sheet for one recording. Returns false when it cannot be shared. */
private fun shareRecording(context: Context, entry: RecordingEntry): Boolean = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", entry.file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "audio/wav"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(entry.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.recordings_share_title))
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: IllegalArgumentException) {
    false
}

/**
 * One MediaPlayer at a time, used from the main thread only. Holds transient audio focus while
 * playing so music pauses, and pauses itself when another app takes focus.
 */
private class RecordingPlayback(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({ change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
        }, Handler(Looper.getMainLooper()))
        .build()
    private var player: MediaPlayer? = null

    var file by mutableStateOf<File?>(null)
        private set
    var paused by mutableStateOf(false)
        private set

    /** Plays [target], or pauses / resumes it when it is the loaded file. Returns false when it cannot be played. */
    fun toggle(target: File): Boolean {
        val current = player
        if (current != null && file == target) {
            return try {
                if (paused) {
                    audio?.requestAudioFocus(focus)
                    current.start()
                    paused = false
                } else {
                    pause()
                }
                true
            } catch (_: IllegalStateException) {
                stop()
                false
            }
        }
        stop()
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(attributes)
            next.setDataSource(target.path)
            next.setOnCompletionListener { finished -> if (player === finished) stop() }
            next.setOnErrorListener { failed, _, _ ->
                if (player === failed) stop()
                true
            }
            next.prepare()
            audio?.requestAudioFocus(focus)
            next.start()
        } catch (_: Exception) {
            next.release()
            audio?.abandonAudioFocusRequest(focus)
            return false
        }
        player = next
        file = target
        paused = false
        return true
    }

    private fun pause() {
        val current = player ?: return
        if (paused) return
        try {
            current.pause()
            paused = true
        } catch (_: IllegalStateException) {
            stop()
        }
    }

    /** Releases the player. Safe to call at any time and more than once. */
    fun stop() {
        val current = player
        player = null
        file = null
        paused = false
        current?.release()
        audio?.abandonAudioFocusRequest(focus)
    }
}
