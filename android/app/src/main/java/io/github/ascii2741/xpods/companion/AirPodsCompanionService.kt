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

package io.github.ascii2741.xpods.companion

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import io.github.ascii2741.xpods.services.AirPodsService

/**
 * Bound by Android while associated AirPods ([CompanionLink]) are connected or nearby, also when
 * the Xpods process had been killed. Starts [AirPodsService], which connects to the AirPods.
 * A companion app may start a foreground service from the background.
 *
 * Android reports the AirPods when their Bluetooth link comes up, before media audio connects.
 * AirPodsService connects at start only when media audio is already up; otherwise it waits for
 * the link-up broadcast, which has been sent by then. So the start waits for media audio, for at
 * most [MAX_AUDIO_WAIT_MS], and then goes ahead in any case.
 */
class AirPodsCompanionService : CompanionDeviceService() {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingStart: Runnable? = null

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        when (event.event) {
            DevicePresenceEvent.EVENT_BT_CONNECTED,
            DevicePresenceEvent.EVENT_BLE_APPEARED -> onAirPodsPresent("event ${event.event}")
        }
    }

    /** Android 13 to 15, and associations observed by address. Android 16+ calls [onDevicePresenceEvent]. */
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        onAirPodsPresent("appeared")
    }

    override fun onDestroy() {
        // Unbound while still waiting for media audio: start now rather than not at all.
        pendingStart?.let {
            handler.removeCallbacks(it)
            pendingStart = null
            startAirPodsService()
        }
        super.onDestroy()
    }

    private fun onAirPodsPresent(cause: String) {
        if (!mayStartService()) {
            Log.i(TAG, "AirPods present ($cause); not started before onboarding and the Bluetooth permission")
            return
        }
        // Both callbacks may arrive for one appearance; one wait is enough.
        if (pendingStart != null) return
        if (mediaAudioConnected()) {
            Log.i(TAG, "AirPods present ($cause); starting the service")
            startAirPodsService()
            return
        }
        Log.i(TAG, "AirPods present ($cause); waiting for media audio")
        val since = SystemClock.elapsedRealtime()
        val poll = object : Runnable {
            override fun run() {
                if (mediaAudioConnected() || SystemClock.elapsedRealtime() - since >= MAX_AUDIO_WAIT_MS) {
                    pendingStart = null
                    startAirPodsService()
                } else {
                    handler.postDelayed(this, POLL_MS)
                }
            }
        }
        pendingStart = poll
        handler.postDelayed(poll, POLL_MS)
    }

    /** As BootReceiver: a foreground service that cannot reach Bluetooth would crash on start. */
    private fun mayStartService(): Boolean {
        val onboarded = getSharedPreferences("settings", MODE_PRIVATE).getBoolean("onboarding_complete", false)
        return onboarded &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    /** Any A2DP connection, as AirPodsService checks at start. Unknown counts as connected (no wait). */
    @SuppressLint("MissingPermission") // checked in mayStartService
    private fun mediaAudioConnected(): Boolean = try {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        adapter == null || adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
    } catch (e: Exception) {
        true
    }

    private fun startAirPodsService() {
        try {
            startForegroundService(Intent(this, AirPodsService::class.java))
        } catch (e: Exception) {
            Log.w(TAG, "Service not started: ${e.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "AirPodsCompanion"
        const val POLL_MS = 500L
        const val MAX_AUDIO_WAIT_MS = 8_000L
    }
}
