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

@file:OptIn(ExperimentalEncodingApi::class)

package io.github.ascii2741.xpods

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.QuickPanelModeSelector
import io.github.ascii2741.xpods.presentation.components.StyledListRow
import io.github.ascii2741.xpods.presentation.components.StyledSwitchTrack
import io.github.ascii2741.xpods.presentation.components.VerticalVolumeSlider
import io.github.ascii2741.xpods.data.AirPodsNotifications
import io.github.ascii2741.xpods.data.NoiseControlMode
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.bluetooth.BluetoothConnectionManager
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs

class QuickSettingsDialogActivity : ComponentActivity() {

    private var airPodsService: AirPodsService? = null
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(className: ComponentName, service: IBinder) {
            val binder = service as AirPodsService.LocalBinder
            airPodsService = binder.getService()
            isBound = true
            Log.d("QSActivity", "Service bound")
            setPanelContent()
        }

        override fun onServiceDisconnected(arg0: ComponentName) {
            isBound = false
            airPodsService = null
            Log.d("QSActivity", "Service unbound")
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.addFlags(WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        window.setGravity(Gravity.BOTTOM)

        Intent(this, AirPodsService::class.java).also { intent ->
            bindService(intent, connection, BIND_AUTO_CREATE)
        }

        setPanelContent()
    }

    /** The service is not Compose state, so the content is set again once it is bound. */
    private fun setPanelContent() {
        val service = airPodsService.takeIf { isBound }
        setContent {
            XpodsTheme {
                DraggableDismissBox(onDismiss = { finish() }) {
                    if (service != null) {
                        QuickPanelContent(service = service)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isBound) {
            unbindService(connection)
            isBound = false
        }
    }
}

/** Scrim with the panel at the bottom. A tap on the scrim or a long vertical drag dismisses it. */
@Composable
fun DraggableDismissBox(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val scrim = Xpods.colors.scrim

    var dragOffset by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val dismissThreshold = 400f

    val animatedOffset = remember { Animatable(0f) }
    val animatedScale = remember { Animatable(1f) }
    val animatedAlpha = remember { Animatable(1f) }

    val backgroundAlpha by animateFloatAsState(
        targetValue = if (isDragging) {
            val dragProgress = (abs(dragOffset) / 800f).coerceIn(0f, 0.8f)
            1f - dragProgress
        } else 1f,
        label = "BackgroundFade"
    )

    LaunchedEffect(isDragging) {
        if (!isDragging) {
            if (abs(dragOffset) < dismissThreshold) {
                val springSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessHigh,
                    visibilityThreshold = 0.1f
                )
                launch { animatedOffset.animateTo(0f, springSpec) }
                launch { animatedScale.animateTo(1f, springSpec) }
                launch { animatedAlpha.animateTo(1f, tween(100)) }
                dragOffset = 0f
            }
        }
    }

    LaunchedEffect(dragOffset, isDragging) {
        if (isDragging) {
            val dragProgress = (abs(dragOffset) / 1000f).coerceIn(0f, 0.5f)

            animatedOffset.snapTo(dragOffset)
            animatedScale.snapTo(1f - dragProgress * 0.3f)
            animatedAlpha.snapTo(1f - dragProgress * 0.7f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrim.copy(alpha = scrim.alpha * backgroundAlpha))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        if (abs(dragOffset) > dismissThreshold) {
                            coroutineScope.launch {
                                val direction = if (dragOffset > 0) 1f else -1f

                                launch {
                                    animatedOffset.animateTo(
                                        direction * 1500f,
                                        tween(350, easing = FastOutSlowInEasing)
                                    )
                                }
                                launch { animatedScale.animateTo(0.7f, tween(350)) }
                                launch { animatedAlpha.animateTo(0f, tween(250)) }

                                kotlinx.coroutines.delay(350)
                                onDismiss()
                            }
                        }
                    },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragOffset += dragAmount
                    }
                )
            }
            // No semantics: TalkBack users close the panel with Back.
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer(
                    translationY = animatedOffset.value,
                    scaleX = animatedScale.value,
                    scaleY = animatedScale.value,
                    alpha = animatedAlpha.value
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            content()
        }
    }
}

/**
 * The quick panel: device name and connection chip, listening-mode chips beside the media volume
 * bar, and the Conversation Awareness switch.
 */
