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
import io.github.ascii2741.xpods.data.BatteryComponent.CASE
import io.github.ascii2741.xpods.data.BatteryComponent.LEFT
import io.github.ascii2741.xpods.data.BatteryComponent.RIGHT
import io.github.ascii2741.xpods.data.BatteryStatus.CHARGING
import io.github.ascii2741.xpods.data.BatteryStatus.DISCONNECTED
import io.github.ascii2741.xpods.data.BatteryStatus.NOT_CHARGING
import io.github.ascii2741.xpods.data.BatteryStatus.OPTIMIZED_CHARGING
import io.github.ascii2741.xpods.services.StatusNotification.Part
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusNotificationTest {
    private fun parts(vararg batteries: Battery) = StatusNotification.parts(batteries.toList())

    @Test
    fun anUnknownLevelIsLeftOut() {
        assertEquals(
            listOf(Part(LEFT, 80, false), Part(CASE, 60, true)),
            parts(Battery(LEFT, 80, NOT_CHARGING), Battery(RIGHT, -1, NOT_CHARGING), Battery(CASE, 60, CHARGING))
        )
    }

    @Test
    fun theOrderIsLeftRightCase() {
        assertEquals(
            listOf(LEFT, RIGHT, CASE),
            parts(Battery(CASE, 60, NOT_CHARGING), Battery(RIGHT, 70, NOT_CHARGING), Battery(LEFT, 80, NOT_CHARGING))
                .map { it.component }
        )
    }

    @Test
    fun optimizedChargingCountsAsCharging() {
        assertEquals(listOf(Part(RIGHT, 80, true)), parts(Battery(RIGHT, 80, OPTIMIZED_CHARGING)))
    }

    @Test
    fun aDisconnectedCaseIsLeftOut() {
        assertEquals(
            listOf(Part(LEFT, 80, false), Part(RIGHT, 0, false)),
            parts(Battery(LEFT, 80, NOT_CHARGING), Battery(RIGHT, 0, NOT_CHARGING), Battery(CASE, 0, DISCONNECTED))
        )
    }

    @Test
    fun noBatteriesGiveNoParts() {
        assertEquals(emptyList<Part>(), StatusNotification.parts(null))
        assertEquals(emptyList<Part>(), parts())
    }

    @Test
    fun modeActionsFollowTheCapabilities() {
        assertEquals(listOf(3, 4, 2), StatusNotification.modeActions(listeningModes = true, adaptive = true))
        assertEquals(listOf(3, 2), StatusNotification.modeActions(listeningModes = true, adaptive = false))
        assertEquals(emptyList<Int>(), StatusNotification.modeActions(listeningModes = false, adaptive = true))
    }

    @Test
    fun modeActionsKeepTheFirstOnesWhenThereIsLessRoom() {
        assertEquals(listOf(3, 4), StatusNotification.modeActions(listeningModes = true, adaptive = true, max = 2))
    }
}
