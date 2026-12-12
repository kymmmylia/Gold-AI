package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceZoneEngineTest {
    private val startTimestamp = 1_700_000_000L

    private fun candle(
        index: Int,
        open: Double = 100.0,
        high: Double = 101.0,
        low: Double = 99.0,
        close: Double = 100.0
    ) = PriceCandle(
        timestampSeconds = startTimestamp + index * MarketTimeframe.M5.intervalSeconds,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = 10.0
    )

    private fun bullishSetup(): List<PriceCandle> {
        val candles = MutableList(13) { index -> candle(index) }.toMutableList()
        candles.add(candle(13, open = 101.0, high = 101.2, low = 99.8, close = 100.0))
        candles.add(candle(14, open = 100.0, high = 105.0, low = 99.5, close = 104.5))
        candles.add(candle(15, open = 104.0, high = 105.5, low = 103.5, close = 105.0))
        return candles
    }

    private fun bearishSetup(): List<PriceCandle> {
        val candles = MutableList(13) { index -> candle(index) }.toMutableList()
        candles.add(candle(13, open = 99.0, high = 100.2, low = 98.8, close = 100.0))
        candles.add(candle(14, open = 100.0, high = 100.5, low = 95.0, close = 95.5))
        candles.add(candle(15, open = 98.0, high = 98.5, low = 96.5, close = 97.0))
        return candles
    }

    private fun nowFor(candles: List<PriceCandle>) =
        candles.last().timestampSeconds + MarketTimeframe.M5.intervalSeconds

    @Test
    fun detectsBullishFvgOnlyAfterBullishDisplacement() {
        val candles = bullishSetup()
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))
        val zone = result.fairValueGaps.single()

        assertEquals(ZoneDirection.BULLISH, zone.direction)
        assertEquals(101.2, zone.lowerPrice, 0.000001)
        assertEquals(103.5, zone.upperPrice, 0.000001)
        assertEquals(PriceZoneStatus.FRESH, zone.status)
        assertTrue(result.displacements.any { it.direction == ZoneDirection.BULLISH })
    }

    @Test
    fun detectsBearishFvgOnlyAfterBearishDisplacement() {
        val candles = bearishSetup()
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))
        val zone = result.fairValueGaps.single()

        assertEquals(ZoneDirection.BEARISH, zone.direction)
        assertEquals(98.5, zone.lowerPrice, 0.000001)
        assertEquals(98.8, zone.upperPrice, 0.000001)
        assertEquals(PriceZoneStatus.FRESH, zone.status)
        assertTrue(result.displacements.any { it.direction == ZoneDirection.BEARISH })
    }

    @Test
    fun doesNotCreateGapFromSmallNonDisplacementCandle() {
        val candles = MutableList(13) { index -> candle(index) }.toMutableList()
        candles.add(candle(13))
        candles.add(candle(14, open = 100.0, high = 101.5, low = 99.8, close = 101.4))
        candles.add(candle(15, open = 103.0, high = 104.0, low = 102.0, close = 103.5))
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertTrue(result.fairValueGaps.isEmpty())
        assertTrue(result.orderBlocks.isEmpty())
    }

    @Test
    fun doesNotConfirmGapUntilThirdCandleHasClosed() {
        val candles = bullishSetup()
        val result = PriceZoneEngine.analyze(
            candles,
            "M5",
            nowFor(candles) - 1L
        )

        assertTrue(result.fairValueGaps.isEmpty())
        assertEquals(candles.size - 1, result.confirmedCandleCount)
    }

    @Test
    fun marksBullishGapMitigatedWhenPriceEntersButDoesNotFillIt() {
        val candles = bullishSetup().toMutableList()
        candles.add(candle(16, open = 104.0, high = 104.5, low = 102.5, close = 104.0))
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(PriceZoneStatus.MITIGATED, result.fairValueGaps.single().status)
    }

    @Test
    fun marksBullishGapFilledWhenWickTraversesTheFullGap() {
        val candles = bullishSetup().toMutableList()
        candles.add(candle(16, open = 104.0, high = 104.5, low = 100.8, close = 101.5))
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(PriceZoneStatus.FILLED, result.fairValueGaps.single().status)
    }

    @Test
    fun invalidatesBullishGapWhenCompletedCandleClosesBeyondItsDistalEdge() {
        val candles = bullishSetup().toMutableList()
        candles.add(candle(16, open = 101.0, high = 101.5, low = 100.0, close = 100.5))
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(PriceZoneStatus.INVALIDATED, result.fairValueGaps.single().status)
    }

    @Test
    fun identifiesBodyBasedBullishOrderBlockBeforeDisplacement() {
        val candles = bullishSetup()
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))
        val zone = result.orderBlocks.single()

        assertEquals(ZoneDirection.BULLISH, zone.direction)
        assertEquals(100.0, zone.lowerPrice, 0.000001)
        assertEquals(101.0, zone.upperPrice, 0.000001)
        assertEquals(candles[13].timestampSeconds, zone.originTimestampSeconds)
    }

    @Test
    fun identifiesBodyBasedBearishOrderBlockBeforeDisplacement() {
        val candles = bearishSetup()
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))
        val zone = result.orderBlocks.single()

        assertEquals(ZoneDirection.BEARISH, zone.direction)
        assertEquals(99.0, zone.lowerPrice, 0.000001)
        assertEquals(100.0, zone.upperPrice, 0.000001)
        assertEquals(candles[13].timestampSeconds, zone.originTimestampSeconds)
    }

    @Test
    fun marksBearishGapFilledWhenWickTraversesTheFullGap() {
        val candles = bearishSetup().toMutableList()
        candles.add(candle(16, open = 98.8, high = 99.0, low = 98.0, close = 98.7))
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(PriceZoneStatus.FILLED, result.fairValueGaps.single().status)
    }

    @Test
    fun invalidatesBearishGapWhenCompletedCandleClosesBeyondItsDistalEdge() {
        val candles = bearishSetup().toMutableList()
        candles.add(candle(16, open = 98.8, high = 99.5, low = 98.6, close = 99.2))
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(PriceZoneStatus.INVALIDATED, result.fairValueGaps.single().status)
    }

    @Test
    fun doesNotInventAnOrderBlockWithoutAnOpposingOriginCandle() {
        val candles = bullishSetup().toMutableList()
        candles[13] = candle(13, open = 100.0, high = 101.2, low = 99.0, close = 100.0)
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(1, result.fairValueGaps.size)
        assertTrue(result.orderBlocks.isEmpty())
    }

    @Test
    fun invalidatesBullishOrderBlockWhenPriceClosesBeyondOriginWick() {
        val candles = bullishSetup().toMutableList()
        candles.add(candle(16, open = 100.0, high = 100.5, low = 99.0, close = 99.5))
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(PriceZoneStatus.INVALIDATED, result.orderBlocks.single().status)
    }

    @Test
    fun usesOnlyCompletedCandlesToUpdateZoneLifecycle() {
        val candles = bullishSetup().toMutableList()
        candles.add(candle(16, open = 104.0, high = 104.5, low = 100.8, close = 101.5))
        val result = PriceZoneEngine.analyze(
            candles,
            "M5",
            nowFor(candles) - 1L
        )

        assertEquals(PriceZoneStatus.FRESH, result.fairValueGaps.single().status)
        assertEquals(candles.size - 1, result.confirmedCandleCount)
    }

    @Test
    fun zoneIdentifiersAreDeterministicAcrossRepeatedAnalysis() {
        val candles = bullishSetup()
        val first = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))
        val second = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertEquals(first.fairValueGaps.map { it.id }, second.fairValueGaps.map { it.id })
        assertEquals(first.orderBlocks.map { it.id }, second.orderBlocks.map { it.id })
    }

    @Test
    fun staleCandleSnapshotNeverLabelsHistoricalZoneAsFresh() {
        val candles = bullishSetup()
        val staleNow = nowFor(candles) + MarketTimeframe.M5.recentAfterSeconds * 4L
        val zone = PriceZoneEngine.analyze(candles, "M5", staleNow).fairValueGaps.single()

        assertEquals(PriceZoneStatus.FRESH, zone.status)
        assertEquals("STALE DATA", zone.displayStatus(CandleFreshness.STALE))
        assertEquals("DELAYED DATA", zone.displayStatus(CandleFreshness.DELAYED))
        assertEquals("FRESH", zone.displayStatus(CandleFreshness.RECENT))
    }

    @Test
    fun doesNotClaimReadinessWithInsufficientHistory() {
        val candles = bullishSetup().take(15)
        val result = PriceZoneEngine.analyze(candles, "M5", nowFor(candles))

        assertFalse(result.isReady)
    }
}
