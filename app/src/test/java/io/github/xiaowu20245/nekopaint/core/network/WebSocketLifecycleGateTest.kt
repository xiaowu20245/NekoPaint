package io.github.xiaowu20245.nekopaint.core.network

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WebSocketLifecycleGateTest {

    @Test
    fun foregroundAllowsImmediately() = runTest {
        val gate = WebSocketLifecycleGate(initialForeground = true)

        gate.awaitForeground()

        assertTrue(gate.isForeground)
    }

    @Test
    fun backgroundSuspendsUntilResumed() = runTest {
        val gate = WebSocketLifecycleGate(initialForeground = false)
        var resumed = false
        val waiter = launch {
            gate.awaitForeground()
            resumed = true
        }
        runCurrent()

        assertFalse(gate.isForeground)
        assertFalse(resumed)

        gate.update(true)
        runCurrent()

        assertTrue(gate.isForeground)
        assertTrue(resumed)
        assertTrue(waiter.isCompleted)
    }

    @Test
    fun goingBackgroundAgainSuspendsNextAwait() = runTest {
        val gate = WebSocketLifecycleGate(initialForeground = true)
        gate.awaitForeground()

        gate.update(false)
        var resumed = false
        val waiter = launch {
            gate.awaitForeground()
            resumed = true
        }
        runCurrent()

        assertFalse(resumed)

        gate.update(true)
        runCurrent()

        assertTrue(resumed)
        assertTrue(waiter.isCompleted)
    }
}
