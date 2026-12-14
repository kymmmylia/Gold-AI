package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTimeframeConfluenceEngineTest {
    private val now = 1_700_000_000L

    private fun candles(timeframeCode: String, bullish: Boolean, count: Int = 60): List<PriceCandle> {
        val interval = MarketTimeframe.fromCode(timeframeCode)!!.intervalSeconds
        return (0 until count).map { index ->
            val direction = if (bullish) 1.0 else -1.0
            val wave = when (index % 8) {
                0 -> 0.0
                1 -> 0.8
                2 -> 1.4
                3 -> 0.8
                4 -> 0.0
                5 -> -0.8
                6 -> -1.4
                else -> -0.8
            }
            val base = (if (bullish) 2_300.0 else 2_600.0) + direction * index * 0.3 + wave
            val open = base
            val close = base + direction * 0.15
            PriceCandle(
                timestampSeconds = now - (count - index) * interval,
                open = open,
                high = maxOf(open, close) + 0.2,
                low = minOf(open, close) - 0.2,
                close = close,
                volume = 10.0
            )
        }
    }

    private fun market(bullishTimeframes: Set<String>): Map<String, List<PriceCandle>> =
        listOf("H4", "H1", "M30", "M15", "M5", "M1").associateWith { code ->
            candles(code, code in bullishTimeframes)
        }

    private fun nowFor(market: Map<String, List<PriceCandle>>): Long = now

    @Test
    fun alignsBullishWhenAllRequiredTimeframesAreBullish() {
        val data = market(setOf("H4", "H1", "M30", "M15", "M5", "M1"))
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertTrue(result.isReady)
        assertEquals(ConfluenceBias.BULLISH, result.bias)
        assertEquals(100, result.agreementPercent)
        assertFalse(result.conflictDetected)
        assertEquals(MultiTimeframeAlignmentStatus.CONFIRMED, result.hierarchy.alignmentStatus)
        assertTrue(result.hierarchy.isFullyAligned)
        assertEquals(ConfluenceBias.BULLISH, result.hierarchy.macroBias)
        assertEquals(ConfluenceBias.BULLISH, result.hierarchy.confirmationBias)
        assertEquals(ConfluenceBias.BULLISH, result.hierarchy.setupBias)
    }

    @Test
    fun alignsBearishWhenAllRequiredTimeframesAreBearish() {
        val data = market(emptySet())
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertTrue(result.isReady)
        assertEquals(ConfluenceBias.BEARISH, result.bias)
        assertEquals(100, result.agreementPercent)
        assertFalse(result.conflictDetected)
        assertEquals(MultiTimeframeAlignmentStatus.CONFIRMED, result.hierarchy.alignmentStatus)
        assertTrue(result.hierarchy.isFullyAligned)
        assertEquals(ConfluenceBias.BEARISH, result.actionableBias)
    }

    @Test
    fun flagsConflictingBullishAndBearishTimeframeEvidence() {
        val data = market(setOf("H4", "H1", "M30"))
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertTrue(result.isReady)
        assertTrue(result.conflictDetected)
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
        assertTrue(result.message.contains("conflict", ignoreCase = true))
    }

    @Test
    fun requiresAllFiveCoreTimeframesButDoesNotRequireM1() {
        val data = market(setOf("H4", "H1", "M30", "M15", "M5")) - "M1"
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertTrue(result.isReady)
        assertEquals(5, result.readyTimeframeCount)
        assertEquals(0, result.missingRequiredTimeframes.size)
    }

    @Test
    fun reportsMissingCoreTimeframeWithoutInventingDirection() {
        val data = market(setOf("H4", "H1", "M30", "M15", "M5")) - "H4"
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertFalse(result.isReady)
        assertTrue(result.missingRequiredTimeframes.contains("H4"))
        assertTrue(result.message.contains("H4"))
    }

    @Test
    fun ignoresStillFormingLatestCandleInEachTimeframe() {
        val data = market(setOf("H4", "H1", "M30", "M15", "M5", "M1")).toMutableMap()
        val m5 = data.getValue("M5")
        data["M5"] = m5.dropLast(1) + m5.last().copy(timestampSeconds = m5.last().timestampSeconds + 1_000L)
        val now = nowFor(market(setOf("H4", "H1", "M30", "M15", "M5", "M1")))
        val result = MultiTimeframeConfluenceEngine.analyze(data, now)
        val m5Row = result.rows.first { it.timeframe == "M5" }

        assertEquals(m5.size - 1, m5Row.confirmedCandleCount)
    }

    @Test
    fun returnsAllSixTimeframeRolesInDeterministicOrder() {
        val data = market(setOf("H4", "H1", "M30", "M15", "M5", "M1"))
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertEquals(listOf("H4", "H1", "M30", "M15", "M5", "M1"), result.rows.map { it.timeframe })
        assertEquals("Macro context", result.rows.first().role)
        assertEquals("Entry refinement", result.rows.last().role)
    }
    @Test
    fun recentFormingBarsCannotMakeStaleCompletedCoreTimeframesReady() {
        val source = market(setOf("H4", "H1", "M30", "M15", "M5", "M1"))
        val withRecentFormingBars = source.mapValues { (code, original) ->
            val timeframe = MarketTimeframe.fromCode(code)!!
            val oldBars = original.map {
                it.copy(timestampSeconds = it.timestampSeconds - timeframe.recentAfterSeconds * 4L)
            }
            val last = oldBars.last()
            val formingBar = last.copy(
                timestampSeconds = now - timeframe.intervalSeconds / 2L
            )
            oldBars + formingBar
        }

        val result = MultiTimeframeConfluenceEngine.analyze(withRecentFormingBars, now)
        val coreRows = result.rows.filter {
            it.timeframe in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES
        }

        assertEquals(5, coreRows.size)
        assertTrue(coreRows.all { it.dataFreshness == CandleFreshness.STALE })
        assertTrue(coreRows.none { it.isReady })
        assertFalse(result.isReady)
        assertTrue(result.message.contains("Waiting for completed"))
    }

    @Test
    fun partialCoreContextCannotPublishActionableBiasOrAuthoritativeConflict() {
        val data = market(setOf("H4", "H1", "M30")) - "H4"
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertFalse(result.isReady)
        assertFalse(result.conflictDetected)
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
        assertTrue(result.message.contains("H4"))
    }

    @Test
    fun delayedCoreContextCannotPublishActionableBias() {
        val data = market(setOf("H4", "H1", "M30", "M15", "M5", "M1")).toMutableMap()
        val h4 = data.getValue("H4")
        val delay = MarketTimeframe.H4.recentAfterSeconds * 2L
        data["H4"] = h4.map { it.copy(timestampSeconds = it.timestampSeconds - delay) }

        val result = MultiTimeframeConfluenceEngine.analyze(data, now)
        val h4Row = result.rows.first { it.timeframe == "H4" }

        assertTrue(result.isReady)
        assertEquals(CandleFreshness.DELAYED, h4Row.dataFreshness)
        assertFalse(result.hasRecentCoreData)
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
    }


    @Test
    fun recentMissingCoreCandleBlocksMtfReadinessAndActionableBias() {
        val source = market(setOf("H4", "H1", "M30", "M15", "M5", "M1"))
        val m5 = source.getValue("M5")
        val withRecentGap = source + (
            "M5" to m5.filterIndexed { index, _ -> index != m5.lastIndex - 1 }
        )

        val result = MultiTimeframeConfluenceEngine.analyze(withRecentGap, now)
        val m5Row = result.rows.single { it.timeframe == "M5" }

        assertEquals(1, m5Row.feedIntegrity?.recentMissingCandles)
        assertEquals(CandleFeedIntegrityStatus.RECENT_GAP, m5Row.feedIntegrity?.status)
        assertFalse(m5Row.isReady)
        assertFalse(result.isReady)
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
        assertTrue(result.message.contains("M5"))
        assertTrue(result.message.contains("missing candle"))
    }

    @Test
    fun oldHistoricalGapDoesNotBlockOtherwiseCleanRecentCoreWindow() {
        val source = market(setOf("H4", "H1", "M30", "M15", "M5", "M1"))
        val m5 = source.getValue("M5")
        val withHistoricalGap = source + (
            "M5" to m5.filterIndexed { index, _ -> index != 10 }
        )

        val result = MultiTimeframeConfluenceEngine.analyze(withHistoricalGap, now)
        val m5Row = result.rows.single { it.timeframe == "M5" }

        assertEquals(CandleFeedIntegrityStatus.CLEAN, m5Row.feedIntegrity?.status)
        assertTrue(m5Row.isReady)
        assertTrue(result.isReady)
        assertEquals(ConfluenceBias.BULLISH, result.actionableBias)
    }

    @Test
    fun conflictingDuplicateRecentCoreCandleBlocksMtfReadiness() {
        val source = market(setOf("H4", "H1", "M30", "M15", "M5", "M1"))
        val m5 = source.getValue("M5")
        val latest = m5.last()
        val conflicting = latest.copy(
            high = latest.high + 0.20,
            close = latest.close + 0.10
        )
        val withConflict = source + ("M5" to (m5 + conflicting))

        val result = MultiTimeframeConfluenceEngine.analyze(withConflict, now)
        val m5Row = result.rows.single { it.timeframe == "M5" }

        assertEquals(
            CandleFeedIntegrityStatus.CONFLICTING_DUPLICATE,
            m5Row.feedIntegrity?.status
        )
        assertFalse(m5Row.isReady)
        assertFalse(result.isReady)
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
        assertTrue(result.message.contains("conflicting duplicate"))
    }


    @Test
    fun h4H1MacroSplitInvalidatesOtherwiseBullishWeightedConsensus() {
        val data = market(setOf("H4", "M30", "M15", "M5"))
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertEquals(ConfluenceBias.BULLISH, result.bias)
        assertTrue(result.conflictDetected)
        assertTrue(result.hierarchy.conflictTypes.contains(MultiTimeframeConflictType.MACRO_SPLIT))
        assertEquals(MultiTimeframeAlignmentStatus.CONFLICTED, result.hierarchy.alignmentStatus)
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
        assertTrue(result.message.contains("H4/H1 macro split"))
    }

    @Test
    fun m30M15ConfirmationSplitInvalidatesOtherwiseBullishWeightedConsensus() {
        val data = market(setOf("H4", "H1", "M30", "M5"))
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertEquals(ConfluenceBias.BULLISH, result.bias)
        assertTrue(result.conflictDetected)
        assertTrue(result.hierarchy.conflictTypes.contains(MultiTimeframeConflictType.CONFIRMATION_SPLIT))
        assertEquals(MultiTimeframeAlignmentStatus.CONFLICTED, result.hierarchy.alignmentStatus)
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
        assertTrue(result.message.contains("M30/M15 confirmation split"))
    }

    @Test
    fun m5CountertrendSetupInvalidatesOtherwiseBullishMacroAndConfirmation() {
        val data = market(setOf("H4", "H1", "M30", "M15"))
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertEquals(ConfluenceBias.BULLISH, result.bias)
        assertTrue(result.conflictDetected)
        assertTrue(result.hierarchy.conflictTypes.contains(MultiTimeframeConflictType.SETUP_COUNTERTREND))
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
        assertTrue(result.message.contains("M5 setup opposes"))
    }

    @Test
    fun optionalM1CannotResolveAnOpposingRequiredM5Setup() {
        val data = market(setOf("H4", "H1", "M30", "M15", "M1"))
        val result = MultiTimeframeConfluenceEngine.analyze(data, nowFor(data))

        assertTrue(result.conflictDetected)
        assertTrue(result.hierarchy.conflictTypes.contains(MultiTimeframeConflictType.SETUP_COUNTERTREND))
        assertEquals(ConfluenceBias.NEUTRAL, result.actionableBias)
    }

    @Test
    fun partialAndDelayedCoreDataCannotPublishHierarchyConfirmation() {
        val partial = market(setOf("H4", "H1", "M30", "M15", "M5")) - "H4"
        val partialResult = MultiTimeframeConfluenceEngine.analyze(partial, nowFor(partial))
        assertEquals(MultiTimeframeAlignmentStatus.UNAVAILABLE, partialResult.hierarchy.alignmentStatus)
        assertFalse(partialResult.hierarchy.isFullyAligned)

        val delayed = market(setOf("H4", "H1", "M30", "M15", "M5")).toMutableMap()
        delayed["H4"] = delayed.getValue("H4").map {
            it.copy(timestampSeconds = it.timestampSeconds - MarketTimeframe.H4.recentAfterSeconds * 2L)
        }
        val delayedResult = MultiTimeframeConfluenceEngine.analyze(delayed, now)
        assertEquals(MultiTimeframeAlignmentStatus.UNAVAILABLE, delayedResult.hierarchy.alignmentStatus)
        assertFalse(delayedResult.hierarchy.isFullyAligned)
        assertEquals(ConfluenceBias.NEUTRAL, delayedResult.actionableBias)
    }

}
