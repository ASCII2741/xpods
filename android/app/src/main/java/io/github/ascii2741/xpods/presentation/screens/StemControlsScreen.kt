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

package io.github.ascii2741.xpods.presentation.screens

import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.StemPressType
import io.github.ascii2741.xpods.companion.CompanionLink
import io.github.ascii2741.xpods.data.StemAction
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledBottomSheet
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListScope
import io.github.ascii2741.xpods.presentation.components.StyledSwitchTrack
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.services.StemPolicy

/** Every press that can be changed: the AirPod (true = left) and the press type. */
private val PRESSES = listOf(true, false).flatMap { left -> StemPolicy.REMAPPABLE.map { left to it } }

/**
 * What each press on each AirPod does. [actions] is keyed by [StemPolicy.prefKey]; a missing key
 * means the default. [cycleModes] holds the listening modes a "Change listening mode" press goes
 * through: 1 off, 2 noise cancellation, 4 transparency, 8 adaptive. [offAllowed] and [adaptive] are
 * whether Off and Adaptive can be among them.
 */
@Composable
fun StemControlsScreen(
    actions: Map<String, StemAction>,
    onActionChange: (prefKey: String, action: StemAction) -> Unit,
    conversationAwareness: Boolean,
    cycleModes: Int,
    offAllowed: Boolean,
    adaptive: Boolean,
    onToggleCycleMode: (bit: Int) -> Unit
) {
    // The press whose actions the sheet offers.
    var editing by rememberSaveable { mutableStateOf<Pair<Boolean, StemPressType>?>(null) }

    fun actionOf(left: Boolean, type: StemPressType): StemAction =
        actions[StemPolicy.prefKey(left, type)] ?: StemAction.defaultActions.getValue(type)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = XpodsDimens.gutter, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
    ) {
        for (left in listOf(true, false)) {
            StyledList(title = stringResource(if (left) R.string.left else R.string.right)) {
                StyledListItem(
                    name = stringResource(StemPressType.SINGLE_PRESS.label()),
                    description = stringResource(R.string.stem_once_note),
                    orientation = ListItemOrientation.Vertical,
                    trailingContent = {
                        Text(
                            text = stringResource(StemAction.PLAY_PAUSE.label()),
                            style = Xpods.type.body,
                            color = Xpods.colors.textSecondary
                        )
                    }
                )
                for (type in StemPolicy.REMAPPABLE) {
                    StyledListItem(
                        name = stringResource(type.label()),
                        description = stringResource(actionOf(left, type).label()),
                        onClick = { editing = left to type }
                    )
                }
            }
        }

        if (PRESSES.any { (left, type) -> actionOf(left, type) == StemAction.CYCLE_NOISE_CONTROL_MODES }) {
            // StyledList keeps the rows it was first built with, so other modes need a new list.
            key(offAllowed, adaptive) {
                StyledList(
                    title = stringResource(R.string.stem_cycle_title),
                    description = stringResource(R.string.stem_cycle_note)
                ) {
                    if (offAllowed) {
                        CycleModeRow(
                            name = R.string.off,
                            description = R.string.listening_mode_off_description,
                            icon = XpodsIcons.ModeOff,
                            checked = (cycleModes and 0x01) != 0,
                            onToggle = { onToggleCycleMode(0x01) }
                        )
                    }
                    CycleModeRow(
                        name = R.string.transparency,
                        description = R.string.listening_mode_transparency_description,
                        icon = XpodsIcons.ModeTransparency,
                        checked = (cycleModes and 0x04) != 0,
                        onToggle = { onToggleCycleMode(0x04) }
                    )
                    if (adaptive) {
                        CycleModeRow(
                            name = R.string.adaptive,
                            description = R.string.listening_mode_adaptive_description,
                            icon = XpodsIcons.ModeAdaptive,
                            checked = (cycleModes and 0x08) != 0,
                            onToggle = { onToggleCycleMode(0x08) }
                        )
                    }
                    CycleModeRow(
                        name = R.string.noise_cancellation,
                        description = R.string.listening_mode_noise_cancellation_description,
                        icon = XpodsIcons.ModeNoiseCancellation,
                        checked = (cycleModes and 0x02) != 0,
                        onToggle = { onToggleCycleMode(0x02) }
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.stem_call_note),
            style = Xpods.type.description,
            color = Xpods.colors.textTertiary,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        StyledButton(
            onClick = {
                for ((left, type) in PRESSES) {
                    onActionChange(StemPolicy.prefKey(left, type), StemAction.defaultActions.getValue(type))
                }
            },
            modifier = Modifier.fillMaxWidth(),
            materialButtonStyle = MaterialButtonStyle.Outlined
        ) {
            Text(stringResource(R.string.stem_reset))
        }
    }

    editing?.let { (left, type) ->
        StyledBottomSheet(visible = true, onDismiss = { editing = null }) {
            ActionChoices(
                left = left,
                type = type,
                selected = actionOf(left, type),
                conversationAwareness = conversationAwareness,
                onSelect = {
                    onActionChange(StemPolicy.prefKey(left, type), it)
                    editing = null
                }
            )
        }
    }
}

/** The sheet's content: which press is being changed, and one radio row for each action. */
@Composable
private fun ActionChoices(
    left: Boolean,
    type: StemPressType,
    selected: StemAction,
    conversationAwareness: Boolean,
    onSelect: (StemAction) -> Unit
) {
    val context = LocalContext.current
    // Android lets the service open the assistant from the background only with one of these two.
    fun blocked() = !Settings.canDrawOverlays(context) && !CompanionLink.isAssociated(context)
    var assistantBlocked by remember { mutableStateOf(blocked()) }
    // Read again when the user comes back from the settings that allow it.
    LifecycleResumeEffect(context) {
        assistantBlocked = blocked()
        onPauseOrDispose { }
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
    ) {
        Column {
            Text(
                text = stringResource(type.label()),
                style = Xpods.type.cardTitle,
                color = Xpods.colors.text,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(if (left) R.string.left else R.string.right),
                style = Xpods.type.description,
                color = Xpods.colors.textTertiary
            )
        }
        // StyledList keeps the rows it was first built with, so other actions need a new list.
        key(conversationAwareness) {
            StyledList(modifier = Modifier.selectableGroup()) {
                for (action in StemPolicy.choices(type, conversationAwareness)) {
                    StyledListItem(
                        name = stringResource(action.label()),
                        description = if (action == StemAction.DIGITAL_ASSISTANT && assistantBlocked) {
                            stringResource(R.string.stem_assistant_note)
                        } else {
                            null
                        },
                        orientation = ListItemOrientation.Vertical,
                        selected = action == selected,
                        onClick = { onSelect(action) }
                    )
                }
            }
        }
    }
}

/** One listening mode of the cycle. The whole row is the switch, read once with its state. */
@Composable
private fun StyledListScope.CycleModeRow(
    @StringRes name: Int,
    @StringRes description: Int,
    icon: ImageVector,
    checked: Boolean,
    onToggle: () -> Unit
) {
    StyledListItem(
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() }),
        name = stringResource(name),
        description = stringResource(description),
        orientation = ListItemOrientation.Vertical,
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Xpods.colors.accentText,
                modifier = Modifier.size(XpodsDimens.iconSize)
            )
        },
        trailingContent = { StyledSwitchTrack(checked = checked) }
    )
}

@StringRes
private fun StemPressType.label(): Int = when (this) {
    StemPressType.SINGLE_PRESS -> R.string.stem_press_once
    StemPressType.DOUBLE_PRESS -> R.string.stem_press_twice
    StemPressType.TRIPLE_PRESS -> R.string.stem_press_three
    StemPressType.LONG_PRESS -> R.string.stem_press_hold
}

@StringRes
private fun StemAction.label(): Int = when (this) {
    StemAction.PLAY_PAUSE -> R.string.stem_action_play_pause
    StemAction.PREVIOUS_TRACK -> R.string.stem_action_previous
    StemAction.NEXT_TRACK -> R.string.stem_action_next
    StemAction.DIGITAL_ASSISTANT -> R.string.stem_action_assistant
    StemAction.CYCLE_NOISE_CONTROL_MODES -> R.string.stem_action_cycle
    StemAction.NONE -> R.string.stem_action_none
    StemAction.TOGGLE_CONVERSATION_AWARENESS -> R.string.stem_action_conversation
    StemAction.SAY_BATTERY -> R.string.stem_action_battery
}
