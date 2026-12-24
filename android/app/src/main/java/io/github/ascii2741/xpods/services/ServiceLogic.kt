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

import android.media.AudioManager
import io.github.ascii2741.xpods.bluetooth.CaseStatus
import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryComponent
import io.github.ascii2741.xpods.data.BatteryStatus

/** Pure decisions taken by [AirPodsService], kept here so they can be unit tested. */
internal object ServiceLogic {
    private const val IN_EAR: Byte = 0x00
    private const val IN_CASE: Byte = 0x02

    /** Identifies the content of the connection notification; equal keys mean nothing visible changed. */
    fun notificationKey(connected: Boolean, title: String?, text: String?, reversed: Boolean): Int =
        listOf(connected, title, text, reversed).hashCode()

    /** The phone's own address: the single connected-devices entry when it matches the audio source (or no source is known); else null. */
    fun deriveSelfAddress(connectedMacs: List<String>, audioSourceMac: String?): String? {
        if (connectedMacs.size != 1) return null
        val only = connectedMacs[0]
        if (only.isBlank()) return null
        return if (audioSourceMac == null || audioSourceMac.equals(only, ignoreCase = true)) only else null
    }

    /** Model number to seed from, or null. Seeds only when the connecting address equals the address the saved info came from. */
    fun seedModelNumber(deviceAddress: String, infoOwnerAddress: String?, savedModelNumber: String?): String? {
        if (savedModelNumber.isNullOrBlank()) return null
        return if (infoOwnerAddress != null && infoOwnerAddress.equals(deviceAddress, ignoreCase = true)) {
            savedModelNumber
        } else {
            null
        }
    }

    enum class DetectAction { ACTIVATE, FETCH_UUIDS, IGNORE }

    /**
     * What to do with a Bluetooth event (ACL up, UUIDs, A2DP connected, bonded) for one device.
     * [newlyLinked]: this event just added the device to the linked AirPods for this ACL session.
     * [anyActiveOrPending]: some pair has a connected socket or a connect in flight.
     * A linked AirPods is activated only when it is newly linked or nothing else is active, so
     * repeated A2DP and UUID events for two linked pairs do not switch back and forth. Without
     * the AACP UUID, SDP is fetched once, and only when the UUID list is empty (a fresh bond); a
     * cached list without the UUID means it is not AirPods.
     */
    fun detectAction(
        hasAacpUuid: Boolean,
        linkUp: Boolean,
        newlyLinked: Boolean,
        anyActiveOrPending: Boolean,
        uuidsEmpty: Boolean,
        bondedOrBonding: Boolean,
        sdpRequested: Boolean
    ): DetectAction = when {
        !linkUp -> DetectAction.IGNORE
        hasAacpUuid -> if (newlyLinked || !anyActiveOrPending) DetectAction.ACTIVATE else DetectAction.IGNORE
        uuidsEmpty && bondedOrBonding && !sdpRequested -> DetectAction.FETCH_UUIDS
        else -> DetectAction.IGNORE
    }

    /** The pair to follow among [linked] minus [exclude]: [saved] when linked, else the first, else null. Case-insensitive. */
    fun choosePair(linked: Collection<String>, saved: String, exclude: String? = null): String? {
        val candidates = linked.filterNot { exclude != null && it.equals(exclude, ignoreCase = true) }
        return candidates.firstOrNull { it.equals(saved, ignoreCase = true) } ?: candidates.firstOrNull()
    }

    enum class PairSwitch {
        /** [target] already has the connected socket or the connect in flight: do nothing. */
        ALREADY_ACTIVE,
        /** Another pair is connected and worn: keep it; [target] stays only in the linked set. */
        KEEP_WORN,
        /** [target] is the saved pair: connect without touching prefs (the single-pair path). */
        SAME_PAIR,
        /** A different pair: close the other socket, reset, swap prefs, then connect. */
        SWITCH
    }

    /**
     * The switch decision for activating [target]. [activeAddress] is the address of the connected
     * socket (null when none), [pending] the address of a connect in flight, [saved] the saved pair
     * (`mac_address`), [wearingActive] whether the connected pair is worn. [userRequested]: the user
     * chose [target] in the app, so a worn pair does not hold it back. Case-insensitive.
     */
    fun pairSwitch(
        target: String,
        pending: String?,
        activeAddress: String?,
        wearingActive: Boolean,
        saved: String,
        userRequested: Boolean = false
    ): PairSwitch =
        when {
            target.equals(pending, ignoreCase = true) || target.equals(activeAddress, ignoreCase = true) -> PairSwitch.ALREADY_ACTIVE
            activeAddress != null && wearingActive && !userRequested -> PairSwitch.KEEP_WORN
            target.equals(saved, ignoreCase = true) -> PairSwitch.SAME_PAIR
            else -> PairSwitch.SWITCH
        }

