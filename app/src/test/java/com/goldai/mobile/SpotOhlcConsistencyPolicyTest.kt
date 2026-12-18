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

    private fun check(spot: SpotQuote, bars: List<PriceCandle> = candles(), at: Long = now) =
        SpotOhlcConsistencyPolicy.assess(spot, bars, "M5", MarketSessionPolicy.assess(at), at)

    @Test fun timingEvidenceUsesCloseRatherThanBarOpen() {
        val result = check(quote())
        assertEquals(now, result.closeEpochSeconds)
        assertEquals(now - 5L, result.spotEpochSeconds)
        assertEquals(SpotOhlcConsistencyStatus.CONSISTENT, result.status)
    }

    @Test fun missedCloseBlocksComparisonUntilNewSnapshotArrives() {
        val cached = candles(now - 600L)
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(quote(), cached).status)
        assertEquals(SpotOhlcConsistencyStatus.CONSISTENT, check(quote()).status)
    }

    @Test fun cachedPartialCannotBecomeACompletedCloseAtBoundary() {
        val snapshot = MarketDataRepository.prepareProviderSnapshot(candles(), MarketTimeframe.M5, now - 1L)
        assertEquals(now - 600L, snapshot.candles.last().timestampSeconds)
        assertEquals(600L, snapshot.quality.ageAt(now))
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(quote(), snapshot.candles).status)
        val refreshed = MarketDataRepository.prepareProviderSnapshot(candles(), MarketTimeframe.M5, now + 1L)
        assertEquals(SpotOhlcConsistencyStatus.CONSISTENT, check(quote(), refreshed.candles).status)
    }

    @Test fun invalidTimestampOrPriceCannotPassEvenWithFreshFlag() {
        for (stamp in listOf("invalid", Instant.ofEpochSecond(now + 1).toString(),
            Instant.ofEpochSecond(now - 91).toString())) {
            assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(quote().copy(asOf = stamp)).status)
        }
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(quote(Double.NaN)).status)
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(quote().copy(providerStatus = "delayed")).status)
    }

    @Test fun gapOrConflictingDuplicateCannotReportAligned() {
        val bars = candles()
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(quote(), bars.filterIndexed { i, _ -> i != 28 }).status)
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(quote(), bars + bars.last().copy(close = 2000.31)).status)
    }

    @Test fun sessionReopenRequiresAnOpenSessionBar() {
        val reopen = Instant.parse("2026-12-14T22:00:00Z").epochSecond
        val spot = quote().copy(asOf = Instant.ofEpochSecond(reopen).toString(), fetchedAtEpochSeconds = reopen)
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, check(spot, candles(reopen - 300), reopen).status)
    }

    @Test fun recoveryAcceleratesOnlyDuringOpenSession() {
        val divergent = check(quote(2020.0))
        val open = MarketSessionPolicy.assess(now)
        val weekend = MarketSessionPolicy.assess(Instant.parse("2026-12-12T10:00:00Z").epochSecond)
        assertEquals(60_000L, MarketFeedRecoveryPolicy.comparisonIntervalMillis(300_000L, open, divergent))
        assertEquals(900_000L, MarketFeedRecoveryPolicy.comparisonIntervalMillis(900_000L, weekend, divergent))
        assertEquals(300_000L, MarketFeedRecoveryPolicy.comparisonIntervalMillis(300_000L, open, check(quote())))
    }

    @Test(expected = java.io.IOException::class)
    fun responseTimeCannotSubstituteForMissingPriceTimestamp() {
        val response = org.json.JSONObject().put("spot_usd_oz", 2000.0)
            .put("updated_at", Instant.ofEpochSecond(now).toString())
            .put("data_state", org.json.JSONObject().put("status", "fresh"))
        MarketDataRepository.parseSpotQuote(response, Instant.ofEpochSecond(now))
    }

    @Test fun spotQuoteMoreThanThirtySecondsBeforeM5CloseIsUnverified() {
        val older = quote().copy(
            asOf = Instant.ofEpochSecond(now - 31L).toString(),
            ageSeconds = 31L
        )
        val result = check(older)
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, result.status)
        assertTrue(result.message.contains("predates the latest completed M5 close"))
    }

    @Test fun thirtySecondPreCloseSkewBoundaryRemainsComparable() {
        val boundary = quote().copy(
            asOf = Instant.ofEpochSecond(now - 30L).toString(),
            ageSeconds = 30L
        )
        assertEquals(SpotOhlcConsistencyStatus.CONSISTENT, check(boundary).status)
    }

    @Test fun postCloseSpotQuoteCanBeComparedWithTheCompletedM5Close() {
        // The latest completed M5 bar opens on its five-minute boundary and closes at "now".
        // A quote captured five seconds after that close is genuinely post-close and still fresh.
        val postCloseTime = now + 5L
        val postCloseQuote = quote().copy(
            asOf = Instant.ofEpochSecond(postCloseTime).toString(),
            fetchedAtEpochSeconds = postCloseTime
        )
        val latestCompleted = candles(lastTimestamp = now - MarketTimeframe.M5.intervalSeconds)
        val result = check(postCloseQuote, latestCompleted, postCloseTime)

        assertEquals(SpotOhlcConsistencyStatus.CONSISTENT, result.status)
        assertEquals(now, result.closeEpochSeconds)
        assertEquals(postCloseTime, result.spotEpochSeconds)
    }

    @Test fun offBoundaryLatestM5TimestampCannotBeCompared() {
        val misaligned = candles(lastTimestamp = now - 301L)
        val result = check(quote(), misaligned)
        assertEquals(SpotOhlcConsistencyStatus.UNVERIFIED, result.status)
        assertTrue(result.message.contains("not aligned to its five-minute boundary"))
    }

    @Test fun staleProviderAgeOverridesRecentPriceTime() {
        val response = org.json.JSONObject().put("spot_usd_oz", 2000.0)
            .put("price_as_of", Instant.ofEpochSecond(now).toString())
            .put("data_state", org.json.JSONObject().put("status", "fresh").put("age_seconds", 100))
        val parsed = MarketDataRepository.parseSpotQuote(response, Instant.ofEpochSecond(now))
        assertTrue(!parsed.isFreshAt(now))
        assertTrue(!quote().isFreshAt(now - 1))
    }
}
