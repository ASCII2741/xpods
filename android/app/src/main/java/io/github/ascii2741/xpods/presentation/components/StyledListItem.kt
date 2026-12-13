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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.xpodsCard

@Composable
fun StyledListItem(
    modifier: Modifier = Modifier,
    title: String? = null,
    name: String,
    onClick: (() -> Unit)?,
    description: String? = null,
    height: Dp = 58.dp,
    enabled: Boolean = true,
    orientation: ListItemOrientation = ListItemOrientation.Horizontal,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Column {
        title?.let { StyledListTitle(it) }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .xpodsCard()
        ) {
            StyledListItemContent(
                name = name,
                onClick = onClick,
                description = description,
                height = height,
                enabled = enabled,
                index = 0,
                count = 1,
                orientation = orientation,
                leadingContent = leadingContent,
                trailingContent = trailingContent
            )
        }
    }
}

@Composable
fun StyledListScope.StyledListItem(
    modifier: Modifier = Modifier,
    name: String,
    onClick: (() -> Unit)? = null,
    description: String? = null,
    enabled: Boolean = onClick != null,
    orientation: ListItemOrientation = ListItemOrientation.Horizontal,
    selected: Boolean? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    item { index, count ->
        StyledListItemContent(
            name = name,
            onClick = onClick,
            description = description,
            enabled = enabled,
            index = index,
            count = count,
            orientation = orientation,
            modifier = modifier,
            selected = selected,
            leadingContent = leadingContent,
            trailingContent = trailingContent
        )
    }
}

enum class ListItemOrientation{
    Horizontal,
    Vertical
}

@Composable
private fun StyledListItemContent(
    modifier: Modifier = Modifier,
    name: String,
    onClick: (() -> Unit)?,
    description: String? = null,
    height: Dp = XpodsDimens.rowMinHeight,
    enabled: Boolean = true,
    index: Int,
    count: Int,
    orientation: ListItemOrientation = ListItemOrientation.Horizontal,
    selected: Boolean? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = Xpods.colors
    val descriptionAsValue = orientation == ListItemOrientation.Horizontal
    val interaction = when {
        // Read-only rows: title and value are announced together.
        onClick == null -> Modifier.semantics(mergeDescendants = true) {}
        selected != null -> Modifier.selectable(
            selected = selected,
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick
        )
        else -> Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }
    StyledListRow(
        modifier = modifier.then(interaction),
        name = name,
        description = description,
        descriptionAsValue = descriptionAsValue,
        index = index,
        count = count,
        minHeight = maxOf(height, XpodsDimens.rowMinHeight),
        dimmed = onClick != null && !enabled,
        leadingContent = leadingContent,
        trailing = {
            when {
                trailingContent != null -> trailingContent()
                onClick == null || selected == false -> {}
                selected == true -> Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(colors.accentStart.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = XpodsIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.accentText
                    )
                }
                // A trailing value already says the row opens something; a chevron as well reads like an iOS list.
                descriptionAsValue && description != null -> {}
                else -> Icon(
                    imageVector = XpodsIcons.Forward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colors.textTertiary
                )
            }
        }
    )
}

/**
 * One list row: leading slot, title with the description under it (or, as a value, at the end),
 * trailing slot, and a hairline to the next row inset to the text edge. [modifier] carries the
 * row's interaction (click, selection or toggle), so the whole row is the touch target.
 */
@Composable
internal fun StyledListRow(
    modifier: Modifier,
    name: String,
    description: String?,
    descriptionAsValue: Boolean,
    index: Int,
    count: Int,
    minHeight: Dp = XpodsDimens.rowMinHeight,
    dimmed: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    val colors = Xpods.colors
    var leadingWidth by remember { mutableIntStateOf(0) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .alpha(if (dimmed) 0.38f else 1f)
                .padding(horizontal = XpodsDimens.rowHPad, vertical = XpodsDimens.rowVPad),
            horizontalArrangement = Arrangement.spacedBy(RowGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                Box(modifier = Modifier.onSizeChanged { leadingWidth = it.width }) {
                    leadingContent()
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = name, style = Xpods.type.rowTitle, color = colors.text)
                if (description != null && !descriptionAsValue) {
                    Text(
                        text = description,
                        style = Xpods.type.description,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (description != null && descriptionAsValue) {
                Text(
                    text = description,
                    style = Xpods.type.body,
                    color = colors.textSecondary,
                    textAlign = TextAlign.End,
                    // Measured before the title: capped at half the row so a long value cannot push the title out.
                    modifier = Modifier.layout { measurable, constraints ->
                        val maxWidth =
                            if (constraints.hasBoundedWidth) constraints.maxWidth / 2 else constraints.maxWidth
                        val placeable = measurable.measure(constraints.copy(maxWidth = maxWidth))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
                )
            }
            trailing()
        }
        if (index + 1 < count) {
            val leadingInset =
                if (leadingContent != null) with(LocalDensity.current) { leadingWidth.toDp() } + RowGap else 0.dp
            HorizontalDivider(
                modifier = Modifier.padding(start = XpodsDimens.rowHPad + leadingInset, end = XpodsDimens.rowHPad),
                thickness = 1.dp,
                color = colors.hairline
            )
        }
    }
}

private val RowGap = 14.dp
