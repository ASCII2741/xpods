package io.github.ascii2741.xpods.presentation.navigation

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.Capability
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.BottomBarItem
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledIconButton
import io.github.ascii2741.xpods.presentation.components.StyledScaffold
import io.github.ascii2741.xpods.presentation.components.XpodsBottomBar
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsUiState
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel

/** The tabs of the root screen, in the order of the bottom bar. */
internal const val TAB_HOME = 0
internal const val TAB_AIRPODS = 1
internal const val TAB_SETTINGS = 2

/** Longest wait for the service binding before a deep link to a live-only screen is dropped. */
private const val DEEP_LINK_SERVICE_WAIT_MS = 5_000L

private const val CALL_CONTROL_KEY = "CallControl:"

/** Every screen without arguments, by the name its data object prints. */
private val SCREENS_BY_NAME: Map<String, Screen> = listOf(
    Screen.Onboarding, Screen.AirPodsSettings, Screen.Rename,
    Screen.Troubleshooting, Screen.HeadTracking, Screen.Accessibility,
    Screen.TransparencyCustomization, Screen.HearingAid, Screen.HearingAidAdjustments,
    Screen.AdaptiveStrength, Screen.CameraControl, Screen.OpenSourceLicenses,
    Screen.UpdateHearingTest, Screen.VersionInfo, Screen.HearingProtection,
    Screen.PrivacyPolicy, Screen.Equalizer, Screen.StemControls, Screen.Routines,
    Screen.MyAirPods, Screen.Insights, Screen.MicrophoneSettings, Screen.HeartRate,
    Screen.Recordings, Screen.Find, Screen.Diagnostics, Screen.Announce, Screen.LiveTranslation,
    Screen.Workout, Screen.HearingCheck, Screen.ReleaseNotes
).associateBy { it.toString() }

/** How [BackStackSaver] stores a screen: the data object's name, or a prefix and the argument. */
internal fun Screen.saveKey(): String = when (this) {
    is Screen.CallControl -> CALL_CONTROL_KEY + action
    else -> toString()
}

/** The screen [saveKey] stored as [key]; null for a name this build does not know. */
internal fun screenOf(key: String): Screen? = when {
    key.startsWith(CALL_CONTROL_KEY) -> Screen.CallControl(key.removePrefix(CALL_CONTROL_KEY))
    else -> SCREENS_BY_NAME[key]
}

/**
 * Keeps the back stack across activity recreation (rotation, dark mode, window resize) and
 * process death, so the open screen comes back with its saved state instead of the main screen
 * replacing it while that screen's work (a heart-rate measurement, say) keeps running. Screens
 * are saved by name; Screen has no generated serializers (no serialization plugin), so
 * rememberNavBackStack cannot be used.
 */
private val BackStackSaver = listSaver<SnapshotStateList<Screen>, String>(
    save = { stack -> stack.map { it.saveKey() } },
    restore = { keys -> keys.mapNotNull(::screenOf).takeIf { it.isNotEmpty() }?.toMutableStateList() }
)

/**
 * The main screen's rules for the deep-link targets that depend on the connected model: Heart
 * Rate needs a model with the sensor and the firmware version (which picks the command service);
 * Camera Remote needs stem configuration.
 */
internal fun AirPodsUiState.supportsHeartRate(): Boolean =
    capabilities.contains(Capability.HRM) && instance != null && version3.isNotBlank()

internal fun AirPodsUiState.supportsCameraRemote(): Boolean =
    capabilities.contains(Capability.STEM_CONFIG)

/** Deep-link targets that open only when the main screen would offer them. */
private val MODEL_DEPENDENT_TARGETS = setOf<Screen>(Screen.CameraControl, Screen.HeartRate)

/**
 * Whether a deep link may open [target] (one of [MODEL_DEPENDENT_TARGETS]). Waits for the service
 * binding, then applies the main screen's rule. Says why when demo mode is on or the connected
 * model lacks the feature; with no model known (AirPods not connected) the main screen it stays
 * on already says what is missing.
 */
