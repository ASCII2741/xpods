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

package io.github.ascii2741.xpods.utils

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.github.ascii2741.xpods.bluetooth.MotionReport
import kotlin.math.roundToInt

data class Orientation(val pitch: Float = 0f, val yaw: Float = 0f)
data class Acceleration(val vertical: Float = 0f, val horizontal: Float = 0f)

object HeadTracking {
    private val _orientation = MutableStateFlow(Orientation())
    val orientation = _orientation.asStateFlow()

    private val _acceleration = MutableStateFlow(Acceleration())
    val acceleration = _acceleration.asStateFlow()

    private val calibrationSamples = mutableListOf<Triple<Int, Int, Int>>()
    private var isCalibrated = false
    private var o1Neutral = 19000
    private var o2Neutral = 0
    private var o3Neutral = 0

    private const val CALIBRATION_SAMPLE_COUNT = 10
    private const val ORIENTATION_OFFSET = 5500

    fun processPacket(packet: ByteArray) {
        // With the legacy offset 32 these are bytes 43, 45, 47, 51 and 53 as before.
        val base = MotionReport.reportOffset(packet) ?: return
        if (base + 23 > packet.size) return
        val o1 = MotionReport.s16(packet, base + 11)
        val o2 = MotionReport.s16(packet, base + 13)
        val o3 = MotionReport.s16(packet, base + 15)

        val horizontalAccel = MotionReport.s16(packet, base + 19).toFloat()
        val verticalAccel = MotionReport.s16(packet, base + 21).toFloat()

        if (!isCalibrated) {
            calibrationSamples.add(Triple(o1, o2, o3))
            if (calibrationSamples.size >= CALIBRATION_SAMPLE_COUNT) {
                calibrate()
            }
        } else {
            val orientation = calculateOrientation(o1, o2, o3)
            _orientation.value = orientation

            _acceleration.value = Acceleration(verticalAccel, horizontalAccel)
        }

        // Every report, also the ones that calibrate the orientation above. PostureTracker reads
        // the filtered acceleration at base + 35..40 and checks the length itself.
        PostureTracker.onReport(packet, base)
    }

    private fun calibrate() {
        if (calibrationSamples.size < 3) return

        // Add offset during calibration
        o1Neutral = calibrationSamples.map { it.first + ORIENTATION_OFFSET }.average().roundToInt()
        o2Neutral = calibrationSamples.map { it.second + ORIENTATION_OFFSET }.average().roundToInt()
        o3Neutral = calibrationSamples.map { it.third + ORIENTATION_OFFSET }.average().roundToInt()

        isCalibrated = true
    }

    @Suppress("UnusedVariable")
    private fun calculateOrientation(o1: Int, o2: Int, o3: Int): Orientation {
        if (!isCalibrated) return Orientation()

        val o1Norm = (o1 + ORIENTATION_OFFSET) - o1Neutral
        val o2Norm = (o2 + ORIENTATION_OFFSET) - o2Neutral
        val o3Norm = (o3 + ORIENTATION_OFFSET) - o3Neutral

        val pitch = (o2Norm + o3Norm) / 2f / 32000f * 180f
        val yaw = (o2Norm - o3Norm) / 2f / 32000f * 180f

        return Orientation(pitch, yaw)
    }

    fun reset() {
        calibrationSamples.clear()
        isCalibrated = false
        _orientation.value = Orientation()
        _acceleration.value = Acceleration()
        PostureTracker.reset()
    }
}
