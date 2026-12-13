/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2025 notice.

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
import android.animation.ValueAnimator
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.StemPressType
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.services.AirPodsService

private const val GESTURE_KEY = "camera_remote_gesture"
private const val GESTURE_SINGLE = "SINGLE_PRESS"
private const val GESTURE_LONG = "LONG_PRESS"
private const val GESTURE_NONE = "NONE"
private const val SAVING_TIMEOUT_MS = 10_000L

private fun gestureFromPreference(value: String?): StemPressType? = when (value) {
    GESTURE_NONE -> null
    GESTURE_LONG -> StemPressType.LONG_PRESS
    else -> StemPressType.SINGLE_PRESS
}

private fun gestureToPreference(value: StemPressType?): String = when (value) {
    null -> GESTURE_NONE
    StemPressType.LONG_PRESS -> GESTURE_LONG
    else -> GESTURE_SINGLE
}

@Composable
fun CameraControlScreen(service: AirPodsService, connected: Boolean) {
    val context = LocalContext.current
    // Start from the real permission state so the prompt never flashes when access is already granted.
    var cameraAllowed by remember(context) {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        cameraAllowed = it
    }
    LifecycleResumeEffect(context) {
        cameraAllowed = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (cameraAllowed) {
            CameraRemote(service, connected)
        } else {
            Text(
                text = stringResource(R.string.capture_permission),
                style = Xpods.type.body,
                color = Xpods.colors.textSecondary
            )
            StyledButton(
                onClick = { permission.launch(Manifest.permission.CAMERA) },
                materialButtonStyle = MaterialButtonStyle.Filled
            ) {
                Text(stringResource(R.string.capture_allow))
            }
            StyledButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                },
                materialButtonStyle = MaterialButtonStyle.Normal
            ) {
                Text(stringResource(R.string.settings))
            }
        }
    }
}

