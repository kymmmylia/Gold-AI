package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ExecutionRiskEngineTest {
    @Test
    fun costFilterIsDisabledByDefaultAndDoesNotInventCosts() {
        val result = ExecutionRiskEngine.assessCosts(
            ExecutionCostProfile(),
            entry = 100.0,
            stopLoss = 98.0,
            takeProfit = 104.0
        )

        assertEquals(ExecutionCostStatus.DISABLED, result.status)
        assertEquals(null, result.roundTripCostUsd)
        assertEquals(null, result.netRiskReward)
    }

    @Test
    fun roundTripCostUsesSpreadPlusTwoSidedSlippageAndCalculatesNetRewardRisk() {
        val result = ExecutionRiskEngine.assessCosts(
            ExecutionCostProfile(
                costFilterEnabled = true,
                spreadUsdPerOunce = 0.20,
                slippagePerSideUsd = 0.10
            ),
            entry = 100.0,
            stopLoss = 98.0,
            takeProfit = 104.0
        )

        assertEquals(ExecutionCostStatus.ACCEPTABLE, result.status)
        assertEquals(0.40, result.roundTripCostUsd!!, 0.000001)
        assertEquals(1.5, result.netRiskReward!!, 0.000001)
        assertEquals(2.0, result.grossRiskReward!!, 0.000001)
    }

    @Test
    fun excessiveExecutionCostBlocksNetRewardRiskBelowMinimum() {
        val result = ExecutionRiskEngine.assessCosts(
            ExecutionCostProfile(
                costFilterEnabled = true,
                spreadUsdPerOunce = 1.0,
                slippagePerSideUsd = 0.5
            ),
            entry = 100.0,
            stopLoss = 98.0,
            takeProfit = 104.0
        )

        assertEquals(ExecutionCostStatus.EXCESSIVE, result.status)
        assertTrue(result.netRiskReward!! < ExecutionRiskEngine.MINIMUM_NET_RISK_REWARD)
    }

    @Test
    fun invalidOrMissingManualCostsAreNotSilentlyTreatedAsZero() {
        val missing = ExecutionRiskEngine.assessCosts(
            ExecutionCostProfile(costFilterEnabled = true),
            entry = 100.0,
            stopLoss = 98.0,
            takeProfit = 104.0
        )
        val negative = ExecutionRiskEngine.assessCosts(
            ExecutionCostProfile(
                costFilterEnabled = true,
                spreadUsdPerOunce = -0.1,
                slippagePerSideUsd = 0.0
            ),
            entry = 100.0,
            stopLoss = 98.0,
            takeProfit = 104.0
        )

        assertEquals(ExecutionCostStatus.INVALID, missing.status)
        assertEquals(ExecutionCostStatus.INVALID, negative.status)
        assertFalse(ExecutionRiskEngine.isValidCostInput(Double.NaN))
    }

    @Test
    fun missingStructuralPlanIsUnavailableWhenCostFilterIsEnabled() {
        val result = ExecutionRiskEngine.assessCosts(
            ExecutionCostProfile(
                costFilterEnabled = true,
                spreadUsdPerOunce = 0.1,
                slippagePerSideUsd = 0.05
            ),
            entry = null,
            stopLoss = null,
            takeProfit = null
        )

        assertEquals(ExecutionCostStatus.UNAVAILABLE, result.status)
    }

    @Test
    fun newsFilterRequiresFreshCalendarSnapshot() {
        val now = 1_800_000_000L
        val result = ExecutionRiskEngine.assessNewsRisk(
            enabled = true,
            events = emptyList(),
            fetchedAtEpochMillis = null,
            nowEpochSeconds = now
        )

        assertEquals(NewsRiskStatus.FEED_UNAVAILABLE, result.status)
    }

    @Test
    fun newsFilterBlocksWithinFifteenMinutesBeforeAndAfterHighImpactUsdEvent() {
        val now = 1_800_000_000L
        val event = CalendarEvent(
            title = "Test CPI",
            currency = "USD",
            impact = "High",
            timestampMillis = (now + 10L * 60L) * 1_000L,
            forecast = "—",
            previous = "—",
            actual = "—"
        )
        val result = ExecutionRiskEngine.assessNewsRisk(
            enabled = true,
            events = listOf(event),
            fetchedAtEpochMillis = now * 1_000L,
            nowEpochSeconds = now
        )

        assertEquals(NewsRiskStatus.BLACKOUT, result.status)
        assertEquals("Test CPI", result.eventTitle)
        assertEquals(10L, result.minutesFromEvent)
    }

    @Test
    fun newsFilterIgnoresMediumImpactAndNonUsdEvents() {
        val now = 1_800_000_000L
        val events = listOf(
            CalendarEvent("Medium USD", "USD", "Medium", (now + 60L) * 1_000L, "—", "—", "—"),
            CalendarEvent("High EUR", "EUR", "High", (now + 60L) * 1_000L, "—", "—", "—")
        )
        val result = ExecutionRiskEngine.assessNewsRisk(
            enabled = true,
            events = events,
            fetchedAtEpochMillis = now * 1_000L,
            nowEpochSeconds = now
        )

        assertEquals(NewsRiskStatus.CLEAR, result.status)
    }

    @Test
    fun newsFilterTreatsExactlyFifteenMinutesAsBlackoutBoundary() {
        val now = 1_800_000_000L
        val event = CalendarEvent(
            "FOMC",
            "USD",
            "High",
            (now - 15L * 60L) * 1_000L,
            "—",
            "—",
            "—"
        )
        val result = ExecutionRiskEngine.assessNewsRisk(
            enabled = true,
            events = listOf(event),
            fetchedAtEpochMillis = now * 1_000L,
            nowEpochSeconds = now
        )

        assertEquals(NewsRiskStatus.BLACKOUT, result.status)
        assertEquals(-15L, result.minutesFromEvent)
    }

    @Test
    fun newsFilterAcceptsExactlyThirtyMinutesButRejectsAnythingOlder() {
        val now = 1_800_000_000L
        val freshBoundary = ExecutionRiskEngine.assessNewsRisk(
            enabled = true,
            events = emptyList(),
            fetchedAtEpochMillis = now * 1_000L - ExecutionRiskEngine.MAX_CALENDAR_AGE_MILLIS,
            nowEpochSeconds = now
        )
        val staleByOneMillisecond = ExecutionRiskEngine.assessNewsRisk(
            enabled = true,
            events = emptyList(),
            fetchedAtEpochMillis = now * 1_000L - ExecutionRiskEngine.MAX_CALENDAR_AGE_MILLIS - 1L,
            nowEpochSeconds = now
        )

        assertEquals(NewsRiskStatus.CLEAR, freshBoundary.status)
        assertEquals(NewsRiskStatus.FEED_UNAVAILABLE, staleByOneMillisecond.status)
    }

    @Test
    fun newsFilterIsUnavailableWhenCalendarSnapshotIsOlderThanThirtyMinutes() {
        val now = 1_800_000_000L
        val result = ExecutionRiskEngine.assessNewsRisk(
            enabled = true,
            events = emptyList(),
            fetchedAtEpochMillis = (now - 31L * 60L) * 1_000L,
            nowEpochSeconds = now
        )

        assertEquals(NewsRiskStatus.FEED_UNAVAILABLE, result.status)
    }

    @Test
    fun utcSessionLabelsUseStableUtcWindows() {
        fun epoch(hour: Int) = Instant.parse("2026-12-12T%02d:00:00Z".format(hour)).epochSecond

        assertEquals("ASIA", ExecutionRiskEngine.utcSessionLabel(epoch(3)))
        assertEquals("LONDON", ExecutionRiskEngine.utcSessionLabel(epoch(9)))
        assertEquals("LONDON / NY OVERLAP", ExecutionRiskEngine.utcSessionLabel(epoch(13)))
        assertEquals("NEW YORK", ExecutionRiskEngine.utcSessionLabel(epoch(18)))
        assertEquals("LATE / ROLLOVER", ExecutionRiskEngine.utcSessionLabel(epoch(22)))
    }
}
