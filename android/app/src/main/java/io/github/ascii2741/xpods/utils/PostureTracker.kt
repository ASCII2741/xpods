/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2026 notice.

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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.github.ascii2741.xpods.bluetooth.MotionReport
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Estimates neck posture from AirPods motion reports.
 *
 * Every motion report carries a filtered acceleration (gravity) vector: three signed 16-bit values
 * at report + 35, + 37 and + 39 in units of 1/1024 g. Its pitch is compared with the pitch saved
 * by [calibrateUpright]. Reports arrive only while head tracking runs. The values stay in
 * memory and are never logged or stored.
 *
 * Positive flexion means looking down. The Head Tracking device check confirms the sign.
 */
object PostureTracker {
    /** Neck flexion above this angle counts as slouching. */
    const val SLOUCH_THRESHOLD_DEGREES = 20f

    /** How long the flexion has to stay above the threshold before the Head Tracking screen warns. */
    const val SLOUCH_HOLD_MILLIS = 30_000L

    /** Reports arrive about 25 times a second; none for this long means the stream has stopped. */
    internal const val STALE_AFTER_MILLIS = 2_000L

    private const val FILTERED_ACCELERATION_OFFSET = 35
    private const val FILTERED_ACCELERATION_END = FILTERED_ACCELERATION_OFFSET + 6
    private const val ACCELERATION_SCALE = 1f / 1024f

    private val lock = Any()
    private var lastPitch: Float? = null
    private var lastReportNanos = 0L
    private var neutralPitch: Float? = null
    private var calibrationPending = false

    private val _neckFlexionDegrees = MutableStateFlow<Float?>(null)

    /**
     * Positive = looking down relative to the calibrated pose. Null until a report arrives after
     * [calibrateUpright], and again after [reset] (which forgets the calibration).
     */
    val neckFlexionDegrees: StateFlow<Float?> = _neckFlexionDegrees.asStateFlow()

    /** [reportOffset] is report[0] inside [packet] (MotionReport.reportOffset); short packets are ignored. */
    fun onReport(packet: ByteArray, reportOffset: Int) {
        if (reportOffset < 0 || reportOffset + FILTERED_ACCELERATION_END > packet.size) return
        val base = reportOffset + FILTERED_ACCELERATION_OFFSET
        val gx = MotionReport.s16(packet, base) * ACCELERATION_SCALE
        val gy = MotionReport.s16(packet, base + 2) * ACCELERATION_SCALE
        val gz = MotionReport.s16(packet, base + 4) * ACCELERATION_SCALE
        val pitch = gravityAngles(gx, gy, gz).first
        synchronized(lock) {
            lastPitch = pitch
            lastReportNanos = System.nanoTime()
            if (calibrationPending) {
                neutralPitch = pitch
                calibrationPending = false
            }
            _neckFlexionDegrees.value = neutralPitch?.let { pitch - it }
        }
    }

    /**
     * Saves the current pitch as upright. Without a recent report the next report is used instead.
     * The flexion reads null until the next report arrives.
     */
    fun calibrateUpright() = calibrateUpright(System.nanoTime())

    /** [calibrateUpright] at [nowNanos] (System.nanoTime), for tests. */
    internal fun calibrateUpright(nowNanos: Long) {
        synchronized(lock) {
            val current = lastPitch?.takeIf { isFresh(nowNanos) }
            neutralPitch = current
            calibrationPending = current == null
            _neckFlexionDegrees.value = null
        }
    }

    /** Forgets the reports and the calibration. Called when head tracking starts again. */
    fun reset() {
        synchronized(lock) {
            lastPitch = null
            lastReportNanos = 0L
            neutralPitch = null
            calibrationPending = false
            _neckFlexionDegrees.value = null
        }
    }

    /** False when no report arrived within [STALE_AFTER_MILLIS], so the last value is out of date. */
    internal fun hasRecentReport(nowNanos: Long = System.nanoTime()): Boolean =
        synchronized(lock) { isFresh(nowNanos) }

    /** Caller holds [lock]. */
    private fun isFresh(nowNanos: Long): Boolean =
        lastPitch != null && nowNanos - lastReportNanos <= STALE_AFTER_MILLIS * 1_000_000L

    /**
     * Returns pitch and roll in degrees for a gravity vector in the bud's axes.
     * The zero vector gives (0, 0).
     */
    internal fun gravityAngles(gx: Float, gy: Float, gz: Float): Pair<Float, Float> {
        val gDown = (gx * 0.71f) + (gy * 0.70f)
        val gForward = gz
        val gSide = (-gx * 0.70f) + (gy * 0.71f)

        val absolutePitchDeg = Math.toDegrees(
            atan2(gForward.toDouble(), sqrt((gDown * gDown + gSide * gSide).toDouble()))
        ).toFloat()

        val absoluteRollDeg = Math.toDegrees(
            atan2(gSide.toDouble(), gDown.toDouble())
        ).toFloat()

        return Pair(absolutePitchDeg, absoluteRollDeg)
    }
}

/**
 * The Head Tracking screen's posture warning: true once the flexion has stayed above
 * [thresholdDegrees] for [holdMillis]. A missing value (not calibrated, or no recent report) or one
 * at or below the threshold starts the wait again.
 */
internal class SlouchTimer(
    private val thresholdDegrees: Float = PostureTracker.SLOUCH_THRESHOLD_DEGREES,
    private val holdMillis: Long = PostureTracker.SLOUCH_HOLD_MILLIS
) {
    private var since: Long? = null

    fun update(flexionDegrees: Float?, nowMillis: Long): Boolean {
        if (flexionDegrees == null || flexionDegrees.isNaN() || flexionDegrees <= thresholdDegrees) {
            since = null
            return false
        }
        val start = since ?: nowMillis.also { since = it }
        return nowMillis - start >= holdMillis
    }
}
