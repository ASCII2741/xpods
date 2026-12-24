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

import android.content.Context
import androidx.core.content.edit

/** What starts a routine. There is one [Routine] for each, stored under [prefKey]. */
enum class RoutineTrigger(val prefKey: String) {
    IN_EAR("routine_in_ear"), ONE_OUT("routine_one_out"), CALL("routine_call")
}

/** What one trigger changes. A null setting is left alone. */
data class Routine(
    val enabled: Boolean = false,
    /** 1 off, 2 noise cancellation, 3 transparency, 4 adaptive. */
    val mode: Int? = null,
    val conversationAwareness: Boolean? = null,
    /** Change back when the trigger is over; for ONE_OUT and CALL only. */
    val revert: Boolean = false
)

/** How routines and their open changes are stored. -1 stands for a setting that is left alone. */
object RoutineCodec {
    private const val NO_CHANGE = -1

    /** Four numbers, for example "1;3;-1;1": enabled, mode, Conversation Awareness, revert. */
    fun encode(routine: Routine): String = listOf(
        if (routine.enabled) 1 else 0,
        routine.mode ?: NO_CHANGE,
        number(routine.conversationAwareness),
        if (routine.revert) 1 else 0
    ).joinToString(";")

    fun decode(text: String?): Routine? {
        val fields = text?.split(';')?.map { it.toIntOrNull() ?: return null } ?: return null
        if (fields.size != 4) return null
        val (enabled, mode, conversationAwareness, revert) = fields
        if (!isMode(mode)) return null
        return Routine(
            enabled = enabled == 1,
            mode = mode.takeIf { it != NO_CHANGE },
            conversationAwareness = switch(conversationAwareness),
            revert = revert == 1
        )
    }

    /** One entry each, for example "CALL;2;3;-1;-1": trigger, mode before and set, Conversation Awareness before and set. */
    fun encodePending(pending: List<RoutineEngine.Pending>): String = pending.joinToString("|") {
        listOf(
            it.trigger.name,
            it.modeBefore ?: NO_CHANGE,
            it.modeSet ?: NO_CHANGE,
            number(it.caBefore),
            number(it.caSet)
        ).joinToString(";")
    }

    /** Leaves out a damaged entry. */
    fun decodePending(text: String?): List<RoutineEngine.Pending> = text.orEmpty().split('|').mapNotNull { entry ->
        val fields = entry.split(';')
        val trigger = RoutineTrigger.entries.find { it.name == fields[0] }
        val values = fields.drop(1).mapNotNull { it.toIntOrNull() }
        if (trigger == null || fields.size != 5 || values.size != 4) return@mapNotNull null
        val (modeBefore, modeSet, caBefore, caSet) = values
        if (!isMode(modeBefore) || !isMode(modeSet)) return@mapNotNull null
        RoutineEngine.Pending(
            trigger = trigger,
            modeBefore = modeBefore.takeIf { it != NO_CHANGE },
            modeSet = modeSet.takeIf { it != NO_CHANGE },
            caBefore = switch(caBefore),
            caSet = switch(caSet)
        )
    }

    private fun number(on: Boolean?): Int = on?.let { if (it) 1 else 0 } ?: NO_CHANGE

    private fun switch(number: Int): Boolean? = if (number == NO_CHANGE) null else number == 1

    private fun isMode(number: Int): Boolean = number == NO_CHANGE || number in 1..4
}

/** The routines in the private `settings` preferences file. They apply to every pair of AirPods; [pending] does not. */
class RoutineStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Only the routines that were saved before. */
    fun load(): Map<RoutineTrigger, Routine> = buildMap {
        for (trigger in RoutineTrigger.entries) {
            RoutineCodec.decode(preferences.getString(trigger.prefKey, null))?.let { put(trigger, it) }
        }
    }

    fun save(trigger: RoutineTrigger, routine: Routine) {
        preferences.edit { putString(trigger.prefKey, RoutineCodec.encode(routine)) }
    }

    /** What is still to change back on the active pair. Kept on disk, so that a killed process does not make a change permanent. */
    var pending: List<RoutineEngine.Pending>
        get() = RoutineCodec.decodePending(preferences.getString(KEY_PENDING, null))
        set(value) = preferences.edit {
            if (value.isEmpty()) remove(KEY_PENDING) else putString(KEY_PENDING, RoutineCodec.encodePending(value))
        }

    private companion object {
        /** One of the keys that a switch to another pair saves and restores. */
        const val KEY_PENDING = "routine_pending"
    }
}
