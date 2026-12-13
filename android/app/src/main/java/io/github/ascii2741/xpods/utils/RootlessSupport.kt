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

package io.github.ascii2741.xpods.utils

import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit

fun isSupported(sharedPreferences: SharedPreferences): Boolean {
    if (Build.VERSION.SDK_INT >= 37) return true

    val isBypassFlagActive = sharedPreferences.getBoolean("bypass_device_check.v2", false)
    if (isBypassFlagActive) return true

    val isPixel = Build.MANUFACTURER.lowercase() == "google"
    val isOppoFamily = Build.MANUFACTURER.lowercase() in listOf("oneplus", "oppo", "realme")

    if (isPixel && Build.VERSION.SDK_INT == 36) {
        return Build.ID.startsWith("CP1A")
    } else if (isOppoFamily) {
        return Build.VERSION.SDK_INT >= 36
    }
    return false
}

fun bypassDeviceCheck(sharedPreferences: SharedPreferences) {
    sharedPreferences.edit{ putBoolean("bypass_device_check.v2", true) }
}

fun removeDeviceCheckBypass(sharedPreferences: SharedPreferences) {
    sharedPreferences.edit{ putBoolean("bypass_device_check.v2", false) }
}
