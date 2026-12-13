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

import android.content.res.Configuration
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import kotlin.math.abs

private val ThumbSize = 26.dp
private val TrackHeight = 6.dp
private const val DISABLED_ALPHA = 0.38f

/**
 * Xpods slider: a 6dp track with the signal gradient up to a white thumb, snap points drawn as
 * dots on the track. [independent] puts it in its own card with [label] above and [description]
 * below; otherwise it is a row of a StyledList, divided from the next row by a hairline.
 * [startIcon] and [endIcon] sit at the track ends; they are decorative, [label] names the slider.
 * Disabled dims everything but the thumb, which stays white everywhere.
 */
@Composable
fun StyledSlider(
    label: String? = null,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    snapPoints: List<Float> = emptyList(),
    snapThreshold: Float = 0.05f,
    startIcon: ImageVector? = null,
    endIcon: ImageVector? = null,
    startLabel: String? = null,
    endLabel: String? = null,
    independent: Boolean = false,
    description: String? = null,
    enabled: Boolean = true,
    index: Int = 0,
    count: Int = 1
) {
    val colors = Xpods.colors
    val type = Xpods.type
    val dim = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA)

    val control = @Composable {
        Column(Modifier.padding(horizontal = XpodsDimens.rowHPad)) {
            if (startLabel != null || endLabel != null) {
                Row(Modifier.fillMaxWidth().then(dim)) {
                    startLabel?.let { Text(it, style = type.description, color = colors.textSecondary) }
                    Spacer(Modifier.weight(1f))
                    endLabel?.let { Text(it, style = type.description, color = colors.textSecondary) }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                startIcon?.let { SliderIcon(it, dim) }
                SliderControl(
                    value, onValueChange, valueRange, snapPoints, snapThreshold, enabled, label,
                    Modifier.weight(1f)
                )
                endIcon?.let { SliderIcon(it, dim) }
            }
        }
    }

    if (independent) {
        Column(Modifier.fillMaxWidth()) {
            label?.let { StyledListTitle(it) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .xpodsCard()
                    .padding(vertical = 8.dp)
            ) {
                control()
            }
            description?.let {
                Text(
                    text = it,
                    style = type.description,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp)
                )
            }
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = XpodsDimens.rowVPad)) {
                label?.let {
                    Text(
                        text = it,
                        style = type.rowTitle,
                        color = colors.text,
                        modifier = Modifier.padding(horizontal = XpodsDimens.rowHPad)
                    )
                }
                description?.let {
                    Text(
                        text = it,
                        style = type.description,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(horizontal = XpodsDimens.rowHPad)
                    )
                }
                control()
            }
            if (index + 1 != count) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = XpodsDimens.rowHPad),
                    thickness = 1.dp,
                    color = colors.hairline
                )
            }
        }
    }
}

/** Material3 Slider (semantics, keys, RTL and the 48dp target come with it) with Xpods thumb and track. */
@Composable
private fun SliderControl(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    snapPoints: List<Float>,
    snapThreshold: Float,
    enabled: Boolean,
    label: String?,
    modifier: Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val span = valueRange.endInclusive - valueRange.start
    val ticks = snapPoints.map { ((it - valueRange.start) / span).coerceIn(0f, 1f) }

    Slider(
        value = value,
        onValueChange = { newValue ->
            onValueChange(
                if (snapPoints.isNotEmpty()) snapIfClose(newValue, snapPoints, snapThreshold) else newValue
            )
        },
        modifier = modifier
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        enabled = enabled,
        interactionSource = interactionSource,
        thumb = { state -> SliderThumb(expanded = state.isDragging || focused, enabled = enabled) },
        track = { state -> SliderTrack(state.coercedValueAsFraction, ticks, enabled) },
        valueRange = valueRange
    )
}

@Composable
private fun SliderIcon(icon: ImageVector, modifier: Modifier) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = modifier.size(XpodsDimens.iconSize),
        tint = Xpods.colors.textTertiary
    )
}

/** Always opaque white, enabled or not; a disabled thumb only loses its halo. */
@Composable
private fun SliderThumb(expanded: Boolean, enabled: Boolean) {
    val colors = Xpods.colors
    // The halo grows while dragging and when focused from a keyboard or switch access.
    val halo by animateDpAsState(
        targetValue = if (expanded) 8.dp else 4.dp,
        animationSpec = XpodsMotion.selectionSpring(),
        label = "sliderHalo"
    )
    Canvas(Modifier.size(ThumbSize)) {
        val radius = size.minDimension / 2f
        // Dark: cyan halo. Light: violet halo plus an outline ring, so the white thumb shows on a white card.
        if (enabled) {
            drawCircle(
                color = if (colors.isDark) colors.accentStart.copy(alpha = 0.22f) else colors.accentEnd.copy(alpha = 0.14f),
                radius = radius + halo.toPx()
            )
        }
        if (!colors.isDark) drawCircle(colors.outline, radius = radius + 1.5.dp.toPx())
        drawCircle(Color.White, radius = radius)
    }
}

@Composable
private fun SliderTrack(fraction: Float, ticks: List<Float>, enabled: Boolean) {
    val colors = Xpods.colors
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(TrackHeight)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
    ) {
        val rtl = layoutDirection == LayoutDirection.Rtl
        fun x(f: Float) = size.width * (if (rtl) 1f - f else f)
        val corner = CornerRadius(size.height / 2f)

        drawRoundRect(colors.surfaceTop, cornerRadius = corner)

        val start = x(0f)
        val end = x(fraction)
        if (end != start) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(colors.accentStart, colors.accentEnd),
                    startX = start,
                    endX = end
                ),
                topLeft = Offset(minOf(start, end), 0f),
                size = Size(abs(end - start), size.height),
                cornerRadius = corner
            )
        }

        // Snap points: 2dp dots kept inside the rounded ends.
        val inset = corner.x.coerceAtMost(size.width / 2f)
        ticks.forEach { f ->
            drawCircle(
                color = if (f <= fraction) colors.onAccent else colors.textTertiary,
                radius = 1.dp.toPx(),
                center = Offset(x(f).coerceIn(inset, size.width - inset), center.y)
            )
        }
    }
}

private fun snapIfClose(value: Float, points: List<Float>, threshold: Float = 0.05f): Float {
    val nearest = points.minByOrNull { abs(it - value) } ?: value
    return if (abs(nearest - value) <= threshold) nearest else value
}

@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun StyledSliderPreview() {
    val a = remember { mutableFloatStateOf(0.5f) }
    XpodsTheme {
        StyledScaffold(
            title = "test",
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StyledSlider(
                    value = a.floatValue,
                    onValueChange = {
                        a.floatValue = it
                    },
                    valueRange = 0f..2f,
                    snapPoints = listOf(1f),
                    snapThreshold = 0.1f,
                    independent = true,
                )
                StyledSlider(
                    label = "Small label",
                    description = "This is a somewhat long description",
                    value = a.floatValue,
                    onValueChange = {
                        a.floatValue = it
                    },
                    valueRange = 0f..2f,
                    snapPoints = listOf(1f),
                    snapThreshold = 0.1f,
                    startLabel = "Less",
                    endLabel = "More",
                    independent = true,
                )
            }
        }
    }
}
