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

package io.github.ascii2741.xpods.announce

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.util.Log
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.services.ServiceManager

/**
 * Answers or declines a ringing call from another app (WhatsApp, Telegram, Meet and so on) by
 * nod or shake, by sending the answer or decline intent of that app's own call notification.
 *
 * Cellular calls stay on the telephony path in AirPodsService.handleIncomingCall: notifications
 * from the default or system dialer, and call notifications posted while a managed (SIM) call
 * exists, are left alone.
 *
 * Fed by the notification listener, normally on its main thread. Only call notifications are
 * inspected. Nothing about the caller or the posting app is logged or stored; the only memory is
 * the key and intents of the one call being prompted for, held until it ends.
 */
class CallNotificationHandler(private val context: Context) {

    private class RingingCall(
        val key: String,
        val callStyle: Boolean,
        val answer: PendingIntent,
        val decline: PendingIntent?
    )

    /** The ringing call the running prompt acts on; null once it was removed or stopped ringing. */
    private var active: RingingCall? = null

    /** Number of the newest prompt, so a late result from an older one is dropped. */
    private var promptId = 0

    /** elapsedRealtime when the running prompt started; 0 when none is running. */
    private var promptStartedAt = 0L

    private val preferences: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val telecomManager: TelecomManager? by lazy {
        context.getSystemService(TelecomManager::class.java)
    }

    /** Returns true when the notification is a ringing call and a gesture prompt was started. */
    @Synchronized
    fun onPosted(sbn: StatusBarNotification): Boolean {
        // askHeadGesture always reports back within its timeout; should it ever not, its call
        // stops blocking new ones once the prompt counts as over.
        if (active != null && !promptRunning()) active = null
        val current = active
        val sameCall = current != null && current.key == sbn.key
        // Only call notifications are inspected, plus updates of the call being prompted for.
        if (!sameCall && sbn.notification?.category != Notification.CATEGORY_CALL) return false

        val service = enabledService()
        val call = if (service != null) parse(sbn) else null
        if (sameCall) {
            // An update of the prompted call. Keep the prompt with the newest intents, or forget
            // the call when it stopped ringing (answered or ended elsewhere, gestures turned off,
            // AirPods taken out) so that a late nod or shake does nothing.
            active = call
            if (call == null) Log.d(TAG, "ringing call no longer ringing")
            return call != null
        }
        if (call == null || service == null) return false
        // One call at a time: another ringing call already holds the prompt.
        if (current != null) return false

        active = call
        Log.d(TAG, "ringing call detected style=${call.callStyle} decline=${call.decline != null}")
        // The prompt started for an earlier call is still running (that notification was removed,
        // for example re-posted under a new key); its result now applies to this call.
        if (promptRunning()) return true

        val id = ++promptId
        promptStartedAt = SystemClock.elapsedRealtime()
        service.askHeadGesture(PROMPT_TIMEOUT_MS) { result -> onGesture(id, result) }
        return true
    }

    @Synchronized
    fun onRemoved(sbn: StatusBarNotification) {
        if (active?.key != sbn.key) return
        active = null
        Log.d(TAG, "ringing call removed")
    }

    /** Called once per prompt, on the main thread. true = nod, false = shake, null = none. */
    @Synchronized
    private fun onGesture(id: Int, result: Boolean?) {
        if (id != promptId) return
        promptStartedAt = 0L
        val call = active
        active = null
        if (call == null) {
            Log.d(TAG, "call gesture ignored: call no longer ringing")
            return
        }
        if (result == null) {
            Log.d(TAG, "call gesture: none")
            return
        }
        // Motion that arrives after both buds came out is not a head gesture.
        if (ServiceManager.getService()?.wearing?.value != true) {
            Log.d(TAG, "call gesture ignored: AirPods not worn")
            return
        }
        if (result) {
            send(call.answer, "answer")
            return
        }
        val decline = call.decline
        if (decline == null) {
            Log.d(TAG, "call gesture: no decline action")
            return
        }
        send(decline, "decline")
    }

