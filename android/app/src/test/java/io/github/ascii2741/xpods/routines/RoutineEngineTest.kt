/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors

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

package io.github.ascii2741.xpods.routines

import io.github.ascii2741.xpods.routines.RoutineEngine.Device
import io.github.ascii2741.xpods.routines.RoutineEngine.Effect
import io.github.ascii2741.xpods.routines.RoutineEngine.Effect.SetConversationAwareness
import io.github.ascii2741.xpods.routines.RoutineEngine.Effect.SetMode
import io.github.ascii2741.xpods.routines.RoutineEngine.Pending
import io.github.ascii2741.xpods.routines.RoutineEngine.Snapshot
import io.github.ascii2741.xpods.routines.RoutineTrigger.CALL
import io.github.ascii2741.xpods.routines.RoutineTrigger.IN_EAR
import io.github.ascii2741.xpods.routines.RoutineTrigger.ONE_OUT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoutineEngineTest {
    private val nothing = emptyList<Effect>()

    @Test
    fun aLaterCallWinsOverPuttingThemInAfterTheyCameOutDuringTheFirst() {
        val airPods = Session(IN_EAR to toMode(2), CALL to toMode(3), mode = 4)
        airPods.step(0)
        airPods.step(1, inCall = true)
        airPods.step(0, inCall = true)
        airPods.step(0)
        airPods.step(0, inCall = true)
        airPods.step(1, inCall = true)
        assertEquals(3, airPods.mode)
        assertEquals(listOf(SetMode(2)), airPods.step(1))
    }

    @Test
    fun outAndInAgainDuringACallKeepsTheModeOfTheCall() {
        val airPods = Session(IN_EAR to toMode(2), CALL to toMode(3), mode = 4)
        airPods.step(2)
        airPods.step(2, inCall = true)
        airPods.step(0, inCall = true)
        airPods.step(1, inCall = true)
        assertEquals(3, airPods.mode)
        airPods.step(1)
        assertEquals(2, airPods.mode)
    }

    @Test
    fun puttingThemInOneByOneKeepsTheModeOfThatRoutine() {
        val airPods = Session(IN_EAR to toMode(3), ONE_OUT to toMode(3), mode = 2)
        for (budsInEar in listOf(2, 1, 0, 1, 2)) airPods.step(budsInEar)
        assertEquals(3, airPods.mode)
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    private fun toMode(mode: Int) = Routine(enabled = true, mode = mode, revert = true)
    private val awarenessOff = Routine(enabled = true, conversationAwareness = false, revert = true)

    /**
     * AirPods that follow every effect, and what the service keeps between two steps. The first ear
     * report is still to come. Tests set [mode] and [awareness] to what the user or the AirPods change.
     */
    private class Session(vararg routines: Pair<RoutineTrigger, Routine>, var mode: Int = 2, var awareness: Boolean? = null) {
        private val routines = routines.toMap()
        private var last = Snapshot(connected = true, budsInEar = null, inCall = false)
        var pending = emptyList<Pending>()

        fun step(budsInEar: Int?, inCall: Boolean = false, connected: Boolean = true): List<Effect> {
            val next = Snapshot(connected, budsInEar, inCall)
            val result = RoutineEngine.step(routines, last, next, Device(mode, awareness), pending)
            for (effect in result.effects) {
                when (effect) {
                    is SetMode -> mode = effect.mode
                    is SetConversationAwareness -> awareness = effect.on
                }
            }
            last = next
            pending = result.pending
            return result.effects
        }
    }

    @Test
    fun aCallChangesTheModeAndHangingUpChangesItBack() {
        val airPods = Session(CALL to toMode(3))
        assertEquals(nothing, airPods.step(2))
        assertEquals(listOf(SetMode(3)), airPods.step(2, inCall = true))
        assertEquals(listOf(Pending(CALL, 2, 3, null, null)), airPods.pending)
        assertEquals(nothing, airPods.step(2, inCall = true))
        assertEquals(listOf(SetMode(2)), airPods.step(2))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun aModeTheUserChoseDuringTheCallStays() {
        val airPods = Session(CALL to toMode(3))
        airPods.step(2)
        airPods.step(2, inCall = true)
        airPods.mode = 4
        assertEquals(nothing, airPods.step(2))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun theWayBackWaitsForAnAirPodInAnEar() {
        val airPods = Session(CALL to toMode(3))
        airPods.step(2)
        airPods.step(2, inCall = true)
        assertEquals(nothing, airPods.step(0))
        assertEquals(1, airPods.pending.size)
        assertEquals(listOf(SetMode(2)), airPods.step(1))
    }

    @Test
    fun aCallCountsOnlyWithAnAirPodInAnEar() {
        val airPods = Session(CALL to toMode(3))
        assertEquals(nothing, airPods.step(null, inCall = true))
        assertEquals(nothing, airPods.step(0, inCall = true))
        assertEquals(listOf(SetMode(3)), airPods.step(1, inCall = true))
        // Out and in again during the same call: the mode the user chose since then stays.
        airPods.mode = 4
        assertEquals(nothing, airPods.step(0, inCall = true))
        assertEquals(nothing, airPods.step(1, inCall = true))
    }

    @Test
    fun puttingThemInFiresOnceForTheFirstOne() {
        val airPods = Session(IN_EAR to toMode(2), mode = 3)
        airPods.step(0)
        assertEquals(listOf(SetMode(2)), airPods.step(1))
        // This trigger has no end, so there is nothing to change back.
        assertEquals(emptyList<Pending>(), airPods.pending)
        airPods.mode = 3
        assertEquals(nothing, airPods.step(2))
    }

    @Test
    fun theFirstEarReportAfterAConnectFiresNothing() {
        val airPods = Session(IN_EAR to toMode(2), ONE_OUT to toMode(4), mode = 3)
        assertEquals(nothing, airPods.step(2))
        airPods.step(null, connected = false)
        airPods.step(null)
        assertEquals(nothing, airPods.step(1))
    }

    @Test
    fun aModeThatIsAlreadySetIsNotSentAgain() {
        val airPods = Session(IN_EAR to toMode(2), CALL to toMode(2))
        airPods.step(0)
        assertEquals(nothing, airPods.step(1))
        assertEquals(nothing, airPods.step(1, inCall = true))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun oneOutIsOverWhenBothAreIn() {
        val airPods = Session(ONE_OUT to awarenessOff, awareness = true)
        airPods.step(2)
        assertEquals(listOf(SetConversationAwareness(false)), airPods.step(1))
        assertEquals(nothing, airPods.step(0))
        assertEquals(1, airPods.pending.size)
        assertEquals(nothing, airPods.step(1))
        assertEquals(listOf(SetConversationAwareness(true)), airPods.step(2))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun theWayBackSurvivesTheCase() {
        val airPods = Session(ONE_OUT to awarenessOff, awareness = true)
        airPods.step(2)
        airPods.step(1)
        airPods.step(0)
        assertEquals(nothing, airPods.step(null, connected = false))
        // The next connection: the settings are reported after the ears.
        airPods.awareness = null
        assertEquals(nothing, airPods.step(null))
        assertEquals(nothing, airPods.step(2))
        airPods.awareness = false
        assertEquals(listOf(SetConversationAwareness(true)), airPods.step(2))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun aLinkDropDuringACallKeepsTheWayBack() {
        val airPods = Session(CALL to toMode(3))
        airPods.step(2)
        airPods.step(2, inCall = true)
        airPods.step(null, inCall = true, connected = false)
        airPods.mode = 0
        assertEquals(nothing, airPods.step(null, inCall = true))
        assertEquals(nothing, airPods.step(2, inCall = true))
        airPods.mode = 3
        assertEquals(listOf(SetMode(2)), airPods.step(2))
    }

    @Test
    fun aCallWinsOverPuttingThemIn() {
        val airPods = Session(IN_EAR to toMode(2), CALL to toMode(3), mode = 4)
        airPods.step(0, inCall = true)
        assertEquals(listOf(SetMode(2), SetMode(3)), airPods.step(1, inCall = true))
        assertEquals(listOf(Pending(CALL, 2, 3, null, null)), airPods.pending)
    }

    @Test
    fun aRoutineThatEndsFirstHandsItsWayBackToTheOther() {
        val airPods = Session(ONE_OUT to toMode(3), CALL to toMode(2), mode = 4)
        airPods.step(2)
        assertEquals(listOf(SetMode(3)), airPods.step(1))
        assertEquals(listOf(SetMode(2)), airPods.step(1, inCall = true))
        assertEquals(nothing, airPods.step(2, inCall = true))
        assertEquals(listOf(SetMode(4)), airPods.step(2))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun bothRoutinesCanEndInOneStep() {
        val airPods = Session(ONE_OUT to toMode(3), CALL to toMode(2), mode = 4)
        airPods.step(2)
        airPods.step(1)
        airPods.step(1, inCall = true)
        airPods.step(0)
        assertEquals(listOf(SetMode(4)), airPods.step(2))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun theLaterRoutineGivesBackWhatTheFirstHadSet() {
        val airPods = Session(ONE_OUT to toMode(3), CALL to toMode(2))
        airPods.step(2)
        airPods.step(1)
        assertEquals(listOf(SetMode(2)), airPods.step(1, inCall = true))
        assertEquals(listOf(SetMode(3)), airPods.step(1))
        assertEquals(listOf(SetMode(2)), airPods.step(2))
    }

    @Test
    fun aModeTheUserChoseBetweenTwoRoutinesComesBack() {
        val airPods = Session(ONE_OUT to toMode(2), CALL to toMode(2), mode = 1)
        airPods.step(2)
        airPods.step(1)
        airPods.mode = 4
        assertEquals(listOf(SetMode(2)), airPods.step(1, inCall = true))
        assertEquals(nothing, airPods.step(2, inCall = true))
        assertEquals(listOf(SetMode(4)), airPods.step(2))
    }

    @Test
    fun twoRoutinesWithTheSameModeKeepItUntilBothAreOver() {
        val outFirst = Session(ONE_OUT to toMode(3), CALL to toMode(3))
        outFirst.step(2)
        assertEquals(listOf(SetMode(3)), outFirst.step(1))
        assertEquals(nothing, outFirst.step(1, inCall = true))
        assertEquals(nothing, outFirst.step(2, inCall = true))
        assertEquals(listOf(SetMode(2)), outFirst.step(2))

        val callFirst = Session(ONE_OUT to toMode(3), CALL to toMode(3))
        callFirst.step(2)
        assertEquals(listOf(SetMode(3)), callFirst.step(2, inCall = true))
        assertEquals(nothing, callFirst.step(1, inCall = true))
        assertEquals(nothing, callFirst.step(1))
        assertEquals(listOf(SetMode(2)), callFirst.step(2))
    }

    @Test
    fun aRoutineThatIsOffOrEmptyDoesNothing() {
        val airPods = Session(
            CALL to toMode(3).copy(enabled = false),
            ONE_OUT to Routine(enabled = true, revert = true)
        )
        airPods.step(2)
        assertEquals(nothing, airPods.step(2, inCall = true))
        assertEquals(nothing, airPods.step(1, inCall = true))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun anUnknownValueIsReplacedButNotChangedBack() {
        val airPods = Session(CALL to toMode(3).copy(conversationAwareness = false), mode = 0)
        airPods.step(2)
        assertEquals(listOf(SetMode(3), SetConversationAwareness(false)), airPods.step(2, inCall = true))
        assertEquals(emptyList<Pending>(), airPods.pending)
    }

    @Test
    fun theFirstSwitchOnPicksWhatTheAirPodsHave() {
        assertEquals(toMode(3), RoutineEngine.defaultFor(CALL, listOf(3, 2), true))
        assertNull(RoutineEngine.defaultFor(CALL, emptyList(), true))
        assertEquals(awarenessOff, RoutineEngine.defaultFor(ONE_OUT, listOf(3, 2), true))
        assertEquals(toMode(3), RoutineEngine.defaultFor(ONE_OUT, listOf(3, 2), false))
        assertNull(RoutineEngine.defaultFor(ONE_OUT, emptyList(), false))
        assertEquals(Routine(enabled = true, mode = 2), RoutineEngine.defaultFor(IN_EAR, listOf(3, 2), true))
        assertNull(RoutineEngine.defaultFor(IN_EAR, listOf(3), true))
    }
}
