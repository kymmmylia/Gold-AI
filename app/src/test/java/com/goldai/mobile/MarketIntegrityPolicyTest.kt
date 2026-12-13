package com.goldai.mobile

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketIntegrityPolicyTest {
    private fun candle(
        timestamp: Long,
        open: Double = 2_000.0,
        high: Double = 2_000.15,
        low: Double = 1_999.85,
        close: Double = 2_000.02,
        volume: Double = 10.0
    ) = PriceCandle(timestamp, open, high, low, close, volume)

    private fun freshQuote(now: Long) = SpotQuote(
        priceUsdPerTroyOunce = 2_000.0,
        asOf = Instant.ofEpochSecond(now).toString(),
        ageSeconds = 5L,
        isFresh = true,
        providerStatus = "fresh",
        source = "test",
        fetchedAtEpochSeconds = now
    )

    @Test
    fun saturdayIsReportedAsEstimatedWeekendClosure() {
        val saturday = Instant.parse("2026-12-12T06:00:00Z").epochSecond
        val result = MarketSessionPolicy.assess(saturday)

        assertEquals(MarketSessionState.WEEKEND_CLOSED, result.state)
        assertTrue(result.detail.contains("Approximate"))
    }

    @Test
    fun sundayBeforeAndAfterEstimatedReopenAreDistinguished() {
        val beforeOpen = Instant.parse("2026-12-13T21:59:00Z").epochSecond
        val afterOpen = Instant.parse("2026-12-13T22:01:00Z").epochSecond

        assertEquals(MarketSessionState.WEEKEND_CLOSED, MarketSessionPolicy.assess(beforeOpen).state)
        assertEquals(MarketSessionState.SESSION_POSSIBLY_OPEN, MarketSessionPolicy.assess(afterOpen).state)
    }

    @Test
    fun weekdayRolloverIsMarkedAsPossibleNotConfirmedClosure() {
        val rollover = Instant.parse("2026-12-09T21:30:00Z").epochSecond

        val result = MarketSessionPolicy.assess(rollover)

        assertEquals(MarketSessionState.POSSIBLE_DAILY_MAINTENANCE, result.state)
        assertTrue(result.detail.contains("does not confirm"))
    }

    @Test
    fun normalCandlesDoNotTriggerAnomalyFlags() {
        val now = 1_900_000_000L
        val candles = (0 until 40).map { index ->
            val close = 2_000.0 + index * 0.02
            candle(
                timestamp = now - (40L - index) * MarketTimeframe.M1.intervalSeconds,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }

        val result = QuantDataPipeline.prepare(candles, MarketTimeframe.M1, now)

        assertEquals(0, result.quality.suspectedAnomalyCandles)
        assertTrue(result.quality.anomalies.isEmpty())
        assertEquals(40, result.quality.analysisCandles)
        assertEquals(null, result.quality.latestCandleAnomaly)
    }

    @Test
    fun extremeRangeIsFlaggedWithoutDeletingOriginalCandle() {
        val now = 1_900_000_000L
        val baseline = (0 until 30).map { index ->
            candle(
                timestamp = now - (31L - index) * MarketTimeframe.M1.intervalSeconds
            )
        }
        val spike = candle(
            timestamp = now - MarketTimeframe.M1.intervalSeconds,
            open = 2_000.0,
            high = 2_010.0,
            low = 2_000.0,
            close = 2_009.8
        )

        val result = QuantDataPipeline.prepare(baseline + spike, MarketTimeframe.M1, now)

        assertEquals(1, result.quality.suspectedAnomalyCandles)
        assertEquals(CandleAnomalyType.EXTREME_RANGE, result.quality.latestCandleAnomaly?.type)
        assertEquals(CandleAnomalySeverity.HIGH, result.quality.latestCandleAnomaly?.severity)
        assertEquals(31, result.candles.size)
        assertEquals(1, result.quality.anomalies.size)
        val anomaly = result.quality.anomalies.single()
        assertEquals("M1", anomaly.timeframe)
        assertEquals(spike, anomaly.candle)
        assertEquals(spike.high - spike.low, anomaly.observedValue, 0.000001)
        assertEquals(20, anomaly.baselineSampleCount)
        assertTrue(anomaly.thresholdValue > anomaly.baselineMedian)
        assertTrue(result.quality.warnings.any { it.contains("flagged for review") })
    }

    @Test
    fun closeJumpBaselineIgnoresNonContiguousSessionGaps() {
        val baseline = mutableListOf<PriceCandle>()
        var timestamp = 1_899_000_000L
        var close = 2_000.0

        // Nine small contiguous moves are mixed with ten large session/data gaps.
        repeat(9) {
            baseline += candle(
                timestamp = timestamp,
                open = close,
                high = close + 0.15,
                low = close - 0.15,
                close = close
            )
            timestamp += MarketTimeframe.M1.intervalSeconds
            close += 0.02
            baseline += candle(
                timestamp = timestamp,
                open = close - 0.01,
                high = close + 0.15,
                low = close - 0.15,
                close = close
            )
            timestamp += 10_000L
            close += 10.0
        }
        baseline += candle(timestamp, open = close, high = close + 0.15, low = close - 0.15, close = close)
        timestamp += 10_000L
        close += 10.0
        baseline += candle(timestamp, open = close, high = close + 0.15, low = close - 0.15, close = close)

        val previousClose = baseline.last().close
        val currentOpen = previousClose + 5.0
        val current = candle(
            timestamp = baseline.last().timestampSeconds + MarketTimeframe.M1.intervalSeconds,
            open = currentOpen,
            high = currentOpen + 0.15,
            low = currentOpen - 0.15,
            close = currentOpen + 0.02
        )
        val now = current.timestampSeconds + MarketTimeframe.M1.intervalSeconds

        val result = QuantDataPipeline.prepare(
            baseline + current,
            MarketTimeframe.M1,
            now
        )

        val anomaly = result.quality.anomalies.single()
        assertEquals(CandleAnomalyType.EXTREME_CLOSE_JUMP, anomaly.type)
        assertEquals(9, anomaly.baselineSampleCount)
        assertEquals(previousClose, anomaly.previousClose!!, 0.000001)
        assertEquals(current, anomaly.candle)
        assertTrue(anomaly.observedValue > anomaly.thresholdValue)
    }

    @Test
    fun closeJumpIsNotClassifiedWithoutEnoughContiguousBaselineSamples() {
        val start = 1_899_000_000L
        val baseline = (0 until 20).map { index ->
            val close = 2_000.0 + index * 10.0
            candle(
                timestamp = start + index * 10_000L,
                open = close,
                high = close + 0.15,
                low = close - 0.15,
                close = close
            )
        }
        val previousClose = baseline.last().close
        val currentOpen = previousClose + 5.0
        val current = candle(
            timestamp = baseline.last().timestampSeconds + MarketTimeframe.M1.intervalSeconds,
            open = currentOpen,
            high = currentOpen + 0.15,
            low = currentOpen - 0.15,
            close = currentOpen + 0.02
        )
        val now = current.timestampSeconds + MarketTimeframe.M1.intervalSeconds

        val result = QuantDataPipeline.prepare(
            baseline + current,
            MarketTimeframe.M1,
            now
        )

        assertTrue(result.quality.anomalies.isEmpty())
        assertEquals(0, result.quality.closeJumpBaselineSamples)
        assertTrue(result.quality.warnings.any { it.contains("at least 5 are required") })
    }

    @Test
    fun spotFreshAndWeekendOhlcStaleAreReportedSeparately() {
        val now = Instant.parse("2026-12-12T06:00:00Z").epochSecond
        val quality = QuantDataPipeline.prepare(
            listOf(candle(now - 20_000L)),
            MarketTimeframe.M5,
            now
        ).quality

        val result = MarketFeedHealthMonitor.assess(
            quote = freshQuote(now),
            quality = quality,
            session = MarketSessionPolicy.assess(now),
            nowEpochSeconds = now
        )

        assertEquals(
            MarketFeedHealthStatus.SPOT_FRESH_WEEKEND_OHLC_STALE,
            result.status
        )
        assertTrue(result.spotIsFresh)
        assertEquals(CandleFreshness.STALE, result.ohlcFreshness)
    }

    @Test
    fun staleOhlcDuringPossibleWeekdaySessionIsNotMislabelledAsWeekend() {
        val now = Instant.parse("2026-12-14T12:00:00Z").epochSecond
        val quality = QuantDataPipeline.prepare(
            listOf(candle(now - 20_000L)),
            MarketTimeframe.M5,
            now
        ).quality

        val result = MarketFeedHealthMonitor.assess(
            quote = freshQuote(now),
            quality = quality,
            session = MarketSessionPolicy.assess(now),
            nowEpochSeconds = now
        )

        assertEquals(MarketFeedHealthStatus.SPOT_FRESH_OHLC_STALE, result.status)
    }

    @Test
    fun recentIndependentFeedsAreReportedAsRecent() {
        val now = 1_900_000_000L
        val candles = (0 until 30).map { index ->
            val close = 2_000.0 + index * 0.02
            candle(
                timestamp = now - (30L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }
        val quality = QuantDataPipeline.prepare(candles, MarketTimeframe.M5, now).quality

        val result = MarketFeedHealthMonitor.assess(
            quote = freshQuote(now),
            quality = quality,
            session = MarketSessionPolicy.assess(now),
            nowEpochSeconds = now
        )

        assertEquals(MarketFeedHealthStatus.BOTH_FEEDS_RECENT, result.status)
    }

    @Test
    fun divergentSpotAndOhlcReferencePricesHoldTheLiveSignalAtWait() {
        val start = 1_900_000_000L
        val candles = (0 until 130).map { index ->
            val close = 2_000.0 + index * 0.01
            candle(
                timestamp = start + index * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }
        val now = candles.last().timestampSeconds + MarketTimeframe.M5.intervalSeconds
        val data = mapOf("M5" to candles)
        val confluence = MultiTimeframeConfluenceEngine.analyze(data, now)
        val consistency = SpotOhlcConsistencySnapshot(
            status = SpotOhlcConsistencyStatus.DIVERGENT,
            spotPrice = 2_020.0,
            latestCompletedClose = candles.last().close,
            differenceUsd = 18.7,
            differencePercent = 0.93,
            toleranceUsd = 3.0,
            message = "Spot and OHLC reference prices diverge. Maintain WAIT."
        )

        val signal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = data,
            confluence = confluence,
            nowEpochSeconds = now,
            priceConsistency = consistency
        )

        assertEquals(QualifiedSignalSide.WAIT, signal.side)
        assertTrue(signal.reason.contains("reference prices diverge"))
    }

    @Test
    fun signalQualificationFailsClosedOnLatestCompletedM5Anomaly() {
        val start = 1_900_000_000L
        val candles = (0 until 130).map { index ->
            val close = 2_000.0 + index * 0.01
            candle(
                timestamp = start + index * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }.toMutableList()
        val lastTimestamp = candles.last().timestampSeconds + MarketTimeframe.M5.intervalSeconds
        candles += candle(
            timestamp = lastTimestamp,
            open = 2_001.3,
            high = 2_021.3,
            low = 2_001.3,
            close = 2_021.1
        )
        val now = lastTimestamp + MarketTimeframe.M5.intervalSeconds
        val data = mapOf("M5" to candles)
        val confluence = MultiTimeframeConfluenceEngine.analyze(data, now)

        val signal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = data,
            confluence = confluence,
            nowEpochSeconds = now
        )

        assertEquals(QualifiedSignalSide.WAIT, signal.side)
        assertTrue(signal.reason.contains("suspected extreme OHLC candle"))
    }
}
