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

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

// Shape, spacing and motion tokens from docs/design/chosen-design.json ("A - Midnight Signal").

object XpodsShapes {
    val chip = RoundedCornerShape(12.dp)
    val badge = RoundedCornerShape(14.dp)
    val control = RoundedCornerShape(16.dp) // icon button, compact button
    val input = RoundedCornerShape(18.dp)
    val tile = RoundedCornerShape(20.dp)
    val button = RoundedCornerShape(20.dp)
    val segment = RoundedCornerShape(22.dp) // segmented track (ink well)
    val card = RoundedCornerShape(28.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    // DESIGN draws a full 16dp pill; the critique's must-fix asks for a rounded rectangle (10 to 12dp)
    // so the switch does not read as the stock Material/iOS one.
    val switchTrack = RoundedCornerShape(11.dp)
}

object XpodsDimens {
    val gutter = 16.dp
    val cardGap = 12.dp
    val tileGap = 8.dp
    val rowHPad = 16.dp
    val rowVPad = 10.dp
    val rowMinHeight = 64.dp
    val rowMinHeightCompact = 56.dp
    val touchTarget = 48.dp
    val topBarHeight = 56.dp
    val buttonHeight = 56.dp
    val buttonHeightCompact = 48.dp
    val iconSize = 22.dp
}

// Drive all motion with Compose animation APIs (animate*AsState, Animatable, transitions): they
// follow the system animator duration scale and end at once when it is 0 ("Remove animations").
object XpodsMotion {
    const val standardMillis: Int = 220
    val standardEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Segment thumb and switch thumb: damping 0.8, stiffness 400. */
    fun <T> selectionSpring(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 400f)

    const val pressScale: Float = 0.97f
}

@Immutable
data class XpodsTypeScale(
    val numeralXL: TextStyle,
    val numeralL: TextStyle,
    val numeralM: TextStyle,
    val display: TextStyle,
    val title: TextStyle,
    val cardTitle: TextStyle,
    val rowTitle: TextStyle,
    val body: TextStyle,
    val description: TextStyle,
    val button: TextStyle,
    val buttonCompact: TextStyle,
    /** Callers uppercase the text themselves; Compose has no text-transform. */
    val overline: TextStyle,
    val segmentLabel: TextStyle,
)

val LocalXpodsType = staticCompositionLocalOf { XpodsType }

object Xpods {
    val colors: XpodsColors
        @Composable @ReadOnlyComposable get() = LocalXpodsColors.current

    val type: XpodsTypeScale
        @Composable @ReadOnlyComposable get() = LocalXpodsType.current
}
