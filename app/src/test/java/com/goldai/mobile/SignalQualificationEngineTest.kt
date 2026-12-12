package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalQualificationEngineTest {
    private fun candle(
        timestamp: Long = 1_700_000_000L,
        open: Double = 100.0,
        high: Double = 101.0,
        low: Double = 99.0,
        close: Double = 100.5
    ) = PriceCandle(
        timestampSeconds = timestamp,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = 10.0
    )

    @Test
    fun historicalInputsExcludeFormingAndFutureCandlesPerTimeframe() {
        val decisionTime = 10_000L
        val source = mapOf(
            "M5" to listOf(
                candle(timestamp = 9_400L),
                candle(timestamp = 9_700L),
                candle(timestamp = 10_000L)
            ),
            "H1" to listOf(
                candle(timestamp = 6_400L),
                candle(timestamp = 6_401L),
                candle(timestamp = 10_000L)
            )
        )

        val completed = SignalQualificationEngine.completedCandlesAt(source, decisionTime)

        assertEquals(listOf(9_400L, 9_700L), completed.getValue("M5").map { it.timestampSeconds })
        assertEquals(listOf(6_400L), completed.getValue("H1").map { it.timestampSeconds })
    }

    @Test
    fun buyTargetTouchIsWin() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(candle(open = 101.0, high = 111.0, low = 99.0, close = 110.5))
        )

        assertEquals(HistoricalOutcome.WIN, result.outcome)
        assertEquals(1, result.barsHeld)
    }

    @Test
    fun sellStopTouchIsLoss() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.SELL,
            entry = 100.0,
            stopLoss = 110.0,
            takeProfit = 90.0,
            futureCandles = listOf(candle(open = 99.0, high = 111.0, low = 95.0, close = 105.0))
        )

        assertEquals(HistoricalOutcome.LOSS, result.outcome)
    }

    @Test
    fun sameCandleStopAndTargetTouchIsAmbiguous() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(candle(open = 100.0, high = 112.0, low = 88.0, close = 101.0))
        )

        assertEquals(HistoricalOutcome.AMBIGUOUS, result.outcome)
    }

    @Test
    fun gapThroughBuyStopIsLoss() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(candle(open = 88.0, high = 92.0, low = 87.0, close = 90.0))
        )

        assertEquals(HistoricalOutcome.LOSS, result.outcome)
    }

    @Test
    fun noFutureBarsProducesExpiredOutcome() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.SELL,
            entry = 100.0,
            stopLoss = 110.0,
            takeProfit = 90.0,
            futureCandles = emptyList()
        )

        assertEquals(HistoricalOutcome.EXPIRED, result.outcome)
        assertEquals(0, result.barsHeld)
    }

    private fun qualifiedSnapshot(asOfEpochSeconds: Long?) = QualifiedSignalSnapshot(
        side = QualifiedSignalSide.BUY,
        candidateSide = QualifiedSignalSide.BUY,
        scorePercent = 80,
        components = emptyList(),
        entryPrice = 2_350.0,
        stopLoss = 2_345.0,
        takeProfit = 2_359.0,
        riskReward = 1.8,
        targetMethod = "1.8R planning target",
        asOfEpochSeconds = asOfEpochSeconds,
        reason = "Qualified test setup",
        warning = "Paper research only"
    )

    @Test
    fun structuralStopDistanceMustStayWithinRecentRangeEnvelope() {
        assertTrue(SignalQualificationEngine.isAcceptableStopDistance(8.0, 1.0))
        assertFalse(SignalQualificationEngine.isAcceptableStopDistance(8.01, 1.0))
        assertTrue(SignalQualificationEngine.isAcceptableStopDistance(0.50, 0.0))
        assertFalse(SignalQualificationEngine.isAcceptableStopDistance(0.51, 0.0))
    }

    @Test
    fun incompleteMultiTimeframeContextCannotGenerateDirectionalSignal() {
        val now = 1_700_000_000L
        val m5 = (0 until 100).map { index ->
            val close = 2_300.0 + index * 0.10
            candle(
                timestamp = now - (100L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.10,
                low = close - 0.10,
                close = close
            )
        }
        val confluence = MultiTimeframeConfluenceEngine.analyze(emptyMap(), now)

        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = mapOf("M5" to m5),
            confluence = confluence,
            nowEpochSeconds = now
        )

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.entryPrice)
        assertNull(result.stopLoss)
        assertNull(result.takeProfit)
    }

    @Test
    fun qualifiedSignalRemainsValidAtTheFreshnessBoundary() {
        val now = 10_000L
        val maximumAge = MarketTimeframe.M5.recentAfterSeconds - MarketTimeframe.M5.intervalSeconds
        val result = SignalQualificationEngine.expireIfStale(
            qualifiedSnapshot(now - maximumAge),
            now
        )

        assertTrue(result.isQualified)
        assertEquals(2_350.0, result.entryPrice!!, 0.000001)
    }

    @Test
    fun qualifiedSignalExpiresImmediatelyAfterFreshnessBoundary() {
        val now = 10_000L
        val result = SignalQualificationEngine.expireIfStale(
            qualifiedSnapshot(now - (MarketTimeframe.M5.recentAfterSeconds - MarketTimeframe.M5.intervalSeconds) - 1L),
            now
        )

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.entryPrice)
        assertNull(result.stopLoss)
        assertNull(result.takeProfit)
        assertTrue(result.reason.contains("no longer recent"))
    }

    @Test
    fun qualifiedSignalWithMissingTimestampExpires() {
        val result = SignalQualificationEngine.expireIfStale(qualifiedSnapshot(null), 10_000L)

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.entryPrice)
        assertTrue(result.reason.contains("timestamp is unavailable"))
    }

    @Test
    fun qualifiedSignalWithFutureTimestampExpires() {
        val result = SignalQualificationEngine.expireIfStale(qualifiedSnapshot(10_001L), 10_000L)

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.entryPrice)
        assertTrue(result.reason.contains("ahead of the device clock"))
    }

    @Test
    fun staleOrDelayedM5DataSuppressesEveryEvidenceScore() {
        assertEquals(0, SignalQualificationEngine.applyFreshnessGate(5, CandleFreshness.STALE))
        assertEquals(0, SignalQualificationEngine.applyFreshnessGate(30, CandleFreshness.DELAYED))
        assertEquals(0, SignalQualificationEngine.applyFreshnessGate(15, CandleFreshness.NO_DATA))
        assertEquals(15, SignalQualificationEngine.applyFreshnessGate(15, CandleFreshness.RECENT))
    }

    @Test
    fun staleM5CandlesReturnWaitAndSuppressScoreEvidence() {
        val now = 1_700_000_000L + 4L * 60L * 60L
        val m5 = (0 until 100).map { index ->
            val close = 2_300.0 + index * 0.05
            candle(
                timestamp = now - 4L * 60L * 60L - (100L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close
            )
        }
        val confluence = MultiTimeframeConfluenceEngine.analyze(emptyMap(), now)
        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = mapOf("M5" to m5),
            confluence = confluence,
            nowEpochSeconds = now
        )

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertEquals(0, result.scorePercent)
        assertTrue(result.reason.contains("M5 candle data is stale"))
        assertTrue(result.components.all { it.points == 0 })
        assertTrue(result.components.all { it.evidence.contains("Suppressed: M5 candle data is stale") })
        assertNull(result.entryPrice)
        assertNull(result.stopLoss)
        assertNull(result.takeProfit)
    }

    @Test
    fun insufficientHistoryNeverDisplaysAWinRate() {
        val now = 1_700_000_000L
        val m5 = (0 until 119).map { index ->
            val close = 2_300.0 + index * 0.05
            candle(
                timestamp = now - (119L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close
            )
        }

        val result = SignalQualificationEngine.replayHistorical(
            candlesByTimeframe = mapOf("M5" to m5),
            nowEpochSeconds = now
        )

        assertFalse(result.isReady)
        assertNull(result.winRatePercent)
        assertEquals(0, result.resolvedTrades)
        assertTrue(result.message.contains("120"))
    }
}
