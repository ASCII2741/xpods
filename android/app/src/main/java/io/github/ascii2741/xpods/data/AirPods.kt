/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2025 notice.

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

import io.github.ascii2741.xpods.R
import java.util.Collections.emptySet

open class AirPodsBase(
    val modelNumber: List<String>,
    val name: String,
    val displayName: String = "AirPods",
    val manufacturer: String = "Apple Inc.",
    // One original Xpods drawing set for every model (no per-model product renders).
    val budsRes: Int = R.drawable.xpods_buds,
    // The left, right and case images go to Android Settings as Bluetooth metadata icon URIs,
    // which it decodes with ImageDecoder, so they are PNG renders of the xpods_bud_left,
    // xpods_bud_right and xpods_case vectors (light palette, 192px); re-render if those change.
    val leftBudsRes: Int = R.drawable.xpods_meta_bud_left,
    val rightBudsRes: Int = R.drawable.xpods_meta_bud_right,
    val caseRes: Int = R.drawable.xpods_meta_case,
    val capabilities: Set<Capability>
)
enum class Capability {
    LISTENING_MODE,
    CONVERSATION_AWARENESS,
    STEM_CONFIG,
    HEAD_GESTURES,
    LOUD_SOUND_REDUCTION,
    PPE,
    SLEEP_DETECTION,
    HEARING_AID,
    ADAPTIVE_AUDIO,
    ADAPTIVE_VOLUME,
    SWIPE_FOR_VOLUME,
    HRM
}

class AirPods: AirPodsBase(
    modelNumber = listOf("A1523", "A1722"),
    name = "AirPods 1",
    capabilities = emptySet()
)

class AirPods2: AirPodsBase(
    modelNumber = listOf("A2032", "A2031"),
    name = "AirPods 2",
    capabilities = emptySet()
)

class AirPods3: AirPodsBase(
    modelNumber = listOf("A2565", "A2564"),
    name = "AirPods 3",
    capabilities = setOf(
        Capability.HEAD_GESTURES
    )
)

class AirPods4: AirPodsBase(
    modelNumber = listOf("A3053", "A3050", "A3054"),
    name = "AirPods 4",
    capabilities = setOf(
        Capability.HEAD_GESTURES,
        Capability.SLEEP_DETECTION,
        Capability.ADAPTIVE_VOLUME
    )
)

class AirPods4ANC: AirPodsBase(
    modelNumber = listOf("A3056", "A3055", "A3057"),
    name = "AirPods 4 (ANC)",
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.HEAD_GESTURES,
        Capability.ADAPTIVE_AUDIO,
        Capability.SLEEP_DETECTION,
        Capability.ADAPTIVE_VOLUME,
        Capability.STEM_CONFIG
    )
)

class AirPods5: AirPodsBase(
    modelNumber = listOf("A3531", "A3532", "A3533"),
    name = "AirPods 5",
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.HEAD_GESTURES,
        Capability.ADAPTIVE_AUDIO,
        Capability.SLEEP_DETECTION,
        Capability.ADAPTIVE_VOLUME,
        Capability.STEM_CONFIG
    )
)

class AirPods5WCC: AirPodsBase(
    modelNumber = listOf("A3439", "A3440", "A3441"),
    name = "AirPods 5 with Wireless Charging Case",
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.HEAD_GESTURES,
        Capability.ADAPTIVE_AUDIO,
        Capability.SLEEP_DETECTION,
        Capability.ADAPTIVE_VOLUME,
        Capability.STEM_CONFIG,
        Capability.SWIPE_FOR_VOLUME
    )
)

class AirPodsPro1: AirPodsBase(
    modelNumber = listOf("A2084", "A2083"),
    name = "AirPods Pro 1",
    displayName = "AirPods Pro",
    capabilities = setOf(
        Capability.LISTENING_MODE
    )
)

class AirPodsPro2Lightning: AirPodsBase(
    modelNumber = listOf("A2931", "A2699", "A2698"),
    name = "AirPods Pro 2 with Magsafe Charging Case (Lightning)",
    displayName = "AirPods Pro",
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.STEM_CONFIG,
        Capability.LOUD_SOUND_REDUCTION,
        Capability.SLEEP_DETECTION,
        Capability.HEARING_AID,
        Capability.ADAPTIVE_AUDIO,
        Capability.ADAPTIVE_VOLUME,
        Capability.SWIPE_FOR_VOLUME,
        Capability.HEAD_GESTURES
    )
)

