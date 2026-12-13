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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementPolicyTest {
    private val own = "io.github.ascii2741.xpods"
    private val chat = "org.example.chat"

    private val candidate = AnnounceCandidate(
        key = "0|$chat|7|null|10123",
        packageName = chat,
        category = "msg",
        ongoing = false,
        groupSummary = false,
        title = "Alex",
        text = "Running late",
        secret = false,
        onlyAlertOnce = false,
        importance = 4
    )

    private val settings = AnnounceSettings(
        enabled = true,
        allowedPackages = setOf(chat),
        senderOnly = false,
        onlyWhenLocked = false
    )

    private fun announce(
        c: AnnounceCandidate = candidate,
        s: AnnounceSettings = settings,
        wearing: Boolean = true,
        connected: Boolean = true,
        deviceLocked: Boolean = false,
        dndBlocks: Boolean = false,
        alreadyAnnounced: Boolean = false,
        sameContent: Boolean = false
    ): Boolean = AnnouncementPolicy.shouldAnnounce(
        c, s, own, wearing, connected, deviceLocked, dndBlocks, alreadyAnnounced, sameContent
    )

    @Test
    fun allowedCaseIsAnnounced() {
        assertTrue(announce())
    }

    @Test
    fun disabledIsNotAnnounced() {
        assertFalse(announce(s = settings.copy(enabled = false)))
    }

    @Test
    fun notConnectedIsNotAnnounced() {
        assertFalse(announce(connected = false))
    }

    @Test
    fun notWearingIsNotAnnounced() {
        assertFalse(announce(wearing = false))
    }

    @Test
    fun doNotDisturbBlocks() {
        assertFalse(announce(dndBlocks = true))
    }

    @Test
    fun ownPackageIsNotAnnouncedEvenWhenAllowed() {
        val ownCandidate = candidate.copy(packageName = own)
        assertFalse(announce(c = ownCandidate, s = settings.copy(allowedPackages = setOf(chat, own))))
    }

    @Test
    fun packageNotInAllowListIsNotAnnounced() {
        assertFalse(announce(c = candidate.copy(packageName = "org.example.other")))
        assertFalse(announce(s = settings.copy(allowedPackages = emptySet())))
    }

    @Test
    fun ongoingIsNotAnnounced() {
        assertFalse(announce(c = candidate.copy(ongoing = true)))
    }

    @Test
    fun groupSummaryIsNotAnnounced() {
        assertFalse(announce(c = candidate.copy(groupSummary = true)))
    }

    @Test
    fun secretIsNotAnnounced() {
        assertFalse(announce(c = candidate.copy(secret = true)))
    }

    @Test
    fun importanceBelowDefaultIsNotAnnounced() {
        assertFalse(announce(c = candidate.copy(importance = 2))) // IMPORTANCE_LOW
        assertFalse(announce(c = candidate.copy(importance = 1))) // IMPORTANCE_MIN
        assertFalse(announce(c = candidate.copy(importance = 0))) // IMPORTANCE_NONE
        assertFalse(announce(c = candidate.copy(importance = -1000))) // IMPORTANCE_UNSPECIFIED
        assertTrue(announce(c = candidate.copy(importance = 3))) // IMPORTANCE_DEFAULT
        assertTrue(announce(c = candidate.copy(importance = 5))) // IMPORTANCE_MAX
    }

    @Test
    fun excludedCategoriesAreNotAnnounced() {
        for (category in listOf("call", "alarm", "transport", "progress", "service", "navigation")) {
            assertFalse(category, announce(c = candidate.copy(category = category)))
        }
    }

    @Test
    fun otherAndMissingCategoriesAreAnnounced() {
        assertTrue(announce(c = candidate.copy(category = "email")))
        assertTrue(announce(c = candidate.copy(category = "social")))
        assertTrue(announce(c = candidate.copy(category = null)))
    }

    @Test
    fun blankTitleAndTextIsNotAnnounced() {
        assertFalse(announce(c = candidate.copy(title = null, text = null)))
        assertFalse(announce(c = candidate.copy(title = "  ", text = "\n")))
    }

    @Test
    fun titleOrTextAloneIsEnough() {
        assertTrue(announce(c = candidate.copy(text = null)))
        assertTrue(announce(c = candidate.copy(title = null)))
    }

    @Test
    fun onlyWhenLockedNeedsALockedDevice() {
        val lockedOnly = settings.copy(onlyWhenLocked = true)
        assertFalse(announce(s = lockedOnly, deviceLocked = false))
        assertTrue(announce(s = lockedOnly, deviceLocked = true))
        assertTrue(announce(deviceLocked = false))
    }

    @Test
    fun updateWithSameContentIsNotAnnounced() {
        assertFalse(announce(alreadyAnnounced = true, sameContent = true))
    }

    @Test
    fun updateWithNewContentButOnlyAlertOnceIsNotAnnounced() {
        assertFalse(announce(c = candidate.copy(onlyAlertOnce = true), alreadyAnnounced = true, sameContent = false))
    }

    @Test
    fun updateWithNewContentIsAnnounced() {
        assertTrue(announce(alreadyAnnounced = true, sameContent = false))
    }

    @Test
    fun firstPostWithOnlyAlertOnceIsAnnounced() {
        assertTrue(announce(c = candidate.copy(onlyAlertOnce = true), alreadyAnnounced = false))
    }

    @Test
    fun spokenTextHasAppTitleAndText() {
        assertEquals("Chat. Alex: Running late", AnnouncementPolicy.spokenText("Chat", candidate, settings))
    }

    @Test
    fun senderOnlyLeavesTheMessageOut() {
        val spoken = AnnouncementPolicy.spokenText("Chat", candidate, settings.copy(senderOnly = true))
        assertEquals("Chat. Alex", spoken)
    }

    @Test
    fun blankTextSpeaksTheTitle() {
        assertEquals("Chat. Alex", AnnouncementPolicy.spokenText("Chat", candidate.copy(text = " "), settings))
    }

    @Test
    fun blankTitleSpeaksTheText() {
        assertEquals("Chat. Running late", AnnouncementPolicy.spokenText("Chat", candidate.copy(title = null), settings))
        val senderOnly = settings.copy(senderOnly = true)
        assertEquals("Chat", AnnouncementPolicy.spokenText("Chat", candidate.copy(title = null), senderOnly))
    }

    @Test
    fun whitespaceIsCollapsed() {
        val multiline = candidate.copy(title = " Alex\t", text = "Running\n\nlate  today ")
        assertEquals("Chat. Alex: Running late today", AnnouncementPolicy.spokenText("Chat", multiline, settings))
    }

    @Test
    fun longTextIsTruncated() {
        val long = candidate.copy(text = "a".repeat(1_000))
        val spoken = AnnouncementPolicy.spokenText("Chat", long, settings)
        assertEquals(AnnouncementPolicy.MAX_SPOKEN_LENGTH, spoken.length)
        assertTrue(spoken.startsWith("Chat. Alex: aaa"))
    }

    @Test
    fun shortTextIsNotTruncated() {
        val exact = "Chat. Alex: " + "b".repeat(AnnouncementPolicy.MAX_SPOKEN_LENGTH - 12)
        val spoken = AnnouncementPolicy.spokenText("Chat", candidate.copy(text = "b".repeat(AnnouncementPolicy.MAX_SPOKEN_LENGTH - 12)), settings)
        assertEquals(exact, spoken)
    }

    @Test
    fun truncationKeepsSurrogatePairsWhole() {
        // "A. B: " is 6 chars; 293 x's end at index 298, so the emoji straddles the 300 limit.
        val text = "x".repeat(293) + "😀" + "yyy"
        val spoken = AnnouncementPolicy.spokenText("A", candidate.copy(title = "B", text = text), settings)
        assertEquals(299, spoken.length)
        assertFalse(Character.isHighSurrogate(spoken.last()))
        assertEquals("A. B: " + "x".repeat(293), spoken)
    }

    @Test
    fun candidateToStringHidesContent() {
        val printed = candidate.toString()
        assertFalse(printed.contains("Alex"))
        assertFalse(printed.contains("Running late"))
        assertFalse(printed.contains("10123"))
        assertTrue(printed.contains(chat))
    }
}
