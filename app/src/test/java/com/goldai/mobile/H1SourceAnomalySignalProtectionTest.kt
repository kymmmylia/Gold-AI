package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class H1SourceAnomalySignalProtectionTest {
    private data class TestMarketData(
        val nowEpochSeconds: Long,
        val latestH4Start: Long,
        val candlesByTimeframe: Map<String, List<PriceCandle>>,
        val h1Quality: CandleDataQuality,
        val h4Quality: CandleDataQuality
    )

    private fun buildMarketData(anomalyIndex: Int): TestMarketData {
        val currentH4BucketStart = (1_900_000_000L / MarketTimeframe.H4.intervalSeconds) *
            MarketTimeframe.H4.intervalSeconds
        val latestH4Start = currentH4BucketStart - MarketTimeframe.H4.intervalSeconds
        val now = currentH4BucketStart + MarketTimeframe.M5.intervalSeconds
        val h1Start = latestH4Start - 19L * MarketTimeframe.H4.intervalSeconds

        val h1 = (0 until 80).map { index ->
            val close = 2_000.0 + index * 0.02
            val timestamp = h1Start + index * MarketTimeframe.H1.intervalSeconds
            if (index == anomalyIndex) {
                candle(
                    timestamp = timestamp,
                    open = close,
                    high = close + 30.0,
                    low = close - 0.15,
                    close = close + 0.01
                )
            } else {
                candle(
                    timestamp = timestamp,
                    open = close,
                    high = close + 0.15,
                    low = close - 0.15,
                    close = close + 0.01
                )
            }
        }

        val m5 = (0 until 130).map { index ->
            val close = 2_300.0 + index * 0.05
            candle(
                timestamp = now - (130L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close
            )
        }

        val h1Snapshot = MarketDataRepository.prepareProviderSnapshot(h1, MarketTimeframe.H1, now)
        val h4Snapshot = MarketDataRepository.prepareProviderSnapshot(h1, MarketTimeframe.H4, now)
        val data = mapOf(
            "H4" to h4Snapshot.candles,
            "H1" to h1Snapshot.candles,
            "M5" to m5
        )

        return TestMarketData(
            nowEpochSeconds = now,
            latestH4Start = latestH4Start,
            candlesByTimeframe = data,
            h1Quality = h1Snapshot.quality,
            h4Quality = h4Snapshot.quality
        )
    }

    private fun candle(
        timestamp: Long,
        open: Double,
        high: Double,
        low: Double,
        close: Double
    ) = PriceCandle(
        timestampSeconds = timestamp,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = 10.0
    )

    @Test
    fun h1SourceAnomalyInsideLatestH4BucketBlocksSignalEvenWhenLaterH1BarsAreClean() {
        // The latest H4 bucket is H1 indexes 76–79. Index 77 is anomalous,
        // while indexes 78 and 79 are clean, so the latest H1 bar is not flagged.
        val market = buildMarketData(anomalyIndex = 77)
        val sourceAnomaly = market.h4Quality.sourceAnomalies.single()

        assertEquals("H1", sourceAnomaly.timeframe)
        assertTrue(sourceAnomaly.timestampSeconds >= market.latestH4Start)
        assertTrue(sourceAnomaly.timestampSeconds < market.latestH4Start + MarketTimeframe.H4.intervalSeconds)
        assertNull(market.h1Quality.latestCandleAnomaly)
        assertNull(market.h4Quality.latestCandleAnomaly)

        val signal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = market.candlesByTimeframe,
            confluence = MultiTimeframeConfluenceEngine.analyze(
                market.candlesByTimeframe,
                market.nowEpochSeconds
            ),
            nowEpochSeconds = market.nowEpochSeconds,
            dataQualityByTimeframe = mapOf(
                "H1" to market.h1Quality,
                "H4" to market.h4Quality
            )
        )

        assertEquals(QualifiedSignalSide.WAIT, signal.side)
        assertEquals(SourceAnomalyGuardStatus.BLOCKED, signal.sourceAnomalyGuard.status)
        assertEquals(sourceAnomaly, signal.sourceAnomalyGuard.anomaly)
        assertTrue(signal.reason.contains("H1 source-candle anomaly"))
        assertNull(signal.entryPrice)
        assertNull(signal.stopLoss)
        assertNull(signal.takeProfit)
    }

    @Test
    fun historicalEvaluationRebuildsH1SourceAnomaliesWhenRepositoryQualityIsNotProvided() {
        val market = buildMarketData(anomalyIndex = 77)

        val signal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = market.candlesByTimeframe,
            confluence = MultiTimeframeConfluenceEngine.analyze(
                market.candlesByTimeframe,
                market.nowEpochSeconds
            ),
            nowEpochSeconds = market.nowEpochSeconds
        )

        assertEquals(QualifiedSignalSide.WAIT, signal.side)
        assertEquals(SourceAnomalyGuardStatus.BLOCKED, signal.sourceAnomalyGuard.status)
        assertTrue(signal.sourceAnomalyGuard.detail.contains("inside the latest completed H4 candle"))
    }

    @Test
    fun sourceAnomalyFromAnOlderH4BucketDoesNotBlockTheLatestCleanH4Bucket() {
        // Index 73 belongs to the preceding H4 bucket; the latest bucket is 76–79.
        val market = buildMarketData(anomalyIndex = 73)
        assertTrue(market.h4Quality.sourceAnomalies.isNotEmpty())
        assertFalse(
            market.h4Quality.sourceAnomalies.any {
                it.timestampSeconds >= market.latestH4Start &&
                    it.timestampSeconds < market.latestH4Start + MarketTimeframe.H4.intervalSeconds
            }
        )

        val signal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = market.candlesByTimeframe,
            confluence = MultiTimeframeConfluenceEngine.analyze(
                market.candlesByTimeframe,
                market.nowEpochSeconds
            ),
            nowEpochSeconds = market.nowEpochSeconds,
            dataQualityByTimeframe = mapOf("H4" to market.h4Quality)
        )

        assertEquals(SourceAnomalyGuardStatus.CLEAR, signal.sourceAnomalyGuard.status)
        assertFalse(signal.reason.contains("H1 source-candle anomaly"))
    }
    @Test
    fun limitedH1CloseJumpBaselineIsReportedAsReviewInsteadOfClear() {
        val market = buildMarketData(anomalyIndex = -1)
        val h4QualityWithLimitedBaseline = market.h4Quality.copy(
            sourceCloseJumpBaselineSamples = 2
        )

        val candlesWithoutH1 = market.candlesByTimeframe - "H1"
        val signal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = candlesWithoutH1,
            confluence = MultiTimeframeConfluenceEngine.analyze(
                candlesWithoutH1,
                market.nowEpochSeconds
            ),
            nowEpochSeconds = market.nowEpochSeconds,
            dataQualityByTimeframe = mapOf("H4" to h4QualityWithLimitedBaseline)
        )

        assertEquals(SourceAnomalyGuardStatus.REVIEW, signal.sourceAnomalyGuard.status)
        assertTrue(signal.sourceAnomalyGuard.detail.contains("H1 source close-jump review has only 2"))
    }

    @Test
    fun mismatchedH4QualitySnapshotIsNotTrustedAndH1EvidenceIsRebuilt() {
        val market = buildMarketData(anomalyIndex = 77)
        val mismatchedQuality = market.h4Quality.copy(
            lastCandleTimestampSeconds = market.latestH4Start - MarketTimeframe.H4.intervalSeconds
        )

        val signal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = market.candlesByTimeframe,
            confluence = MultiTimeframeConfluenceEngine.analyze(
                market.candlesByTimeframe,
                market.nowEpochSeconds
            ),
            nowEpochSeconds = market.nowEpochSeconds,
            dataQualityByTimeframe = mapOf("H4" to mismatchedQuality)
        )

        assertEquals(QualifiedSignalSide.WAIT, signal.side)
        assertEquals(SourceAnomalyGuardStatus.BLOCKED, signal.sourceAnomalyGuard.status)
    }

    @Test
    fun incompleteH1SourceAnomalyIsExcludedFromLiveSignalLikeHistoricalReplay() {
        val market = buildMarketData(anomalyIndex = -1)
        val latestH4End = market.latestH4Start + MarketTimeframe.H4.intervalSeconds
        val formingH1Timestamp = latestH4End - MarketTimeframe.H1.intervalSeconds / 2L
        val lastCompleteH1Close = market.candlesByTimeframe.getValue("H1").last().close
        val formingAnomaly = candle(
            timestamp = formingH1Timestamp,
            open = lastCompleteH1Close,
            high = lastCompleteH1Close + 30.0,
            low = lastCompleteH1Close - 0.15,
            close = lastCompleteH1Close + 0.01
        )
        val h1WithFormingAnomaly = market.candlesByTimeframe.getValue("H1") + formingAnomaly
        val formingSourceAnomaly = QuantDataPipeline.prepare(
            h1WithFormingAnomaly,
            MarketTimeframe.H1,
            market.nowEpochSeconds
        ).quality.anomalies.single()
        assertEquals(formingH1Timestamp, formingSourceAnomaly.timestampSeconds)
        assertTrue(formingH1Timestamp + MarketTimeframe.H1.intervalSeconds > latestH4End)

        val live = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = market.candlesByTimeframe + ("H1" to h1WithFormingAnomaly),
            nowEpochSeconds = market.nowEpochSeconds,
            dataQualityByTimeframe = mapOf(
                "H4" to market.h4Quality.copy(
                    sourceAnomalies = listOf(formingSourceAnomaly)
                )
            )
        )

        val historicalCandles = SignalQualificationEngine.completedCandlesAt(
            market.candlesByTimeframe + ("H1" to h1WithFormingAnomaly),
            market.nowEpochSeconds
        )
        val historical = SignalQualificationEngine.evaluateHistoricalDecision(
            candlesByTimeframe = historicalCandles,
            decisionTimeEpochSeconds = market.nowEpochSeconds
        )

        assertEquals(SourceAnomalyGuardStatus.CLEAR, live.signal.sourceAnomalyGuard.status)
        assertEquals(historical.signal.sourceAnomalyGuard, live.signal.sourceAnomalyGuard)
    }


    @Test fun emptyAggregateEvidenceCannotEraseObservedHourlyAnomaly() {
        val market = buildMarketData(anomalyIndex = 77)
        val stripped = market.h4Quality.copy(sourceAnomalies = emptyList())
        val result = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = market.candlesByTimeframe, nowEpochSeconds = market.nowEpochSeconds,
            dataQualityByTimeframe = mapOf("H4" to stripped))
        assertEquals(SourceAnomalyGuardStatus.BLOCKED, result.signal.sourceAnomalyGuard.status)
        assertEquals(QualifiedSignalSide.WAIT, result.signal.side)
        assertEquals(CandleFreshness.NO_DATA, SignalEvidencePolicy.zoneFreshness(market.h4Quality, "H4", market.nowEpochSeconds))
    }
}
