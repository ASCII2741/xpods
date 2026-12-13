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

import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsPressScale

/**
 * 48dp Xpods icon button. Normal is plain (transparent), Tonal solid (surface plus hairline),
 * Outlined a 1.5dp outline and Filled the signal gradient. [contentDescription] is what TalkBack
 * reads for the button; pass it unless a visible label next to the button already says the same.
 */
@Composable
fun StyledIconButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    onClick: () -> Unit,
    enabled: Boolean = true,
    materialButtonStyle: MaterialButtonStyle = MaterialButtonStyle.Normal,
    contentDescription: String? = null,
) {
    val colors = Xpods.colors
    val shape = XpodsShapes.control
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val gradient = !surfaceColor.isSpecified && materialButtonStyle == MaterialButtonStyle.Filled
    val tint = when {
        iconTint.isSpecified -> iconTint
        gradient -> colors.onAccent
        surfaceColor.isSpecified -> contentColorFor(surfaceColor)
        else -> colors.textSecondary
    }

    Box(
        modifier
            .size(XpodsDimens.touchTarget)
            .alpha(if (enabled) 1f else 0.38f)
            .xpodsPressScale(interactionSource)
            .then(
                when {
                    surfaceColor.isSpecified -> Modifier.background(surfaceColor, shape)
                    gradient -> Modifier.background(colors.accentBrush, shape)
                    materialButtonStyle == MaterialButtonStyle.Tonal ->
                        Modifier
                            .background(colors.surface, shape)
                            .border(1.dp, colors.hairline, shape)
                    materialButtonStyle == MaterialButtonStyle.Outlined ->
                        Modifier.border(1.5.dp, colors.outline, shape)
                    else -> Modifier
                }
            )
            // No ripple, so keyboard focus needs its own mark: the DESIGN cyan focus ring.
            .then(if (focused) Modifier.border(2.dp, colors.accentStart, shape) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(XpodsDimens.iconSize),
            tint = tint
        )
    }
}

@Preview(uiMode = UI_MODE_NIGHT_NO, name = "Light")
@Preview(uiMode = UI_MODE_NIGHT_YES, name = "Dark")
@Composable
fun StyledIconButtonPreview() {
    XpodsTheme {
        Row(
            modifier = Modifier
                .background(Xpods.colors.background)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MaterialButtonStyle.entries.forEach { style ->
                StyledIconButton(
                    icon = XpodsIcons.Settings,
                    onClick = { },
                    materialButtonStyle = style,
                    contentDescription = style.name
                )
            }
        }
    }
}
