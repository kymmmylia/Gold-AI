package com.goldai.mobile

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class MarketFeedRecoveryPolicyTest {
    private fun session(state: MarketSessionState) = MarketSessionSnapshot(
        state = state,
        asOfEpochSeconds = Instant.parse("2026-12-13T12:00:00Z").epochSecond,
        detail = "test"
    )

    @Test
    fun spotRefreshCadenceSlowsDuringMaintenanceAndWeekend() {
        assertEquals(
            60_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis(
                "spot",
                session(MarketSessionState.SESSION_POSSIBLY_OPEN)
            )
        )
        assertEquals(
            180_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis(
                "spot",
                session(MarketSessionState.POSSIBLE_DAILY_MAINTENANCE)
            )
        )
        assertEquals(
            600_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis(
                "spot",
                session(MarketSessionState.WEEKEND_CLOSED)
            )
        )
    }

    @Test
    fun candleRefreshCadenceUsesFreshnessOnlyWhenSessionMayBeOpen() {
        val open = session(MarketSessionState.SESSION_POSSIBLY_OPEN)
        assertEquals(
            60_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis("candles:M5", open, CandleFreshness.NO_DATA)
        )
        assertEquals(
            60_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis("candles:M5", open, CandleFreshness.STALE)
        )
        assertEquals(
            90_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis("candles:M5", open, CandleFreshness.DELAYED)
        )
        assertEquals(
            300_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis("candles:M5", open, CandleFreshness.RECENT)
        )
    }

    @Test
    fun candleRefreshCadenceBacksOffDuringExpectedClosures() {
        assertEquals(
            300_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis(
                "candles:H1",
                session(MarketSessionState.POSSIBLE_DAILY_MAINTENANCE),
                CandleFreshness.STALE
            )
        )
        assertEquals(
            900_000L,
            MarketFeedRecoveryPolicy.refreshIntervalMillis(
                "candles:H1",
                session(MarketSessionState.WEEKEND_CLOSED),
                CandleFreshness.NO_DATA
            )
        )
    }

    @Test
    fun calendarRefreshCadenceIsIndependentOfGoldMarketSession() {
        val expected = CalendarFreshnessPolicy.REFRESH_INTERVAL_MILLIS
        MarketSessionState.values().forEach { state ->
            assertEquals(
                expected,
                MarketFeedRecoveryPolicy.refreshIntervalMillis("calendar", session(state))
            )
        }
    }

    @Test
    fun retryBackoffIsSessionAwareOnlyForSpotAndCandleFeeds() {
        val open = session(MarketSessionState.SESSION_POSSIBLY_OPEN)
        val maintenance = session(MarketSessionState.POSSIBLE_DAILY_MAINTENANCE)
        val weekend = session(MarketSessionState.WEEKEND_CLOSED)

        assertEquals(350L, MarketFeedRecoveryPolicy.retryDelayMillis("spot", open, 1))
        assertEquals(700L, MarketFeedRecoveryPolicy.retryDelayMillis("candles:M5", maintenance, 1))
        assertEquals(1_400L, MarketFeedRecoveryPolicy.retryDelayMillis("spot", weekend, 1))
        assertEquals(3_600L, MarketFeedRecoveryPolicy.retryDelayMillis("candles:H1", weekend, 2))
        assertEquals(900L, MarketFeedRecoveryPolicy.retryDelayMillis("calendar", weekend, 2))
    }

    @Test
    fun circuitCooldownIsProgressiveAndSessionAware() {
        val open = session(MarketSessionState.SESSION_POSSIBLY_OPEN)
        val maintenance = session(MarketSessionState.POSSIBLE_DAILY_MAINTENANCE)
        val weekend = session(MarketSessionState.WEEKEND_CLOSED)

        assertEquals(90_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("spot", open, 3))
        assertEquals(180_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("spot", open, 4))
        assertEquals(300_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("spot", open, 5))

        assertEquals(180_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("spot", maintenance, 3))
        assertEquals(360_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("candles:M5", maintenance, 4))
        assertEquals(600_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("candles:H1", maintenance, 5))

        assertEquals(900_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("spot", weekend, 3))
        assertEquals(1_800_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("candles:M5", weekend, 4))
        assertEquals(3_600_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("candles:H4", weekend, 5))
        assertEquals(3_600_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("candles:H4", weekend, 8))
    }

    @Test
    fun calendarCircuitCooldownRemainsAtStage416Defaults() {
        val weekend = session(MarketSessionState.WEEKEND_CLOSED)
        assertEquals(90_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("calendar", weekend, 3))
        assertEquals(180_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("calendar", weekend, 4))
        assertEquals(300_000L, MarketFeedRecoveryPolicy.circuitCooldownMillis("calendar", weekend, 5))
    }

    @Test
    fun scheduleDescriptionExplainsTheEstimatedPollingCadence() {
        val result = MarketFeedRecoveryPolicy.scheduleDescription(
            session(MarketSessionState.WEEKEND_CLOSED),
            CandleFreshness.STALE
        )
        assertEquals(true, result.contains("spot 10 min"))
        assertEquals(true, result.contains("OHLC 15 min"))
        assertEquals(true, result.contains("estimated UTC session only"))
    }
}
