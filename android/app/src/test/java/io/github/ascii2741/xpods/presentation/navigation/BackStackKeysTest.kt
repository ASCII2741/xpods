/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2026 notice.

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

package io.github.ascii2741.xpods.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackStackKeysTest {
    @Test
    fun everyScreenComesBackFromItsKey() {
        val screens = listOf(
            Screen.Onboarding, Screen.AirPodsSettings, Screen.Rename,
            Screen.Troubleshooting, Screen.HeadTracking, Screen.Accessibility,
            Screen.TransparencyCustomization, Screen.HearingAid, Screen.HearingAidAdjustments,
            Screen.AdaptiveStrength, Screen.CameraControl, Screen.OpenSourceLicenses,
            Screen.UpdateHearingTest, Screen.VersionInfo, Screen.HearingProtection,
            Screen.PrivacyPolicy,
            Screen.Equalizer, Screen.StemControls, Screen.Routines, Screen.MyAirPods, Screen.Insights,
            Screen.MicrophoneSettings, Screen.HeartRate, Screen.Recordings,
            Screen.Find, Screen.Diagnostics, Screen.Announce, Screen.LiveTranslation, Screen.Workout,
            Screen.HearingCheck, Screen.ReleaseNotes,
            Screen.CallControl("Press Once"), Screen.CallControl("")
        )
        for (screen in screens) {
            assertEquals(screen, screenOf(screen.saveKey()))
        }
    }

    @Test
    fun unknownKeysAreDropped() {
        assertNull(screenOf("NoSuchScreen"))
        assertNull(screenOf(""))
        // Saved by an older version that still had these screens.
        assertNull(screenOf("LongPress:Left"))
        assertNull(screenOf("AppSettings"))
    }
}
