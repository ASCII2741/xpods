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

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.health.connect.datatypes.ExerciseSessionType
import android.text.format.DateUtils
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.bluetooth.HeartRateState
import io.github.ascii2741.xpods.health.HealthConnectGateway
import io.github.ascii2741.xpods.health.HeartRateController
import io.github.ascii2741.xpods.health.WorkoutStats
import io.github.ascii2741.xpods.presentation.components.ConfirmationDialog
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.LiveReading
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StatTile
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListScope
import io.github.ascii2741.xpods.presentation.components.StyledListTitle
import io.github.ascii2741.xpods.presentation.components.StyledSlider
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.services.AirPodsService
import java.util.IdentityHashMap
import kotlin.math.roundToInt

/** Maximum heart rate the zones are based on. Int in [WORKOUT_MAX_HR_RANGE], default 190. */
private const val PREF_WORKOUT_MAX_HR = "workout_max_hr"
/** Last chosen workout type, as its ExerciseSessionType value. */
private const val PREF_WORKOUT_TYPE = "workout_type"
private val WORKOUT_MAX_HR_RANGE = 120..220
private const val WORKOUT_NO_VALUE = "—"
private const val WORKOUT_DEFAULT_MODEL = "AirPods"

/**
 * The workout types on offer with their Health Connect ExerciseSessionType. The constants are
 * compile-time ints that end up in this class, so API 33 never loads ExerciseSessionType.
 */
@SuppressLint("InlinedApi")
private enum class WorkoutType(val exerciseType: Int, @param:StringRes val label: Int) {
    WALKING(ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING, R.string.workout_type_walking),
    RUNNING(ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING, R.string.workout_type_running),
    BIKING(ExerciseSessionType.EXERCISE_SESSION_TYPE_BIKING, R.string.workout_type_biking),
    STRENGTH_TRAINING(
        ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING,
        R.string.workout_type_strength
    ),
    OTHER_WORKOUT(ExerciseSessionType.EXERCISE_SESSION_TYPE_OTHER_WORKOUT, R.string.workout_type_other)
}

/**
 * Heart-rate workout: pick a type, start, and follow the active time, live heart rate, zone,
 * average and highest heart rate. The workout keeps running when this screen is left or the
 * display turns off, and ends only with End workout. The session is then saved to Health Connect
 * when Save to Health Connect is on; the heart rate itself goes there through the heart-rate
 * controller. Readings are shown, never logged.
 */
@Composable
fun WorkoutScreen(service: AirPodsService) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val preferences = remember(context) { workoutPreferences(context) }
    var session by remember(service) { mutableStateOf(WorkoutSession.of(service)) }
    val current = session
    val phase = current?.phase?.collectAsState()?.value
    val inProgress = current != null && phase != WorkoutSession.Phase.ENDED

    // Back during a workout asks first. Leaving never stops the workout; the top bar's back
    // button does not pass through back handlers and leaves it running as well.
    val confirmLeave = remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    BackHandler(enabled = inProgress && !leaving) { confirmLeave.value = true }
    LaunchedEffect(leaving) {
        // Runs after the handler above was disabled, so this back reaches the navigation.
        if (leaving) backDispatcher?.onBackPressed()
    }

    // A summary is shown once: leaving the screen forgets it. Its Health Connect save carries on.
    DisposableEffect(service) {
        onDispose {
            if (activity?.isChangingConfigurations != true) WorkoutSession.forgetEnded(service)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!BuildConfig.FEATURE_HEART_RATE) {
                // Live heart rate is off in this build; the Heart Rate entry is hidden as well.
                StyledListItem(
                    name = stringResource(R.string.heart_rate),
                    onClick = null,
                    description = stringResource(R.string.pro3_not_in_play_build),
                    orientation = ListItemOrientation.Vertical
                )
            } else if (current == null) {
                WorkoutSetup(
                    service = service,
                    preferences = preferences,
                    onStart = { type, maxHeartRate ->
                        session = WorkoutSession.start(service, type, maxHeartRate, System.currentTimeMillis())
                    }
                )
            } else if (phase == WorkoutSession.Phase.ENDED) {
                WorkoutSummary(
                    session = current,
                    onDone = {
                        WorkoutSession.forgetEnded(service)
                        session = null
                    }
                )
            } else {
                WorkoutLive(
                    service = service,
                    session = current,
                    paused = phase == WorkoutSession.Phase.PAUSED
                )
            }
        }

        ConfirmationDialog(
            showDialog = confirmLeave,
            title = stringResource(R.string.workout_leave_title),
            message = stringResource(R.string.workout_leave_message),
            confirmText = stringResource(R.string.workout_leave),
            dismissText = stringResource(R.string.workout_stay),
            onConfirm = {
                confirmLeave.value = false
                leaving = true
            },
            onDismiss = { confirmLeave.value = false }
        )
    }
}

