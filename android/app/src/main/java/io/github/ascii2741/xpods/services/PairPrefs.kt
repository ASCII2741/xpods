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

import io.github.ascii2741.xpods.bluetooth.AACPManager

/**
 * Per-pair settings. The un-prefixed keys in the "settings" file always hold the active pair's
 * values; a switch saves them under `pair:<ADDRESS>:<key>` and loads the new pair's. Never logs.
 */
internal object PairPrefs {
    /** Keys that belong to one pair. A key left out is shared between pairs; a global key put here resets on a switch. */
    val KEYS: List<String> = listOf(
        "airpods_info_mac",
        "name",
        "airpods_model_number",
        "airpods_manufacturer",
        "airpods_serial_number",
        "airpods_left_serial_number",
        "airpods_right_serial_number",
        "airpods_version1",
        "airpods_version2",
        "airpods_version3",
        "airpods_hardware_revision",
        "airpods_updater_identifier",
        "long_press_byte",
        "off_listening_mode",
        "automatic_ear_detection",
        "automatic_connection_ctrl_cmd",
        "dynamic_end_of_charge",
        "conversation_awareness",
        "left_single_press_action",
        "right_single_press_action",
        "left_double_press_action",
        "right_double_press_action",
        "left_triple_press_action",
        "right_triple_press_action",
        "left_long_press_action",
        "right_long_press_action",
        "camera_remote_gesture",
        "routine_pending",
        "drain_min_per_pct"
    ) + AACPManager.Companion.ProximityKeyType.entries.map { it.name }

    fun slot(address: String, key: String) = "pair:${address.uppercase()}:$key"

    /** Every saved slot of [address] among [keys], e.g. to forget a pair the user unpaired. */
    fun slotsOf(keys: Collection<String>, address: String): List<String> =
        keys.filter { it.startsWith(slot(address, "")) }

    /**
     * The edits (null value = remove) that make [to] the active pair, given every pref in [all] and
     * the saved pair [from]. The live values belong to `airpods_info_mac` when set, else to [from];
     * an older build could move `mac_address` without them. When they already belong to [to], or to
     * no pair yet, they are kept and only `mac_address` changes. Otherwise they are saved under
     * their owner and [to]'s saved values replace them (a never-seen pair starts with none).
     * An owner that is no longer bonded ([ownerBonded] false) gets no slots: its keys and serials
     * would otherwise stay forever, as no unpair event comes for it again.
     */
    fun planSwitch(
        all: Map<String, *>,
        from: String?,
        to: String,
        ownerBonded: (String) -> Boolean = { true }
    ): Map<String, Any?> {
        val owner = (all["airpods_info_mac"] as? String)?.takeIf { it.isNotBlank() }
            ?: from?.takeIf { it.isNotBlank() }
        val edits = LinkedHashMap<String, Any?>()
        if (owner != null && !owner.equals(to, ignoreCase = true)) {
            val keep = ownerBonded(owner)
            for (key in KEYS) edits[slot(owner, key)] = if (keep) all[key] else null
            for (key in KEYS) edits[key] = all[slot(to, key)]
        }
        edits["mac_address"] = to
        return edits
    }
}
