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

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
import io.github.ascii2741.xpods.find.LastSeenStore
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
import io.github.ascii2741.xpods.presentation.components.SleepTimerSheet
import io.github.ascii2741.xpods.presentation.components.SpatialAudioInfo
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.components.sleepTimerMinutesLeft
import io.github.ascii2741.xpods.utils.SleepTimer
import io.github.ascii2741.xpods.presentation.navigation.TAB_HOME
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsUiState
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.presentation.viewmodel.demoState
import io.github.ascii2741.xpods.routines.RoutineStore
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.services.pairHostOf
import io.github.ascii2741.xpods.utils.PublishGates
import io.github.ascii2741.xpods.utils.XpodsLinks
import kotlin.time.Duration.Companion.seconds

@Composable
internal fun AirPodsSettingsRoute(
    viewModel: AirPodsViewModel,
    tab: Int,
    navigateToRename: () -> Unit,
    navigateToHearingProtection: () -> Unit,
    navigateToHearingAid: () -> Unit,
    navigateToStemControls: () -> Unit,
    navigateToAdaptiveStrength: () -> Unit,
    navigateToEqualizer: () -> Unit,
    navigateToHeadTracking: () -> Unit,
    navigateToAccessibility: () -> Unit,
    navigateToVersion: () -> Unit,
    navigateToTroubleshooting: () -> Unit,
    navigateToCallControlScreen: (action: String) -> Unit,
    navigateToMicrophoneSettings: () -> Unit,
    navigateToMyAirPods: () -> Unit,
    navigateToRoutines: () -> Unit,
    navigateToInsights: () -> Unit,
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
            tab = tab,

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
            navigateToStemControls = navigateToStemControls,
            navigateToAdaptiveStrength = navigateToAdaptiveStrength,
            navigateToEqualizer = navigateToEqualizer,
            navigateToHeadTracking = navigateToHeadTracking,
            navigateToAccessibility = navigateToAccessibility,
            navigateToVersion = navigateToVersion,
            navigateToTroubleshooting = navigateToTroubleshooting,
            navigateToCallControlScreen = navigateToCallControlScreen,
            navigateToMicrophoneSettings = navigateToMicrophoneSettings,
            navigateToMyAirPods = navigateToMyAirPods,
            navigateToRoutines = navigateToRoutines,
            navigateToInsights = navigateToInsights,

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

/** The Home tab or the AirPods tab, whichever [tab] is, or why there is nothing to show on it. */
@SuppressLint("MissingPermission", "UnspecifiedRegisterReceiverFlag")
@Composable
internal fun AirPodsSettingsScreen(
        state: AirPodsUiState,
        tab: Int,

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
        navigateToStemControls: () -> Unit,
        navigateToAdaptiveStrength: () -> Unit,
        navigateToEqualizer: () -> Unit,
        navigateToHeadTracking: () -> Unit,
        navigateToAccessibility: () -> Unit,
        navigateToVersion: () -> Unit,
        navigateToTroubleshooting: () -> Unit,
        navigateToCallControlScreen: (action: String) -> Unit,
        navigateToMicrophoneSettings: () -> Unit,
        navigateToMyAirPods: () -> Unit,
        navigateToRoutines: () -> Unit,
        navigateToInsights: () -> Unit,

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

        val context = LocalContext.current
        // Read again when the Routines screen closes: this screen is composed anew then.
        val routinesOn = remember { RoutineStore(context).load().values.count { it.enabled } }
        var sleepTimerOpen by rememberSaveable { mutableStateOf(false) }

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
            add(
                HomeTile(
                    XpodsIcons.Bolt, R.string.routines_title, navigateToRoutines,
                    value = routinesOn.takeIf { it > 0 }?.let { stringResource(R.string.routines_tile_on, it) }
                )
            )
            if (recorderService != null) {
                add(
                    HomeTile(
                        XpodsIcons.Timer, R.string.sleep_timer,
                        onClick = { sleepTimerOpen = true },
                        value = sleepTimerMinutesLeft()?.let { stringResource(R.string.sleep_timer_minutes, it) }
                    )
                )
            }
        }
        val donateUrl = XpodsLinks.donateUrl(context)

        LazyColumn(
            modifier = Modifier.padding(horizontal = XpodsDimens.gutter),
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
        ) {
            if (tab == TAB_HOME) {
                item(key = "battery") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            // Not the live variant: on an always-shown card its top notch read as a stray tab.
                            .xpodsCard()
                            .clickable(
                                onClickLabel = stringResource(R.string.insights_title),
                                role = Role.Button,
                                onClick = navigateToInsights
                            )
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, top = 12.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = timeLeftText(state.battery) ?: stringResource(R.string.insights_title),
                                style = Xpods.type.description,
                                color = Xpods.colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = XpodsIcons.Forward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = Xpods.colors.textTertiary
                            )
                        }
                    }
                }

                if (capabilities.contains(Capability.LISTENING_MODE)) {
                    item(key = "listening_mode") {
                        NoiseControlSettings(
                            showOffListeningMode = state.offModeAllowed,
                            showAdaptive = Capability.ADAPTIVE_AUDIO in capabilities,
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

                item(key = "features") { FeatureGrid(tiles) }

                if (donateUrl.isNotBlank()) {
                    item(key = "donate") { DonateCard(donateUrl) }
                }
                return@LazyColumn
            }

            item(key = "my_airpods") { MyAirPodsRow(navigateToMyAirPods) }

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
                item(key = "stem_controls") {
                    StyledListItem(
                        name = stringResource(R.string.stem_controls_title),
                        onClick = navigateToStemControls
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

            if (capabilities.contains(Capability.LISTENING_MODE)) {
                item(key = "off_listening") {
                    StyledToggle(
                        label = stringResource(R.string.off_listening_mode),
                        description = stringResource(R.string.off_listening_mode_description),
                        checked = state.offModeAllowed,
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

            item(key = "disconnect_button") {
                StyledButton(
                    onClick = disconnect,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.disconnect))
                }
            }
        }

        SleepTimerSheet(visible = sleepTimerOpen, onDismiss = { sleepTimerOpen = false })
    } else if (tab == TAB_HOME) {
        DisconnectedContent(
            connectionSuccessful = state.connectionSuccessful,
            connecting = pairHostOf(recorderService)?.connecting?.collectAsState()?.value == true,
            compatibilityCheckBypassed = sharedPreferences.getBoolean("bypass_device_check.v2", false),
            bottomPadding = bottomPadding,
            activateDemoMode = activateDemoMode,
            reconnectFromSavedMac = reconnectFromSavedMac,
            navigateToFind = navigateToFind,
            navigateToRoutines = navigateToRoutines,
            navigateToInsights = navigateToInsights,
            navigateToTroubleshooting = navigateToTroubleshooting
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = XpodsDimens.gutter, top = topPadding, end = XpodsDimens.gutter, bottom = bottomPadding)
        ) {
            Text(
                text = stringResource(R.string.empty_airpods_tab),
                style = Xpods.type.body,
                color = Xpods.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
            )
            MyAirPodsRow(navigateToMyAirPods)
        }
    }
}

@Composable
private fun MyAirPodsRow(onClick: () -> Unit) {
    StyledListItem(name = stringResource(R.string.my_airpods_title), onClick = onClick)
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

/** What the phone knows about AirPods that are not connected. */
internal data class PhoneState(
    val bluetoothOn: Boolean,
    /** The Nearby devices permission is granted. */
    val mayConnect: Boolean,
    /** For example "5 minutes ago"; null when no AirPods have disconnected yet. */
    val lastSeen: String?
)

internal fun readPhoneState(context: Context): PhoneState {
    val now = System.currentTimeMillis()
    return PhoneState(
        bluetoothOn = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true,
        mayConnect = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED,
        lastSeen = LastSeenStore(context).load()?.let {
            // Never in the future, even when the phone's clock was set back.
            DateUtils.getRelativeTimeSpanString(minOf(it.atMillis, now), now, DateUtils.SECOND_IN_MILLIS).toString()
        }
    )
}

@Composable
private fun DisconnectedContent(
    connectionSuccessful: Boolean,
    connecting: Boolean,
    compatibilityCheckBypassed: Boolean,
    bottomPadding: Dp,
    activateDemoMode: () -> Unit,
    reconnectFromSavedMac: () -> Unit,
    navigateToFind: () -> Unit,
    navigateToRoutines: () -> Unit,
    navigateToInsights: () -> Unit,
    navigateToTroubleshooting: () -> Unit
) {
    val colors = Xpods.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var phone by remember { mutableStateOf(readPhoneState(context)) }
    LaunchedEffect(lifecycleOwner) {
        // Every second while visible: Bluetooth can change in the quick settings, which does not
        // pause the app, and the time since the AirPods were last seen moves on.
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                phone = readPhoneState(context)
                delay(1.seconds)
            }
        }
    }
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
    val canConnect = phone.bluetoothOn && phone.mayConnect
    val busy = canConnect && (reconnecting || connecting)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { activateDemoMode() })
            }
            // The weighted spacers still centre the content while it is shorter than the screen.
            .verticalScroll(rememberScrollState())
            .padding(start = XpodsDimens.gutter, end = XpodsDimens.gutter, bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))

        DisconnectedArt(busy)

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
                text = stringResource(
                    when {
                        !phone.bluetoothOn -> R.string.home_bluetooth_off
                        !phone.mayConnect -> R.string.home_permission_missing
                        busy -> R.string.home_connecting
                        else -> R.string.airpods_not_connected_description
                    }
                ),
                style = Xpods.type.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            phone.lastSeen?.takeIf { canConnect && !busy }?.let {
                Text(
                    text = stringResource(R.string.my_airpods_last_seen, it),
                    style = Xpods.type.description,
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center
                )
            }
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

        Column(
            modifier = Modifier.padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!canConnect) {
                val intent = if (!phone.bluetoothOn) {
                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                } else {
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                }
                StyledButton(
                    onClick = { runCatching { context.startActivity(intent) } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            if (!phone.bluetoothOn) R.string.home_turn_on_bluetooth else R.string.home_open_app_settings
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (connectionSuccessful) {
                StyledButton(
                    onClick = {
                        reconnecting = true
                        reconnectFromSavedMac()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    // Not while the service tries on its own: a tap then starts the next attempt at once.
                    enabled = canConnect && !reconnecting,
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.pro3_find))
                }
            }

            // The notification with its other cancel button is not shown without the permission.
            if (sleepTimerMinutesLeft() != null) {
                StyledButton(
                    onClick = { SleepTimer.cancel() },
                    modifier = Modifier.fillMaxWidth(),
                    materialButtonStyle = MaterialButtonStyle.Outlined
                ) {
                    Text(text = stringResource(R.string.sleep_timer_cancel))
                }
            }
            StyledButton(
                onClick = navigateToRoutines,
                modifier = Modifier.fillMaxWidth(),
                materialButtonStyle = MaterialButtonStyle.Outlined
            ) {
                Text(text = stringResource(R.string.routines_title))
            }
            StyledButton(
                onClick = navigateToInsights,
                modifier = Modifier.fillMaxWidth(),
                materialButtonStyle = MaterialButtonStyle.Outlined
            ) {
                Text(text = stringResource(R.string.insights_title), textAlign = TextAlign.Center)
            }
        }

        Spacer(Modifier.weight(1f))

        if (showTroubleshooting) {
            StyledButton(
                onClick = navigateToTroubleshooting,
                // The gap is only seen when the buttons above fill the screen.
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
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
                tab = TAB_HOME,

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
                navigateToStemControls = {},
                navigateToAdaptiveStrength = {},
                navigateToEqualizer = {},
                navigateToHeadTracking = {},
                navigateToAccessibility = {},
                navigateToVersion = {},
                navigateToTroubleshooting = {},
                navigateToCallControlScreen = {},
                navigateToMicrophoneSettings = {},
                navigateToMyAirPods = {},
                navigateToRoutines = {},
                navigateToInsights = {},

                activateDemoMode = {},
                reconnectFromSavedMac = {}
            )
        }
    }
}
