package dev.shulhi.rex

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

class ForegroundPollGateTest {
    @Test
    fun foregroundReturnsImmediately() = runBlocking {
        val gate = ForegroundPollGate(initialForeground = true)
        assertTrue(gate.isForeground)
        assertFalse(gate.isClosed)
        assertTrue(gate.awaitForeground())
    }

    @Test
    fun resumeWakesBackgroundWaiterImmediatelyWithoutPollingDelay() = runBlocking {
        val gate = ForegroundPollGate(initialForeground = true)
        gate.pause()
        assertFalse(gate.isForeground)

        val waiter = async(Dispatchers.Default) { gate.awaitForeground() }
        delay(25)
        assertFalse(waiter.isCompleted)

        val wakeMs = measureTimeMillis {
            gate.resume()
            assertTrue(waiter.await())
        }
        assertTrue("Expected immediate wake (<150ms), took ${wakeMs}ms", wakeMs < 150)
        assertTrue(gate.isForeground)
    }

    @Test
    fun closeWakesBackgroundWaiterWithFalseAndIsTerminal() = runBlocking {
        val gate = ForegroundPollGate(initialForeground = false)
        val waiter = async(Dispatchers.Default) { gate.awaitForeground() }
        delay(20)
        assertFalse(waiter.isCompleted)

        gate.close()
        assertFalse(waiter.await())
        assertTrue(gate.isClosed)
        assertFalse(gate.isForeground)

        // Subsequent resume/pause must not resurrect a closed gate.
        gate.resume()
        assertTrue(gate.isClosed)
        assertFalse(gate.isForeground)
        assertFalse(gate.awaitForeground())
    }

    @Test
    fun repeatedPauseResumeCyclesStayConsistent() = runBlocking {
        val gate = ForegroundPollGate()
        repeat(5) {
            gate.pause()
            val waiter = async(Dispatchers.Default) { gate.awaitForeground() }
            delay(10)
            assertFalse(waiter.isCompleted)
            gate.resume()
            assertTrue(waiter.await())
        }
    }
}
