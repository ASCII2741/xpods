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


package io.github.ascii2741.xpods.presentation.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Values come from docs/design/chosen-design.json ("A - Midnight Signal"), colour table.
// Token names there: ink -> backgroundDeep, line/hairline -> hairline, text2 -> textSecondary,
// text3 -> textTertiary, cyan -> accentStart, violet -> accentEnd.
//
// Contrast: WCAG 2 ratios computed from the hex values, noted next to each token as
// "on surface / background / surfaceHigh" unless it says otherwise. Text needs 4.5:1; control
// outlines and icons need 3:1. hairline is decorative (dividers, card edges) and exempt.
@Immutable
data class XpodsColors(
    val isDark: Boolean,
    val background: Color,
    val backgroundDeep: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceTop: Color,
    val outline: Color,
    val hairline: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentStart: Color,
    val accentEnd: Color,
    val accentText: Color,
    val onAccent: Color,
    val ok: Color,
    val warn: Color,
    val error: Color,
    val scrim: Color,
) {
    /** The "signal" gradient (135 degrees, accentStart to accentEnd). Only for live/selected state and the one primary action. */
    val accentBrush: Brush = Brush.linearGradient(listOf(accentStart, accentEnd))
}

val XpodsDarkColors = XpodsColors(
    isDark = true,
    background = Color(0xFF0A0D22),
    backgroundDeep = Color(0xFF070916),
    surface = Color(0xFF111535),
    surfaceHigh = Color(0xFF1A1F4D),
    surfaceTop = Color(0xFF252B63),
    // DESIGN #2E3572 is only 1.58:1 on surface, too faint for the outlined button, switch track
    // and input field. Moved 45% towards textTertiary, the least that reaches 3:1:
    // 3.02 on surface, 3.26 on background.
    outline = Color(0xFF5A6099),
    hairline = Color(0x1ABEC8FF), // #BEC8FF at 10%
    text = Color(0xFFF2F4FF), // 16.20 / 17.52 / 14.22
    textSecondary = Color(0xFFB9BEE6), // 9.79 / 10.58 / 8.59
    textTertiary = Color(0xFF8F95C8), // 6.17 / 6.68 / 5.42; 4.55 on surfaceTop (switch off ring)
    accentStart = Color(0xFF22D3EE),
    accentEnd = Color(0xFFA78BFA),
    accentText = Color(0xFF67E3F5), // 11.74 / 12.69 / 10.31
    onAccent = Color(0xFF070916), // 10.97 on accentStart, 7.28 on accentEnd
    ok = Color(0xFF34D399), // 9.24 / 9.99 / 8.11
    warn = Color(0xFFFBBF24), // 10.64 / 11.50 / 9.34
    error = Color(0xFFFB7185), // 6.60 / 7.13 / 5.79
    scrim = Color(0x99070916), // derived: DESIGN sheets/dialogs "scrim Ink at 60%"
)

val XpodsLightColors = XpodsColors(
    isDark = false,
    background = Color(0xFFF4F5FC),
    backgroundDeep = Color(0xFFE9EBF8),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFECEEFA),
    surfaceTop = Color(0xFFDFE2F5),
    // DESIGN #C9CDE8 is only 1.57:1 on surface. Moved 62% towards textTertiary, the least that
    // reaches 3:1: 3.26 on surface, 3.00 on background (also the ring round the white slider thumb).
    outline = Color(0xFF878CB3),
    hairline = Color(0x1A141A50), // #141A50 at 10%
    text = Color(0xFF0B0E24), // 19.05 / 17.52 / 16.49
    textSecondary = Color(0xFF3F4470), // 9.24 / 8.50 / 8.00
    textTertiary = Color(0xFF5E6492), // 5.65 / 5.20 / 4.89; 4.40 on surfaceTop (switch off ring)
    // DESIGN cyan is #0891B2, but white onAccent text on it is only about 3.7:1. Darkened to the
    // light accentText #0E7490 per the critique's must-fix list.
    accentStart = Color(0xFF0E7490),
    accentEnd = Color(0xFF7C3AED),
    accentText = Color(0xFF0E7490), // 5.36 / 4.93 / 4.64
    onAccent = Color(0xFFFFFFFF), // 5.36 on accentStart, 5.70 on accentEnd
    ok = Color(0xFF047857), // 5.48 / 5.04 / 4.75
    // DESIGN #B45309 is 4.35:1 on surfaceHigh and 4.15:1 on its own 14% tag tint. Darkened 6%,
    // the least that passes both: 5.56 / 5.11 / 4.81, 4.54 on the tag tint.
    warn = Color(0xFFA94E08),
    error = Color(0xFFBE123C), // 6.29 / 5.78 / 5.44
    scrim = Color(0x99E9EBF8), // derived: DESIGN sheets/dialogs "scrim Ink at 60%"
)

val LocalXpodsColors = staticCompositionLocalOf { XpodsDarkColors }
