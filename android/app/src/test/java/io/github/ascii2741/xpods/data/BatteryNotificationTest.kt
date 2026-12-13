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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryNotificationTest {
    private fun packet(vararg entries: Int): ByteArray {
        require(entries.size % 3 == 0)
        val body = entries.toList().chunked(3).flatMap { (component, level, status) -> listOf(component, 1, level, status, 1) }
        return (listOf(4, 0, 4, 0, 4, 0, entries.size / 3) + body).map { it.toByte() }.toByteArray()
    }

    private fun parsed(data: ByteArray) = AirPodsNotifications.BatteryNotification().apply { setBattery(data) }.getBattery()

    @Test
    fun threeEntryPacketsParseAsBefore() {
        // The packet from docs/AAP Definitions.md: right, left, case.
        val doc = byteArrayOf(4, 0, 4, 0, 4, 0, 3, 2, 1, 0x64, 2, 1, 4, 1, 0x63, 1, 1, 8, 1, 0x11, 2, 1)
        assertEquals(22, doc.size)
        assertEquals(
            listOf(
                Battery(BatteryComponent.LEFT, 99, BatteryStatus.CHARGING),
                Battery(BatteryComponent.RIGHT, 100, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.CASE, 17, BatteryStatus.NOT_CHARGING)
            ),
            parsed(doc)
        )
        // Left, right, case with a disconnected case and a -1 level, kept as sent.
        assertEquals(
            listOf(
                Battery(BatteryComponent.LEFT, 80, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.RIGHT, -1, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.CASE, 0, BatteryStatus.DISCONNECTED)
            ),
            parsed(packet(4, 80, 2, 2, 0xFF, 2, 8, 0, 4))
        )
    }

    @Test
    fun aSingleBatteryHeadsetShowsAsTheLeftBudOnly() {
        val data = packet(1, 55, 2)
        assertEquals(12, data.size)
        assertEquals(
            listOf(
                Battery(BatteryComponent.LEFT, 55, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.RIGHT, 0, BatteryStatus.DISCONNECTED),
                Battery(BatteryComponent.CASE, 0, BatteryStatus.DISCONNECTED)
            ),
            parsed(data)
        )
    }

    @Test
    fun anyCountPlacesEntriesByComponentAndClearsMissingOnes() {
        val notification = AirPodsNotifications.BatteryNotification()
        notification.setBattery(packet(4, 80, 2, 2, 70, 2, 8, 60, 1))
        notification.setBattery(packet(8, 50, 1, 2, 40, 1))
        assertEquals(
            listOf(
                Battery(BatteryComponent.LEFT, 0, BatteryStatus.DISCONNECTED),
                Battery(BatteryComponent.RIGHT, 40, BatteryStatus.CHARGING),
                Battery(BatteryComponent.CASE, 50, BatteryStatus.CHARGING)
            ),
            notification.getBattery()
        )
    }

    @Test
    fun anUnknownComponentInAMultiEntryPacketKeepsTheRealLeftBud() {
        assertEquals(
            listOf(
                Battery(BatteryComponent.LEFT, 80, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.RIGHT, 70, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.CASE, 60, BatteryStatus.CHARGING)
            ),
            parsed(packet(2, 70, 2, 4, 80, 2, 8, 60, 1, 1, 5, 2))
        )
    }

    @Test
    fun packetsWhoseLengthDoesNotMatchTheCountAreIgnored() {
        val notification = AirPodsNotifications.BatteryNotification()
        notification.setBattery(packet(4, 80, 2, 2, 70, 2, 8, 60, 1))
        val before = notification.getBattery()
        val good = packet(4, 10, 2, 2, 10, 2, 8, 10, 2)
        for (bad in listOf(
            good.copyOf(21),
            good.copyOf(23),
            good.clone().apply { this[6] = 2 },
            good.clone().apply { this[6] = 0 },
            good.copyOf(7).apply { this[6] = 0 },
            good.copyOf(6)
        )) {
            notification.setBattery(bad)
            assertFalse(notification.isBatteryData(bad))
        }
        assertEquals(before, notification.getBattery())
        assertTrue(notification.isBatteryData(good))
        assertTrue(notification.isBatteryData(packet(1, 55, 2)))
        assertFalse(notification.isBatteryData(good.clone().apply { this[5] = 1 }))
    }

    @Test
    fun bleOnlyUnknownLevelsAreDisconnected() {
        val notification = AirPodsNotifications.BatteryNotification()
        notification.setBatteryDirect(
            leftLevel = 40, leftCharging = true,
            rightLevel = null, rightCharging = true,
            caseLevel = null, caseCharging = false
        )
        assertEquals(
            listOf(
                Battery(BatteryComponent.LEFT, 40, BatteryStatus.CHARGING),
                Battery(BatteryComponent.RIGHT, 0, BatteryStatus.DISCONNECTED),
                Battery(BatteryComponent.CASE, 0, BatteryStatus.DISCONNECTED)
            ),
            notification.getBattery()
        )
    }
}
