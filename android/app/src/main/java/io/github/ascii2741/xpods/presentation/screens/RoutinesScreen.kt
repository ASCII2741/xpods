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

package io.github.ascii2741.xpods.presentation.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.components.StyledBottomSheet
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListRow
import io.github.ascii2741.xpods.presentation.components.StyledListScope
import io.github.ascii2741.xpods.presentation.components.StyledSwitchTrack
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.routines.Routine
import io.github.ascii2741.xpods.routines.RoutineEngine
import io.github.ascii2741.xpods.routines.RoutineStore
import io.github.ascii2741.xpods.routines.RoutineTrigger

/**
 * One row for each routine. [availableModes] holds the listening modes these AirPods have, in display
 * order: 1 off, 2 noise cancellation, 3 transparency, 4 adaptive. [conversationAwareness] is whether
 * they have that feature.
 */
@Composable
fun RoutinesScreen(
    availableModes: List<Int>,
    conversationAwareness: Boolean
) {
    if (availableModes.isEmpty() && !conversationAwareness) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.routines_unsupported),
                style = Xpods.type.body,
                color = Xpods.colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val context = LocalContext.current
    val store = remember(context) { RoutineStore(context) }
    var routines by remember(store) { mutableStateOf(store.load()) }
    // The routine whose choices the sheet shows.
    var editing by rememberSaveable { mutableStateOf<RoutineTrigger?>(null) }

    fun defaultFor(trigger: RoutineTrigger): Routine? =
        RoutineEngine.defaultFor(trigger, availableModes, conversationAwareness)

    fun save(trigger: RoutineTrigger, routine: Routine) {
        store.save(trigger, routine)
        routines = routines + (trigger to routine)
    }

    fun setEnabled(trigger: RoutineTrigger, enabled: Boolean) {
        // A routine without an action does nothing, so it starts again from the default.
        val routine = routines[trigger]?.takeIf { it.hasAction } ?: defaultFor(trigger) ?: return
        save(trigger, routine.copy(enabled = enabled))
    }

    // A routine that was never saved shows as off, with the choices that switching it on gives it.
    val rows = listOf(RoutineTrigger.CALL, RoutineTrigger.ONE_OUT, RoutineTrigger.IN_EAR).mapNotNull { trigger ->
        (routines[trigger] ?: defaultFor(trigger)?.copy(enabled = false))?.let { trigger to it }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = XpodsDimens.gutter, vertical = 8.dp)
    ) {
        // StyledList keeps the rows it was first built with, so other routines need a new list.
        key(rows.map { it.first }) {
            StyledList(description = stringResource(R.string.routines_note)) {
                for ((trigger, routine) in rows) {
                    RoutineRow(
                        name = stringResource(trigger.label()),
                        summary = routineSummary(routine, availableModes, conversationAwareness),
                        enabled = routine.enabled,
                        onEnabledChange = { setEnabled(trigger, it) },
                        onClick = { editing = trigger }
                    )
                }
            }
        }
    }

    rows.find { it.first == editing }?.let { (trigger, routine) ->
        // Without an action the routine goes off; choosing one again in the same sheet brings it back.
        val wasEnabled = rememberSaveable(trigger) { routine.enabled }
        StyledBottomSheet(visible = true, onDismiss = { editing = null }) {
            RoutineChoices(
                trigger = trigger,
                routine = routine,
                availableModes = availableModes,
                conversationAwareness = conversationAwareness,
                onChange = { save(trigger, it.copy(enabled = wasEnabled && it.hasAction)) }
            )
        }
    }
}

/** One routine: the row opens its choices, the switch turns it on or off. */
@Composable
private fun StyledListScope.RoutineRow(
    name: String,
    summary: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    item { index, count ->
        StyledListRow(
            modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
            name = name,
            description = summary,
            descriptionAsValue = false,
            index = index,
            count = count,
            trailing = {
                // TalkBack reads the switch apart from the row, so it needs the name too.
                StyledSwitchTrack(
                    checked = enabled,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { contentDescription = name }
                        .toggleable(value = enabled, role = Role.Switch, onValueChange = onEnabledChange)
                )
            }
        )
    }
}

/** What a routine does, or why it does nothing. */
@Composable
private fun routineSummary(
    routine: Routine,
    availableModes: List<Int>,
    conversationAwareness: Boolean
): String {
    if (!routine.enabled) return stringResource(R.string.off)
    val actions = listOfNotNull(
        // "Off" alone would read like a routine that is off.
        routine.mode?.let { if (it == 1) R.string.routine_mode_off else modeLabel(it) },
        routine.conversationAwareness?.takeIf { conversationAwareness }
            ?.let { if (it) R.string.routine_ca_on else R.string.routine_ca_off }
    ).map { stringResource(it) }
    if (actions.isEmpty() || (routine.mode != null && routine.mode !in availableModes)) {
        return stringResource(R.string.routine_not_available)
    }
    val action = actions.reduce { first, second -> stringResource(R.string.routine_both, first, second) }
    return if (routine.revert) stringResource(R.string.routine_then_back, action) else action
}

/** The sheet's content. Every choice is passed to [onChange] at once. */
@Composable
private fun RoutineChoices(
    trigger: RoutineTrigger,
    routine: Routine,
    availableModes: List<Int>,
    conversationAwareness: Boolean,
    onChange: (Routine) -> Unit
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
    ) {
        Text(
            text = stringResource(trigger.label()),
            style = Xpods.type.cardTitle,
            color = Xpods.colors.text,
            modifier = Modifier.semantics { heading() }
        )
        if (availableModes.isNotEmpty()) {
            // StyledList keeps the rows it was first built with, so other modes need a new list.
            key(availableModes) {
                StyledList(
                    modifier = Modifier.selectableGroup(),
                    title = stringResource(R.string.listening_mode)
                ) {
                    for (mode in listOf<Int?>(null) + availableModes) {
                        StyledListItem(
                            name = stringResource(mode?.let { modeLabel(it) } ?: R.string.routine_no_change),
                            selected = routine.mode == mode,
                            onClick = { onChange(routine.copy(mode = mode)) }
                        )
                    }
                }
            }
        }
        if (conversationAwareness) {
            StyledList(
                modifier = Modifier.selectableGroup(),
                title = stringResource(R.string.conversation_awareness)
            ) {
                for ((value, label) in listOf(null to R.string.routine_no_change, true to R.string.on, false to R.string.off)) {
                    StyledListItem(
                        name = stringResource(label),
                        selected = routine.conversationAwareness == value,
                        onClick = { onChange(routine.copy(conversationAwareness = value)) }
                    )
                }
            }
        }
        if (trigger != RoutineTrigger.IN_EAR) {
            StyledToggle(
                label = stringResource(R.string.routine_change_back),
                checked = routine.revert,
                onCheckedChange = { onChange(routine.copy(revert = it)) }
            )
        }
    }
}

private val Routine.hasAction: Boolean get() = mode != null || conversationAwareness != null

@StringRes
private fun RoutineTrigger.label(): Int = when (this) {
    RoutineTrigger.CALL -> R.string.routine_when_call
    RoutineTrigger.ONE_OUT -> R.string.routine_when_one_out
    RoutineTrigger.IN_EAR -> R.string.routine_when_in_ear
}

@StringRes
private fun modeLabel(mode: Int): Int = when (mode) {
    1 -> R.string.off
    2 -> R.string.noise_cancellation
    3 -> R.string.transparency
    else -> R.string.adaptive
}
