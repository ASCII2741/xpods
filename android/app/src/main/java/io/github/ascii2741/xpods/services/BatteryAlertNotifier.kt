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

package io.github.ascii2741.xpods.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryComponent
import io.github.ascii2741.xpods.data.BatteryStatus
import io.github.ascii2741.xpods.utils.LowBatteryPolicy

/**
 * Posts one notification per bud and for the case when its battery crosses 20 % and 10 %
 * while discharging. Thresholds come from [LowBatteryPolicy]; the policy memory survives
 * reconnects so a flapping connection does not repeat an alert.
 *
 * Safe to call from any thread. Performs no notify() or preference write for packets
 * that cross no threshold.
 */
class BatteryAlertNotifier(private val context: Context) {

    private val policy = LowBatteryPolicy()

    /** Notification ids currently shown by this notifier. */
    private val posted = mutableSetOf<Int>()

    private var channelCreated = false

    private val notificationManager: NotificationManager? by lazy {
        context.getSystemService(NotificationManager::class.java)
    }

    private val preferences: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Synchronized
    fun onBattery(batteries: List<Battery>) {
        if (!preferences.getBoolean(PREF_LOW_BATTERY_ALERTS, true)) {
            // Turned off: leave the policy untouched and clear anything still shown.
            cancelPosted()
            return
        }
        for (battery in batteries) {
            val id = notificationId(battery.component) ?: continue
            if (battery.status == BatteryStatus.CHARGING ||
                battery.status == BatteryStatus.OPTIMIZED_CHARGING
            ) {
                // Charging again: the warning no longer applies.
                if (posted.remove(id)) notificationManager?.cancel(id)
            }
            val threshold = policy.evaluate(battery.component, battery.level, battery.status)
                ?: continue
            Log.d(TAG, "Low battery: ${battery.getComponentName()} crossed $threshold%")
            post(id, battery.component, battery.level)
        }
    }

    /** Clears the alerts shown for this connection; keeps the policy memory. */
    @Synchronized
    fun onDisconnected() {
        val manager = notificationManager ?: return
        for (id in ALL_IDS) manager.cancel(id)
        posted.clear()
    }

    /** Another pair became active: its thresholds start fresh. */
    @Synchronized
    fun onPairChanged() {
        policy.reset()
        onDisconnected()
    }

    private fun cancelPosted() {
        if (posted.isEmpty()) return
        val manager = notificationManager
        for (id in posted) manager?.cancel(id)
        posted.clear()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun post(id: Int, component: Int, level: Int) {
        val manager = notificationManager ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "Notification permission not granted; low-battery alert skipped")
            return
        }
        val title = titleRes(component) ?: return
        ensureChannel(manager)

        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.airpods)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(R.string.battery_alert_text, level))
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(id, notification)
            posted.add(id)
        } catch (e: SecurityException) {
            Log.w(TAG, "Low-battery alert refused: ${e.javaClass.simpleName}")
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (channelCreated) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.battery_alerts_channel),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.battery_alerts_channel_description)
        }
        manager.createNotificationChannel(channel)
        channelCreated = true
    }

    private fun notificationId(component: Int): Int? = when (component) {
        BatteryComponent.LEFT -> ID_LEFT
        BatteryComponent.RIGHT -> ID_RIGHT
        BatteryComponent.CASE -> ID_CASE
        else -> null
    }

    private fun titleRes(component: Int): Int? = when (component) {
        BatteryComponent.LEFT -> R.string.battery_alert_title_left
        BatteryComponent.RIGHT -> R.string.battery_alert_title_right
        BatteryComponent.CASE -> R.string.battery_alert_title_case
        else -> null
    }

    companion object {
        private const val TAG = "BatteryAlertNotifier"

        const val CHANNEL_ID = "battery_alerts"
        const val PREFS_NAME = "settings"
        const val PREF_LOW_BATTERY_ALERTS = "low_battery_alerts"

        const val ID_LEFT = 20
        const val ID_RIGHT = 21
        const val ID_CASE = 22
        private val ALL_IDS = intArrayOf(ID_LEFT, ID_RIGHT, ID_CASE)
    }
}
