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

package io.github.ascii2741.xpods.health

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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.HeartRateHub
import io.github.ascii2741.xpods.bluetooth.HeartRateState

/** Statistics of the current (or last) measurement. Kept in memory only. */
data class HeartRateStats(
    val count: Int = 0,
    val min: Int = 0,
    val max: Int = 0,
    val average: Int = 0,
    val startedAtMillis: Long = 0
) {
    // bpm values are health data: keep them out of logs even when the object is printed.
    override fun toString(): String = "HeartRateStats(count=$count, startedAtMillis=$startedAtMillis)"
}

/**
 * One heart-rate measurement that can outlive the screen that started it. Holds the
 * [HeartRateHub] while monitoring, keeps session statistics, sends minute batches to Health
 * Connect when the user turned that on, and posts high/low alerts.
 *
 * Owned by the service; the screen and the workout only call [start] and [stop]. The service
 * calls [onDisconnected] from its teardown. Safe to call from any thread.
 *
 * Privacy: never logs bpm values, and the alert text does not contain them either.
 */
internal class HeartRateController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val hub: HeartRateHub,
    private val deviceModel: () -> String
) {
    private val lock = Any()

    private val _monitoring = MutableStateFlow(false)
    val monitoring: StateFlow<Boolean> = _monitoring.asStateFlow()

    private val _stats = MutableStateFlow(HeartRateStats())
    val stats: StateFlow<HeartRateStats> = _stats.asStateFlow()

    private val _stoppedAt = MutableStateFlow(0L)
    /** When the last measurement ended; 0 while measuring and before the first one. */
    val stoppedAtMillis: StateFlow<Long> = _stoppedAt.asStateFlow()

    private val preferences: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // Everything below is guarded by lock.
    private var generation = 0
    private var handle: AutoCloseable? = null
    private var collector: Job? = null
    private var retryJob: Job? = null
    private var autoRetried = false
    private var sum = 0L
    private var batcher = HeartRateBatcher()
    private val alerts = HeartRateAlertPolicy()

    @Volatile private var channelCreated = false

    /** Starts measuring. Does nothing while already monitoring. */
    fun start() {
        synchronized(lock) {
            if (_monitoring.value) return
            val session = ++generation
            sum = 0L
            autoRetried = false
            batcher = HeartRateBatcher()
            alerts.reset()
            _stats.value = HeartRateStats(startedAtMillis = System.currentTimeMillis())
            _stoppedAt.value = 0L
            _monitoring.value = true
            handle = hub.retain()
            collector = scope.launch {
                hub.state.collect { onState(session, it) }
            }
        }
        Log.d(TAG, "Heart-rate measurement started")
    }

    /** Stops measuring, writes the open minute to Health Connect when enabled. Idempotent. */
    fun stop() {
        val open = synchronized(lock) {
            if (!_monitoring.value) return
            generation++
            collector?.cancel()
            collector = null
            retryJob?.cancel()
            retryJob = null
            handle?.close()
            handle = null
            _stoppedAt.value = System.currentTimeMillis()
            _monitoring.value = false
            batcher.flush()
        }
        open?.let(::save)
        Log.d(TAG, "Heart-rate measurement stopped")
    }

    /** The AirPods disconnected: a measurement never survives that. */
    fun onDisconnected() = stop()

    private fun onState(session: Int, state: HeartRateState) {
        when (state) {
            is HeartRateState.Reading -> onReading(session, state)
            is HeartRateState.Unavailable ->
                if (state.reason != HeartRateState.Unavailable.Reason.IN_USE) scheduleRetry(session)
            else -> Unit
        }
    }

    private fun onReading(session: Int, reading: HeartRateState.Reading) {
        val high = threshold(PREF_ALERT_HIGH, HIGH_RANGE)
        val low = threshold(PREF_ALERT_LOW, LOW_RANGE)
        val (closed, alert) = synchronized(lock) {
            if (session != generation || !_monitoring.value) return
            val current = _stats.value
            // A reading left over from an earlier session is not part of this one.
            if (reading.atMillis < current.startedAtMillis) return
            autoRetried = false
            val bpm = reading.bpm
            val count = current.count + 1
            sum += bpm
            _stats.value = current.copy(
                count = count,
                min = if (current.count == 0) bpm else minOf(current.min, bpm),
                max = maxOf(current.max, bpm),
                average = ((sum + count / 2) / count).toInt()
            )
            batcher.add(reading.atMillis, bpm) to alerts.evaluate(bpm, reading.atMillis, high, low)
        }
        closed?.let(::save)
        alert?.let(::postAlert)
    }

    /**
     * The session ended without readings (no answer, send failure). Tries once more after
     * [RETRY_DELAY_MS]; a reading re-arms the automatic retry. IN_USE never retries.
     */
    private fun scheduleRetry(session: Int) {
        synchronized(lock) {
            if (session != generation || !_monitoring.value || autoRetried) return
            autoRetried = true
            retryJob?.cancel()
            retryJob = scope.launch {
                delay(RETRY_DELAY_MS)
                synchronized(lock) {
                    if (session == generation && _monitoring.value) hub.retry()
                }
            }
        }
    }

    private fun threshold(key: String, range: IntRange): Int? =
        preferences.getInt(key, 0).takeIf { it > 0 }?.coerceIn(range)

    private fun save(batch: HeartRateBatch) {
        if (!preferences.getBoolean(PREF_HEALTH_CONNECT, false)) return
        // Read the model now: after a disconnect the service forgets it.
        val model = deviceModel()
        scope.launch {
            val written = try {
                HealthConnectGateway.writeHeartRate(context, batch, model)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Health Connect write failed: ${e.javaClass.simpleName}")
                false
            }
            if (!written) Log.d(TAG, "Health Connect write skipped")
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun postAlert(alert: HeartRateAlertPolicy.Alert) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "Notification permission not granted; heart-rate alert skipped")
            return
        }
        ensureChannel(manager)
        val (id, title) = when (alert) {
            HeartRateAlertPolicy.Alert.HIGH -> ID_ALERT_HIGH to R.string.hr_alert_high_title
            HeartRateAlertPolicy.Alert.LOW -> ID_ALERT_LOW to R.string.hr_alert_low_title
        }
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_SCREEN, SCREEN_HEART_RATE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.airpods)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(R.string.hr_alert_body))
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            // Health information: hidden on a secure lock screen.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Heart-rate alert refused: ${e.javaClass.simpleName}")
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (channelCreated) return
        val channel = NotificationChannel(
            ALERT_CHANNEL_ID,
            context.getString(R.string.hr_alert_channel),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.hr_alert_channel_description)
        }
        manager.createNotificationChannel(channel)
        channelCreated = true
    }

    companion object {
        private const val TAG = "HeartRateController"

        const val PREFS_NAME = "settings"
        /** Keep measuring after the Heart Rate screen closes. Boolean, default false. */
        const val PREF_BACKGROUND = "heart_rate_background"
        /** Write minute batches to Health Connect. Boolean, default false. */
        const val PREF_HEALTH_CONNECT = "heart_rate_health_connect"
        /** High alert limit in bpm, 0 = off. Int in [HIGH_RANGE], default 0. */
        const val PREF_ALERT_HIGH = "heart_rate_alert_high"
        /** Low alert limit in bpm, 0 = off. Int in [LOW_RANGE], default 0. */
        const val PREF_ALERT_LOW = "heart_rate_alert_low"
        val HIGH_RANGE = 120..200
        val LOW_RANGE = 30..60

        const val ALERT_CHANNEL_ID = "heart_rate_alerts"
        // Notification ids, also the PendingIntent request codes. 30 belongs to
        // LeftBehindMonitor.NOTIFICATION_ID; 20-22 to BatteryAlertNotifier.
        private const val ID_ALERT_HIGH = 32
        private const val ID_ALERT_LOW = 33
        private const val RETRY_DELAY_MS = 15_000L

        // Read by MainActivity from wave 4 on; ignored before that.
        private const val EXTRA_OPEN_SCREEN = "io.github.ascii2741.xpods.OPEN_SCREEN"
        private const val SCREEN_HEART_RATE = "heart_rate"
    }
}
