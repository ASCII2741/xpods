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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.ControlCommandIdentifiers
import io.github.ascii2741.xpods.data.AirPodsNotifications
import io.github.ascii2741.xpods.data.Capability
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.services.ServiceManager

/**
 * Quick Settings switch for Conversation Awareness (control 0x28). It shows the value the AirPods
 * last reported and flips it on tap. It is unavailable while the AirPods are not connected and
 * for a model without the feature.
 */
class ConversationAwarenessTileService : TileService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var listening = false
    private var receiverRegistered = false
    private var attachedManager: AACPManager? = null

    private val controlListener = object : AACPManager.ControlCommandListener {
        override fun onControlCommandReceived(controlCommand: AACPManager.ControlCommand) {
            // Runs on the socket reader thread or on the sender's thread.
            mainHandler.post { if (listening) updateTile() }
        }
    }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!listening) return
            // The service may have been (re)created since the tile started listening.
            attach()
            updateTile()
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        listening = true
        registerStateReceiver()
        attach()
        updateTile()
    }

    override fun onStopListening() {
        stopObserving()
        super.onStopListening()
    }

    override fun onDestroy() {
        // Normally done in onStopListening already; covers an unbind without it.
        stopObserving()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val service = liveService()
        if (service == null || !isSupported(service)) {
            updateTile()
            return
        }
        // After a start from the background Android ignores the app's volume changes until a tap starts the service.
        // Only while connected: without the Bluetooth permission such a start would end the app.
        runCatching { startForegroundService(Intent(this, AirPodsService::class.java)) }
        val enabled = reportedValue(service) == ENABLED
        val sent = try {
            service.aacpManager.sendControlCommand(
                ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG.value,
                !enabled
            )
        } catch (e: Exception) {
            Log.w(TAG, "Conversation Awareness change failed: ${e.javaClass.simpleName}")
            false
        }
        if (!sent) Log.w(TAG, "Conversation Awareness change not sent")
        // AACPManager stores the new value before sending and restores it when the send fails.
        updateTile()
    }

    private fun stopObserving() {
        listening = false
        detach()
        unregisterStateReceiver()
        mainHandler.removeCallbacksAndMessages(null)
    }

    /** Follows control 0x28 on the current service's AACP manager. */
    private fun attach() {
        val manager = runCatching { ServiceManager.getService()?.aacpManager }.getOrNull()
        if (manager === attachedManager) return
        detach()
        manager?.registerControlCommandListener(
            ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG,
            controlListener
        )
        attachedManager = manager
    }

    private fun detach() {
        attachedManager?.unregisterControlCommandListener(
            ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG,
            controlListener
        )
        attachedManager = null
    }

    /** The running service while its AACP socket is up, else null. */
    private fun liveService(): AirPodsService? =
        ServiceManager.getService()?.takeIf { it.connected.value }

    /** False only for an identified model without the feature; an unknown model keeps the tile. */
    private fun isSupported(service: AirPodsService): Boolean =
        service.airpodsInstance?.model?.capabilities
            ?.contains(Capability.CONVERSATION_AWARENESS) ?: true

    /** First byte of control 0x28 as last reported or sent, or null when unknown. */
    private fun reportedValue(service: AirPodsService): Byte? = runCatching {
        service.aacpManager
            .getControlCommandStatus(ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG)
            ?.value?.firstOrNull()
    }.getOrNull()

    private fun updateTile() {
        val tile = qsTile ?: return
        val service = liveService()
        tile.label = getString(R.string.tile_conversation_awareness)
        tile.icon = Icon.createWithResource(this, R.drawable.conversational_awareness)
        when {
            service == null -> showUnavailable(tile, R.string.tile_disconnected)
            !isSupported(service) -> showUnavailable(tile, R.string.tile_not_supported)
            else -> {
                // Unknown counts as off, so the first tap turns the feature on.
                tile.state = if (reportedValue(service) == ENABLED) {
                    Tile.STATE_ACTIVE
                } else {
                    Tile.STATE_INACTIVE
                }
                // No subtitle: the system shows the on or off state.
                tile.subtitle = null
            }
        }
        try {
            tile.updateTile()
        } catch (e: Exception) {
            Log.w(TAG, "Tile update failed: ${e.javaClass.simpleName}")
        }
    }

    private fun showUnavailable(tile: Tile, reason: Int) {
        tile.state = Tile.STATE_UNAVAILABLE
        tile.subtitle = getString(reason)
    }

    private fun registerStateReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AirPodsNotifications.AIRPODS_CONNECTED)
            addAction(AirPodsNotifications.AIRPODS_DISCONNECTED)
            // Sent once the model is known, which decides isSupported.
            addAction(AirPodsNotifications.AIRPODS_INFORMATION_UPDATED)
        }
        try {
            // Only AirPodsService sends these actions, always with setPackage.
            registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Receiver registration failed: ${e.javaClass.simpleName}")
        }
    }

    private fun unregisterStateReceiver() {
        if (!receiverRegistered) return
        receiverRegistered = false
        try {
            unregisterReceiver(stateReceiver)
        } catch (_: IllegalArgumentException) {
            Log.w(TAG, "Receiver was not registered")
        }
    }

    private companion object {
        const val TAG = "CATileService"
        const val ENABLED: Byte = 0x01
    }
}
