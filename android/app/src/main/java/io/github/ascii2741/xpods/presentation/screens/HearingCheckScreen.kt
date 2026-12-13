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

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.text.format.DateUtils
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.ControlCommandIdentifiers
import io.github.ascii2741.xpods.hearing.EqSuggestion
import io.github.ascii2741.xpods.hearing.ThresholdSearch
import io.github.ascii2741.xpods.hearing.TonePlayer
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListScope
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.services.AirPodsService
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "HearingCheck"

/** Prefs file for a kept result; excluded from backup in backup_rules and data_extraction_rules. */
private const val PREFS_NAME = "hearing_check"
private const val PREF_RESULT = "result"
private const val PREF_KEPT_AT = "kept_at"

/** Order within each ear, as planned: 500 Hz up to 8 kHz, then 250 Hz. */
private val FREQUENCIES = listOf(500, 1000, 2000, 4000, 8000, 250)

/** Right ear first (true), then the left one. */
private val EARS = listOf(true, false)

private const val TEST_VOLUME_PERCENT = 60

/** LISTENING_MODE value for Noise Cancellation (1 off, 2 noise cancellation, 3 transparency, 4 adaptive). */
private const val NOISE_CANCELLATION = 2
private const val IN_EAR: Byte = 0x00

/** Random pause before each tone, so the listener cannot predict when it starts. */
private const val PAUSE_MIN_MS = 700L
private const val PAUSE_MAX_MS = 1_600L

/** Pause before the first tone after the settings were applied, so Noise Cancellation has engaged. */
private const val SETTLE_MS = 2_000L
private const val EAR_POLL_MS = 500L
private const val NO_VALUE = "—"

private enum class HearingCheckStage { Intro, Testing, Result }

/**
 * Self-administered pure-tone screening for each ear that suggests a Custom EQ. Not a medical
 * test: levels are relative to this phone and these AirPods, never dB HL.
 *
 * While the test pages are visible the media volume is set to 60 % of maximum, the listening
 * mode is switched to Noise Cancellation and audio focus is held. All three are put back when
 * the test ends or stops, when this screen is left and when the app goes to the background.
 * Ear-detection actions in the service are left alone. Results stay in memory unless the user
 * taps Keep result (prefs file hearing_check, excluded from backup), and they are never logged.
 * [applyEq] receives the suggested low, mid and high values on the 0..100 Custom EQ scale.
 */
