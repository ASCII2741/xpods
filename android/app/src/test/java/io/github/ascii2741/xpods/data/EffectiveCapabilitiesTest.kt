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

import io.github.ascii2741.xpods.bluetooth.AdvertisedCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectiveCapabilitiesTest {
    private fun advertised(vararg ids: Int, complete: Boolean = true) =
        AdvertisedCapabilities(ids.toList().associateWith { 1L }, complete)

    @Test
    fun nothingKnownGivesNoCapabilities() {
        assertTrue(EffectiveCapabilities.of(null, null).isEmpty())
    }

    @Test
    fun advertisedListAddsFeaturesToGenericModel() {
        val generic = AirPodsGeneric()
        val result = EffectiveCapabilities.of(
            generic,
            advertised(AdvertisedCapabilities.HEART_RATE_MONITOR, AdvertisedCapabilities.SLEEP_DETECTION)
        )
        assertTrue(Capability.HRM in result)
        assertTrue(Capability.SLEEP_DETECTION in result)
        assertTrue(result.containsAll(generic.capabilities))
        assertFalse(Capability.PPE in result)
        assertFalse(Capability.HEARING_AID in result)
    }

    @Test
    fun advertisedListAddsPpeAndHearingAid() {
        val result = EffectiveCapabilities.of(
            null,
            advertised(AdvertisedCapabilities.HEARING_PROTECTION_PPE, AdvertisedCapabilities.HEARING_AID)
        )
        assertEquals(setOf(Capability.PPE, Capability.HEARING_AID), result)
    }

    @Test
    fun advertisedListNeverRemovesStaticCapabilities() {
        val pro3 = AirPodsPro3()
        val withoutHeartRate = advertised(AdvertisedCapabilities.CAMERA_CONTROL, AdvertisedCapabilities.PREFERENCE_EQ)
        val result = EffectiveCapabilities.of(pro3, withoutHeartRate)
        assertTrue(Capability.HRM in result)
        assertEquals(pro3.capabilities, result)
    }

    @Test
    fun withoutAdvertisedListTheModelSetIsUsed() {
        val pro3 = AirPodsPro3()
        assertEquals(pro3.capabilities, EffectiveCapabilities.of(pro3, null))
    }

    @Test
    fun incompleteListLeavesUnlistedSupportUnknown() {
        val partial = advertised(AdvertisedCapabilities.HEART_RATE_MONITOR, complete = false)
        assertNull(partial.supports(AdvertisedCapabilities.PREFERENCE_EQ))
        assertEquals(true, partial.supports(AdvertisedCapabilities.HEART_RATE_MONITOR))
    }

    @Test
    fun completeListWithoutIdMeansUnsupported() {
        val full = advertised(AdvertisedCapabilities.HEART_RATE_MONITOR)
        assertEquals(false, full.supports(AdvertisedCapabilities.PREFERENCE_EQ))
    }
}
