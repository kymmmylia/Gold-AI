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
