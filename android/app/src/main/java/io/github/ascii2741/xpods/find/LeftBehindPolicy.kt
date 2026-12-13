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

package io.github.ascii2741.xpods.find

/** Decides whether a lost connection is worth a "left behind?" notification. Pure. */
object LeftBehindPolicy {
    /**
     * Alerts when the feature is on, the AirPods did not come back, and they were not in the case.
     * Buds that were in the ears and buds simply lying out of the case both count; [wasWearing] is
     * part of the record but does not change the answer.
     */
    @Suppress("UNUSED_PARAMETER")
    fun shouldAlert(enabled: Boolean, wasWearing: Boolean, inCase: Boolean, reconnected: Boolean): Boolean =
        enabled && !reconnected && !inCase
}

/** Signal bars for the Find screen from the latest verified proximity advert. Pure. */
internal object NearbySignal {
    const val MAX_BARS = 5

    /** An advert older than this counts as not detected (BLEManager drops entries after 15 s too). */
    const val STALE_MS = 15_000L

    /**
     * 0 = not detected (no RSSI or a stale advert); otherwise 5 bars at -50 dBm or more,
     * 4 at -60, 3 at -70, 2 at -80 and 1 below that.
     */
    fun bars(rssi: Int, seenAtMillis: Long, nowMillis: Long): Int = when {
        rssi == 0 || nowMillis - seenAtMillis > STALE_MS -> 0
        rssi >= -50 -> 5
        rssi >= -60 -> 4
        rssi >= -70 -> 3
        rssi >= -80 -> 2
        else -> 1
    }
}
