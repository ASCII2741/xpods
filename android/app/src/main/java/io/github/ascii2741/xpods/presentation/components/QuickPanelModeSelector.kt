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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.NoiseControlMode
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.xpodsGlow

/**
 * DESIGN: the selected segment is an 18dp-radius thumb inside the 22dp ink well. Not a token:
 * it is XpodsShapes.segment minus the well's 4dp padding, so the two corners stay concentric.
 */
private val ChipShape = RoundedCornerShape(18.dp)

/**
 * Listening modes for the quick panel: full-label chips two to a row in an ink well, the selected
 * one filled with the signal gradient. Labels wrap instead of shrinking; a lone last chip takes the
 * whole row. Radio semantics, so TalkBack reads one choice of n.
 */
@Composable
fun QuickPanelModeSelector(
    modifier: Modifier = Modifier,
    availableModes: List<NoiseControlMode>,
    selectedMode: NoiseControlMode,
    onModeSelected: (NoiseControlMode) -> Unit
) {
    val colors = Xpods.colors
    Column(
        modifier = modifier
            .background(colors.backgroundDeep, XpodsShapes.segment)
            .border(1.dp, colors.hairline, XpodsShapes.segment)
            .padding(4.dp)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (row in availableModes.chunked(2)) {
            // Both chips of a row take the height of the taller label.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (mode in row) {
                    ModeChip(
                        mode = mode,
                        selected = mode == selectedMode,
                        onClick = { onModeSelected(mode) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeChip(mode: NoiseControlMode, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = Xpods.colors
    val fill by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(XpodsMotion.standardMillis, easing = XpodsMotion.standardEasing),
        label = "modeChipFill"
    )
    val contentColor = lerp(colors.textSecondary, colors.onAccent, fill)
    Column(
        modifier = modifier
            // Lit once the fill has arrived, so no glow rings a half-faded chip.
            .xpodsGlow(ChipShape, enabled = fill == 1f)
            .clip(ChipShape)
            .drawBehind { drawRect(colors.accentBrush, alpha = fill) }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 58.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = modeIcon(mode),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = stringResource(modeLabel(mode)),
            // Weight as well as fill marks the selected chip.
            style = Xpods.type.segmentLabel.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = contentColor,
            textAlign = TextAlign.Center
        )
    }
}

private fun modeIcon(mode: NoiseControlMode): ImageVector = when (mode) {
    NoiseControlMode.OFF -> XpodsIcons.ModeOff
    NoiseControlMode.TRANSPARENCY -> XpodsIcons.ModeTransparency
    NoiseControlMode.ADAPTIVE -> XpodsIcons.ModeAdaptive
    NoiseControlMode.NOISE_CANCELLATION -> XpodsIcons.ModeNoiseCancellation
}

private fun modeLabel(mode: NoiseControlMode): Int = when (mode) {
    NoiseControlMode.OFF -> R.string.off
    NoiseControlMode.TRANSPARENCY -> R.string.transparency
    NoiseControlMode.ADAPTIVE -> R.string.adaptive
    NoiseControlMode.NOISE_CANCELLATION -> R.string.noise_cancellation
}
