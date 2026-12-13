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

package io.github.ascii2741.xpods.presentation.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Card / list group: surface fill, 28dp corners, 1dp hairline edge, no shadow. Clips its content.
 * [live] adds the DESIGN live-card wash (accent at 7% fading out by 55%) and the 56x3dp signal notch.
 */
fun Modifier.xpodsCard(live: Boolean = false): Modifier = composed {
    val colors = Xpods.colors
    val shape = XpodsShapes.card
    var card = Modifier.clip(shape).background(colors.surface)
    if (live) {
        card = card
            .background(
                Brush.verticalGradient(
                    0f to colors.accentStart.copy(alpha = 0.07f),
                    // Fades to clear cyan: a clear violet end would tint the middle of the wash.
                    0.55f to colors.accentStart.copy(alpha = 0f),
                )
            )
            .drawBehind {
                val width = 56.dp.toPx()
                val height = 3.dp.toPx()
                val left = (size.width - width) / 2
                // Drawn from above the top edge so the clip leaves only the rounded bottom corners.
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(colors.accentStart, colors.accentEnd), startX = left, endX = left + width),
                    topLeft = Offset(left, -height),
                    size = Size(width, height * 2),
                    cornerRadius = CornerRadius(height),
                )
            }
    }
    card.border(1.dp, colors.hairline, shape)
}

/**
 * Soft glow under a gradient-filled live element (primary button, switch on, selected segment).
 * DESIGN: dark = 24dp accentStart at 28% plus 48dp accentEnd at 18%; light = one 18dp accentEnd
 * shadow at 22%, 6dp down. Drawn with gradient brushes only (no BlurMaskFilter), outside the bounds,
 * so put it before any clip in the chain.
 */
fun Modifier.xpodsGlow(shape: Shape, enabled: Boolean = true): Modifier =
    if (!enabled) this else composed {
        val colors = Xpods.colors
        Modifier.drawBehind {
            val corner = (shape.createOutline(size, layoutDirection, this) as? Outline.Rounded)
                ?.roundRect?.topLeftCornerRadius?.x ?: 0f
            if (colors.isDark) {
                halo(colors.accentStart.copy(alpha = 0.28f), 24.dp.toPx(), corner)
                halo(colors.accentEnd.copy(alpha = 0.18f), 48.dp.toPx(), corner)
            } else {
                translate(top = 6.dp.toPx()) {
                    halo(colors.accentEnd.copy(alpha = 0.22f), 18.dp.toPx(), corner)
                }
            }
        }
    }

/**
 * Rounded-rect halo: solid inside the bounds, fading to transparent over [spread] outside them
 * (linear gradients on the sides, radial gradients on the corners; the pieces do not overlap).
 * Starts at half of [color]'s alpha, as a CSS box-shadow is about half strength at the element edge.
 */
private fun DrawScope.halo(color: Color, spread: Float, cornerRadius: Float) {
    val w = size.width
    val h = size.height
    val r = cornerRadius.coerceIn(0f, minOf(w, h) / 2)
    val edge = color.copy(alpha = color.alpha / 2)
    val clear = color.copy(alpha = 0f)
    val reach = r + spread

    // Inside: a cross that leaves the four r x r corner squares to the radial pieces.
    drawRect(edge, Offset(r, 0f), Size(w - 2 * r, h))
    drawRect(edge, Offset(0f, r), Size(r, h - 2 * r))
    drawRect(edge, Offset(w - r, r), Size(r, h - 2 * r))

    // Sides.
    drawRect(Brush.verticalGradient(listOf(clear, edge), startY = -spread, endY = 0f), Offset(r, -spread), Size(w - 2 * r, spread))
    drawRect(Brush.verticalGradient(listOf(edge, clear), startY = h, endY = h + spread), Offset(r, h), Size(w - 2 * r, spread))
    drawRect(Brush.horizontalGradient(listOf(clear, edge), startX = -spread, endX = 0f), Offset(-spread, r), Size(spread, h - 2 * r))
    drawRect(Brush.horizontalGradient(listOf(edge, clear), startX = w, endX = w + spread), Offset(w, r), Size(spread, h - 2 * r))

    // Corners: quarter discs around each corner centre, solid up to r, fading out to r + spread.
    // Pairs are (corner centre, top-left of its reach x reach square).
    val corners = listOf(
        Offset(r, r) to Offset(-spread, -spread),
        Offset(w - r, r) to Offset(w - r, -spread),
        Offset(r, h - r) to Offset(-spread, h - r),
        Offset(w - r, h - r) to Offset(w - r, h - r),
    )
    for ((center, topLeft) in corners) {
        drawRect(
            brush = Brush.radialGradient(r / reach to edge, 1f to clear, center = center, radius = reach),
            topLeft = topLeft,
            size = Size(reach, reach),
        )
    }
}

/**
 * Scales to [XpodsMotion.pressScale] while pressed. With the system animator duration scale at 0,
 * Compose's MotionDurationScale ends the animation at once, so there is no animation.
 */
fun Modifier.xpodsPressScale(interactionSource: InteractionSource): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) XpodsMotion.pressScale else 1f,
        animationSpec = XpodsMotion.selectionSpring(),
        label = "xpodsPressScale",
    )
    Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