class AirPodsPro2USBC: AirPodsBase(
    modelNumber = listOf("A3047", "A3048", "A3049"),
    name = "AirPods Pro 2 with Magsafe Charging Case (USB-C)",
    displayName = "AirPods Pro",
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.STEM_CONFIG,
        Capability.LOUD_SOUND_REDUCTION,
        Capability.SLEEP_DETECTION,
        Capability.HEARING_AID,
        Capability.ADAPTIVE_AUDIO,
        Capability.ADAPTIVE_VOLUME,
        Capability.SWIPE_FOR_VOLUME,
        Capability.HEAD_GESTURES
    )
)

class AirPodsPro3: AirPodsBase(
    modelNumber = listOf("A3063", "A3064", "A3065"),
    name = NAME,
    displayName = NAME,
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.HEAD_GESTURES,
        Capability.STEM_CONFIG,
        Capability.LOUD_SOUND_REDUCTION,
        Capability.PPE,
        Capability.SLEEP_DETECTION,
        Capability.HEARING_AID,
        Capability.ADAPTIVE_AUDIO,
        Capability.ADAPTIVE_VOLUME,
        Capability.SWIPE_FOR_VOLUME,
        Capability.HRM
    )
) {
    companion object {
        const val NAME = "AirPods Pro 3"
        // This model is missing from the Proximity Pairing Message reference.
        // Confirmed only by capture E8: the BLEManager "proximity product id bytes" log line should read 27 20.
        const val PRODUCT_ID = 0x2027
    }
}

// AirPods Max: model numbers from Apple's "Identify your AirPods" page; one battery, no stems,
// no case. Max 1 (H1) only has listening modes; Max 2 features are from Apple's spec page.
class AirPodsMax: AirPodsBase(
    modelNumber = listOf("A2096"),
    name = "AirPods Max",
    displayName = "AirPods Max",
    capabilities = setOf(Capability.LISTENING_MODE)
)

class AirPodsMaxUSBC: AirPodsBase(
    modelNumber = listOf("A3184"),
    name = "AirPods Max (USB-C)",
    displayName = "AirPods Max",
    capabilities = setOf(Capability.LISTENING_MODE)
)

class AirPodsMax2: AirPodsBase(
    modelNumber = listOf("A3454"),
    name = "AirPods Max 2",
    displayName = "AirPods Max",
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.ADAPTIVE_AUDIO,
        Capability.ADAPTIVE_VOLUME,
        Capability.LOUD_SOUND_REDUCTION
    )
)

/**
 * Fallback for model numbers this build does not know, e.g. a newer AirPods generation. Only
 * listening mode, conversation awareness and stem configuration are assumed; the capability list
 * the AirPods advertise (AACP opcode 0x02) adds the rest. Not part of [AirPodsModels.models].
 */
class AirPodsGeneric: AirPodsBase(
    modelNumber = emptyList(),
    name = "AirPods",
    displayName = "AirPods",
    capabilities = setOf(
        Capability.LISTENING_MODE,
        Capability.CONVERSATION_AWARENESS,
        Capability.STEM_CONFIG
    )
)

data class AirPodsInstance(
    val name: String,
    val model: AirPodsBase,
    val actualModelNumber: String,
    val serialNumber: String?,
    val leftSerialNumber: String?,
    val rightSerialNumber: String?,
    val version1: String?,
    val version2: String?,
    val version3: String?,
)

object AirPodsModels {
    val models: List<AirPodsBase> = listOf(
        AirPods(),
        AirPods2(),
        AirPods3(),
        AirPods4(),
        AirPods4ANC(),
        AirPods5(),
        AirPods5WCC(),
        AirPodsPro1(),
        AirPodsPro2Lightning(),
        AirPodsPro2USBC(),
        AirPodsPro3(),
        AirPodsMax(),
        AirPodsMaxUSBC(),
        AirPodsMax2()
    )

    fun getModelByModelNumber(modelNumber: String): AirPodsBase? {
        val normalized = modelNumber.trim { it.isWhitespace() || it == '\u0000' }.uppercase()
        return models.find { normalized in it.modelNumber }
    }

    /** The known model for [modelNumber] (trimmed, case-insensitive), or [AirPodsGeneric] when unknown. */
    fun resolve(modelNumber: String): AirPodsBase {
        val normalized = modelNumber.trim { it.isWhitespace() || it == '\u0000' }.uppercase()
        return getModelByModelNumber(normalized) ?: AirPodsGeneric()
    }
}
