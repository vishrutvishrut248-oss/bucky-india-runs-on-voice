package com.bucky.companion.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

fun interface InboxSource {
    suspend fun inbox(after: Long, waitSeconds: Int): Inbox
}

/** Where the poller remembers how far it has read, so that nothing is read twice after a restart and nothing is missed. */
interface CursorStore {
    var cursor: Long
}

/**
 * Reads the inbox for ever: a request that waits up to 50 s for news, then another. The longer poll keeps a small free server's request count low; FCM is still what wakes a sleeping phone.
 * This is also how location updates reach a phone whose siren is already sounding. A broken connection is not an error to show: it waits (2 s, 4 s ... 30 s) and tries again, and says whether it is online.
 */
class InboxPoller(
    private val source: InboxSource,
    private val store: CursorStore,
    private val onEvent: suspend (InboxEvent) -> Unit,
    private val onOnline: (Boolean) -> Unit = {},
    private val onSignedOut: () -> Unit = {},
    private val waitSeconds: Int = 50,
) {
    suspend fun run() {
        var failures = 0
        while (currentCoroutineContext().isActive) {
            try {
                val box = source.inbox(store.cursor, waitSeconds)
                if (failures > 0) onOnline(true)
                failures = 0
                for (event in box.events) onEvent(event)
                if (box.cursor > store.cursor) store.cursor = box.cursor
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (e.status == 401) { onSignedOut(); return }
                failures++
                if (failures == 1) onOnline(false)
                delay(backoffMs(failures))
            } catch (e: Exception) {
                failures++
                if (failures == 1) onOnline(false)
                delay(backoffMs(failures))
            }
        }
    }

    companion object {
        fun backoffMs(failures: Int): Long = minOf(30_000L, 1000L shl minOf(failures, 5))
    }
}
