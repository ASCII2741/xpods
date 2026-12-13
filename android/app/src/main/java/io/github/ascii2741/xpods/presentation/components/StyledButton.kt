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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.xpodsGlow
import io.github.ascii2741.xpods.presentation.theme.xpodsPressScale

enum class MaterialButtonStyle {
    Tonal,
    Normal,
    Outlined,
    Filled
}

/**
 * Xpods button: Filled is the screen's one primary action (signal gradient and glow), Tonal a
 * surfaceHigh fill, Outlined a 1.5dp outline, Normal text only. [surfaceColor] and [tint] replace
 * the fill and content colour; a [surfaceColor] equal to the theme primary is the old way of
 * asking for the primary action, so it gets the gradient. [isInteractive] and [maxScale] are
 * ignored: the press feedback is always the design's 0.97 scale.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun StyledButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    maxScale: Float = 0.1f,
    enabled: Boolean = true,
    materialButtonStyle: MaterialButtonStyle = MaterialButtonStyle.Tonal,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = Xpods.colors
    val shape = XpodsShapes.button
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val gradient = if (surfaceColor.isSpecified) {
        surfaceColor == MaterialTheme.colorScheme.primary
    } else {
        materialButtonStyle == MaterialButtonStyle.Filled
    }
    // Disabled: any fill becomes a plain surfaceHigh and the label textTertiary (at least 4.5:1 in
    // both themes), instead of fading the button, which left labels unreadable on the gradient.
    val fill = when {
        !enabled -> if (gradient || surfaceColor.isSpecified || materialButtonStyle == MaterialButtonStyle.Tonal) {
            SolidColor(colors.surfaceHigh)
        } else {
            null
        }
        gradient -> colors.accentBrush
        surfaceColor.isSpecified -> SolidColor(surfaceColor)
        materialButtonStyle == MaterialButtonStyle.Tonal -> SolidColor(colors.surfaceHigh)
        else -> null
    }
    val contentColor = when {
        !enabled -> colors.textTertiary
        tint.isSpecified -> tint
        gradient -> colors.onAccent
        surfaceColor.isSpecified -> contentColorFor(surfaceColor)
        materialButtonStyle == MaterialButtonStyle.Normal -> colors.accentText
        else -> colors.text
    }

    Row(
        modifier
            .xpodsPressScale(interactionSource)
            // The glow dims (switches off) while pressed.
            .xpodsGlow(shape, enabled = gradient && enabled && !pressed)
            .then(if (fill != null) Modifier.background(fill, shape) else Modifier)
            .then(
                if (materialButtonStyle == MaterialButtonStyle.Outlined) {
                    Modifier.border(1.5.dp, colors.outline, shape)
                } else {
                    Modifier
                }
            )
            // No ripple, so keyboard focus needs its own mark: the DESIGN cyan focus ring.
            .then(if (focused) Modifier.border(2.dp, colors.accentStart, shape) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                // Exposes the disabled state to accessibility services as well.
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .defaultMinSize(minWidth = XpodsDimens.touchTarget, minHeight = XpodsDimens.buttonHeight)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides LocalTextStyle.current.merge(Xpods.type.button)
        ) {
            content()
        }
    }
}
