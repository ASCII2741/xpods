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

package io.github.ascii2741.xpods.data

object FirmwareVersion {
    /**
     * Major version from the packed decimal version3 string, e.g. "9503472" (0x9102F0) -> 9.
     *
     * version3 is the last string of the device information packet (AACP opcode 0x1D): a decimal
     * number whose bits 20 and up hold the firmware major version (9503472 = 0x9102F0, major 9).
     * null when blank, not a number, or not a positive packed value.
     */
    fun major(version3: String?): Int? =
        version3?.trim { it.isWhitespace() || it == '\u0000' }
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?.ushr(20)
            ?.takeIf { it > 0 }
}