@Composable
private fun CameraRemote(service: AirPodsService, connected: Boolean) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val preferences = remember(service) { service.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var gesture by rememberSaveable {
        mutableStateOf(gestureFromPreference(preferences.getString(GESTURE_KEY, GESTURE_SINGLE)))
    }
    val selectGesture: (StemPressType?) -> Unit = { value ->
        gesture = value
        preferences.edit { putString(GESTURE_KEY, gestureToPreference(value)) }
    }
    var video by rememberSaveable { mutableStateOf(false) }
    var front by rememberSaveable { mutableStateOf(false) }
    var audio by rememberSaveable { mutableStateOf(false) }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        audio = it
        if (!it) Toast.makeText(context, R.string.capture_muted, Toast.LENGTH_SHORT).show()
    }

    var attempt by remember { mutableIntStateOf(0) }
    val session = remember(context, attempt) { CameraSession(context) }
    val preview = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    var available by remember { mutableStateOf(true) }
    var streaming by remember { mutableStateOf(false) }
    var canFlip by remember { mutableStateOf(false) }

    LifecycleResumeEffect(session, front, video) {
        var disposed = false
        available = true
        streaming = false
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            audio = false
        }
        val observer = Observer<PreviewView.StreamState> { streaming = it == PreviewView.StreamState.STREAMING }
        val controller = session.controller
        val initialized = controller.initializationFuture
        initialized.addListener({
            if (!disposed) {
                try {
                    initialized.get()
                    val hasBack = controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    val hasFront = controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    check(hasBack || hasFront)
                    canFlip = hasBack && hasFront
                    controller.cameraSelector = if (hasFront && (front || !hasBack)) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else CameraSelector.DEFAULT_BACK_CAMERA
                    controller.setEnabledUseCases(if (video) CameraController.VIDEO_CAPTURE else CameraController.IMAGE_CAPTURE)
                    controller.bindToLifecycle(owner)
                    preview.controller = controller
                    preview.previewStreamState.observe(owner, observer)
                } catch (e: Exception) {
                    Log.w("CameraRemote", "Camera unavailable", e)
                    available = false
                }
            }
        }, context.mainExecutor)

        onPauseOrDispose {
            disposed = true
            preview.previewStreamState.removeObserver(observer)
            streaming = false
            session.stop()
            session.settle()
            preview.controller = null
            controller.unbind()
        }
    }

    // Never leave the saving spinner up when a capture callback does not arrive.
    val saving = session.saving
    LaunchedEffect(session, saving) {
        if (saving) {
            delay(SAVING_TIMEOUT_MS)
            session.settle()
        }
    }

    // Scope the override and the event collector to a visible, live preview on a connected pair.
    // Keying on `connected` re-arms the shutter after a reconnect without user action.
    if (streaming && gesture != null && connected) {
        LifecycleResumeEffect(service, gesture, session, connected) {
            service.setCameraRemote(gesture)
            val collector = scope.launch {
                service.cameraPresses.collect { session.shutter(video, audio) }
            }
            onPauseOrDispose {
                collector.cancel()
                service.setCameraRemote(null)
            }
        }
    }

    // The viewfinder is black with white controls in both themes, like any camera, so the
    // Color.Black / Color.White below are deliberate and not tokens.
    Box(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().height(360.dp)
            .clip(XpodsShapes.card).background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
        if (!available) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.capture_unavailable), color = Color.White)
                StyledButton(onClick = { attempt++ }) { Text(stringResource(R.string.capture_retry)) }
            }
        } else if (!streaming || session.saving) {
            CaptureSpinner()
        } else {
            if (session.recording) {
                Text(
                    stringResource(R.string.capture_elapsed, session.seconds / 60, session.seconds % 60),
                    // onAccent keeps 4.5:1 on the error fill in both themes.
                    color = Xpods.colors.onAccent,
                    // Tabular figures, so the ticking clock does not jitter.
                    style = Xpods.type.rowTitle.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.align(Alignment.TopCenter).padding(12.dp)
                        .background(Xpods.colors.error, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            val label = stringResource(when {
                session.recording -> R.string.capture_stop
                video -> R.string.capture_record
                else -> R.string.capture_photo
            })
            Box(
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).size(68.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
                    .border(3.dp, Color.White, CircleShape)
                    .semantics { contentDescription = label }
                    .clickable(role = Role.Button) { session.shutter(video, audio) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(if (session.recording) 26.dp else 54.dp)
                        .background(
                            if (video) Xpods.colors.error else Color.White,
                            // The universal stop square of a recording shutter, not a surface shape.
                            if (session.recording) RoundedCornerShape(5.dp) else CircleShape
                        )
                )
            }
        }
    }

    val editable = !session.recording && !session.saving
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CaptureModeChip(stringResource(R.string.capture_photo_mode), selected = !video, enabled = editable) { video = false }
            CaptureModeChip(stringResource(R.string.capture_video_mode), selected = video, enabled = editable) { video = true }
        }
        if (canFlip) {
            StyledButton(
                onClick = { front = !front },
                enabled = editable,
                materialButtonStyle = MaterialButtonStyle.Normal
            ) {
                Text(stringResource(R.string.capture_flip))
            }
        }
    }

    StyledList(title = stringResource(R.string.camera_remote), description = stringResource(R.string.capture_gesture_hint)) {
        if (video) {
            StyledToggle(label = stringResource(R.string.capture_audio), checked = audio, enabled = editable,
                onCheckedChange = { if (it) microphone.launch(Manifest.permission.RECORD_AUDIO) else audio = false })
        }
        StyledListItem(name = stringResource(R.string.off), selected = gesture == null,
            onClick = { selectGesture(null) })
        StyledListItem(name = stringResource(R.string.press_once), selected = gesture == StemPressType.SINGLE_PRESS,
            onClick = { selectGesture(StemPressType.SINGLE_PRESS) })
        StyledListItem(name = stringResource(R.string.press_and_hold_airpods), selected = gesture == StemPressType.LONG_PRESS,
            onClick = { selectGesture(StemPressType.LONG_PRESS) })
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.capture_in_app_note),
            style = Xpods.type.description,
            color = Xpods.colors.textTertiary
        )
        if (!connected) {
            Text(
                text = stringResource(R.string.capture_not_connected),
                style = Xpods.type.description,
                color = Xpods.colors.error
            )
        }
    }
}

