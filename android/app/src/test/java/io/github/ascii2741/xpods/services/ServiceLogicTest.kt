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

package io.github.ascii2741.xpods.services

import io.github.ascii2741.xpods.bluetooth.CaseStatus
import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryComponent
import io.github.ascii2741.xpods.data.BatteryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceLogicTest {
    // Made-up test addresses.
    private val phone = "0A:1B:2C:3D:4E:5F"
    private val other = "6A:7B:8C:9D:AE:BF"

    /** Ear status bytes as the service keeps them: [primary, secondary], 0x00 = in ear. */
    private fun ear(vararg status: Int): List<Byte> = status.map { it.toByte() }

    @Test
    fun notificationKeyIsStableForEqualInputs() {
        assertEquals(
            ServiceLogic.notificationKey(true, "AirPods Pro", "L: 100%", false),
            ServiceLogic.notificationKey(true, "AirPods Pro", "L: 100%", false)
        )
        assertEquals(
            ServiceLogic.notificationKey(false, null, null, false),
            ServiceLogic.notificationKey(false, null, null, false)
        )
    }

    @Test
    fun notificationKeyChangesWhenAnyInputChanges() {
        val base = ServiceLogic.notificationKey(true, "AirPods Pro", "L: 100%", false)
        assertNotEquals(base, ServiceLogic.notificationKey(false, "AirPods Pro", "L: 100%", false))
        assertNotEquals(base, ServiceLogic.notificationKey(true, "AirPods", "L: 100%", false))
        assertNotEquals(base, ServiceLogic.notificationKey(true, "AirPods Pro", "L: 90%", false))
        assertNotEquals(base, ServiceLogic.notificationKey(true, "AirPods Pro", "L: 100%", true))
        assertNotEquals(base, ServiceLogic.notificationKey(true, null, "L: 100%", false))
    }

    @Test
    fun selfAddressFromTheOnlyEntryWhenNoSourceIsKnown() {
        assertEquals(phone, ServiceLogic.deriveSelfAddress(listOf(phone), null))
    }

    @Test
    fun selfAddressWhenTheSourceMatchesInAnotherCase() {
        assertEquals(phone, ServiceLogic.deriveSelfAddress(listOf(phone), phone.lowercase()))
    }

    @Test
    fun noSelfAddressWhenTheSourceIsAnotherDevice() {
        assertNull(ServiceLogic.deriveSelfAddress(listOf(phone), other))
    }

    @Test
    fun noSelfAddressWithTwoEntries() {
        assertNull(ServiceLogic.deriveSelfAddress(listOf(phone, other), null))
        assertNull(ServiceLogic.deriveSelfAddress(listOf(phone, other), phone))
    }

    @Test
    fun noSelfAddressWithoutEntries() {
        assertNull(ServiceLogic.deriveSelfAddress(emptyList(), null))
    }

    @Test
    fun seedsWhenTheSavedInfoBelongsToTheConnectingPair() {
        assertEquals("A3064", ServiceLogic.seedModelNumber(phone, phone.lowercase(), "A3064"))
    }

    @Test
    fun doesNotSeedForADifferentPair() {
        assertNull(ServiceLogic.seedModelNumber(other, phone, "A3064"))
    }

    @Test
    fun doesNotSeedWithoutAnOwner() {
        assertNull(ServiceLogic.seedModelNumber(phone, null, "A3064"))
    }

    @Test
    fun doesNotSeedABlankModel() {
        assertNull(ServiceLogic.seedModelNumber(phone, phone, ""))
        assertNull(ServiceLogic.seedModelNumber(phone, phone, "  "))
        assertNull(ServiceLogic.seedModelNumber(phone, phone, null))
    }

    private fun detect(
        hasAacpUuid: Boolean = true,
        linkUp: Boolean = true,
        newlyLinked: Boolean = false,
        anyActiveOrPending: Boolean = true,
        uuidsEmpty: Boolean = false,
        bondedOrBonding: Boolean = true,
        sdpRequested: Boolean = false
    ) = ServiceLogic.detectAction(hasAacpUuid, linkUp, newlyLinked, anyActiveOrPending, uuidsEmpty, bondedOrBonding, sdpRequested)

    @Test
    fun detectIgnoresEverythingWithoutALink() {
        assertEquals(ServiceLogic.DetectAction.IGNORE, detect(linkUp = false, newlyLinked = true, anyActiveOrPending = false))
        assertEquals(ServiceLogic.DetectAction.IGNORE, detect(hasAacpUuid = false, linkUp = false, uuidsEmpty = true))
    }

    @Test
    fun detectActivatesANewlyLinkedPairEvenWhileAnotherIsActive() {
        assertEquals(ServiceLogic.DetectAction.ACTIVATE, detect(newlyLinked = true, anyActiveOrPending = true))
        assertEquals(ServiceLogic.DetectAction.ACTIVATE, detect(newlyLinked = true, anyActiveOrPending = false))
    }

    @Test
    fun detectActivatesAnAlreadyLinkedPairOnlyWhenNothingIsActive() {
        assertEquals(ServiceLogic.DetectAction.ACTIVATE, detect(newlyLinked = false, anyActiveOrPending = false))
        // Later A2DP or UUID events for a linked pair: no ping-pong with the active one.
        assertEquals(ServiceLogic.DetectAction.IGNORE, detect(newlyLinked = false, anyActiveOrPending = true))
    }

    @Test
    fun detectFetchesUuidsOnceForAFreshBond() {
        assertEquals(ServiceLogic.DetectAction.FETCH_UUIDS, detect(hasAacpUuid = false, uuidsEmpty = true))
        assertEquals(ServiceLogic.DetectAction.IGNORE, detect(hasAacpUuid = false, uuidsEmpty = true, sdpRequested = true))
    }

    @Test
    fun detectNeverFetchesForACachedListOrAnUnbondedDevice() {
        // A cached UUID list without the AACP UUID: not AirPods.
        assertEquals(ServiceLogic.DetectAction.IGNORE, detect(hasAacpUuid = false, uuidsEmpty = false))
        assertEquals(ServiceLogic.DetectAction.IGNORE, detect(hasAacpUuid = false, uuidsEmpty = true, bondedOrBonding = false))
        assertEquals(ServiceLogic.DetectAction.IGNORE, detect(hasAacpUuid = false, uuidsEmpty = true, anyActiveOrPending = false, newlyLinked = true, bondedOrBonding = false))
    }

    @Test
    fun choosePairPrefersTheSavedPairWhenLinked() {
        assertEquals(phone, ServiceLogic.choosePair(listOf(other, phone), phone))
        assertEquals(phone.lowercase(), ServiceLogic.choosePair(listOf(other, phone.lowercase()), phone))
    }

    @Test
    fun choosePairTakesAnotherLinkedPairWhenTheSavedOneIsNot() {
        assertEquals(other, ServiceLogic.choosePair(listOf(other), phone))
        assertEquals(other, ServiceLogic.choosePair(listOf(other), ""))
    }

    @Test
    fun choosePairExcludesTheClosedPair() {
        assertEquals(other, ServiceLogic.choosePair(listOf(phone, other), phone, exclude = phone.lowercase()))
        assertNull(ServiceLogic.choosePair(listOf(phone), phone, exclude = phone))
    }

    @Test
    fun choosePairWithNothingLinkedIsNull() {
        assertNull(ServiceLogic.choosePair(emptyList(), phone))
    }

    @Test
    fun pairSwitchTruthTable() {
        val third = "11:22:33:44:55:66"
        fun decide(target: String, pending: String?, active: String?, worn: Boolean, saved: String) =
            ServiceLogic.pairSwitch(target, pending, active, worn, saved)
        // Already connected or connecting to the target, worn or not.
        assertEquals(ServiceLogic.PairSwitch.ALREADY_ACTIVE, decide(phone, null, phone.lowercase(), true, phone))
        assertEquals(ServiceLogic.PairSwitch.ALREADY_ACTIVE, decide(other, other, null, false, phone))
        // Another pair is connected and worn: keep it.
        assertEquals(ServiceLogic.PairSwitch.KEEP_WORN, decide(other, null, phone, true, phone))
        assertEquals(ServiceLogic.PairSwitch.KEEP_WORN, decide(other, third, phone, true, phone))
        // Another pair is connected but not worn: switch.
        assertEquals(ServiceLogic.PairSwitch.SWITCH, decide(other, null, phone, false, phone))
        // Nothing connected: the saved pair reconnects as today, a different one switches.
        assertEquals(ServiceLogic.PairSwitch.SAME_PAIR, decide(phone.lowercase(), null, null, false, phone))
        assertEquals(ServiceLogic.PairSwitch.SWITCH, decide(other, null, null, false, phone))
        // A connect to another pair in flight does not block a switch; nor does a worn flag without a socket.
        assertEquals(ServiceLogic.PairSwitch.SWITCH, decide(other, third, null, true, phone))
        // First pair ever (nothing saved).
        assertEquals(ServiceLogic.PairSwitch.SWITCH, decide(other, null, null, false, ""))
    }

    @Test
    fun aSwitchTheUserAskedForReplacesAWornPair() {
        // [phone] is connected and worn.
        fun decide(target: String, saved: String, userRequested: Boolean) =
            ServiceLogic.pairSwitch(target, null, phone, true, saved, userRequested)
        assertEquals(ServiceLogic.PairSwitch.KEEP_WORN, decide(other, phone, userRequested = false))
        assertEquals(ServiceLogic.PairSwitch.SWITCH, decide(other, phone, userRequested = true))
        assertEquals(ServiceLogic.PairSwitch.KEEP_WORN, decide(other, other, userRequested = false))
        assertEquals(ServiceLogic.PairSwitch.SAME_PAIR, decide(other, other, userRequested = true))
    }

    @Test
    fun aSwitchTheUserAskedForToTheActivePairDoesNothing() {
        assertEquals(
            ServiceLogic.PairSwitch.ALREADY_ACTIVE,
            ServiceLogic.pairSwitch(phone, null, phone.lowercase(), true, phone, userRequested = true)
        )
        assertEquals(
            ServiceLogic.PairSwitch.ALREADY_ACTIVE,
            ServiceLogic.pairSwitch(other, other, phone, true, phone, userRequested = true)
        )
    }

    @Test
    fun modesNeedTheirCapabilityOrSetting() {
        assertTrue(ServiceLogic.modeAvailable(1, listeningModes = true, adaptive = false, offAllowed = true))
        assertFalse(ServiceLogic.modeAvailable(1, listeningModes = true, adaptive = true, offAllowed = false))
        assertTrue(ServiceLogic.modeAvailable(2, listeningModes = true, adaptive = false, offAllowed = false))
        assertTrue(ServiceLogic.modeAvailable(3, listeningModes = true, adaptive = false, offAllowed = false))
        assertTrue(ServiceLogic.modeAvailable(4, listeningModes = true, adaptive = true, offAllowed = false))
        assertFalse(ServiceLogic.modeAvailable(4, listeningModes = true, adaptive = false, offAllowed = true))
    }

    @Test
    fun noModeIsAvailableWithoutListeningModesOrOutsideOneToFour() {
        for (mode in 1..4) {
            assertFalse(ServiceLogic.modeAvailable(mode, listeningModes = false, adaptive = true, offAllowed = true))
        }
        for (mode in listOf(-1, 0, 5)) {
            assertFalse(ServiceLogic.modeAvailable(mode, listeningModes = true, adaptive = true, offAllowed = true))
        }
    }

    @Test
    fun nextModeCyclesThroughTheEnabledModes() {
        // Transparency, adaptive, noise cancellation, then around again.
        assertEquals(4, ServiceLogic.nextMode(3, 0b1110, false))
        assertEquals(2, ServiceLogic.nextMode(4, 0b1110, false))
        assertEquals(3, ServiceLogic.nextMode(2, 0b1110, false))
        // Off comes first when it is allowed, and is skipped when it is not.
        assertEquals(3, ServiceLogic.nextMode(1, 0b0111, true))
        assertEquals(1, ServiceLogic.nextMode(2, 0b0111, true))
        assertEquals(3, ServiceLogic.nextMode(2, 0b0111, false))
    }

    @Test
    fun nextModeStartsAtTheFirstEnabledModeWhenTheCurrentOneIsNot() {
        assertEquals(3, ServiceLogic.nextMode(0, 0b1110, true))
        assertEquals(3, ServiceLogic.nextMode(1, 0b0111, false))
    }

    @Test
    fun nextModeKeepsTheCurrentModeWhenNoneIsEnabled() {
        assertEquals(3, ServiceLogic.nextMode(3, 0, true))
        assertEquals(1, ServiceLogic.nextMode(1, 0b0001, false))
    }

    @Test
    fun inCallWhileThePhoneRingsOrACallIsOn() {
        // Ringing, a phone call and a call in another app; not idle, screened, redirected or invalid.
        assertEquals(listOf(1, 2, 3), (-2..6).filter { ServiceLogic.inCall(it) })
    }

    @Test
    fun wearingWhenAnyBudIsInEar() {
        assertTrue(ServiceLogic.wearing(ear(0x00, 0x01)))
        assertTrue(ServiceLogic.wearing(ear(0x01, 0x00)))
    }

    @Test
    fun notWearingWhenNoBudIsInEar() {
        assertFalse(ServiceLogic.wearing(ear(0x01, 0x01)))
        assertFalse(ServiceLogic.wearing(ear(0x02, 0x03)))
        assertFalse(ServiceLogic.wearing(ear()))
    }

    @Test
    fun earSidesWithThePrimaryOnTheLeft() {
        assertEquals(Pair(true, false), ServiceLogic.earSides(ear(0x00, 0x01), primaryIsLeft = true))
    }

    @Test
    fun earSidesWithThePrimaryOnTheRight() {
        assertEquals(Pair(false, true), ServiceLogic.earSides(ear(0x00, 0x01), primaryIsLeft = false))
    }

    @Test
    fun earSidesUnknownWithoutThePrimaryBud() {
        assertEquals(Pair(null, null), ServiceLogic.earSides(ear(0x00, 0x01), primaryIsLeft = null))
        assertEquals(Pair(null, null), ServiceLogic.earSides(ear(0x00), primaryIsLeft = true))
    }

    @Test
    fun inCaseFromTheEarBytesWhileNotCharging() {
        // Full buds, or a lid closed before a charging battery packet arrived.
        assertTrue(ServiceLogic.bothInCase(ear(0x02, 0x02), primaryIsLeft = null, leftCharging = false, rightCharging = false))
    }

    @Test
    fun inCaseWhenBothBudsCharge() {
        assertTrue(ServiceLogic.bothInCase(null, primaryIsLeft = null, leftCharging = true, rightCharging = true))
        // Charging wins over an ear packet that has not caught up yet.
        assertTrue(ServiceLogic.bothInCase(ear(0x01, 0x01), primaryIsLeft = true, leftCharging = true, rightCharging = true))
    }

    @Test
    fun inCaseFromOneEarByteAndTheOtherBudCharging() {
        // Primary (left) reports in case; the right bud is charging.
        assertTrue(ServiceLogic.bothInCase(ear(0x02, 0x01), primaryIsLeft = true, leftCharging = false, rightCharging = true))
        // Primary (right) reports in case; the left bud is charging.
        assertTrue(ServiceLogic.bothInCase(ear(0x02, 0x01), primaryIsLeft = false, leftCharging = true, rightCharging = false))
        // Same bud twice: the right bud is the one in case and also the one charging.
        assertFalse(ServiceLogic.bothInCase(ear(0x02, 0x01), primaryIsLeft = false, leftCharging = false, rightCharging = true))
    }

    @Test
    fun notInCaseWithoutTheBudRoleToPairTheSignals() {
        assertFalse(ServiceLogic.bothInCase(ear(0x02, 0x01), primaryIsLeft = null, leftCharging = false, rightCharging = true))
    }

    @Test
    fun notInCaseWhenABudIsOut() {
        assertFalse(ServiceLogic.bothInCase(ear(0x01, 0x01), primaryIsLeft = true, leftCharging = false, rightCharging = false))
        assertFalse(ServiceLogic.bothInCase(ear(0x02, 0x00), primaryIsLeft = true, leftCharging = false, rightCharging = false))
        assertFalse(ServiceLogic.bothInCase(null, primaryIsLeft = true, leftCharging = true, rightCharging = false))
        assertFalse(ServiceLogic.bothInCase(ear(0x02), primaryIsLeft = true, leftCharging = false, rightCharging = false))
    }

    private val maxAge = 10 * 60_000L
    private val seenAt = 1_000_000L
    private fun aacp(caseStatus: Int, caseLevel: Int = 0) = listOf(
        Battery(BatteryComponent.LEFT, 80, BatteryStatus.NOT_CHARGING),
        Battery(BatteryComponent.RIGHT, 70, BatteryStatus.NOT_CHARGING),
        Battery(BatteryComponent.CASE, caseLevel, caseStatus)
    )
    private fun advert(level: Int?, charging: Boolean = false) = CaseStatus(level, null, null, charging, seenAt)

    @Test
    fun caseAdvertFillsADisconnectedCaseWithItsTime() {
        val merged = ServiceLogic.withCaseAdvert(aacp(BatteryStatus.DISCONNECTED), advert(55), seenAt, maxAge)
        assertEquals(Battery(BatteryComponent.CASE, 55, BatteryStatus.NOT_CHARGING, seenAt), merged[2])
        assertEquals(aacp(BatteryStatus.DISCONNECTED).take(2), merged.take(2))
    }

    @Test
    fun caseAdvertCarriesCharging() {
        val merged = ServiceLogic.withCaseAdvert(aacp(BatteryStatus.DISCONNECTED), advert(55, charging = true), seenAt, maxAge)
        assertEquals(BatteryStatus.CHARGING, merged[2].status)
    }

    @Test
    fun liveAacpCaseWins() {
        val live = aacp(BatteryStatus.CHARGING, caseLevel = 90)
        assertEquals(live, ServiceLogic.withCaseAdvert(live, advert(55), seenAt, maxAge))
    }

    @Test
    fun caseAdvertWithoutALevelOrMissingIsIgnored() {
        val raw = aacp(BatteryStatus.DISCONNECTED)
        assertEquals(raw, ServiceLogic.withCaseAdvert(raw, advert(null), seenAt, maxAge))
        assertEquals(raw, ServiceLogic.withCaseAdvert(raw, null, seenAt, maxAge))
    }

    @Test
    fun caseAdvertExpiresAfterMaxAge() {
        val raw = aacp(BatteryStatus.DISCONNECTED)
        assertEquals(55, ServiceLogic.withCaseAdvert(raw, advert(55), seenAt + maxAge, maxAge)[2].level)
        assertEquals(raw, ServiceLogic.withCaseAdvert(raw, advert(55), seenAt + maxAge + 1, maxAge))
    }
}
