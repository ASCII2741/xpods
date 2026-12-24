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

/** Decides what the routines send to the AirPods when the connection, the ears or a call change. */
object RoutineEngine {
    /** [budsInEar] is null until the first ear report of this connection. */
    data class Snapshot(val connected: Boolean, val budsInEar: Int?, val inCall: Boolean)

    /** What the AirPods report now; mode 0 = unknown. */
    data class Device(val mode: Int, val conversationAwareness: Boolean?)

    sealed interface Effect {
        data class SetMode(val mode: Int) : Effect
        data class SetConversationAwareness(val on: Boolean) : Effect
    }

    /** What to change back when [trigger] is over. Both values of a setting are null when there is nothing to undo. */
    data class Pending(
        val trigger: RoutineTrigger,
        val modeBefore: Int?,
        val modeSet: Int?,
        val caBefore: Boolean?,
        val caSet: Boolean?
    )

    data class Result(val effects: List<Effect>, val pending: List<Pending>)

    /**
     * Pure: the caller keeps [next] and the returned pending changes and passes them to the next call.
     * The pending changes belong to one pair of AirPods, so another pair starts with an empty list.
     */
    fun step(
        routines: Map<RoutineTrigger, Routine>,
        prev: Snapshot,
        next: Snapshot,
        device: Device,
        pending: List<Pending>
    ): Result {
        // Kept while disconnected: taking both out one by one and closing the case must not make a change permanent.
        if (!next.connected) return Result(emptyList(), pending)

        val effects = mutableListOf<Effect>()
        var now = device
        fun send(mode: Int?, conversationAwareness: Boolean?) {
            if (mode != null && mode != now.mode) {
                now = now.copy(mode = mode)
                effects += Effect.SetMode(mode)
            }
            if (conversationAwareness != null && conversationAwareness != now.conversationAwareness) {
                now = now.copy(conversationAwareness = conversationAwareness)
                effects += Effect.SetConversationAwareness(conversationAwareness)
            }
        }

        val open = pending.toMutableList()
        while (true) {
            val at = open.indexOfFirst { it.isOver(next, device) }
            if (at < 0) break
            val done = open.removeAt(at)
            // The routine that started after this one keeps what it set, and must not go back to a value set here.
            val later = open.getOrNull(at)
            if (later != null) {
                open[at] = later.copy(
                    modeBefore = if (later.modeBefore == done.modeSet) done.modeBefore else later.modeBefore,
                    caBefore = if (later.caBefore == done.caSet) done.caBefore else later.caBefore
                )
            }
            // Any value other than the one the routine set is the user's choice and stays.
            send(
                done.modeBefore.takeIf { later?.modeSet == null && now.mode == done.modeSet },
                done.caBefore.takeIf { later?.caSet == null && now.conversationAwareness == done.caSet }
            )
        }

        for (trigger in RoutineTrigger.entries) {
            val routine = routines[trigger]?.takeIf { it.enabled } ?: continue
            if (!starts(trigger, prev, next) || open.any { it.trigger == trigger }) continue
            if (trigger == RoutineTrigger.IN_EAR) {
                // A routine still in effect keeps what it set, and later goes back to what this one wants.
                val mode = open.indexOfFirst { it.modeSet != null }.takeIf { it >= 0 && routine.mode != null }
                val awareness = open.indexOfFirst { it.caSet != null }
                    .takeIf { it >= 0 && routine.conversationAwareness != null }
                mode?.let { open[it] = open[it].copy(modeBefore = routine.mode) }
                awareness?.let { open[it] = open[it].copy(caBefore = routine.conversationAwareness) }
                send(
                    if (mode == null) routine.mode else open.last { it.modeSet != null }.modeSet,
                    if (awareness == null) routine.conversationAwareness else open.last { it.caSet != null }.caSet
                )
                continue
            }
            val modeBefore = valueBefore(now.mode.takeIf { it != 0 }, routine.mode, open.map { it.modeSet })
            val caBefore = valueBefore(now.conversationAwareness, routine.conversationAwareness, open.map { it.caSet })
            send(routine.mode, routine.conversationAwareness)
            if (routine.revert && (modeBefore != null || caBefore != null)) {
                open += Pending(
                    trigger = trigger,
                    modeBefore = modeBefore,
                    modeSet = routine.mode.takeIf { modeBefore != null },
                    caBefore = caBefore,
                    caSet = routine.conversationAwareness.takeIf { caBefore != null }
                )
            }
        }
        return Result(effects, open)
    }

    /** The routine a row gets when it is switched on for the first time; null when nothing fits. */
    fun defaultFor(trigger: RoutineTrigger, modes: List<Int>, conversationAwareness: Boolean): Routine? = when {
        trigger == RoutineTrigger.IN_EAR -> Routine(enabled = true, mode = 2).takeIf { 2 in modes }
        trigger == RoutineTrigger.ONE_OUT && conversationAwareness ->
            Routine(enabled = true, conversationAwareness = false, revert = true)
        3 in modes -> Routine(enabled = true, mode = 3, revert = true)
        else -> null
    }

    private fun starts(trigger: RoutineTrigger, prev: Snapshot, next: Snapshot): Boolean = when (trigger) {
        RoutineTrigger.IN_EAR -> prev.budsInEar == 0 && next.worn
        RoutineTrigger.ONE_OUT -> prev.budsInEar == 2 && next.budsInEar == 1
        RoutineTrigger.CALL -> next.inWornCall && !prev.inWornCall
    }

    private fun Pending.isOver(next: Snapshot, device: Device): Boolean {
        // After a reconnect the settings arrive later than the ears: an unknown value is not the user's choice.
        if (modeSet != null && device.mode == 0) return false
        if (caSet != null && device.conversationAwareness == null) return false
        return when (trigger) {
            RoutineTrigger.IN_EAR -> true
            RoutineTrigger.ONE_OUT -> next.budsInEar == 2
            // The AirPods refuse a mode while none of them is in an ear.
            RoutineTrigger.CALL -> !next.inCall && next.worn
        }
    }

    /** The value to go back to: [now], if [wanted] replaces it or another open routine set the same value. */
    private fun <T> valueBefore(now: T?, wanted: T?, setByOthers: List<T?>): T? =
        now.takeIf { wanted != null && (it != wanted || it in setByOthers) }

    private val Snapshot.worn: Boolean get() = (budsInEar ?: 0) >= 1

    private val Snapshot.inWornCall: Boolean get() = connected && inCall && worn
}
