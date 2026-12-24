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

/** When [AirPodsService] tries the control connection again after a failed connect or a drop. Pure. */
internal object ConnectRetryPolicy {
    enum class Result {
        CONNECTED,
        /** Nothing to retry: already connected, superseded, or no socket could be made. */
        SKIPPED,
        FAILED
    }

    const val CONNECT_TIMEOUT_MS = 10_000L

    /** A connection that was up for less than this is not reopened, so a link that keeps dropping does not loop. */
    const val REOPEN_MIN_UPTIME_MS = 30_000L
    const val REOPEN_DELAY_MS = 3_000L

    private val retryDelaysMs = longArrayOf(2_000, 5_000, 10_000, 20_000, 30_000)

    /** Delay before retry [attempt] (1-based); null when no such retry is made. */
    fun delayMs(attempt: Int): Long? = retryDelaysMs.getOrNull(attempt - 1)

    /** Reopen a socket that closed unexpectedly while the Bluetooth link stays up. */
    fun shouldReopen(
        expected: Boolean,
        uptimeMs: Long,
        linked: Boolean,
        userDisconnected: Boolean,
        destroyed: Boolean
    ): Boolean = !expected && uptimeMs >= REOPEN_MIN_UPTIME_MS && linked && !userDisconnected && !destroyed
}
