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

package io.github.ascii2741.xpods.services.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.AirPodsNotifications
import io.github.ascii2741.xpods.services.ServiceManager

/** MainActivity intent extra naming the screen to open: "camera", "heart_rate" or "find". */
const val EXTRA_OPEN_SCREEN = "io.github.ascii2741.xpods.OPEN_SCREEN"

/**
 * Quick Settings action that opens the in-app camera, where a stem press takes the photo.
 * The camera also has an on-screen shutter, so the tile stays usable while the AirPods are away;
 * the subtitle says whether they are connected. Works without the main service running.
 */
class CameraTileService : TileService() {

    private var listening = false
    private var receiverRegistered = false

    private val connectionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (listening) updateTile()
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        listening = true
        registerConnectionReceiver()
        updateTile()
    }

    override fun onStopListening() {
        listening = false
        unregisterConnectionReceiver()
        super.onStopListening()
    }

    override fun onDestroy() {
        // Normally done in onStopListening already; covers an unbind without it.
        listening = false
        unregisterConnectionReceiver()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_SCREEN, SCREEN_CAMERA)
        if (isLocked) unlockAndRun { openActivity(intent) } else openActivity(intent)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openActivity(intent: Intent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // A request code of its own: with FLAG_UPDATE_CURRENT a shared code would rewrite the
                // extras of the service notification's PendingIntent, which also opens MainActivity.
                startActivityAndCollapse(
                    PendingIntent.getActivity(
                        this,
                        REQUEST_OPEN_CAMERA,
                        intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            } else {
                // The PendingIntent overload exists only from API 34; the foss build runs on API 33.
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't open the camera screen: ${e.javaClass.simpleName}")
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val connected = ServiceManager.getService()?.connected?.value == true
        // An action rather than a switch, so it never shows as on.
        tile.state = Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_camera)
        tile.subtitle = if (connected) deviceName() else getString(R.string.tile_disconnected)
        tile.icon = Icon.createWithResource(this, R.drawable.airpods)
        try {
            tile.updateTile()
        } catch (e: Exception) {
            Log.w(TAG, "Tile update failed: ${e.javaClass.simpleName}")
        }
    }

    private fun deviceName(): String =
        getSharedPreferences("settings", MODE_PRIVATE).getString("name", null)
            ?.takeIf { it.isNotBlank() } ?: "AirPods"

    private fun registerConnectionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AirPodsNotifications.AIRPODS_CONNECTED)
            addAction(AirPodsNotifications.AIRPODS_DISCONNECTED)
        }
        try {
            // Only AirPodsService sends these actions, always with setPackage.
            registerReceiver(connectionReceiver, filter, RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Receiver registration failed: ${e.javaClass.simpleName}")
        }
    }

    private fun unregisterConnectionReceiver() {
        if (!receiverRegistered) return
        receiverRegistered = false
        try {
            unregisterReceiver(connectionReceiver)
        } catch (_: IllegalArgumentException) {
            Log.w(TAG, "Receiver was not registered")
        }
    }

    private companion object {
        const val TAG = "CameraTileService"
        const val SCREEN_CAMERA = "camera"

        /** "CAM" in ASCII. Must differ from every other PendingIntent request code for MainActivity. */
        const val REQUEST_OPEN_CAMERA = 0x43414D
    }
}
