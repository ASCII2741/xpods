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

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Shares one heart-rate session between every screen and controller that wants readings.
 * The sensor runs while at least one holder is retained. Never log the readings.
 */
internal class HeartRateHub(
    private val scope: CoroutineScope,
    private val stream: HeartRateStream,
    private val firmware: () -> String?
) {
    private val lock = Any()
    private var holders = 0 // guarded by lock
    private val jobs = LinkedHashSet<Job>() // guarded by lock: every job that may still write the state

    private val _state = MutableStateFlow<HeartRateState>(HeartRateState.Idle)
    val state: StateFlow<HeartRateState> = _state.asStateFlow()

    /** Starts measuring on the first holder, stops when the last one closes. close() is idempotent. */
    fun retain(): AutoCloseable {
        synchronized(lock) {
            holders++
            if (holders == 1) startSession()
        }
        val closed = AtomicBoolean(false)
        return AutoCloseable {
            if (closed.compareAndSet(false, true)) release()
        }
    }

    /** Starts a new session after the last one ended as unavailable, while someone still holds the hub. */
    fun retry() {
        synchronized(lock) {
            if (holders > 0 && _state.value is HeartRateState.Unavailable) startSession()
        }
    }

    private fun release() {
        synchronized(lock) {
            holders--
            if (holders == 0) replaceJobs { _state.value = HeartRateState.Idle }
        }
    }

    /** Lock held. */
    private fun startSession() {
        // Published at once so a second retry() or a stale-stop check sees the new session.
        _state.value = HeartRateState.Starting
        replaceJobs {
            stream.session(firmware()).collect { _state.value = it }
        }
    }

    /**
     * Lock held. Cancels every earlier job and runs [block] only after all of them finished, so
     * the old session's stop command and unlock always come before the next start (a quick
     * close and reopen never reports IN_USE). Joining all of them, not only the newest, keeps
     * this true when a job is itself cancelled before it got to run.
     */
    private fun replaceJobs(block: suspend () -> Unit) {
        val previous = jobs.toList()
        previous.forEach { it.cancel() }
        val job = scope.launch(Dispatchers.IO) {
            previous.forEach { it.join() }
            block()
        }
        jobs += job
        job.invokeOnCompletion { synchronized(lock) { jobs -= job } }
    }
}
