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

package io.github.ascii2741.xpods.find

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.format.DateFormat
import android.util.Log
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import java.util.Date

/**
 * Records the last-seen state on every disconnect and, when the user turned the alert on, posts
 * "AirPods left behind?" if the AirPods were out of the case and do not reconnect within
 * [ALERT_DELAY_MS]. Off by default. No location is used.
 *
 * Safe to call from any thread.
 */
class LeftBehindMonitor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: LastSeenStore
) {
    private val lock = Any()

    /** Bumped by every disconnect and connect; a waiting alert only fires for its own disconnect. */
    private var generation = 0L
    private var pending: Job? = null
    private var channelCreated = false

    private val notificationManager: NotificationManager? by lazy {
        context.getSystemService(NotificationManager::class.java)
    }

    fun onDisconnected(seen: LastSeen) {
        store.record(seen)
        synchronized(lock) {
            pending?.cancel()
            val token = ++generation
            pending = scope.launch {
                delay(ALERT_DELAY_MS)
                // Decide and post under the lock so a reconnect either prevents the alert or,
                // when it arrives a moment later, removes it again.
                synchronized(lock) {
                    val reconnected = generation != token
                    if (!reconnected) pending = null
                    if (LeftBehindPolicy.shouldAlert(isEnabled(context), seen.wasWearing, seen.inCase, reconnected) &&
                        bluetoothEnabled()
                    ) {
                        post(seen)
                    }
                }
            }
        }
    }

    fun onConnected() {
        synchronized(lock) {
            generation++
            pending?.cancel()
            pending = null
        }
        notificationManager?.cancel(NOTIFICATION_ID)
    }

    /** A disconnect caused by switching Bluetooth off is not a left-behind case. */
    private fun bluetoothEnabled(): Boolean = try {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    } catch (_: SecurityException) {
        false
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun post(seen: LastSeen) {
        val manager = notificationManager ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "Notification permission not granted; left-behind alert skipped")
            return
        }
        ensureChannel(manager)

        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_SCREEN, SCREEN_FIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val time = DateFormat.getTimeFormat(context).format(Date(seen.atMillis))
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.airpods)
            .setContentTitle(context.getString(R.string.find_left_behind_title))
            .setContentText(context.getString(R.string.find_left_behind_text, time))
            .setWhen(seen.atMillis)
            .setShowWhen(true)
            .setContentIntent(contentIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
            Log.d(TAG, "Left-behind alert posted")
        } catch (e: SecurityException) {
            Log.w(TAG, "Left-behind alert refused: ${e.javaClass.simpleName}")
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (channelCreated) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.find_alerts_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.find_alerts_channel_description)
        }
        manager.createNotificationChannel(channel)
        channelCreated = true
    }

    companion object {
        private const val TAG = "LeftBehindMonitor"

        const val CHANNEL_ID = "find_alerts"
        const val NOTIFICATION_ID = 30
        const val ALERT_DELAY_MS = 60_000L

        /** The toggle lives with the other user settings, default off. */
        const val PREFS_NAME = "settings"
        const val PREF_LEFT_BEHIND = "find_left_behind"

        /** Same key and value the wave-4 deep link (MainActivity EXTRA_OPEN_SCREEN) reads. */
        private const val EXTRA_OPEN_SCREEN = "io.github.ascii2741.xpods.OPEN_SCREEN"
        private const val SCREEN_FIND = "find"

        fun isEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(PREF_LEFT_BEHIND, false)
    }
}
