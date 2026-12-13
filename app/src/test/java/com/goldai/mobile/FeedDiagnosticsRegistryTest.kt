package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FeedDiagnosticsRegistryTest {
    @Before
    fun resetRegistry() {
        FeedDiagnosticsRegistry.clearForTests()
    }

    @Test
    fun successfulRefreshOutcomeUsesAccurateSuccessLabel() {
        assertEquals("SUCCESS", FeedDiagnosticOutcome.SUCCESS.label)
    }

    @Test
    fun successUpdatesCountersAndLastSuccessWithoutRetainingAnActiveRequest() {
        FeedDiagnosticsRegistry.recordAttempt("candles:H1", 1_000L)
        FeedDiagnosticsRegistry.recordSuccess("candles:H1", "Validated H1 candles received.", 1_250L)

        val snapshot = FeedDiagnosticsRegistry.snapshot("candles:H1")
        assertEquals(1L, snapshot.attemptCount)
        assertEquals(1L, snapshot.successCount)
        assertEquals(0L, snapshot.providerFailureCount)
        assertEquals(0, snapshot.inFlightCount)
        assertEquals(1_000L, snapshot.lastAttemptAtEpochMillis)
        assertEquals(1_250L, snapshot.lastSuccessAtEpochMillis)
        assertNull(snapshot.lastFailureAtEpochMillis)
        assertEquals(FeedDiagnosticOutcome.SUCCESS, FeedDiagnosticsRegistry.recentEvents().first().outcome)
    }

    @Test
    fun providerFailureIsRecordedAndLaterRecoveryKeepsFailureHistoryVisible() {
        FeedDiagnosticsRegistry.recordAttempt("candles:M5", 2_000L)
        FeedDiagnosticsRegistry.recordFailure("candles:M5", "HTTP 503 provider unavailable", 2_100L)
        FeedDiagnosticsRegistry.recordAttempt("candles:M5", 3_000L)
        FeedDiagnosticsRegistry.recordSuccess("candles:M5", "Provider refresh recovered.", 3_200L)

        val snapshot = FeedDiagnosticsRegistry.snapshot("candles:M5")
        assertEquals(2L, snapshot.attemptCount)
        assertEquals(1L, snapshot.successCount)
        assertEquals(1L, snapshot.providerFailureCount)
        assertEquals(0, snapshot.inFlightCount)
        assertEquals(2_100L, snapshot.lastFailureAtEpochMillis)
        assertEquals(3_200L, snapshot.lastSuccessAtEpochMillis)
        assertEquals("HTTP 503 provider unavailable", snapshot.lastFailureMessage)

        val events = FeedDiagnosticsRegistry.recentEvents(2)
        assertEquals(FeedDiagnosticOutcome.SUCCESS, events[0].outcome)
        assertEquals(FeedDiagnosticOutcome.PROVIDER_FAILURE, events[1].outcome)
    }

    @Test
    fun circuitOpenRejectionIsNotCountedAsProviderFailure() {
        FeedDiagnosticsRegistry.recordAttempt("spot", 4_000L)
        FeedDiagnosticsRegistry.recordCircuitOpen("spot", "Circuit open; retry in 90 seconds.", 4_100L)

        val snapshot = FeedDiagnosticsRegistry.snapshot("spot")
        assertEquals(1L, snapshot.attemptCount)
        assertEquals(0L, snapshot.providerFailureCount)
        assertEquals(1L, snapshot.circuitBlockCount)
        assertEquals(0, snapshot.inFlightCount)
        assertEquals(FeedDiagnosticOutcome.CIRCUIT_OPEN, FeedDiagnosticsRegistry.recentEvents().first().outcome)
    }

    @Test
    fun lifecycleCancellationIsTrackedSeparatelyFromProviderFailure() {
        FeedDiagnosticsRegistry.recordAttempt("candles:M1", 5_000L)
        FeedDiagnosticsRegistry.recordCancelled("candles:M1", "Activity stopped.", 5_050L)

        val snapshot = FeedDiagnosticsRegistry.snapshot("candles:M1")
        assertEquals(1L, snapshot.attemptCount)
        assertEquals(0L, snapshot.providerFailureCount)
        assertEquals(1L, snapshot.cancellationCount)
        assertEquals(0, snapshot.inFlightCount)
        assertEquals(FeedDiagnosticOutcome.CANCELLED, FeedDiagnosticsRegistry.recentEvents().first().outcome)
    }

    @Test
    fun historyIsNewestFirstAndRemainsBounded() {
        repeat(FeedDiagnosticsRegistry.MAX_HISTORY_EVENTS + 5) { index ->
            val at = index.toLong() * 1_000L
            FeedDiagnosticsRegistry.recordAttempt("spot", at)
            FeedDiagnosticsRegistry.recordSuccess("spot", "Refresh $index", at + 1L)
        }

        val events = FeedDiagnosticsRegistry.recentEvents(FeedDiagnosticsRegistry.MAX_HISTORY_EVENTS + 10)
        assertEquals(FeedDiagnosticsRegistry.MAX_HISTORY_EVENTS, events.size)
        assertTrue(events.first().occurredAtEpochMillis > events.last().occurredAtEpochMillis)
        assertEquals("Refresh ${FeedDiagnosticsRegistry.MAX_HISTORY_EVENTS + 4}", events.first().message)
        assertFalse(events.any { it.message == "Refresh 0" })
    }

    @Test
    fun independentFeedsKeepSeparateCounters() {
        FeedDiagnosticsRegistry.recordAttempt("spot", 6_000L)
        FeedDiagnosticsRegistry.recordSuccess("spot", atEpochMillis = 6_010L)
        FeedDiagnosticsRegistry.recordAttempt("candles:H4", 7_000L)
        FeedDiagnosticsRegistry.recordFailure("candles:H4", "timeout", 7_100L)

        assertEquals(1L, FeedDiagnosticsRegistry.snapshot("spot").successCount)
        assertEquals(0L, FeedDiagnosticsRegistry.snapshot("spot").providerFailureCount)
        assertEquals(0L, FeedDiagnosticsRegistry.snapshot("candles:H4").successCount)
        assertEquals(1L, FeedDiagnosticsRegistry.snapshot("candles:H4").providerFailureCount)
    }
}
