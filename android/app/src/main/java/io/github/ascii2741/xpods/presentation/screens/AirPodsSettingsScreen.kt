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
import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.bluetooth.ATTHandles
import io.github.ascii2741.xpods.bluetooth.AdvertisedCapabilities
import io.github.ascii2741.xpods.bluetooth.HeartRateHub
import io.github.ascii2741.xpods.bluetooth.HeartRateState
import io.github.ascii2741.xpods.data.Capability
import io.github.ascii2741.xpods.data.FirmwareVersion
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.AboutCard
import io.github.ascii2741.xpods.presentation.components.DonateCard
import io.github.ascii2741.xpods.presentation.components.AudioSettings
import io.github.ascii2741.xpods.presentation.components.BatteryView
import io.github.ascii2741.xpods.presentation.components.BudArt
import io.github.ascii2741.xpods.presentation.components.BudSide
import io.github.ascii2741.xpods.presentation.components.CallControlSettings
import io.github.ascii2741.xpods.presentation.components.ConnectionSettings
import io.github.ascii2741.xpods.presentation.components.FeatureTile
import io.github.ascii2741.xpods.presentation.components.HearingHealthSettings
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.NoiseControlSettings
import io.github.ascii2741.xpods.presentation.components.PressAndHoldSettings
import io.github.ascii2741.xpods.presentation.components.SpatialAudioInfo
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsUiState
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.presentation.viewmodel.demoState
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.utils.PublishGates
import io.github.ascii2741.xpods.utils.XpodsLinks
import kotlin.time.Duration.Companion.seconds

@Composable
internal fun AirPodsSettingsRoute(
    viewModel: AirPodsViewModel,
    navigateToRename: () -> Unit,
    navigateToHearingProtection: () -> Unit,
    navigateToHearingAid: () -> Unit,
    navigateToLeftLongPress: () -> Unit,
    navigateToRightLongPress: () -> Unit,
    navigateToAdaptiveStrength: () -> Unit,
    navigateToEqualizer: () -> Unit,
    navigateToHeadTracking: () -> Unit,
    navigateToAccessibility: () -> Unit,
    navigateToVersion: () -> Unit,
    navigateToTroubleshooting: () -> Unit,
    navigateToCallControlScreen: (action: String) -> Unit,
    navigateToMicrophoneSettings: () -> Unit,
    navigateToCameraControl: () -> Unit,
    navigateToHeartRate: () -> Unit,
    navigateToRecordings: () -> Unit,
    navigateToFind: () -> Unit,
    navigateToLiveTranslation: () -> Unit,
    navigateToHearingCheck: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    // null before init and in demo mode, which hides the live-only entries
    val live = viewModel.liveService

    // The scaffold already pads the content clear of the top bar and the system bars.
    Box (
        modifier = Modifier
            .fillMaxSize()
    ) {
        AirPodsSettingsScreen(
            state = state,

            setControlCommandInt = viewModel::setControlCommandInt,
            setControlCommandBoolean = viewModel::setControlCommandBoolean,
//        setControlCommandValue = viewModel::setControlCommandValue,
            setControlCommandByte = viewModel::setControlCommandByte,

            setATTCharacteristicValue = viewModel::setATTCharacteristicValue,

            onAutomaticEarDetectionChanged = viewModel::setAutomaticEarDetectionEnabled,
            onAutomaticConnectionChanged = viewModel::setAutomaticConnectionEnabled,
            setDynamicEndOfCharge = viewModel::setDynamicEndOfCharge,
            setOffListeningMode = viewModel::setOffListeningMode,
            disconnect = viewModel::disconnect,

            navigateToRename = navigateToRename,
            navigateToHearingProtection = navigateToHearingProtection,
            navigateToHearingAid = navigateToHearingAid,
            navigateToLeftLongPress = navigateToLeftLongPress,
            navigateToRightLongPress = navigateToRightLongPress,
            navigateToAdaptiveStrength = navigateToAdaptiveStrength,
            navigateToEqualizer = navigateToEqualizer,
            navigateToHeadTracking = navigateToHeadTracking,
            navigateToAccessibility = navigateToAccessibility,
            navigateToVersion = navigateToVersion,
            navigateToTroubleshooting = navigateToTroubleshooting,
            navigateToCallControlScreen = navigateToCallControlScreen,
            navigateToMicrophoneSettings = navigateToMicrophoneSettings,

            activateDemoMode = viewModel::activateDemoMode,
            reconnectFromSavedMac = viewModel::reconnectFromSavedMac,

            navigateToCameraControl = navigateToCameraControl,
            navigateToHeartRate = navigateToHeartRate,
            navigateToRecordings = navigateToRecordings,
            navigateToFind = navigateToFind,
            navigateToLiveTranslation = navigateToLiveTranslation,
            navigateToHearingCheck = navigateToHearingCheck,
            heartRateHub = live?.heartRateHub,
            recorderService = live
        )
    }
}

