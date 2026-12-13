/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors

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

import android.content.Context
import android.content.pm.PackageManager
import io.github.ascii2741.xpods.BuildConfig
import java.io.File

/** Decides which developer-only and root-only parts of the UI a user sees. */
object PublishGates {
    /** Build and device details meant for the developer: debug builds only. */
    val showDeveloperDetails: Boolean get() = BuildConfig.DEBUG

    fun xposedAvailable(): Boolean = XposedState.isAvailable

    /** True when the root module has granted the system-only Bluetooth permission. */
    fun hasPrivilegedBluetooth(c: Context): Boolean =
        c.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED

    /** True when an `su` binary exists. Only checks files; never runs su, so no root prompt appears. */
    fun suBinaryPresent(): Boolean = suPresent

    fun rootFeaturesAvailable(c: Context): Boolean =
        xposedAvailable() || hasPrivilegedBluetooth(c) || suBinaryPresent()

    // Checked once per process: composables ask often, and root is not installed while the app runs.
    private val suPresent: Boolean by lazy {
        val pathDirs = System.getenv("PATH").orEmpty().split(':')
        (pathDirs + listOf("/system/bin", "/system/xbin", "/sbin", "/debug_ramdisk"))
            .filter { it.isNotBlank() }
            .distinct()
            .any { File(it, "su").exists() }
    }
}
