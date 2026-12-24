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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SleepTimerTest {
    @Test
    fun minutesLeftRoundsUp() {
        assertEquals(1, SleepTimer.minutesLeft(1, 0))
        assertEquals(1, SleepTimer.minutesLeft(60_000, 0))
        assertEquals(2, SleepTimer.minutesLeft(60_001, 0))
        assertEquals(15, SleepTimer.minutesLeft(900_000, 0))
    }

    @Test
    fun nothingIsLeftWhenOffOrPast() {
        assertNull(SleepTimer.minutesLeft(null, 0))
        assertNull(SleepTimer.minutesLeft(1000, 1000))
        assertNull(SleepTimer.minutesLeft(1000, 2000))
    }

    @Test
    fun startBeforeInitializeChangesNothing() {
        assertFalse(SleepTimer.start(15))
        assertNull(SleepTimer.endsAt.value)
    }
}