@Composable
fun HearingCheckScreen(service: AirPodsService, applyEq: (low: Int, mid: Int, high: Int) -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val connected by service.connected.collectAsState()
    val wearing by service.wearing.collectAsState()
    val audio = remember(appContext) { appContext.getSystemService(AudioManager::class.java) }
    val preferences = remember(appContext) { appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val player = remember(service) { TonePlayer(appContext, service.macAddress) }
    val session = remember(service) { HearingCheckSession(audio, service.aacpManager) }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    // Saved across activity recreation; only the running staircase restarts its frequency.
    var stage by rememberSaveable { mutableStateOf(HearingCheckStage.Intro) }
    var earIndex by rememberSaveable { mutableIntStateOf(0) }
    var frequencyIndex by rememberSaveable { mutableIntStateOf(0) }
    var betweenEars by rememberSaveable { mutableStateOf(false) }
    var resultText by rememberSaveable { mutableStateOf("") }
    val result = remember(resultText) { HearingCheckResult.decode(resultText) ?: HearingCheckResult() }
    var kept by remember { mutableStateOf(loadKept(preferences)) }

    var search by remember { mutableStateOf(ThresholdSearch()) }
    var presentation by remember { mutableIntStateOf(0) }
    var awaitingAnswer by remember { mutableStateOf(false) }
    var toneFailed by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf(false) }

    // With one bud out the AirPods play both channels in the other one, so both must be in.
    var bothIn by remember { mutableStateOf(bothInEar(service.earDetectionNotification.status)) }
    LaunchedEffect(service, wearing, connected) {
        while (true) {
            bothIn = bothInEar(service.earDetectionNotification.status)
            delay(EAR_POLL_MS)
        }
    }

    var hasOutput by remember { mutableStateOf(TonePlayer.findOutput(audio) != null) }
    DisposableEffect(audio) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                hasOutput = TonePlayer.findOutput(audio) != null
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                hasOutput = TonePlayer.findOutput(audio) != null
            }
        }
        audio?.registerAudioDeviceCallback(callback, null)
        onDispose { audio?.unregisterAudioDeviceCallback(callback) }
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val inEars = wearing && bothIn
    val ready = connected && inEars && hasOutput
    val canPlay = stage == HearingCheckStage.Testing && !betweenEars && ready && visible

    if (stage == HearingCheckStage.Testing) {
        LifecycleStartEffect(session) {
            session.apply()
            settle = true
            onStopOrDispose {
                player.stop()
                session.restore()
            }
        }
    }

    // One tone per presentation. A tone cut short (bud out, disconnect, app stopped) is played
    // again at the same level once it can play; an answered tone is never repeated.
    LaunchedEffect(canPlay, presentation) {
        if (!canPlay || awaitingAnswer) return@LaunchedEffect
        toneFailed = false
        delay(if (settle) SETTLE_MS else Random.nextLong(PAUSE_MIN_MS, PAUSE_MAX_MS))
        settle = false
        val frequency = FREQUENCIES[frequencyIndex]
        val level = search.currentDb
        val rightEar = EARS[earIndex]
        val played = runInterruptible(Dispatchers.IO) { player.play(frequency, level, rightEar) }
        if (played) awaitingAnswer = true else toneFailed = true
    }

    fun startCheck() {
        resultText = ""
        earIndex = 0
        frequencyIndex = 0
        betweenEars = false
        search = ThresholdSearch()
        awaitingAnswer = false
        toneFailed = false
        presentation++
        stage = HearingCheckStage.Testing
    }

    fun stopCheck() {
        player.stop()
        awaitingAnswer = false
        toneFailed = false
        betweenEars = false
        resultText = ""
        stage = HearingCheckStage.Intro
    }

    fun answer(heard: Boolean) {
        if (!awaitingAnswer) return
        awaitingAnswer = false
        val current = search
        current.onResponse(heard)
        val threshold = current.result
        if (threshold != null) {
            val recorded = (HearingCheckResult.decode(resultText) ?: HearingCheckResult())
                .withThreshold(EARS[earIndex], FREQUENCIES[frequencyIndex], threshold, current.notHeard)
            resultText = recorded.encode()
            when {
                frequencyIndex < FREQUENCIES.lastIndex -> frequencyIndex++
                earIndex < EARS.lastIndex -> {
                    earIndex++
                    frequencyIndex = 0
                    betweenEars = true
                }
                else -> stage = HearingCheckStage.Result
            }
            search = ThresholdSearch()
        }
        presentation++
    }

    val scroll = rememberScrollState()
    LaunchedEffect(stage) { scroll.scrollTo(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when (stage) {
            HearingCheckStage.Intro -> HearingIntro(
                connected = connected,
                inEars = inEars,
                hasOutput = hasOutput,
                kept = kept,
                onStart = { if (ready) startCheck() },
                onViewKept = {
                    kept?.let {
                        resultText = it.result.encode()
                        stage = HearingCheckStage.Result
                    }
                }
            )

            HearingCheckStage.Testing -> HearingTest(
                earIndex = earIndex,
                frequencyIndex = frequencyIndex,
                connected = connected,
                inEars = inEars,
                hasOutput = hasOutput,
                betweenEars = betweenEars,
                awaitingAnswer = awaitingAnswer,
                toneFailed = toneFailed,
                onAnswer = ::answer,
                onRetry = {
                    toneFailed = false
                    presentation++
                },
                onContinue = { betweenEars = false },
                onStop = ::stopCheck
            )

            HearingCheckStage.Result -> HearingResults(
                result = result,
                isKept = kept?.result == result,
                connected = connected,
                onApply = { low, mid, high ->
                    applyEq(low, mid, high)
                    Toast.makeText(context, R.string.hearing_check_applied, Toast.LENGTH_SHORT).show()
                },
                onKeep = {
                    val now = System.currentTimeMillis()
                    preferences.edit {
                        putString(PREF_RESULT, result.encode())
                        putLong(PREF_KEPT_AT, now)
                    }
                    kept = HearingCheckKept(result, now)
                    Toast.makeText(context, R.string.hearing_check_kept_toast, Toast.LENGTH_SHORT).show()
                },
                onDelete = {
                    preferences.edit {
                        remove(PREF_RESULT)
                        remove(PREF_KEPT_AT)
                    }
                    kept = null
                    Toast.makeText(context, R.string.hearing_check_deleted_toast, Toast.LENGTH_SHORT).show()
                },
                onDone = {
                    resultText = ""
                    stage = HearingCheckStage.Intro
                }
            )
        }
    }
}