private suspend fun modelDependentTargetAllowed(
    target: Screen,
    viewModel: AirPodsViewModel,
    context: Context
): Boolean {
    val ready = withTimeoutOrNull(DEEP_LINK_SERVICE_WAIT_MS) {
        snapshotFlow { viewModel.isReady }.first { it }
    } != null
    if (!ready) return false
    if (viewModel.liveService == null) {
        // Demo mode: no AirPods to talk to, and no live service for these screens.
        Toast.makeText(context, R.string.pro3_demo_unavailable, Toast.LENGTH_SHORT).show()
        return false
    }
    val state = viewModel.uiState.value
    val heartRate = target == Screen.HeartRate
    if (heartRate && state.supportsHeartRate() || !heartRate && state.supportsCameraRemote()) return true
    val modelLacksFeature = state.instance != null &&
        !state.capabilities.contains(if (heartRate) Capability.HRM else Capability.STEM_CONFIG)
    if (modelLacksFeature) {
        Toast.makeText(context, R.string.pro3_not_on_these_airpods, Toast.LENGTH_SHORT).show()
    }
    return false
}

/**
 * [openScreen] is the MainActivity EXTRA_OPEN_SCREEN deep link ("camera", "heart_rate", "find"
 * or "privacy"), from a Quick Settings tile, a launcher shortcut or a notification. It is ignored
 * while onboarding is shown, and [onOpenScreenHandled] runs once it has been looked at, opened or
 * not.
 */
