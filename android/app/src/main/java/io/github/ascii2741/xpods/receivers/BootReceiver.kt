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

@file:OptIn(ExperimentalEncodingApi::class)

package io.github.ascii2741.xpods.receivers

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import kotlin.io.encoding.ExperimentalEncodingApi
import io.github.ascii2741.xpods.services.AirPodsService

class BootReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                // A foreground service that cannot reach Bluetooth would crash on start; wait for
                // onboarding, which asks for the permission and starts the service itself.
                val onboarded = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                    .getBoolean("onboarding_complete", false)
                if (!onboarded) return
                if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
                try {
                    context.startForegroundService(Intent(context, AirPodsService::class.java))
                } catch (e: Exception) {
                    Log.w("BootReceiver", "Service not started: ${e.javaClass.simpleName}")
                }
            }
        }
    }
}