@Composable
private fun HearingIntro(
    connected: Boolean,
    inEars: Boolean,
    hasOutput: Boolean,
    kept: HearingCheckKept?,
    onStart: () -> Unit,
    onViewKept: () -> Unit
) {
    val context = LocalContext.current
    HearingCard {
        Text(
            text = stringResource(R.string.hearing_check_title),
            style = Xpods.type.cardTitle,
            color = Xpods.colors.text,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.hearing_check_disclaimer),
            style = Xpods.type.body,
            color = Xpods.colors.textSecondary,
            textAlign = TextAlign.Center
        )
    }

    StyledList(title = stringResource(R.string.hearing_check_before)) {
        StyledListItem(
            name = stringResource(R.string.hearing_check_quiet_room),
            description = stringResource(R.string.hearing_check_quiet_room_description),
            orientation = ListItemOrientation.Vertical
        )
        StyledListItem(
            name = stringResource(R.string.hearing_check_wear_both),
            description = stringResource(
                if (inEars) R.string.hearing_check_both_in else R.string.hearing_check_put_both_in
            ),
            orientation = ListItemOrientation.Vertical
        )
        StyledListItem(
            name = stringResource(R.string.hearing_check_volume),
            description = stringResource(R.string.hearing_check_volume_description, TEST_VOLUME_PERCENT),
            orientation = ListItemOrientation.Vertical
        )
        StyledListItem(
            name = stringResource(R.string.hearing_check_noise_cancellation),
            description = stringResource(R.string.hearing_check_noise_cancellation_description),
            orientation = ListItemOrientation.Vertical
        )
        StyledListItem(
            name = stringResource(R.string.hearing_check_phone_sound),
            description = stringResource(R.string.hearing_check_phone_sound_description),
            orientation = ListItemOrientation.Vertical
        )
    }

    HearingNote(stringResource(R.string.hearing_check_how))

    val blocker = when {
        !connected -> R.string.hearing_check_not_connected
        !inEars -> R.string.hearing_check_put_both_in
        !hasOutput -> R.string.hearing_check_no_media_audio
        else -> null
    }
    HearingButton(
        text = stringResource(R.string.hearing_check_start),
        onClick = onStart,
        enabled = blocker == null,
        primary = true
    )
    if (blocker != null) HearingNote(stringResource(blocker), error = true)

    if (kept != null) {
        val date = DateUtils.formatDateTime(
            context, kept.atMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME
        )
        StyledList(title = stringResource(R.string.hearing_check_kept)) {
            StyledListItem(
                name = stringResource(R.string.hearing_check_kept_from, date),
                onClick = onViewKept
            )
        }
    }
}

@Composable
private fun HearingTest(
    earIndex: Int,
    frequencyIndex: Int,
    connected: Boolean,
    inEars: Boolean,
    hasOutput: Boolean,
    betweenEars: Boolean,
    awaitingAnswer: Boolean,
    toneFailed: Boolean,
    onAnswer: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onContinue: () -> Unit,
    onStop: () -> Unit
) {
    val ear = stringResource(
        if (EARS[earIndex]) R.string.hearing_check_right_ear else R.string.hearing_check_left_ear
    )
    // An answer is still taken after a disconnect: the tone was heard (or not) before it.
    val status = when {
        betweenEars -> R.string.hearing_check_ear_done
        awaitingAnswer -> R.string.hearing_check_question
        !connected -> R.string.hearing_check_paused_disconnected
        !inEars -> R.string.hearing_check_paused_ears
        !hasOutput -> R.string.hearing_check_no_media_audio
        toneFailed -> R.string.hearing_check_tone_failed
        else -> R.string.hearing_check_listen
    }

    HearingCard {
        Text(
            text = stringResource(R.string.hearing_check_progress, ear, frequencyIndex + 1, FREQUENCIES.size),
            style = MaterialTheme.typography.labelLarge,
            color = Xpods.colors.textSecondary
        )
        HearingProgress((earIndex * FREQUENCIES.size + frequencyIndex).toFloat() / (EARS.size * FREQUENCIES.size))
        Text(
            text = stringResource(R.string.hearing_check_frequency, FREQUENCIES[frequencyIndex]),
            style = Xpods.type.numeralL,
            color = Xpods.colors.accentText
        )
        Text(
            text = stringResource(status),
            style = Xpods.type.body,
            color = Xpods.colors.text,
            textAlign = TextAlign.Center
        )
    }

    when {
        betweenEars -> HearingButton(
            text = stringResource(R.string.hearing_check_continue),
            onClick = onContinue,
            primary = true
        )

        toneFailed && !awaitingAnswer -> HearingButton(
            text = stringResource(R.string.hearing_check_try_again),
            onClick = onRetry,
            primary = true
        )

        else -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HearingButton(
                text = stringResource(R.string.hearing_check_heard),
                onClick = { onAnswer(true) },
                modifier = Modifier.weight(1f),
                enabled = awaitingAnswer,
                primary = true
            )
            HearingButton(
                text = stringResource(R.string.hearing_check_did_not_hear),
                onClick = { onAnswer(false) },
                modifier = Modifier.weight(1f),
                enabled = awaitingAnswer
            )
        }
    }

    StyledButton(
        onClick = onStop,
        modifier = Modifier.fillMaxWidth(),
        materialButtonStyle = MaterialButtonStyle.Normal
    ) {
        Text(stringResource(R.string.hearing_check_stop))
    }
}

