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

package io.github.ascii2741.xpods.presentation.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes

/** The gauge runs 240 degrees clockwise from lower left (150 degrees from 3 o'clock) to lower right. */
private const val GAUGE_START_DEGREES = 150f
private const val GAUGE_SWEEP_DEGREES = 240f

/** DESIGN live pulse: glow alpha 0.6 to 1 and back over about one beat. */
private const val PULSE_HALF_MILLIS = 500

private val GaugeWidth = 208.dp
private val GaugeHeight = 196.dp
private val GaugeStroke = 8.dp

/** Faint, widening round-capped strokes stand in for the blurred glow behind the progress. */
private val GlowStrokes = listOf(14.dp, 20.dp, 26.dp)

/**
 * The live hero numeral: [value] in numeralXL (signal gradient while [live]) over its [unit].
 * With [progress] (0 to 1) it sits in a 240-degree arc gauge whose progress glows while live; the
 * glow pulses unless the system's animations are off. The numeral shrinks to fit its width, so it
 * does not overflow at large font scales. Read out as one "value unit".
 */
@Composable
fun LiveReading(
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    live: Boolean = true,
) {
    val colors = Xpods.colors
    val numeral = Xpods.type.numeralXL
    val animationsOn = remember { ValueAnimator.areAnimatorsEnabled() }
    val description = "$value $unit"
    Box(
        modifier = modifier
            .then(if (progress != null) Modifier.size(GaugeWidth, GaugeHeight) else Modifier.fillMaxWidth())
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        if (progress != null) {
            val pulse = if (live && animationsOn) {
                rememberInfiniteTransition(label = "livePulse").animateFloat(
                    initialValue = 0.6f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(PULSE_HALF_MILLIS), RepeatMode.Reverse),
                    label = "livePulseAlpha"
                )
            } else {
                null
            }
            Canvas(modifier = Modifier.matchParentSize()) {
                val inset = GlowStrokes.last().toPx() / 2
                val diameter = size.width - 2 * inset
                val topLeft = Offset(inset, inset)
                val arcSize = Size(diameter, diameter)
                val stroke = Stroke(GaugeStroke.toPx(), cap = StrokeCap.Round)
                drawArc(colors.surfaceTop, GAUGE_START_DEGREES, GAUGE_SWEEP_DEGREES, false, topLeft, arcSize, style = stroke)
                val sweep = GAUGE_SWEEP_DEGREES * progress.coerceIn(0f, 1f)
                if (sweep > 0f) {
                    if (live) {
                        // Read here, so the pulse redraws the gauge without recomposing it.
                        val glow = 0.1f * (pulse?.value ?: 1f)
                        for (width in GlowStrokes) {
                            drawArc(
                                brush = colors.accentBrush,
                                startAngle = GAUGE_START_DEGREES,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                alpha = glow,
                                style = Stroke(width.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    drawArc(
                        brush = if (live) colors.accentBrush else SolidColor(colors.textTertiary),
                        startAngle = GAUGE_START_DEGREES,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = if (progress != null) 28.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                modifier = Modifier.fillMaxWidth(),
                color = if (live) Color.Unspecified else colors.text,
                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = numeral.fontSize),
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = if (live) numeral.copy(brush = colors.accentBrush) else numeral
            )
            Text(
                text = unit.uppercase(LocalConfiguration.current.locales[0]),
                style = Xpods.type.overline,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** One figure of a stat row: an overline [label] over [value] in numeralL, which shrinks to fit the tile. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = Xpods.colors
    val shape = XpodsShapes.tile
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.hairline, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label.uppercase(LocalConfiguration.current.locales[0]),
            style = Xpods.type.overline,
            color = colors.textTertiary
        )
        Text(
            text = value,
            modifier = Modifier.fillMaxWidth(),
            color = colors.text,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = Xpods.type.numeralL.fontSize),
            maxLines = 1,
            style = Xpods.type.numeralL
        )
    }
}
