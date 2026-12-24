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
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import io.github.ascii2741.xpods.R
import kotlin.io.encoding.ExperimentalEncodingApi

@Composable
fun AudioSettings(
    adaptiveVolumeCapability: Boolean,
    conversationAwarenessCapability: Boolean,
    loudSoundReductionCapability: Boolean,
    adaptiveAudioCapability: Boolean,
    customEqCapability: Boolean,

    adaptiveVolumeChecked: Boolean,
    onAdaptiveVolumeCheckedChange: (Boolean) -> Unit,

    conversationAwarenessChecked: Boolean,
    onConversationAwarenessCheckedChange: (Boolean) -> Unit,

    loudSoundReductionChecked: Boolean,
    onLoudSoundReductionCheckedChange: (Boolean) -> Unit,

    navigateToAdaptiveStrength: () -> Unit,
    navigateToEqualizer: () -> Unit,

    vendorIdHook: Boolean
) {
    val showLoudSoundReduction = loudSoundReductionCapability && vendorIdHook
    if (adaptiveVolumeCapability || conversationAwarenessCapability || showLoudSoundReduction ||
        adaptiveAudioCapability || customEqCapability
    ) {
        // StyledList keeps the rows it was first built with, so other rows need a new list.
        key(
            adaptiveVolumeCapability, conversationAwarenessCapability, showLoudSoundReduction,
            adaptiveAudioCapability, customEqCapability
        ) {
            StyledList(title = stringResource(R.string.audio)) {
                if (adaptiveVolumeCapability) {
                    StyledToggle(
                        label = stringResource(R.string.personalized_volume),
                        description = stringResource(R.string.personalized_volume_description),
                        checked = adaptiveVolumeChecked,
                        onCheckedChange = onAdaptiveVolumeCheckedChange,
                    )
                }

                if (conversationAwarenessCapability) {
                    StyledToggle(
                        label = stringResource(R.string.conversation_awareness),
                        description = stringResource(R.string.conversation_awareness_description),
                        checked = conversationAwarenessChecked,
                        onCheckedChange = onConversationAwarenessCheckedChange,
                    )
                }

                if (showLoudSoundReduction) {
                    StyledToggle(
                        label = stringResource(R.string.loud_sound_reduction),
                        description = stringResource(R.string.loud_sound_reduction_description),
                        checked = loudSoundReductionChecked,
                        onCheckedChange = onLoudSoundReductionCheckedChange,
                    )
                }

                if (adaptiveAudioCapability) {
                    StyledListItem(
                        name = stringResource(R.string.adaptive_audio),
                        onClick = navigateToAdaptiveStrength,
                    )
                }

                if (customEqCapability) {
                    StyledListItem(
                        name = stringResource(R.string.equalizer),
                        onClick = navigateToEqualizer,
                    )
                }
            }
        }
    }
}
