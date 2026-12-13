package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuantDataPipelineTest {
    private fun candle(
        timestamp: Long,
        open: Double = 2_000.0,
        high: Double = 2_010.0,
        low: Double = 1_990.0,
        close: Double = 2_005.0,
        volume: Double = 10.0
    ) = PriceCandle(timestamp, open, high, low, close, volume)

    @Test
    fun normalizesChronologicalOrderAndRejectsInvalidOhlc() {
        val result = QuantDataPipeline.prepare(
            listOf(
                candle(900L),
                candle(600L),
                candle(1_200L, high = 1_980.0)
            ),
            "M5",
            nowEpochSeconds = 1_500L
        )

        assertEquals(listOf(600L, 900L), result.candles.map { it.timestampSeconds })
        assertEquals(1, result.quality.rejectedSourceCandles)
        assertEquals(2, result.quality.analysisCandles)
        assertFalse(result.quality.hasMinimumHistory)
    }

    @Test
    fun consolidatesDuplicateTimestampsAndKeepsLastValidCandle() {
        val first = candle(1_000L, close = 2_002.0, high = 2_010.0)
        val second = candle(1_000L, close = 2_006.0, high = 2_012.0)

        val result = QuantDataPipeline.prepare(
            listOf(first, second),
            "M5",
            nowEpochSeconds = 1_000L
        )

        assertEquals(1, result.quality.duplicateSourceCandles)
        assertEquals(1, result.candles.size)
        assertEquals(2_006.0, result.candles.single().close, 0.000001)
    }

    @Test
    fun rejectsFutureCandlesBeyondClockSkewTolerance() {
        val result = QuantDataPipeline.prepare(
            listOf(candle(1_121L)),
            "M5",
            nowEpochSeconds = 1_000L
        )

        assertTrue(result.candles.isEmpty())
        assertEquals(1, result.quality.rejectedSourceCandles)
        assertEquals(CandleFreshness.NO_DATA, result.quality.freshness)
    }

    @Test
    fun detectsShortDataGapsButIgnoresLargeSessionGaps() {
        val result = QuantDataPipeline.prepare(
            listOf(candle(1_000L), candle(1_600L), candle(5_200L)),
            "M5",
            nowEpochSeconds = 5_200L
        )

        // The 10-minute step contains one missing M5 bar. The 60-minute
        // step is outside the gap window and is treated as a session gap.
        assertEquals(1, result.quality.potentialMissingCandles)
    }

    @Test
    fun marksOldCandlesAsStaleWithoutInventingFreshness() {
        val result = QuantDataPipeline.prepare(
            listOf(candle(1_000L)),
            "M5",
            nowEpochSeconds = 5_000L
        )

        assertEquals(CandleFreshness.STALE, result.quality.freshness)
        assertTrue(result.quality.warnings.any { it.contains("stale") })
    }

    @Test
    fun aggregatesFourHourlyBarsIntoOneH4Candle() {
        val hourly = listOf(
            candle(14_400L, open = 2_000.0, high = 2_010.0, low = 1_990.0, close = 2_005.0),
            candle(18_000L, open = 2_005.0, high = 2_020.0, low = 2_000.0, close = 2_015.0),
            candle(21_600L, open = 2_015.0, high = 2_025.0, low = 2_010.0, close = 2_012.0),
            candle(25_200L, open = 2_012.0, high = 2_018.0, low = 1_985.0, close = 1_995.0)
        )

        val result = QuantDataPipeline.aggregateFourHourCandles(hourly)

        assertEquals(1, result.size)
        assertEquals(14_400L, result.single().timestampSeconds)
        assertEquals(2_000.0, result.single().open, 0.000001)
        assertEquals(2_025.0, result.single().high, 0.000001)
        assertEquals(1_985.0, result.single().low, 0.000001)
        assertEquals(1_995.0, result.single().close, 0.000001)
        assertEquals(40.0, result.single().volume, 0.000001)
    }

    @Test
    fun timeframeLookupIsCaseInsensitiveAndRejectsUnknownValues() {
        assertEquals(MarketTimeframe.M15, MarketTimeframe.fromCode("m15"))
        assertEquals(null, MarketTimeframe.fromCode("M2"))
    }
    @Test
    fun doesNotCreateH4FromIncompleteHourlyBucket() {
        val hourly = listOf(
            candle(14_400L),
            candle(18_000L),
            candle(21_600L)
        )

        assertTrue(QuantDataPipeline.aggregateFourHourCandles(hourly, nowEpochSeconds = 28_800L).isEmpty())
    }

    @Test
    fun doesNotCreateH4FromNonContiguousHourlyBars() {
        val hourly = listOf(
            candle(14_400L),
            candle(18_000L),
            candle(21_600L),
            candle(25_800L)
        )

        assertTrue(QuantDataPipeline.aggregateFourHourCandles(hourly, nowEpochSeconds = 28_800L).isEmpty())
    }

    @Test
    fun excludesH4BucketUntilItsFourHourClose() {
        val hourly = listOf(
            candle(14_400L),
            candle(18_000L),
            candle(21_600L),
            candle(25_200L)
        )

        assertTrue(QuantDataPipeline.aggregateFourHourCandles(hourly, nowEpochSeconds = 28_799L).isEmpty())
        assertEquals(1, QuantDataPipeline.aggregateFourHourCandles(hourly, nowEpochSeconds = 28_800L).size)
    }

    @Test
    fun candleTimestampAgeContinuesToAdvanceAfterSnapshotCreation() {
        val result = QuantDataPipeline.prepare(
            listOf(candle(1_000L)),
            "M5",
            nowEpochSeconds = 1_000L
        )

        assertNull(result.quality.ageAt(1_000L))
        assertNull(result.quality.ageAt(1_299L))
        assertEquals(300L, result.quality.ageAt(1_300L))
        assertEquals(600L, result.quality.ageAt(1_600L))
        assertNull(result.quality.ageAt(900L))
    }

    @Test
    fun candleFreshnessTransitionsFromRecentToDelayedToStaleWithoutRefetch() {
        val result = QuantDataPipeline.prepare(
            listOf(candle(1_000L)),
            "M5",
            nowEpochSeconds = 1_000L
        )

        assertEquals(CandleFreshness.NO_DATA, result.quality.freshnessAt(1_299L))
        assertEquals(CandleFreshness.RECENT, result.quality.freshnessAt(1_300L))
        assertEquals(CandleFreshness.RECENT, result.quality.freshnessAt(1_800L))
        assertEquals(CandleFreshness.DELAYED, result.quality.freshnessAt(2_000L))
        assertEquals(CandleFreshness.STALE, result.quality.freshnessAt(4_000L))
    }

    @Test
    fun providerSnapshotPreservesRawRejectedAndDuplicateCounts() {
        val raw = listOf(candle(600L), candle(600L, close = 2_006.0), candle(900L, high = 1_980.0))
        val result = MarketDataRepository.prepareProviderSnapshot(raw, MarketTimeframe.M5, 1_500L)
        assertEquals(3, result.quality.sourceCandlesReceived)
        assertEquals(1, result.quality.rejectedSourceCandles)
        assertEquals(1, result.quality.duplicateSourceCandles)
        assertEquals(1, result.quality.analysisCandles)
        assertEquals(2_006.0, result.candles.single().close, 0.000001)
    }
    @Test
    fun recentFormingCandleCannotMaskStaleLatestCompletedCandle() {
        val now = 10_000L
        val completed = candle(timestamp = 6_000L)
        val forming = candle(timestamp = 9_900L)

        val result = QuantDataPipeline.prepare(
            rawCandles = listOf(completed, forming),
            timeframeCode = "M5",
            nowEpochSeconds = now
        )

        assertEquals(9_900L, result.quality.lastCandleTimestampSeconds)
        assertEquals(6_000L, result.quality.lastCompletedCandleTimestampSeconds)
        assertEquals(100L, result.quality.lastCandleAgeSeconds)
        assertEquals(4_000L, result.quality.ageAt(now))
        assertEquals(CandleFreshness.STALE, result.quality.freshness)
        assertEquals(CandleFreshness.STALE, result.quality.freshnessAt(now))
    }

    @Test
    fun formingOnlySnapshotDoesNotClaimCompletedMarketData() {
        val now = 10_000L
        val result = QuantDataPipeline.prepare(
            rawCandles = listOf(candle(timestamp = 9_940L)),
            timeframeCode = "M5",
            nowEpochSeconds = now
        )

        assertEquals(null, result.quality.lastCompletedCandleTimestampSeconds)
        assertNull(result.quality.ageAt(now))
        assertEquals(CandleFreshness.NO_DATA, result.quality.freshness)
        assertEquals(CandleFreshness.NO_DATA, result.quality.freshnessAt(now))
        assertTrue(result.quality.warnings.any { it.contains("No completed candle") })
    }


    @Test
    fun recentMissingCandleIsTrackedSeparatelyFromHistoricalGapCount() {
        val interval = MarketTimeframe.M5.intervalSeconds
        val start = 1_900_000_000L
        val candles = (0 until 30).filter { it != 28 }.map { index ->
            val close = 2_000.0 + index * 0.02
            candle(
                timestamp = start + index * interval,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }
        val now = start + 29L * interval + interval

        val result = QuantDataPipeline.prepare(candles, MarketTimeframe.M5, now)

        assertEquals(1, result.quality.potentialMissingCandles)
        assertEquals(1, result.quality.recentMissingCandles)
        assertEquals(
            CandleFeedIntegrityStatus.RECENT_GAP,
            CandleFeedIntegrityPolicy.assess(result.quality, "M5").status
        )
    }

    @Test
    fun historicalMissingCandleRemainsDiagnosticButDoesNotBlockRecentWindow() {
        val interval = MarketTimeframe.M5.intervalSeconds
        val start = 1_900_000_000L
        val candles = (0 until 30).filter { it != 5 }.map { index ->
            val close = 2_000.0 + index * 0.02
            candle(
                timestamp = start + index * interval,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }
        val now = start + 30L * interval

        val result = QuantDataPipeline.prepare(candles, MarketTimeframe.M5, now)

        assertEquals(1, result.quality.potentialMissingCandles)
        assertEquals(0, result.quality.recentMissingCandles)
        assertEquals(
            CandleFeedIntegrityStatus.CLEAN,
            CandleFeedIntegrityPolicy.assess(result.quality, "M5").status
        )
    }

    @Test
    fun conflictingDuplicateCompletedOhlcTimestampIsTrackedInRecentWindow() {
        val interval = MarketTimeframe.M5.intervalSeconds
        val start = 1_900_000_000L
        val candles = (0 until 30).map { index ->
            val close = 2_000.0 + index * 0.02
            candle(
                timestamp = start + index * interval,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }
        val latest = candles.last()
        val conflicting = latest.copy(
            high = latest.high + 0.20,
            close = latest.close + 0.10
        )
        val now = latest.timestampSeconds + interval

        val result = QuantDataPipeline.prepare(
            candles + conflicting,
            MarketTimeframe.M5,
            now
        )

        assertEquals(1, result.quality.duplicateSourceCandles)
        assertEquals(1, result.quality.conflictingDuplicateCandles)
        assertEquals(1, result.quality.recentConflictingDuplicateCandles)
        assertEquals(
            CandleFeedIntegrityStatus.CONFLICTING_DUPLICATE,
            CandleFeedIntegrityPolicy.assess(result.quality, "M5").status
        )
    }

    @Test
    fun identicalDuplicateOhlcTimestampIsConsolidatedWithoutConflict() {
        val interval = MarketTimeframe.M5.intervalSeconds
        val start = 1_900_000_000L
        val candles = (0 until 30).map { index ->
            val close = 2_000.0 + index * 0.02
            candle(
                timestamp = start + index * interval,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }
        val now = candles.last().timestampSeconds + interval

        val result = QuantDataPipeline.prepare(
            candles + candles.last(),
            MarketTimeframe.M5,
            now
        )

        assertEquals(1, result.quality.duplicateSourceCandles)
        assertEquals(0, result.quality.conflictingDuplicateCandles)
        assertEquals(0, result.quality.recentConflictingDuplicateCandles)
        assertEquals(
            CandleFeedIntegrityStatus.CLEAN,
            CandleFeedIntegrityPolicy.assess(result.quality, "M5").status
        )
    }

    @Test
    fun formingCandleDuplicateDoesNotEnterCompletedCandleIntegrityWindow() {
        val interval = MarketTimeframe.M5.intervalSeconds
        val start = 1_900_000_000L
        val candles = (0 until 30).map { index ->
            val close = 2_000.0 + index * 0.02
            candle(
                timestamp = start + index * interval,
                open = close - 0.01,
                high = close + 0.14,
                low = close - 0.14,
                close = close
            )
        }
        val formingTimestamp = candles.last().timestampSeconds + interval
        val forming = candle(formingTimestamp)
        val changedForming = forming.copy(high = forming.high + 0.20, close = forming.close + 0.10)

        val result = QuantDataPipeline.prepare(
            candles + forming + changedForming,
            MarketTimeframe.M5,
            nowEpochSeconds = formingTimestamp + interval / 2L
        )

        assertEquals(1, result.quality.conflictingDuplicateCandles)
        assertEquals(0, result.quality.recentConflictingDuplicateCandles)
    }

}
