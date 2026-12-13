package io.github.ascii2741.xpods.presentation.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.data.Capability
import io.github.ascii2741.xpods.data.updates.updates
import io.github.ascii2741.xpods.presentation.screens.AccessibilitySettingsScreen
import io.github.ascii2741.xpods.presentation.screens.AdaptiveStrengthScreen
import io.github.ascii2741.xpods.presentation.screens.AirPodsSettingsRoute
import io.github.ascii2741.xpods.presentation.screens.AnnounceSettingsScreen
import io.github.ascii2741.xpods.presentation.screens.AppSettingsScreen
import io.github.ascii2741.xpods.presentation.screens.CallControlScreen
import io.github.ascii2741.xpods.presentation.screens.CameraControlScreen
import io.github.ascii2741.xpods.presentation.screens.DiagnosticsScreen
import io.github.ascii2741.xpods.presentation.screens.EqualizerRoute
import io.github.ascii2741.xpods.presentation.screens.FindScreen
import io.github.ascii2741.xpods.presentation.screens.HeadTrackingScreen
import io.github.ascii2741.xpods.presentation.screens.HearingAidAdjustmentsScreen
import io.github.ascii2741.xpods.presentation.screens.HearingAidScreen
import io.github.ascii2741.xpods.presentation.screens.HearingCheckScreen
import io.github.ascii2741.xpods.presentation.screens.HearingProtectionScreen
import io.github.ascii2741.xpods.presentation.screens.HeartRateScreen
import io.github.ascii2741.xpods.presentation.screens.LiveTranslationScreen
import io.github.ascii2741.xpods.presentation.screens.LoadingScreen
import io.github.ascii2741.xpods.presentation.screens.LongPress
import io.github.ascii2741.xpods.presentation.screens.MicrophoneSettingsRoute
import io.github.ascii2741.xpods.presentation.screens.OpenSourceLicensesScreen
import io.github.ascii2741.xpods.presentation.screens.PrivacyPolicyScreen
import io.github.ascii2741.xpods.presentation.screens.RecordingsScreen
import io.github.ascii2741.xpods.presentation.screens.ReleaseNotesScreen
import io.github.ascii2741.xpods.presentation.screens.RenameScreen
import io.github.ascii2741.xpods.presentation.screens.TransparencySettingsScreen
import io.github.ascii2741.xpods.presentation.screens.TroubleshootingScreen
import io.github.ascii2741.xpods.presentation.screens.UpdateHearingTestRoute
import io.github.ascii2741.xpods.presentation.screens.VersionScreen
import io.github.ascii2741.xpods.presentation.screens.WorkoutScreen
import io.github.ascii2741.xpods.presentation.screens.onboarding.OnboardingScreen
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.presentation.viewmodel.AppSettingsViewModel

