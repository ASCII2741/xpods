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

@file:OptIn(ExperimentalStdlibApi::class, ExperimentalEncodingApi::class)

package io.github.ascii2741.xpods.presentation.screens

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.data.StemAction
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import kotlin.experimental.and
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LongPress(viewModel: AirPodsViewModel, name: String) {
    val state by viewModel.uiState.collectAsState()

    val modesByte = viewModel.listeningModeConfigs(state)

    Log.d("PressAndHoldSettingsScreen", "Current modes state: ${modesByte.toString(2)}")
    Log.d("PressAndHoldSettingsScreen", "Off mode: ${(modesByte and 0x01) != 0}")
    Log.d("PressAndHoldSettingsScreen", "Transparency mode: ${(modesByte and 0x04) != 0}")
    Log.d("PressAndHoldSettingsScreen", "Noise Cancellation mode: ${(modesByte and 0x02) != 0}")
    Log.d("PressAndHoldSettingsScreen", "Adaptive mode: ${(modesByte and 0x08) != 0}")

    val longPressAction = if (name.lowercase() == "left") state.leftAction else state.rightAction

    val scrollState = rememberScrollState()

    Column (
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = 8.dp)
            .padding(horizontal = 16.dp)
    ) {
        StyledList {
            StyledListItem(
                name = stringResource(R.string.listening_mode),
                selected = longPressAction == StemAction.CYCLE_NOISE_CONTROL_MODES,
                onClick = {
                    viewModel.setLongPressAction(
                        name,
                        StemAction.CYCLE_NOISE_CONTROL_MODES
                    )
                }
            )

            StyledListItem(
                name = stringResource(R.string.digital_assistant),
                selected = longPressAction == StemAction.DIGITAL_ASSISTANT,
                onClick = {
                    viewModel.setLongPressAction(
                        name,
                        StemAction.DIGITAL_ASSISTANT
                    )
                }
            )
        }

        if (longPressAction == StemAction.CYCLE_NOISE_CONTROL_MODES) {
            Spacer(modifier = Modifier.height(32.dp))

            val currentByte = viewModel.listeningModeConfigs(state)

            StyledList(
                title = stringResource(R.string.listening_mode),
                description = stringResource(R.string.press_and_hold_listening_mode_description)
            ) {
                if (state.offListeningMode) {
                    StyledListItem(
                        name = stringResource(R.string.off),
                        description = stringResource(R.string.listening_mode_off_description),
                        selected = (currentByte and 0x01) != 0,
                        onClick = {
                            viewModel.toggleListeningMode(0x01)
                        },
                        orientation = ListItemOrientation.Vertical,
                        leadingContent = { ModeIcon(XpodsIcons.ModeOff) }
                    )
                }

                StyledListItem(
                    name = stringResource(R.string.transparency),
                    description = stringResource(R.string.listening_mode_transparency_description),
                    selected = (currentByte and 0x04) != 0,
                    onClick = {
                        viewModel.toggleListeningMode(0x04)
                    },
                    orientation = ListItemOrientation.Vertical,
                    leadingContent = { ModeIcon(XpodsIcons.ModeTransparency) }
                )

                StyledListItem(
                    name = stringResource(R.string.adaptive),
                    description = stringResource(R.string.listening_mode_adaptive_description),
                    selected = (currentByte and 0x08) != 0,
                    onClick = {
                        viewModel.toggleListeningMode(0x08)
                    },
                    orientation = ListItemOrientation.Vertical,
                    leadingContent = { ModeIcon(XpodsIcons.ModeAdaptive) }
                )

                StyledListItem(
                    name = stringResource(R.string.noise_cancellation),
                    description = stringResource(R.string.listening_mode_noise_cancellation_description),
                    selected = (currentByte and 0x02) != 0,
                    onClick = {
                        viewModel.toggleListeningMode(0x02)
                    },
                    orientation = ListItemOrientation.Vertical,
                    leadingContent = { ModeIcon(XpodsIcons.ModeNoiseCancellation) }
                )
            }
        }
    }
}

/** Leading icon of a listening-mode row; the row title names the mode, so it is not announced. */
@Composable
private fun ModeIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Xpods.colors.accentText,
        modifier = Modifier.size(XpodsDimens.iconSize)
    )
}
