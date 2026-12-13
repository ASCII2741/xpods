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

package io.github.ascii2741.xpods.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryAgeTest {
    @Test
    fun ageCountsWholeMinutes() {
        assertEquals(0, ageMinutes(0, 59_999))
        assertEquals(1, ageMinutes(0, 60_000))
        assertEquals(9, ageMinutes(0, 10 * 60_000 - 1))
    }

    @Test
    fun clockGoingBackIsJustNow() {
        assertEquals(0, ageMinutes(60_000, 0))
    }
}
