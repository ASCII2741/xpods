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

import io.github.ascii2741.xpods.bluetooth.MotionReport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class PostureTrackerTest {

    /** Mostly along the bud's "down" axis with a little "forward": an upright head. */
    private val upright = Triple(0.71f, 0.70f, 0.1f)
    private val forward = upright.copy(third = upright.third + 0.2f)
    private val backward = upright.copy(third = upright.third - 0.2f)

    @Before
    fun setUp() {
        // Also resets PostureTracker; both are process-wide objects.
        HeadTracking.reset()
    }

    @After
    fun tearDown() {
        HeadTracking.reset()
    }

    // Gravity angles

    @Test
    fun equalVectorsGiveZeroFlexion() {
        val calibrated = pitch(upright)
        val current = pitch(upright.copy())

        assertEquals(0f, current - calibrated, 0f)
    }

    @Test
    fun forwardAndBackwardChangesHaveOppositeSigns() {
        val neutral = pitch(upright)
        val towardsForward = pitch(forward) - neutral
        val towardsBackward = pitch(backward) - neutral

        assertTrue(towardsForward > towardsBackward)
        assertTrue("forward: $towardsForward", towardsForward > 0f)
        assertTrue("backward: $towardsBackward", towardsBackward < 0f)
    }

    @Test
    fun sidewaysChangeLeavesPitchWithinOneDegree() {
        val neutral = pitch(upright)
        val neutralRoll = roll(upright)
        for (amount in listOf(-0.3f, 0.3f)) {
            // Along (-0.70, 0.71) in x-y: gSide changes, gDown and gForward stay the same.
            val sideways = Triple(upright.first - 0.70f * amount, upright.second + 0.71f * amount, upright.third)

            assertEquals("pitch, sideways $amount", neutral, pitch(sideways), 1f)
            // The vector really moved: the roll follows the side component.
            assertTrue("roll, sideways $amount", abs(roll(sideways) - neutralRoll) > 10f)
        }
    }

    @Test
    fun zeroVectorGivesZeroWithoutNaN() {
        val (pitch, roll) = PostureTracker.gravityAngles(0f, 0f, 0f)

        assertFalse(pitch.isNaN())
        assertFalse(roll.isNaN())
        assertEquals(0f, pitch, 0f)
        assertEquals(0f, roll, 0f)
    }

    @Test
    fun mapsGravityToPitchAndRollInBudAxes() {
        // Straight down along (0.71, 0.70): level.
        assertEquals(0f, PostureTracker.gravityAngles(0.71f, 0.70f, 0f).first, 0.01f)
        assertEquals(0f, PostureTracker.gravityAngles(0.71f, 0.70f, 0f).second, 0.01f)
        // Only forward: pitch 90.
        assertEquals(90f, PostureTracker.gravityAngles(0f, 0f, 1f).first, 0.01f)
        // Only sideways along (-0.70, 0.71): roll 90.
        assertEquals(90f, PostureTracker.gravityAngles(-0.70f, 0.71f, 0f).second, 0.01f)
    }

    // The tracker

    @Test
    fun flexionIsNullUntilCalibratedThenSigned() {
        report(upright)
        assertNull(PostureTracker.neckFlexionDegrees.value)

        PostureTracker.calibrateUpright()
        // Null until the first report after the calibration.
        assertNull(PostureTracker.neckFlexionDegrees.value)

        report(upright)
        assertEquals(0f, flexion(), 0.001f)

        report(forward)
        val towardsForward = flexion()
        report(backward)
        val towardsBackward = flexion()
        assertTrue("forward: $towardsForward", towardsForward > 1f)
        assertTrue("backward: $towardsBackward", towardsBackward < -1f)
    }

    @Test
    fun calibratingBeforeAnyReportUsesTheNextReport() {
        PostureTracker.calibrateUpright()
        assertNull(PostureTracker.neckFlexionDegrees.value)

        report(forward)
        assertEquals(0f, flexion(), 0.001f)

        report(upright)
        assertTrue(flexion() < 0f)
    }

    @Test
    fun calibratingWithAnOldReportUsesTheNextReport() {
        report(forward)

        // A report older than the stale limit is not taken as upright.
        PostureTracker.calibrateUpright(afterStaleLimit())
        assertNull(PostureTracker.neckFlexionDegrees.value)

        report(upright)
        assertEquals(0f, flexion(), 0.001f)
        report(forward)
        assertTrue(flexion() > 1f)
    }

    @Test
    fun reportsGoStaleAfterTheLimit() {
        assertFalse(PostureTracker.hasRecentReport())

        report(upright)

        assertTrue(PostureTracker.hasRecentReport())
        assertFalse(PostureTracker.hasRecentReport(afterStaleLimit()))
    }

    @Test
    fun resetForgetsTheCalibration() {
        report(upright)
        PostureTracker.calibrateUpright()
        report(forward)
        assertNotNull(PostureTracker.neckFlexionDegrees.value)
        assertTrue(PostureTracker.hasRecentReport())

        PostureTracker.reset()

        assertNull(PostureTracker.neckFlexionDegrees.value)
        assertFalse(PostureTracker.hasRecentReport())
        report(forward)
        assertNull(PostureTracker.neckFlexionDegrees.value)
    }

    @Test
    fun ignoresReportsTooShortForTheFilteredAcceleration() {
        val full = packet(forward)

        PostureTracker.onReport(full.copyOf(OFFSET + 40), OFFSET)
        PostureTracker.onReport(full, -1)
        assertFalse(PostureTracker.hasRecentReport())

        // The last value read is the s16 at report + 39..40.
        PostureTracker.onReport(full.copyOf(OFFSET + 41), OFFSET)
        assertTrue(PostureTracker.hasRecentReport())
    }

    @Test
    fun headTrackingFeedsAndResetsTheTracker() {
        // A legacy-shaped frame whose protobuf does not parse, so the report sits at offset 32.
        val uprightFrame = legacyFrame(upright)
        val forwardFrame = legacyFrame(forward)

        // Includes the reports that calibrate HeadTracking's own orientation.
        HeadTracking.processPacket(uprightFrame)
        assertTrue(PostureTracker.hasRecentReport())
        PostureTracker.calibrateUpright()
        HeadTracking.processPacket(uprightFrame)
        assertEquals(0f, flexion(), 0.001f)
        HeadTracking.processPacket(forwardFrame)
        assertTrue(flexion() > 1f)

        HeadTracking.reset()

        assertNull(PostureTracker.neckFlexionDegrees.value)
        assertFalse(PostureTracker.hasRecentReport())
    }

    // The slouch warning

    @Test
    fun slouchWarningNeedsThirtySecondsAboveTwentyDegrees() {
        val timer = SlouchTimer()

        assertFalse(timer.update(25f, 1_000))
        assertFalse(timer.update(25f, 30_999))
        assertTrue(timer.update(25f, 31_000))
        assertTrue(timer.update(40f, 45_000))
    }

    @Test
    fun slouchWarningStartsOverAtTheThresholdOrWithoutAValue() {
        val timer = SlouchTimer()
        timer.update(25f, 0)
        assertTrue(timer.update(25f, 30_000))

        assertFalse(timer.update(20f, 31_000))
        assertFalse(timer.update(25f, 32_000))
        assertFalse(timer.update(25f, 61_999))
        assertTrue(timer.update(25f, 62_000))

        assertFalse(timer.update(null, 63_000))
        assertFalse(timer.update(25f, 64_000))
        assertFalse(timer.update(Float.NaN, 70_000))
        assertFalse(timer.update(25f, 95_000))
    }

    @Test
    fun lookingUpNeverWarns() {
        val timer = SlouchTimer()

        assertFalse(timer.update(-40f, 0))
        assertFalse(timer.update(-40f, 120_000))
    }

    private fun pitch(g: Triple<Float, Float, Float>): Float =
        PostureTracker.gravityAngles(g.first, g.second, g.third).first

    private fun roll(g: Triple<Float, Float, Float>): Float =
        PostureTracker.gravityAngles(g.first, g.second, g.third).second

    private fun flexion(): Float {
        val value = PostureTracker.neckFlexionDegrees.value
        assertNotNull("no flexion value", value)
        return value!!
    }

    private fun afterStaleLimit(): Long =
        System.nanoTime() + (PostureTracker.STALE_AFTER_MILLIS + 1_000) * 1_000_000

    private fun report(g: Triple<Float, Float, Float>) = PostureTracker.onReport(packet(g), OFFSET)

    /** A motion report at [OFFSET] with [g] (in g) as the filtered acceleration at report + 35. */
    private fun packet(g: Triple<Float, Float, Float>): ByteArray =
        ByteArray(OFFSET + REPORT_SIZE).also { putGravity(it, OFFSET, g) }

    /** 04 00 04 00 17 00, SensorDataWX, message length 0x44, then 68 bytes that are not a protobuf. */
    private fun legacyFrame(g: Triple<Float, Float, Float>): ByteArray {
        val header = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x17, 0x00, 0x00, 0x00, 0x10, 0x00, 0x44, 0x00)
        val packet = header + ByteArray(0x44)
        putGravity(packet, MotionReport.LEGACY_FALLBACK_OFFSET, g)
        assertEquals(MotionReport.LEGACY_FALLBACK_OFFSET, MotionReport.reportOffset(packet))
        return packet
    }

    private fun putGravity(bytes: ByteArray, reportOffset: Int, g: Triple<Float, Float, Float>) {
        putS16(bytes, reportOffset + 35, (g.first * 1024).roundToInt())
        putS16(bytes, reportOffset + 37, (g.second * 1024).roundToInt())
        putS16(bytes, reportOffset + 39, (g.third * 1024).roundToInt())
    }

    private fun putS16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value shr 8).toByte()
    }

    private companion object {
        /** Where the report starts in a version-3 frame with a one-byte sequence. */
        const val OFFSET = 31
        const val REPORT_SIZE = 49
    }
}