@Composable
fun NavigationRoot(
    showReleaseNotes: Boolean = false,
    updatesShown: () -> Unit = {},
    showOnboarding: Boolean = false,
    onboardingComplete: () -> Unit = {},
    airPodsViewModel: AirPodsViewModel,
    openScreen: String? = null,
    onOpenScreenHandled: () -> Unit = {}
) {
    val backStack = rememberSaveable(saver = BackStackSaver) {
        when {
            showOnboarding -> mutableStateListOf<Screen>(Screen.Onboarding)
            // On top of the root screen, so that Back goes there instead of leaving the app.
            showReleaseNotes -> mutableStateListOf<Screen>(Screen.AirPodsSettings, Screen.ReleaseNotes)
            else -> mutableStateListOf<Screen>(Screen.AirPodsSettings)
        }
    }

    val context = LocalContext.current
    val currentOnOpenScreenHandled by rememberUpdatedState(onOpenScreenHandled)
    LaunchedEffect(openScreen) {
        if (openScreen == null) return@LaunchedEffect
        val target: Screen? = when (openScreen) {
            "camera" -> Screen.CameraControl
            // Live heart rate is off in the Play build; the main screen says so instead.
            "heart_rate" -> Screen.HeartRate.takeIf { BuildConfig.FEATURE_HEART_RATE }
            "find" -> Screen.Find
            "privacy" -> Screen.PrivacyPolicy
            else -> null
        }
        if (target != null && backStack.lastOrNull() != target &&
            backStack.firstOrNull() != Screen.Onboarding
        ) {
            // Tiles and launcher shortcuts are offered whatever AirPods are paired. A cancelled
            // wait (a newer deep link arrived) leaves the request to the newer one.
            val allowed = target !in MODEL_DEPENDENT_TARGETS ||
                modelDependentTargetAllowed(target, airPodsViewModel, context)
            // The check above may have waited; the screen may be open by now.
            if (allowed && backStack.lastOrNull() != target) backStack.add(target)
        }
        currentOnOpenScreenHandled()
    }

    val currentScreen = backStack.last()
    val tabsShown = backStack.size == 1 && currentScreen == Screen.AirPodsSettings
    var tab by rememberSaveable { mutableIntStateOf(TAB_HOME) }
    // Back leaves the app from Home only; from another tab it goes to Home first.
    BackHandler(enabled = tabsShown && tab != TAB_HOME) { tab = TAB_HOME }

    val state by airPodsViewModel.uiState.collectAsState()

    val title = when (currentScreen) {
        Screen.Onboarding -> ""
        Screen.AirPodsSettings -> when (tab) {
            TAB_HOME -> if (state.isLocallyConnected) state.deviceName else stringResource(R.string.app_name)
            TAB_AIRPODS -> stringResource(R.string.tab_airpods)
            else -> stringResource(R.string.settings)
        }
        Screen.Accessibility -> stringResource(R.string.accessibility)
        Screen.AdaptiveStrength -> stringResource(R.string.customize_adaptive_audio)
        Screen.CameraControl -> stringResource(R.string.camera_control)
        Screen.Equalizer -> stringResource(R.string.equalizer)
        Screen.HeadTracking -> stringResource(R.string.head_gestures)
        Screen.HearingAid -> stringResource(R.string.hearing_aid)
        Screen.HearingAidAdjustments -> stringResource(R.string.adjustments)
        Screen.HearingProtection -> stringResource(R.string.hearing_protection)
        Screen.Insights -> stringResource(R.string.insights_title)
        Screen.MyAirPods -> stringResource(R.string.my_airpods_title)
        Screen.OpenSourceLicenses -> stringResource(R.string.open_source_licenses)
        Screen.PrivacyPolicy -> stringResource(R.string.privacy_policy_title)
        Screen.Rename -> stringResource(R.string.name)
        Screen.Routines -> stringResource(R.string.routines_title)
        Screen.StemControls -> stringResource(R.string.stem_controls_title)
        Screen.TransparencyCustomization -> stringResource(R.string.customize_transparency_mode)
        Screen.Troubleshooting -> stringResource(R.string.troubleshooting)
        Screen.UpdateHearingTest -> stringResource(R.string.update_hearing_test)
        Screen.VersionInfo -> stringResource(R.string.version)
        is Screen.CallControl -> currentScreen.action
        Screen.MicrophoneSettings -> stringResource(R.string.microphone_mode)
        Screen.HeartRate -> stringResource(R.string.pro3_heart_rate)
        Screen.Recordings -> stringResource(R.string.pro3_recordings)
        Screen.Find -> stringResource(R.string.pro3_find)
        Screen.Diagnostics -> stringResource(R.string.pro3_diagnostics)
        Screen.Announce -> stringResource(R.string.pro3_announce)
        Screen.LiveTranslation -> stringResource(R.string.pro3_live_translation)
        Screen.Workout -> stringResource(R.string.pro3_workout)
        Screen.HearingCheck -> stringResource(R.string.pro3_hearing_check)
        Screen.ReleaseNotes -> ""
    }

    // is this a bad idea? probably. I can't think of a better way without having to pass around a shouldShowBackButton to each screen to pass to each scaffold
    val actionButtons: List<@Composable () -> Unit> = when (currentScreen) {
        Screen.HeadTracking -> listOf<@Composable () -> Unit>(
            {
                val active = state.headTrackingActive
                StyledIconButton(
                    onClick = {
                        if (!active) {
                            airPodsViewModel.startHeadTracking()
                            Log.d("HeadTrackingScreen", "Head tracking started")
                        } else {
                            airPodsViewModel.stopHeadTracking()
                            Log.d("HeadTrackingScreen", "Head tracking stopped")
                        }
                    },
                    icon = if (active) XpodsIcons.Pause else XpodsIcons.Play,
                    // Live state gets the gradient; the icon and its label say the state as well.
                    materialButtonStyle = if (active) MaterialButtonStyle.Filled else MaterialButtonStyle.Tonal,
                    contentDescription = stringResource(
                        if (active) R.string.head_tracking_stop else R.string.head_tracking_start
                    )
                )
            }
        )
        else -> emptyList()
    }

    StyledScaffold(
        visible = currentScreen.showTopBar,
        title = title,
        showBackButton = backStack.size > 1,
        onNavigateBack = { backStack.removeAt(backStack.lastIndex) },
        actionButtons = actionButtons,
        wordmark = tabsShown && tab == TAB_HOME,
        bottomBar = {
            if (tabsShown) {
                XpodsBottomBar(
                    items = listOf(
                        BottomBarItem(XpodsIcons.Home, stringResource(R.string.tab_home)),
                        BottomBarItem(XpodsIcons.Ear, stringResource(R.string.tab_airpods)),
                        BottomBarItem(XpodsIcons.Settings, stringResource(R.string.settings))
                    ),
                    selected = tab,
                    onSelect = { tab = it }
                )
            }
        }
    ) {
        AppNavGraph(
            tab = tab,
            updatesShown = updatesShown,
            showOnboarding = showOnboarding,
            onboardingComplete = onboardingComplete,
            backStack = backStack,
            airPodsViewModel = airPodsViewModel,
        )
    }
}
