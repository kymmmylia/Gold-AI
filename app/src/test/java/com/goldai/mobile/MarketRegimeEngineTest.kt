package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MarketRegimeEngineTest {
    @Test
    fun insufficientHistoryDoesNotInventARegime() {
        val result = MarketRegimeEngine.analyze(sequence(59, 1.0, 1.0, alternate = false))

        assertEquals(MarketRegime.INSUFFICIENT_DATA, result.regime)
        assertEquals(59, result.sampleSize)
        assertTrue(result.efficiencyRatio == null)
    }

    @Test
    fun persistentBullishMovementIsClassifiedAsTrending() {
        val result = MarketRegimeEngine.analyze(sequence(80, 1.0, 1.0, alternate = false))

        assertEquals(MarketRegime.TRENDING, result.regime)
        assertEquals(ConfluenceBias.BULLISH, result.bias)
        assertTrue(result.efficiencyRatio!! >= MarketRegimeEngine.TREND_EFFICIENCY_MINIMUM)
        assertTrue(result.directionalPersistence!! >= MarketRegimeEngine.TREND_PERSISTENCE_MINIMUM)
    }

    @Test
    fun persistentBearishMovementIsClassifiedAsTrending() {
        val result = MarketRegimeEngine.analyze(
            sequence(80, 1.0, 1.0, alternate = false, direction = -1.0)
        )

        assertEquals(MarketRegime.TRENDING, result.regime)
        assertEquals(ConfluenceBias.BEARISH, result.bias)
    }

    @Test
    fun alternatingLowEfficiencyMovementIsClassifiedAsRanging() {
        val result = MarketRegimeEngine.analyze(sequence(80, 1.0, 1.0, alternate = true))

        assertEquals(MarketRegime.RANGING, result.regime)
        assertEquals(ConfluenceBias.NEUTRAL, result.bias)
        assertTrue(result.efficiencyRatio!! <= MarketRegimeEngine.RANGE_EFFICIENCY_MAXIMUM)
    }

    @Test
    fun compressedRecentRangesAreClassifiedAsCompression() {
        val result = MarketRegimeEngine.analyze(
            sequence(80, baselineRange = 1.0, recentRange = 0.4, alternate = true)
        )

        assertEquals(MarketRegime.COMPRESSION, result.regime)
        assertTrue(result.compressionRatio!! <= MarketRegimeEngine.COMPRESSION_RATIO_LIMIT)
    }

    @Test
    fun suddenRangeExpansionIsClassifiedAsHighVolatility() {
        val result = MarketRegimeEngine.analyze(
            sequence(80, baselineRange = 1.0, recentRange = 3.0, alternate = true)
        )

        assertEquals(MarketRegime.HIGH_VOLATILITY, result.regime)
        assertTrue(result.volatilityRatio!! >= MarketRegimeEngine.HIGH_VOLATILITY_RATIO)
    }

    @Test
    fun invalidCandlesAreExcludedFromTheRegimeSample() {
        val valid = sequence(60, 1.0, 1.0, alternate = false)
        val invalid = PriceCandle(
            timestampSeconds = 1_800_000_000L,
            open = 100.0,
            high = 99.0,
            low = 101.0,
            close = 100.0,
            volume = 1.0
        )

        val result = MarketRegimeEngine.analyze(valid + invalid)

        assertEquals(60, result.sampleSize)
        assertEquals(MarketRegime.TRENDING, result.regime)
    }

    private fun sequence(
        count: Int,
        baselineRange: Double,
        recentRange: Double,
        alternate: Boolean,
        direction: Double = 1.0
    ): List<PriceCandle> {
        var close = 2_000.0
        return buildList {
            repeat(count) { index ->
                val isRecent = index >= count - 5
                val range = if (isRecent) recentRange else baselineRange
                val delta = when {
                    alternate && index % 2 == 0 -> 0.05
                    alternate -> -0.05
                    else -> 0.5 * direction
                }
                val open = close
                close += delta
                val bodyHigh = maxOf(open, close)
                val bodyLow = minOf(open, close)
                add(
                    PriceCandle(
                        timestampSeconds = 1_700_000_000L + index * 300L,
                        open = open,
                        high = bodyHigh + (range - abs(delta)) / 2.0,
                        low = bodyLow - (range - abs(delta)) / 2.0,
                        close = close,
                        volume = 1.0
                    )
                )
            }
        }
    }
}
