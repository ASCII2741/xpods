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

package io.github.ascii2741.xpods.presentation.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.EqPresets
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsUiState
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.presentation.viewmodel.demoState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** Travel of a band handle; band offsets are pixels within half of it either side of the middle. */
private val BandTravel = 200.dp
private val BandThumbSize = 26.dp
private val BandTrackWidth = 6.dp

@Composable
fun EqualizerRoute(viewModel: AirPodsViewModel) {
    val state by viewModel.uiState.collectAsState()

    Box (
        modifier = Modifier
            .fillMaxSize()
    ) {
        EqualizerScreen(
            state = state,
            topPadding = 0.dp,
            bottomPadding = 0.dp,
            setCustomEqEnabled = viewModel::setCustomEqEnabled,
            setCustomEq = viewModel::setCustomEq
        )
    }
}

@OptIn(FlowPreview::class)
@Composable
fun EqualizerScreen(
    state: AirPodsUiState,
    topPadding: Dp = 16.dp,
    bottomPadding: Dp = 16.dp,
    setCustomEqEnabled: (Boolean) -> Unit,
    setCustomEq: (Int, Int, Int) -> Unit
) {
    val customEq = state.customEq

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .padding(horizontal = XpodsDimens.gutter)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
    ) {
        val maxOffset = with(LocalDensity.current) { BandTravel.toPx() } / 2

        val offsets = remember(state.customEq) {
            listOf(
                mutableFloatStateOf(lerp(maxOffset, -maxOffset, customEq.low.toFloat() / 100)),
                mutableFloatStateOf(lerp(maxOffset, -maxOffset, customEq.mid.toFloat() / 100)),
                mutableFloatStateOf(lerp(maxOffset, -maxOffset, customEq.high.toFloat() / 100))
            )
        }

        LaunchedEffect(offsets) {
            snapshotFlow {
                Triple(
                    offsets[0].floatValue,
                    offsets[1].floatValue,
                    offsets[2].floatValue
                )
            }
                .debounce(100.milliseconds) // cool, should've been using this since the very beginning
                .collect { (lowF, midF, highF) ->
                    val low =
                        100 - ((lowF / (2 * maxOffset) + 0.5f) * 100).roundToInt()
                    val mid =
                        100 - ((midF / (2 * maxOffset) + 0.5f) * 100).roundToInt()
                    val high =
                        100 - ((highF / (2 * maxOffset) + 0.5f) * 100).roundToInt()

                    setCustomEq(low, mid, high)
                }
        }

        Spacer(modifier = Modifier.height(topPadding))

        val enabled = customEq.isEnabled()

        Row(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EqualizerPresetChip(
                label = stringResource(R.string.recommended),
                selected = !enabled,
                onClick = { setCustomEqEnabled(false) }
            )
            EqualizerPresetChip(
                label = stringResource(R.string.custom),
                selected = enabled,
                onClick = { setCustomEqEnabled(true) }
            )
        }

        Crossfade (
            customEq.isEnabled()
        ) { visible ->
            if (!visible) {
                Text(
                    text = stringResource(R.string.eq_recommended_description),
                    style = Xpods.type.description,
                    color = Xpods.colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            } else Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
            ) {
                val current = EqPresets.matching(customEq.low, customEq.mid, customEq.high)
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EqPresets.BUILT_IN.forEach { preset ->
                        EqualizerPresetChip(
                            label = stringResource(
                                when (preset.id) {
                                    "bass" -> R.string.eq_preset_bass
                                    "vocal" -> R.string.eq_preset_vocal
                                    else -> R.string.eq_preset_treble
                                }
                            ),
                            selected = preset == current,
                            onClick = {
                                offsets[0].floatValue = lerp(maxOffset, -maxOffset, preset.low / 100f)
                                offsets[1].floatValue = lerp(maxOffset, -maxOffset, preset.mid / 100f)
                                offsets[2].floatValue = lerp(maxOffset, -maxOffset, preset.high / 100f)
                            }
                        )
                    }
                }

                EqualizerCard(
                    lowOffset = offsets[0],
                    midOffset = offsets[1],
                    highOffset = offsets[2]
                )

                val resetButtonEnabled = remember(offsets) { derivedStateOf { !offsets.all { it.floatValue == 0f } } }

                StyledButton(
                    onClick = {
                        offsets[0].floatValue = 0f
                        offsets[1].floatValue = 0f
                        offsets[2].floatValue = 0f
                    },
                    modifier = Modifier.fillMaxWidth(),
                    isInteractive = false,
                    enabled = resetButtonEnabled.value
                ) {
                    Text(text = stringResource(R.string.reset))
                }
            }
        }

        Spacer(modifier = Modifier.height(bottomPadding))
    }
}

/** DESIGN chip; the selected one carries the signal gradient and a check, so state is not colour alone. */
@Composable
private fun EqualizerPresetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Xpods.colors
    Row(
        modifier = Modifier
            // 48dp touch target around the 26dp chip.
            .minimumInteractiveComponentSize()
            .clip(XpodsShapes.chip)
            .background(if (selected) colors.accentBrush else SolidColor(colors.surfaceHigh))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 26.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (selected) {
            Icon(
                imageVector = XpodsIcons.Check,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = Xpods.type.segmentLabel,
            color = if (selected) colors.onAccent else colors.textSecondary
        )
    }
}