@Composable
fun AppNavGraph(
    showReleaseNotes: Boolean = false,
    updatesShown: () -> Unit = {},
    showOnboarding: Boolean = false,
    onboardingComplete: () -> Unit = {},
    backStack: SnapshotStateList<Screen>,
    airPodsViewModel: AirPodsViewModel,
) {
    val navigate: (Screen) -> Unit = { screen ->
        backStack.add(screen)
    }

    SharedTransitionLayout {
        NavDisplay(
            sharedTransitionScope = this,
            backStack = backStack,
            onBack = {
                if (backStack.size > 1) {
                    backStack.removeAt(backStack.lastIndex)
                }
            },
            entryProvider = { screen ->
                when (screen) {
                    Screen.Onboarding ->
                        NavEntry(screen) {
                            OnboardingScreen {
                                onboardingComplete()
                                if (showReleaseNotes) navigate(Screen.ReleaseNotes) else navigate(Screen.AirPodsSettings)
                                backStack.remove(screen)
                            }
                        }
                    Screen.AirPodsSettings ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            AirPodsSettingsRoute(
                                viewModel = airPodsViewModel,
                                navigateToRename = { navigate(Screen.Rename) },
                                navigateToHearingProtection = { navigate(Screen.HearingProtection) },
                                navigateToHearingAid = { navigate(Screen.HearingAid) },
                                navigateToLeftLongPress = {
                                    navigate(
                                        Screen.LongPress("Left")
                                    )
                                },
                                navigateToRightLongPress = {
                                    navigate(
                                        Screen.LongPress("Right")
                                    )
                                },
                                navigateToAdaptiveStrength = { navigate(Screen.AdaptiveStrength) },
                                navigateToEqualizer = { navigate(Screen.Equalizer) },
                                navigateToHeadTracking = { navigate(Screen.HeadTracking) },
                                navigateToAccessibility = { navigate(Screen.Accessibility) },
                                navigateToVersion = { navigate(Screen.VersionInfo) },
                                navigateToTroubleshooting = { navigate(Screen.Troubleshooting) },
                                navigateToCallControlScreen = { navigate(Screen.CallControl(it)) },
                                navigateToMicrophoneSettings = { navigate(Screen.MicrophoneSettings) },
                                navigateToCameraControl = { navigate(Screen.CameraControl) },
                                navigateToHeartRate = { navigate(Screen.HeartRate) },
                                navigateToRecordings = { navigate(Screen.Recordings) },
                                navigateToFind = { navigate(Screen.Find) },
                                navigateToLiveTranslation = { navigate(Screen.LiveTranslation) },
                                navigateToHearingCheck = { navigate(Screen.HearingCheck) },
                            )
                        }

                    Screen.Rename ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            RenameScreen(airPodsViewModel)
                        }

                    Screen.AppSettings ->
                        NavEntry(screen) {
                            val vm: AppSettingsViewModel = viewModel()
                            AppSettingsScreen(
                                viewModel = vm,
                                navigateToTroubleshooting = { navigate(Screen.Troubleshooting) },
                                navigateToPrivacyPolicy = { navigate(Screen.PrivacyPolicy) },
                                navigateToOpenSourceLicenses = { navigate(Screen.OpenSourceLicenses) },
                                navigateToReleaseNotesScreen = { navigate(Screen.ReleaseNotes) },
                                navigateToDiagnostics = { navigate(Screen.Diagnostics) },
                                navigateToAnnounce = { navigate(Screen.Announce) }
                            )
                        }

                    Screen.Troubleshooting ->
                        NavEntry(screen) {
                            TroubleshootingScreen()
                        }

                    Screen.HeadTracking ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            HeadTrackingScreen(airPodsViewModel)
                        }

                    Screen.Accessibility ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            AccessibilitySettingsScreen(
                                viewModel = airPodsViewModel,
                                navigateToTransparencyCustomization = { navigate(Screen.TransparencyCustomization) }
                            )
                        }

                    Screen.TransparencyCustomization ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            TransparencySettingsScreen(airPodsViewModel)
                        }

                    Screen.HearingAid ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            HearingAidScreen(
                                viewModel = airPodsViewModel,
                                onNavigateHearingAidAdjustments = { navigate(Screen.HearingAidAdjustments) },
                                onNavigateHearingTest = { navigate(Screen.UpdateHearingTest) },
                            )
                        }

                    Screen.HearingAidAdjustments ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            HearingAidAdjustmentsScreen(airPodsViewModel)
                        }

                    Screen.AdaptiveStrength ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            AdaptiveStrengthScreen(airPodsViewModel)
                        }

                    Screen.CameraControl ->
                        NavEntry(screen) {
                            val service = airPodsViewModel.liveService
                            val state by airPodsViewModel.uiState.collectAsState()
                            when {
                                service == null -> LiveOnlyPlaceholder(airPodsViewModel.isReady)
                                // A known model without stem configuration (no stems to press).
                                state.instance != null && !state.supportsCameraRemote() ->
                                    CenteredNote(stringResource(R.string.pro3_not_on_these_airpods))
                                else -> CameraControlScreen(service, state.isLocallyConnected)
                            }
                        }

                    Screen.HeartRate ->
                        NavEntry(screen) {
                            val service = airPodsViewModel.liveService
                            val state by airPodsViewModel.uiState.collectAsState()
                            when {
                                service == null -> LiveOnlyPlaceholder(airPodsViewModel.isReady)
                                // A known model without the sensor: Start would only time out.
                                state.instance != null && !state.capabilities.contains(Capability.HRM) ->
                                    CenteredNote(stringResource(R.string.hr_not_supported))
                                else -> {
                                    val id = AACPManager.Companion.ControlCommandIdentifiers.HRM_STATE
                                    // The firmware picks the command service, so measuring waits
                                    // for the model and its firmware version (as the main screen
                                    // does before it offers Heart Rate).
                                    val known = state.supportsHeartRate()
                                    HeartRateScreen(
                                        service = service,
                                        // control 0x30 first byte == 0x01; null when the buds never reported it
                                        sensorEnabled = state.controlStates[id]?.firstOrNull()
                                            ?.let { it == 0x01.toByte() },
                                        onEnableSensor = {
                                            service.aacpManager.sendControlCommand(id.value, true)
                                        },
                                        // Offered once measuring can start: a workout runs without
                                        // Health Connect and only skips saving the session.
                                        navigateToWorkout = { navigate(Screen.Workout) }.takeIf { known },
                                        airPodsKnown = known
                                    )
                                }
                            }
                        }

                    Screen.Recordings ->
                        NavEntry(screen) {
                            val service = airPodsViewModel.liveService
                            if (service == null) {
                                LiveOnlyPlaceholder(airPodsViewModel.isReady)
                            } else {
                                RecordingsScreen(service)
                            }
                        }

                    Screen.Find ->
                        NavEntry(screen) {
                            FindScreen(airPodsViewModel.liveService)
                        }

                    Screen.Diagnostics ->
                        NavEntry(screen) {
                            DiagnosticsScreen(
                                airPodsViewModel.liveService,
                                navigateToTroubleshooting = { navigate(Screen.Troubleshooting) }
                            )
                        }

                    // Settings only; the screen itself says when the build has no notification access.
                    Screen.Announce ->
                        NavEntry(screen) {
                            AnnounceSettingsScreen()
                        }

                    Screen.LiveTranslation ->
                        NavEntry(screen) {
                            val service = airPodsViewModel.liveService
                            if (service == null) {
                                LiveOnlyPlaceholder(airPodsViewModel.isReady)
                            } else {
                                LiveTranslationScreen(service)
                            }
                        }

                    Screen.Workout ->
                        NavEntry(screen) {
                            val service = airPodsViewModel.liveService
                            if (service == null) {
                                LiveOnlyPlaceholder(airPodsViewModel.isReady)
                            } else {
                                WorkoutScreen(service)
                            }
                        }

                    Screen.HearingCheck ->
                        NavEntry(screen) {
                            val service = airPodsViewModel.liveService
                            if (service == null) {
                                LiveOnlyPlaceholder(airPodsViewModel.isReady)
                            } else {
                                HearingCheckScreen(service) { low, mid, high ->
                                    // The view model's setter requires 0..100.
                                    airPodsViewModel.setCustomEq(
                                        low.coerceIn(0, 100),
                                        mid.coerceIn(0, 100),
                                        high.coerceIn(0, 100)
                                    )
                                    // "Apply as Custom EQ" also selects Custom, as on the
                                    // Equalizer screen; the values alone change nothing while
                                    // Recommended is selected.
                                    if (!airPodsViewModel.uiState.value.customEq.isEnabled()) {
                                        airPodsViewModel.setCustomEqEnabled(true)
                                    }
                                }
                            }
                        }

                    Screen.OpenSourceLicenses ->
                        NavEntry(screen) {
                            OpenSourceLicensesScreen()
                        }

                    Screen.UpdateHearingTest ->
                        NavEntry(screen) {
                            UpdateHearingTestRoute(airPodsViewModel)
                        }

                    Screen.VersionInfo ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            VersionScreen(airPodsViewModel)
                        }

                    Screen.HearingProtection ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            HearingProtectionScreen(viewModel = airPodsViewModel)
                        }

                    Screen.PrivacyPolicy ->
                        NavEntry(screen) {
                            PrivacyPolicyScreen()
                        }

                    Screen.Equalizer ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            EqualizerRoute(airPodsViewModel)
                        }

                    is Screen.LongPress ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            LongPress(
                                viewModel = airPodsViewModel,
                                name = screen.bud
                            )
                        }

                    is Screen.CallControl ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            CallControlScreen(
                                viewModel = airPodsViewModel,
                                action = screen.action,
                                onCallControlValueChanged = { flipped ->
                                    airPodsViewModel.setControlCommandValue(
                                        AACPManager.Companion.ControlCommandIdentifiers.CALL_MANAGEMENT_CONFIG,
                                        if (flipped) byteArrayOf(0x00, 0x02) else byteArrayOf(
                                            0x00,
                                            0x03
                                        )
                                    )
                                }
                            )
                        }

                    is Screen.MicrophoneSettings ->
                        NavEntry(screen) {
                            if (!airPodsViewModel.isReady) LoadingScreen()
                            MicrophoneSettingsRoute(viewModel = airPodsViewModel)
                        }

                    is Screen.ReleaseNotes ->
                        NavEntry(screen) {
                            ReleaseNotesScreen(
                                updates = updates,
                                releaseNotesShown = {
                                    if (showReleaseNotes) {
                                        navigate(Screen.AirPodsSettings)
                                        backStack.remove(screen)
                                        updatesShown()
                                    } else {
                                        backStack.removeAt(backStack.lastIndex)
                                    }
                                }
                            )
                        }
                }
            },
            transitionSpec = { forwardTransition() },
            popTransitionSpec = { backTransition() },
            // Predictive back seeks the same transition as a pop, whichever edge the swipe starts from.
            predictivePopTransitionSpec = { _ -> backTransition() },
        )
    }
}