@Composable
private fun WorkoutSetup(
    service: AirPodsService,
    preferences: SharedPreferences,
    onStart: (WorkoutType, Int) -> Unit
) {
    val context = LocalContext.current
    val connected by service.connected.collectAsState()
    val wearing by service.wearing.collectAsState()
    val sensorEnabled = rememberWorkoutSensorState(service, connected)
    var type by remember { mutableStateOf(storedWorkoutType(preferences)) }
    var maxHeartRate by remember { mutableIntStateOf(storedMaxHeartRate(preferences)) }
    // The slider keeps its own continuous position so slow drags move it.
    var sliderPosition by remember { mutableFloatStateOf(maxHeartRate.toFloat()) }

    // Health Connect access can change on another screen or in the system settings.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    val healthConnectNote = remember(resumes) { workoutHealthConnectNote(context) }
    // Health Connect stops showing its request after repeated refusals; once refused, the
    // button opens Health Connect's own permission screen for Xpods instead.
    var healthRefused by remember { mutableStateOf(false) }
    // The Heart Rate screen turns its switch on with only the heart-rate permission granted.
    val healthPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        resumes++
        if (!HealthConnectGateway.hasPermissions(context)) healthRefused = true
    }

    StyledList(title = stringResource(R.string.workout_type_title)) {
        WorkoutType.entries.forEach { option ->
            StyledListItem(
                name = stringResource(option.label),
                onClick = { type = option },
                selected = option == type
            )
        }
    }

    StyledSlider(
        label = stringResource(R.string.workout_max_hr),
        value = sliderPosition,
        onValueChange = {
            sliderPosition = it
            val bpm = it.roundToInt().coerceIn(WORKOUT_MAX_HR_RANGE)
            if (bpm != maxHeartRate) {
                maxHeartRate = bpm
                preferences.edit { putInt(PREF_WORKOUT_MAX_HR, bpm) }
            }
        },
        valueRange = WORKOUT_MAX_HR_RANGE.first.toFloat()..WORKOUT_MAX_HR_RANGE.last.toFloat(),
        startLabel = stringResource(R.string.heart_rate_bpm, WORKOUT_MAX_HR_RANGE.first),
        endLabel = stringResource(R.string.heart_rate_bpm, WORKOUT_MAX_HR_RANGE.last),
        description = stringResource(R.string.workout_max_hr_description, maxHeartRate),
        independent = true
    )

    WorkoutCard {
        val message = when {
            !connected -> R.string.workout_not_connected
            sensorEnabled == false -> R.string.heart_rate_sensor_off
            !wearing -> R.string.heart_rate_put_in_ear
            else -> R.string.workout_ready
        }
        Text(
            text = stringResource(message),
            style = Xpods.type.body,
            color = Xpods.colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (connected && sensorEnabled == false) {
            WorkoutTextButton(stringResource(R.string.heart_rate_enable_sensor)) { enableWorkoutSensor(service) }
        }
    }

    WorkoutButton(
        text = stringResource(R.string.workout_start),
        onClick = {
            preferences.edit { putInt(PREF_WORKOUT_TYPE, type.exerciseType) }
            onStart(type, maxHeartRate)
        },
        style = MaterialButtonStyle.Filled,
        modifier = Modifier.fillMaxWidth(),
        // A workout without AirPods would have no heart rate; once started it survives disconnects.
        enabled = connected && sensorEnabled != false
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        WorkoutFootnote(stringResource(healthConnectNote))
        if (healthConnectNote == R.string.workout_health_connect_permission) {
            WorkoutTextButton(stringResource(R.string.health_connect_grant)) {
                if (!healthRefused || !HealthConnectGateway.openPermissionSettings(context)) {
                    healthPermissions.launch(HealthConnectGateway.PERMISSIONS)
                }
            }
        }
        WorkoutFootnote(stringResource(R.string.hr_medical_note))
    }
}

