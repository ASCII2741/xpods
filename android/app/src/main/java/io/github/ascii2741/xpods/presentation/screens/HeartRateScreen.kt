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
import android.provider.Settings
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.delay
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.HeartRateState
import io.github.ascii2741.xpods.health.HealthConnectGateway
import io.github.ascii2741.xpods.health.HeartRateController
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.LiveReading
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StatTile
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListTitle
import io.github.ascii2741.xpods.presentation.components.StyledSlider
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.services.AirPodsService
import kotlin.math.roundToInt

private const val WRITE_HEART_RATE = "android.permission.health.WRITE_HEART_RATE"
private const val NO_VALUE = "—"

/** Ends of the live gauge, from DESIGN's heart-rate card. */
private const val GAUGE_MIN_BPM = 40
private const val GAUGE_MAX_BPM = 180

/**
 * Live heart rate with session statistics, background measurement, alerts and Health Connect.
 * [sensorEnabled] is control 0x30 (first byte 0x01), null when the AirPods did not report it.
 * [airPodsKnown] is false until the connected model and its firmware version are known; Start
 * waits for it, because the firmware picks the command service.
 * Readings are only shown, never logged; statistics live in the service's controller.
 */
@Composable
fun HeartRateScreen(
    service: AirPodsService,
    sensorEnabled: Boolean?,
    onEnableSensor: () -> Unit,
    navigateToWorkout: (() -> Unit)? = null,
    airPodsKnown: Boolean = true
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val controller = service.heartRateController
    val hub = service.heartRateHub
    val hubState by hub.state.collectAsState()
    val monitoring by controller.monitoring.collectAsState()
    val stats by controller.stats.collectAsState()
    val stoppedAt by controller.stoppedAtMillis.collectAsState()
    val connected by service.connected.collectAsState()
    val wearing by service.wearing.collectAsState()
    val preferences = remember(context) {
        context.getSharedPreferences(HeartRateController.PREFS_NAME, Context.MODE_PRIVATE)
    }

    val colors = Xpods.colors

    var background by remember { mutableStateOf(preferences.getBoolean(HeartRateController.PREF_BACKGROUND, false)) }
    // Start time of the measurement this screen has to stop when it is left with background
    // measuring off; 0 = none. A measurement started elsewhere (a workout) is left alone.
    var ownedSession by rememberSaveable { mutableStateOf(0L) }
    // A permission screen covers this one; that is not leaving it.
    var permissionPending by remember { mutableStateOf(false) }

    LifecycleStartEffect(controller) {
        onStopOrDispose {
            val owned = ownedSession != 0L && controller.monitoring.value &&
                controller.stats.value.startedAtMillis == ownedSession
            val recreating = activity?.isChangingConfigurations == true
            if (owned && !background && !permissionPending && !recreating) controller.stop()
        }
    }

    val healthAvailable = remember(context) { HealthConnectGateway.isAvailable(context) }
    var healthGranted by remember { mutableStateOf(isGranted(context, WRITE_HEART_RATE)) }
    var healthEnabled by remember {
        mutableStateOf(preferences.getBoolean(HeartRateController.PREF_HEALTH_CONNECT, false))
    }
    // Health Connect stops showing its request after repeated refusals; once refused, the
    // switch opens Health Connect's own permission screen for Xpods instead.
    var healthRefused by remember { mutableStateOf(false) }
    val healthPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionPending = false
        healthGranted = isGranted(context, WRITE_HEART_RATE)
        if (healthGranted) {
            healthEnabled = true
            preferences.edit { putBoolean(HeartRateController.PREF_HEALTH_CONNECT, true) }
        } else {
            healthRefused = true
            Toast.makeText(context, R.string.hr_health_connect_denied, Toast.LENGTH_SHORT).show()
        }
    }

    var notificationsAllowed by remember { mutableStateOf(isGranted(context, Manifest.permission.POST_NOTIFICATIONS)) }
    // Android shows no dialog any more after two refusals and refuses at once; the switch is
    // then only in the system's notification settings, which the button opens instead.
    var notificationsBlocked by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionPending = false
        notificationsAllowed = granted
        notificationsBlocked = !granted &&
            activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) != true
    }

    LifecycleResumeEffect(context) {
        healthGranted = isGranted(context, WRITE_HEART_RATE)
        notificationsAllowed = isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        // Back from a settings screen opened by a tap here: leaving is leaving again.
        permissionPending = false
        onPauseOrDispose { }
    }

    var high by remember {
        mutableIntStateOf(storedThreshold(preferences.getInt(HeartRateController.PREF_ALERT_HIGH, 0), HeartRateController.HIGH_RANGE))
    }
    var low by remember {
        mutableIntStateOf(storedThreshold(preferences.getInt(HeartRateController.PREF_ALERT_LOW, 0), HeartRateController.LOW_RANGE))
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(monitoring) {
        while (monitoring) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val canStart = connected && wearing && sensorEnabled != false && airPodsKnown
    val buttonEnabled = monitoring || canStart
    val state = hubState
    val reading = (state as? HeartRateState.Reading)?.takeIf { monitoring }
    val message = when {
        !connected -> R.string.hr_not_connected
        sensorEnabled == false -> R.string.heart_rate_sensor_off
        !wearing -> R.string.heart_rate_put_in_ear
        !monitoring && !airPodsKnown -> R.string.hr_reading_info
        !monitoring -> R.string.hr_intro
        else -> when (state) {
            HeartRateState.Idle, HeartRateState.Starting -> R.string.heart_rate_starting
            HeartRateState.Acquiring -> R.string.heart_rate_waiting
            is HeartRateState.Reading -> R.string.hr_measuring
            is HeartRateState.Unavailable -> R.string.heart_rate_unavailable
        }
    }

    val startedAt = stats.startedAtMillis
    val end = if (monitoring) maxOf(now, startedAt) else stoppedAt
    val durationSeconds = if (startedAt > 0 && end >= startedAt) (end - startedAt) / 1_000 else null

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
                .xpodsCard(live = reading != null)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (reading != null || durationSeconds != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (reading != null) LiveChip()
                    Spacer(modifier = Modifier.weight(1f))
                    if (durationSeconds != null) {
                        Text(
                            text = stringResource(R.string.activity_duration, DateUtils.formatElapsedTime(durationSeconds)),
                            // Tabular figures, so the ticking clock does not jitter.
                            style = Xpods.type.description.copy(fontFeatureSettings = "tnum"),
                            color = colors.textTertiary
                        )
                    }
                }
            }
            LiveReading(
                value = reading?.bpm?.toString() ?: NO_VALUE,
                unit = stringResource(R.string.activity_bpm_unit),
                progress = reading?.let {
                    (it.bpm - GAUGE_MIN_BPM).toFloat() / (GAUGE_MAX_BPM - GAUGE_MIN_BPM)
                } ?: 0f,
                live = reading != null
            )
            Text(
                text = stringResource(message),
                style = Xpods.type.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            when {
                connected && sensorEnabled == false -> StyledButton(
                    onClick = onEnableSensor,
                    materialButtonStyle = MaterialButtonStyle.Normal
                ) {
                    Text(stringResource(R.string.heart_rate_enable_sensor))
                }
                monitoring && state is HeartRateState.Unavailable -> StyledButton(
                    onClick = { hub.retry() },
                    materialButtonStyle = MaterialButtonStyle.Normal
                ) {
                    Text(stringResource(R.string.heart_rate_retry))
                }
            }
        }

        StyledButton(
            onClick = {
                // State may have changed since this frame was drawn, so check again here.
                if (controller.monitoring.value) {
                    controller.stop()
                } else if (canStart) {
                    controller.start()
                    ownedSession = controller.stats.value.startedAtMillis
                }
            },
            modifier = Modifier.fillMaxWidth(),
            maxScale = 0.05f,
            // Start is the screen's primary action; Stop is quieter and says so in its label.
            materialButtonStyle = if (monitoring) MaterialButtonStyle.Tonal else MaterialButtonStyle.Filled,
            enabled = buttonEnabled
        ) {
            Text(stringResource(if (monitoring) R.string.heart_rate_stop else R.string.heart_rate_start))
        }

        val hasStats = stats.count > 0
        Column {
            StyledListTitle(stringResource(R.string.hr_section_session))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)
            ) {
                StatTile(
                    label = stringResource(R.string.hr_stat_lowest),
                    value = if (hasStats) stringResource(R.string.heart_rate_bpm, stats.min) else NO_VALUE,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = stringResource(R.string.hr_stat_average),
                    value = if (hasStats) stringResource(R.string.heart_rate_bpm, stats.average) else NO_VALUE,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = stringResource(R.string.hr_stat_highest),
                    value = if (hasStats) stringResource(R.string.heart_rate_bpm, stats.max) else NO_VALUE,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        StyledList(title = stringResource(R.string.hr_section_measurement)) {
            StyledToggle(
                label = stringResource(R.string.hr_background),
                description = stringResource(R.string.hr_background_description),
                checked = background,
                onCheckedChange = { on ->
                    background = on
                    preferences.edit { putBoolean(HeartRateController.PREF_BACKGROUND, on) }
                    // Turned off while measuring: leaving this screen now ends the measurement.
                    if (!on && controller.monitoring.value) {
                        ownedSession = controller.stats.value.startedAtMillis
                    }
                }
            )
            when {
                !BuildConfig.FEATURE_HEALTH_CONNECT -> StyledListItem(
                    name = stringResource(R.string.health_connect_toggle),
                    description = stringResource(R.string.pro3_not_in_play_build),
                    orientation = ListItemOrientation.Vertical
                )
                healthAvailable -> StyledToggle(
                    label = stringResource(R.string.health_connect_toggle),
                    description = stringResource(
                        if (healthGranted) R.string.hr_health_connect_description else R.string.health_connect_grant
                    ),
                    checked = healthEnabled && healthGranted,
                    onCheckedChange = { on ->
                        if (!on) {
                            healthEnabled = false
                            preferences.edit { putBoolean(HeartRateController.PREF_HEALTH_CONNECT, false) }
                        } else if (isGranted(context, WRITE_HEART_RATE)) {
                            healthGranted = true
                            healthEnabled = true
                            preferences.edit { putBoolean(HeartRateController.PREF_HEALTH_CONNECT, true) }
                        } else if (healthRefused && HealthConnectGateway.openPermissionSettings(context)) {
                            // Health Connect may no longer ask; its permission screen for
                            // Xpods still can. Back here, the switch turns on directly.
                            permissionPending = true
                        } else {
                            permissionPending = true
                            healthPermissions.launch(HealthConnectGateway.PERMISSIONS)
                        }
                    }
                )
                else -> StyledListItem(
                    name = stringResource(R.string.health_connect_toggle),
                    description = stringResource(R.string.health_connect_unavailable),
                    orientation = ListItemOrientation.Vertical
                )
            }
        }

        ThresholdSlider(
            label = stringResource(R.string.hr_alert_high),
            bpm = high,
            range = HeartRateController.HIGH_RANGE,
            offSpan = 10,
            description = if (high == 0) {
                stringResource(R.string.hr_alert_off)
            } else {
                stringResource(R.string.hr_alert_above, high)
            },
            onChange = { value ->
                if (value != high) {
                    high = value
                    preferences.edit { putInt(HeartRateController.PREF_ALERT_HIGH, value) }
                }
            }
        )

        ThresholdSlider(
            label = stringResource(R.string.hr_alert_low),
            bpm = low,
            range = HeartRateController.LOW_RANGE,
            offSpan = 5,
            description = if (low == 0) {
                stringResource(R.string.hr_alert_off)
            } else {
                stringResource(R.string.hr_alert_below, low)
            },
            onChange = { value ->
                if (value != low) {
                    low = value
                    preferences.edit { putInt(HeartRateController.PREF_ALERT_LOW, value) }
                }
            }
        )

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.hr_alert_note),
                style = Xpods.type.description,
                color = colors.textTertiary
            )
            if ((high != 0 || low != 0) && !notificationsAllowed) {
                Text(
                    text = stringResource(R.string.hr_notifications_needed),
                    style = Xpods.type.description,
                    color = colors.error
                )
                StyledButton(
                    onClick = {
                        permissionPending = true
                        if (!notificationsBlocked || !openAppNotificationSettings(context)) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    materialButtonStyle = MaterialButtonStyle.Normal
                ) {
                    Text(
                        stringResource(
                            if (notificationsBlocked) R.string.hr_open_notification_settings else R.string.hr_allow_notifications
                        )
                    )
                }
            }
            Text(
                text = stringResource(R.string.hr_medical_note),
                style = Xpods.type.description,
                color = colors.textTertiary
            )
        }

        if (navigateToWorkout != null) {
            StyledListItem(
                name = stringResource(R.string.hr_start_workout),
                onClick = navigateToWorkout
            )
        }
    }
}

