package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSignalIntegrityPolicyTest {
    // Align the deterministic fixture clock to all required intraday timeframe boundaries.
    private val now = (1_900_000_000L / 14_400L) * 14_400L
    private val m5DecisionTime = now
    private val m5Open = now - MarketTimeframe.M5.intervalSeconds

    private fun makeQuote(
        ageSeconds: Long? = 5L,
        isFresh: Boolean = true,
        providerStatus: String = "fresh",
        price: Double = 2_350.0
    ) = SpotQuote(
        priceUsdPerTroyOunce = price,
        asOf = "2026-12-13T00:00:00Z",
        ageSeconds = ageSeconds,
        isFresh = isFresh,
        providerStatus = providerStatus,
        source = "test public feed",
        fetchedAtEpochSeconds = now
    )

    private fun quality(
        code: String,
        ageIntervals: Long = 1L,
        anomaly: CandleAnomaly? = null,
        hasMinimumHistory: Boolean = true
    ): CandleDataQuality {
        val timeframe = MarketTimeframe.fromCode(code)!!
        val completed = now - timeframe.intervalSeconds * ageIntervals
        return CandleDataQuality(
            timeframe = code,
            sourceCandlesReceived = 200,
            validSourceCandles = 200,
            rejectedSourceCandles = 0,
            duplicateSourceCandles = 0,
            analysisCandles = 200,
            potentialMissingCandles = 0,
            lastCandleAgeSeconds = timeframe.intervalSeconds * ageIntervals,
            freshness = CandleFreshness.RECENT,
            hasMinimumHistory = hasMinimumHistory,
            warnings = emptyList(),
            measuredAtEpochSeconds = now,
            lastCandleTimestampSeconds = completed,
            lastCompletedCandleTimestampSeconds = completed,
            latestCandleAnomaly = anomaly
        )
    }

    private fun qualities() = MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES
        .associateWith { code -> quality(code) }

    private fun row(code: String) = TimeframeConfluenceRow(
        timeframe = code,
        role = code,
        weight = 1.0,
        structureBias = StructureBias.BULLISH,
        priceActionTrend = "Bullish",
        latestEventLabel = "BOS Bullish",
        activeBullishZones = 1,
        activeBearishZones = 0,
        latestSweepLabel = "Sell-side sweep",
        confirmedCandleCount = 50,
        dataFreshness = CandleFreshness.RECENT,
        normalizedScore = 0.8,
        direction = ConfluenceBias.BULLISH,
        isReady = true,
        lastCompletedCandleTimestampSeconds = now - MarketTimeframe.fromCode(code)!!.intervalSeconds
    )

    private fun makeConfluence(
        conflict: Boolean = false,
        bias: ConfluenceBias = ConfluenceBias.BULLISH
    ): MultiTimeframeConfluenceSnapshot {
        val rows = MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.map(::row)
        val fullyAligned = !conflict && bias != ConfluenceBias.NEUTRAL &&
            rows.all { it.isReady && it.dataFreshness == CandleFreshness.RECENT && it.direction == bias }
        val hierarchy = MultiTimeframeHierarchySnapshot(
            macroBias = if (fullyAligned) bias else ConfluenceBias.NEUTRAL,
            confirmationBias = if (fullyAligned) bias else ConfluenceBias.NEUTRAL,
            setupBias = if (fullyAligned) bias else ConfluenceBias.NEUTRAL,
            alignmentStatus = when {
                conflict -> MultiTimeframeAlignmentStatus.CONFLICTED
                fullyAligned -> MultiTimeframeAlignmentStatus.CONFIRMED
                else -> MultiTimeframeAlignmentStatus.UNCONFIRMED
            },
            conflictTypes = if (conflict) listOf(MultiTimeframeConflictType.WEIGHTED_DIVERGENCE) else emptyList(),
            conflictTimeframes = if (conflict) rows.map { it.timeframe } else emptyList(),
            isFullyAligned = fullyAligned,
            detail = if (fullyAligned) "Test hierarchy aligned." else "Test hierarchy is not fully aligned."
        )
        return MultiTimeframeConfluenceSnapshot(
            rows = rows,
            bias = bias,
            agreementPercent = 80,
            bullishTimeframeCount = if (bias == ConfluenceBias.BULLISH) 5 else 0,
            bearishTimeframeCount = if (bias == ConfluenceBias.BEARISH) 5 else 0,
            readyTimeframeCount = 5,
            requiredTimeframeCount = 5,
            conflictDetected = conflict,
            isReady = true,
            message = "Test confluence",
            warning = "Test only",
            hierarchy = hierarchy
        )
    }

    private fun makeSignal(
        side: QualifiedSignalSide = QualifiedSignalSide.BUY,
        asOf: Long? = m5DecisionTime,
        riskValid: Boolean = true
    ) = QualifiedSignalSnapshot(
        side = side,
        candidateSide = side,
        scorePercent = 80,
        components = emptyList(),
        entryPrice = if (riskValid) 2_350.0 else null,
        stopLoss = if (riskValid) 2_345.0 else null,
        takeProfit = if (riskValid) 2_360.0 else null,
        riskReward = if (riskValid) 2.0 else null,
        targetMethod = if (riskValid) "2R structural target" else null,
        asOfEpochSeconds = asOf,
        reason = "Test qualified setup",
        warning = "Paper research only",
        riskPlanValidation = RiskPlanValidationSnapshot(
            status = if (riskValid) RiskPlanValidationStatus.VALID else RiskPlanValidationStatus.INVALID,
            riskDistance = if (riskValid) 5.0 else null,
            rewardDistance = if (riskValid) 10.0 else null,
            calculatedRiskReward = if (riskValid) 2.0 else null,
            detail = if (riskValid) "Valid test risk plan" else "Invalid test risk plan"
        )
    )

    private fun assess(
        signal: QualifiedSignalSnapshot = makeSignal(),
        quote: SpotQuote? = makeQuote(),
        quality: Map<String, CandleDataQuality> = qualities(),
        confluence: MultiTimeframeConfluenceSnapshot = makeConfluence()
    ) = LiveSignalIntegrityPolicy.assess(
        signal = signal,
        quote = quote,
        qualityByTimeframe = quality,
        confluence = confluence,
        nowEpochSeconds = now
    )

    @Test
    fun completeRecentSpotAndCoreTimeframeEvidencePasses() {
        val result = assess()

        assertEquals(LiveSignalIntegrityStatus.PASS, result.status)
        assertTrue(result.isValid)
        assertTrue(result.reasons.isEmpty())
    }

    @Test
    fun missingSpotQuoteBlocksDirectionalSignal() {
        val result = assess(quote = null)

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("spot quote is unavailable"))
    }

    @Test
    fun expiredSpotQuoteBlocksDirectionalSignalEvenWhenM5IsRecent() {
        val result = assess(quote = makeQuote(ageSeconds = 91L))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("spot quote is stale"))
    }

    @Test
    fun providerMustExplicitlyMarkSpotQuoteFresh() {
        val result = assess(quote = makeQuote(providerStatus = "unknown"))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("not marked"))
    }

    @Test
    fun invalidSpotPriceBlocksDirectionalSignal() {
        val result = assess(quote = makeQuote(price = Double.NaN))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("invalid price"))
    }

    @Test
    fun missingRequiredTimeframeQualityBlocksSignal() {
        val result = assess(quality = qualities() - "H1")

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("H1 feed-quality evidence is unavailable"))
    }

    @Test
    fun delayedHigherTimeframeBlocksSignalEvenWhenM5RemainsRecent() {
        val delayed = qualities() + ("H4" to quality("H4", ageIntervals = 5L))
        val result = assess(quality = delayed)

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("H4 completed-candle data is delayed"))
    }

    @Test
    fun latestCompletedCandleAnomalyBlocksSignal() {
        val anomaly = CandleAnomaly(
            timestampSeconds = m5Open,
            type = CandleAnomalyType.EXTREME_RANGE,
            observedMultiple = 20.0,
            description = "Test anomaly",
            severity = CandleAnomalySeverity.HIGH,
            timeframe = "M5",
            observedValue = 10.0,
            baselineMedian = 0.5,
            thresholdValue = 4.0,
            baselineSampleCount = 20,
            previousClose = 2_349.0,
            candle = PriceCandle(m5Open, 2_350.0, 2_360.0, 2_349.0, 2_359.0, 10.0)
        )
        val result = assess(quality = qualities() + ("M5" to quality("M5", anomaly = anomaly)))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("M5 latest completed candle is flagged"))
    }

    @Test
    fun signalMustReferenceTheLatestValidatedM5CompletedCandle() {
        val result = assess(signal = makeSignal(asOf = m5DecisionTime - 300L))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("different M5 completed candle"))
    }

    @Test
    fun multiTimeframeConflictBlocksDirectionalSignal() {
        val result = assess(confluence = makeConfluence(conflict = true))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("directional conflict"))
    }

    @Test
    fun oppositeActionableBiasBlocksDirectionalSignal() {
        val result = assess(confluence = makeConfluence(bias = ConfluenceBias.BEARISH))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("bias no longer matches"))
    }

    @Test
    fun invalidRiskPlanBlocksDirectionalSignal() {
        val result = assess(signal = makeSignal(riskValid = false))

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("risk plan is not independently valid"))
    }

    @Test
    fun waitDoesNotTriggerDirectionalIntegrityFailure() {
        val result = assess(
            signal = makeSignal(side = QualifiedSignalSide.WAIT, riskValid = false),
            quote = null,
            quality = emptyMap(),
            confluence = makeConfluence(bias = ConfluenceBias.NEUTRAL)
        )

        assertEquals(LiveSignalIntegrityStatus.NOT_APPLICABLE, result.status)
        assertTrue(result.isValid)
    }

    @Test
    fun newlyCompletedRawM5BarInvalidatesOlderConfluenceEvidence() {
        val oldDecisionTime = m5DecisionTime - MarketTimeframe.M5.intervalSeconds
        val newerRawM5 = quality("M5").copy(
            lastCandleTimestampSeconds = m5Open,
            lastCompletedCandleTimestampSeconds = oldDecisionTime - MarketTimeframe.M5.intervalSeconds
        )
        val baseConfluence = makeConfluence()
        val olderM5Confluence = baseConfluence.copy(
            rows = baseConfluence.rows.map { row ->
                if (row.timeframe == "M5") {
                    row.copy(lastCompletedCandleTimestampSeconds = oldDecisionTime - MarketTimeframe.M5.intervalSeconds)
                } else row
            }
        )

        val result = assess(
            signal = makeSignal(asOf = oldDecisionTime),
            quality = qualities() + ("M5" to newerRawM5),
            confluence = olderM5Confluence
        )

        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("newly completed candle"))
    }



    @Test fun closeTimestampPassesAndOpenTimestampCannotMasqueradeAsClose() {
        assertTrue(assess(signal = makeSignal(asOf = m5Open + 300)).isValid)
        assertFalse(assess(signal = makeSignal(asOf = m5Open)).isValid)
    }

    @Test
    fun misalignedM5CompletedCandleBlocksDirectionalSignal() {
        val misaligned = m5Open - 1L
        val badQuality = quality("M5").copy(
            lastCandleTimestampSeconds = misaligned,
            lastCompletedCandleTimestampSeconds = misaligned
        )
        val base = makeConfluence()
        val badConfluence = base.copy(
            rows = base.rows.map { row ->
                if (row.timeframe == "M5") row.copy(lastCompletedCandleTimestampSeconds = misaligned) else row
            }
        )
        val result = assess(
            signal = makeSignal(asOf = misaligned + MarketTimeframe.M5.intervalSeconds),
            quality = qualities() + ("M5" to badQuality),
            confluence = badConfluence
        )
        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("M5 completed-candle timestamp is not aligned"))
    }

    @Test
    fun misalignedHigherTimeframeCompletedCandleBlocksDirectionalSignal() {
        val timeframe = MarketTimeframe.H1
        val misaligned = now - timeframe.intervalSeconds - 1L
        val badQuality = quality("H1").copy(
            lastCandleTimestampSeconds = misaligned,
            lastCompletedCandleTimestampSeconds = misaligned
        )
        val base = makeConfluence()
        val badConfluence = base.copy(
            rows = base.rows.map { row ->
                if (row.timeframe == "H1") row.copy(lastCompletedCandleTimestampSeconds = misaligned) else row
            }
        )
        val result = assess(
            quality = qualities() + ("H1" to badQuality),
            confluence = badConfluence
        )
        assertEquals(LiveSignalIntegrityStatus.BLOCKED, result.status)
        assertTrue(result.detail.contains("H1 completed-candle timestamp is not aligned"))
    }

    @Test fun rawSourceConflictsAreNotLostAfterCandleDeduplication() {
        for (code in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES) {
            val bad = quality(code).copy(recentConflictingDuplicateCandles = 1)
            assertFalse(assess(quality = qualities() + (code to bad)).isValid)
            assertEquals(CandleFreshness.NO_DATA, SignalEvidencePolicy.zoneFreshness(bad, code, now))
            assertEquals(CandleFreshness.RECENT, SignalEvidencePolicy.zoneFreshness(quality(code), code, now))
        }
    }
}