@Composable
private fun WorkoutLive(service: AirPodsService, session: WorkoutSession, paused: Boolean) {
    val hub = service.heartRateHub
    val controller = service.heartRateController
    val hubState by hub.state.collectAsState()
    val monitoring by controller.monitoring.collectAsState()
    val connected by service.connected.collectAsState()
    val wearing by service.wearing.collectAsState()
    val sensorEnabled = rememberWorkoutSensorState(service, connected)
    val revision by session.revision.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(session, paused, lifecycleOwner) {
        now = System.currentTimeMillis()
        if (paused) return@LaunchedEffect
        // Only while visible; the workout itself does not depend on this clock.
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                // Wake up at the next whole second of active time so the clock never skips one.
                delay(1_000 - session.stats.activeMillis(now) % 1_000)
            }
        }
    }
    val figures = remember(session, revision, now, paused) { session.stats.figures(now) }

    val state = hubState
    val reading = (state as? HeartRateState.Reading)?.takeIf { monitoring && connected }
    val message = when {
        !connected -> R.string.workout_reconnecting
        sensorEnabled == false -> R.string.heart_rate_sensor_off
        !monitoring -> R.string.workout_not_measuring
        !wearing -> R.string.heart_rate_put_in_ear
        else -> when (state) {
            HeartRateState.Idle, HeartRateState.Starting -> R.string.heart_rate_starting
            HeartRateState.Acquiring -> R.string.heart_rate_waiting
            is HeartRateState.Reading -> if (paused) R.string.workout_paused_note else R.string.hr_measuring
            is HeartRateState.Unavailable -> R.string.heart_rate_unavailable
        }
    }

    WorkoutCard(live = !paused) {
        LiveReading(
            value = DateUtils.formatElapsedTime(figures.activeMillis / 1_000),
            unit = stringResource(session.type.label),
            live = !paused
        )
        if (paused) {
            Text(
                text = stringResource(R.string.workout_paused),
                style = Xpods.type.rowTitle,
                color = Xpods.colors.warn
            )
        }
    }

    WorkoutCard(live = reading != null) {
        LiveReading(
            value = reading?.bpm?.toString() ?: WORKOUT_NO_VALUE,
            unit = stringResource(R.string.activity_bpm_unit),
            // Share of the maximum heart rate the zones are based on.
            progress = reading?.let { it.bpm.toFloat() / session.stats.maxHeartRate } ?: 0f,
            live = reading != null
        )
        if (reading != null) {
            val zone = session.stats.zoneOf(reading.bpm)
            Text(
                text = if (zone == 0) {
                    stringResource(R.string.workout_zone_below)
                } else {
                    stringResource(R.string.workout_zone, zone)
                },
                style = Xpods.type.cardTitle,
                color = Xpods.colors.text
            )
        }
        Text(
            text = stringResource(message),
            style = Xpods.type.body,
            color = Xpods.colors.textSecondary,
            textAlign = TextAlign.Center
        )
        when {
            connected && sensorEnabled == false ->
                WorkoutTextButton(stringResource(R.string.heart_rate_enable_sensor)) { enableWorkoutSensor(service) }
            connected && !monitoring ->
                WorkoutTextButton(stringResource(R.string.workout_measure)) { controller.start() }
            connected && state is HeartRateState.Unavailable ->
                WorkoutTextButton(stringResource(R.string.heart_rate_retry)) { hub.retry() }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WorkoutButton(
            text = stringResource(if (paused) R.string.workout_resume else R.string.workout_pause),
            onClick = {
                // Read the phase at the press: the button may still show the previous one.
                val at = System.currentTimeMillis()
                if (session.phase.value == WorkoutSession.Phase.PAUSED) session.resume(at) else session.pause(at)
            },
            style = MaterialButtonStyle.Filled,
            modifier = Modifier.weight(1f)
        )
        WorkoutButton(
            text = stringResource(R.string.workout_end),
            onClick = { session.end(System.currentTimeMillis()) },
            style = MaterialButtonStyle.Tonal,
            modifier = Modifier.weight(1f)
        )
    }

    WorkoutFigureLists(session.stats, figures)
    WorkoutFootnote(stringResource(R.string.workout_zone_note, session.stats.maxHeartRate))
}

