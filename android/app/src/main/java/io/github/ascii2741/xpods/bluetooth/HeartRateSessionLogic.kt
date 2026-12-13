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

/**
 * Timing rules of one heart-rate session, without coroutines or clocks so they can be tested
 * with explicit times. The caller waits [Step.nextTimeoutMs] for the next event and reports
 * either the event or the timeout.
 *
 * Before the first response (ACK, rejected or accepted report) the start command is resent
 * every [HeartRateStream.Timing.retryMs], and the session gives up after
 * [HeartRateStream.Timing.giveUpMs]. On a cold channel RTBuddy can drop commands without
 * acknowledging them. After the first response the session stays active. A gap of
 * [HeartRateStream.Timing.gapMs] without a sample shows Acquiring, and the start command is
 * resent when nothing was started or sampled for [HeartRateStream.Timing.reviveMs].
 */
internal class HeartRateSessionLogic(
    private val timing: HeartRateStream.Timing,
    private val startedAt: Long
) {
    /**
     * [emit] is the state to publish, or null when the visible state does not change.
     * [resendStart] asks for another start command. [finished] ends the session.
     */
    data class Step(
        val emit: HeartRateState?,
        val resendStart: Boolean,
        val finished: Boolean,
        val nextTimeoutMs: Long
    )

    private var responded = false
    private var lastSampleAt: Long? = null
    private var lastStartAt = startedAt
    private var shown: HeartRateState = HeartRateState.Starting

    /** How long to wait for the first event after the initial start command. */
    val initialTimeoutMs: Long get() = timing.retryMs.coerceAtMost(timing.giveUpMs).coerceAtLeast(1)

    fun onEvent(event: HeartRateProtocol.Event, now: Long): Step {
        responded = true
        val state = when (event) {
            is HeartRateProtocol.Event.Sample -> {
                lastSampleAt = now
                HeartRateState.Reading(event.bpm, now)
            }
            // A reading stays valid for gapMs, so one rejected report between samples
            // does not blank the display.
            is HeartRateProtocol.Event.Ack,
            is HeartRateProtocol.Event.Rejected -> if (isReading(now)) null else HeartRateState.Acquiring
        }
        return respondedStep(state, resendStart = false, now = now)
    }

    fun onTimeout(now: Long): Step {
        if (!responded) {
            val elapsed = now - startedAt
            if (elapsed >= timing.giveUpMs) {
                val unavailable = HeartRateState.Unavailable(HeartRateState.Unavailable.Reason.NO_RESPONSE)
                shown = unavailable
                return Step(unavailable, resendStart = false, finished = true, nextTimeoutMs = 0)
            }
            lastStartAt = now
            val next = minOf(timing.retryMs, timing.giveUpMs - elapsed).coerceAtLeast(1)
            return Step(null, resendStart = true, finished = false, nextTimeoutMs = next)
        }
        val state = if (isReading(now)) null else HeartRateState.Acquiring
        val lastActivity = maxOf(lastSampleAt ?: Long.MIN_VALUE, lastStartAt)
        val revive = now - lastActivity >= timing.reviveMs
        if (revive) lastStartAt = now
        return respondedStep(state, resendStart = revive, now = now)
    }

    private fun isReading(now: Long): Boolean = lastSampleAt?.let { now - it < timing.gapMs } == true

    private fun respondedStep(state: HeartRateState?, resendStart: Boolean, now: Long): Step {
        val emit = state?.takeIf { it != shown }
        if (emit != null) shown = emit
        // While a reading is shown, wake up when it goes stale even if other reports keep coming.
        val untilStale = lastSampleAt?.let { it + timing.gapMs - now }?.takeIf { it > 0 }
        return Step(emit, resendStart, finished = false, nextTimeoutMs = untilStale ?: timing.gapMs.coerceAtLeast(1))
    }
}