/**
 * Photo / video choice: a 12dp chip, gradient-filled with a check while selected (so the choice
 * is not shown by colour alone), inside a 48dp touch target.
 */
@Composable
private fun CaptureModeChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = Xpods.colors
    val shape = XpodsShapes.chip
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .then(if (selected) Modifier.background(colors.accentBrush, shape) else Modifier.background(colors.surfaceHigh, shape))
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(
                imageVector = XpodsIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.onAccent
            )
        }
        Text(
            text = label,
            style = Xpods.type.segmentLabel,
            color = if (selected) colors.onAccent else colors.textSecondary
        )
    }
}

/** Busy indicator over the preview: a turning signal-gradient arc, still when animations are off. */
@Composable
private fun CaptureSpinner() {
    val brush = Xpods.colors.accentBrush
    val animationsOn = remember { ValueAnimator.areAnimatorsEnabled() }
    val rotation = if (animationsOn) {
        rememberInfiniteTransition(label = "captureSpinner").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
            label = "captureSpinnerRotation"
        )
    } else {
        null
    }
    Canvas(
        modifier = Modifier
            .size(40.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
            .graphicsLayer { rotationZ = rotation?.value ?: 0f }
    ) {
        val stroke = 4.dp.toPx()
        drawArc(
            brush = brush,
            startAngle = 0f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
    }
}

private class CameraSession(private val context: Context) {
    val controller = LifecycleCameraController(context)
    private var active by mutableStateOf<Recording?>(null)
    val recording get() = active != null
    var seconds by mutableLongStateOf(0L)
        private set
    var saving by mutableStateOf(false)
        private set

    fun stop() {
        active?.let {
            saving = true
            it.stop()
        }
    }

    /**
     * Drops the pending state when the camera is released or a capture callback is overdue.
     * Any recording was already stopped by [stop]; its late Finalize event still shows the toast.
     */
    fun settle() {
        active = null
        saving = false
    }

    fun shutter(video: Boolean, audio: Boolean) {
        if (saving) return
        if (recording) return stop()
        val values = ContentValues().apply {
            val suffix = if (video) "mp4" else "jpg"
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Xpods_${System.currentTimeMillis()}.$suffix")
            put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Xpods")
        }
        try {
            if (video) {
                val options = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                    .setContentValues(values).build()
                val sound = if (audio && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    AudioConfig.create(true)
                } else AudioConfig.AUDIO_DISABLED
                seconds = 0L
                // Events are posted to the main executor, so they run after `started` is assigned.
                var started: Recording? = null
                started = controller.startRecording(options, sound, context.mainExecutor) { event ->
                    when (event) {
                        is VideoRecordEvent.Status -> if (active === started) {
                            seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000
                        }
                        is VideoRecordEvent.Finalize -> {
                            // After settle() a newer recording may already be active; leave it alone.
                            if (active === started) active = null
                            finish(!event.hasError())
                        }
                    }
                }
                active = started
            } else {
                val options = ImageCapture.OutputFileOptions.Builder(
                    context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                ).build()
                saving = true
                controller.takePicture(options, context.mainExecutor, object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) = finish(true)
                    override fun onError(exception: ImageCaptureException) = finish(false)
                })
            }
        } catch (e: RuntimeException) {
            Log.w("CameraRemote", "Capture failed", e)
            finish(false)
        }
    }

    private fun finish(success: Boolean) {
        saving = false
        Toast.makeText(context, if (success) R.string.capture_saved else R.string.capture_failed, Toast.LENGTH_SHORT).show()
    }
}
