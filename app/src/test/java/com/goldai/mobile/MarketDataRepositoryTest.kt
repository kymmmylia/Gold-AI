package com.goldai.mobile

import java.io.IOException
import java.time.Instant
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Test

class MarketDataRepositoryTest {
    @Test
    fun chartTimePreservesIntegerSecondsIncludingOffGridAndLongValues() {
        for (time in listOf(1800000000L, 1800000001L, 2400000000L)) {
            assertEquals(time, MarketDataRepository.chartTimestampSeconds(JSONObject("""{"t":$time}""")))
        }
    }

    @Test
    fun chartTimeRejectsCoercionAndRecoversWithNextValidRow() {
        for (row in listOf("{}", """{"t":null}""", """{"t":1800000000.5}""",
            """{"t":"1800000000"}""", """{"t":false}""", """{"t":0}""", """{"t":-1}""")) {
            try {
                MarketDataRepository.chartTimestampSeconds(JSONObject(row))
                throw AssertionError("Unexpectedly accepted $row")
            } catch (_: IOException) {
                // A malformed provider time must prevent accepting this response.
            }
        }
        assertEquals(1800000300L, MarketDataRepository.chartTimestampSeconds(JSONObject().put("t", 1800000300)))
    }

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

    @Test
    fun h4SnapshotRetainsHourlySourceAnomaliesSeparatelyFromH4AnalysisBars() {
        val bucketStart = (1_900_000_000L / 14_400L) * 14_400L
        val now = bucketStart + 24L * 3_600L
        val rawHourly = (0 until 24).map { index ->
            val timestamp = bucketStart + index * 3_600L
            if (index == 20) {
                PriceCandle(
                    timestampSeconds = timestamp,
                    open = 2_000.0,
                    high = 2_030.0,
                    low = 1_999.85,
                    close = 2_029.8,
                    volume = 10.0
                )
            } else {
                val close = if (index > 20) 2_029.8 + (index - 20) * 0.02 else 2_000.02
                PriceCandle(
                    timestampSeconds = timestamp,
                    open = close - 0.01,
                    high = close + 0.15,
                    low = close - 0.15,
                    close = close,
                    volume = 10.0
                )
            }
        }

        val result = MarketDataRepository.prepareProviderSnapshot(rawHourly, MarketTimeframe.H4, now)

        assertEquals(6, result.candles.size)
        assertEquals(0, result.quality.suspectedAnomalyCandles)
        assertEquals(1, result.quality.sourceAnomalies.size)
        assertEquals("H1", result.quality.sourceAnomalies.single().timeframe)
        assertEquals(20, result.quality.sourceAnomalies.single().baselineSampleCount)
        assertEquals(2_030.0, result.quality.sourceAnomalies.single().candle.high, 0.000001)
    }

    @Test
    fun h4SnapshotCarriesRecentIntegrityFaultsFromHourlySourceBars() {
        val bucketStart = (1_900_000_000L / 14_400L) * 14_400L
        val now = bucketStart + 24L * 3_600L
        val rawHourly = (0 until 24).map { index ->
            val timestamp = bucketStart + index * 3_600L
            val close = 2_000.0 + index * 0.02
            PriceCandle(
                timestampSeconds = timestamp,
                open = close - 0.01,
                high = close + 0.15,
                low = close - 0.15,
                close = close,
                volume = 10.0
            )
        }
        val sourceBar = rawHourly[22]
        val conflictingSourceBar = sourceBar.copy(
            high = sourceBar.high + 0.20,
            close = sourceBar.close + 0.10
        )

        val result = MarketDataRepository.prepareProviderSnapshot(
            rawHourly + conflictingSourceBar,
            MarketTimeframe.H4,
            now
        )

        assertEquals(1, result.quality.duplicateSourceCandles)
        assertEquals(1, result.quality.conflictingDuplicateCandles)
        assertEquals(1, result.quality.recentConflictingDuplicateCandles)
    }

