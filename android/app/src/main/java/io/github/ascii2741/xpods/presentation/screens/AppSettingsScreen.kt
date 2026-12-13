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

import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.AppInfoCard
import io.github.ascii2741.xpods.presentation.components.BudArt
import io.github.ascii2741.xpods.presentation.components.BudSide
import io.github.ascii2741.xpods.presentation.components.KeepConnectedSetting
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledBottomSheet
import io.github.ascii2741.xpods.presentation.components.StyledIconButton
import io.github.ascii2741.xpods.presentation.components.StyledInputField
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListTitle
import io.github.ascii2741.xpods.presentation.components.StyledSlider
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.PREF_THEME_MODE
import io.github.ascii2741.xpods.presentation.theme.ThemeMode
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.rememberThemeMode
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.presentation.viewmodel.AppSettingsViewModel
import io.github.ascii2741.xpods.utils.PublishGates
import io.github.ascii2741.xpods.utils.XpodsLinks
import io.github.ascii2741.xpods.utils.XposedState

@Composable
fun AppSettingsScreen(
    viewModel: AppSettingsViewModel = viewModel(),
    navigateToTroubleshooting: () -> Unit,
    navigateToPrivacyPolicy: () -> Unit,
    navigateToOpenSourceLicenses: () -> Unit,
    navigateToReleaseNotesScreen: () -> Unit,
    navigateToDiagnostics: () -> Unit,
    navigateToAnnounce: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val state by viewModel.uiState.collectAsState()

    // Read by BatteryAlertNotifier in the service; default on.
    val settingsPrefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var lowBatteryAlerts by remember {
        mutableStateOf(settingsPrefs.getBoolean("low_battery_alerts", true))
    }

    val contactEmail = remember { XpodsLinks.contactEmail(context) }

    // Root-only features: takeover and the Apple vendor id need the Xposed module, disconnecting
    // when not worn needs the privileged Bluetooth permission from the root module.
    val showDisconnectWhenNotWearing = state.connectionSuccessful && PublishGates.hasPrivilegedBluetooth(context)
    val showTakeover = state.connectionSuccessful && PublishGates.xposedAvailable()
    val showActAsAppleDevice = PublishGates.xposedAvailable() && XposedState.bluetoothScopeEnabled

    val contactBottomSheet = remember { mutableStateOf(false) }
    val subjectState = remember { TextFieldState() }
    val descriptionState = remember { TextFieldState() }
    val subjectFocusRequester = remember { FocusRequester() }
    val descriptionFocusRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        if (state.connectionSuccessful) {
            // Companion association, so Android can start the service when the AirPods connect.
            // Renders nothing on phones without companion device support.
            KeepConnectedSetting()

            StyledToggle(
                title = stringResource(R.string.widget),
                label = stringResource(R.string.show_phone_battery_in_widget),
                description = stringResource(R.string.show_phone_battery_in_widget_description),
                checked = state.showPhoneBatteryInWidget,
                onCheckedChange = viewModel::setShowPhoneBatteryInWidget
            )

            StyledList(title = stringResource(R.string.pro3_notifications)) {
                StyledToggle(
                    label = stringResource(R.string.battery_alerts_toggle),
                    description = stringResource(R.string.battery_alerts_toggle_description),
                    checked = lowBatteryAlerts,
                    onCheckedChange = { enabled ->
                        lowBatteryAlerts = enabled
                        settingsPrefs.edit { putBoolean("low_battery_alerts", enabled) }
                    }
                )
                // Needs notification access, which the Play build does not declare.
                if (BuildConfig.FEATURE_NOTIFICATION_ACCESS) {
                    StyledListItem(
                        name = stringResource(R.string.pro3_announce),
                        description = stringResource(R.string.pro3_announce_description),
                        onClick = navigateToAnnounce,
                        orientation = ListItemOrientation.Vertical
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            StyledList(title = stringResource(R.string.popup_animations)) {
                StyledToggle(
                    label = stringResource(R.string.show_bottom_sheet_popup),
                    description = stringResource(R.string.show_bottom_sheet_popup_description),
                    checked = state.showBottomSheetPopup,
                    onCheckedChange = viewModel::setShowBottomSheetPopup,
                )

                StyledToggle(
                    label = stringResource(R.string.show_island_popup),
                    description = stringResource(R.string.show_island_popup_description),
                    checked = state.showIslandPopup,
                    onCheckedChange = viewModel::setShowIslandPopup,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            StyledList (title = stringResource(R.string.conversation_awareness)) {
                StyledToggle(
                    label = stringResource(R.string.conversation_awareness_pause_music),
                    description = stringResource(R.string.conversation_awareness_pause_music_description),
                    checked = state.conversationAwarenessPauseMusicEnabled,
                    onCheckedChange = viewModel::setConversationAwarenessPauseMusicEnabled
                )

                StyledToggle(
                    label = stringResource(R.string.relative_conversation_awareness_volume),
                    description = stringResource(R.string.relative_conversation_awareness_volume_description),
                    checked = state.relativeConversationAwarenessVolumeEnabled,
                    onCheckedChange = viewModel::setRelativeConversationAwarenessVolumeEnabled
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val conversationAwarenessVolume = state.conversationAwarenessVolume
            LaunchedEffect(conversationAwarenessVolume) {
                viewModel.setConversationAwarenessVolume(conversationAwarenessVolume)
            }

            StyledSlider(
                label = stringResource(R.string.conversation_awareness_volume),
                value = conversationAwarenessVolume,
                valueRange = 10f..85f,
                snapPoints = listOf(44f),
                startLabel = "10%",
                endLabel = "85%",
                onValueChange = { newValue ->
                    viewModel.setConversationAwarenessVolume(
                        newValue
                    )
                },
                independent = true
            )
        } else {
            // Before the first connection: the buds, dimmed, and what to do.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .xpodsCard()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BudArt(BudSide.Left, dimmed = true)
                    BudArt(BudSide.Right, dimmed = true)
                }
                Text(
                    text = stringResource(R.string.customizations_unavailable),
                    style = Xpods.type.body,
                    color = Xpods.colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (showDisconnectWhenNotWearing || showTakeover || showActAsAppleDevice) {
            Spacer(modifier = Modifier.height(16.dp))
            StyledListTitle(stringResource(R.string.root_features))

            if (showDisconnectWhenNotWearing || showActAsAppleDevice) {
                StyledList {
                    if (showDisconnectWhenNotWearing) {
                        StyledToggle(
                            label = stringResource(R.string.disconnect_when_not_wearing),
                            description = stringResource(R.string.disconnect_when_not_wearing_description),
                            checked = state.disconnectWhenNotWearing,
                            onCheckedChange = viewModel::setDisconnectWhenNotWearing
                        )
                    }
                    if (showActAsAppleDevice) {
                        val restartBluetoothText = stringResource(R.string.found_offset_restart_bluetooth)
                        StyledToggle(
                            label = stringResource(R.string.act_as_an_apple_device) + " (${
                                stringResource(
                                    R.string.requires_xposed
                                )
                            })",
                            description = stringResource(R.string.act_as_an_apple_device_description),
                            checked = state.vendorIdHook,
                            onCheckedChange = { enabled ->
                                Toast.makeText(context, restartBluetoothText, Toast.LENGTH_SHORT).show()
                                viewModel.setVendorIdHook(enabled)
                            }
                        )
                    }
                }
            }

            if (showTakeover) {
                Spacer(modifier = Modifier.height(16.dp))

                StyledList(title = stringResource(R.string.takeover_airpods_state)) {
                    StyledToggle(
                        label = stringResource(R.string.takeover_disconnected),
                        description = stringResource(R.string.takeover_disconnected_desc),
                        checked = state.takeoverWhenDisconnected,
                        onCheckedChange = viewModel::setTakeoverWhenDisconnected
                    )
                    StyledToggle(
                        label = stringResource(R.string.takeover_idle),
                        description = stringResource(R.string.takeover_idle_desc),
                        checked = state.takeoverWhenIdle,
                        onCheckedChange = viewModel::setTakeoverWhenIdle
                    )
                    StyledToggle(
                        label = stringResource(R.string.takeover_music),
                        description = stringResource(R.string.takeover_music_desc),
                        checked = state.takeoverWhenMusic,
                        onCheckedChange = viewModel::setTakeoverWhenMusic
                    )

                    StyledToggle(
                        label = stringResource(R.string.takeover_call),
                        description = stringResource(R.string.takeover_call_desc),
                        checked = state.takeoverWhenCall,
                        onCheckedChange = viewModel::setTakeoverWhenCall
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                StyledList(title = stringResource(R.string.takeover_phone_state)) {
                    StyledToggle(
                        label = stringResource(R.string.takeover_ringing_call),
                        description = stringResource(R.string.takeover_ringing_call_desc),
                        checked = state.takeoverWhenRingingCall,
                        onCheckedChange = viewModel::setTakeoverWhenRingingCall
                    )
                    StyledToggle(
                        label = stringResource(R.string.takeover_media_start),
                        description = stringResource(R.string.takeover_media_start_desc),
                        checked = state.takeoverWhenMediaStart,
                        onCheckedChange = viewModel::setTakeoverWhenMediaStart
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        // XpodsTheme listens to this preference, so every screen switches at once.
        val themeMode = rememberThemeMode()
        StyledList(title = stringResource(R.string.settings_appearance)) {
            listOf(
                ThemeMode.System to R.string.settings_theme_system,
                ThemeMode.Light to R.string.settings_theme_light,
                ThemeMode.Dark to R.string.settings_theme_dark
            ).forEach { (mode, label) ->
                StyledListItem(
                    name = stringResource(label),
                    selected = themeMode == mode,
                    onClick = { settingsPrefs.edit { putString(PREF_THEME_MODE, mode.key) } }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        StyledList {
            // The log collector needs root.
            if (!BuildConfig.PLAY_BUILD && PublishGates.rootFeaturesAvailable(context)) {
                StyledListItem(
                    name = stringResource(R.string.troubleshooting),
                    onClick = navigateToTroubleshooting,
                )
            }
            // In both flavors: reads what the AirPods report and what the phone supports.
            StyledListItem(
                name = stringResource(R.string.pro3_diagnostics),
                description = stringResource(R.string.pro3_diagnostics_description),
                onClick = navigateToDiagnostics,
                orientation = ListItemOrientation.Vertical
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        StyledList(title = stringResource(R.string.contact)) {
            // Hidden until a support address is filled in (res/values/xpods_brand.xml).
            if (contactEmail.isNotBlank()) {
                StyledListItem(
                    name = stringResource(R.string.settings_email_support),
                    onClick = { contactBottomSheet.value = true },
                )
            }

            StyledListItem(
                name = stringResource(R.string.settings_report_bug),
                onClick = {
                    // Query keys are the field ids of .github/ISSUE_TEMPLATE/01-bug-report-android.yml.
                    val url = XpodsLinks.newIssueUrl(
                        context,
                        "template" to "01-bug-report-android.yml",
                        "app-source" to if (BuildConfig.PLAY_BUILD) "Play" else "GitHub",
                        "app-version" to "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
                        "android-version" to "${Build.ID} (${Build.DISPLAY})",
                    )
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                },
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        AppInfoCard(
            navigateToReleaseNotesScreen = navigateToReleaseNotesScreen,
            navigateToPrivacyPolicy = navigateToPrivacyPolicy,
            navigateToOpenSourceLicenses = navigateToOpenSourceLicenses
        )

        Spacer(modifier = Modifier.height(16.dp))
    }

    StyledBottomSheet(
        visible = contactBottomSheet.value,
        onDismiss = { contactBottomSheet.value = false },
    ) {
        val canSend = subjectState.text.isNotEmpty() && descriptionState.text.isNotEmpty()
        val closeLabel = stringResource(R.string.settings_close)
        val sendLabel = stringResource(R.string.settings_send)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyledIconButton(
                contentDescription = closeLabel,
                icon = XpodsIcons.Close,
                onClick = { contactBottomSheet.value = false }
            )
            Text(
                text = stringResource(R.string.describe_your_issue),
                style = Xpods.type.cardTitle,
                color = Xpods.colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            StyledIconButton(
                contentDescription = sendLabel,
                icon = XpodsIcons.Send,
                materialButtonStyle = MaterialButtonStyle.Filled,
                enabled = canSend,
                onClick = {
                    contactBottomSheet.value = false
                    val intent = XpodsLinks.emailIntent(
                        context,
                        subject = "Xpods: ${subjectState.text}",
                        body = "${descriptionState.text}" +
                            "\n\n----------" +
                            "\nPhone details:" +
                            "\nMANUFACTURER: ${Build.MANUFACTURER}" +
                            "\nMODEL: ${Build.MODEL} (${Build.PRODUCT})" +
                            "\nDISPLAY_VERSION: ${Build.DISPLAY}" +
                            "\nID: ${Build.ID} (SDK ${Build.VERSION.SDK_INT})" +
                            "\nXposed enabled/active: ${XposedState.isAvailable}/${XposedState.bluetoothScopeEnabled}" +
                            "\n\nApp details:" +
                            "\nVERSION: ${BuildConfig.VERSION_NAME}" +
                            "\nVERSION_CODE: ${BuildConfig.VERSION_CODE}" +
                            "\nFLAVOR: ${BuildConfig.FLAVOR}" +
                            "\nBUILD_TYPE: ${BuildConfig.BUILD_TYPE}"
                    )
                    // Keeps the draft when no email app could take it.
                    if (intent != null && runCatching { context.startActivity(intent) }.isSuccess) {
                        subjectState.clearText()
                        descriptionState.clearText()
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        StyledInputField(
            inputState = subjectState,
            focusRequester = subjectFocusRequester,
            placeholder = stringResource(R.string.subject),
        )

        Spacer(modifier = Modifier.height(12.dp))

        StyledInputField(
            inputState = descriptionState,
            focusRequester = descriptionFocusRequester,
            placeholder = stringResource(R.string.describe_your_issue),
            singleLine = false,
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}
