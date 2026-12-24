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

package io.github.ascii2741.xpods.routines

import io.github.ascii2741.xpods.routines.RoutineEngine.Pending
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoutineCodecTest {
    @Test
    fun theStoredTextHasFourNumbers() {
        assertEquals("1;3;-1;1", RoutineCodec.encode(Routine(enabled = true, mode = 3, revert = true)))
        assertEquals("0;-1;0;0", RoutineCodec.encode(Routine(conversationAwareness = false)))
    }

    @Test
    fun everyRoutineSurvivesARoundTrip() {
        for (enabled in listOf(false, true)) {
            for (mode in listOf(null, 1, 2, 3, 4)) {
                for (conversationAwareness in listOf(null, false, true)) {
                    for (revert in listOf(false, true)) {
                        val routine = Routine(enabled, mode, conversationAwareness, revert)
                        assertEquals(routine, RoutineCodec.decode(RoutineCodec.encode(routine)))
                    }
                }
            }
        }
    }

    @Test
    fun openChangesSurviveARoundTrip() {
        val both = listOf(
            Pending(RoutineTrigger.ONE_OUT, null, null, caBefore = true, caSet = false),
            Pending(RoutineTrigger.CALL, modeBefore = 2, modeSet = 3, caBefore = null, caSet = null)
        )
        assertEquals("ONE_OUT;-1;-1;1;0|CALL;2;3;-1;-1", RoutineCodec.encodePending(both))
        assertEquals(both, RoutineCodec.decodePending(RoutineCodec.encodePending(both)))
    }

    @Test
    fun aDamagedOpenChangeIsLeftOut() {
        for (text in listOf(null, "", "NOPE;2;3;-1;-1", "CALL;2;3;-1", "CALL;2;x;-1;-1", "CALL;2;7;-1;-1")) {
            assertEquals(text, emptyList<Pending>(), RoutineCodec.decodePending(text))
        }
        assertEquals(1, RoutineCodec.decodePending("broken|CALL;2;3;-1;-1").size)
    }

    @Test
    fun damagedTextGivesNoRoutine() {
        for (text in listOf(null, "", "1;3;-1", "1;3;-1;1;0", "x;3;-1;0", "1;7;-1;0", "1;0;-1;0")) {
            assertNull(text, RoutineCodec.decode(text))
        }
    }
}