/** One entry of the feature grid. */
private class HomeTile(
    val icon: ImageVector,
    @StringRes val label: Int,
    val onClick: () -> Unit,
    val value: String? = null
)

@SuppressLint("MissingPermission", "UnspecifiedRegisterReceiverFlag")
@Composable
internal fun AirPodsSettingsScreen(
        state: AirPodsUiState,

        topPadding: Dp = 4.dp,
        bottomPadding: Dp = 16.dp,

        setControlCommandInt: (AACPManager.Companion.ControlCommandIdentifiers, Int) -> Unit,
        setControlCommandBoolean: (AACPManager.Companion.ControlCommandIdentifiers, Boolean) -> Unit,
//        setControlCommandValue: (AACPManager.Companion.ControlCommandIdentifiers, ByteArray) -> Unit,
        setControlCommandByte: (AACPManager.Companion.ControlCommandIdentifiers, Byte) -> Unit,
        setATTCharacteristicValue: (ATTHandles, ByteArray) -> Unit,

        onAutomaticEarDetectionChanged: (Boolean) -> Unit,
        onAutomaticConnectionChanged: (Boolean) -> Unit,
        setDynamicEndOfCharge: (Boolean) -> Unit,
        setOffListeningMode: (Boolean) -> Unit,
        disconnect: () -> Unit,

        navigateToRename: () -> Unit,
        navigateToHearingProtection: () -> Unit,
        navigateToHearingAid: () -> Unit,
        navigateToLeftLongPress: () -> Unit,
        navigateToRightLongPress: () -> Unit,
        navigateToAdaptiveStrength: () -> Unit,
        navigateToEqualizer: () -> Unit,
        navigateToHeadTracking: () -> Unit,
        navigateToAccessibility: () -> Unit,
        navigateToVersion: () -> Unit,
        navigateToTroubleshooting: () -> Unit,
        navigateToCallControlScreen: (action: String) -> Unit,
        navigateToMicrophoneSettings: () -> Unit,

        activateDemoMode: () -> Unit,
        reconnectFromSavedMac: () -> Unit,

        // Live-only entries; the defaults (demo mode, previews) hide them.
        navigateToCameraControl: () -> Unit = {},
        navigateToHeartRate: () -> Unit = {},
        navigateToRecordings: () -> Unit = {},
        navigateToFind: () -> Unit = {},
        navigateToLiveTranslation: () -> Unit = {},
        navigateToHearingCheck: () -> Unit = {},
        heartRateHub: HeartRateHub? = null,
        recorderService: AirPodsService? = null,
) {
    val sharedPreferences = LocalContext.current.getSharedPreferences("settings", MODE_PRIVATE)
    var deviceName by remember {
        mutableStateOf(
            TextFieldValue(
                sharedPreferences.getString("name", state.deviceName).toString()
            )
        )
    }

    val nameChangeListener = remember {
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "name") {
                deviceName =
                    TextFieldValue(sharedPreferences.getString("name", "AirPods Pro").toString())
            }
        }
    }

    DisposableEffect(Unit) {
        sharedPreferences.registerOnSharedPreferenceChangeListener(nameChangeListener)
        onDispose {
            sharedPreferences.unregisterOnSharedPreferenceChangeListener(nameChangeListener)
        }
    }

    if (state.isLocallyConnected) {
        val capabilities = state.capabilities

        // Live-only: heartRateHub is null in demo mode and previews.
        val hasHeartRate = capabilities.contains(Capability.HRM) && state.instance != null &&
            state.version3.isNotBlank() && heartRateHub != null
        // Shows a reading only while another screen holds the sensor; this does not start it.
        val heartRate = heartRateHub?.state?.collectAsState()?.value

        // One value for the Off chip and the Off Listening Mode toggle: what the AirPods report,
        // or the saved choice until they have reported it.
        val offModeAllowed = state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.ALLOW_OFF_OPTION]
            ?.firstOrNull()?.let { it == 0x01.toByte() } ?: state.offListeningMode

        // Gates as for the rows these tiles replace; recorderService is null in demo mode and previews.
        val tiles = buildList {
            if (BuildConfig.FEATURE_HEART_RATE && hasHeartRate) {
                add(
                    HomeTile(
                        XpodsIcons.Heart, R.string.pro3_heart_rate, navigateToHeartRate,
                        value = (heartRate as? HeartRateState.Reading)?.let {
                            stringResource(R.string.heart_rate_bpm, it.bpm)
                        }
                    )
                )
            }
            if (recorderService != null) {
                add(HomeTile(XpodsIcons.Find, R.string.pro3_find, navigateToFind))
            }
            if (capabilities.contains(Capability.STEM_CONFIG) && recorderService != null) {
                add(HomeTile(XpodsIcons.Camera, R.string.camera_remote, navigateToCameraControl))
            }
            // Microphone streaming needs firmware 8 or later.
            if (recorderService != null && (FirmwareVersion.major(state.version3) ?: 0) >= 8) {
                add(HomeTile(XpodsIcons.Mic, R.string.pro3_recordings, navigateToRecordings))
            }
            // The phone microphone is the default source, so no firmware gate here.
            if (recorderService != null) {
                add(HomeTile(XpodsIcons.Translate, R.string.pro3_live_translation, navigateToLiveTranslation))
            }
            if (capabilities.contains(Capability.HEAD_GESTURES)) {
                add(
                    HomeTile(
                        XpodsIcons.HeadGesture, R.string.head_gestures,
                        onClick = navigateToHeadTracking,
                        value = stringResource(if (state.headGesturesEnabled) R.string.on else R.string.off)
                    )
                )
            }
            // Its result is applied as Custom EQ, so it follows the Equalizer entry: shown
            // unless a complete capabilities list leaves out preference EQ (0x37).
            if (recorderService != null && state.advertised?.supports(AdvertisedCapabilities.PREFERENCE_EQ) != false) {
                add(HomeTile(XpodsIcons.Ear, R.string.pro3_hearing_check, navigateToHearingCheck))
            }
        }
        val donateUrl = XpodsLinks.donateUrl(LocalContext.current)

        LazyColumn(
            modifier = Modifier.padding(horizontal = XpodsDimens.gutter),
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
        ) {
            item(key = "battery") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Not the live variant: on an always-shown card its top notch read as a stray tab.
                        .xpodsCard()
                        .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = deviceName.text.ifBlank { state.modelName },
                            style = Xpods.type.cardTitle,
                            color = Xpods.colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        ConnectedChip()
                    }
                    BatteryView(batteryList = state.battery, modifier = Modifier.padding(top = 12.dp))
                }
            }

            if (capabilities.contains(Capability.LISTENING_MODE)) {
                item(key = "listening_mode") {
                    NoiseControlSettings(
                        showOffListeningMode = offModeAllowed,
                        noiseControlModeValue = state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE]?.getOrNull(
                            0
                        )?.toInt() ?: 3,
                        onNoiseControlModeChanged = {
                            setControlCommandInt(
                                AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE, it
                            )
                        },
                    )
                }
            }

            if (tiles.isNotEmpty()) {
                item(key = "features") { FeatureGrid(tiles) }
            }

            item(key = "name") {
                StyledListItem(
                    name = stringResource(R.string.name),
                    description = deviceName.text,
                    onClick = navigateToRename,
                )
            }

            val hasHearingAidCapability = capabilities.contains(Capability.HEARING_AID)
            val hasPPECapability = capabilities.contains(Capability.PPE)

            if (hasHearingAidCapability || hasPPECapability) {
                // HearingHealthSettings always draws a row here: Hearing Aid stays visible
                // (disabled) without the root module.
                item(key = "hearing_health") {
                    HearingHealthSettings(
                        hasPPECapability = hasPPECapability,
                        hasHearingAidCapability = hasHearingAidCapability,
                        vendorIdHook = state.vendorIdHook,
                        navigateToHearingProtection = navigateToHearingProtection,
                        navigateToHearingAid = navigateToHearingAid
                    )
                }
            }

            if (capabilities.contains(Capability.STEM_CONFIG)) {
                item(key = "press_hold") {
                    PressAndHoldSettings(
                        leftAction = state.leftAction,
                        rightAction = state.rightAction,
                        navigateToLeftLongPress = navigateToLeftLongPress,
                        navigateToRightLongPress = navigateToRightLongPress
                    )
                }
            }

            item(key = "call_control") {
                val bytes =
                    state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.CALL_MANAGEMENT_CONFIG]?.take(
                        2
                    )?.toByteArray() ?: byteArrayOf(0x00, 0x00)
                val flipped = try {
                    bytes[1] == 0x02.toByte()
                } catch (_: Exception) {
                    false
                }
                CallControlSettings(
                    flipped = flipped,
                    navigateToCallControlScreen = navigateToCallControlScreen
                )
            }

            item(key = "audio") {
                val adaptiveVolumeCapability = capabilities.contains(Capability.ADAPTIVE_VOLUME)
                val conversationAwarenessCapability =
                    capabilities.contains(Capability.CONVERSATION_AWARENESS)
                val loudSoundReductionCapability =
                    capabilities.contains(Capability.LOUD_SOUND_REDUCTION)
                val adaptiveAudioCapability = capabilities.contains(Capability.ADAPTIVE_AUDIO)
                // Shown unless a complete capabilities list leaves out preference EQ (0x37).
                val customEqCapability =
                    state.advertised?.supports(AdvertisedCapabilities.PREFERENCE_EQ) ?: true

                val adaptiveVolumeChecked =
                    state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.ADAPTIVE_VOLUME_CONFIG]?.getOrNull(
                        0
                    ) == 0x01.toByte()
                val conversationAwarenessChecked =
                    state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG]?.getOrNull(
                        0
                    ) == 0x01.toByte()

                AudioSettings(
                    adaptiveVolumeCapability = adaptiveVolumeCapability,
                    conversationAwarenessCapability = conversationAwarenessCapability,
                    loudSoundReductionCapability = loudSoundReductionCapability,
                    adaptiveAudioCapability = adaptiveAudioCapability,
                    customEqCapability = customEqCapability,
                    adaptiveVolumeChecked = adaptiveVolumeChecked,
                    onAdaptiveVolumeCheckedChange = { checked ->
                        setControlCommandBoolean(
                            AACPManager.Companion.ControlCommandIdentifiers.ADAPTIVE_VOLUME_CONFIG,
                            checked
                        )
                    },
                    conversationAwarenessChecked = conversationAwarenessChecked,
                    onConversationAwarenessCheckedChange = { checked ->
                        setControlCommandBoolean(
                            AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG,
                            checked
                        )
                    },
                    loudSoundReductionChecked = state.loudSoundReductionEnabled,
                    onLoudSoundReductionCheckedChange = { checked ->
                        setATTCharacteristicValue(
                            ATTHandles.LOUD_SOUND_REDUCTION,
                            byteArrayOf(if (checked) 0x01.toByte() else 0x00.toByte())
                        )
                    },
                    navigateToAdaptiveStrength = navigateToAdaptiveStrength,
                    navigateToEqualizer = navigateToEqualizer,
                    vendorIdHook = state.vendorIdHook
                )
            }

            item(key = "connection") {
                ConnectionSettings(
                    automaticEarDetectionEnabled = state.automaticEarDetectionEnabled,
                    onAutomaticEarDetectionChanged = onAutomaticEarDetectionChanged,
                    automaticConnectionEnabled = state.automaticConnectionEnabled,
                    onAutomaticConnectionChanged = onAutomaticConnectionChanged
                )
            }

            item(key = "microphone") {
                val id = AACPManager.Companion.ControlCommandIdentifiers.MIC_MODE

                val selectedModeText = when (state.controlStates[id]?.getOrNull(0) ?: 0x00.toByte()) {
                    0x00.toByte() -> stringResource(R.string.microphone_automatic)
                    0x01.toByte() -> stringResource(R.string.microphone_always_right)
                    0x02.toByte() -> stringResource(R.string.microphone_always_left)
                    else -> stringResource(R.string.microphone_automatic)
                }

                StyledListItem(
                    name = stringResource(R.string.microphone_mode),
                    description = selectedModeText,
                    onClick = navigateToMicrophoneSettings
                )
            }

            if (capabilities.contains(Capability.SLEEP_DETECTION)) {
                item(key = "sleep_detection") {
                    val id = AACPManager.Companion.ControlCommandIdentifiers.SLEEP_DETECTION_CONFIG
                    StyledToggle(
                        label = stringResource(R.string.sleep_detection),
                        checked = state.controlStates[id]?.getOrNull(0) == 0x01.toByte(),
                        onCheckedChange = { setControlCommandBoolean(id, it) }
                    )
                }
            }

            // Shown unless a complete capabilities list leaves out dynamic end of charge (0x29).
            if (state.advertised?.supports(AdvertisedCapabilities.DYNAMIC_END_OF_CHARGE) != false) {
                item(key = "dynamic_end_of_charge") {
                    StyledToggle(
                        label = stringResource(R.string.optimized_charging),
                        description = stringResource(R.string.optimized_charging_description),
                        checked = state.dynamicEndOfCharge,
                        onCheckedChange = setDynamicEndOfCharge
                    )
                }
            }

            // What the system spatializer does for the AirPods; opens the sound settings.
            item(key = "spatial_audio") { SpatialAudioInfo() }

            item(key = "accessibility") {
                StyledListItem(
                    name = stringResource(R.string.accessibility), onClick = navigateToAccessibility
                )
            }

            if (capabilities.contains(Capability.LOUD_SOUND_REDUCTION)) {
                item(key = "off_listening") {
                    StyledToggle(
                        label = stringResource(R.string.off_listening_mode),
                        description = stringResource(R.string.off_listening_mode_description),
                        checked = offModeAllowed,
                        onCheckedChange = setOffListeningMode
                    )
                }
            }

            // Features that need an Apple device, listed so nobody looks for them in the app.
            item(key = "unsupported") {
                StyledListItem(
                    name = stringResource(R.string.pro3_unsupported_title),
                    description = stringResource(R.string.pro3_unsupported_body),
                    onClick = null,
                    enabled = false,
                    orientation = ListItemOrientation.Vertical
                )
            }

            item(key = "about") {
                AboutCard(
                    modelName = state.modelName,
                    actualModel = state.actualModel,
                    serialNumbers = state.serialNumbers,
                    version = state.version3,
                    navigateToVersion = navigateToVersion
                )
            }

            if (donateUrl.isNotBlank()) {
                item(key = "donate") { DonateCard(donateUrl) }
            }

            item(key = "disconnect_button") {
                StyledButton(
                    onClick = disconnect,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.disconnect))
                }
            }
        }
    } else {
        DisconnectedContent(
            connectionSuccessful = state.connectionSuccessful,
            compatibilityCheckBypassed = sharedPreferences.getBoolean("bypass_device_check.v2", false),
            bottomPadding = bottomPadding,
            activateDemoMode = activateDemoMode,
            reconnectFromSavedMac = reconnectFromSavedMac,
            navigateToFind = navigateToFind,
            navigateToTroubleshooting = navigateToTroubleshooting
        )
    }
}

