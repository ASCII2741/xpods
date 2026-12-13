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

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.ATTHandles
import io.github.ascii2741.xpods.data.HearingAidSettings
import io.github.ascii2741.xpods.data.parseHearingAidSettingsResponse
import io.github.ascii2741.xpods.data.sendHearingAidSettings
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsUiState
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.presentation.viewmodel.demoState

private const val TAG = "UpdateHearingTestScreen"

@Composable
fun UpdateHearingTestRoute(viewModel: AirPodsViewModel) {
    val state by viewModel.uiState.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        UpdateHearingTestScreen(
            state = state,
            topPadding = 0.dp,
            bottomPadding = 0.dp,
            setATTCharacteristicValue = viewModel::setATTCharacteristicValue
        )
    }
}

@Composable
fun UpdateHearingTestScreen(
    state: AirPodsUiState,
    topPadding: Dp = 16.dp,
    bottomPadding: Dp = 16.dp,
    setATTCharacteristicValue: (ATTHandles, ByteArray) -> Unit
) {
    val verticalScrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .verticalScroll(verticalScrollState)
            .padding(horizontal = XpodsDimens.gutter),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(topPadding))

        Text(
            text = stringResource(R.string.hearing_test_value_instruction),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
        )
        val tone = rememberSaveable { mutableFloatStateOf(0.5f) }
        val ambientNoiseReduction = rememberSaveable { mutableFloatStateOf(0.0f) }
        val ownVoiceAmplification = rememberSaveable { mutableFloatStateOf(0.5f) }
        val leftAmplification = rememberSaveable { mutableFloatStateOf(0.5f) }
        val rightAmplification = rememberSaveable { mutableFloatStateOf(0.5f) }
        val conversationBoostEnabled = rememberSaveable { mutableStateOf(false) }
        val leftEQ = rememberSaveable(
            saver = Saver(
                save = { it.value.toList() },
                restore = { mutableStateOf(it.toFloatArray()) }
            )
        ) {
            mutableStateOf(FloatArray(8))
        }
        val rightEQ = rememberSaveable(
            saver = Saver(
                save = { it.value.toList() },
                restore = { mutableStateOf(it.toFloatArray()) }
            )
        ) {
            mutableStateOf(FloatArray(8))
        }

        val debounceJob = remember { mutableStateOf<Job?>(null) }
        val initialized = rememberSaveable { mutableStateOf(false) }

        val hearingAidSettings = remember {
            mutableStateOf(
                HearingAidSettings(
                    leftEQ = leftEQ.value,
                    rightEQ = rightEQ.value,
                    leftAmplification = leftAmplification.floatValue,
                    rightAmplification = rightAmplification.floatValue,
                    leftTone = tone.floatValue,
                    rightTone = tone.floatValue,
                    leftConversationBoost = conversationBoostEnabled.value,
                    rightConversationBoost = conversationBoostEnabled.value,
                    leftAmbientNoiseReduction = ambientNoiseReduction.floatValue,
                    rightAmbientNoiseReduction = ambientNoiseReduction.floatValue,
                    netAmplification = leftAmplification.floatValue + rightAmplification.floatValue / 2,
                    balance = 0.5f + (rightAmplification.floatValue - leftAmplification.floatValue) / 2,
                    ownVoiceAmplification = ownVoiceAmplification.floatValue
                )
            )
        }

        LaunchedEffect(state.hearingAidData) {
            val parsed = parseHearingAidSettingsResponse(state.hearingAidData)
            if (parsed != null) {
                leftEQ.value = parsed.leftEQ.copyOf()
                rightEQ.value = parsed.rightEQ.copyOf()
                conversationBoostEnabled.value = parsed.leftConversationBoost
                tone.floatValue = parsed.leftTone
                ambientNoiseReduction.floatValue = parsed.leftAmbientNoiseReduction
                ownVoiceAmplification.floatValue = parsed.ownVoiceAmplification
                leftAmplification.floatValue = parsed.leftAmplification
                rightAmplification.floatValue = parsed.rightAmplification
                initialized.value = true
                Log.d(TAG, "Updated hearing aid settings from notification")
            } else {
                Log.w(TAG, "Failed to parse hearing aid settings from notification")
            }
        }

        LaunchedEffect(
            leftEQ.value,
            rightEQ.value,
            conversationBoostEnabled.value,
            leftAmplification.floatValue,
            rightAmplification.floatValue,
            tone.floatValue,
            ambientNoiseReduction.floatValue,
            ownVoiceAmplification.floatValue
        ) {
            if (!initialized.value) return@LaunchedEffect
            hearingAidSettings.value = HearingAidSettings(
                leftEQ = leftEQ.value,
                rightEQ = rightEQ.value,
                leftAmplification = leftAmplification.floatValue,
                rightAmplification = rightAmplification.floatValue,
                leftTone = tone.floatValue,
                rightTone = tone.floatValue,
                leftConversationBoost = conversationBoostEnabled.value,
                rightConversationBoost = conversationBoostEnabled.value,
                leftAmbientNoiseReduction = ambientNoiseReduction.floatValue,
                rightAmbientNoiseReduction = ambientNoiseReduction.floatValue,
                netAmplification = leftAmplification.floatValue + rightAmplification.floatValue / 2,
                balance = 0.5f + (rightAmplification.floatValue - leftAmplification.floatValue) / 2,
                ownVoiceAmplification = ownVoiceAmplification.floatValue
            )
            Log.d(TAG, "Updated settings: ${hearingAidSettings.value}")
            sendHearingAidSettings(state.hearingAidData, hearingAidSettings.value, debounceJob, setATTCharacteristicValue)
        }

        // SI unit symbols, the same in every language, so not string resources.
        val frequencies =
            listOf("250Hz", "500Hz", "1kHz", "2kHz", "3kHz", "4kHz", "6kHz", "8kHz")
        val leftLabel = stringResource(R.string.left)
        val rightLabel = stringResource(R.string.right)

        val colors = Xpods.colors
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.text,
            unfocusedTextColor = colors.text,
            focusedContainerColor = colors.backgroundDeep,
            unfocusedContainerColor = colors.backgroundDeep,
            cursorColor = colors.accentStart,
            focusedBorderColor = colors.accentStart,
            unfocusedBorderColor = colors.outline
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)
        ) {
            Spacer(modifier = Modifier.width(60.dp))
            Text(
                text = leftLabel,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMediumEmphasized
            )
            Text(
                text = rightLabel,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMediumEmphasized
            )
        }

        frequencies.forEachIndexed { index, freq ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)
            ) {
                Text(
                    text = freq,
                    modifier = Modifier
                        .width(60.dp)
                        .align(Alignment.CenterVertically),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.labelSmall
                )
                OutlinedTextField(
                    value = leftEQ.value[index].toString(),
                    onValueChange = { newValue ->
                        val parsed = newValue.toFloatOrNull()
                        if (parsed != null) {
                            val newArray = leftEQ.value.copyOf()
                            newArray[index] = parsed
                            leftEQ.value = newArray
                            Log.d(TAG, "Left EQ updated at index $index to $parsed")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = Xpods.type.body,
                    shape = XpodsShapes.input,
                    colors = fieldColors,
                    // The fields have no visible label; TalkBack names the ear and the band.
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "$leftLabel $freq" }
                )
                OutlinedTextField(
                    value = rightEQ.value[index].toString(),
                    onValueChange = { newValue ->
                        val parsed = newValue.toFloatOrNull()
                        if (parsed != null) {
                            val newArray = rightEQ.value.copyOf()
                            newArray[index] = parsed
                            rightEQ.value = newArray
                            Log.d(TAG, "Right EQ updated at index $index to $parsed")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = Xpods.type.body,
                    shape = XpodsShapes.input,
                    colors = fieldColors,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "$rightLabel $freq" }
                )
            }
        }
        Spacer(modifier = Modifier.height(bottomPadding))
    }
}

@Preview(name = "Dark")
@Composable
fun UpdateHearingTestScreenPreviewDark() = UpdateHearingTestScreenPreview(darkTheme = true)

@Preview(name = "Light")
@Composable
fun UpdateHearingTestScreenPreviewLight() = UpdateHearingTestScreenPreview(darkTheme = false)

@Composable
private fun UpdateHearingTestScreenPreview(darkTheme: Boolean) {
    XpodsTheme(darkTheme = darkTheme) {
        Box (
            modifier = Modifier
                .wrapContentHeight()
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            UpdateHearingTestScreen(
                state = demoState,
                setATTCharacteristicValue = { _, _ -> }
            )
        }
    }
}

