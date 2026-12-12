package com.goldai.mobile

import java.io.IOException
import org.junit.Assert.assertSame
import org.junit.Test

class MarketDataRepositoryTest {
    @Test(expected = IOException::class)
    fun emptyValidatedCandleSnapshotIsAFeedFailure() {
        val empty = QuantDataPipeline.prepare(
            rawCandles = emptyList(),
            timeframeCode = "M5",
            nowEpochSeconds = 1_900_000_000L
        )
        MarketDataRepository.requireUsableProviderSnapshot(empty, "M5")
    }

    @Test
    fun nonEmptyValidatedCandleSnapshotIsRetained() {
        val now = 1_900_000_000L
        val candles = (0 until 20).map { index ->
            val close = 2_300.0 + index * 0.1
            PriceCandle(
                timestampSeconds = now - (20L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.05,
                high = close + 0.1,
                low = close - 0.1,
                close = close,
                volume = 10.0
            )
        }
        val snapshot = QuantDataPipeline.prepare(candles, "M5", now)
        assertSame(snapshot, MarketDataRepository.requireUsableProviderSnapshot(snapshot, "M5"))
    }
}
