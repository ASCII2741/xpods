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

package io.github.ascii2741.xpods.presentation.components

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.NoiseControlMode
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.presentation.theme.xpodsGlow
import kotlin.math.roundToInt

private class ModeOption(val mode: NoiseControlMode, @StringRes val label: Int, val icon: ImageVector)

/** Inside the 22dp well with 4dp padding, so the thumb's corners follow the well's. */
private val ThumbShape = RoundedCornerShape(18.dp)

/**
 * Listening mode card: the current mode named in the header, then the modes as full-label chips
 * in a 2x2 grid (an odd last chip spans the row) inside an ink well, with a gradient thumb that
 * springs to the selected chip. [noiseControlModeValue] is the AirPods value, NoiseControlMode
 * ordinal + 1.
 */
@Composable
fun NoiseControlSettings(
    showOffListeningMode: Boolean,
    showAdaptive: Boolean,
    noiseControlModeValue: Int,
    onNoiseControlModeChanged: (Int) -> Unit
) {
    val colors = Xpods.colors
    val modes = buildList {
        if (showOffListeningMode) add(ModeOption(NoiseControlMode.OFF, R.string.off, XpodsIcons.ModeOff))
        add(ModeOption(NoiseControlMode.TRANSPARENCY, R.string.transparency, XpodsIcons.ModeTransparency))
        if (showAdaptive) add(ModeOption(NoiseControlMode.ADAPTIVE, R.string.adaptive, XpodsIcons.ModeAdaptive))
        add(ModeOption(NoiseControlMode.NOISE_CANCELLATION, R.string.noise_cancellation, XpodsIcons.ModeNoiseCancellation))
    }
    val selectedMode =
        NoiseControlMode.entries[(noiseControlModeValue - 1).coerceIn(0, NoiseControlMode.entries.lastIndex)]
    val selectedLabel = when (selectedMode) {
        NoiseControlMode.OFF -> R.string.off
        NoiseControlMode.TRANSPARENCY -> R.string.transparency
        NoiseControlMode.ADAPTIVE -> R.string.adaptive
        NoiseControlMode.NOISE_CANCELLATION -> R.string.noise_cancellation
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .xpodsCard()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = stringResource(R.string.listening_mode),
                style = Xpods.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            BasicText(
                text = stringResource(selectedLabel),
                style = Xpods.type.body.copy(fontWeight = FontWeight.Bold, brush = colors.accentBrush)
            )
        }

        ModeGrid(
            modes = modes,
            // -1 when the current mode is one that is not offered: no chip is selected then.
            selectedIndex = modes.indexOfFirst { it.mode == selectedMode },
            onSelect = { onNoiseControlModeChanged(it.ordinal + 1) }
        )
    }
}

@Composable
private fun ModeGrid(
    modes: List<ModeOption>,
    selectedIndex: Int,
    onSelect: (NoiseControlMode) -> Unit
) {
    val colors = Xpods.colors
    val count = modes.size
    val target = selectedIndex.coerceAtLeast(0)
    val column by animateFloatAsState(
        targetValue = (target % 2).toFloat(),
        animationSpec = XpodsMotion.selectionSpring(),
        label = "modeThumbColumn"
    )
    val row by animateFloatAsState(
        targetValue = (target / 2).toFloat(),
        animationSpec = XpodsMotion.selectionSpring(),
        label = "modeThumbRow"
    )
    val span by animateFloatAsState(
        targetValue = if (spansRow(target, count)) 1f else 0f,
        animationSpec = XpodsMotion.selectionSpring(),
        label = "modeThumbSpan"
    )

    Layout(
        content = {
            Box(
                Modifier
                    .xpodsGlow(ThumbShape)
                    .background(colors.accentBrush, ThumbShape)
            )
            modes.forEachIndexed { index, option ->
                ModeChip(option, selected = index == selectedIndex, onClick = { onSelect(option.mode) })
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.backgroundDeep, XpodsShapes.segment)
            .border(1.dp, colors.hairline, XpodsShapes.segment)
            .padding(4.dp)
            .selectableGroup()
    ) { measurables, constraints ->
        val gap = 4.dp.roundToPx()
        val width = constraints.maxWidth
        val cell = (width - gap) / 2
        val chips = measurables.drop(1)
        val chipWidths = List(count) { if (spansRow(it, count)) width else cell }
        // Chips in a row share the taller height, so a label wrapped to two lines grows its whole row.
        val rowHeights = List((count + 1) / 2) { r ->
            (2 * r until minOf(2 * r + 2, count))
                .maxOf { chips[it].maxIntrinsicHeight(chipWidths[it]) }
                .coerceAtLeast(XpodsDimens.touchTarget.roundToPx())
        }
        val rowTops = rowHeights.runningFold(0) { top, h -> top + h + gap }
        val placeables = chips.mapIndexed { i, chip ->
            chip.measure(Constraints.fixed(chipWidths[i], rowHeights[i / 2]))
        }

        // The thumb follows the animated column, row and span, between the slots' real sizes.
        val from = row.toInt().coerceIn(0, rowHeights.lastIndex)
        val to = (from + 1).coerceAtMost(rowHeights.lastIndex)
        val fraction = row - from
        val thumbHeight = rowHeights[from] + (rowHeights[to] - rowHeights[from]) * fraction
        val thumbTop = rowTops[from] + (rowTops[to] - rowTops[from]) * fraction
        val thumbWidth = cell + (width - cell) * span
        val thumb = measurables[0].measure(
            Constraints.fixed(thumbWidth.roundToInt().coerceAtLeast(0), thumbHeight.roundToInt().coerceAtLeast(0))
        )

        layout(width, rowTops.last() - gap) {
            if (selectedIndex >= 0) thumb.placeRelative(((cell + gap) * column).roundToInt(), thumbTop.roundToInt())
            placeables.forEachIndexed { i, placeable ->
                placeable.placeRelative(if (i % 2 == 0) 0 else cell + gap, rowTops[i / 2])
            }
        }
    }
}

/** The last chip of an odd count spans both columns. */
private fun spansRow(index: Int, count: Int) = count % 2 == 1 && index == count - 1

@Composable
private fun ModeChip(option: ModeOption, selected: Boolean, onClick: () -> Unit) {
    val colors = Xpods.colors
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textSecondary,
        animationSpec = tween(XpodsMotion.standardMillis, easing = XpodsMotion.standardEasing),
        label = "modeChipContent"
    )
    Row(
        modifier = Modifier
            .clip(ThumbShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = option.icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        // No maxLines: a long label wraps rather than being cut off.
        Text(
            text = stringResource(option.label),
            style = Xpods.type.segmentLabel,
            color = contentColor
        )
    }
}

@Preview
@Composable
fun NoiseControlSettingsPreview() {
    XpodsTheme {
        Box(
            modifier = Modifier
                .background(Xpods.colors.background)
                .padding(16.dp)
        ) {
            NoiseControlSettings(
                showOffListeningMode = true,
                showAdaptive = true,
                noiseControlModeValue = 4,
                onNoiseControlModeChanged = { }
            )
        }
    }
}
