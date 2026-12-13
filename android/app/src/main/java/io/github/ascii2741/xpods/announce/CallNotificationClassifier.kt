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

import android.app.Notification

/**
 * Tells whether a posted notification is a ringing call and which of its actions answer and
 * decline it. Pure (the category constant is inlined at compile time), so it runs in JVM tests.
 *
 * A `Notification.CallStyle` carries its answer and decline intents in extras, so only the
 * category is checked for it. Other call notifications are matched by their English action
 * titles; titles in other languages or with custom wording are left alone.
 */
object CallNotificationClassifier {
    private val ANSWER_WORDS = listOf("answer", "accept", "pick up")
    private val DECLINE_WORDS = listOf("decline", "reject", "dismiss", "hang up", "ignore")

    /** Runs of whitespace, including no-break spaces, collapse to one space before matching. */
    private val SPACES = Regex("[\\s\\p{Z}]+")

    /**
     * Index of the answer and decline action in actionTitles, or null when this is not a ringing call.
     *
     * Returns null unless [category] is [Notification.CATEGORY_CALL]. For a CallStyle
     * notification returns `Pair(null, null)`: the intents come from extras. Otherwise every title
     * is matched case-insensitively by substring; the first answer title and the first decline
     * title win, a title naming both (such as "Hang up and answer") counts as neither, and null is
     * returned when no title matched. A side without a match is null. A call notification that
     * offers no answer action is ongoing, outgoing or missed, so callers must not treat it as ringing.
     */
    fun classify(category: String?, callStyle: Boolean, actionTitles: List<String>): Pair<Int?, Int?>? {
        if (category != Notification.CATEGORY_CALL) return null
        if (callStyle) return Pair(null, null)

        var answer: Int? = null
        var decline: Int? = null
        for ((index, title) in actionTitles.withIndex()) {
            val text = title.lowercase().replace(SPACES, " ")
            val answers = ANSWER_WORDS.any { it in text }
            val declines = DECLINE_WORDS.any { it in text }
            if (answers && !declines && answer == null) answer = index
            if (declines && !answers && decline == null) decline = index
        }
        if (answer == null && decline == null) return null
        return Pair(answer, decline)
    }
}
