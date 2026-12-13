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

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import io.github.ascii2741.xpods.bluetooth.FakeHeartRateBuds.Companion.START
import io.github.ascii2741.xpods.bluetooth.FakeHeartRateBuds.Companion.STOP
import io.github.ascii2741.xpods.bluetooth.HeartRateState.Unavailable.Reason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Real coroutines with short timings; asserts the order of states and sent packets only. */
class HeartRateHubTest {
    private val timing = HeartRateStream.Timing(retryMs = 100, giveUpMs = 1_000, gapMs = 200, reviveMs = 400)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun hubFor(buds: FakeHeartRateBuds) = HeartRateHub(scope, buds.stream) { FakeHeartRateBuds.FIRMWARE_9 }

    private suspend fun HeartRateHub.await(expected: HeartRateState, timeoutMs: Long = 5_000) {
        withTimeout(timeoutMs) { state.first { it == expected } }
    }

    private suspend fun awaitSent(buds: FakeHeartRateBuds, expected: List<String>) {
        withTimeout(5_000) {
            while (FakeHeartRateBuds.collapse(buds.kinds()) != expected) delay(5)
        }
    }

    @Test
    fun twoHoldersShareOneSessionThatStopsOnlyAfterBothClose(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing).apply { onStart = { it.onPacket(FakeHeartRateBuds.ack()) } }
        val hub = hubFor(buds)
        val first = hub.retain()
        val second = hub.retain()
        hub.await(HeartRateState.Acquiring)

        first.close()
        first.close() // idempotent: must not release the second holder
        delay(300)
        assertEquals(listOf(START), FakeHeartRateBuds.collapse(buds.kinds()))
        assertEquals(HeartRateState.Acquiring, hub.state.value)

        second.close()
        hub.await(HeartRateState.Idle)
        assertEquals(listOf(START, STOP), FakeHeartRateBuds.collapse(buds.kinds()))
        assertEquals(1, buds.kinds().count { it == STOP })
    }

    @Test
    fun closeFollowedImmediatelyByRetainRestartsInsteadOfReportingInUse(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing).apply { onStart = { it.onPacket(FakeHeartRateBuds.ack()) } }
        val hub = hubFor(buds)
        val seen = CopyOnWriteArrayList<HeartRateState>()
        scope.launch(Dispatchers.Unconfined) { hub.state.collect { seen += it } }
        val first = hub.retain()
        hub.await(HeartRateState.Acquiring)

        first.close()
        val second = hub.retain()
        awaitSent(buds, listOf(START, STOP, START))
        hub.await(HeartRateState.Acquiring)
        assertEquals(listOf(START, STOP, START), FakeHeartRateBuds.collapse(buds.kinds()))
        assertTrue("states: $seen", seen.none { it is HeartRateState.Unavailable })

        second.close()
        hub.await(HeartRateState.Idle)
        assertEquals(listOf(START, STOP, START, STOP), FakeHeartRateBuds.collapse(buds.kinds()))
        assertTrue("states: $seen", seen.none { it is HeartRateState.Unavailable })
    }

    @Test
    fun rapidRetainAndCloseNeverOverlapsSessions(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing).apply { onStart = { it.onPacket(FakeHeartRateBuds.ack()) } }
        val hub = hubFor(buds)
        repeat(20) { hub.retain().close() }
        val last = hub.retain()
        hub.await(HeartRateState.Acquiring)
        last.close()
        hub.await(HeartRateState.Idle)

        val kinds = FakeHeartRateBuds.collapse(buds.kinds())
        kinds.forEachIndexed { index, kind ->
            assertEquals("sent: $kinds", if (index % 2 == 0) START else STOP, kind)
        }
        assertEquals(STOP, kinds.last())
    }

    @Test
    fun retryIsIgnoredWithoutHoldersAndRestartsAfterNoResponse(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing) // never answers at first
        val hub = hubFor(buds)
        hub.retry()
        delay(50)
        assertEquals(HeartRateState.Idle, hub.state.value)
        assertTrue(buds.sent.isEmpty())

        val handle = hub.retain()
        hub.await(HeartRateState.Unavailable(Reason.NO_RESPONSE), timeoutMs = 10_000)
        awaitSent(buds, listOf(START, STOP))

        buds.onStart = { it.onPacket(FakeHeartRateBuds.ack()) }
        hub.retry()
        hub.await(HeartRateState.Acquiring)
        assertEquals(listOf(START, STOP, START), FakeHeartRateBuds.collapse(buds.kinds()))

        handle.close()
        hub.await(HeartRateState.Idle)
        assertEquals(listOf(START, STOP, START, STOP), FakeHeartRateBuds.collapse(buds.kinds()))
    }

    @Test
    fun aDisconnectLeavesTheHubUnavailableUntilRetried(): Unit = runBlocking {
        val buds = FakeHeartRateBuds(timing).apply { onStart = { it.onPacket(FakeHeartRateBuds.ack()) } }
        val hub = hubFor(buds)
        val handle = hub.retain()
        hub.await(HeartRateState.Acquiring)
        buds.stream.disconnected()
        hub.await(HeartRateState.Unavailable(Reason.NOT_CONNECTED))
        assertEquals(listOf(START), FakeHeartRateBuds.collapse(buds.kinds()))

        hub.retry()
        hub.await(HeartRateState.Acquiring)
        handle.close()
        hub.await(HeartRateState.Idle)
        assertEquals(listOf(START, STOP), FakeHeartRateBuds.collapse(buds.kinds()))
    }
}
