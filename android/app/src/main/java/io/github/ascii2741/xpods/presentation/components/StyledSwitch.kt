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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme

@Composable
fun StyledSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    StyledSwitchTrack(
        checked = checked,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .alpha(if (enabled) 1f else 0.38f)
    )
}

/**
 * The drawn switch, with no semantics of its own, so a row that owns the toggle (StyledToggle)
 * is read as one switch. Off is a small hollow ring at the start of a plain track; on is a larger
 * filled thumb at the end of the signal gradient, so the state shows in shape and position too.
 * No glow, unlike DESIGN: a list can hold many switches that are on, and a screen may have at most
 * three glowing elements.
 */
@Composable
internal fun StyledSwitchTrack(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = Xpods.colors
    val shape = XpodsShapes.switchTrack
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = XpodsMotion.selectionSpring(),
        label = "switchThumb"
    )
    Canvas(
        modifier = modifier
            .size(52.dp, 32.dp)
            .clip(shape)
            .background(colors.surfaceTop)
            .border(1.5.dp, colors.outline, shape)
    ) {
        // The spring overshoots: position may pass the end, opacity must stay within 0..1.
        val on = progress.coerceIn(0f, 1f)
        drawRect(colors.accentBrush, alpha = on)
        val radius = lerp(9.dp, 12.dp, progress).toPx()
        val x = lerp(16.dp, 36.dp, progress).toPx()
        val center = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, size.height / 2)
        val ring = 3.dp.toPx()
        drawCircle(colors.textTertiary, radius = radius - ring / 2, center = center, alpha = 1f - on, style = Stroke(ring))
        drawCircle(colors.backgroundDeep, radius = radius, center = center + Offset(0f, 1.dp.toPx()), alpha = 0.3f * on)
        drawCircle(Color.White, radius = radius, center = center, alpha = on)
    }
}

@Preview
@Composable
fun StyledSwitchPreview() {
    XpodsTheme {
        Row(
            modifier = Modifier
                .background(Xpods.colors.background)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            var checked by remember { mutableStateOf(true) }
            StyledSwitch(checked = checked, onCheckedChange = { checked = it })
            StyledSwitch(checked = !checked, onCheckedChange = { checked = !it })
            StyledSwitch(checked = true, onCheckedChange = {}, enabled = false)
        }
    }
}
