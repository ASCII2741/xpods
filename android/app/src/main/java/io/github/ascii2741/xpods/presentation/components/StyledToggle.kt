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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard

@Composable
fun StyledToggle(
    title: String? = null,
    label: String,
    description: String? = null,
    checked: Boolean = false,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    header: Boolean = false
) {
    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        title?.let { StyledListTitle(it) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // A header toggle switches a whole feature; its card is lit while the feature is on.
                .xpodsCard(live = header && checked)
        ) {
            StyledToggleContent(
                label = label,
                description = description,
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                index = 0,
                count = 1
            )
        }
    }
}

@Composable
fun StyledListScope.StyledToggle(
    label: String,
    description: String? = null,
    checked: Boolean = false,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    item { index, count ->
        StyledToggleContent(
            label = label,
            description = description,
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            index = index,
            count = count
        )
    }
}

@Composable
private fun StyledToggleContent(
    label: String,
    description: String?,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int
) {
    val haptics = LocalHapticFeedback.current
    StyledListRow(
        // The whole row is the switch: one focusable node, read once with its state. Compose sets
        // the "On"/"Off" state description itself for Role.Switch.
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = {
                haptics.performHapticFeedback(
                    if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                )
                onCheckedChange(it)
            }
        ),
        name = label,
        description = description,
        descriptionAsValue = false,
        index = index,
        count = count,
        dimmed = !enabled,
        trailing = { StyledSwitchTrack(checked = checked) }
    )
}

@Preview(name = "Dark")
@Composable
private fun StyledToggleDarkPreview() = StyledTogglePreview(darkTheme = true)

@Preview(name = "Light")
@Composable
private fun StyledToggleLightPreview() = StyledTogglePreview(darkTheme = false)

@Composable
private fun StyledTogglePreview(darkTheme: Boolean) {
    var first by remember { mutableStateOf(true) }
    var second by remember { mutableStateOf(false) }
    XpodsTheme(darkTheme = darkTheme) {
        Column(
            modifier = Modifier
                .background(Xpods.colors.background)
                .padding(16.dp)
        ) {
            StyledToggle(
                label = "Header toggle",
                description = "This is an example description for the styled toggle.",
                checked = first,
                onCheckedChange = { first = it },
                header = true
            )
            StyledList(title = "List") {
                StyledToggle(
                    label = "On",
                    description = "This is an example description for the styled toggle.",
                    checked = first,
                    onCheckedChange = { first = it }
                )
                StyledToggle(label = "Off", checked = second, onCheckedChange = { second = it })
                StyledToggle(label = "Disabled", checked = true, enabled = false, onCheckedChange = {})
            }
        }
    }
}
