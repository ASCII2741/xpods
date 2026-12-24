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

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.services.AirPodsService

/**
 * Pauses whatever is playing after a chosen time and shows the countdown in a notification.
 * There is no fade: Android ignores volume changes from a service it started in the background.
 *
 * Main thread only.
 */
object SleepTimer {
    /** Action of the start intent the notification's button sends to [AirPodsService]. */
    const val ACTION_CANCEL = "io.github.ascii2741.xpods.CANCEL_SLEEP_TIMER"

    private const val TAG = "SleepTimer"
    private const val CHANNEL_ID = "sleep_timer"
    private const val NOTIFICATION_ID = 5
    private const val REQUEST_CANCEL = 15

    private val _endsAt = MutableStateFlow<Long?>(null)
    /** SystemClock.elapsedRealtime() deadline, or null when off. */
    val endsAt: StateFlow<Long?> = _endsAt.asStateFlow()

    private var appContext: Context? = null
    private var handler: Handler? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var pause: () -> Unit = {}

    private val fire = Runnable {
        Log.d(TAG, "Time is up")
        pause()
        cancel()
    }

    /** [pause] runs when the time is up. Also removes a countdown left by a process that died. */
    fun initialize(context: Context, pause: () -> Unit) {
        appContext = context.applicationContext
        // Created here, not at class load, so that JVM tests can use this object.
        if (handler == null) handler = Handler(Looper.getMainLooper())
        if (wakeLock == null) {
            wakeLock = context.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xpods:sleep_timer")
                ?.apply { setReferenceCounted(false) }
        }
        this.pause = pause
        cancel()
    }

    /** False before [initialize]. Starting again replaces the deadline. */
    fun start(minutes: Int): Boolean {
        val context = appContext ?: return false
        val handler = handler ?: return false
        val duration = minutes * 60_000L
        handler.removeCallbacks(fire)
        handler.postDelayed(fire, duration)
        // Some playback lets the CPU sleep, and the handler's clock stops with it.
        wakeLock?.acquire(duration + 10_000)
        _endsAt.value = SystemClock.elapsedRealtime() + duration
        Log.d(TAG, "Started: $minutes min")
        showCountdown(context, System.currentTimeMillis() + duration)
        return true
    }

    fun cancel() {
        handler?.removeCallbacks(fire)
        wakeLock?.release()
        _endsAt.value = null
        appContext?.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    /** Cancels the timer and drops the references. */
    fun shutdown() {
        cancel()
        appContext = null
        pause = {}
    }

    /** Whole minutes left, rounded up; null when off or past. */
    fun minutesLeft(endsAt: Long?, nowElapsed: Long): Int? {
        val left = (endsAt ?: return null) - nowElapsed
        return if (left > 0) ((left + 59_999) / 60_000).toInt() else null
    }

    private fun showCountdown(context: Context, endsAtMillis: Long) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val title = context.getString(R.string.sleep_timer)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, title, NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val cancel = PendingIntent.getForegroundService(
            context,
            REQUEST_CANCEL,
            Intent(context, AirPodsService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.airpods)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.sleep_timer_notification))
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.sleep_timer_cancel), cancel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // Android draws the running countdown, also in the status-bar chip: nothing is posted again.
            .setShowWhen(true)
            .setWhen(endsAtMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setRequestPromotedOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        // The timer runs without its countdown when notifications are not allowed.
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Countdown refused: ${e.javaClass.simpleName}")
        }
    }
}
