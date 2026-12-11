package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketStructureEngineTest {
    private fun candle(
        index: Int,
        close: Double,
        high: Double = close + 1.0,
        low: Double = close - 1.0
    ) = PriceCandle(
        timestampSeconds = 600L + index * 300L,
        open = close,
        high = high,
        low = low,
        close = close,
        volume = 10.0
    )

    private fun series(closes: List<Double>) = closes.mapIndexed { index, close ->
        candle(index, close)
    }

    private fun nowFor(candles: List<PriceCandle>) =
        candles.last().timestampSeconds + MarketTimeframe.M5.intervalSeconds

    @Test
    fun detectsOnlyConfirmedSwingHighsAndLows() {
        val candles = series(listOf(100.0, 105.0, 110.0, 104.0, 102.0, 98.0, 95.0, 98.0, 103.0, 115.0, 109.0, 105.0, 100.0, 103.0, 104.0))
        val result = MarketStructureEngine.analyze(candles, "M5", nowFor(candles))

        assertTrue(result.swingHighs.any { it.price == 111.0 })
        assertTrue(result.swingLows.any { it.price == 94.0 })
    }

    @Test
    fun ignoresTheStillFormingLatestCandle() {
        val candles = series(listOf(100.0, 105.0, 110.0, 104.0, 102.0, 98.0, 95.0, 98.0, 103.0, 115.0, 109.0, 105.0))
        val result = MarketStructureEngine.analyze(
            candles,
            "M5",
            nowFor(candles) - 1L
        )

        assertEquals(candles.size - 1, result.confirmedCandleCount)
        assertFalse(result.swingHighs.any { it.index == candles.lastIndex })
    }

    @Test
    fun detectsBullishBosThenBearishChochOnCloseCrosses() {
        val candles = series(
            listOf(
                100.0, 105.0, 110.0, 104.0, 102.0, 98.0, 95.0, 98.0, 103.0,
                115.0, 109.0, 105.0, 100.0, 103.0, 104.0, 116.0, 112.0, 110.0,
                108.0, 111.0, 113.0, 107.0, 105.0, 104.0, 103.0, 102.0, 101.0
            )
        )
        val result = MarketStructureEngine.analyze(candles, "M5", nowFor(candles))

        assertTrue(result.events.any {
            it.type == StructureEventType.BOS && it.direction == StructureDirection.BULLISH
        })
        assertTrue(result.events.any {
            it.type == StructureEventType.CHOCH && it.direction == StructureDirection.BEARISH
        })
        assertEquals(StructureBias.BEARISH, result.bias)
    }

    @Test
    fun identifiesBuySideLiquiditySweepWhenWickBreaksAndCloseReturnsBelow() {
        val candles = series(listOf(100.0, 105.0, 110.0, 104.0, 102.0, 105.0, 108.0, 106.0, 104.0))
            .toMutableList()
        candles[6] = candle(index = 6, close = 108.0, high = 112.0, low = 107.0)
        val result = MarketStructureEngine.analyze(candles, "M5", nowFor(candles))

        assertTrue(result.sweeps.any {
            it.side == LiquiditySide.BUY_SIDE && it.level == 111.0 && it.wickExtreme == 112.0
        })
    }

    @Test
    fun identifiesRepeatedInternalBuySideLiquidityAndExternalHigh() {
        val candles = series(
            listOf(
                100.0, 105.0, 110.0, 104.0, 102.0, 106.0, 109.0, 110.1, 105.0,
                103.0, 107.0, 110.0, 106.0, 104.0, 108.0, 115.0, 110.0, 108.0, 105.0
            )
        )
        val result = MarketStructureEngine.analyze(candles, "M5", nowFor(candles))

        assertTrue(result.liquidityPools.any {
            it.side == LiquiditySide.BUY_SIDE &&
                it.classification == LiquidityClass.INTERNAL &&
                it.touches >= 2
        })
        assertTrue(result.liquidityPools.any {
            it.side == LiquiditySide.BUY_SIDE &&
                it.classification == LiquidityClass.EXTERNAL &&
                it.price > 115.0
        })
    }

    @Test
    fun doesNotClaimReadinessWithInsufficientCompletedHistory() {
        val candles = series(listOf(100.0, 105.0, 110.0, 104.0, 102.0, 98.0, 95.0))
        val result = MarketStructureEngine.analyze(candles, "M5", nowFor(candles))

        assertFalse(result.isReady)
        assertEquals(StructureBias.NEUTRAL, result.bias)
    }

    @Test
    fun rejectsUnsupportedTimeframeWithoutThrowing() {
        val result = MarketStructureEngine.analyze(emptyList(), "M2", 10_000L)

        assertFalse(result.isReady)
        assertTrue(result.message.contains("Unsupported"))
    }
}
