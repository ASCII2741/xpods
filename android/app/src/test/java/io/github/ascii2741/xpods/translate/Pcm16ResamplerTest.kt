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

package io.github.ascii2741.xpods.translate

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Pcm16ResamplerTest {

    /** Deterministic, speech-like amplitude spread over the whole PCM16 range. */
    private fun signal(size: Int) = ShortArray(size) { ((it * 7919L) % 60001 - 30000).toInt().toShort() }

    private fun chunked(resampler: Pcm16Resampler, input: ShortArray, sizes: List<Int>): ShortArray {
        var start = 0
        val parts = sizes.map { size ->
            resampler.process(input.copyOfRange(start, start + size)).also { start += size }
        }
        assertEquals(input.size, start)
        return parts.fold(ShortArray(0)) { all, part -> all + part }
    }

    @Test
    fun downsamples480SamplesAt48kTo160() {
        assertEquals(160, Pcm16Resampler(48_000, 16_000).process(ShortArray(480)).size)
    }

    @Test
    fun constantSignalStaysConstant() {
        for (value in listOf(1234, -1234, Short.MAX_VALUE.toInt(), Short.MIN_VALUE.toInt())) {
            val output = Pcm16Resampler(48_000).process(ShortArray(480) { value.toShort() })
            assertEquals(160, output.size)
            assertTrue("constant $value changed", output.all { it.toInt() == value })
        }
    }

    @Test
    fun alternatingSignalIsLowPassed() {
        val input = ShortArray(480) { (if (it % 2 == 0) 1000 else -1000).toShort() }
        val output = Pcm16Resampler(48_000, 16_000).process(input)
        assertEquals(160, output.size)
        output.forEach { assertTrue("sample $it not attenuated", abs(it.toInt()) < 400) }
    }

    @Test
    fun chunkedProcessingMatchesOneShotForThreeToOne() {
        val input = signal(480)
        val oneShot = Pcm16Resampler(48_000, 16_000).process(input)
        val inChunks = chunked(Pcm16Resampler(48_000, 16_000), input, listOf(7, 100, 373))
        assertEquals(160, oneShot.size)
        assertArrayEquals(oneShot, inChunks)
    }

    @Test
    fun equalRatesReturnTheInput() {
        val input = shortArrayOf(0, 1, -2, 3, Short.MAX_VALUE, Short.MIN_VALUE)
        assertArrayEquals(input, Pcm16Resampler(16_000, 16_000).process(input))
        assertArrayEquals(input, Pcm16Resampler(16_000).process(input))
    }

    @Test
    fun emptyInputGivesEmptyOutput() {
        assertEquals(0, Pcm16Resampler(48_000).process(ShortArray(0)).size)
        assertEquals(0, Pcm16Resampler(44_100).process(ShortArray(0)).size)
        assertEquals(0, Pcm16Resampler(8_000).process(ShortArray(0)).size)
    }

    @Test
    fun upsamplingInterpolatesLinearlyAcrossChunks() {
        val oneShot = Pcm16Resampler(8_000, 16_000).process(shortArrayOf(0, 100, 200, 300))
        assertArrayEquals(shortArrayOf(0, 50, 100, 150, 200, 250), oneShot)

        val resampler = Pcm16Resampler(8_000, 16_000)
        assertArrayEquals(shortArrayOf(0, 50), resampler.process(shortArrayOf(0, 100)))
        assertArrayEquals(shortArrayOf(100, 150, 200, 250), resampler.process(shortArrayOf(200, 300)))
    }

    @Test
    fun nonIntegerRatioKeepsConstantAndLength() {
        val output = Pcm16Resampler(44_100, 16_000).process(ShortArray(4_410) { 500.toShort() })
        assertEquals(1_600, output.size)
        assertTrue(output.all { it.toInt() == 500 })
    }

    @Test
    fun nonIntegerRatioChunkedMatchesOneShot() {
        val input = signal(4_410)
        val oneShot = Pcm16Resampler(44_100, 16_000).process(input)
        val inChunks = chunked(Pcm16Resampler(44_100, 16_000), input, listOf(1, 999, 2_000, 1_410))
        assertEquals(1_600, oneShot.size)
        assertArrayEquals(oneShot, inChunks)
    }
}