// DESIGN motion: the horizontal slide at the standard 220ms curve plus a 90ms cross-fade, so
// the outgoing screen does not show through the incoming one for long. Not delayed: predictive
// back has to show the screen underneath from the start of the swipe.
private fun slideSpec() = tween<IntOffset>(XpodsMotion.standardMillis, easing = XpodsMotion.standardEasing)
private fun fadeSpec() = tween<Float>(90)

/** Push: the new screen slides in from the right, the old one shifts a quarter left. */
private fun forwardTransition(): ContentTransform =
    (slideInHorizontally(slideSpec()) { it } + fadeIn(fadeSpec())) togetherWith
        (slideOutHorizontally(slideSpec()) { -it / 4 } + fadeOut(fadeSpec()))

/** Pop and predictive back: the reverse of [forwardTransition]. */
private fun backTransition(): ContentTransform =
    (slideInHorizontally(slideSpec()) { -it / 4 } + fadeIn(fadeSpec())) togetherWith
        (slideOutHorizontally(slideSpec()) { it } + fadeOut(fadeSpec()))

/**
 * What a live-only screen shows without a live service: a spinner until the service is bound,
 * and a note in demo mode, which has no AirPods behind it (only Disconnect leaves it).
 */
@Composable
private fun LiveOnlyPlaceholder(ready: Boolean) {
    if (ready) {
        CenteredNote(stringResource(R.string.pro3_demo_unavailable))
    } else {
        // LoadingScreen wraps its content; centre it in the whole screen.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            LoadingScreen()
        }
    }
}

/** A short message in the middle of the screen, for a screen that cannot be used. */
@Composable
private fun CenteredNote(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
    }
}
