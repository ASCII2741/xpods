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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryStatus
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import kotlin.math.roundToInt

/**
 * One battery gauge: an 88dp ring with [art] inside, the level under it and [label] below that.
 * A null [battery] is unknown (dashed track, en dash). The ring and numeral turn warn at 20% and
 * below and error at 10% and below; [art] gets the matching status colour (ok, warn, error, or
 * text3 when unknown) for the case's status dot. An optional [note] is a small line under the label.
 */
@Composable
fun BatteryIndicator(
    battery: Battery?,
    label: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    art: @Composable (statusColor: Color) -> Unit,
) {
    val colors = Xpods.colors
    val level = battery?.level?.coerceIn(0, 100)
    val charging = battery?.status == BatteryStatus.CHARGING || battery?.status == BatteryStatus.OPTIMIZED_CHARGING
    val alertColor = when {
        level == null -> null
        level <= 10 -> colors.error
        level <= 20 -> colors.warn
        else -> null
    }
    val statusColor = alertColor ?: if (level == null) colors.textTertiary else colors.ok

    // Sweeps up from empty when the gauge first appears (on connect), then follows the level.
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(level) {
        sweep.animateTo((level ?: 0) / 100f, tween(durationMillis = 600, easing = LinearOutSlowInEasing))
    }

    val levelDescription = when {
        level == null -> stringResource(R.string.home_battery_unknown, label)
        charging -> stringResource(R.string.home_battery_level_charging, label, level)
        else -> stringResource(R.string.home_battery_level, label, level)
    }
    val description = if (note == null) levelDescription else "$levelDescription, $note"

    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .drawBehind {
                    val stroke = 5.dp.toPx()
                    val diameter = size.minDimension - stroke
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    val arcSize = Size(diameter, diameter)
                    if (level == null) {
                        drawArc(
                            color = colors.surfaceTop,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(
                                width = stroke,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
                            )
                        )
                    } else {
                        drawArc(
                            color = colors.surfaceTop,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke)
                        )
                        val progress = sweep.value
                        if (progress > 0f) {
                            drawArc(
                                brush = alertColor?.let { SolidColor(it) } ?: colors.accentBrush,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            art(statusColor)
        }

        Text(
            text = if (level == null) {
                buildAnnotatedString { append("–") }
            } else {
                buildAnnotatedString {
                    // Counts up with the sweep.
                    append((sweep.value * 100).roundToInt().toString())
                    withStyle(SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textTertiary)) {
                        append("%")
                    }
                }
            },
            style = Xpods.type.numeralM,
            color = if (level == null) colors.textTertiary else alertColor ?: colors.text,
            modifier = Modifier.padding(top = 8.dp)
        )

        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (charging) {
                Icon(
                    imageVector = XpodsIcons.Bolt,
                    contentDescription = null,
                    tint = colors.ok,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = Xpods.type.description.copy(fontWeight = FontWeight.Medium),
                color = colors.textTertiary
            )
        }

        if (note != null) {
            Text(
                text = note,
                style = Xpods.type.description,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
