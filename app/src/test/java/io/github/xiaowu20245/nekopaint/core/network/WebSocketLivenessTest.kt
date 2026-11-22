package io.github.xiaowu20245.nekopaint.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSocketLivenessTest {

    @Test
    fun freshConnectionIsNotStale() {
        assertFalse(
            isWebSocketStale(
                lastSeenAt = 1_000L,
                now = 30_000L,
                timeoutMs = 60_000L,
            ),
        )
    }

    @Test
    fun idleConnectionBeyondTimeoutIsStale() {
        assertTrue(
            isWebSocketStale(
                lastSeenAt = 1_000L,
                now = 61_000L,
                timeoutMs = 60_000L,
            ),
        )
    }

    @Test
    fun unknownLastSeenIsNotStale() {
        assertFalse(
            isWebSocketStale(
                lastSeenAt = 0L,
                now = 999_999L,
                timeoutMs = 60_000L,
            ),
        )
    }
}
