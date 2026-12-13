package com.goldai.mobile

import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketDataReliabilityTest {
    @Test
    fun latestRequestGateRejectsAnOlderResponse() {
        val gate = LatestRequestGate()
        val first = gate.begin("candles:M5")
        val second = gate.begin("candles:M5")

        assertTrue(second > first)
        assertFalse(gate.isLatest("candles:M5", first))
        assertTrue(gate.isLatest("candles:M5", second))
    }

    @Test
    fun differentRequestKeysHaveIndependentGenerations() {
        val gate = LatestRequestGate()
        val m5 = gate.begin("candles:M5")
        val h1 = gate.begin("candles:H1")

        assertTrue(gate.isLatest("candles:M5", m5))
        assertTrue(gate.isLatest("candles:H1", h1))
    }

    @Test
    fun concurrentIdenticalRequestsShareOneInFlightOperation() {
        val coordinator = SingleFlightRequestCoordinator<String, Int>()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executions = AtomicInteger(0)
        val executor = Executors.newFixedThreadPool(2)

        try {
            val first = executor.submit<Int> {
                coordinator.execute("M5") {
                    executions.incrementAndGet()
                    started.countDown()
                    check(release.await(3, TimeUnit.SECONDS))
                    42
                }
            }

            assertTrue(started.await(2, TimeUnit.SECONDS))

            val secondEntered = CountDownLatch(1)
            val second = executor.submit<Int> {
                secondEntered.countDown()
                coordinator.execute("M5") {
                    executions.incrementAndGet()
                    99
                }
            }

            assertTrue(secondEntered.await(2, TimeUnit.SECONDS))
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (coordinator.joinedRequestCount() == 0L && System.nanoTime() < deadline) {
                Thread.yield()
            }
            assertEquals(1L, coordinator.joinedRequestCount())
            release.countDown()

            assertEquals(42, first.get(3, TimeUnit.SECONDS))
            assertEquals(42, second.get(3, TimeUnit.SECONDS))
            assertEquals(1, executions.get())
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun failedSingleFlightOperationIsRemovedSoNextRefreshCanRetry() {
        val coordinator = SingleFlightRequestCoordinator<String, Int>()
        var attempts = 0

        try {
            coordinator.execute("spot") {
                attempts += 1
                throw IOException("temporary feed failure")
            }
        } catch (_: IOException) {
            // Expected: failed requests must not remain cached.
        }

        val recovered = coordinator.execute("spot") {
            attempts += 1
            7
        }

        assertEquals(7, recovered)
        assertEquals(2, attempts)
        assertEquals(0, coordinator.inFlightCount())
    }

    @Test
    fun retryPolicyRetriesTransientHttpAndTransportFailures() {
        assertTrue(MarketDataRetryPolicy.shouldRetry(MarketDataHttpException(429), 1))
        assertTrue(MarketDataRetryPolicy.shouldRetry(MarketDataHttpException(503), 2))
        assertTrue(MarketDataRetryPolicy.shouldRetry(java.net.SocketTimeoutException(), 1))
    }

    @Test
    fun retryPolicyDoesNotRetryPermanentClientErrorsOrExceedAttemptLimit() {
        assertFalse(MarketDataRetryPolicy.shouldRetry(MarketDataHttpException(400), 1))
        assertFalse(MarketDataRetryPolicy.shouldRetry(MarketDataHttpException(503), 3))
        assertFalse(MarketDataRetryPolicy.shouldRetry(IOException("invalid payload"), 1))
    }

    @Test
    fun retryBackoffIsBoundedAndIncreasing() {
        assertEquals(350L, MarketDataRetryPolicy.delayBeforeRetryMillis(1))
        assertEquals(900L, MarketDataRetryPolicy.delayBeforeRetryMillis(2))
        assertEquals(1_500L, MarketDataRetryPolicy.delayBeforeRetryMillis(3))
    }

    @Test
    fun cancelledClosedCircuitOperationDoesNotCountAsProviderFailure() {
        val breaker = FeedCircuitBreaker(failureThreshold = 3)
        try {
            breaker.execute("spot") {
                throw CancellationException("screen stopped")
            }
        } catch (_: CancellationException) {
            // Expected lifecycle cancellation.
        }

        val snapshot = breaker.snapshot("spot")
        assertEquals(FeedCircuitState.CLOSED, snapshot.state)
        assertEquals(0, snapshot.consecutiveFailures)
        assertFalse(snapshot.probeInFlight)
    }

    @Test
    fun cancelledHalfOpenProbeReleasesProbeWithoutIncreasingFailureCount() {
        var nowMillis = 0L
        val breaker = FeedCircuitBreaker(
            failureThreshold = 1,
            initialCooldownMillis = 100L,
            maximumCooldownMillis = 100L,
            clockMillis = { nowMillis }
        )
        try {
            breaker.execute("candles:H1") {
                throw IOException("provider unavailable")
            }
        } catch (_: IOException) {
            // The first failed cycle opens the circuit.
        }
        assertEquals(FeedCircuitState.OPEN, breaker.snapshot("candles:H1").state)

        nowMillis = 100L
        try {
            breaker.execute("candles:H1") {
                throw CancellationException("activity stopped during recovery probe")
            }
        } catch (_: CancellationException) {
            // Cancellation releases, rather than fails, the half-open probe.
        }

        val afterCancellation = breaker.snapshot("candles:H1")
        assertEquals(FeedCircuitState.HALF_OPEN, afterCancellation.state)
        assertEquals(1, afterCancellation.consecutiveFailures)
        assertFalse(afterCancellation.probeInFlight)

        assertEquals(42, breaker.execute("candles:H1") { 42 })
        val recovered = breaker.snapshot("candles:H1")
        assertEquals(FeedCircuitState.CLOSED, recovered.state)
        assertEquals(0, recovered.consecutiveFailures)
        assertFalse(recovered.probeInFlight)
    }

    @Test
    fun halfOpenProbeIsVisibleAndOnlyOneProbeIsAdmitted() {
        var nowMillis = 0L
        val breaker = FeedCircuitBreaker(
            failureThreshold = 1,
            initialCooldownMillis = 50L,
            maximumCooldownMillis = 50L,
            clockMillis = { nowMillis }
        )
        try {
            breaker.execute("spot") { throw IOException("offline") }
        } catch (_: IOException) {
            // Expected.
        }
        nowMillis = 50L

        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val probe = executor.submit<Int> {
                breaker.execute("spot") {
                    entered.countDown()
                    check(release.await(2, TimeUnit.SECONDS))
                    7
                }
            }
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            assertTrue(breaker.snapshot("spot").probeInFlight)
            try {
                breaker.execute("spot") { 99 }
                throw AssertionError("A second half-open probe must not be admitted.")
            } catch (error: FeedCircuitOpenException) {
                assertEquals(1_000L, error.retryAfterMillis)
            }
            release.countDown()
            assertEquals(7, probe.get(2, TimeUnit.SECONDS))
            assertEquals(FeedCircuitState.CLOSED, breaker.snapshot("spot").state)
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }


    @Test
    fun interruptedSingleFlightWaiterReceivesCancellationNotProviderFailure() {
        val coordinator = SingleFlightRequestCoordinator<String, Int>()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val firstThread = Thread {
            coordinator.execute("spot") {
                started.countDown()
                check(release.await(3, TimeUnit.SECONDS))
                42
            }
        }
        val waitingThread = Thread {
            try {
                coordinator.execute("spot") { 99 }
                throw AssertionError("The waiting request should have been interrupted.")
            } catch (_: CancellationException) {
                cancelled.countDown()
            }
        }

        try {
            firstThread.start()
            assertTrue(started.await(2, TimeUnit.SECONDS))
            waitingThread.start()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (coordinator.joinedRequestCount() == 0L && System.nanoTime() < deadline) {
                Thread.yield()
            }
            assertEquals(1L, coordinator.joinedRequestCount())
            waitingThread.interrupt()
            assertTrue(cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(waitingThread.isInterrupted)
        } finally {
            release.countDown()
            firstThread.join(2_000L)
            waitingThread.join(2_000L)
        }

        assertFalse(firstThread.isAlive)
        assertFalse(waitingThread.isAlive)
        assertEquals(0, coordinator.inFlightCount())
    }

}
