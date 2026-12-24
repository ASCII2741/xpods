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

package io.github.ascii2741.xpods.insights

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Seconds the AirPods were worn on one day; [modeSec] splits them by listening mode, index = mode - 1. */
data class DayUsage(val epochDay: Long, val wornSec: Int = 0, val modeSec: List<Int> = listOf(0, 0, 0, 0)) {
    /** A [mode] outside 1..4, as before the AirPods report one, adds to [wornSec] only. */
    fun plus(seconds: Int, mode: Int): DayUsage = copy(
        wornSec = wornSec + seconds,
        modeSec = modeSec.mapIndexed { index, sec -> if (index == mode - 1) sec + seconds else sec }
    )
}

/** Turns wear and listening-mode reports into worn time. Pure and not thread-safe; callers serialise access. */
class UsageTracker {
    data class Delta(val seconds: Int, val mode: Int)

    private var lastMs = 0L
    private var lastWearing = false
    private var lastMode = 0

    /** Time since the previous call, credited to the previous state; null when that was not worn, or on the first call. */
    fun onState(nowElapsedMs: Long, wearing: Boolean, mode: Int): Delta? {
        val seconds = ((nowElapsedMs - lastMs).coerceAtMost(MAX_GAP_MS) / 1_000).toInt()
        val delta = if (lastWearing && seconds >= 1) Delta(seconds, lastMode) else null
        lastMs = nowElapsedMs
        lastWearing = wearing
        lastMode = mode
        return delta
    }
}

/**
 * Keeps the worn time of the newest [KEPT_DAYS] days, one `d:<epochDay>` key per day, in the private
 * `usage` preferences file. That file is excluded from cloud backup and device transfer
 * (res/xml/backup_rules.xml). No audio, app or location data.
 */
class UsageStore(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences("usage", Context.MODE_PRIVATE)
    private val settings: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun add(epochDay: Long, seconds: Int, mode: Int) {
        synchronized(lock) {
            val day = load(epochDay).plus(seconds, mode)
            preferences.edit {
                putString(key(epochDay), encode(day))
                preferences.all.keys
                    .filter { (it.removePrefix(DAY_PREFIX).toLongOrNull() ?: 0L) <= epochDay - KEPT_DAYS }
                    .forEach { remove(it) }
            }
        }
    }

    /** The last [days] days, oldest first; a day without wear is a zero day. */
    fun recent(todayEpochDay: Long, days: Int = 7): List<DayUsage> =
        (todayEpochDay - days + 1..todayEpochDay).map { load(it) }

    /** Removes the history and the battery drain measured for every pair of AirPods. */
    fun clear() {
        synchronized(lock) { preferences.edit { clear() } }
        settings.edit {
            settings.all.keys.filter { it.endsWith(BatteryEstimator.PREF_KEY) }.forEach { remove(it) }
        }
    }

    private fun load(epochDay: Long): DayUsage =
        decode(epochDay, preferences.getString(key(epochDay), null)) ?: DayUsage(epochDay)

    private fun key(epochDay: Long) = "$DAY_PREFIX$epochDay"

    companion object {
        private const val DAY_PREFIX = "d:"
        private const val KEPT_DAYS = 30

        // The service adds and the screen clears, each through its own store.
        private val lock = Any()

        /** "worn,off,noise cancellation,transparency,adaptive" in seconds. */
        fun encode(day: DayUsage): String = (listOf(day.wornSec) + day.modeSec).joinToString(",")

        fun decode(epochDay: Long, text: String?): DayUsage? {
            val seconds = text?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
            return if (seconds.size == 5) DayUsage(epochDay, seconds[0], seconds.drop(1)) else null
        }
    }
}