@Composable
private fun HearingResults(
    result: HearingCheckResult,
    isKept: Boolean,
    connected: Boolean,
    onApply: (low: Int, mid: Int, high: Int) -> Unit,
    onKeep: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit
) {
    val (low, mid, high) = remember(result) { EqSuggestion.suggest(result.left, result.right) }

    StyledList(
        title = stringResource(R.string.hearing_check_results),
        description = stringResource(R.string.hearing_check_results_note)
    ) {
        StyledListItem(
            name = stringResource(R.string.hearing_check_frequency_column),
            trailingContent = {
                HearingLevelCells(
                    left = stringResource(R.string.hearing_check_left_ear),
                    right = stringResource(R.string.hearing_check_right_ear),
                    header = true
                )
            }
        )
        FREQUENCIES.sorted().forEach { frequency ->
            StyledListItem(
                name = stringResource(R.string.hearing_check_frequency, frequency),
                trailingContent = {
                    HearingLevelCells(
                        left = hearingLevelText(result.left[frequency], frequency in result.notHeardLeft),
                        right = hearingLevelText(result.right[frequency], frequency in result.notHeardRight)
                    )
                }
            )
        }
    }

    StyledList(
        title = stringResource(R.string.hearing_check_eq),
        description = stringResource(R.string.hearing_check_eq_note)
    ) {
        HearingEqItem(stringResource(R.string.eq_low), low)
        HearingEqItem(stringResource(R.string.eq_mid), mid)
        HearingEqItem(stringResource(R.string.eq_high), high)
    }

    HearingButton(
        text = stringResource(R.string.hearing_check_apply),
        onClick = { onApply(low, mid, high) },
        enabled = connected,
        primary = true
    )
    if (!connected) HearingNote(stringResource(R.string.hearing_check_apply_needs_connection), error = true)
    HearingNote(stringResource(R.string.hearing_check_not_hearing_aid))

    HearingButton(
        text = stringResource(if (isKept) R.string.hearing_check_delete_kept else R.string.hearing_check_keep),
        onClick = if (isKept) onDelete else onKeep
    )
    HearingNote(stringResource(R.string.hearing_check_keep_note))

    HearingButton(text = stringResource(R.string.hearing_check_done), onClick = onDone)
    HearingNote(stringResource(R.string.hearing_check_professional))
}

@Composable
private fun hearingLevelText(db: Int?, notHeard: Boolean): String = when {
    db == null -> NO_VALUE
    notHeard -> stringResource(R.string.hearing_check_not_heard)
    else -> stringResource(R.string.hearing_check_db, db)
}

@Composable
private fun HearingLevelCells(left: String, right: String, header: Boolean = false) {
    val color = if (header) Xpods.colors.textTertiary else Xpods.colors.textSecondary
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(left, right).forEach { text ->
            Text(
                text = text,
                modifier = Modifier.width(88.dp),
                // Tabular figures keep the dB column aligned.
                style = Xpods.type.body.copy(fontFeatureSettings = "tnum"),
                color = color,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun StyledListScope.HearingEqItem(name: String, value: Int) {
    StyledListItem(
        name = name,
        trailingContent = {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = Xpods.colors.textSecondary
            )
        }
    )
}

@Composable
private fun HearingCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .xpodsCard()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/** Share of the tones already answered, as a 6dp bar on a surfaceTop track. */
@Composable
private fun HearingProgress(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(Xpods.colors.surfaceTop)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Xpods.colors.accentBrush)
        )
    }
}

@Composable
private fun HearingNote(text: String, error: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) Xpods.colors.error else Xpods.colors.textTertiary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    )
}

@Composable
private fun HearingButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    primary: Boolean = false
) {
    StyledButton(
        // State may have changed since this frame was drawn, so check again here.
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        maxScale = 0.05f,
        enabled = enabled,
        materialButtonStyle = if (primary) MaterialButtonStyle.Filled else MaterialButtonStyle.Tonal
    ) {
        Text(text = text)
    }
}

/** Both ear-detection bytes report in ear (0x00). */
private fun bothInEar(status: List<Byte>): Boolean =
    status.size >= 2 && status[0] == IN_EAR && status[1] == IN_EAR

