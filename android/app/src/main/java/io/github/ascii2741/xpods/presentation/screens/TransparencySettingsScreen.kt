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
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.TransparencySettings
import io.github.ascii2741.xpods.data.parseTransparencySettingsResponse
import io.github.ascii2741.xpods.data.sendTransparencySettings
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledSlider
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import kotlin.io.encoding.ExperimentalEncodingApi

private const val TAG = "TransparencySettings"

@SuppressLint("DefaultLocale")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalEncodingApi::class)
@Composable
fun TransparencySettingsScreen(viewModel: AirPodsViewModel) {
    val verticalScrollState = rememberScrollState()

    val state by viewModel.uiState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(verticalScrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val enabled = rememberSaveable { mutableStateOf(false) }
        val amplificationSliderValue = rememberSaveable { mutableFloatStateOf(0.5f) }
        val balanceSliderValue = rememberSaveable { mutableFloatStateOf(0.5f) }
        val toneSliderValue = rememberSaveable { mutableFloatStateOf(0.5f) }
        val ambientNoiseReductionSliderValue = rememberSaveable { mutableFloatStateOf(0.0f) }
        val conversationBoostEnabled = rememberSaveable { mutableStateOf(false) }
        val eq = rememberSaveable(
            saver = Saver(
                save = { it.value.toList() },
                restore = { mutableStateOf(it.toFloatArray()) }
            )
        ) { mutableStateOf(FloatArray(8)) }
        val phoneMediaEQ = rememberSaveable(
            saver = Saver(
                save = { it.value.toList() },
                restore = { mutableStateOf(it.toFloatArray()) }
            )
        ) { mutableStateOf(FloatArray(8) { 0.5f }) }

        val initialized = rememberSaveable { mutableStateOf(false) }

        val transparencySettings = remember {
            mutableStateOf(
                TransparencySettings(
                    enabled = enabled.value,
                    leftEQ = eq.value,
                    rightEQ = eq.value,
                    leftAmplification = amplificationSliderValue.floatValue + (0.5f - balanceSliderValue.floatValue) * amplificationSliderValue.floatValue * 2,
                    rightAmplification = amplificationSliderValue.floatValue + (balanceSliderValue.floatValue - 0.5f) * amplificationSliderValue.floatValue * 2,
                    leftTone = toneSliderValue.floatValue,
                    rightTone = toneSliderValue.floatValue,
                    leftConversationBoost = conversationBoostEnabled.value,
                    rightConversationBoost = conversationBoostEnabled.value,
                    leftAmbientNoiseReduction = ambientNoiseReductionSliderValue.floatValue,
                    rightAmbientNoiseReduction = ambientNoiseReductionSliderValue.floatValue,
                    netAmplification = amplificationSliderValue.floatValue,
                    balance = balanceSliderValue.floatValue
                )
            )
        }

        LaunchedEffect(
            enabled.value,
            amplificationSliderValue.floatValue,
            balanceSliderValue.floatValue,
            toneSliderValue.floatValue,
            conversationBoostEnabled.value,
            ambientNoiseReductionSliderValue.floatValue,
            eq.value
        ) {
            if (!initialized.value) return@LaunchedEffect
            transparencySettings.value = TransparencySettings(
                enabled = enabled.value,
                leftEQ = eq.value,
                rightEQ = eq.value,
                leftAmplification = amplificationSliderValue.floatValue + if (balanceSliderValue.floatValue < 0) -balanceSliderValue.floatValue else 0f,
                rightAmplification = amplificationSliderValue.floatValue + if (balanceSliderValue.floatValue > 0) balanceSliderValue.floatValue else 0f,
                leftTone = toneSliderValue.floatValue,
                rightTone = toneSliderValue.floatValue,
                leftConversationBoost = conversationBoostEnabled.value,
                rightConversationBoost = conversationBoostEnabled.value,
                leftAmbientNoiseReduction = ambientNoiseReductionSliderValue.floatValue,
                rightAmbientNoiseReduction = ambientNoiseReductionSliderValue.floatValue,
                netAmplification = amplificationSliderValue.floatValue,
                balance = balanceSliderValue.floatValue
            )
            Log.d("TransparencySettings", "Updated settings: ${transparencySettings.value}")
            sendTransparencySettings(viewModel::setATTCharacteristicValue, transparencySettings.value)
        }

        LaunchedEffect(state.transparencyData) {
            val parsedSettings = parseTransparencySettingsResponse(data = state.transparencyData) ?: return@LaunchedEffect
            Log.d(TAG, "Initial transparency settings: $parsedSettings")
            enabled.value = parsedSettings.enabled
            amplificationSliderValue.floatValue = parsedSettings.netAmplification
            balanceSliderValue.floatValue = parsedSettings.balance
            toneSliderValue.floatValue = parsedSettings.leftTone
            ambientNoiseReductionSliderValue.floatValue =
                parsedSettings.leftAmbientNoiseReduction
            conversationBoostEnabled.value = parsedSettings.leftConversationBoost
            if (!eq.value.contentEquals(parsedSettings.leftEQ)) {
                eq.value = parsedSettings.leftEQ.copyOf()
            }
            initialized.value = true
        }

        if (state.vendorIdHook) {
            StyledToggle(
                label = stringResource(R.string.transparency_mode),
                checked = enabled.value,
                description = stringResource(R.string.customize_transparency_mode_description),
                onCheckedChange = { enabled.value = it }
            )
            Spacer(modifier = Modifier.height(4.dp))
            StyledSlider(
                label = stringResource(R.string.amplification),
                valueRange = -1f..1f,
                value = amplificationSliderValue.floatValue,
                onValueChange = {
                    amplificationSliderValue.floatValue = it
                },
                startIcon = XpodsIcons.VolumeLow,
                endIcon = XpodsIcons.VolumeHigh,
                independent = true
            )

            StyledSlider(
                label = stringResource(R.string.balance),
                valueRange = -1f..1f,
                value = balanceSliderValue.floatValue,
                onValueChange = {
                    balanceSliderValue.floatValue = it
                },
                snapPoints = listOf(-1f, 0f, 1f),
                startLabel = stringResource(R.string.left),
                endLabel = stringResource(R.string.right),
                independent = true,
            )

            StyledSlider(
                label = stringResource(R.string.tone),
                valueRange = -1f..1f,
                value = toneSliderValue.floatValue,
                onValueChange = {
                    toneSliderValue.floatValue = it
                },
                startLabel = stringResource(R.string.darker),
                endLabel = stringResource(R.string.brighter),
                independent = true,
            )

            StyledSlider(
                label = stringResource(R.string.ambient_noise_reduction),
                valueRange = 0f..1f,
                value = ambientNoiseReductionSliderValue.floatValue,
                onValueChange = {
                    ambientNoiseReductionSliderValue.floatValue = it
                },
                startLabel = stringResource(R.string.less),
                endLabel = stringResource(R.string.more),
                independent = true,
            )

            StyledToggle(
                label = stringResource(R.string.conversation_boost),
                checked = conversationBoostEnabled.value,
                description = stringResource(R.string.conversation_boost_description),
                onCheckedChange = { conversationBoostEnabled.value = it }
            )

            StyledList(title = stringResource(R.string.equalizer)) {
                for (i in 0 until 8) {
                    item { index, count ->
                        StyledSlider(
                            label = stringResource(R.string.band_label, i + 1),
                            description = String.format("%.2f", eq.value[i]),
                            value = eq.value[i],
                            onValueChange = { newVal ->
                                val newEQ = eq.value.copyOf()
                                newEQ[i] = newVal
                                eq.value = newEQ
                            },
                            valueRange = 0f..100f,
                            index = index,
                            count = count
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
