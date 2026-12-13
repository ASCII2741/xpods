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

package io.github.ascii2741.xpods.announce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallNotificationClassifierTest {
    private fun classify(
        titles: List<String>,
        category: String? = "call",
        callStyle: Boolean = false
    ): Pair<Int?, Int?>? = CallNotificationClassifier.classify(category, callStyle, titles)

    @Test
    fun nonCallCategoryIsNotRinging() {
        assertNull(classify(listOf("Decline", "Answer"), category = "msg"))
        assertNull(classify(listOf("Decline", "Answer"), category = "missed_call"))
        assertNull(classify(listOf("Decline", "Answer"), category = null))
        assertNull(classify(emptyList(), category = "msg", callStyle = true))
    }

    @Test
    fun callStyleTakesItsIntentsFromExtras() {
        assertEquals(Pair(null, null), classify(listOf("Decline", "Answer"), callStyle = true))
        assertEquals(Pair(null, null), classify(emptyList(), callStyle = true))
    }

    @Test
    fun answerAndDeclineTitlesAreIndexed() {
        assertEquals(Pair(1, 0), classify(listOf("Decline", "Answer")))
    }

    @Test
    fun matchingIgnoresCaseAndFindsTheWordInsideTheTitle() {
        assertEquals(Pair(0, 1), classify(listOf("ACCEPT VIDEO", "Reject call")))
        assertEquals(Pair(1, 0), classify(listOf("Hang up", "Pick up")))
        assertEquals(Pair(1, 0), classify(listOf("ignore", "accept")))
        assertEquals(Pair(2, 0), classify(listOf("Dismiss", "Mute", "Answer")))
    }

    @Test
    fun spacingInsideAPhraseIsNormalised() {
        assertEquals(Pair(0, 1), classify(listOf("Pick up", "Hang  up")))
    }

    @Test
    fun firstMatchingTitleWins() {
        assertEquals(Pair(0, 2), classify(listOf("Answer", "Answer with video", "Decline", "Dismiss")))
    }

    @Test
    fun titleNamingBothActionsCountsAsNeither() {
        assertEquals(Pair(2, 1), classify(listOf("Hang up and answer", "Decline", "Answer")))
        assertNull(classify(listOf("Hang up and answer")))
    }

    @Test
    fun unrelatedTitlesAreNotRinging() {
        assertNull(classify(listOf("Reply")))
        assertNull(classify(listOf("Call back", "Message")))
        assertNull(classify(emptyList()))
    }

    @Test
    fun localizedUnknownTitlesAreNotRinging() {
        assertNull(classify(listOf("Annehmen", "Ablehnen")))
        assertNull(classify(listOf("Répondre", "Refuser")))
        assertNull(classify(listOf("接听", "拒绝")))
    }

    @Test
    fun oneMatchedSideLeavesTheOtherNull() {
        // An ongoing call offers only hang up; with no answer index the handler does not prompt.
        assertEquals(Pair(null, 0), classify(listOf("Hang up", "Speaker")))
        assertEquals(Pair(0, null), classify(listOf("Answer", "Ablehnen")))
    }
}
