/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2025 notice.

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

import android.os.Parcelable
import android.util.Log
import kotlinx.parcelize.Parcelize
import io.github.ascii2741.xpods.bluetooth.MotionReport

// TODO: Remove everything but Battery-related stuff

enum class Enums(val value: ByteArray) {
    NOISE_CANCELLATION(byteArrayOf(0x0d)),
    PREFIX(byteArrayOf(0x04, 0x00, 0x04, 0x00)),
    SETTINGS(byteArrayOf(0x09, 0x00)),
    NOISE_CANCELLATION_PREFIX(PREFIX.value + SETTINGS.value + NOISE_CANCELLATION.value),
    CONVERSATION_AWARENESS_RECEIVE_PREFIX(PREFIX.value + byteArrayOf(0x4b, 0x00, 0x02, 0x00)),
}

object BatteryComponent {
    const val LEFT = 4
    const val RIGHT = 2
    const val CASE = 8
}

object BatteryStatus {
    const val CHARGING = 1
    const val NOT_CHARGING = 2
    const val DISCONNECTED = 4
    const val OPTIMIZED_CHARGING = 5
}

@Parcelize
data class Battery(
    val component: Int,
    val level: Int,
    val status: Int,
    /** When the case's own BLE advert supplied this entry (epoch ms); 0 = live from the buds. */
    val seenAtMillis: Long = 0
) : Parcelable {
    fun getComponentName(): String? {
        return when (component) {
            BatteryComponent.LEFT -> "LEFT"
            BatteryComponent.RIGHT -> "RIGHT"
            BatteryComponent.CASE -> "CASE"
            else -> null
        }
    }

    fun getStatusName(): String? {
        return when (status) {
            BatteryStatus.CHARGING -> "CHARGING"
            BatteryStatus.NOT_CHARGING -> "NOT_CHARGING"
            BatteryStatus.DISCONNECTED -> "DISCONNECTED"
            BatteryStatus.OPTIMIZED_CHARGING -> "OPTIMIZED_CHARGING"
            else -> null
        }
    }
}

enum class NoiseControlMode {
    OFF,  NOISE_CANCELLATION, TRANSPARENCY, ADAPTIVE
}

class AirPodsNotifications {
    companion object {
        const val AIRPODS_CONNECTED = "io.github.ascii2741.xpods.AIRPODS_CONNECTED"
        const val AIRPODS_L2CAP_CONNECTED = "io.github.ascii2741.xpods.AIRPODS_CONNECTED"
        const val AIRPODS_DATA = "io.github.ascii2741.xpods.AIRPODS_DATA"
        const val EAR_DETECTION_DATA = "io.github.ascii2741.xpods.EAR_DETECTION_DATA"
        const val ANC_DATA = "io.github.ascii2741.xpods.ANC_DATA"
        const val BATTERY_DATA = "io.github.ascii2741.xpods.BATTERY_DATA"
        const val CA_DATA = "io.github.ascii2741.xpods.CA_DATA"
        const val AIRPODS_DISCONNECTED = "io.github.ascii2741.xpods.AIRPODS_DISCONNECTED"
        const val AIRPODS_CONNECTION_DETECTED = "io.github.ascii2741.xpods.AIRPODS_CONNECTION_DETECTED"
        const val DISCONNECT_RECEIVERS = "io.github.ascii2741.xpods.DISCONNECT_RECEIVERS"
        const val EQ_DATA = "io.github.ascii2741.xpods.HEADPHONE_ACCOMMODATION"
        const val AIRPODS_INFORMATION_UPDATED = "io.github.ascii2741.xpods.AIRPODS_INFORMATION_UPDATED"
    }

    class EarDetection {
        private val notificationBit = 6.toByte()
        private val notificationPrefix = Enums.PREFIX.value + notificationBit

        var status: List<Byte> = listOf(0x01, 0x01)

        fun setStatus(data: ByteArray) {
            status = listOf(data[6], data[7])
        }

        fun isEarDetectionData(data: ByteArray): Boolean {
            if (data.size != 8) {
                return false
            }
            val prefixHex = notificationPrefix.joinToString("") { "%02x".format(it) }
            val dataHex = data.joinToString("") { "%02x".format(it) }
            return dataHex.startsWith(prefixHex)
        }
    }

    class ANC {
        private val notificationPrefix = Enums.NOISE_CANCELLATION_PREFIX.value

        var status: Int = 1
            private set

        fun isANCData(data: ByteArray): Boolean {
            if (data.size != 11) {
                return false
            }
            val prefixHex = notificationPrefix.joinToString("") { "%02x".format(it) }
            val dataHex = data.joinToString("") { "%02x".format(it) }
            return dataHex.startsWith(prefixHex)
        }

