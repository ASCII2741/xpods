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

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.ascii2741.xpods.R

// res/font/inter.ttf is a static regular-weight file. Declared once at its real weight so Compose
// synthesises bold for 600 and up (it skips synthesis for a Font declared at the requested weight).
// When the file is replaced by the variable Inter, declare one Font per weight with
// FontVariation.Settings(FontVariation.weight(w)) instead.
val interFamily = FontFamily(Font(R.font.inter))

private fun inter(
    size: TextUnit,
    lineHeight: TextUnit,
    weight: FontWeight,
    tracking: TextUnit = 0.em,
    tabular: Boolean = false,
) = TextStyle(
    fontFamily = interFamily,
    fontSize = size,
    lineHeight = lineHeight,
    fontWeight = weight,
    letterSpacing = tracking,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

// Sizes, line heights, weights and tracking from the DESIGN typography list (tracking where the
// list omits it comes from the mockup CSS).
val XpodsType = XpodsTypeScale(
    numeralXL = inter(76.sp, 72.sp, FontWeight.ExtraBold, (-0.05).em, tabular = true),
    numeralL = inter(26.sp, 28.sp, FontWeight.ExtraBold, (-0.03).em, tabular = true),
    numeralM = inter(24.sp, 24.sp, FontWeight.ExtraBold, (-0.03).em, tabular = true),
    display = inter(26.sp, 32.sp, FontWeight.ExtraBold, (-0.03).em),
    title = inter(20.sp, 26.sp, FontWeight.Bold, (-0.01).em),
    cardTitle = inter(17.sp, 22.sp, FontWeight.Bold, (-0.01).em),
    rowTitle = inter(15.sp, 20.sp, FontWeight.SemiBold, (-0.005).em),
    body = inter(14.sp, 20.sp, FontWeight.Normal),
    description = inter(12.5.sp, 16.sp, FontWeight.Normal),
    button = inter(16.sp, 20.sp, FontWeight.Bold, (-0.005).em),
    buttonCompact = inter(14.sp, 20.sp, FontWeight.Bold),
    overline = inter(12.sp, 16.sp, FontWeight.SemiBold, 0.09.em),
    // DESIGN says 11/13; raised to the 12sp floor with the 16sp line height of the other 12sp styles.
    segmentLabel = inter(12.sp, 16.sp, FontWeight.SemiBold),
)

private val m3 = Typography()

private fun TextStyle.withInter(weight: FontWeight) = copy(fontFamily = interFamily, fontWeight = weight)

// Material slots mapped onto the Xpods scale so stock components and existing screens use it.
// Slots with no DESIGN role keep the Material size in Inter; nothing goes below 12sp.
val XpodsTypography = Typography(
    displayLarge = m3.displayLarge.withInter(FontWeight.ExtraBold),
    displayMedium = m3.displayMedium.withInter(FontWeight.ExtraBold),
    displaySmall = m3.displaySmall.withInter(FontWeight.ExtraBold),
    headlineLarge = m3.headlineLarge.withInter(FontWeight.ExtraBold),
    headlineMedium = m3.headlineMedium.withInter(FontWeight.ExtraBold),
    headlineSmall = XpodsType.display,
    titleLarge = XpodsType.title,
    titleMedium = XpodsType.cardTitle,
    titleSmall = XpodsType.rowTitle,
    bodyLarge = m3.bodyLarge.withInter(FontWeight.Normal),
    bodyMedium = XpodsType.body,
    bodySmall = XpodsType.description,
    labelLarge = XpodsType.buttonCompact,
    labelMedium = inter(13.sp, 18.sp, FontWeight.Medium), // DESIGN list-row trailing value 13/500
    labelSmall = XpodsType.segmentLabel,
    displayLargeEmphasized = m3.displayLarge.withInter(FontWeight.ExtraBold),
    displayMediumEmphasized = m3.displayMedium.withInter(FontWeight.ExtraBold),
    displaySmallEmphasized = m3.displaySmall.withInter(FontWeight.ExtraBold),
    headlineLargeEmphasized = m3.headlineLarge.withInter(FontWeight.ExtraBold),
    headlineMediumEmphasized = m3.headlineMedium.withInter(FontWeight.ExtraBold),
    headlineSmallEmphasized = XpodsType.display,
    titleLargeEmphasized = XpodsType.title.copy(fontWeight = FontWeight.ExtraBold),
    titleMediumEmphasized = XpodsType.cardTitle.copy(fontWeight = FontWeight.ExtraBold),
    titleSmallEmphasized = XpodsType.rowTitle.copy(fontWeight = FontWeight.Bold),
    bodyLargeEmphasized = m3.bodyLarge.withInter(FontWeight.SemiBold),
    bodyMediumEmphasized = XpodsType.body.copy(fontWeight = FontWeight.SemiBold),
    bodySmallEmphasized = XpodsType.description.copy(fontWeight = FontWeight.SemiBold),
    labelLargeEmphasized = XpodsType.buttonCompact.copy(fontWeight = FontWeight.ExtraBold),
    labelMediumEmphasized = inter(13.sp, 18.sp, FontWeight.Bold),
    labelSmallEmphasized = XpodsType.segmentLabel.copy(fontWeight = FontWeight.Bold),
)