    private fun send(intent: PendingIntent, action: String) {
        val sent = BackgroundIntents.send(context, intent)
        Log.d(TAG, "call gesture $action sent=$sent")
    }

    /** The AirPods service when VoIP gestures are on and at least one bud is in an ear. */
    private fun enabledService(): AirPodsService? {
        if (!BuildConfig.FEATURE_NOTIFICATION_ACCESS) return null
        if (!preferences.getBoolean(PREF_HEAD_GESTURES, true)) return null
        if (!preferences.getBoolean(PREF_VOIP_HEAD_GESTURES, true)) return null
        return ServiceManager.getService()?.takeIf { it.wearing.value }
    }

    private fun promptRunning(): Boolean =
        promptStartedAt != 0L &&
            SystemClock.elapsedRealtime() - promptStartedAt < PROMPT_TIMEOUT_MS + PROMPT_GRACE_MS

    /** A malformed notification from another app must not take the listener down. */
    private fun parse(sbn: StatusBarNotification): RingingCall? = try {
        ringingCall(sbn)
    } catch (e: RuntimeException) {
        Log.w(TAG, "call notification skipped: ${e.javaClass.simpleName}")
        null
    }

    private fun ringingCall(sbn: StatusBarNotification): RingingCall? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: Bundle.EMPTY
        val callStyle = extras.getString(Notification.EXTRA_TEMPLATE) == CALL_STYLE_TEMPLATE
        val actions = notification.actions?.filterNotNull().orEmpty()
        // An action that asks for typed input (such as "Decline with message") cannot be sent blind.
        val titles = actions.map { action ->
            if (action.remoteInputs.isNullOrEmpty()) action.title?.toString().orEmpty() else ""
        }
        val (answerIndex, declineIndex) =
            CallNotificationClassifier.classify(notification.category, callStyle, titles) ?: return null

        val answer: PendingIntent?
        val decline: PendingIntent?
        if (callStyle) {
            answer = extras.getParcelable(Notification.EXTRA_ANSWER_INTENT, PendingIntent::class.java)
            // A screening call offers hang up in place of decline.
            decline = extras.getParcelable(Notification.EXTRA_DECLINE_INTENT, PendingIntent::class.java)
                ?: extras.getParcelable(Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java)
        } else {
            answer = answerIndex?.let { actions[it].actionIntent }
            decline = declineIndex?.let { actions[it].actionIntent }
        }
        // Nothing to answer: an ongoing, outgoing or missed call, not a ringing one.
        if (answer == null) return null

        if (isTelephonyCall(sbn.packageName)) {
            Log.d(TAG, "call notification left to the telephony path")
            return null
        }
        return RingingCall(sbn.key, callStyle, answer, decline)
    }

    /** True for calls the telephony path in AirPodsService already handles. */
    private fun isTelephonyCall(packageName: String?): Boolean {
        val telecom = telecomManager ?: return false
        if (packageName != null &&
            (packageName == telecom.defaultDialerPackage || packageName == telecom.systemDialerPackage)
        ) return true
        // Some phones (One UI) post the ringing notification from an in-call UI package that is
        // neither of the above, so also skip while Telecom reports a managed call.
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) return false
        return try {
            telecom.isInManagedCall
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        private const val TAG = "CallNotificationHandler"

        private const val PREFS_NAME = "settings"
        private const val PREF_HEAD_GESTURES = "head_gestures"
        const val PREF_VOIP_HEAD_GESTURES = "voip_head_gestures"

        /** How long a nod or shake is awaited; apps ring for 30 to 60 s. */
        private const val PROMPT_TIMEOUT_MS = 20_000L

        /** After this much extra time a prompt that never reported back no longer blocks new ones. */
        private const val PROMPT_GRACE_MS = 5_000L

        private const val CALL_STYLE_TEMPLATE = "android.app.Notification\$CallStyle"
    }
}