        fun setStatus(data: ByteArray) {
            when (data.size) {
                // if the whole packet is given
                11 -> {
                    status = data[7].toInt()
                }
                // if only the data is given
                1 -> {
                    status = data[0].toInt()
                }
                // if the value of control command is given
                4 -> {
                    status = data[0].toInt()
                }
                else -> {
                    Log.d("ANC", "Invalid ANC data size: ${data.size}")
                }
            }
        }

        val name: String =
            when (status) {
                1 -> "OFF"
                2 -> "ON"
                3 -> "TRANSPARENCY"
                4 -> "ADAPTIVE"
                else -> "UNKNOWN"
            }

    }

    class BatteryNotification {
        private var first: Battery = Battery(BatteryComponent.LEFT, 0, BatteryStatus.DISCONNECTED)
        private var second: Battery = Battery(BatteryComponent.RIGHT, 0, BatteryStatus.DISCONNECTED)
        private var case: Battery = Battery(BatteryComponent.CASE, 0, BatteryStatus.DISCONNECTED)

        fun isBatteryData(data: ByteArray): Boolean =
            data.joinToString("") { "%02x".format(it) }.startsWith("040004000400") && entryCount(data) != null

        /** The count byte (index 6) when the packet holds exactly that many 5-byte entries, else null. */
        private fun entryCount(data: ByteArray): Int? {
            if (data.size < 7) return null
            val count = data[6].toInt() and 0xFF
            return count.takeIf { it > 0 && data.size == 7 + 5 * it }
        }

        /** Levels from BLE adverts; a null (unknown) level becomes a DISCONNECTED entry. */
        fun setBatteryDirect(
            leftLevel: Int?,
            leftCharging: Boolean,
            rightLevel: Int?,
            rightCharging: Boolean,
            caseLevel: Int?,
            caseCharging: Boolean
        ) {
            first = direct(BatteryComponent.LEFT, leftLevel, leftCharging)
            second = direct(BatteryComponent.RIGHT, rightLevel, rightCharging)
            case = direct(BatteryComponent.CASE, caseLevel, caseCharging)
        }

        private fun direct(component: Int, level: Int?, charging: Boolean) =
            if (level == null) {
                Battery(component, 0, BatteryStatus.DISCONNECTED)
            } else {
                Battery(component, level, if (charging) BatteryStatus.CHARGING else BatteryStatus.NOT_CHARGING)
            }

        /**
         * Entries are [component] 01 [level] [status] 01 after the count byte; each lands in the slot
         * of its component, and a slot with no entry becomes DISCONNECTED. Levels are taken as sent
         * (a -1 level is kept, as before).
         */
        fun setBattery(data: ByteArray) {
            val count = entryCount(data) ?: return
            var left = Battery(BatteryComponent.LEFT, 0, BatteryStatus.DISCONNECTED)
            var right = Battery(BatteryComponent.RIGHT, 0, BatteryStatus.DISCONNECTED)
            var caseEntry = Battery(BatteryComponent.CASE, 0, BatteryStatus.DISCONNECTED)
            for (i in 0 until count) {
                val at = 7 + 5 * i
                val level = data[at + 2].toInt()
                val status = data[at + 3].toInt()
                when (data[at].toInt()) {
                    BatteryComponent.RIGHT -> right = Battery(BatteryComponent.RIGHT, level, status)
                    BatteryComponent.CASE -> caseEntry = Battery(BatteryComponent.CASE, level, status)
                    BatteryComponent.LEFT -> left = Battery(BatteryComponent.LEFT, level, status)
                    // The one battery of a single-entry packet (a headset such as AirPods Max) is shown
                    // as the left bud, so the app shows its level and alerts once. In-app only: on
                    // privileged installs the system battery takes the min with the empty right slot (0%).
                    // In a multi-entry packet an unknown component is ignored so it never overwrites the
                    // real left bud.
                    else -> if (count == 1) left = Battery(BatteryComponent.LEFT, level, status)
                }
            }
            first = left
            second = right
            case = caseEntry
        }

        fun getBattery(): List<Battery> {
            val left = if (first.component == BatteryComponent.LEFT) first else second
            val right = if (first.component == BatteryComponent.LEFT) second else first
            return listOf(left, right, case)
        }
    }

    class ConversationAwarenessNotification {
        @Suppress("PrivatePropertyName")
        private val NOTIFICATION_PREFIX = Enums.CONVERSATION_AWARENESS_RECEIVE_PREFIX.value

        var status: Byte = 0
            private set

        fun isConversationAwarenessData(data: ByteArray): Boolean {
            if (data.size != 10) {
                return false
            }
            val prefixHex = NOTIFICATION_PREFIX.joinToString("") { "%02x".format(it) }
            val dataHex = data.joinToString("") { "%02x".format(it) }
            return dataHex.startsWith(prefixHex)
        }

        fun setData(data: ByteArray) {
            status = data[9]
        }
    }
}

/** True for RTBuddy motion reports; see [MotionReport.reportOffset]. */
fun isHeadTrackingData(data: ByteArray): Boolean {
    return MotionReport.reportOffset(data) != null
}
