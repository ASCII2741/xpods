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

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.StemAction

@Composable
fun PressAndHoldSettings(
    leftAction: StemAction,
    rightAction: StemAction,
    navigateToLeftLongPress: () -> Unit,
    navigateToRightLongPress: () -> Unit
) {
    val leftActionText = when (leftAction) {
        StemAction.CYCLE_NOISE_CONTROL_MODES -> stringResource(R.string.listening_mode)
        StemAction.DIGITAL_ASSISTANT -> stringResource(R.string.digital_assistant)
        else -> null
    }

    val rightActionText = when (rightAction) {
        StemAction.CYCLE_NOISE_CONTROL_MODES -> stringResource(R.string.listening_mode)
        StemAction.DIGITAL_ASSISTANT -> stringResource(R.string.digital_assistant)
        else -> null
    }

    StyledList(
        title = stringResource(R.string.press_and_hold_airpods)
    ) {
        StyledListItem(
            name = stringResource(R.string.left),
            description = leftActionText,
            onClick = navigateToLeftLongPress
        )
        StyledListItem(
            name = stringResource(R.string.right),
            description = rightActionText,
            onClick = navigateToRightLongPress,
        )
    }
}
