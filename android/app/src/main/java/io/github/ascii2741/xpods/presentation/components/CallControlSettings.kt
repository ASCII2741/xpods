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

@file:OptIn(ExperimentalEncodingApi::class)

package io.github.ascii2741.xpods.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.ascii2741.xpods.R
import kotlin.io.encoding.ExperimentalEncodingApi

@Composable
fun CallControlSettings(
    flipped: Boolean,
    navigateToCallControlScreen: (action: String) -> Unit,
) {
    val pressOnceText = stringResource(R.string.press_once)
    val pressTwiceText = stringResource(R.string.press_twice)

    // Follows [flipped] as the AirPods report it, so the rows update when the setting arrives.
    val singlePressAction = if (flipped) pressTwiceText else pressOnceText
    val doublePressAction = if (flipped) pressOnceText else pressTwiceText

    val muteUnmuteText = stringResource(R.string.mute_unmute)
    val hangUpText = stringResource(R.string.hang_up)

    StyledList(title = stringResource(R.string.call_controls)) {
        StyledListItem(
            name = stringResource(R.string.answer_call),
            description = pressOnceText,
            enabled = false
        )

        StyledListItem(
            name = muteUnmuteText,
            description = singlePressAction,
            onClick = { navigateToCallControlScreen(muteUnmuteText) } ,
        )

        StyledListItem(
            name = hangUpText,
            description = doublePressAction,
            onClick = { navigateToCallControlScreen(hangUpText) }
        )
    }
}