/** DESIGN chip: the connection state with a status dot. */
@Composable
private fun ConnectedChip() {
    val colors = Xpods.colors
    Row(
        modifier = Modifier
            .heightIn(min = 26.dp)
            .background(colors.surfaceHigh, XpodsShapes.chip)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(colors.ok, CircleShape)
        )
        Text(
            text = stringResource(R.string.home_connected),
            style = Xpods.type.segmentLabel,
            color = colors.textSecondary
        )
    }
}

/** Three tiles a row (two at large font sizes, so labels keep room); a row's tiles share its height. */
@Composable
private fun FeatureGrid(tiles: List<HomeTile>) {
    val columns = if (LocalDensity.current.fontScale > 1.2f) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)) {
        tiles.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(XpodsDimens.tileGap)
            ) {
                row.forEach { tile ->
                    FeatureTile(
                        icon = tile.icon,
                        label = stringResource(tile.label),
                        onClick = tile.onClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        value = tile.value
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DisconnectedContent(
    connectionSuccessful: Boolean,
    compatibilityCheckBypassed: Boolean,
    bottomPadding: Dp,
    activateDemoMode: () -> Unit,
    reconnectFromSavedMac: () -> Unit,
    navigateToFind: () -> Unit,
    navigateToTroubleshooting: () -> Unit
) {
    val colors = Xpods.colors
    val context = LocalContext.current
    // Troubleshooting collects logs with root, so it is offered only where root or Xposed is present.
    val showTroubleshooting = remember(context) {
        !BuildConfig.PLAY_BUILD && PublishGates.rootFeaturesAvailable(context)
    }

    val tapCount = remember { mutableIntStateOf(0) }
    val lastTapTime = remember { mutableLongStateOf(0L) }
    var reconnecting by remember { mutableStateOf(false) }

    LaunchedEffect(reconnecting) {
        if (reconnecting) {
            delay(5.seconds)
            reconnecting = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { activateDemoMode() })
            }
            .padding(start = XpodsDimens.gutter, end = XpodsDimens.gutter, bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))

        DisconnectedArt(reconnecting)

        // Five quick taps on the text start demo mode.
        Column(
            modifier = Modifier
                .padding(top = 24.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            val now = System.currentTimeMillis()
                            if (now - lastTapTime.longValue > 400) {
                                tapCount.intValue = 0
                            }
                            tapCount.intValue++
                            lastTapTime.longValue = now
                            if (tapCount.intValue >= 5) {
                                tapCount.intValue = 0
                                activateDemoMode()
                            }
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.airpods_not_connected),
                style = Xpods.type.display,
                color = colors.text,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.airpods_not_connected_description),
                style = Xpods.type.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }

        if (compatibilityCheckBypassed) {
            Text(
                text = stringResource(R.string.compatibility_check_bypassed),
                style = Xpods.type.body,
                color = colors.warn,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp)
            )
        }

        if (connectionSuccessful) {
            StyledButton(
                onClick = {
                    reconnecting = true
                    reconnectFromSavedMac()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                enabled = !reconnecting,
                materialButtonStyle = MaterialButtonStyle.Filled
            ) {
                Text(
                    text = stringResource(if (reconnecting) R.string.reconnecting else R.string.reconnect_to_last_device),
                    textAlign = TextAlign.Center
                )
            }

            // Only once a pair has connected: Find shows its last-seen state.
            StyledButton(
                onClick = navigateToFind,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Text(text = stringResource(R.string.pro3_find))
            }
        }

        Spacer(Modifier.weight(1f))

        if (showTroubleshooting) {
            StyledButton(
                onClick = navigateToTroubleshooting,
                modifier = Modifier.fillMaxWidth(),
                materialButtonStyle = MaterialButtonStyle.Outlined
            ) {
                Text(text = stringResource(R.string.troubleshooting))
            }
        }
    }
}

