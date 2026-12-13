package com.goldai.mobile

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketFeedHealthMonitorTest {
    private fun session(isoUtc: String): MarketSessionSnapshot {
        val epoch = Instant.parse(isoUtc).epochSecond
        return MarketSessionPolicy.assess(epoch)
    }

    private fun staleQuality(nowEpochSeconds: Long) = CandleDataQuality(
        timeframe = "M5",
        sourceCandlesReceived = 30,
        validSourceCandles = 30,
        rejectedSourceCandles = 0,
        duplicateSourceCandles = 0,
        analysisCandles = 30,
        potentialMissingCandles = 0,
        lastCandleAgeSeconds = 3_600L,
        freshness = CandleFreshness.STALE,
        hasMinimumHistory = true,
        warnings = emptyList(),
        measuredAtEpochSeconds = nowEpochSeconds,
        lastCandleTimestampSeconds = nowEpochSeconds - 3_600L
    )

    private fun freshQuote(nowEpochSeconds: Long) = SpotQuote(
        priceUsdPerTroyOunce = 2_000.0,
        asOf = Instant.ofEpochSecond(nowEpochSeconds).toString(),
        ageSeconds = 5L,
        isFresh = true,
        providerStatus = "fresh",
        source = "test",
        fetchedAtEpochSeconds = nowEpochSeconds
    )

    @Test
    fun freshSpotAndStaleCandlesDuringDailyBreakAreNotLabelledAsProviderOutage() {
        val now = Instant.parse("2026-12-09T21:30:00Z").epochSecond
        val result = MarketFeedHealthMonitor.assess(
            quote = freshQuote(now),
            quality = staleQuality(now),
            session = session("2026-12-09T21:30:00Z"),
            nowEpochSeconds = now
        )

        assertEquals(MarketFeedHealthStatus.SPOT_FRESH_DAILY_BREAK_OHLC_STALE, result.status)
        assertEquals(false, result.message.contains("Check the candle provider"))
        assertEquals(true, result.message.contains("daily maintenance"))
    }

    @Test
    fun missingSpotAndStaleCandlesDuringWeekendAreClassifiedAsExpectedSessionDelay() {
        val now = Instant.parse("2026-12-12T06:00:00Z").epochSecond
        val result = MarketFeedHealthMonitor.assess(
            quote = null,
            quality = staleQuality(now),
            session = session("2026-12-12T06:00:00Z"),
            nowEpochSeconds = now
        )

        assertEquals(MarketFeedHealthStatus.EXPECTED_SESSION_DATA_DELAY, result.status)
        assertEquals(true, result.message.contains("estimated weekend closure"))
        assertEquals(true, result.message.contains("not confirmed"))
    }

    @Test
    fun staleCandlesDuringAnEstimatedOpenSessionStillPromptProviderCheck() {
        val now = Instant.parse("2026-12-09T12:00:00Z").epochSecond
        val result = MarketFeedHealthMonitor.assess(
            quote = freshQuote(now),
            quality = staleQuality(now),
            session = session("2026-12-09T12:00:00Z"),
            nowEpochSeconds = now
        )

        assertEquals(MarketFeedHealthStatus.SPOT_FRESH_OHLC_STALE, result.status)
        assertEquals(true, result.message.contains("Check the candle provider"))
    }

    @Test
    fun recentCandleGapIsReportedEvenWhenSpotAndOhlcAreFresh() {
        val now = Instant.parse("2026-12-14T12:00:00Z").epochSecond
        val clean = QuantDataPipeline.prepare(
            (0 until 30).map { index ->
                val close = 2_000.0 + index * 0.02
                PriceCandle(
                    timestampSeconds = now - (30L - index) * MarketTimeframe.M5.intervalSeconds,
                    open = close - 0.01,
                    high = close + 0.14,
                    low = close - 0.14,
                    close = close,
                    volume = 10.0
                )
            },
            MarketTimeframe.M5,
            now
        ).quality
        val quality = clean.copy(
            potentialMissingCandles = 1,
            recentMissingCandles = 1
        )

        val result = MarketFeedHealthMonitor.assess(
            quote = freshQuote(now),
            quality = quality,
            session = session("2026-12-14T12:00:00Z"),
            nowEpochSeconds = now
        )

        assertEquals(MarketFeedHealthStatus.RECENT_CANDLE_GAP, result.status)
        assertTrue(result.message.contains("1 missing candle interval"))
        assertTrue(result.message.contains("WAIT"))
    }

    @Test
    fun conflictingDuplicateOhlcIsReportedSeparatelyFromPriceAnomaly() {
        val now = Instant.parse("2026-12-14T12:00:00Z").epochSecond
        val clean = QuantDataPipeline.prepare(
            (0 until 30).map { index ->
                val close = 2_000.0 + index * 0.02
                PriceCandle(
                    timestampSeconds = now - (30L - index) * MarketTimeframe.M5.intervalSeconds,
                    open = close - 0.01,
                    high = close + 0.14,
                    low = close - 0.14,
                    close = close,
                    volume = 10.0
                )
            },
            MarketTimeframe.M5,
            now
        ).quality
        val quality = clean.copy(
            conflictingDuplicateCandles = 1,
            recentConflictingDuplicateCandles = 1
        )

        val result = MarketFeedHealthMonitor.assess(
            quote = freshQuote(now),
            quality = quality,
            session = session("2026-12-14T12:00:00Z"),
            nowEpochSeconds = now
        )

        assertEquals(MarketFeedHealthStatus.CONFLICTING_DUPLICATE_OHLC, result.status)
        assertTrue(result.message.contains("conflicting duplicate"))
    }

}
