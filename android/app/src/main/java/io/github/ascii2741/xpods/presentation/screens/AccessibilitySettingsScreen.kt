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

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.bluetooth.ATTHandles
import io.github.ascii2741.xpods.data.Capability
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledSlider
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Duration.Companion.milliseconds

@SuppressLint("DefaultLocale")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalEncodingApi::class, FlowPreview::class)
@Composable
fun AccessibilitySettingsScreen(viewModel: AirPodsViewModel, navigateToTransparencyCustomization: () -> Unit) {
    val state by viewModel.uiState.collectAsState()

    val hearingAidEnabled =
        state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.HEARING_AID]?.getOrNull(
            1
        )
            ?.toInt() == 1 && state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.HEARING_AID]?.getOrNull(
            0
        )?.toInt() == 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = XpodsDimens.gutter, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
    ) {
        val pressSpeedOptions = mapOf(
            0.toByte() to stringResource(R.string.default_option),
            1.toByte() to stringResource(R.string.slower),
            2.toByte() to stringResource(R.string.slowest)
        )

        val selectedPressSpeedValue =
            state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.DOUBLE_CLICK_INTERVAL]?.getOrNull(
                0
            )
        var selectedPressSpeed by remember {
            mutableStateOf(
                pressSpeedOptions[selectedPressSpeedValue] ?: pressSpeedOptions[0]
            )
        }

        val pressAndHoldDurationOptions = mapOf(
            0.toByte() to stringResource(R.string.default_option),
            1.toByte() to stringResource(R.string.slower),
            2.toByte() to stringResource(R.string.slowest)
        )

        val selectedPressAndHoldDurationValue =
            state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.CLICK_HOLD_INTERVAL]?.getOrNull(
                0
            )
        var selectedPressAndHoldDuration by remember {
            mutableStateOf(
                pressAndHoldDurationOptions[selectedPressAndHoldDurationValue]
                    ?: pressAndHoldDurationOptions[0]
            )
        }

        val volumeSwipeSpeedOptions = mapOf(
            1.toByte() to stringResource(R.string.default_option),
            2.toByte() to stringResource(R.string.longer),
            3.toByte() to stringResource(R.string.longest)
        )
        val selectedVolumeSwipeSpeedValue =
            state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_INTERVAL]?.getOrNull(
                0
            )
        var selectedVolumeSwipeSpeed by remember {
            mutableStateOf(
                volumeSwipeSpeedOptions[selectedVolumeSwipeSpeedValue]
                    ?: volumeSwipeSpeedOptions[1]
            )
        }

        StyledList(
            title = stringResource(R.string.press_speed),
            description = stringResource(R.string.press_speed_description)
        ) {
            pressSpeedOptions.forEach { (value, label) ->
                StyledListItem(
                    name = label,
                    selected = selectedPressSpeed == label,
                    onClick = {
                        selectedPressSpeed = label

                        viewModel.setControlCommandByte(
                            identifier = AACPManager.Companion.ControlCommandIdentifiers.DOUBLE_CLICK_INTERVAL,
                            value = value
                        )
                    }
                )
            }
        }

        StyledList(
            title = stringResource(R.string.press_and_hold_duration),
            description = stringResource(R.string.press_and_hold_duration_description)
        ) {
            pressAndHoldDurationOptions.forEach { (value, label) ->
                StyledListItem(
                    name = label,
                    selected = selectedPressAndHoldDuration == label,
                    onClick = {
                        selectedPressAndHoldDuration = label

                        viewModel.setControlCommandByte(
                            identifier = AACPManager.Companion.ControlCommandIdentifiers.CLICK_HOLD_INTERVAL,
                            value = value
                        )
                    }
                )
            }
        }

        StyledToggle(
            title = stringResource(R.string.listening_mode),
            label = stringResource(R.string.noise_cancellation_single_airpod),
            description = stringResource(R.string.noise_cancellation_single_airpod_description),
            checked = state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.ONE_BUD_ANC_MODE]?.getOrNull(
                0
            ) == 0x01.toByte(),
            onCheckedChange = {
                viewModel.setControlCommandBoolean(
                    AACPManager.Companion.ControlCommandIdentifiers.ONE_BUD_ANC_MODE, it
                )
            }
        )

        if (state.capabilities.contains(Capability.LOUD_SOUND_REDUCTION) && state.vendorIdHook) {
            StyledToggle(
                label = stringResource(R.string.loud_sound_reduction),
                description = stringResource(R.string.loud_sound_reduction_description),
                checked = state.loudSoundReductionEnabled,
                onCheckedChange = {
                    viewModel.setATTCharacteristicValue(
                        ATTHandles.LOUD_SOUND_REDUCTION,
                        if (it) byteArrayOf(0x01) else byteArrayOf(0x00)
                    )
                }
            )
        }

        if (!hearingAidEnabled && state.vendorIdHook) {
            StyledListItem(
                name = stringResource(R.string.customize_transparency_mode),
                onClick = navigateToTransparencyCustomization
            )
        }

        val toneVolumeValue = remember { mutableFloatStateOf(state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.CHIME_VOLUME]?.getOrNull(0)?.toFloat() ?: 75f) }

        LaunchedEffect(toneVolumeValue) {
            snapshotFlow {
                toneVolumeValue.floatValue
            }
                .debounce(100.milliseconds)
                .collect {
                    viewModel.setControlCommandValue(
                        AACPManager.Companion.ControlCommandIdentifiers.CHIME_VOLUME,
                        byteArrayOf(it.toInt().toByte(), 0x50)
                    )
                }
        }

        StyledSlider(
            label = stringResource(R.string.tone_volume),
            description = stringResource(R.string.tone_volume_description),
            value = toneVolumeValue.floatValue,
            onValueChange = {
                toneVolumeValue.floatValue = it
            },
            valueRange = 0f..100f,
            snapPoints = listOf(75f),
            startIcon = XpodsIcons.VolumeLow,
            endIcon = XpodsIcons.VolumeHigh,
            independent = true
        )

        if (state.capabilities.contains(Capability.SWIPE_FOR_VOLUME)) {
            val volumeSwipeEnabled =
                state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_MODE]?.getOrNull(
                    0
                )?.toInt() == 0x01
            StyledToggle(
                label = stringResource(R.string.volume_control),
                description = stringResource(R.string.volume_control_description),
                checked = volumeSwipeEnabled,
                onCheckedChange = {
                    viewModel.setControlCommandBoolean(
                        AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_MODE, it
                    )
                }
            )

            StyledList(
                title = stringResource(R.string.volume_swipe_speed),
                description = stringResource(R.string.volume_swipe_speed_description)
            ) {
                volumeSwipeSpeedOptions.forEach { (value, label) ->
                    StyledListItem(
                        name = label,
                        selected = selectedVolumeSwipeSpeed == label,
                        onClick = {
                            selectedVolumeSwipeSpeed = label

                            viewModel.setControlCommandByte(
                                identifier = AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_INTERVAL,
                                value = value
                            )
                        }
                    )
                }
            }
        }
    }
}
