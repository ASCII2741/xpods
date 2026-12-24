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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPresetsTest {
    @Test
    fun builtInPresetsAreDistinctAndInRange() {
        assertEquals(3, EqPresets.BUILT_IN.size)
        assertEquals(3, EqPresets.BUILT_IN.distinctBy { it.id }.size)
        assertTrue(EqPresets.BUILT_IN.flatMap { listOf(it.low, it.mid, it.high) }.all { it in 0..100 })
    }

    @Test
    fun matchingNeedsAllThreeBands() {
        assertEquals("bass", EqPresets.matching(80, 50, 45)?.id)
        assertNull(EqPresets.matching(80, 50, 46))
        assertNull(EqPresets.matching(50, 50, 50))
    }
}
