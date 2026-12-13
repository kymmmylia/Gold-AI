package com.goldai.mobile

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCircuitBreakerTest {
    @Test
    fun opensOnlyAfterThreeConsecutiveFailedFetchCycles() {
        var now = 1_000_000L
        val breaker = FeedCircuitBreaker(clockMillis = { now })
        repeat(2) { runCatching { breaker.execute("spot") { throw IOException("offline") } } }
        assertEquals(FeedCircuitState.CLOSED, breaker.snapshot("spot").state)
        assertEquals(2, breaker.snapshot("spot").consecutiveFailures)

        runCatching { breaker.execute("spot") { throw IOException("offline") } }
        val snapshot = breaker.snapshot("spot")
        assertEquals(FeedCircuitState.OPEN, snapshot.state)
        assertEquals(3, snapshot.consecutiveFailures)
        assertEquals(90_000L, snapshot.retryAfterMillis)

        val blocked = runCatching { breaker.execute("spot") { "unexpected" } }.exceptionOrNull()
        assertTrue(blocked is FeedCircuitOpenException)
        assertEquals(90_000L, (blocked as FeedCircuitOpenException).retryAfterMillis)
        assertTrue(blocked.message.orEmpty().contains("Gold spot"))
        assertTrue(blocked.message.orEmpty().contains("90 seconds"))
    }

    @Test
    fun successfulHalfOpenProbeResetsCircuitAndFailureCount() {
        var now = 2_000_000L
        val breaker = FeedCircuitBreaker(clockMillis = { now })
        repeat(3) { runCatching { breaker.execute("candles:M5") { throw IOException("offline") } } }
        now += 90_000L
        assertEquals(FeedCircuitState.HALF_OPEN, breaker.snapshot("candles:M5").state)
        assertEquals("recovered", breaker.execute("candles:M5") { "recovered" })
        val reset = breaker.snapshot("candles:M5")
        assertEquals(FeedCircuitState.CLOSED, reset.state)
        assertEquals(0, reset.consecutiveFailures)
        assertEquals(0L, reset.retryAfterMillis)
    }

    @Test
    fun failedHalfOpenProbeIncreasesCooldownProgressively() {
        var now = 3_000_000L
        val breaker = FeedCircuitBreaker(clockMillis = { now })
        repeat(3) { runCatching { breaker.execute("calendar") { throw IOException("offline") } } }
        now += 90_000L
        runCatching { breaker.execute("calendar") { throw IOException("still offline") } }
        assertEquals(180_000L, breaker.snapshot("calendar").retryAfterMillis)
        now += 180_000L
        runCatching { breaker.execute("calendar") { throw IOException("still offline") } }
        assertEquals(300_000L, breaker.snapshot("calendar").retryAfterMillis)
    }

    @Test
    fun circuitStateIsIsolatedByFeedKey() {
        var now = 4_000_000L
        val breaker = FeedCircuitBreaker(clockMillis = { now })
        repeat(3) { runCatching { breaker.execute("spot") { throw IOException("spot offline") } } }
        assertEquals(FeedCircuitState.OPEN, breaker.snapshot("spot").state)
        assertEquals(FeedCircuitState.CLOSED, breaker.snapshot("candles:M5").state)
        assertEquals("chart ok", breaker.execute("candles:M5") { "chart ok" })
    }

    @Test
    fun permitsOnlyOneConcurrentHalfOpenProbe() {
        var now = 5_000_000L
        val breaker = FeedCircuitBreaker(clockMillis = { now })
        repeat(3) { runCatching { breaker.execute("spot") { throw IOException("offline") } } }
        now += 90_000L
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val first = executor.submit<String> {
                breaker.execute("spot") {
                    started.countDown()
                    check(release.await(3, TimeUnit.SECONDS))
                    "probe success"
                }
            }
            assertTrue(started.await(2, TimeUnit.SECONDS))
            val second = runCatching { breaker.execute("spot") { "second probe" } }.exceptionOrNull()
            assertTrue(second is FeedCircuitOpenException)
            assertEquals(1_000L, (second as FeedCircuitOpenException).retryAfterMillis)
            release.countDown()
            assertEquals("probe success", first.get(3, TimeUnit.SECONDS))
            assertEquals(FeedCircuitState.CLOSED, breaker.snapshot("spot").state)
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun successfulRequestBeforeThresholdResetsConsecutiveFailureCount() {
        var now = 7_000_000L
        val breaker = FeedCircuitBreaker(clockMillis = { now })
        repeat(2) { runCatching { breaker.execute("spot") { throw IOException("temporary failure") } } }
        assertEquals(2, breaker.snapshot("spot").consecutiveFailures)

        assertEquals("ok", breaker.execute("spot") { "ok" })
        assertEquals(FeedCircuitState.CLOSED, breaker.snapshot("spot").state)
        assertEquals(0, breaker.snapshot("spot").consecutiveFailures)
    }

    @Test
    fun injectedSessionAwareCooldownPolicyControlsCircuitPause() {
        var now = 8_000_000L
        val breaker = FeedCircuitBreaker(
            failureThreshold = 1,
            initialCooldownMillis = 1_000L,
            maximumCooldownMillis = 1_000L,
            clockMillis = { now },
            cooldownPolicy = { key, failures ->
                assertEquals("spot", key)
                assertEquals(1, failures)
                900_000L
            }
        )

        runCatching { breaker.execute("spot") { throw IOException("weekend provider unavailable") } }

        assertEquals(FeedCircuitState.OPEN, breaker.snapshot("spot").state)
        assertEquals(900_000L, breaker.snapshot("spot").retryAfterMillis)
    }

    @Test
    fun cooldownCanBeConfiguredAndIsNeverNegative() {
        var now = 6_000_000L
        val breaker = FeedCircuitBreaker(
            failureThreshold = 1,
            initialCooldownMillis = 5_000L,
            maximumCooldownMillis = 5_000L,
            clockMillis = { now }
        )
        runCatching { breaker.execute("spot") { throw IOException("offline") } }
        now += 5_000L
        assertFalse(breaker.snapshot("spot").retryAfterMillis < 0L)
        assertEquals(FeedCircuitState.HALF_OPEN, breaker.snapshot("spot").state)
    }
}
