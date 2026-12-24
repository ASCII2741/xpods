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

package io.github.ascii2741.xpods.services

import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryComponent
import io.github.ascii2741.xpods.data.BatteryStatus

/** What the connection notification of [AirPodsService] shows and offers. Pure. */
internal object StatusNotification {
    /** One known battery level; [component] is a [BatteryComponent] value. */
    data class Part(val component: Int, val level: Int, val charging: Boolean)

    /** LEFT, RIGHT, CASE in that order; entries that are DISCONNECTED or outside 0..100 are left out. */
    fun parts(batteries: List<Battery>?): List<Part> =
        listOf(BatteryComponent.LEFT, BatteryComponent.RIGHT, BatteryComponent.CASE).mapNotNull { component ->
            batteries?.find { it.component == component }
                ?.takeIf { it.status != BatteryStatus.DISCONNECTED && it.level in 0..100 }
                ?.let {
                    val charging = it.status == BatteryStatus.CHARGING || it.status == BatteryStatus.OPTIMIZED_CHARGING
                    Part(component, it.level, charging)
                }
        }

    /** Mode buttons, always in the order 3, 4, 2 (transparency, adaptive, noise cancellation); at most [max]. */
    fun modeActions(listeningModes: Boolean, adaptive: Boolean, max: Int = 3): List<Int> =
        if (listeningModes) listOf(3, 4, 2).filter { it != 4 || adaptive }.take(max) else emptyList()
}
