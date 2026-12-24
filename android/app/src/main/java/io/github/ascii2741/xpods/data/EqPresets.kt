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

package io.github.ascii2741.xpods.data

/** One named setting of the three Custom EQ bands. */
data class EqPreset(val id: String, val low: Int, val mid: Int, val high: Int)

object EqPresets {
    /** 50 = neutral, as the sliders use it. */
    val BUILT_IN: List<EqPreset> = listOf(
        EqPreset("bass", low = 80, mid = 50, high = 45),
        EqPreset("vocal", low = 40, mid = 70, high = 55),
        EqPreset("treble", low = 45, mid = 50, high = 80)
    )

    fun matching(low: Int, mid: Int, high: Int): EqPreset? =
        BUILT_IN.find { it.low == low && it.mid == mid && it.high == high }
}
