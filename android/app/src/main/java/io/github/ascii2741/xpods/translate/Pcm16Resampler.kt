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

import kotlin.math.roundToInt

/**
 * Streaming sample-rate converter for mono PCM16 speech, e.g. the 48 kHz AirPods microphone to
 * the 16 kHz a speech recognizer expects.
 *
 * - Equal rates: the input is returned unchanged.
 * - [inRate] an integer multiple of [outRate] (48 000 -> 16 000): each output sample is the
 *   average of one group of inRate / outRate input samples (a box low-pass before decimation).
 *   An incomplete group is carried to the next call.
 * - Any other ratio: when downsampling, a moving average over round(inRate / outRate) samples,
 *   then linear interpolation at a carried fractional position.
 *
 * All arithmetic is integer, so feeding the input in chunks gives exactly the same output as one
 * call. Not thread-safe; use one instance per stream.
 */
class Pcm16Resampler(private val inRate: Int, private val outRate: Int = 16_000) {

    init {
        require(inRate > 0 && outRate > 0) { "Sample rates must be positive" }
    }

    /** Input samples per output sample when [inRate] is an integer multiple of [outRate], else 0. */
    private val factor = if (inRate > outRate && inRate % outRate == 0) inRate / outRate else 0

    // Integer ratio: running sum and size of the group that is still incomplete.
    private var groupSum = 0L
    private var groupSize = 0

    // Other ratios, step 1: moving average over the most recent `window` input samples.
    private val window = if (inRate > outRate) maxOf(1, (inRate.toDouble() / outRate).roundToInt()) else 1
    private val ring = IntArray(window)
    private var ringIndex = 0
    private var ringFilled = 0
    private var ringSum = 0L

    // Other ratios, step 2: linear interpolation. [position] counts in 1/outRate of an input
    // sample and is relative to [last], the final smoothed sample of the previous call.
    private var hasLast = false
    private var last = 0
    private var position = 0L

    fun process(input: ShortArray): ShortArray = when {
        inRate == outRate -> input.copyOf()
        factor > 0 -> decimate(input)
        else -> interpolate(smooth(input))
    }

    private fun decimate(input: ShortArray): ShortArray {
        val output = ShortArray((groupSize + input.size) / factor)
        var count = 0
        for (sample in input) {
            groupSum += sample
            groupSize++
            if (groupSize == factor) {
                output[count++] = roundDiv(groupSum, factor.toLong()).toInt().toShort()
                groupSum = 0
                groupSize = 0
            }
        }
        return output
    }

    /** Moving average; at the start of the stream it averages the samples seen so far. */
    private fun smooth(input: ShortArray): IntArray {
        if (window == 1) return IntArray(input.size) { input[it].toInt() }
        return IntArray(input.size) { i ->
            val sample = input[i].toInt()
            // Slots not filled yet hold 0, so subtracting them changes nothing.
            ringSum += sample - ring[ringIndex]
            ring[ringIndex] = sample
            ringIndex = (ringIndex + 1) % window
            if (ringFilled < window) ringFilled++
            roundDiv(ringSum, ringFilled.toLong()).toInt()
        }
    }

    private fun interpolate(samples: IntArray): ShortArray {
        // Interpolation points: [last] (from the previous call, if any) followed by samples.
        val offset = if (hasLast) 1 else 0
        val points = samples.size + offset
        if (points == 0) return ShortArray(0)
        fun at(index: Int): Int = if (index < offset) last else samples[index - offset]

        val capacity = ((points.toLong() * outRate - position) / inRate + 1).coerceAtLeast(0)
        val output = ShortArray(capacity.toInt())
        var count = 0
        while (true) {
            val index = (position / outRate).toInt()
            // The point after `index` must be known; otherwise this sample waits for the next call.
            if (index + 1 >= points) break
            val fraction = position % outRate
            val a = at(index).toLong()
            val b = at(index + 1).toLong()
            output[count++] = roundDiv(a * outRate + (b - a) * fraction, outRate.toLong()).toInt().toShort()
            position += inRate
        }
        last = at(points - 1)
        hasLast = true
        position -= (points - 1).toLong() * outRate
        return if (count == output.size) output else output.copyOf(count)
    }

    /** [numerator] / [denominator] rounded to the nearest integer, halves up. [denominator] > 0. */
    private fun roundDiv(numerator: Long, denominator: Long): Long =
        Math.floorDiv(2 * numerator + denominator, 2 * denominator)
}