@Composable
private fun WorkoutSummary(session: WorkoutSession, onDone: () -> Unit) {
    val context = LocalContext.current
    val save by session.save.collectAsState()
    // The workout has ended: its figures no longer change.
    val figures = remember(session) { session.stats.figures(session.endedAtMillis) }
    // As in the setup: after a refusal the button opens Health Connect's permission screen.
    var healthRefused by remember { mutableStateOf(false) }
    val healthPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (HealthConnectGateway.hasPermissions(context)) {
            session.retrySave()
        } else {
            healthRefused = true
        }
    }
    // Back from Health Connect's permission screen with access allowed: save now.
    LifecycleResumeEffect(session) {
        if (session.save.value == WorkoutSession.Save.NO_PERMISSION && HealthConnectGateway.hasPermissions(context)) {
            session.retrySave()
        }
        onPauseOrDispose { }
    }

    WorkoutCard {
        Text(
            text = stringResource(R.string.workout_summary_title),
            style = Xpods.type.cardTitle,
            color = Xpods.colors.text
        )
        LiveReading(
            value = DateUtils.formatElapsedTime(figures.activeMillis / 1_000),
            unit = stringResource(session.type.label),
            live = false
        )
        Text(
            text = DateUtils.formatDateRange(
                context,
                session.stats.startMillis,
                session.endedAtMillis,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
            ),
            style = Xpods.type.description,
            color = Xpods.colors.textTertiary,
            textAlign = TextAlign.Center
        )
    }

    WorkoutFigureLists(session.stats, figures)

    val outcome = save
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val text = when (outcome) {
            null, WorkoutSession.Save.SAVING -> stringResource(R.string.workout_saving)
            WorkoutSession.Save.SAVED -> stringResource(R.string.workout_saved)
            WorkoutSession.Save.FAILED -> stringResource(R.string.workout_not_saved)
            WorkoutSession.Save.TOO_SHORT -> stringResource(
                R.string.workout_too_short,
                (WorkoutSession.MIN_SAVED_ACTIVE_MS / 1_000).toInt()
            )
            WorkoutSession.Save.OFF -> stringResource(R.string.workout_health_connect_hint)
            WorkoutSession.Save.NO_PERMISSION -> stringResource(R.string.workout_health_connect_permission_needed)
            WorkoutSession.Save.UNAVAILABLE -> stringResource(R.string.health_connect_unavailable)
            WorkoutSession.Save.PLAY -> stringResource(R.string.workout_health_connect_play)
        }
        WorkoutFootnote(
            text = text,
            color = if (outcome == WorkoutSession.Save.FAILED) Xpods.colors.error else Xpods.colors.textTertiary
        )
        if (outcome == WorkoutSession.Save.FAILED) {
            WorkoutTextButton(stringResource(R.string.heart_rate_retry)) { session.retrySave() }
        } else if (outcome == WorkoutSession.Save.NO_PERMISSION) {
            WorkoutTextButton(stringResource(R.string.health_connect_grant)) {
                if (!healthRefused || !HealthConnectGateway.openPermissionSettings(context)) {
                    healthPermissions.launch(HealthConnectGateway.PERMISSIONS)
                }
            }
        }
    }

    WorkoutButton(
        text = stringResource(R.string.workout_done),
        onClick = onDone,
        style = MaterialButtonStyle.Filled,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Average and highest heart rate, then the time in each zone with its bpm range. */
@Composable
private fun WorkoutFigureLists(stats: WorkoutStats, figures: WorkoutFigures) {
    val hasReadings = figures.readings > 0
    Column {
        StyledListTitle(stringResource(R.string.workout_section_stats))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)
        ) {
            StatTile(
                label = stringResource(R.string.hr_stat_average),
                value = if (hasReadings) stringResource(R.string.heart_rate_bpm, figures.average) else WORKOUT_NO_VALUE,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = stringResource(R.string.hr_stat_highest),
                value = if (hasReadings) stringResource(R.string.heart_rate_bpm, figures.max) else WORKOUT_NO_VALUE,
                modifier = Modifier.weight(1f)
            )
        }
    }
    StyledList(title = stringResource(R.string.workout_section_zones)) {
        for (zone in 1..WorkoutStats.ZONES) {
            val first = stats.zoneStart(zone)
            WorkoutValueItem(
                name = stringResource(R.string.workout_zone, zone),
                description = if (zone < WorkoutStats.ZONES) {
                    stringResource(R.string.workout_zone_range, first, stats.zoneStart(zone + 1) - 1)
                } else {
                    stringResource(R.string.workout_zone_from, first)
                },
                value = DateUtils.formatElapsedTime(figures.zoneSeconds[zone - 1].toLong())
            )
        }
    }
}

