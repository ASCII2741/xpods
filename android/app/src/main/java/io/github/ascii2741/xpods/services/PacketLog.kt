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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.github.ascii2741.xpods.bluetooth.PacketRedactor

/**
 * Memory-only packet log for troubleshooting. Entries are redacted through [PacketRedactor],
 * numbered so identical packets stay distinct, and kept in arrival order. Nothing is persisted.
 */
internal class PacketLog(
    private val capacity: Int = 1000,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val deque = ArrayDeque<String>()
    private var counter = 0L
    private val _entries = MutableStateFlow<Set<String>>(emptySet())
    val entries: StateFlow<Set<String>> = _entries.asStateFlow()

    /** [direction] is "Phone" for sent packets and "AirPods" for received ones. */
    @Synchronized
    fun add(direction: String, packet: ByteArray) {
        counter++
        val entry = "#%d %tT.%<tL %s: %s".format(
            counter, clock(), direction, PacketRedactor.toLogString(packet)
        )
        deque.addLast(entry)
        while (deque.size > capacity.coerceAtLeast(1)) deque.removeFirst()
        _entries.value = LinkedHashSet(deque)
    }

    @Synchronized
    fun clear() {
        deque.clear()
        _entries.value = emptySet()
    }
}
