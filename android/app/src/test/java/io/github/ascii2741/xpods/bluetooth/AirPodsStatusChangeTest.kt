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

package io.github.ascii2741.xpods.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AirPodsStatusChangeTest {
    private val status = BLEManager.AirPodsStatus(
        // Made-up test address.
        address = "0A:1B:2C:3D:4E:5F",
        lastSeen = 1_000,
        leftBattery = 80,
        rightBattery = 70,
        connectionState = "Disconnected",
        rssi = -60
    )

    @Test
    fun aRepeatedAdvertIsTheSameState() {
        val repeated = status.copy(lastSeen = 1_500, rssi = -48)
        assertNotEquals(status, repeated)
        assertTrue(repeated.sameStateAs(status))
    }

    @Test
    fun aDifferentBatteryLevelIsAChange() {
        assertFalse(status.copy(leftBattery = 79).sameStateAs(status))
        assertFalse(status.copy(leftBattery = null).sameStateAs(status))
    }

    @Test
    fun aDifferentConnectionStateIsAChange() {
        assertFalse(status.copy(connectionState = "Music").sameStateAs(status))
    }
}
