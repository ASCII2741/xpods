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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsColors
import kotlin.math.min

// Original Xpods line art: a generic stem earbud and case built from primitives, not traced from
// any product render. All of it is decorative (no semantics); callers describe it where needed.

enum class BudSide { Left, Right }

/** Bud head on the 40x48 bud grid. The grid is drawn as the right bud; the left bud is it mirrored. */
private val BudHead = PathParser().parsePathString(
    "M13 13.5C13 7.6 17.6 4 22.5 4C28.3 4 32 8.2 32 13.5C32 19.6 27.8 24 22 24C16.6 24 13 19.8 13 13.5Z",
).toPath()

/** Outline colour of the art: the design's dark value #DDE1FF is the text colour at about 90%. */
private val XpodsColors.artLine: Color get() = if (isDark) text.copy(alpha = 0.9f) else text

/** One earbud: tilted ear tip behind a rounded head, a stem, a cyan vent and a violet sensor line. */
@Composable
fun BudArt(side: BudSide, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val c = Xpods.colors
    val line = c.artLine
    Canvas(modifier.size(40.dp, 48.dp).then(if (dimmed) Modifier.alpha(0.38f) else Modifier)) {
        onGrid(40f, 48f, mirror = side == BudSide.Left) {
            rotate(-18f, pivot = Offset(11f, 15f)) {
                drawOval(c.surfaceTop, topLeft = Offset(5.5f, 7f), size = Size(11f, 16f))
                drawOval(c.textTertiary, topLeft = Offset(5.5f, 7f), size = Size(11f, 16f), style = Stroke(1.5f))
            }
            val stemTopLeft = Offset(20f, 16f)
            val stemSize = Size(8.5f, 28f)
            drawRoundRect(c.surfaceHigh, topLeft = stemTopLeft, size = stemSize, cornerRadius = CornerRadius(4.25f))
            drawRoundRect(
                line,
                topLeft = stemTopLeft,
                size = stemSize,
                cornerRadius = CornerRadius(4.25f),
                style = Stroke(1.6f),
            )
            drawPath(BudHead, c.surfaceHigh)
            drawPath(BudHead, line, style = Stroke(1.6f))
            drawLine(c.accentStart, Offset(21f, 9.5f), Offset(26f, 9.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(c.accentEnd, Offset(24.2f, 38f), Offset(24.2f, 41f), strokeWidth = 1.8f, cap = StrokeCap.Round)
        }
    }
}

/** The case: a rounded body with a lid line and a status dot in [statusColor]. */
@Composable
fun CaseArt(modifier: Modifier = Modifier, statusColor: Color = Xpods.colors.ok) {
    val c = Xpods.colors
    val line = c.artLine
    Canvas(modifier.size(44.dp, 40.dp)) {
        onGrid(44f, 40f) {
            val bodyTopLeft = Offset(4f, 5f)
            val bodySize = Size(36f, 31f)
            drawRoundRect(c.surfaceHigh, topLeft = bodyTopLeft, size = bodySize, cornerRadius = CornerRadius(11f))
            drawRoundRect(
                line,
                topLeft = bodyTopLeft,
                size = bodySize,
                cornerRadius = CornerRadius(11f),
                style = Stroke(1.6f),
            )
            drawLine(c.textTertiary, Offset(4.8f, 16.5f), Offset(39.2f, 16.5f), strokeWidth = 1.4f)
            drawCircle(statusColor, radius = 1.9f, center = Offset(22f, 23f))
        }
    }
}

/** The Xpods mark (woven X with stereo waves), from R.drawable.xpods_mark. */
@Composable
fun XpodsMark(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.xpods_mark), contentDescription = null, modifier = modifier)
}

/** The word Xpods with the X in the accent gradient. */
@Composable
fun XpodsWordmark(modifier: Modifier = Modifier, style: TextStyle = Xpods.type.title) {
    val c = Xpods.colors
    // Two texts so the gradient spans the X alone; the absolute arrangement keeps the word left-to-right in RTL.
    Row(modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.Absolute.Left) {
        BasicText("X", Modifier.alignByBaseline(), style = style.copy(brush = c.accentBrush))
        BasicText("pods", Modifier.alignByBaseline(), style = style.copy(color = c.text))
    }
}

/** Draws [block] on a [w] x [h] grid, scaled to fit and centred; [mirror] flips it horizontally. */
private fun DrawScope.onGrid(w: Float, h: Float, mirror: Boolean = false, block: DrawScope.() -> Unit) {
    val s = min(size.width / w, size.height / h)
    val dx = (size.width - w * s) / 2f
    val dy = (size.height - h * s) / 2f
    withTransform({
        translate(dx, dy)
        scale(s, s, pivot = Offset.Zero)
        if (mirror) scale(-1f, 1f, pivot = Offset(w / 2f, h / 2f))
    }, block)
}