/** DESIGN chip: "Live" with a status dot, so the live state is named and not only coloured. */
@Composable
private fun LiveChip() {
    val colors = Xpods.colors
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
            text = stringResource(R.string.activity_live),
            style = Xpods.type.segmentLabel,
            color = colors.textSecondary
        )
    }
}

/**
 * Alert limit slider. The left end below [range] means off (0). The slider keeps its own
 * continuous position so slow drags move it; only the rounded limit is reported.
 */
@Composable
private fun ThresholdSlider(
    label: String,
    bpm: Int,
    range: IntRange,
    offSpan: Int,
    description: String,
    onChange: (Int) -> Unit
) {
    val start = (range.first - offSpan).toFloat()
    var position by remember { mutableFloatStateOf(if (bpm == 0) start else bpm.toFloat()) }
    StyledSlider(
        label = label,
        value = position,
        onValueChange = {
            position = it
            onChange(thresholdFromSlider(it, range))
        },
        valueRange = start..range.last.toFloat(),
        // The current value once, inside the card; the scale end only while off, as the sentence is long.
        startLabel = description,
        endLabel = if (bpm == 0) stringResource(R.string.heart_rate_bpm, range.last) else null,
        independent = true
    )
}

private fun thresholdFromSlider(position: Float, range: IntRange): Int {
    val bpm = position.roundToInt()
    return if (bpm < range.first) 0 else bpm.coerceAtMost(range.last)
}

/** A stored limit outside its range (or 0) is off. */
private fun storedThreshold(value: Int, range: IntRange): Int = if (value > 0) value.coerceIn(range) else 0

private fun isGranted(context: Context, permission: String): Boolean =
    context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

/** The system's notification settings for Xpods; false when they could not be opened. */
private fun openAppNotificationSettings(context: Context): Boolean = try {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    )
    true
} catch (_: ActivityNotFoundException) {
    false
}