    @Test
    fun h4SnapshotCarriesRecentMissingIntervalsFromHourlySourceBars() {
        val bucketStart = (1_900_000_000L / 14_400L) * 14_400L
        val now = bucketStart + 24L * 3_600L
        val rawHourly = (0 until 24).filter { it != 22 }.map { index ->
            PriceCandle(
                timestampSeconds = bucketStart + index * 3_600L,
                open = 2_000.0,
                high = 2_001.0,
                low = 1_999.0,
                close = 2_000.5,
                volume = 10.0
            )
        }

        val result = MarketDataRepository.prepareProviderSnapshot(
            rawHourly,
            MarketTimeframe.H4,
            now
        )
        val integrity = CandleFeedIntegrityPolicy.assess(result.quality, "H4")

        assertEquals(23, result.quality.sourceCandlesReceived)
        assertEquals(5, result.candles.size)
        assertEquals(bucketStart + 16L * 3_600L, result.candles.last().timestampSeconds)
        assertEquals(1, result.quality.recentMissingCandles)
        assertEquals(CandleFeedIntegrityStatus.RECENT_GAP, integrity.status)
        assertEquals(1, integrity.recentMissingCandles)
    }

    private val chartResponseNow = Instant.parse("2026-12-14T12:00:00Z")

    private fun chartResponse(
        status: String = "fresh",
        updatedAt: Instant = chartResponseNow
    ) = JSONObject()
        .put("data_state", JSONObject().put("status", status))
        .put("updated_at", updatedAt.toString())

    @Test
    fun freshChartResponseMetadataIsAccepted() {
        MarketDataRepository.validateChartResponseFreshness(chartResponse(), chartResponseNow)
    }

    @Test
    fun chartResponseAtFiveMinuteAgeBoundaryIsAccepted() {
        val response = chartResponse(updatedAt = chartResponseNow.minusSeconds(300L))
        MarketDataRepository.validateChartResponseFreshness(response, chartResponseNow)
    }

    @Test(expected = IOException::class)
    fun staleChartResponseIsRejected() {
        MarketDataRepository.validateChartResponseFreshness(chartResponse(status = "stale"), chartResponseNow)
    }

    @Test(expected = IOException::class)
    fun unavailableChartResponseIsRejected() {
        MarketDataRepository.validateChartResponseFreshness(chartResponse(status = "unavailable"), chartResponseNow)
    }

    @Test(expected = IOException::class)
    fun chartResponseWithoutDataStateIsRejected() {
        val response = JSONObject().put("updated_at", chartResponseNow.toString())
        MarketDataRepository.validateChartResponseFreshness(response, chartResponseNow)
    }

    @Test
    fun chartResponseWithoutUpdatedAtIsAcceptedWhenDataStateIsFresh() {
        val response = JSONObject().put("data_state", JSONObject().put("status", "fresh"))
        MarketDataRepository.validateChartResponseFreshness(response, chartResponseNow)
    }

    @Test(expected = IOException::class)
    fun chartResponseWithInvalidUpdatedAtIsRejected() {
        val response = chartResponse().put("updated_at", "not-a-timestamp")
        MarketDataRepository.validateChartResponseFreshness(response, chartResponseNow)
    }

    @Test(expected = IOException::class)
    fun chartResponseOlderThanFiveMinutesIsRejected() {
        val response = chartResponse(updatedAt = chartResponseNow.minusSeconds(301L))
        MarketDataRepository.validateChartResponseFreshness(response, chartResponseNow)
    }

    @Test(expected = IOException::class)
    fun chartResponseTimestampTooFarInFutureIsRejected() {
        val response = chartResponse(updatedAt = chartResponseNow.plusSeconds(121L))
        MarketDataRepository.validateChartResponseFreshness(response, chartResponseNow)
    }

    @Test
    fun chartResponseCacheReturnsValueBeforeSixtySecondExpiry() {
        val cache = ChartResponseCache()
        cache.put("/api/v1/chart?interval=5m", "payload", 1_000L)
        assertEquals("payload", cache.get("/api/v1/chart?interval=5m", 1_059L))
    }

    @Test
    fun chartResponseCacheExpiresAtSixtySeconds() {
        val cache = ChartResponseCache()
        cache.put("/api/v1/chart?interval=5m", "payload", 1_000L)
        assertNull(cache.get("/api/v1/chart?interval=5m", 1_060L))
    }

    @Test
    fun chartResponseCacheIsScopedByRequestPath() {
        val cache = ChartResponseCache()
        cache.put("/api/v1/chart?interval=5m", "m5", 1_000L)
        assertNull(cache.get("/api/v1/chart?interval=15m", 1_010L))
    }

}
