/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors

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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.insights.BatteryEstimator
import io.github.ascii2741.xpods.insights.DayUsage
import io.github.ascii2741.xpods.insights.UsageStore
import io.github.ascii2741.xpods.presentation.components.ConfirmationDialog
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StatTile
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListTitle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private const val INSIGHTS_NO_VALUE = "–"

/**
 * Battery and usage: the time left and the runtime of a full charge, from the measured drain, and
 * how long the AirPods were worn on the last seven days, per day and per listening mode. [battery]
 * is what the connected AirPods report; empty while they are not connected.
 */
@Composable
fun InsightsRoute(battery: List<Battery>) {
    val context = LocalContext.current
    val store = remember(context) { UsageStore(context) }
    // The day can end and the service can write while the app is in the background.
    var reloads by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        reloads++
        onPauseOrDispose { }
    }
    val days = remember(store, battery, reloads) { store.recent(LocalDate.now().toEpochDay()) }
    val rate = remember(context, battery, reloads) { drainRate(context) }
    val wornSec = days.sumOf { it.wornSec }
    val confirmClear = remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(XpodsDimens.gutter),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.gutter)
    ) {
        // Full width each: the durations do not fit a third of the screen at large font sizes.
        Column(verticalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)) {
            StatTile(
                label = stringResource(R.string.insights_time_left),
                value = aboutText(BatteryEstimator.minutesLeft(battery, rate))
            )
            StatTile(
                label = stringResource(R.string.insights_per_charge),
                value = aboutText(rate?.let { (it * 100).roundToInt() })
            )
            StatTile(
                label = stringResource(R.string.insights_today),
                value = durationText(days.last().wornSec / 60)
            )
            if (rate == null) InsightsNote(stringResource(R.string.insights_needs_session))
        }

        if (wornSec < 60) {
            Text(
                text = stringResource(R.string.insights_empty),
                style = Xpods.type.body,
                color = Xpods.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(XpodsDimens.gutter)
            )
        } else {
            UsageChart(days, wornSec)
            ModeList(days)
        }

        InsightsNote(stringResource(R.string.insights_note))
        StyledButton(
            onClick = { confirmClear.value = true },
            modifier = Modifier.fillMaxWidth(),
            materialButtonStyle = MaterialButtonStyle.Outlined
        ) {
            Text(stringResource(R.string.insights_clear))
        }
    }

    ConfirmationDialog(
        showDialog = confirmClear,
        title = stringResource(R.string.insights_clear),
        message = stringResource(R.string.insights_clear_message),
        confirmText = stringResource(R.string.insights_clear_confirm),
        onConfirm = {
            confirmClear.value = false
            store.clear()
            reloads++
        }
    )
}

/** "About 3 h 20 min left"; null while the drain is not measured yet or no bud is out of the case. */
@Composable
fun timeLeftText(battery: List<Battery>): String? {
    val minutes = BatteryEstimator.minutesLeft(battery, drainRate(LocalContext.current)) ?: return null
    return stringResource(R.string.insights_about_left, durationText(minutes))
}

/** The total over one bar per day, scaled to the longest day; TalkBack reads all of it as one text. */
@Composable
private fun UsageChart(days: List<DayUsage>, wornSec: Int) {
    val colors = Xpods.colors
    val locale = LocalConfiguration.current.locales[0]
    val total = durationText(wornSec / 60)
    val perDay = days.map {
        stringResource(R.string.insights_day_value, it.weekday(TextStyle.FULL, locale), durationText(it.wornSec / 60))
    }
    val description = stringResource(R.string.insights_chart_description, perDay.joinToString(), total)
    val longestSec = days.maxOf { it.wornSec }.toFloat()

    Column {
        StyledListTitle(stringResource(R.string.insights_chart_title))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics { contentDescription = description }
                .xpodsCard()
                .padding(XpodsDimens.gutter),
            verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
        ) {
            Text(text = total, style = Xpods.type.numeralM, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)) {
                for (day in days) {
                    val today = day === days.last()
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(XpodsShapes.chip)
                                .background(colors.surfaceTop),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(day.wornSec / longestSec)
                                    .background(
                                        if (today) colors.accentBrush else SolidColor(colors.textSecondary),
                                        XpodsShapes.chip
                                    )
                            )
                        }
                        Text(
                            text = day.weekday(TextStyle.NARROW, locale),
                            style = Xpods.type.overline,
                            color = if (today) colors.text else colors.textTertiary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun DayUsage.weekday(style: TextStyle, locale: Locale): String =
    LocalDate.ofEpochDay(epochDay).dayOfWeek.getDisplayName(style, locale)

/** Time and share of each listening mode, most used first; nothing when no mode reached a minute. */
@Composable
private fun ModeList(days: List<DayUsage>) {
    // In the order of DayUsage.modeSec.
    val modes = listOf(R.string.off, R.string.noise_cancellation, R.string.transparency, R.string.adaptive)
        .mapIndexed { index, label -> label to days.sumOf { it.modeSec[index] } }
        .filter { (_, seconds) -> seconds >= 60 }
        .sortedByDescending { (_, seconds) -> seconds }
    if (modes.isEmpty()) return
    val totalSec = modes.sumOf { (_, seconds) -> seconds }

    // StyledList keeps the rows it was first built with, so other modes need a new list.
    key(modes.map { (label, _) -> label }) {
        StyledList(title = stringResource(R.string.insights_modes_title)) {
            for ((label, seconds) in modes) {
                StyledListItem(
                    name = stringResource(label),
                    description = stringResource(
                        R.string.insights_mode_value,
                        durationText(seconds / 60),
                        (100f * seconds / totalSec).roundToInt()
                    )
                )
            }
        }
    }
}

@Composable
private fun InsightsNote(text: String) {
    Text(
        text = text,
        style = Xpods.type.description,
        color = Xpods.colors.textTertiary,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun aboutText(minutes: Int?): String =
    if (minutes == null) INSIGHTS_NO_VALUE else stringResource(R.string.insights_about, durationText(minutes))

@Composable
private fun durationText(minutes: Int): String =
    if (minutes >= 60) {
        stringResource(R.string.insights_duration_h_min, minutes / 60, minutes % 60)
    } else {
        stringResource(R.string.insights_duration_min, minutes)
    }

/** Minutes per percent as the service measured them for the active pair; null until then. */
private fun drainRate(context: Context): Float? =
    context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        .getFloat(BatteryEstimator.PREF_KEY, 0f)
        .takeIf { it > 0f }
