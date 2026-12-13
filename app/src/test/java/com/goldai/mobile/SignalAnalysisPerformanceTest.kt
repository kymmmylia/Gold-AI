package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression coverage for the validated-input fast paths introduced in Stage 4.21.
 * These tests compare complete snapshots, not wall-clock timings, so they remain
 * deterministic on CI while proving that the optimized path preserves decisions.
 */
class SignalAnalysisPerformanceTest {
    private fun market(now: Long, count: Int = 80): Map<String, List<PriceCandle>> =
        listOf("H4", "H1", "M30", "M15", "M5", "M1").associateWith { code ->
            val interval = MarketTimeframe.fromCode(code)!!.intervalSeconds
            (0 until count).map { index ->
                val close = 2_300.0 + index * 0.05 + ((index % 5) - 2) * 0.01
                val open = close - 0.02
                PriceCandle(
                    timestampSeconds = now - (count - index) * interval,
                    open = open,
                    high = maxOf(open, close) + 0.08,
                    low = minOf(open, close) - 0.08,
                    close = close,
                    volume = 10.0
                )
            }
        }

    @Test
    fun validatedCompletedFastPathsMatchRawMarketStructureAndZoneSnapshots() {
        val now = 1_900_000_000L
        val raw = market(now).getValue("M5")
        val forming = raw.last().copy(timestampSeconds = now - MarketTimeframe.M5.intervalSeconds / 2L)
        val input = raw + forming
        val prepared = QuantDataPipeline.prepare(input, MarketTimeframe.M5, now)
        val completed = prepared.candles.filter {
            it.timestampSeconds + MarketTimeframe.M5.intervalSeconds <= now
        }

        assertEquals(
            MarketStructureEngine.analyze(input, "M5", now),
            MarketStructureEngine.analyzeValidatedCompleted(completed, "M5")
        )
        assertEquals(
            PriceZoneEngine.analyze(input, "M5", now),
            PriceZoneEngine.analyzeValidatedCompleted(completed, "M5")
        )
        assertEquals(
            MarketRegimeEngine.analyze(completed),
            MarketRegimeEngine.analyzeValidatedCompleted(completed)
        )
    }

    @Test
    fun orderedAnomalyFastPathsMatchPublicSortingWrappers() {
        val now = 1_900_000_000L
        val raw = market(now).getValue("M5").reversed()
        val prepared = QuantDataPipeline.prepare(raw, MarketTimeframe.M5, now)
        val ordered = prepared.candles

        assertEquals(
            CandleAnomalyPolicy.detect(ordered, MarketTimeframe.M5),
            CandleAnomalyPolicy.detectOrdered(ordered, MarketTimeframe.M5)
        )
        assertEquals(
            CandleAnomalyPolicy.latestCloseMoveBaselineSampleCount(ordered, MarketTimeframe.M5),
            CandleAnomalyPolicy.latestCloseMoveBaselineSampleCountOrdered(ordered, MarketTimeframe.M5)
        )
    }

    @Test
    fun timeframeConfluenceCarriesLatestCompletedAnomalyEvenWhenAFormingBarFollows() {
        val now = 1_900_000_000L
        val source = market(now)
        val h1 = source.getValue("H1")
        val latestCompleted = h1.last()
        val anomalousCompleted = latestCompleted.copy(high = latestCompleted.high + 40.0)
        val forming = latestCompleted.copy(
            timestampSeconds = now - MarketTimeframe.H1.intervalSeconds / 2L
        )
        val input = source + ("H1" to (h1.dropLast(1) + anomalousCompleted + forming))

        val result = MultiTimeframeConfluenceEngine.analyze(input, now)
        val h1Row = result.rows.single { it.timeframe == "H1" }

        assertTrue(result.rows.all { it.anomalyReviewAvailable })
        assertNotNull(h1Row.latestCompletedAnomaly)
        assertEquals(
            anomalousCompleted.timestampSeconds,
            h1Row.latestCompletedAnomaly?.timestampSeconds
        )
    }

    @Test
    fun optimizedAnomalyReuseMatchesSafeLegacyFallbackAndStillBlocksDirectionalSignals() {
        val now = 1_900_000_000L
        val source = market(now).toMutableMap()
        val m5 = source.getValue("M5")
        val latestCompleted = m5.last()
        val anomalousCompleted = latestCompleted.copy(high = latestCompleted.high + 30.0)
        val forming = latestCompleted.copy(
            timestampSeconds = now - MarketTimeframe.M5.intervalSeconds / 2L
        )
        source["M5"] = m5.dropLast(1) + anomalousCompleted + forming

        val optimized = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = source,
            nowEpochSeconds = now
        )
        assertEquals(QualifiedSignalSide.WAIT, optimized.signal.side)
        assertTrue(optimized.signal.reason.contains("M5"))
        assertTrue(optimized.confluence.rows.single { it.timeframe == "M5" }.latestCompletedAnomaly != null)

        val legacyRows = optimized.confluence.rows.map {
            it.copy(anomalyReviewAvailable = false, latestCompletedAnomaly = null)
        }
        val legacyFallback = SignalQualificationEngine.evaluate(
            candlesByTimeframe = source,
            confluence = optimized.confluence.copy(rows = legacyRows),
            nowEpochSeconds = now
        )

        assertEquals(optimized.signal, legacyFallback)
    }
}
