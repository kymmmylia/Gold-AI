package com.goldai.mobile

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketIntelligencePolicyTest {
    private val now = Instant.parse("2026-12-14T12:00:00Z").epochSecond

    private fun session(state: MarketSessionState = MarketSessionState.SESSION_POSSIBLY_OPEN) =
        MarketSessionSnapshot(state, now, "Estimated UTC session context.")

    private fun quote(fresh: Boolean = true) = SpotQuote(
        priceUsdPerTroyOunce = 2_000.0,
        asOf = Instant.ofEpochSecond(now - 5L).toString(),
        ageSeconds = 5L,
        isFresh = fresh,
        providerStatus = if (fresh) "fresh" else "delayed",
        source = "XAUS public spot",
        fetchedAtEpochSeconds = now
    )

    private fun consistency(status: SpotOhlcConsistencyStatus = SpotOhlcConsistencyStatus.CONSISTENT) =
        SpotOhlcConsistencySnapshot(status = status, message = "Spot and M5 reference prices reviewed.")

    private fun regime(value: MarketRegime = MarketRegime.TRENDING) = MarketRegimeSnapshot(
        regime = value,
        bias = ConfluenceBias.BULLISH,
        sampleSize = 120,
        reason = "Deterministic M5 regime test."
    )

    private fun confluence(
        ready: Boolean = true,
        conflict: Boolean = false,
        bias: ConfluenceBias = ConfluenceBias.BULLISH,
        alignment: MultiTimeframeAlignmentStatus = if (conflict) MultiTimeframeAlignmentStatus.CONFLICTED else MultiTimeframeAlignmentStatus.CONFIRMED
    ): MultiTimeframeConfluenceSnapshot {
        val rows = if (!ready) emptyList() else MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.map { code ->
            TimeframeConfluenceRow(
                timeframe = code,
                role = "test",
                weight = 1.0,
                structureBias = when (bias) {
                    ConfluenceBias.BULLISH -> StructureBias.BULLISH
                    ConfluenceBias.BEARISH -> StructureBias.BEARISH
                    ConfluenceBias.NEUTRAL -> StructureBias.NEUTRAL
                },
                priceActionTrend = "test",
                latestEventLabel = "test",
                activeBullishZones = 0,
                activeBearishZones = 0,
                latestSweepLabel = "none",
                confirmedCandleCount = 100,
                dataFreshness = CandleFreshness.RECENT,
                normalizedScore = if (bias == ConfluenceBias.NEUTRAL) 0.0 else 1.0,
                direction = bias,
                isReady = true,
                lastCompletedCandleTimestampSeconds = now - 300L
            )
        }
        val hierarchy = MultiTimeframeHierarchySnapshot(
            macroBias = bias,
            confirmationBias = bias,
            setupBias = bias,
            alignmentStatus = if (!ready) MultiTimeframeAlignmentStatus.UNAVAILABLE else alignment,
            isFullyAligned = ready && !conflict && alignment == MultiTimeframeAlignmentStatus.CONFIRMED,
            detail = if (conflict) "The timeframe hierarchy is conflicted." else "The timeframe hierarchy was reviewed."
        )
        return MultiTimeframeConfluenceSnapshot(
            rows = rows,
            bias = bias,
            agreementPercent = if (bias == ConfluenceBias.NEUTRAL) 0 else 90,
            bullishTimeframeCount = if (bias == ConfluenceBias.BULLISH) 5 else 0,
            bearishTimeframeCount = if (bias == ConfluenceBias.BEARISH) 5 else 0,
            readyTimeframeCount = rows.size,
            requiredTimeframeCount = 5,
            conflictDetected = conflict,
            isReady = ready,
            message = if (ready) "All required timeframes are present." else "Required timeframes are incomplete.",
            warning = "Test only.",
            hierarchy = hierarchy
        )
    }

    private fun waitSignal(candidate: QualifiedSignalSide? = QualifiedSignalSide.BUY) =
        QualifiedSignalSnapshot(
            side = QualifiedSignalSide.WAIT,
            candidateSide = candidate,
            scorePercent = 70,
            components = emptyList(),
            entryPrice = null,
            stopLoss = null,
            takeProfit = null,
            riskReward = null,
            targetMethod = null,
            asOfEpochSeconds = now,
            reason = "The existing qualification threshold was not met.",
            warning = "Test only."
        )

    private fun assess(
        quote: SpotQuote? = quote(),
        freshness: CandleFreshness = CandleFreshness.RECENT,
        marketSession: MarketSessionSnapshot = session(),
        price: SpotOhlcConsistencySnapshot = consistency(),
        mtf: MultiTimeframeConfluenceSnapshot = confluence(),
        marketRegime: MarketRegimeSnapshot = regime(),
        signal: QualifiedSignalSnapshot = waitSignal()
    ) = MarketIntelligencePolicy.assess(
        quote = quote,
        nowEpochSeconds = now,
        m5Freshness = freshness,
        session = marketSession,
        priceConsistency = price,
        confluence = mtf,
        regime = marketRegime,
        signal = signal
    )

    @Test
    fun trendingContextDoesNotTurnAProvisionalBuyIntoAQualifiedSignal() {
        val result = assess()
        assertEquals(MarketIntelligenceStatus.TRENDING_CONTEXT, result.status)
        assertTrue(result.headline.contains("NO QUALIFIED ENTRY"))
        assertEquals("WAIT", result.metrics.last().value)
        assertTrue(result.primaryReason.contains("qualification threshold"))
    }

    @Test
    fun estimatedSessionBreakTakesPriorityOverFreshSpotAndCandles() {
        val result = assess(marketSession = session(MarketSessionState.WEEKEND_CLOSED))
        assertEquals(MarketIntelligenceStatus.SESSION_CONTEXT, result.status)
        assertTrue(result.summary.contains("only an estimate"))
    }

    @Test
    fun staleSpotBlocksMarketContext() {
        val result = assess(quote = quote(fresh = false))
        assertEquals(MarketIntelligenceStatus.DATA_REVIEW, result.status)
        assertEquals("BLOCKED", result.metrics[1].status.name)
    }

    @Test
    fun staleM5DataBlocksEvenWhenSpotQuoteIsRecent() {
        val result = assess(freshness = CandleFreshness.STALE)
        assertEquals(MarketIntelligenceStatus.DATA_REVIEW, result.status)
        assertEquals("STALE", result.metrics[2].value)
    }

    @Test
    fun divergentSpotAndM5ReferencePricesTakePriorityOverRegime() {
        val result = assess(price = consistency(SpotOhlcConsistencyStatus.DIVERGENT))
        assertEquals(MarketIntelligenceStatus.PRICE_DIVERGENCE, result.status)
        assertTrue(result.primaryReason.contains("reviewed"))
    }

    @Test
    fun timeframeConflictBlocksDirectionalContext() {
        val result = assess(mtf = confluence(conflict = true))
        assertEquals(MarketIntelligenceStatus.MTF_CONFLICT, result.status)
    }

    @Test
    fun missingRequiredTimeframesAreReportedAsIncomplete() {
        val result = assess(mtf = confluence(ready = false))
        assertEquals(MarketIntelligenceStatus.MTF_INCOMPLETE, result.status)
    }

    @Test
    fun highVolatilityIsPresentedAsContextNotAsASignal() {
        val result = assess(marketRegime = regime(MarketRegime.HIGH_VOLATILITY))
        assertEquals(MarketIntelligenceStatus.HIGH_VOLATILITY, result.status)
        assertTrue(result.headline.contains("WAIT"))
        assertEquals("WAIT", result.metrics.last().value)
    }

    @Test
    fun inconsistentDirectionalRiskPlanCannotBeSummarizedAsQualified() {
        val invalidBuy = waitSignal().copy(
            side = QualifiedSignalSide.BUY,
            candidateSide = QualifiedSignalSide.BUY,
            scorePercent = 90,
            entryPrice = 2_000.0,
            stopLoss = 1_999.9,
            takeProfit = 2_000.1,
            riskReward = 1.0,
            targetMethod = "test"
        )
        val result = assess(signal = invalidBuy)
        assertEquals(MarketIntelligenceStatus.SIGNAL_GUARD, result.status)
        assertEquals("WAIT", result.metrics.last().value)
    }

    @Test
    fun onlyAnExistingConsistentDirectionalDecisionCanShowQualifiedSetup() {
        val validBuy = waitSignal().copy(
            side = QualifiedSignalSide.BUY,
            candidateSide = QualifiedSignalSide.BUY,
            scorePercent = 90,
            entryPrice = 2_000.0,
            stopLoss = 1_990.0,
            takeProfit = 2_020.0,
            riskReward = 2.0,
            targetMethod = "2R",
            reason = "Existing signal gates passed."
        )
        val result = assess(signal = validBuy)
        assertEquals(MarketIntelligenceStatus.QUALIFIED_SETUP, result.status)
        assertEquals("BUY", result.metrics.last().value)
        assertFalse(result.primaryReason.isBlank())
    }
}