    /** Whether listening [mode] (1 off, 2 noise cancellation, 3 transparency, 4 adaptive) can be set on these AirPods. */
    fun modeAvailable(mode: Int, listeningModes: Boolean, adaptive: Boolean, offAllowed: Boolean): Boolean =
        listeningModes && when (mode) {
            1 -> offAllowed
            2, 3 -> true
            4 -> adaptive
            else -> false
        }

    /**
     * The mode after [currentMode] among those enabled in [configByte] (1 off, 2 noise cancellation,
     * 4 transparency, 8 adaptive), in the order off, transparency, adaptive, noise cancellation.
     * With none enabled the current mode stays.
     */
    fun nextMode(currentMode: Int, configByte: Int, offAllowed: Boolean): Int {
        val enabled = buildList {
            if ((configByte and 0x01) != 0 && offAllowed) add(1)
            if ((configByte and 0x04) != 0) add(3)
            if ((configByte and 0x08) != 0) add(4)
            if ((configByte and 0x02) != 0) add(2)
        }
        if (enabled.isEmpty()) return currentMode
        // indexOf is -1 for a mode that is not enabled, so the cycle then starts at the first one.
        return enabled[(enabled.indexOf(currentMode) + 1) % enabled.size]
    }

    /**
     * True when [audioMode] (an [AudioManager] mode) says that the phone rings or that any app is in a call.
     * A screened or redirected call is not in the user's ears.
     */
    fun inCall(audioMode: Int): Boolean = when (audioMode) {
        AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> true
        else -> false
    }

    /** True when at least one bud reports in-ear (0x00). */
    fun wearing(earStatus: List<Byte>): Boolean = earStatus.any { it == IN_EAR }

    /** (leftInEar, rightInEar) from the [primary, secondary] ear bytes; nulls when the primary bud is unknown. */
    fun earSides(earStatus: List<Byte>, primaryIsLeft: Boolean?): Pair<Boolean?, Boolean?> {
        if (primaryIsLeft == null || earStatus.size < 2) return Pair(null, null)
        val primaryInEar = earStatus[0] == IN_EAR
        val secondaryInEar = earStatus[1] == IN_EAR
        return if (primaryIsLeft) {
            Pair(primaryInEar, secondaryInEar)
        } else {
            Pair(secondaryInEar, primaryInEar)
        }
    }

    /**
     * True when both buds are in the case. A bud counts when its ear byte says in case (0x02) or
     * its battery is charging. Full buds can report that they have stopped charging while still
     * in the case. [earStatus] is [primary, secondary], or null if no status was reported.
     * Pairing one bud's ear byte with the other bud's charging state needs [primaryIsLeft].
     */
    fun bothInCase(
        earStatus: List<Byte>?,
        primaryIsLeft: Boolean?,
        leftCharging: Boolean,
        rightCharging: Boolean
    ): Boolean {
        if (leftCharging && rightCharging) return true
        if (earStatus == null || earStatus.size < 2) return false
        if (earStatus[0] == IN_CASE && earStatus[1] == IN_CASE) return true
        if (primaryIsLeft == null) return false
        val leftInCase = earStatus[if (primaryIsLeft) 0 else 1] == IN_CASE
        val rightInCase = earStatus[if (primaryIsLeft) 1 else 0] == IN_CASE
        return (leftInCase || leftCharging) && (rightInCase || rightCharging)
    }

    /**
     * [batteries] with the CASE entry taken from the case's own advert [case], only while AACP
     * reports the case DISCONNECTED (buds out of the case), the advert has a case level and it is
     * at most [maxAgeMillis] old. The substituted entry carries the advert's time.
     */
    fun withCaseAdvert(
        batteries: List<Battery>,
        case: CaseStatus?,
        nowMillis: Long,
        maxAgeMillis: Long
    ): List<Battery> {
        val level = case?.caseBattery ?: return batteries
        if (nowMillis - case.seenAtMillis > maxAgeMillis) return batteries
        return batteries.map {
            if (it.component == BatteryComponent.CASE && it.status == BatteryStatus.DISCONNECTED) {
                Battery(
                    BatteryComponent.CASE,
                    level,
                    if (case.caseCharging) BatteryStatus.CHARGING else BatteryStatus.NOT_CHARGING,
                    case.seenAtMillis
                )
            } else {
                it
            }
        }
    }
}
