package io.github.ascii2741.xpods.presentation.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Screen: NavKey {
    val showTopBar: Boolean
        get() = true

    @Serializable
    data object Onboarding: Screen {
        override val showTopBar: Boolean = false
    }

    @Serializable
    data object AirPodsSettings: Screen

    @Serializable
    data object Rename: Screen

    @Serializable
    data object Troubleshooting: Screen

    @Serializable
    data object HeadTracking: Screen

    @Serializable
    data object Accessibility: Screen

    @Serializable
    data object TransparencyCustomization: Screen

    @Serializable
    data object HearingAid: Screen

    @Serializable
    data object HearingAidAdjustments: Screen

    @Serializable
    data object AdaptiveStrength: Screen

    @Serializable
    data object CameraControl: Screen

    @Serializable
    data object OpenSourceLicenses: Screen

    @Serializable
    data object UpdateHearingTest: Screen

    @Serializable
    data object VersionInfo: Screen

    @Serializable
    data object HearingProtection: Screen

    @Serializable
    data object PrivacyPolicy: Screen

    @Serializable
    data object Equalizer: Screen

    @Serializable
    data object StemControls: Screen

    @Serializable
    data object Routines: Screen

    @Serializable
    data object MyAirPods: Screen

    @Serializable
    data object Insights: Screen

    @Serializable
    data class CallControl(
        val action: String
    ): Screen

    @Serializable
    data object MicrophoneSettings: Screen

    @Serializable
    data object HeartRate: Screen

    @Serializable
    data object Recordings: Screen

    @Serializable
    data object Find: Screen

    @Serializable
    data object Diagnostics: Screen

    @Serializable
    data object Announce: Screen

    @Serializable
    data object LiveTranslation: Screen

    @Serializable
    data object Workout: Screen

    @Serializable
    data object HearingCheck: Screen

    @Serializable
    data object ReleaseNotes: Screen {
        override val showTopBar: Boolean = false
    }
}