@SuppressLint("UnspecifiedRegisterReceiverFlag")
@Composable
fun QuickPanelContent(service: AirPodsService) {
    val context = LocalContext.current
    val colors = Xpods.colors
    val sharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var currentAncMode by remember { mutableStateOf(NoiseControlMode.TRANSPARENCY) }
    var isConvAwarenessEnabled by remember { mutableStateOf(false) }

    val isOffModeEnabled = remember { sharedPreferences.getBoolean("off_listening_mode", true) }
    val availableModes = remember(isOffModeEnabled) {
        mutableListOf(
            NoiseControlMode.TRANSPARENCY,
            NoiseControlMode.ADAPTIVE,
            NoiseControlMode.NOISE_CANCELLATION
        ).apply {
            if (isOffModeEnabled) {
                add(0, NoiseControlMode.OFF)
            }
        }
    }

    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var currentVolumeInt by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    val animatedVolumeFraction by animateFloatAsState(
        targetValue = currentVolumeInt.toFloat() / maxVolume.toFloat(),
        animationSpec = XpodsMotion.selectionSpring(),
        label = "VolumeAnimation"
    )

    DisposableEffect(service, availableModes) {
        val ancReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == AirPodsNotifications.ANC_DATA) {
                    val newModeOrdinal = intent.getIntExtra("data", NoiseControlMode.TRANSPARENCY.ordinal + 1) - 1
                    val newMode = NoiseControlMode.entries.getOrElse(newModeOrdinal) { NoiseControlMode.TRANSPARENCY }
                    if (availableModes.contains(newMode)) {
                         currentAncMode = newMode
                    } else if (newMode == NoiseControlMode.OFF && !isOffModeEnabled) {
                        currentAncMode = NoiseControlMode.TRANSPARENCY
                    }
                    Log.d("QSActivity", "ANC Receiver updated mode to: $currentAncMode (available: ${availableModes.joinToString()})")
                }
            }
        }
        val filter = IntentFilter(AirPodsNotifications.ANC_DATA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(ancReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(ancReceiver, filter)
        }

        val initialModeOrdinal = service.getANC().minus(1)
        var initialMode = NoiseControlMode.entries.getOrElse(initialModeOrdinal) { NoiseControlMode.TRANSPARENCY }
        if (!availableModes.contains(initialMode)) {
            initialMode = NoiseControlMode.TRANSPARENCY
        }
        currentAncMode = initialMode
        isConvAwarenessEnabled = sharedPreferences.getBoolean("conversation_awareness", true)
        Log.d("QSActivity", "Initial ANC: $currentAncMode, ConvAware: $isConvAwarenessEnabled")

        onDispose {
            context.unregisterReceiver(ancReceiver)
        }
    }

    DisposableEffect(Unit) {
        val volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == "android.media.VOLUME_CHANGED_ACTION") {
                    val newVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if (newVolume != currentVolumeInt) {
                        currentVolumeInt = newVolume
                        Log.d("QSActivity", "Volume Receiver updated volume to: $currentVolumeInt")
                    }
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        context.registerReceiver(volumeReceiver, filter)
        onDispose {
            context.unregisterReceiver(volumeReceiver)
        }
    }

    val deviceName = remember { sharedPreferences.getString("name", "AirPods") ?: "AirPods" }
    // Read once, as the panel opens. Only AirPodsQSService.launchDialogActivity opens it (the
    // activity is not exported), and onClick calls that only while the AirPods are connected.
    val connected = remember { BluetoothConnectionManager.aacpSocket?.isConnected == true }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(XpodsShapes.sheet)
            .background(colors.surface)
            .border(1.dp, colors.hairline, XpodsShapes.sheet)
            // Taps on the panel's own background must not reach the scrim, which dismisses.
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding()
            .padding(XpodsDimens.gutter),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.surfaceHigh, XpodsShapes.badge),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.airpods),
                    contentDescription = null,
                    tint = colors.accentText,
                    modifier = Modifier.size(XpodsDimens.iconSize)
                )
            }
            Text(
                text = deviceName,
                style = Xpods.type.cardTitle,
                color = colors.text,
                modifier = Modifier.weight(1f)
            )
            if (connected) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 26.dp)
                        .background(colors.surfaceHigh, XpodsShapes.chip)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(colors.ok, CircleShape)
                    )
                    Text(
                        text = stringResource(R.string.quick_panel_connected),
                        style = Xpods.type.segmentLabel,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // The volume bar takes the height of the mode chips beside it.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
        ) {
            QuickPanelModeSelector(
                availableModes = availableModes,
                selectedMode = currentAncMode,
                onModeSelected = { newMode ->
                    service.aacpManager.sendControlCommand(
                        identifier = AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value,
                        value = newMode.ordinal + 1
                    )
                    currentAncMode = newMode
                },
                modifier = Modifier.weight(1f)
            )
            VerticalVolumeSlider(
                displayFraction = animatedVolumeFraction,
                maxVolume = maxVolume,
                onVolumeChange = { newVolume ->
                    currentVolumeInt = newVolume
                    try {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, 0)
                    } catch (e: Exception) { Log.e("QSActivity", "Failed to set volume", e) }
                },
                modifier = Modifier
                    .width(72.dp)
                    .fillMaxHeight()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(XpodsShapes.tile)
                .background(colors.backgroundDeep)
                .border(1.dp, colors.hairline, XpodsShapes.tile)
        ) {
            StyledListRow(
                // The whole tile is the switch: one focusable node, read once with its state.
                modifier = Modifier.toggleable(
                    value = isConvAwarenessEnabled,
                    role = Role.Switch,
                    onValueChange = { newState ->
                        service.aacpManager.sendControlCommand(
                            identifier = AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG.value,
                            value = newState
                        )
                        isConvAwarenessEnabled = newState
                    }
                ),
                name = stringResource(R.string.conversation_awareness),
                description = null,
                descriptionAsValue = false,
                index = 0,
                count = 1,
                leadingContent = {
                    Icon(
                        imageVector = XpodsIcons.Mic,
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(XpodsDimens.iconSize)
                    )
                },
                trailing = { StyledSwitchTrack(checked = isConvAwarenessEnabled) }
            )
        }
    }
}
