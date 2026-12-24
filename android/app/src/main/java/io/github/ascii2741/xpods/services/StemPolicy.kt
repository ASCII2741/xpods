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

package io.github.ascii2741.xpods.services

import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.StemPressType
import io.github.ascii2741.xpods.data.StemAction

/** What a stem press may do, and how the choice for each AirPod is stored. */
internal object StemPolicy {
    /** A single press is left out: it also answers calls, and customising it might break that. */
    val REMAPPABLE: List<StemPressType> =
        listOf(StemPressType.DOUBLE_PRESS, StemPressType.TRIPLE_PRESS, StemPressType.LONG_PRESS)

    /**
     * The modes "Change listening mode" goes through until the user chooses: noise cancellation (2),
     * transparency (4) and adaptive (8), without off (1).
     */
    const val DEFAULT_CYCLE_MODES = 0b1110

    /** "left_double_press_action" etc.; the keys already in [PairPrefs.KEYS]. */
    fun prefKey(left: Boolean, type: StemPressType): String =
        "${if (left) "left" else "right"}_${type.name.lowercase()}_action"

    /** The stored action, or the default of [type] for null or an unknown name. */
    fun parse(stored: String?, type: StemPressType): StemAction =
        stored?.let { StemAction.fromString(it) } ?: StemAction.defaultActions.getValue(type)

    /**
     * True when the buds must send raw events for [type]. During a call only the camera remote asks for
     * them, so that the presses answer, mute and hang up.
     */
    fun customised(
        left: StemAction,
        right: StemAction,
        type: StemPressType,
        cameraRemote: StemPressType?,
        inCall: Boolean
    ): Boolean {
        val default = StemAction.defaultActions.getValue(type)
        return cameraRemote == type || !inCall && (left != default || right != default)
    }

    /** What the screen offers for [type]; a press that cannot be changed has only its default. */
    fun choices(type: StemPressType, conversationAwareness: Boolean): List<StemAction> =
        if (type !in REMAPPABLE) {
            listOf(StemAction.defaultActions.getValue(type))
        } else {
            listOfNotNull(
                StemAction.PLAY_PAUSE,
                StemAction.NEXT_TRACK,
                StemAction.PREVIOUS_TRACK,
                StemAction.CYCLE_NOISE_CONTROL_MODES,
                StemAction.TOGGLE_CONVERSATION_AWARENESS.takeIf { conversationAwareness },
                StemAction.SAY_BATTERY,
                StemAction.DIGITAL_ASSISTANT,
                StemAction.NONE
            )
        }
}
