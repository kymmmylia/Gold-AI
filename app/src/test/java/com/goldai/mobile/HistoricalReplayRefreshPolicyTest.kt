package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HistoricalReplayRefreshPolicyTest {
    private val candles = mapOf(
        "M5" to listOf(
            PriceCandle(
                timestampSeconds = 300L,
                open = 2_700.0,
                high = 2_705.0,
                low = 2_698.0,
                close = 2_703.0,
                volume = 120.0
            )
        )
    )

    private val costProfile = ExecutionCostProfile(
        costFilterEnabled = true,
        spreadUsdPerOunce = 0.30,
        slippagePerSideUsd = 0.10,
        newsFilterEnabled = false
    )

    private fun key(
        candleData: Map<String, List<PriceCandle>> = candles,
        profile: ExecutionCostProfile = costProfile,
        now: Long = 601L
    ) = HistoricalReplayRefreshPolicy.createKey(candleData, profile, now)

    @Test
    fun unchangedReplayInputsWithinOneM5BucketKeepTheSameKey() {
        assertEquals(key(now = 601L), key(now = 899L))
    }

    @Test
    fun newsFilterOnlyChangesDoNotInvalidateHistoricalReplay() {
        val withNewsFilter = costProfile.copy(newsFilterEnabled = true)
        assertEquals(key(profile = costProfile), key(profile = withNewsFilter))
    }

    @Test
    fun changingCandleDataInvalidatesHistoricalReplay() {
        val changedCandles = mapOf(
            "M5" to listOf(candles.getValue("M5").single().copy(close = 2_704.0))
        )
        assertNotEquals(key(), key(candleData = changedCandles))
    }

    @Test
    fun changingRelevantExecutionCostsInvalidatesHistoricalReplay() {
        val changedCosts = costProfile.copy(spreadUsdPerOunce = 0.45)
        assertNotEquals(key(), key(profile = changedCosts))
    }

    @Test
    fun changingCostsWhileTheCostFilterIsDisabledDoesNotInvalidateReplay() {
        val disabledA = ExecutionCostProfile(
            costFilterEnabled = false,
            spreadUsdPerOunce = 0.20,
            slippagePerSideUsd = 0.05
        )
        val disabledB = ExecutionCostProfile(
            costFilterEnabled = false,
            spreadUsdPerOunce = 1.20,
            slippagePerSideUsd = 0.75
        )
        assertEquals(key(profile = disabledA), key(profile = disabledB))
    }

    @Test
    fun aNewCompletedM5BucketInvalidatesHistoricalReplay() {
        assertNotEquals(key(now = 899L), key(now = 900L))
    }
}
