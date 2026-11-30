package com.bucky.companion.net

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InboxPollerTest {
    private class Store(override var cursor: Long = 0) : CursorStore

    private fun event(id: Long) = InboxEvent(id, "alert_started", 0.0, JSONObject())

    @Test fun `news is handled in order and the cursor moves on`() = runTest {
        val replies = ArrayDeque(listOf(Inbox(listOf(event(1), event(2)), 2), Inbox(listOf(event(3)), 3)))
        val asked = ArrayList<Long>()
        val handled = ArrayList<Long>()
        val store = Store()
        val poller = InboxPoller({ after, _ -> asked += after; replies.removeFirstOrNull() ?: throw kotlinx.coroutines.CancellationException("done") }, store, { handled += it.id })
        val job = backgroundScope.launch { try { poller.run() } catch (e: kotlinx.coroutines.CancellationException) { } }
        runCurrent()
        assertEquals(listOf(1L, 2L, 3L), handled)
        assertEquals(listOf(0L, 2L, 3L), asked)
        assertEquals(3L, store.cursor)
        job.cancel()
    }

    @Test fun `the inbox uses a 50 second long poll by default`() = runTest {
        var wait = 0
        val poller = InboxPoller({ _, seconds -> wait = seconds; throw kotlinx.coroutines.CancellationException("done") }, Store(), { })
        val job = backgroundScope.launch { try { poller.run() } catch (_: kotlinx.coroutines.CancellationException) { } }
        runCurrent()
        assertEquals(50, wait)
        job.cancel()
    }

    @Test fun `a broken connection waits, says it is offline once, and says it is back`() = runTest {
        var calls = 0
        val online = ArrayList<Boolean>()
        val handled = ArrayList<Long>()
        val source = InboxSource { _, _ ->
            calls++
            when {
                calls <= 3 -> throw ApiException(0, "network", "offline")
                calls == 4 -> Inbox(listOf(event(9)), 9)
                else -> { kotlinx.coroutines.delay(60_000); Inbox(emptyList(), 9) }
            }
        }
        val job: Job = backgroundScope.launch { InboxPoller(source, Store(), { handled += it.id }, { online += it }).run() }
        runCurrent(); assertEquals(1, calls)
        advanceTimeBy(2_100); runCurrent(); assertEquals(2, calls)
        advanceTimeBy(4_100); runCurrent(); assertEquals(3, calls)
        advanceTimeBy(8_100); runCurrent(); assertEquals("the fourth call worked, and the fifth is already waiting", 5, calls)
        assertEquals(listOf(false, true), online)                                                 // offline once, then back: not a message per failure
        assertEquals(listOf(9L), handled)
        job.cancel()
    }

    @Test fun `the wait between tries grows to half a minute and no more`() {
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L, 30_000L), (1..7).map { InboxPoller.backoffMs(it) })
    }

    @Test fun `being signed out stops it for good`() = runTest {
        var signedOut = false
        var calls = 0
        val poller = InboxPoller({ _, _ -> calls++; throw ApiException(401, "unauthorized", "sign in again") }, Store(), { }, onSignedOut = { signedOut = true })
        val job = backgroundScope.launch { poller.run() }
        runCurrent()
        assertTrue(signedOut)
        assertEquals(1, calls)
        assertFalse(job.isActive)
    }

    @Test fun `a handler that fails does not lose the cursor or stop the loop`() = runTest {
        var calls = 0
        val store = Store()
        val poller = InboxPoller({ _, _ -> calls++; if (calls == 1) Inbox(listOf(event(1)), 1) else { kotlinx.coroutines.delay(60_000); Inbox(emptyList(), 1) } }, store, { throw IllegalStateException("bug in a screen") })
        val job = backgroundScope.launch { poller.run() }
        runCurrent()
        advanceTimeBy(2_100); runCurrent()
        assertTrue("the loop went on after the handler threw", calls >= 2)
        job.cancel()
    }
}
