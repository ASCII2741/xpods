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

import android.app.Activity
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.annotation.RequiresApi

/**
 * Optional Companion Device Manager association with the saved AirPods.
 *
 * While associated, Android binds [AirPodsCompanionService] when the AirPods connect, so
 * Xpods starts even after its process was killed, and the app may set the Bluetooth alias
 * after a rename. The user can remove the association here or in Android settings.
 * Bluetooth addresses and exception messages (which can contain them) are never logged.
 */
object CompanionLink {
    private const val TAG = "CompanionLink"

    /** onFailure reasons of Android's dialog when the user declined or closed it. */
    private val USER_DECLINED = setOf("user_rejected", "canceled")

    /** Android's own reasons are short codes such as "discovery_timeout"; other text is not logged. */
    private val LOGGABLE_REASON = Regex("[a-z_]{1,40}")

    fun isSupported(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

    fun isAssociated(context: Context): Boolean = associations(context).isNotEmpty()

    /** True when one of this app's associations is with [macAddress] (any letter case). */
    internal fun isAssociatedWith(context: Context, macAddress: String): Boolean =
        associations(context).any { it.deviceMacAddress?.toString().equals(macAddress, ignoreCase = true) }

    /**
     * Asks Android to associate the AirPods at [macAddress]. Android shows its own dialog through
     * [launcher]; once the user allows it, presence observation starts ([onAssociated]).
     * [onError] gets Android's reason (empty when unknown) when no association is made.
     */
    fun associate(
        activity: Activity,
        macAddress: String,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        onError: (String) -> Unit
    ) {
        startAssociation(activity, macAddress, launcher, onDialogShown = {}, onCreated = {}, onError = onError)
    }

    /** [associate] with progress callbacks for the settings toggle. Every callback runs on the main thread. */
    internal fun startAssociation(
        activity: Activity,
        macAddress: String,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        onDialogShown: () -> Unit,
        onCreated: () -> Unit,
        onError: (String) -> Unit
    ) {
        val manager = manager(activity)
        if (manager == null) {
            onError("")
            return
        }
        val appContext = activity.applicationContext
        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) {
                try {
                    launcher.launch(IntentSenderRequest.Builder(intentSender).build())
                } catch (e: Exception) {
                    Log.w(TAG, "Association dialog not shown: ${e.javaClass.simpleName}")
                    onError(e.javaClass.simpleName)
                    return
                }
                onDialogShown()
            }

            override fun onAssociationCreated(associationInfo: AssociationInfo) {
                Log.i(TAG, "Association created")
                onAssociated(appContext)
                onCreated()
            }

            // Android calls this on every API level, also when it calls onFailure(int, CharSequence).
            override fun onFailure(error: CharSequence?) {
                val reason = error?.toString().orEmpty()
                Log.i(TAG, "No association: ${loggable(reason)}")
                onError(reason)
            }
        }
        try {
            // A single-device request with an address filter matches the bonded AirPods
            // directly. The filter compares addresses exactly, and Android reports them in
            // upper case.
            val request = AssociationRequest.Builder()
                .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(macAddress.uppercase()).build())
                .setSingleDevice(true)
                .build()
            manager.associate(request, activity.mainExecutor, callback)
        } catch (e: Exception) {
            Log.w(TAG, "Association request refused: ${e.javaClass.simpleName}")
            onError(e.javaClass.simpleName)
        }
    }

    /** True when [reason] from [associate]'s onError means the user declined or closed Android's dialog. */
    internal fun isUserDecline(reason: String): Boolean = reason in USER_DECLINED

    /** Starts presence observation for every association. Harmless when it is already on. */
    @Suppress("DEPRECATION")
    fun onAssociated(context: Context) {
        val manager = manager(context) ?: return
        var observed = 0
        for (info in associationsOf(manager)) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                    Api36.startObserving(manager, info.id)
                } else {
                    val address = upperCaseAddress(info) ?: continue
                    manager.startObservingDevicePresence(address)
                }
                observed++
            } catch (e: Exception) {
                Log.w(TAG, "Presence not observed: ${e.javaClass.simpleName}")
            }
        }
        Log.i(TAG, "Observing presence for $observed association(s)")
    }

    /** Stops presence observation and removes every association this app holds. */
    @Suppress("DEPRECATION")
    fun disassociate(context: Context) {
        val manager = manager(context) ?: return
        val associations = associationsOf(manager)
        for (info in associations) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                    Api36.stopObserving(manager, info.id)
                } else {
                    upperCaseAddress(info)?.let { manager.stopObservingDevicePresence(it) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Presence observation not stopped: ${e.javaClass.simpleName}")
            }
            try {
                manager.disassociate(info.id)
            } catch (e: Exception) {
                Log.w(TAG, "Association not removed: ${e.javaClass.simpleName}")
            }
        }
        Log.i(TAG, "Removed ${associations.size} association(s)")
    }

    private fun manager(context: Context): CompanionDeviceManager? =
        if (isSupported(context)) context.getSystemService(CompanionDeviceManager::class.java) else null

    private fun associations(context: Context): List<AssociationInfo> =
        manager(context)?.let { associationsOf(it) }.orEmpty()

    private fun associationsOf(manager: CompanionDeviceManager): List<AssociationInfo> =
        try {
            manager.myAssociations
        } catch (e: Exception) {
            Log.w(TAG, "Associations not readable: ${e.javaClass.simpleName}")
            emptyList()
        }

    /** The address-based presence API expects upper case; MacAddress.toString() is lower case. */
    private fun upperCaseAddress(info: AssociationInfo): String? =
        info.deviceMacAddress?.toString()?.uppercase()

    private fun loggable(reason: String): String =
        if (LOGGABLE_REASON.matches(reason)) reason else "${reason.length} chars"

    /** Presence observation by association id (Android 16+); the address-based API is deprecated there. */
    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private object Api36 {
        fun startObserving(manager: CompanionDeviceManager, associationId: Int) {
            manager.startObservingDevicePresence(request(associationId))
        }

        fun stopObserving(manager: CompanionDeviceManager, associationId: Int) {
            manager.stopObservingDevicePresence(request(associationId))
        }

        private fun request(associationId: Int): ObservingDevicePresenceRequest =
            ObservingDevicePresenceRequest.Builder().setAssociationId(associationId).build()
    }
}
