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

import io.github.ascii2741.xpods.find.LastSeen
import kotlinx.coroutines.flow.StateFlow

/** One paired set of AirPods. */
data class KnownPair(
    /** Bluetooth address; passed back to [PairHost.usePair], never shown or logged. */
    val id: String,
    val name: String,
    val modelNumber: String?,
    /** The pair whose settings are live (`mac_address`). */
    val active: Boolean,
    /** The control connection is up for it. */
    val connected: Boolean,
    /** Its Bluetooth link is up right now. */
    val linked: Boolean,
    val lastSeen: LastSeen?
)

/** What the screens need from the running service. */
interface PairHost {
    /** True while a connect attempt or its retries are running. */
    val connecting: StateFlow<Boolean>

    fun knownPairs(): List<KnownPair>

    /** Makes a linked pair the one the app controls. False when it is not linked. Main thread. */
    fun usePair(id: String): Boolean
}

internal fun pairHostOf(service: Any?): PairHost? = service as? PairHost

internal object PairDirectory {
    /**
     * Every pair in [bonded], the (address, Bluetooth name) of bonded devices that list the AACP
     * UUID: the connected one first, then linked ones, then by when they were last seen. [saved] is
     * the active pair; names and model numbers come from [prefs]. Addresses compare without case.
     */
    fun build(
        prefs: Map<String, *>,
        bonded: List<Pair<String, String?>>,
        saved: String,
        connectedAddress: String?,
        linked: Set<String>,
        lastSeen: (String) -> LastSeen?
    ): List<KnownPair> = bonded.map { (address, bluetoothName) ->
        val active = address.equals(saved, ignoreCase = true)
        // Live keys belong to the active pair; the others have their values in slots.
        fun stored(key: String): String? =
            (prefs[if (active) key else PairPrefs.slot(address, key)] as? String)?.takeIf { it.isNotBlank() }
        KnownPair(
            id = address,
            name = stored("name") ?: bluetoothName?.takeIf { it.isNotBlank() } ?: "AirPods",
            modelNumber = stored("airpods_model_number"),
            active = active,
            connected = address.equals(connectedAddress, ignoreCase = true),
            linked = linked.any { it.equals(address, ignoreCase = true) },
            lastSeen = lastSeen(address)
        )
    }.sortedWith(
        compareByDescending<KnownPair> { it.connected }
            .thenByDescending { it.linked }
            // Descending puts null, never seen, last.
            .thenByDescending { it.lastSeen?.atMillis }
    )
}
