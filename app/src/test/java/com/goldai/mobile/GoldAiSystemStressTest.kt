package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldAiSystemStressTest {
    @Test
    fun largeOutOfOrderFeedWithDuplicatesAndFutureBarIsNormalizedSafely() {
        val now = 1_900_000_000L
        val candles = buildList {
            repeat(6_000) { index ->
                val timestamp = now - (6_000L - index) * MarketTimeframe.M5.intervalSeconds
                val close = 2_300.0 + index * 0.002 + ((index % 11) - 5) * 0.01
                add(
                    PriceCandle(
                        timestampSeconds = timestamp,
                        open = close - 0.01,
                        high = close + 0.05,
                        low = close - 0.05,
                        close = close,
                        volume = 1.0
                    )
                )
            }
        }
        val duplicates = candles.take(10).map {
            it.copy(close = it.close + 0.001, high = it.high + 0.001)
        }
        val future = PriceCandle(
            timestampSeconds = now + 121L,
            open = 2_400.0,
            high = 2_401.0,
            low = 2_399.0,
            close = 2_400.5,
            volume = 1.0
        )

        val snapshot = QuantDataPipeline.prepare(
            rawCandles = (candles + duplicates + future).reversed(),
            timeframe = MarketTimeframe.M5,
            nowEpochSeconds = now
        )

        assertEquals(6_011, snapshot.quality.sourceCandlesReceived)
        assertEquals(6_000, snapshot.quality.validSourceCandles)
        assertEquals(10, snapshot.quality.duplicateSourceCandles)
        assertEquals(1, snapshot.quality.rejectedSourceCandles)
        assertEquals(now - 300L, snapshot.candles.last().timestampSeconds)
        assertTrue(snapshot.candles.zipWithNext().all { (a, b) ->
            a.timestampSeconds < b.timestampSeconds
        })

        val regime = MarketRegimeEngine.analyze(snapshot.candles)
        assertNotEquals(MarketRegime.INSUFFICIENT_DATA, regime.regime)
        assertEquals(6_000, regime.sampleSize)
        assertTrue(regime.efficiencyRatio!!.isFinite())
        assertTrue(regime.efficiencyRatio!! in 0.0..1.0)
        assertTrue(regime.volatilityRatio!!.isFinite())
        assertTrue(regime.bodyDominance!!.isFinite())
    }

    @Test
    fun rollingReplayRemainsBoundedAndRegimeCountersReconcileAtScale() {
        val now = 1_700_000_000L
        val m5 = (0 until 420).map { index ->
            val close = 2_300.0 + index * 0.04 + ((index % 7) - 3) * 0.015
            PriceCandle(
                timestampSeconds = now - (420L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close,
                volume = 10.0
            )
        }

        val result = SignalQualificationEngine.replayHistorical(
            candlesByTimeframe = mapOf("M5" to m5),
            nowEpochSeconds = now,
            maxEvaluationPoints = 80
        )

        assertTrue(result.isReady)
        assertTrue(result.evaluationPoints in 1..80)
        assertEquals(result.evaluationPoints, result.regimeStatistics.sumOf { it.evaluations })
        assertTrue(result.regimeStatistics.all { it.qualifiedSignals <= it.evaluations })
        assertEquals(result.wins + result.losses, result.resolvedTrades)
    }

    @Test
    fun allOptionalExecutionFiltersFailClosedWhenTheirRequiredDataIsMissing() {
        val now = 1_700_000_000L
        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = emptyMap(),
            confluence = MultiTimeframeConfluenceEngine.analyze(emptyMap(), now),
            nowEpochSeconds = now,
            executionProfile = ExecutionCostProfile(
                costFilterEnabled = true,
                newsFilterEnabled = true
            ),
            calendarEvents = emptyList(),
            calendarFetchedAtEpochMillis = null
        )

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertEquals(MarketRegime.INSUFFICIENT_DATA, result.guardrails.marketRegime.regime)
        assertEquals(ExecutionCostStatus.UNAVAILABLE, result.guardrails.executionCostStatus)
        assertEquals(NewsRiskStatus.FEED_UNAVAILABLE, result.guardrails.newsRiskStatus)
    }
}
