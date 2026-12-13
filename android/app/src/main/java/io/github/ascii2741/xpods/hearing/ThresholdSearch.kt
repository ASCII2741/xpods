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

package io.github.ascii2741.xpods.hearing

/**
 * Threshold search for one ear at one frequency: a down-10 / up-5 staircase (modified
 * Hughson-Westlake) over a relative level in dB below digital full scale. These levels depend
 * on this phone, these AirPods and the media volume; they are not calibrated hearing levels.
 *
 * Present a tone at [currentDb], then report the answer with [onResponse]. A heard tone moves the
 * level down by [STEP_DOWN_DB], a missed one moves it up by [STEP_UP_DB], always within
 * [minDb]..[maxDb]. A presentation is ascending when it follows a missed tone. The [result] is
 * the lowest level heard on at least [REQUIRED_HITS] ascending presentations. A tone heard at
 * [minDb] counts as ascending too, because the search cannot go any lower.
 *
 * After [MAX_PRESENTATIONS] answers without a result the search gives up. The result is then the
 * lowest level heard on one ascending presentation, so a single wrong answer near the floor does
 * not turn into the worst possible value. When there was none, the result is [maxDb] and
 * [notHeard] is true.
 *
 * Pure: no audio and no clock.
 */
class ThresholdSearch(
    startDb: Int = -30,
    val minDb: Int = -90,
    val maxDb: Int = -10
) {
    init {
        require(minDb < maxDb) { "minDb ($minDb) must be below maxDb ($maxDb)" }
        require(startDb in minDb..maxDb) { "startDb ($startDb) must be within $minDb..$maxDb" }
    }

    /** Level of the next tone to present. Unchanged once [result] is known. */
    var currentDb: Int = startDb
        private set

    /** Answers counted so far. */
    var presentations: Int = 0
        private set

    /** The threshold, or null while the search is still running. */
    var result: Int? = null
        private set

    /** True when the search gave up without any tone counting towards a threshold; [result] is then [maxDb]. */
    var notHeard: Boolean = false
        private set

    /** Whether the tone at [currentDb] follows a missed tone. */
    private var ascending = false

    /** Level to the number of ascending presentations heard there. */
    private val ascendingHits = HashMap<Int, Int>()

    /** Records the answer for the tone just presented at [currentDb]. Ignored once [result] is known. */
    fun onResponse(heard: Boolean) {
        if (result != null) return
        presentations++
        val level = currentDb
        if (heard) {
            if (ascending || level == minDb) {
                val hits = (ascendingHits[level] ?: 0) + 1
                ascendingHits[level] = hits
                if (hits >= REQUIRED_HITS) {
                    result = level
                    return
                }
            }
            currentDb = (level - STEP_DOWN_DB).coerceAtLeast(minDb)
            ascending = false
        } else {
            currentDb = (level + STEP_UP_DB).coerceAtMost(maxDb)
            ascending = true
        }
        if (presentations >= MAX_PRESENTATIONS) giveUp()
    }

    private fun giveUp() {
        val lowest = ascendingHits.keys.minOrNull()
        result = lowest ?: maxDb
        notHeard = lowest == null
    }

    companion object {
        const val STEP_DOWN_DB = 10
        const val STEP_UP_DB = 5
        const val REQUIRED_HITS = 2
        const val MAX_PRESENTATIONS = 12
    }
}
