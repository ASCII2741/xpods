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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectRetryPolicyTest {
    /** An unexpected close after a minute with the link still up; each test changes one condition. */
    private fun reopen(
        expected: Boolean = false,
        uptimeMs: Long = 60_000,
        linked: Boolean = true,
        userDisconnected: Boolean = false,
        destroyed: Boolean = false
    ) = ConnectRetryPolicy.shouldReopen(expected, uptimeMs, linked, userDisconnected, destroyed)

    @Test
    fun fiveRetriesWithGrowingDelays() {
        assertEquals(
            listOf(2_000L, 5_000L, 10_000L, 20_000L, 30_000L),
            (1..5).map { ConnectRetryPolicy.delayMs(it) }
        )
    }

    @Test
    fun noRetryBeforeTheFirstOrAfterTheLast() {
        assertNull(ConnectRetryPolicy.delayMs(0))
        assertNull(ConnectRetryPolicy.delayMs(6))
    }

    @Test
    fun reopensAfterAnUnexpectedClose() {
        assertTrue(reopen())
        assertTrue(reopen(uptimeMs = ConnectRetryPolicy.REOPEN_MIN_UPTIME_MS))
    }

    @Test
    fun everyConditionAloneBlocksTheReopen() {
        assertFalse(reopen(expected = true))
        assertFalse(reopen(uptimeMs = 5_000))
        assertFalse(reopen(linked = false))
        assertFalse(reopen(userDisconnected = true))
        assertFalse(reopen(destroyed = true))
    }
}
