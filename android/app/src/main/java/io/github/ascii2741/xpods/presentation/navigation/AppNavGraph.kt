package io.github.ascii2741.xpods.presentation.navigation

import android.content.Context
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.data.AirPodsModels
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
import io.github.ascii2741.xpods.presentation.screens.InsightsRoute
import io.github.ascii2741.xpods.presentation.screens.LiveTranslationScreen
import io.github.ascii2741.xpods.presentation.screens.LoadingScreen
import io.github.ascii2741.xpods.presentation.screens.MicrophoneSettingsRoute
import io.github.ascii2741.xpods.presentation.screens.MyAirPodsScreen
import io.github.ascii2741.xpods.presentation.screens.OpenSourceLicensesScreen
import io.github.ascii2741.xpods.presentation.screens.PrivacyPolicyScreen
import io.github.ascii2741.xpods.presentation.screens.RecordingsScreen
import io.github.ascii2741.xpods.presentation.screens.ReleaseNotesScreen
import io.github.ascii2741.xpods.presentation.screens.RenameScreen
import io.github.ascii2741.xpods.presentation.screens.RoutinesScreen
import io.github.ascii2741.xpods.presentation.screens.StemControlsScreen
import io.github.ascii2741.xpods.presentation.screens.TransparencySettingsScreen
import io.github.ascii2741.xpods.presentation.screens.TroubleshootingScreen
import io.github.ascii2741.xpods.presentation.screens.UpdateHearingTestRoute
import io.github.ascii2741.xpods.presentation.screens.VersionScreen
import io.github.ascii2741.xpods.presentation.screens.WorkoutScreen
import io.github.ascii2741.xpods.presentation.screens.onboarding.OnboardingScreen
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.presentation.viewmodel.AppSettingsViewModel
import io.github.ascii2741.xpods.presentation.viewmodel.demoState
import io.github.ascii2741.xpods.services.KnownPair
import io.github.ascii2741.xpods.services.pairHostOf
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/** [tab] is the tab the root screen shows, one of the TAB constants. */
@Composable
fun AppNavGraph(
    tab: Int,
    updatesShown: () -> Unit = {},
    showOnboarding: Boolean = false,
    onboardingComplete: () -> Unit = {},
    backStack: SnapshotStateList<Screen>,
    airPodsViewModel: AirPodsViewModel,
) {
    val navigate: (Screen) -> Unit = { screen ->
        backStack.add(screen)
    }
    // NavDisplay builds an entry once for a back stack, so the root entry reads the tab as state.
    val currentTab by rememberUpdatedState(tab)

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
                                // Once only: a second tap while the screen slides away must not add
                                // another root screen, because the tabs show only with one on the stack.
                                if (backStack.remove(screen)) {
                                    onboardingComplete()
                                    navigate(Screen.AirPodsSettings)
                                }
                            }
                        }
                    Screen.AirPodsSettings ->
                        NavEntry(screen) {
                            RootTabs(currentTab, airPodsViewModel, navigate)
                        }

                    Screen.Rename ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { RenameScreen(airPodsViewModel) }
                        }

                    Screen.Troubleshooting ->
                        NavEntry(screen) {
                            TroubleshootingScreen()
                        }

                    Screen.HeadTracking ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { HeadTrackingScreen(airPodsViewModel) }
                        }

                    Screen.Accessibility ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) {
                                AccessibilitySettingsScreen(
                                    viewModel = airPodsViewModel,
                                    navigateToTransparencyCustomization = { navigate(Screen.TransparencyCustomization) }
                                )
                            }
                        }

                    Screen.TransparencyCustomization ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { TransparencySettingsScreen(airPodsViewModel) }
                        }

                    Screen.HearingAid ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) {
                                HearingAidScreen(
                                    viewModel = airPodsViewModel,
                                    onNavigateHearingAidAdjustments = { navigate(Screen.HearingAidAdjustments) },
                                    onNavigateHearingTest = { navigate(Screen.UpdateHearingTest) },
                                )
                            }
                        }

                    Screen.HearingAidAdjustments ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { HearingAidAdjustmentsScreen(airPodsViewModel) }
                        }

                    Screen.AdaptiveStrength ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { AdaptiveStrengthScreen(airPodsViewModel) }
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
                            WhenReady(airPodsViewModel.isReady) { VersionScreen(airPodsViewModel) }
                        }

                    Screen.HearingProtection ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { HearingProtectionScreen(viewModel = airPodsViewModel) }
                        }

                    Screen.PrivacyPolicy ->
                        NavEntry(screen) {
                            PrivacyPolicyScreen()
                        }

                    Screen.Equalizer ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { EqualizerRoute(airPodsViewModel) }
                        }

                    Screen.StemControls ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) {
                                val state by airPodsViewModel.uiState.collectAsState()
                                StemControlsScreen(
                                    actions = state.stemActions,
                                    onActionChange = airPodsViewModel::setStemAction,
                                    conversationAwareness = Capability.CONVERSATION_AWARENESS in state.capabilities,
                                    cycleModes = airPodsViewModel.listeningModeConfigs(state),
                                    offAllowed = state.offModeAllowed,
                                    adaptive = Capability.ADAPTIVE_AUDIO in state.capabilities,
                                    onToggleCycleMode = airPodsViewModel::toggleListeningMode
                                )
                            }
                        }

                    Screen.Routines ->
                        NavEntry(screen) {
                            RoutinesRoute(airPodsViewModel)
                        }

                    Screen.MyAirPods ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { MyAirPodsRoute(airPodsViewModel) }
                        }

                    Screen.Insights ->
                        NavEntry(screen) {
                            val state by airPodsViewModel.uiState.collectAsState()
                            InsightsRoute(if (state.isLocallyConnected) state.battery else emptyList())
                        }

                    is Screen.CallControl ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) {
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
                        }

                    is Screen.MicrophoneSettings ->
                        NavEntry(screen) {
                            WhenReady(airPodsViewModel.isReady) { MicrophoneSettingsRoute(viewModel = airPodsViewModel) }
                        }

                    is Screen.ReleaseNotes ->
                        NavEntry(screen) {
                            // Seen now, whichever way the user leaves it.
                            LaunchedEffect(Unit) { updatesShown() }
                            ReleaseNotesScreen(
                                updates = updates,
                                releaseNotesShown = { backStack.remove(screen) }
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

/** The root screen: Home, the AirPods settings or the app's own settings, whichever [tab] is. */
@Composable
private fun RootTabs(tab: Int, airPodsViewModel: AirPodsViewModel, navigate: (Screen) -> Unit) {
    // Keeps the scroll position of the tabs that are not shown.
    val tabStates = rememberSaveableStateHolder()
    Crossfade(targetState = tab, label = "tab") { shownTab ->
        tabStates.SaveableStateProvider(shownTab) {
            if (shownTab == TAB_SETTINGS) {
                // The app's own settings do not need the service.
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
            } else {
                WhenReady(airPodsViewModel.isReady) {
                    AirPodsSettingsRoute(
                        viewModel = airPodsViewModel,
                        tab = shownTab,
                        navigateToRename = { navigate(Screen.Rename) },
                        navigateToHearingProtection = { navigate(Screen.HearingProtection) },
                        navigateToHearingAid = { navigate(Screen.HearingAid) },
                        navigateToStemControls = { navigate(Screen.StemControls) },
                        navigateToAdaptiveStrength = { navigate(Screen.AdaptiveStrength) },
                        navigateToEqualizer = { navigate(Screen.Equalizer) },
                        navigateToHeadTracking = { navigate(Screen.HeadTracking) },
                        navigateToAccessibility = { navigate(Screen.Accessibility) },
                        navigateToVersion = { navigate(Screen.VersionInfo) },
                        navigateToTroubleshooting = { navigate(Screen.Troubleshooting) },
                        navigateToCallControlScreen = { navigate(Screen.CallControl(it)) },
                        navigateToMicrophoneSettings = { navigate(Screen.MicrophoneSettings) },
                        navigateToMyAirPods = { navigate(Screen.MyAirPods) },
                        navigateToRoutines = { navigate(Screen.Routines) },
                        navigateToInsights = { navigate(Screen.Insights) },
                        navigateToCameraControl = { navigate(Screen.CameraControl) },
                        navigateToHeartRate = { navigate(Screen.HeartRate) },
                        navigateToRecordings = { navigate(Screen.Recordings) },
                        navigateToFind = { navigate(Screen.Find) },
                        navigateToLiveTranslation = { navigate(Screen.LiveTranslation) },
                        navigateToHearingCheck = { navigate(Screen.HearingCheck) },
                    )
                }
            }
        }
    }
}

/** [RoutinesScreen] with what the connected AirPods can do, or else what the last ones could. */
@Composable
private fun RoutinesRoute(viewModel: AirPodsViewModel) {
    val state by viewModel.uiState.collectAsState()
    val savedModel = LocalContext.current.getSharedPreferences("settings", Context.MODE_PRIVATE)
        .getString("airpods_model_number", null)
    val capabilities = when {
        // Not before the AirPods have sent their model.
        state.isLocallyConnected && state.instance != null -> state.capabilities
        // No AirPods known yet: offer everything.
        savedModel.isNullOrBlank() -> Capability.entries.toSet()
        else -> AirPodsModels.resolve(savedModel).capabilities
    }
    RoutinesScreen(
        availableModes = if (Capability.LISTENING_MODE !in capabilities) emptyList() else listOfNotNull(
            3,
            4.takeIf { Capability.ADAPTIVE_AUDIO in capabilities },
            2,
            1.takeIf { state.offModeAllowed }
        ),
        conversationAwareness = Capability.CONVERSATION_AWARENESS in capabilities
    )
}

/** [MyAirPodsScreen] with the pairs the service knows; in demo mode the demo pair. */
@Composable
private fun MyAirPodsRoute(viewModel: AirPodsViewModel) {
    val service = viewModel.liveService
    if (service == null) {
        val demoPair = KnownPair(
            id = "",
            name = demoState.deviceName,
            modelNumber = demoState.actualModel,
            active = true,
            connected = true,
            linked = true,
            lastSeen = null
        )
        MyAirPodsScreen(listOf(demoPair), now = System.currentTimeMillis(), onUse = null)
        return
    }

    val host = pairHostOf(service)
    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner) {
        // Every second while visible: Bluetooth and the links of the pairs that are not in use change
        // without an event here.
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1.seconds)
            }
        }
    }
    val pairs = remember(host, now) { host?.knownPairs().orEmpty() }
    MyAirPodsScreen(
        pairs = pairs,
        now = now,
        onUse = {
            host?.usePair(it)
            now = System.currentTimeMillis()
        }
    )
}

/** [content] once the service is bound, and a spinner in the middle of the screen until then. */
@Composable
private fun WhenReady(ready: Boolean, content: @Composable () -> Unit) {
    if (ready) {
        content()
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingScreen() }
    }
}

/**
 * What a live-only screen shows without a live service: a spinner until the service is bound,
 * and a note in demo mode, which has no AirPods behind it (only Disconnect leaves it).
 */
@Composable
private fun LiveOnlyPlaceholder(ready: Boolean) {
    WhenReady(ready) { CenteredNote(stringResource(R.string.pro3_demo_unavailable)) }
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
