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

package io.github.ascii2741.xpods.utils

import io.github.ascii2741.xpods.data.BatteryStatus

/**
 * Decides when a battery component (left bud, right bud, case) has just crossed a
 * low-battery threshold. Pure and not thread-safe; callers serialise access.
 *
 * Each threshold fires at most once per discharge. For every component the policy keeps
 * the lowest threshold already announced; a threshold fires only when it is lower than
 * that. Charging, or a level at least [HYSTERESIS] points above the highest threshold,
 * starts a new discharge for that component.
 */
class LowBatteryPolicy(private val thresholds: List<Int> = listOf(20, 10)) {

    /** Ascending, without duplicates or non-positive values. */
    private val ascending: List<Int> = thresholds.filter { it > 0 }.distinct().sorted()

    /** Component -> lowest threshold already announced in the current discharge. */
    private val announced = mutableMapOf<Int, Int>()

    /** Returns the threshold just crossed for this component, or null. */
    fun evaluate(component: Int, level: Int, status: Int): Int? {
        // No reading for this component: keep whatever was announced before.
        if (status == BatteryStatus.DISCONNECTED || level <= 0) return null

        val highest = ascending.lastOrNull() ?: return null

        if (status == BatteryStatus.CHARGING || status == BatteryStatus.OPTIMIZED_CHARGING) {
            announced.remove(component)
            return null
        }
        if (level >= highest + HYSTERESIS) {
            announced.remove(component)
            return null
        }
        if (status != BatteryStatus.NOT_CHARGING) return null

        val crossed = ascending.firstOrNull { level <= it } ?: return null
        val lowestAnnounced = announced[component]
        if (lowestAnnounced != null && crossed >= lowestAnnounced) return null

        announced[component] = crossed
        return crossed
    }

    /** Forgets every announced threshold, e.g. for a different pair of AirPods. */
    fun reset() {
        announced.clear()
    }

    companion object {
        /** Points above the highest threshold that count as recovered without charging. */
        const val HYSTERESIS = 5
    }
}
