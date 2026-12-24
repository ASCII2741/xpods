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

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * State of the AirPods when the connection to this phone ended.
 * Battery levels are 0-100, or null when that part was not reported (for example a bud
 * that was not connected). No location and no device identifiers.
 */
data class LastSeen(
    val atMillis: Long,
    val left: Int?,
    val right: Int?,
    val case: Int?,
    val wasWearing: Boolean,
    val inCase: Boolean
)

/** The key that holds [base] for the pair at [address]. */
internal fun lastSeenKey(base: String, address: String): String = "$base:${address.uppercase()}"

/**
 * Keeps only the latest [LastSeen] of all, and the latest one of each pair, as individual keys in
 * the private `find` preferences file; a pair's own keys end in its address. That file is excluded
 * from cloud backup and device transfer (res/xml/backup_rules.xml).
 */
class LastSeenStore(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun record(value: LastSeen) = write(value) { it }

    /** Keeps [value] for the pair at [address] only; [load] without an address does not return it. */
    fun recordFor(address: String, value: LastSeen) = write(value) { lastSeenKey(it, address) }

    fun load(): LastSeen? = read { it }

    /** What [recordFor] kept for the pair at [address]. */
    fun load(address: String): LastSeen? = read { lastSeenKey(it, address) }

    /** Removes what [recordFor] kept for the pair at [address]. */
    fun forget(address: String) {
        preferences.edit {
            for (key in ALL_KEYS) remove(lastSeenKey(key, address))
        }
    }

    /** Removes the records of every pair. */
    fun clear() {
        preferences.edit {
            for (key in preferences.all.keys) if (key.startsWith("last_seen_")) remove(key)
        }
    }

    private fun write(value: LastSeen, keyOf: (String) -> String) {
        preferences.edit {
            putLong(keyOf(KEY_AT), value.atMillis)
            putLevel(keyOf(KEY_LEFT), value.left)
            putLevel(keyOf(KEY_RIGHT), value.right)
            putLevel(keyOf(KEY_CASE), value.case)
            putBoolean(keyOf(KEY_WEARING), value.wasWearing)
            putBoolean(keyOf(KEY_IN_CASE), value.inCase)
        }
    }

    private fun read(keyOf: (String) -> String): LastSeen? {
        if (!preferences.contains(keyOf(KEY_AT))) return null
        return LastSeen(
            atMillis = preferences.getLong(keyOf(KEY_AT), 0L),
            left = level(keyOf(KEY_LEFT)),
            right = level(keyOf(KEY_RIGHT)),
            case = level(keyOf(KEY_CASE)),
            wasWearing = preferences.getBoolean(keyOf(KEY_WEARING), false),
            inCase = preferences.getBoolean(keyOf(KEY_IN_CASE), false)
        )
    }

    private fun SharedPreferences.Editor.putLevel(key: String, level: Int?) {
        if (level != null && level in 0..100) putInt(key, level) else remove(key)
    }

    private fun level(key: String): Int? =
        if (preferences.contains(key)) preferences.getInt(key, -1).takeIf { it in 0..100 } else null

    private companion object {
        const val FILE_NAME = "find"
        const val KEY_AT = "last_seen_at"
        const val KEY_LEFT = "last_seen_left"
        const val KEY_RIGHT = "last_seen_right"
        const val KEY_CASE = "last_seen_case"
        const val KEY_WEARING = "last_seen_wearing"
        const val KEY_IN_CASE = "last_seen_in_case"
        val ALL_KEYS = listOf(KEY_AT, KEY_LEFT, KEY_RIGHT, KEY_CASE, KEY_WEARING, KEY_IN_CASE)
    }
}
