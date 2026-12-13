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
import android.content.Context
import android.content.pm.PackageManager
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.find.FindMyTone
import io.github.ascii2741.xpods.find.LastSeen
import io.github.ascii2741.xpods.find.LastSeenStore
import io.github.ascii2741.xpods.find.LeftBehindMonitor
import io.github.ascii2741.xpods.find.NearbySignal
import io.github.ascii2741.xpods.presentation.components.ConfirmationDialog
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.services.AirPodsService

/** Refresh period of the signal meter and the relative last-seen time. */
private const val FIND_POLL_MS = 1_000L

/**
 * Finding help built only on Android audio, stored state and the BLE adverts the app already
 * scans: a tone through the connected AirPods, the state at the last disconnect, an optional
 * left-behind notification and a signal meter. Not Apple Find My; no location is used.
 * [service] is null while the service is not bound (or in demo mode); the stored parts still show.
 */
@Composable
fun FindScreen(service: AirPodsService?) {
    val context = LocalContext.current

    val connectedFlow: StateFlow<Boolean> = remember(service) { service?.connected ?: MutableStateFlow(false) }
    val wearingFlow: StateFlow<Boolean> = remember(service) { service?.wearing ?: MutableStateFlow(false) }
    val connected by connectedFlow.collectAsState()
    val wearing by wearingFlow.collectAsState()

    val store = remember(context) { LastSeenStore(context) }
    var lastSeen by remember(store) { mutableStateOf(store.load()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var bars by remember { mutableIntStateOf(0) }

    // One tick refreshes the relative time, the stored record (written by the service on
    // disconnect) and the signal meter.
    LaunchedEffect(service, store) {
        while (true) {
            val time = System.currentTimeMillis()
            now = time
            lastSeen = store.load()
            val status = runCatching { service?.bleManager?.getMostRecentStatus() }.getOrNull()
            bars = if (status == null) 0 else NearbySignal.bars(status.rssi, status.lastSeen, time)
            delay(FIND_POLL_MS)
        }
    }

    val tone = remember(service) { service?.let { FindToneController(context.applicationContext, it) } }
    var confirmSide by remember { mutableStateOf<FindMyTone.Side?>(null) }
    var toneMessage by remember { mutableIntStateOf(0) }

    // Leaving the screen always stops the tone and gives ear detection back to the service.
    DisposableEffect(tone) {
        onDispose { tone?.stop() }
    }
    LaunchedEffect(tone, connected) {
        if (!connected) {
            tone?.stop()
            confirmSide = null
        }
    }
    // A bud that goes into an ear while a tone started out of the ears stops it.
    LaunchedEffect(tone, wearing) {
        if (wearing) tone?.stopIfStartedOutOfEar()
    }

    fun startTone(side: FindMyTone.Side) {
        val controller = tone
        // Not connected: the section description already says so.
        if (controller == null || !connected) return
        toneMessage = if (controller.start(side, inEar = wearing)) 0 else R.string.find_no_output
    }

    // List items may keep their first click handler, so route clicks through updated state.
    val requestPlay by rememberUpdatedState<(FindMyTone.Side) -> Unit> { side ->
        toneMessage = 0
        if (tone != null && connected && wearing) {
            // The tone ramps to full scale: confirm before playing into an ear.
            confirmSide = side
        } else {
            startTone(side)
        }
    }
    val requestStop by rememberUpdatedState<() -> Unit> { tone?.stop() }

    val settings = remember(context) {
        context.getSharedPreferences(LeftBehindMonitor.PREFS_NAME, Context.MODE_PRIVATE)
    }
    var leftBehind by remember(settings) {
        mutableStateOf(settings.getBoolean(LeftBehindMonitor.PREF_LEFT_BEHIND, false))
    }
    var notificationsDenied by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsDenied = !it
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // (1) Play sound. The Apple-style list item reads `enabled` and `onClick` only when its
        // gesture handler is first created, so the lists below are re-created when those change.
        val playing = tone?.playing
        key(connected, playing) {
            StyledList(
                title = stringResource(R.string.find_play_sound_title),
                description = stringResource(if (connected) R.string.find_play_description else R.string.find_not_connected)
            ) {
                StyledListItem(
                    name = stringResource(R.string.find_play_both),
                    onClick = { requestPlay(FindMyTone.Side.BOTH) },
                    enabled = connected,
                    selected = playing == FindMyTone.Side.BOTH
                )
                StyledListItem(
                    name = stringResource(R.string.find_play_left),
                    onClick = { requestPlay(FindMyTone.Side.LEFT) },
                    enabled = connected,
                    selected = playing == FindMyTone.Side.LEFT
                )
                StyledListItem(
                    name = stringResource(R.string.find_play_right),
                    onClick = { requestPlay(FindMyTone.Side.RIGHT) },
                    enabled = connected,
                    selected = playing == FindMyTone.Side.RIGHT
                )
                StyledListItem(
                    name = stringResource(R.string.find_stop),
                    onClick = { requestStop() },
                    enabled = playing != null,
                    selected = false
                )
            }
        }
        if (toneMessage != 0) {
            FindNote(stringResource(toneMessage), error = true)
        }

        // (2) Last seen
        val record = lastSeen
        key(connected, record != null) {
            StyledList(
                title = stringResource(R.string.find_last_seen_title),
                description = stringResource(R.string.find_last_seen_description)
            ) {
                when {
                    connected -> StyledListItem(name = stringResource(R.string.find_last_seen_connected))
                    record == null -> StyledListItem(name = stringResource(R.string.find_last_seen_none))
                    else -> {
                        StyledListItem(
                            name = stringResource(R.string.find_last_seen_when),
                            description = findRelativeTime(record.atMillis, now)
                        )
                        StyledListItem(
                            name = stringResource(R.string.find_last_seen_state),
                            description = stringResource(findStateText(record))
                        )
                        StyledListItem(
                            name = stringResource(R.string.find_last_seen_battery),
                            description = findBatteryText(record),
                            orientation = ListItemOrientation.Vertical
                        )
                    }
                }
                if (record != null) {
                    StyledListItem(
                        name = stringResource(R.string.find_last_seen_clear),
                        onClick = {
                            store.clear()
                            lastSeen = null
                        },
                        selected = false
                    )
                }
            }
        }

        // (3) Left-behind alert
        StyledList(title = stringResource(R.string.find_alerts_title)) {
            StyledToggle(
                label = stringResource(R.string.find_left_behind_toggle),
                description = stringResource(R.string.find_left_behind_description),
                checked = leftBehind,
                onCheckedChange = { enabled ->
                    leftBehind = enabled
                    settings.edit { putBoolean(LeftBehindMonitor.PREF_LEFT_BEHIND, enabled) }
                    notificationsDenied = false
                    if (enabled && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }
        if (notificationsDenied && leftBehind) {
            FindNote(stringResource(R.string.find_notifications_denied), error = true)
        }

        // (4) Nearby signal
        StyledList(
            title = stringResource(R.string.find_nearby_title),
            description = stringResource(R.string.find_nearby_description)
        ) {
            StyledListItem(
                name = stringResource(findSignalLabel(bars)),
                trailingContent = { FindSignalBars(bars) }
            )
        }

        // (5) Not Apple Find My
        FindNote(stringResource(R.string.find_not_apple), error = false)
    }

    confirmSide?.let { side ->
        ConfirmationDialog(
            // Shown while a side waits for confirmation; closing it clears the side.
            showDialog = remember { mutableStateOf(true) },
            title = stringResource(R.string.find_in_ear_title),
            message = stringResource(R.string.find_in_ear_warning),
            confirmText = stringResource(R.string.find_play_anyway),
            dismissText = stringResource(android.R.string.cancel),
            onConfirm = {
                confirmSide = null
                startTone(side)
            },
            onDismiss = { confirmSide = null }
        )
    }
}

/**
 * Plays at most one tone and holds the service's ear-detection override only while it plays,
 * so the app's own ear-detection pause and in-case A2DP disconnect do not cut the tone.
 * Main thread only.
 */
private class FindToneController(private val context: Context, private val service: AirPodsService) {
    var playing by mutableStateOf<FindMyTone.Side?>(null)
        private set
    private var handle: AutoCloseable? = null
    private var ownsOverride = false
    private var startedInEar = false

    /** false when nothing could be played (no A2DP output to the AirPods). */
    fun start(side: FindMyTone.Side, inEar: Boolean): Boolean {
        stop()
        service.suppressEarDetectionActions = true
        ownsOverride = true
        var started: AutoCloseable? = null
        started = try {
            FindMyTone.start(context, side) {
                // Ended by itself (output gone, time limit); ignore a callback from an older tone.
                if (handle === started) stop()
            }
        } catch (_: RuntimeException) {
            FindMyTone.Unavailable
        }
        if (started === FindMyTone.Unavailable) {
            stop()
            return false
        }
        handle = started
        playing = side
        startedInEar = inEar
        return true
    }

    fun stopIfStartedOutOfEar() {
        if (playing != null && !startedInEar) stop()
    }

    /** Idempotent; always returns the ear-detection override it took. */
    fun stop() {
        handle?.close()
        handle = null
        playing = null
        startedInEar = false
        if (ownsOverride) {
            ownsOverride = false
            service.suppressEarDetectionActions = false
        }
    }
}

@Composable
private fun FindNote(text: String, error: Boolean) {
    Text(
        text = text,
        style = Xpods.type.description,
        color = if (error) Xpods.colors.error else Xpods.colors.textTertiary,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

/** Corners of one 6dp-wide signal bar: a glyph, far smaller than any XpodsShapes surface. */
private val SignalBarShape = RoundedCornerShape(2.dp)

/** Lit bars carry the signal gradient; the count and the row label say the same without colour. */
@Composable
private fun FindSignalBars(bars: Int) {
    val description = stringResource(R.string.find_signal_bars, bars, NearbySignal.MAX_BARS)
    val on = Xpods.colors.accentBrush
    val off = Xpods.colors.surfaceTop
    Row(
        modifier = Modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        for (step in 1..NearbySignal.MAX_BARS) {
            Box(
                modifier = Modifier
                    .size(width = 6.dp, height = (4 + 4 * step).dp)
                    .then(
                        if (step <= bars) Modifier.background(on, SignalBarShape) else Modifier.background(off, SignalBarShape)
                    )
            )
        }
    }
}

@StringRes
private fun findSignalLabel(bars: Int): Int = when (bars) {
    5 -> R.string.find_signal_5
    4 -> R.string.find_signal_4
    3 -> R.string.find_signal_3
    2 -> R.string.find_signal_2
    1 -> R.string.find_signal_1
    else -> R.string.find_signal_none
}

@StringRes
private fun findStateText(record: LastSeen): Int = when {
    record.wasWearing -> R.string.find_state_wearing
    record.inCase -> R.string.find_state_in_case
    else -> R.string.find_state_out_of_case
}

@Composable
private fun findRelativeTime(atMillis: Long, nowMillis: Long): String {
    val at = minOf(atMillis, nowMillis)
    return if (nowMillis - at < DateUtils.MINUTE_IN_MILLIS) {
        stringResource(R.string.find_just_now)
    } else {
        DateUtils.getRelativeTimeSpanString(at, nowMillis, DateUtils.MINUTE_IN_MILLIS).toString()
    }
}

@Composable
private fun findBatteryText(record: LastSeen): String {
    val parts = listOfNotNull(
        record.left?.let { stringResource(R.string.find_battery_left, it) },
        record.right?.let { stringResource(R.string.find_battery_right, it) },
        record.case?.let { stringResource(R.string.find_battery_case, it) }
    )
    return if (parts.isEmpty()) stringResource(R.string.find_battery_unknown) else parts.joinToString(" · ")
}