@Composable
private fun StyledListScope.WorkoutValueItem(name: String, value: String, description: String? = null) {
    StyledListItem(
        name = name,
        description = description,
        orientation = if (description == null) ListItemOrientation.Horizontal else ListItemOrientation.Vertical,
        trailingContent = {
            Text(
                text = value,
                // Tabular figures, so the zone times do not jitter as they count.
                style = Xpods.type.body.copy(fontFeatureSettings = "tnum"),
                color = Xpods.colors.textSecondary
            )
        }
    )
}

/** Card for the setup message, the live figures and the summary; [live] lights it while the workout counts. */
@Composable
private fun WorkoutCard(live: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .xpodsCard(live = live)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun WorkoutButton(
    text: String,
    onClick: () -> Unit,
    style: MaterialButtonStyle,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    StyledButton(
        // State may have changed since this frame was drawn, so check again here.
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        maxScale = 0.05f,
        enabled = enabled,
        materialButtonStyle = style
    ) {
        Text(text = text)
    }
}

/** A text-only action under a message or footnote. */
@Composable
private fun WorkoutTextButton(text: String, onClick: () -> Unit) {
    StyledButton(onClick = onClick, materialButtonStyle = MaterialButtonStyle.Normal) {
        Text(text = text)
    }
}

@Composable
private fun WorkoutFootnote(
    text: String,
    color: Color = Xpods.colors.textTertiary
) {
    Text(
        text = text,
        style = Xpods.type.description,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    )
}

/** Control 0x30 of the AirPods: true = sensor on, false = off, null = not reported. Follows changes. */
@Composable
private fun rememberWorkoutSensorState(service: AirPodsService, connected: Boolean): Boolean? {
    val id = AACPManager.Companion.ControlCommandIdentifiers.HRM_STATE
    var value by remember(service, connected) {
        mutableStateOf(service.aacpManager.getControlCommandStatus(id)?.value?.firstOrNull())
    }
    DisposableEffect(service, connected) {
        val listener = object : AACPManager.ControlCommandListener {
            override fun onControlCommandReceived(controlCommand: AACPManager.ControlCommand) {
                value = controlCommand.value.firstOrNull()
            }
        }
        service.aacpManager.registerControlCommandListener(id, listener)
        onDispose { service.aacpManager.unregisterControlCommandListener(id, listener) }
    }
    return value?.let { it == 0x01.toByte() }
}

private fun enableWorkoutSensor(service: AirPodsService) {
    service.aacpManager.sendControlCommand(
        AACPManager.Companion.ControlCommandIdentifiers.HRM_STATE.value,
        true
    )
}

/** What the screen shows of a [WorkoutStats] at one moment. Holds bpm values: never log it. */
private data class WorkoutFigures(
    val activeMillis: Long,
    val readings: Int,
    val average: Int,
    val max: Int,
    val zoneSeconds: List<Int>
) {
    override fun toString(): String = "WorkoutFigures(activeMillis=$activeMillis, readings=$readings)"
}

private fun WorkoutStats.figures(now: Long) = WorkoutFigures(
    activeMillis = activeMillis(now),
    readings = sampleCount,
    average = average,
    max = max,
    zoneSeconds = zoneSeconds().toList()
)

private fun workoutPreferences(context: Context): SharedPreferences =
    context.getSharedPreferences(HeartRateController.PREFS_NAME, Context.MODE_PRIVATE)

private fun storedWorkoutType(preferences: SharedPreferences): WorkoutType {
    val stored = preferences.getInt(PREF_WORKOUT_TYPE, WorkoutType.WALKING.exerciseType)
    return WorkoutType.entries.firstOrNull { it.exerciseType == stored } ?: WorkoutType.WALKING
}

private fun storedMaxHeartRate(preferences: SharedPreferences): Int =
    preferences.getInt(PREF_WORKOUT_MAX_HR, WorkoutStats.DEFAULT_MAX_HEART_RATE).coerceIn(WORKOUT_MAX_HR_RANGE)

/**
 * The Save to Health Connect switch on the Heart Rate screen. Workouts follow it too: the Health
 * Connect rationale promises that nothing is written while it is off.
 */
private fun workoutHealthConnectSwitchOn(context: Context): Boolean =
    workoutPreferences(context).getBoolean(HeartRateController.PREF_HEALTH_CONNECT, false)

@StringRes
private fun workoutHealthConnectNote(context: Context): Int = when {
    !BuildConfig.FEATURE_HEALTH_CONNECT -> R.string.workout_health_connect_play
    !HealthConnectGateway.isAvailable(context) -> R.string.health_connect_unavailable
    !workoutHealthConnectSwitchOn(context) -> R.string.workout_health_connect_off
    !HealthConnectGateway.hasPermissions(context) -> R.string.workout_health_connect_permission
    else -> R.string.workout_health_connect_on
}

/**
 * One workout. Kept outside the composition, one per service instance (see [of]), so leaving
 * the screen, the display turning off or the AirPods reconnecting neither stops nor loses it.
 * Readings are counted on a background dispatcher; the screen calls everything else on the main
 * thread. Never logs bpm values.
 */
private class WorkoutSession(
    private val service: AirPodsService,
    val type: WorkoutType,
    val stats: WorkoutStats
) {
    enum class Phase { RUNNING, PAUSED, ENDED }

    /** What happened with Health Connect at the end. */
    enum class Save { SAVING, SAVED, FAILED, TOO_SHORT, OFF, NO_PERMISSION, UNAVAILABLE, PLAY }

    private val controller = service.heartRateController
    private val appContext: Context = service.applicationContext
    private val modelAtStart: String? = service.airpodsInstance?.model?.displayName
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private val _phase = MutableStateFlow(Phase.RUNNING)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private val _revision = MutableStateFlow(0)
    /** Changes whenever [stats] counted a reading. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val _save = MutableStateFlow<Save?>(null)
    /** Null until the workout ends. */
    val save: StateFlow<Save?> = _save.asStateFlow()

    /** End of the active time: when End was pressed, or when the pause it ended in began. 0 while it runs. */
    @Volatile
    var endedAtMillis = 0L
        private set

    @Volatile
    private var deviceModel = WORKOUT_DEFAULT_MODEL

    init {
        scope.launch {
            service.heartRateHub.state.collect { state ->
                if (state is HeartRateState.Reading && stats.add(state.bpm, state.atMillis)) {
                    _revision.update { it + 1 }
                }
            }
        }
        scope.launch {
            // Every disconnect stops the controller. Measure again once the AirPods are back and
            // the AACP handshake has had time to go out.
            service.connected.drop(1).collectLatest { connected ->
                if (!connected) return@collectLatest
                delay(RECONNECT_DELAY_MS)
                synchronized(lock) {
                    if (_phase.value == Phase.RUNNING) controller.start()
                }
            }
        }
    }

    /** Stops the active time. Heart rate is still measured and shown, but not counted. */
    fun pause(now: Long) {
        synchronized(lock) {
            if (_phase.value != Phase.RUNNING) return
            stats.pause(now)
            _phase.value = Phase.PAUSED
        }
    }

    /** Continues the workout, and measures again if something stopped the measurement meanwhile. */
    fun resume(now: Long) {
        synchronized(lock) {
            if (_phase.value != Phase.PAUSED) return
            stats.resume(now)
            _phase.value = Phase.RUNNING
            controller.start()
        }
    }

    /**
     * Ends the workout, once: stops counting and measuring (stopping the controller writes its
     * open heart-rate minute when Health Connect sync is on), then saves the session when Save to
     * Health Connect is on and both write permissions are granted.
     */
    fun end(now: Long) {
        synchronized(lock) {
            if (_phase.value == Phase.ENDED) return
            stats.pause(now)
            endedAtMillis = stats.pausedSince ?: now
            _phase.value = Phase.ENDED
        }
        scope.cancel()
        controller.stop()
        deviceModel = service.airpodsInstance?.model?.displayName ?: modelAtStart ?: WORKOUT_DEFAULT_MODEL
        Log.d(TAG, "Workout ended")
        val skipped = when {
            !BuildConfig.FEATURE_HEALTH_CONNECT -> Save.PLAY
            !HealthConnectGateway.isAvailable(appContext) -> Save.UNAVAILABLE
            !workoutHealthConnectSwitchOn(appContext) -> Save.OFF
            stats.activeMillis(endedAtMillis) < MIN_SAVED_ACTIVE_MS -> Save.TOO_SHORT
            !HealthConnectGateway.hasPermissions(appContext) -> Save.NO_PERMISSION
            else -> null
        }
        if (skipped != null) {
            _save.value = skipped
        } else {
            _save.value = Save.SAVING
            write()
        }
    }

    /**
     * Writes the session after a failure, or once the missing permission was granted. The
     * record is updated, never duplicated: its client record id comes from the start time.
     */
    fun retrySave() {
        when (_save.value) {
            Save.FAILED -> Unit
            Save.NO_PERMISSION -> if (!HealthConnectGateway.hasPermissions(appContext)) return
            else -> return
        }
        _save.value = Save.SAVING
        write()
    }

    /** Stops a workout whose service is gone. Nothing is saved. */
    fun discard() {
        scope.cancel()
    }

    private fun write() {
        val title = appContext.getString(type.label)
        val start = stats.startMillis
        val end = endedAtMillis
        val model = deviceModel
        saveScope.launch {
            val written = try {
                HealthConnectGateway.writeWorkout(appContext, start, end, type.exerciseType, title, model)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Workout save failed: ${e.javaClass.simpleName}")
                false
            }
            Log.d(TAG, if (written) "Workout saved to Health Connect" else "Workout not saved to Health Connect")
            _save.value = if (written) Save.SAVED else Save.FAILED
        }
    }

    companion object {
        private const val TAG = "WorkoutSession"

        /** Wait after a reconnect before the sensor is started again. */
        private const val RECONNECT_DELAY_MS = 5_000L

        /** Shorter workouts are not saved: most are a Start pressed by mistake. */
        const val MIN_SAVED_ACTIVE_MS = 10_000L

        /** Health Connect writes outlive the screen and the workout's own scope. */
        private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** The workout of each service instance. */
        private val sessions = IdentityHashMap<AirPodsService, WorkoutSession>()

        /** The workout of [service], if any. Workouts of earlier service instances are stopped and dropped. */
        @MainThread
        fun of(service: AirPodsService): WorkoutSession? {
            sessions.keys.filter { it !== service }.forEach { sessions.remove(it)?.discard() }
            return sessions[service]
        }

        /** Starts a workout for [service] and starts measuring. Returns the running one if there is one. */
        @MainThread
        fun start(service: AirPodsService, type: WorkoutType, maxHeartRate: Int, now: Long): WorkoutSession {
            of(service)?.let { if (it.phase.value != Phase.ENDED) return it }
            val session = WorkoutSession(service, type, WorkoutStats(now, maxHeartRate))
            sessions[service] = session
            service.heartRateController.start()
            Log.d(TAG, "Workout started")
            return session
        }

        /** Forgets an ended workout of [service]; a running one stays. */
        @MainThread
        fun forgetEnded(service: AirPodsService) {
            if (sessions[service]?.phase?.value == Phase.ENDED) sessions.remove(service)
        }
    }
}
