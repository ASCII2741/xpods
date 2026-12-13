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

/**
 * The features the UI offers for the connected AirPods: the static set of the model, widened by
 * the capabilities the buds list in opcode 0x02. The advertised list only ever adds features;
 * it never removes a static one, because an incomplete or unusual list must not hide a feature
 * the model is known to have.
 */
object EffectiveCapabilities {
    private val advertisedFeatures = mapOf(
        AdvertisedCapabilities.SLEEP_DETECTION to Capability.SLEEP_DETECTION,
        AdvertisedCapabilities.HEART_RATE_MONITOR to Capability.HRM,
        AdvertisedCapabilities.HEARING_PROTECTION_PPE to Capability.PPE,
        AdvertisedCapabilities.HEARING_AID to Capability.HEARING_AID
    )

    fun of(model: AirPodsBase?, advertised: AdvertisedCapabilities?): Set<Capability> {
        val base = model?.capabilities.orEmpty()
        if (advertised == null) return base
        val added = advertisedFeatures.filterKeys { advertised.has(it) }.values
        return if (added.isEmpty()) base else base + added
    }
}
