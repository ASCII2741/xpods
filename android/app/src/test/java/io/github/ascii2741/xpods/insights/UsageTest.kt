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
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageTest {
    private val context = FakeContext()

    private fun minutes(count: Int) = count * 60_000L

    @Test
    fun timeIsCreditedToThePreviousState() {
        val tracker = UsageTracker()
        assertNull(tracker.onState(minutes(60), wearing = true, mode = 2))
        assertEquals(UsageTracker.Delta(600, 2), tracker.onState(minutes(70), wearing = false, mode = 3))
        assertNull(tracker.onState(minutes(80), wearing = false, mode = 3))
    }

    @Test
    fun aLongGapIsCapped() {
        val tracker = UsageTracker()
        tracker.onState(minutes(0), wearing = true, mode = 4)
        assertEquals(UsageTracker.Delta(2700, 4), tracker.onState(minutes(120), wearing = true, mode = 4))
    }

    @Test
    fun aDayAddsUpPerMode() {
        val day = DayUsage(1).plus(600, 2)
        assertEquals(DayUsage(1, 600, listOf(0, 600, 0, 0)), day)
        assertEquals(DayUsage(1, 660, listOf(0, 600, 0, 0)), day.plus(60, 0))
        assertEquals(DayUsage(1, 660, listOf(0, 600, 0, 60)), day.plus(60, 4))
    }

    @Test
    fun aStoredDayReadsBack() {
        val day = DayUsage(1, 1000, listOf(1, 2, 3, 4))
        assertEquals("1000,1,2,3,4", UsageStore.encode(day))
        assertEquals(day, UsageStore.decode(1, UsageStore.encode(day)))
        assertNull(UsageStore.decode(1, "1,2"))
        assertNull(UsageStore.decode(1, "1000,1,x,3,4"))
        assertNull(UsageStore.decode(1, null))
    }

    @Test
    fun theStoreAddsToADayAndFillsTheGaps() {
        val store = UsageStore(context)
        store.add(20_000, 600, 2)
        store.add(20_000, 60, 3)
        store.add(20_002, 30, 0)
        val days = store.recent(20_002, days = 4)
        assertEquals(listOf(19_999L, 20_000L, 20_001L, 20_002L), days.map { it.epochDay })
        assertEquals(listOf(0, 660, 0, 30), days.map { it.wornSec })
        assertEquals(listOf(0, 600, 60, 0), days[1].modeSec)
    }

    @Test
    fun theStoreKeepsThirtyDays() {
        val store = UsageStore(context)
        store.add(20_000, 60, 2)
        store.add(20_029, 60, 2)
        assertEquals(setOf("d:20000", "d:20029"), context.file("usage").values.keys)
        store.add(20_030, 60, 2)
        assertEquals(setOf("d:20029", "d:20030"), context.file("usage").values.keys)
    }

    @Test
    fun clearRemovesTheHistoryAndTheDrainOfEveryPair() {
        val settings = context.file("settings").values
        settings += mapOf(
            "name" to "Gym",
            BatteryEstimator.PREF_KEY to 4f,
            "pair:AA:BB:name" to "Desk",
            "pair:AA:BB:" + BatteryEstimator.PREF_KEY to 5f
        )
        val store = UsageStore(context)
        store.add(20_000, 60, 2)
        store.clear()
        assertEquals(emptyMap<String, Any?>(), context.file("usage").values)
        assertEquals(mapOf("name" to "Gym", "pair:AA:BB:name" to "Desk"), settings)
    }
}

/** Keeps the preference files in memory, so the store runs on the JVM. */
private class FakeContext : ContextWrapper(null) {
    private val files = mutableMapOf<String, FakePreferences>()

    fun file(name: String) = files.getOrPut(name) { FakePreferences() }

    override fun getApplicationContext(): Context = this
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = file(name)
}

/** One preferences file and its editor; edits show at once. */
private class FakePreferences : SharedPreferences, SharedPreferences.Editor {
    val values = mutableMapOf<String, Any?>()

    private fun put(key: String, value: Any?): SharedPreferences.Editor {
        values[key] = value
        return this
    }

    override fun getAll(): Map<String, *> = values.toMap()
    override fun contains(key: String) = key in values
    override fun getString(key: String, default: String?) = values[key] as String? ?: default
    override fun getStringSet(key: String, default: Set<String>?) = default
    override fun getInt(key: String, default: Int) = values[key] as Int? ?: default
    override fun getLong(key: String, default: Long) = values[key] as Long? ?: default
    override fun getFloat(key: String, default: Float) = values[key] as Float? ?: default
    override fun getBoolean(key: String, default: Boolean) = values[key] as Boolean? ?: default
    override fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener) = Unit
    override fun edit(): SharedPreferences.Editor = this

    override fun putString(key: String, value: String?) = put(key, value)
    override fun putStringSet(key: String, value: Set<String>?) = put(key, value)
    override fun putInt(key: String, value: Int) = put(key, value)
    override fun putLong(key: String, value: Long) = put(key, value)
    override fun putFloat(key: String, value: Float) = put(key, value)
    override fun putBoolean(key: String, value: Boolean) = put(key, value)
    override fun remove(key: String): SharedPreferences.Editor {
        values.remove(key)
        return this
    }
    override fun clear(): SharedPreferences.Editor {
        values.clear()
        return this
    }
    override fun commit() = true
    override fun apply() = Unit
}