/** Thresholds per ear (frequency in Hz to relative dB) and the frequencies with no reliable answer. */
private data class HearingCheckResult(
    val left: Map<Int, Int> = emptyMap(),
    val right: Map<Int, Int> = emptyMap(),
    val notHeardLeft: Set<Int> = emptySet(),
    val notHeardRight: Set<Int> = emptySet()
) {
    val isEmpty: Boolean get() = left.isEmpty() && right.isEmpty()

    fun withThreshold(rightEar: Boolean, frequency: Int, db: Int, notHeard: Boolean): HearingCheckResult {
        fun mark(frequencies: Set<Int>) = if (notHeard) frequencies + frequency else frequencies - frequency
        return if (rightEar) {
            copy(right = right + (frequency to db), notHeardRight = mark(notHeardRight))
        } else {
            copy(left = left + (frequency to db), notHeardLeft = mark(notHeardLeft))
        }
    }

    /** Four fields joined by '|': left and right as "Hz:dB" pairs, then the not-heard frequencies of each ear. */
    fun encode(): String = listOf(
        left.entries.joinToString(",") { "${it.key}:${it.value}" },
        right.entries.joinToString(",") { "${it.key}:${it.value}" },
        notHeardLeft.joinToString(","),
        notHeardRight.joinToString(",")
    ).joinToString("|")

    companion object {
        /** Null for text that is not an encoded result; malformed pairs are skipped. */
        fun decode(text: String?): HearingCheckResult? {
            val parts = text?.split('|')?.takeIf { it.size == 4 } ?: return null
            return HearingCheckResult(levels(parts[0]), levels(parts[1]), frequencies(parts[2]), frequencies(parts[3]))
        }

        private fun levels(text: String): Map<Int, Int> = text.split(',').mapNotNull { pair ->
            val fields = pair.split(':')
            val frequency = fields.getOrNull(0)?.toIntOrNull()
            val level = fields.getOrNull(1)?.toIntOrNull()
            if (fields.size == 2 && frequency != null && level != null) frequency to level else null
        }.toMap()

        private fun frequencies(text: String): Set<Int> = text.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    }
}

private data class HearingCheckKept(val result: HearingCheckResult, val atMillis: Long)

private fun loadKept(preferences: SharedPreferences): HearingCheckKept? {
    val result = HearingCheckResult.decode(preferences.getString(PREF_RESULT, null)) ?: return null
    if (result.isEmpty) return null
    return HearingCheckKept(result, preferences.getLong(PREF_KEPT_AT, 0L))
}

/**
 * The check's media volume, Noise Cancellation and audio focus. apply() remembers the user's
 * values before changing them and restore() puts them back; calling either twice is harmless.
 * A listening mode the AirPods never reported is left alone, as there would be nothing to restore.
 * Android keeps the media volume per output device, so the volume is only changed and restored
 * while an A2DP output exists: after a disconnect the phone speaker keeps its own volume.
 */
private class HearingCheckSession(private val audio: AudioManager?, private val aacp: AACPManager) {
    private var savedVolume: Int? = null
    private var savedMode: Byte? = null
    private var focus: AudioFocusRequest? = null

    fun apply() {
        if (audio != null && savedVolume == null && TonePlayer.findOutput(audio) != null) {
            try {
                val previous = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (max * TEST_VOLUME_PERCENT / 100f).roundToInt(), 0)
                savedVolume = previous
            } catch (e: RuntimeException) {
                Log.w(TAG, "Media volume not changed: ${e.javaClass.simpleName}")
            }
        }
        if (savedMode == null) {
            val mode = aacp.getControlCommandStatus(ControlCommandIdentifiers.LISTENING_MODE)?.value?.firstOrNull()
            if (mode != null && mode != NOISE_CANCELLATION.toByte() &&
                aacp.sendControlCommand(ControlCommandIdentifiers.LISTENING_MODE.value, NOISE_CANCELLATION)
            ) {
                savedMode = mode
            }
        }
        if (audio != null && focus == null) {
            // Pauses other players, so music does not mask the quiet tones.
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(TonePlayer.ATTRIBUTES)
                .build()
            if (audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = request
        }
    }

    fun restore() {
        val volume = savedVolume
        if (audio != null && volume != null && TonePlayer.findOutput(audio) != null) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Media volume not restored: ${e.javaClass.simpleName}")
            }
        }
        savedVolume = null
        savedMode?.let { mode -> aacp.sendControlCommand(ControlCommandIdentifiers.LISTENING_MODE.value, mode) }
        savedMode = null
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
    }
}
