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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirmwareVersionTest {
    @Test
    fun readsTheMajorVersionFromThePackedValue() {
        // AirPods Pro 3 on firmware 9: version3 "9503472" = 0x9102F0.
        assertEquals(9, FirmwareVersion.major("9503472"))
        assertEquals(10, FirmwareVersion.major((10 shl 20).toString()))
        assertEquals(10, FirmwareVersion.major("10485760"))
        assertEquals(7, FirmwareVersion.major("8000000"))
    }

    @Test
    fun ignoresSurroundingWhitespace() {
        assertEquals(9, FirmwareVersion.major(" 9503472\n"))
        assertEquals(9, FirmwareVersion.major("9503472\u0000"))
    }

    @Test
    fun returnsNullForMissingOrMalformedValues() {
        assertNull(FirmwareVersion.major(null))
        assertNull(FirmwareVersion.major(""))
        assertNull(FirmwareVersion.major("   "))
        assertNull(FirmwareVersion.major("unknown"))
        assertNull(FirmwareVersion.major("9A348"))
        assertNull(FirmwareVersion.major("91.3431046004000000.29"))
        assertNull(FirmwareVersion.major("-1"))
        // Below 0x100000 there is no major version in the packed value.
        assertNull(FirmwareVersion.major("1048575"))
    }
}