@Composable
fun EqualizerCard(
    lowOffset: MutableState<Float>,
    midOffset: MutableState<Float>,
    highOffset: MutableState<Float>
) {
    val maxOffset = with(LocalDensity.current) { BandTravel.toPx() } / 2

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .xpodsCard()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        EqualizerBand(stringResource(R.string.eq_low), lowOffset, maxOffset, Modifier.weight(1f))
        EqualizerBand(stringResource(R.string.eq_mid), midOffset, maxOffset, Modifier.weight(1f))
        EqualizerBand(stringResource(R.string.eq_high), highOffset, maxOffset, Modifier.weight(1f))
    }
}

/**
 * One band: a surfaceTop track, the signal gradient from the flat middle to the handle, and a
 * handle drawn like StyledSlider's thumb. Dragging anywhere in the column moves it; TalkBack
 * adjusts it as a slider on the same 0..100 Custom EQ scale the screen sends (top = 100).
 */
@Composable
private fun EqualizerBand(
    label: String,
    offset: MutableState<Float>,
    maxOffset: Float,
    modifier: Modifier = Modifier
) {
    val colors = Xpods.colors
    val interactionSource = remember { MutableInteractionSource() }
    val dragging by interactionSource.collectIsDraggedAsState()
    val halo by animateDpAsState(
        targetValue = if (dragging) 8.dp else 4.dp,
        animationSpec = XpodsMotion.selectionSpring(),
        label = "equalizerHalo"
    )
    val value = 50f - offset.value / (2 * maxOffset) * 100f

    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..100f)
                setProgress { target ->
                    offset.value = (50f - target.coerceIn(0f, 100f)) / 100f * 2 * maxOffset
                    true
                }
            }
            .draggable(
                state = rememberDraggableState { delta ->
                    offset.value = (offset.value + delta).coerceIn(-maxOffset, maxOffset)
                },
                orientation = Orientation.Vertical,
                interactionSource = interactionSource
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(BandTravel + BandThumbSize)
        ) {
            val x = size.width / 2f
            val thumbRadius = BandThumbSize.toPx() / 2f
            val middle = size.height / 2f
            val handleY = middle + offset.value
            val trackWidth = BandTrackWidth.toPx()
            val corner = CornerRadius(trackWidth / 2f)

            drawRoundRect(
                color = colors.surfaceTop,
                topLeft = Offset(x - trackWidth / 2f, thumbRadius),
                size = Size(trackWidth, size.height - 2 * thumbRadius),
                cornerRadius = corner
            )
            // The flat (50) mark.
            drawLine(
                color = colors.textTertiary,
                start = Offset(x - 8.dp.toPx(), middle),
                end = Offset(x + 8.dp.toPx(), middle),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawRoundRect(
                brush = colors.accentBrush,
                topLeft = Offset(x - trackWidth / 2f, minOf(middle, handleY)),
                size = Size(trackWidth, abs(handleY - middle)),
                cornerRadius = corner
            )

            // Dark: cyan halo. Light: violet halo plus an outline ring, so the white handle shows on a white card.
            val handle = Offset(x, handleY)
            drawCircle(
                color = if (colors.isDark) colors.accentStart.copy(alpha = 0.22f) else colors.accentEnd.copy(alpha = 0.14f),
                radius = thumbRadius + halo.toPx(),
                center = handle
            )
            if (!colors.isDark) drawCircle(colors.outline, radius = thumbRadius + 1.5.dp.toPx(), center = handle)
            // DESIGN slider thumb: white in both themes (no token), as in StyledSlider.
            drawCircle(Color.White, radius = thumbRadius, center = handle)
        }
        Text(
            text = label.uppercase(),
            style = Xpods.type.overline,
            color = colors.textTertiary,
            modifier = Modifier
                .padding(top = 12.dp)
                .clearAndSetSemantics { }
        )
    }
}

@Preview(name = "Dark")
@Composable
fun EqualizerScreenPreviewDark() = EqualizerScreenPreview(darkTheme = true)

@Preview(name = "Light")
@Composable
fun EqualizerScreenPreviewLight() = EqualizerScreenPreview(darkTheme = false)

@Composable
private fun EqualizerScreenPreview(darkTheme: Boolean) {
    XpodsTheme(darkTheme = darkTheme) {
        val state = remember { mutableStateOf(demoState) }
        Box (
            modifier = Modifier
                .wrapContentHeight()
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            EqualizerScreen(
                state = state.value,
                setCustomEqEnabled = { state.value = state.value.copy(customEq = state.value.customEq.copy(state = if (it) 2 else 1)) },
                setCustomEq = {low, mid, high -> state.value = state.value.copy(customEq = state.value.customEq.copy(low = low, mid = mid, high = high))}
            )
        }
    }
}
