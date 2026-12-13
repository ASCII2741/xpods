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

package io.github.ascii2741.xpods.bluetooth

import io.github.ascii2741.xpods.data.AirPodsGeneric
import io.github.ascii2741.xpods.data.AirPodsMax
import io.github.ascii2741.xpods.data.AirPodsMax2
import io.github.ascii2741.xpods.data.AirPodsMaxUSBC
import io.github.ascii2741.xpods.data.AirPodsModels
import io.github.ascii2741.xpods.data.AirPodsPro3
import io.github.ascii2741.xpods.data.Capability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AirPodsRecognitionTest {
    private fun advertisement(low: Byte, high: Byte = 0x20, size: Int = 27) =
        byteArrayOf(0x07, 0x19, 0x01, low, high).copyOf(size)

    @Test
    fun identifiesPro3ByLittleEndianProductId() {
        val data = advertisement(0x27)
        assertEquals("AirPods Pro 3", BLEManager.proximityModelName(data))
        data.fill(0x7f, fromIndex = 11)
        assertEquals("AirPods Pro 3", BLEManager.proximityModelName(data))
        assertTrue(BLEManager.proximityModelName(advertisement(0x20, 0x27))!!.startsWith("Unknown"))
    }

    @Test
    fun acceptsAdvertisementsLongerThan27Bytes() {
        val data = advertisement(0x27, 0x20, size = 29)
        assertEquals(29, data.size)
        assertEquals(AirPodsPro3.NAME, BLEManager.proximityModelName(data))
        assertNull(BLEManager.proximityModelName(data.clone().apply { this[0] = 0x10 }))
        assertNull(BLEManager.proximityModelName(data.clone().apply { this[1] = 0x1B }))
    }

    @Test
    fun keepsEarlierModelsDistinct() {
        assertEquals("AirPods Pro 2 (USB-C)", BLEManager.proximityModelName(advertisement(0x24)))
        assertEquals("AirPods Pro 2", BLEManager.proximityModelName(advertisement(0x14)))
        assertEquals("AirPods 3", BLEManager.proximityModelName(advertisement(0x13)))
    }

    @Test
    fun ignoresMalformedOrUnrelatedAdvertisements() {
        val data = advertisement(0x27)
        assertNull(BLEManager.proximityModelName(data.copyOf(26)))
        assertNull(BLEManager.proximityModelName(data.clone().apply { this[0] = 0x10 }))
        assertNull(BLEManager.proximityModelName(data.clone().apply { this[1] = 0x11 }))
    }

    @Test
    fun allPro3ModelsUseTheSameCapabilitiesAndDisplayName() {
        for (number in listOf("A3063", "A3064", "A3065", " a3064\u0000")) {
            val model = requireNotNull(AirPodsModels.getModelByModelNumber(number))
            assertTrue(model is AirPodsPro3)
            assertEquals("AirPods Pro 3", model.displayName)
            assertTrue(Capability.HRM in model.capabilities)
        }
        assertFalse(Capability.HRM in AirPodsModels.getModelByModelNumber("A3049")!!.capabilities)
        assertNull(AirPodsModels.getModelByModelNumber("A30640"))
    }

    @Test
    fun resolvesUnknownModelNumbersToTheGenericModel() {
        assertNull(AirPodsModels.getModelByModelNumber("A9999"))
        val model = AirPodsModels.resolve("A9999")
        assertTrue(model is AirPodsGeneric)
        assertEquals("AirPods", model.name)
        assertEquals("AirPods", model.displayName)
        assertEquals(
            setOf(Capability.LISTENING_MODE, Capability.CONVERSATION_AWARENESS, Capability.STEM_CONFIG),
            model.capabilities
        )
        assertTrue(AirPodsModels.resolve("") is AirPodsGeneric)
        assertTrue(AirPodsModels.models.none { it is AirPodsGeneric })
    }

    @Test
    fun resolveNormalisesCaseAndWhitespace() {
        val model = AirPodsModels.resolve("a3064 ")
        assertTrue(model is AirPodsPro3)
        assertEquals(AirPodsPro3().capabilities, model.capabilities)
    }

    @Test
    fun resolvesTheAirPodsMaxModels() {
        assertTrue(AirPodsModels.resolve("A2096") is AirPodsMax)
        assertTrue(AirPodsModels.resolve("a3184") is AirPodsMaxUSBC)
        assertTrue(AirPodsModels.resolve("A3454") is AirPodsMax2)
        assertEquals(setOf(Capability.LISTENING_MODE), AirPodsMax().capabilities)
        assertEquals(setOf(Capability.LISTENING_MODE), AirPodsMaxUSBC().capabilities)
        val headsetOnly = setOf(
            Capability.STEM_CONFIG, Capability.HRM, Capability.PPE, Capability.HEARING_AID,
            Capability.SLEEP_DETECTION, Capability.HEAD_GESTURES, Capability.SWIPE_FOR_VOLUME
        )
        for (model in listOf(AirPodsMax(), AirPodsMaxUSBC(), AirPodsMax2())) {
            assertTrue(model.name, model.capabilities.intersect(headsetOnly).isEmpty())
        }
    }

    @Test
    fun namesTheNewProductIdsAndSkipsMaxAdverts() {
        assertEquals("AirPods 5", BLEManager.proximityModelName(advertisement(0x36)))
        assertEquals("AirPods 5 (Wireless Charging Case)", BLEManager.proximityModelName(advertisement(0x30)))
        assertEquals("AirPods Max 2", BLEManager.proximityModelName(advertisement(0x2D)))
        for (low in listOf<Byte>(0x0A, 0x1F, 0x2D)) assertTrue(BLEManager.isMaxAdvert(advertisement(low)))
        for (low in listOf<Byte>(0x27, 0x24, 0x36)) assertFalse(BLEManager.isMaxAdvert(advertisement(low)))
    }

    @Test
    fun resolveMatchesEveryKnownModelNumber() {
        for (model in AirPodsModels.models) {
            assertTrue(model.modelNumber.isNotEmpty())
            for (number in model.modelNumber) {
                val resolved = AirPodsModels.resolve(number)
                assertSame(model::class.java, resolved::class.java)
                assertEquals(model.capabilities, resolved.capabilities)
                assertSame(model, AirPodsModels.resolve(number.lowercase()))
            }
        }
    }
}
