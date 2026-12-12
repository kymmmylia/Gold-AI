package com.goldai.mobile

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotOhlcConsistencyPolicyTest {
    private val now = Instant.parse("2026-12-14T12:00:00Z").epochSecond

    private fun candles(
        lastTimestamp: Long = now - MarketTimeframe.M5.intervalSeconds
    ): List<PriceCandle> =
        (0 until 30).map { index ->
            val timestamp = lastTimestamp - (29L - index) * MarketTimeframe.M5.intervalSeconds
            val close = 2_000.0 + index * 0.01
            PriceCandle(
                timestampSeconds = timestamp,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close,
                volume = 10.0
            )
        }

    private fun quote(price: Double = 2_000.30) = SpotQuote(
        priceUsdPerTroyOunce = price,
        asOf = Instant.ofEpochSecond(now - 5L).toString(),
        ageSeconds = 5L,
        isFresh = true,
        providerStatus = "fresh",
        source = "test public spot",
        fetchedAtEpochSeconds = now
    )

    @Test
    fun nearbyFreshSpotAndCompletedM5CloseAreAligned() {
        val result = SpotOhlcConsistencyPolicy.assess(
            quote = quote(),
            candles = candles(),
            timeframeCode = "M5",
            session = MarketSessionPolicy.assess(now),
            nowEpochSeconds = now
        )

        assertEquals(SpotOhlcConsistencyStatus.CONSISTENT, result.status)
        assertTrue((result.differencePercent ?: 100.0) < 0.35)
    }

    @Test
    fun divergentSpotAndM5ReferencePricesAreFlagged() {
        val result = SpotOhlcConsistencyPolicy.assess(
            quote = quote(2_020.0),
            candles = candles(),
            timeframeCode = "M5",
            session = MarketSessionPolicy.assess(now),
            nowEpochSeconds = now
        )

        assertEquals(SpotOhlcConsistencyStatus.DIVERGENT, result.status)
        assertTrue(result.message.contains("Keep the signal at WAIT"))
    }

    @Test
    fun staleCandlesAreNotComparedEvenWhenSpotIsFresh() {
        val result = SpotOhlcConsistencyPolicy.assess(
            quote = quote(),
            candles = candles(lastTimestamp = now - 20_000L),
            timeframeCode = "M5",
            session = MarketSessionPolicy.assess(now),
            nowEpochSeconds = now
        )

        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, result.status)
        assertTrue(result.message.contains("not trusted"))
    }

    @Test
    fun weekendClosurePausesComparisonInsteadOfReportingFalseDivergence() {
        val saturday = Instant.parse("2026-12-12T06:00:00Z").epochSecond
        val result = SpotOhlcConsistencyPolicy.assess(
            quote = quote(),
            candles = candles(lastTimestamp = saturday - 20_000L),
            timeframeCode = "M5",
            session = MarketSessionPolicy.assess(saturday),
            nowEpochSeconds = saturday
        )

        assertEquals(SpotOhlcConsistencyStatus.NOT_COMPARABLE, result.status)
        assertTrue(result.message.contains("WEEKEND CLOSED"))
    }

    @Test
    fun latestAnomalousCompletedCandleIsNotUsedForComparison() {
        val base = candles().toMutableList()
        val latestTimestamp = now - MarketTimeframe.M5.intervalSeconds
        base[base.lastIndex] = PriceCandle(
            timestampSeconds = latestTimestamp,
            open = 2_000.0,
            high = 2_020.0,
            low = 2_000.0,
            close = 2_019.8,
            volume = 10.0
        )

        val result = SpotOhlcConsistencyPolicy.assess(
            quote = quote(2_020.0),
            candles = base,
            timeframeCode = "M5",
            session = MarketSessionPolicy.assess(now),
            nowEpochSeconds = now
        )

        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, result.status)
        assertTrue(result.message.contains("anomaly"))
    }
}
