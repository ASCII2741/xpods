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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import kotlin.math.roundToInt

private val IconBottomPadding = 16.dp

/**
 * Media volume as a vertical bar: ink track, signal-gradient fill rising from the bottom and a
 * speaker icon that turns onAccent once the fill covers it. Tap or drag anywhere on the bar; the
 * fill follows the finger while dragging and [displayFraction] otherwise. Size it with [modifier].
 * TalkBack reads it as a slider and steps it one volume step at a time.
 */
@Composable
fun VerticalVolumeSlider(
    displayFraction: Float,
    maxVolume: Int,
    onVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Xpods.colors
    val currentOnVolumeChange by rememberUpdatedState(onVolumeChange)
    var heightPx by remember { mutableIntStateOf(0) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val fraction = (if (dragging) dragFraction else displayFraction).coerceIn(0f, 1f)
    val volumeLabel = stringResource(R.string.quick_panel_volume)
    val iconCenterPx = with(LocalDensity.current) { (IconBottomPadding + XpodsDimens.iconSize / 2).toPx() }

    fun setFraction(value: Float) {
        dragFraction = value.coerceIn(0f, 1f)
        currentOnVolumeChange((dragFraction * maxVolume).roundToInt())
    }

    Box(
        modifier = modifier
            .clip(XpodsShapes.tile)
            .background(colors.backgroundDeep)
            .drawBehind {
                val top = size.height * (1f - fraction)
                drawRect(colors.accentBrush, topLeft = Offset(0f, top), size = Size(size.width, size.height - top))
            }
            .border(1.dp, colors.hairline, XpodsShapes.tile)
            .onSizeChanged { heightPx = it.height }
            .pointerInput(maxVolume) {
                detectTapGestures { offset -> setFraction(1f - offset.y / size.height) }
            }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    if (heightPx > 0) setFraction(dragFraction - delta / heightPx)
                },
                onDragStarted = {
                    dragFraction = displayFraction.coerceIn(0f, 1f)
                    dragging = true
                },
                onDragStopped = { dragging = false }
            )
            .semantics {
                contentDescription = volumeLabel
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = (fraction * maxVolume).roundToInt().toFloat(),
                    range = 0f..maxVolume.toFloat(),
                    steps = (maxVolume - 1).coerceAtLeast(0)
                )
                setProgress { target ->
                    currentOnVolumeChange(target.roundToInt().coerceIn(0, maxVolume))
                    true
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Icon(
            imageVector = if (fraction > 0.5f) XpodsIcons.VolumeHigh else XpodsIcons.VolumeLow,
            contentDescription = null,
            tint = if (fraction * heightPx >= iconCenterPx) colors.onAccent else colors.textSecondary,
            modifier = Modifier
                .padding(bottom = IconBottomPadding)
                .size(XpodsDimens.iconSize)
        )
    }
}