/** The two buds in a ring; while reconnecting they light up and a gradient arc circles the ring. */
@Composable
private fun DisconnectedArt(reconnecting: Boolean) {
    val colors = Xpods.colors
    // With animations off the transition holds still, so the arc stays put.
    val spin = if (reconnecting) {
        rememberInfiniteTransition(label = "reconnect").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 1200, easing = LinearEasing)),
            label = "reconnectSpin"
        )
    } else {
        null
    }

    Box(
        modifier = Modifier
            .size(168.dp)
            .drawBehind {
                val stroke = 5.dp.toPx()
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = colors.surfaceTop,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke)
                )
                if (spin != null) {
                    drawArc(
                        brush = colors.accentBrush,
                        startAngle = spin.value - 90f,
                        sweepAngle = 100f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
            .padding(14.dp)
            .background(colors.surface, CircleShape)
            .border(1.dp, colors.hairline, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BudArt(BudSide.Left, Modifier.size(50.dp, 60.dp), dimmed = !reconnecting)
            BudArt(BudSide.Right, Modifier.size(50.dp, 60.dp), dimmed = !reconnecting)
        }
    }
}

@Preview
@Composable
fun AirPodsSettingsScreenPreview() {
    XpodsTheme {
        Box(
            modifier = Modifier
                .background(Xpods.colors.background)
        ) {
            AirPodsSettingsScreen(
                state = demoState,

                setControlCommandInt = { _, _ -> },
                setControlCommandBoolean = { _, _ -> },
                setControlCommandByte = { _, _ -> },
                setATTCharacteristicValue = { _, _ -> },

                onAutomaticEarDetectionChanged = {},
                onAutomaticConnectionChanged = {},
                setDynamicEndOfCharge = {},
                setOffListeningMode = {},
                disconnect = {},

                navigateToRename = {},
                navigateToHearingProtection = {},
                navigateToHearingAid = {},
                navigateToLeftLongPress = {},
                navigateToRightLongPress = {},
                navigateToAdaptiveStrength = {},
                navigateToEqualizer = {},
                navigateToHeadTracking = {},
                navigateToAccessibility = {},
                navigateToVersion = {},
                navigateToTroubleshooting = {},
                navigateToCallControlScreen = {},
                navigateToMicrophoneSettings = {},

                activateDemoMode = {},
                reconnectFromSavedMac = {}
            )
        }
    }
}
