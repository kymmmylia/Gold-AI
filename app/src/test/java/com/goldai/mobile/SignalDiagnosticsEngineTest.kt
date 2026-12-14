package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalDiagnosticsEngineTest {
    private fun row(
        timeframe: String,
        direction: ConfluenceBias = ConfluenceBias.BULLISH,
        freshness: CandleFreshness = CandleFreshness.RECENT,
        ready: Boolean = true
    ) = TimeframeConfluenceRow(
        timeframe = timeframe,
        role = when (timeframe) {
            "H4" -> "Macro context"
            "H1" -> "Primary context"
            "M30", "M15" -> "Confirmation"
            "M5" -> "Setup context"
            else -> "Entry refinement"
        },
        weight = 1.0,
        structureBias = when (direction) {
            ConfluenceBias.BULLISH -> StructureBias.BULLISH
            ConfluenceBias.BEARISH -> StructureBias.BEARISH
            ConfluenceBias.NEUTRAL -> StructureBias.NEUTRAL
        },
        priceActionTrend = direction.label,
        latestEventLabel = "BOS ${direction.label}",
        activeBullishZones = 1,
        activeBearishZones = 0,
        latestSweepLabel = "Sell-side sweep",
        confirmedCandleCount = 60,
        dataFreshness = freshness,
        normalizedScore = if (direction == ConfluenceBias.BULLISH) 0.8 else if (direction == ConfluenceBias.BEARISH) -0.8 else 0.0,
        direction = direction,
        isReady = ready
    )

    private fun confluence(
        rows: List<TimeframeConfluenceRow> = listOf("H4", "H1", "M30", "M15", "M5", "M1").map { row(it) },
        conflict: Boolean = false,
        ready: Boolean = true,
        agreement: Int = 100
    ) = run {
        val coreRows = rows.filter { it.timeframe in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES }
        val commonDirection = coreRows.firstOrNull()?.direction ?: ConfluenceBias.NEUTRAL
        val fullyAligned = ready && !conflict && coreRows.size == 5 &&
            commonDirection != ConfluenceBias.NEUTRAL &&
            coreRows.all { it.isReady && it.dataFreshness == CandleFreshness.RECENT && it.direction == commonDirection }
        val hierarchy = MultiTimeframeHierarchySnapshot(
            macroBias = if (fullyAligned) commonDirection else ConfluenceBias.NEUTRAL,
            confirmationBias = if (fullyAligned) commonDirection else ConfluenceBias.NEUTRAL,
            setupBias = if (fullyAligned) commonDirection else ConfluenceBias.NEUTRAL,
            alignmentStatus = when {
                conflict -> MultiTimeframeAlignmentStatus.CONFLICTED
                !ready -> MultiTimeframeAlignmentStatus.UNAVAILABLE
                fullyAligned -> MultiTimeframeAlignmentStatus.CONFIRMED
                else -> MultiTimeframeAlignmentStatus.UNCONFIRMED
            },
            conflictTypes = if (conflict) listOf(MultiTimeframeConflictType.WEIGHTED_DIVERGENCE) else emptyList(),
            conflictTimeframes = if (conflict) coreRows.map { it.timeframe } else emptyList(),
            isFullyAligned = fullyAligned,
            detail = if (fullyAligned) "Test hierarchy aligned." else "Test hierarchy is not fully aligned."
        )
        MultiTimeframeConfluenceSnapshot(
            rows = rows, bias = ConfluenceBias.BULLISH, agreementPercent = agreement,
            bullishTimeframeCount = rows.count { it.direction == ConfluenceBias.BULLISH && it.isReady },
            bearishTimeframeCount = rows.count { it.direction == ConfluenceBias.BEARISH && it.isReady },
            readyTimeframeCount = rows.count { it.isReady }, requiredTimeframeCount = 5,
            conflictDetected = conflict, isReady = ready, message = "Test confluence message",
            warning = "Test confluence warning", hierarchy = hierarchy
        )
    }

    private fun signal(
        side: QualifiedSignalSide = QualifiedSignalSide.BUY,
        candidate: QualifiedSignalSide? = QualifiedSignalSide.BUY,
        score: Int = 88,
        guardrails: SignalGuardrailSnapshot = SignalGuardrailSnapshot(
            macroAlignment = MacroAlignmentStatus.ALIGNED, midTimeframeConfirmations = 2,
            marketRegime = MarketRegimeSnapshot(regime = MarketRegime.TRENDING, bias = ConfluenceBias.BULLISH)
        ),
        reason: String = "All qualification gates passed.",
        timestamp: Long? = 1_900_000_000L,
        entry: Double? = 2_350.0, stop: Double? = 2_345.0, target: Double? = 2_359.0, rr: Double? = 1.8
    ) = QualifiedSignalSnapshot(
        side = side, candidateSide = candidate, scorePercent = score,
        components = listOf(
            SignalScoreComponent("M5 market structure", 20, 20, "Bullish M5 structure"),
            SignalScoreComponent("Confirmed BOS / CHoCH", 15, 15, "Bullish BOS; age 1 bars"),
            SignalScoreComponent("Displacement", 15, 15, "Bullish; age 1 bars"),
            SignalScoreComponent("Active FVG / order block", 10, 10, "Aligned active zone is near the latest M5 close"),
            SignalScoreComponent("Liquidity sweep", 5, 5, "Sell-side sweep; age 1 bars")
        ),
        entryPrice = if (side == QualifiedSignalSide.WAIT) null else entry,
        stopLoss = if (side == QualifiedSignalSide.WAIT) null else stop,
        takeProfit = if (side == QualifiedSignalSide.WAIT) null else target,
        riskReward = if (side == QualifiedSignalSide.WAIT) null else rr,
        targetMethod = if (side == QualifiedSignalSide.WAIT) null else "Structural target",
        asOfEpochSeconds = timestamp, reason = reason, warning = "Paper research only.", guardrails = guardrails
    )

    @Test fun qualifiedBuyShowsPassingCoreChecksAndRiskPlan() {
        val trace = SignalDiagnosticsEngine.build(signal(), confluence())
        assertEquals(QualifiedSignalSide.BUY, trace.decisionSide)
        assertEquals(SignalDiagnosticStatus.PASS, trace.checks.first { it.code == "core_data" }.status)
        assertEquals(SignalDiagnosticStatus.PASS, trace.checks.first { it.code == "macro_alignment" }.status)
        assertEquals(SignalDiagnosticStatus.PASS, trace.checks.first { it.code == "risk_plan" }.status)
        assertEquals(6, trace.timeframes.size)
        assertEquals(88, trace.scorePercent)
    }

    @Test fun staleCoreTimeframeIsMarkedBlocked() {
        val rows = listOf(row("H4"), row("H1"), row("M30"), row("M15"), row("M5", freshness = CandleFreshness.STALE), row("M1"))
        val trace = SignalDiagnosticsEngine.build(signal(), confluence(rows, ready = false))
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "core_data" }.status)
        assertTrue(trace.checks.first { it.code == "core_data" }.detail.contains("M5"))
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.timeframes.first { it.timeframe == "M5" }.traceStatus)
    }

    @Test fun conflictAndOpposingMacroContextAreVisible() {
        val rows = listOf(row("H4", ConfluenceBias.BEARISH), row("H1"), row("M30"), row("M15"), row("M5"), row("M1"))
        val guards = signal().guardrails.copy(macroAlignment = MacroAlignmentStatus.NOT_ALIGNED)
        val trace = SignalDiagnosticsEngine.build(signal(guardrails = guards), confluence(rows, conflict = true))
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "mtf_conflict" }.status)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "macro_alignment" }.status)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.timeframes.first { it.timeframe == "H4" }.traceStatus)
    }

    @Test fun midTimeframeConfirmationAndAgreementThresholdAreExplicit() {
        val guardrails = signal().guardrails.copy(midTimeframeConfirmations = 1)
        val noConfirm = SignalDiagnosticsEngine.build(signal(guardrails = guardrails), confluence())
        assertEquals(SignalDiagnosticStatus.BLOCKED, noConfirm.checks.first { it.code == "mid_confirmation" }.status)
        assertTrue(noConfirm.checks.first { it.code == "mid_confirmation" }.detail.contains("both M30 and M15"))
        val lowAgreement = SignalDiagnosticsEngine.build(signal(), confluence(agreement = 64))
        assertEquals(SignalDiagnosticStatus.BLOCKED, lowAgreement.checks.first { it.code == "agreement" }.status)
    }

    @Test fun agreementIsNotMarkedPassedBeforeConfluenceIsReady() {
        val trace = SignalDiagnosticsEngine.build(
            signal(),
            confluence(ready = false, agreement = 100)
        )
        val agreement = trace.checks.first { it.code == "agreement" }
        assertEquals(SignalDiagnosticStatus.REVIEW, agreement.status)
        assertTrue(agreement.detail.contains("provisional"))
    }

    @Test fun volatilityAndExtensionGuardrailsAreReported() {
        val guards = signal().guardrails.copy(
            volatilityExpansionRatio = 3.0, volatilityExpansionBlocked = true,
            entryExtensionDistance = 3.0, entryExtensionLimit = 2.0, entryOverextended = true
        )
        val trace = SignalDiagnosticsEngine.build(signal(guardrails = guards), confluence())
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "volatility" }.status)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "extension" }.status)
    }

    @Test fun rangeRegimeRequiresItsExistingHigherScoreGate() {
        val guards = signal().guardrails.copy(marketRegime = MarketRegimeSnapshot(regime = MarketRegime.RANGING, reason = "Range-bound market"))
        val trace = SignalDiagnosticsEngine.build(signal(score = 78, guardrails = guards), confluence())
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "regime" }.status)
        assertTrue(trace.checks.first { it.code == "regime" }.detail.contains("82"))
    }

    @Test fun optionalCostAndNewsFiltersDistinguishDisabledFromBlocked() {
        val disabled = SignalDiagnosticsEngine.build(signal(), confluence())
        assertEquals(SignalDiagnosticStatus.INFO, disabled.checks.first { it.code == "cost_filter" }.status)
        assertEquals(SignalDiagnosticStatus.INFO, disabled.checks.first { it.code == "news_filter" }.status)
        val guards = signal().guardrails.copy(
            executionCostStatus = ExecutionCostStatus.EXCESSIVE, newsRiskStatus = NewsRiskStatus.BLACKOUT
        )
        val blocked = SignalDiagnosticsEngine.build(signal(guardrails = guards), confluence())
        assertEquals(SignalDiagnosticStatus.BLOCKED, blocked.checks.first { it.code == "cost_filter" }.status)
        assertEquals(SignalDiagnosticStatus.BLOCKED, blocked.checks.first { it.code == "news_filter" }.status)
    }

    @Test fun waitDoesNotPublishRiskLevels() {
        val trace = SignalDiagnosticsEngine.build(signal(side = QualifiedSignalSide.WAIT, reason = "Waiting for data."), confluence())
        assertEquals(SignalDiagnosticStatus.INFO, trace.checks.first { it.code == "risk_plan" }.status)
        assertTrue(trace.checks.first { it.code == "risk_plan" }.detail.contains("No entry, stop-loss or take-profit"))
    }

    @Test fun nullCandidateIsNotPresentedAsDirectionalTrade() {
        val trace = SignalDiagnosticsEngine.build(
            signal(side = QualifiedSignalSide.WAIT, candidate = null, score = 0, reason = "No dominant direction."),
            confluence().copy(bias = ConfluenceBias.NEUTRAL)
        )
        assertEquals(SignalDiagnosticStatus.INFO, trace.checks.first { it.code == "candidate" }.status)
        assertEquals(SignalDiagnosticStatus.PASS, trace.checks.first { it.code == "decision_consistency" }.status)
        assertEquals("NEUTRAL", trace.candidateLabel)
        assertFalse(trace.decisionSide == QualifiedSignalSide.BUY || trace.decisionSide == QualifiedSignalSide.SELL)
    }
    @Test
    fun h1SourceAnomalyProtectionIsShownAsBlockedDiagnostic() {
        val guard = SourceAnomalyGuardSnapshot(
            status = SourceAnomalyGuardStatus.BLOCKED,
            detail = "A suspected H1 source-candle anomaly was detected inside the latest completed H4 candle."
        )

        val trace = SignalDiagnosticsEngine.build(
            signal().copy(sourceAnomalyGuard = guard),
            confluence()
        )
        val check = trace.checks.first { it.code == "h1_source_anomaly" }

        assertEquals(SignalDiagnosticStatus.BLOCKED, check.status)
        assertTrue(check.detail.contains("H1 source-candle anomaly"))
    }

    @Test
    fun clearH1SourceAnomalyProtectionIsShownAsPassingDiagnostic() {
        val guard = SourceAnomalyGuardSnapshot(
            status = SourceAnomalyGuardStatus.CLEAR,
            detail = "No suspected H1 source-candle anomalies were detected inside the latest completed H4 candle."
        )

        val trace = SignalDiagnosticsEngine.build(
            signal().copy(sourceAnomalyGuard = guard),
            confluence()
        )

        assertEquals(
            SignalDiagnosticStatus.PASS,
            trace.checks.first { it.code == "h1_source_anomaly" }.status
        )
    }

    @Test
    fun unavailableH1SourceAnomalyReviewIsNotMisreportedAsClear() {
        val trace = SignalDiagnosticsEngine.build(signal(), confluence())

        assertEquals(
            SignalDiagnosticStatus.UNAVAILABLE,
            trace.checks.first { it.code == "h1_source_anomaly" }.status
        )
    }

    @Test
    fun limitedH1SourceCloseJumpReviewIsShownAsReviewNotClear() {
        val guard = SourceAnomalyGuardSnapshot(
            status = SourceAnomalyGuardStatus.REVIEW,
            detail = "No H1 source anomaly was flagged, but close-jump review has only 2 contiguous samples."
        )
        val trace = SignalDiagnosticsEngine.build(
            signal().copy(sourceAnomalyGuard = guard),
            confluence()
        )

        assertEquals(
            SignalDiagnosticStatus.REVIEW,
            trace.checks.first { it.code == "h1_source_anomaly" }.status
        )
    }

    @Test
    fun waitWithPassingScoreIsExplainedAsProvisionalNotQualified() {
        val trace = SignalDiagnosticsEngine.build(
            signal(side = QualifiedSignalSide.WAIT, reason = "M5 structure has not confirmed."),
            confluence()
        )

        assertEquals(QualifiedSignalSide.WAIT, trace.decisionSide)
        assertEquals(SignalDiagnosticStatus.PASS, trace.checks.first { it.code == "decision_consistency" }.status)
        assertEquals(SignalDiagnosticStatus.REVIEW, trace.checks.first { it.code == "score" }.status)
        assertTrue(trace.checks.first { it.code == "score" }.detail.contains("score alone"))
        assertTrue(trace.checks.first { it.code == "decision_consistency" }.detail.contains("provisional"))
    }

    @Test
    fun conflictingDirectionalSnapshotIsDisplayedAsWaitAndBlocked() {
        val trace = SignalDiagnosticsEngine.build(
            signal(),
            confluence(conflict = true)
        )

        assertEquals(QualifiedSignalSide.WAIT, trace.decisionSide)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "decision_consistency" }.status)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "risk_plan" }.status)
    }

    @Test
    fun waitCannotRetainEntryStopTargetOrRiskRewardLevels() {
        val invalidWait = signal(side = QualifiedSignalSide.WAIT).copy(
            entryPrice = 2_350.0,
            stopLoss = 2_345.0,
            takeProfit = 2_359.0,
            riskReward = 1.8,
            targetMethod = "Structural target"
        )
        val trace = SignalDiagnosticsEngine.build(invalidWait, confluence())

        assertEquals(QualifiedSignalSide.WAIT, trace.decisionSide)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "decision_consistency" }.status)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "risk_plan" }.status)
    }

    @Test
    fun finalSellCannotBeDisplayedWhenActionableMtfBiasIsBullish() {
        val trace = SignalDiagnosticsEngine.build(
            signal(side = QualifiedSignalSide.SELL, candidate = QualifiedSignalSide.SELL),
            confluence()
        )

        assertEquals(QualifiedSignalSide.WAIT, trace.decisionSide)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "decision_consistency" }.status)
    }

    @Test
    fun directionalDecisionWithoutValidRiskGeometryIsDisplayedAsWait() {
        val invalidBuy = signal().copy(
            entryPrice = 2_350.0,
            stopLoss = 2_355.0,
            takeProfit = 2_359.0,
            riskReward = 1.8
        )
        val trace = SignalDiagnosticsEngine.build(invalidBuy, confluence())

        assertEquals(QualifiedSignalSide.WAIT, trace.decisionSide)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "decision_consistency" }.status)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "risk_plan" }.status)
    }


    @Test
    fun mismatchedReportedRiskRewardCannotRemainDirectional() {
        val trace = SignalDiagnosticsEngine.build(
            signal(rr = 2.4),
            confluence()
        )

        assertEquals(QualifiedSignalSide.WAIT, trace.decisionSide)
        assertEquals(
            SignalDiagnosticStatus.BLOCKED,
            trace.checks.first { it.code == "decision_consistency" }.status
        )
        assertTrue(trace.checks.first { it.code == "decision_consistency" }.detail.contains("does not match"))
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "risk_plan" }.status)
    }



    @Test
    fun rejectedRiskPlanRemainsVisibleAsBlockedWhileWaitPublishesNoLevels() {
        val rejectedRisk = RiskPlanValidationSnapshot(
            status = RiskPlanValidationStatus.INVALID,
            riskDistance = 2.0,
            rewardDistance = 2.9,
            calculatedRiskReward = 1.45,
            detail = "Calculated R:R is 1.45:1, below the minimum 1.50:1."
        )
        val waitingSignal = signal(
            side = QualifiedSignalSide.WAIT,
            reason = "Structural risk plan rejected."
        ).copy(riskPlanValidation = rejectedRisk)

        val trace = SignalDiagnosticsEngine.build(waitingSignal, confluence())

        assertEquals(QualifiedSignalSide.WAIT, trace.decisionSide)
        assertEquals(SignalDiagnosticStatus.BLOCKED, trace.checks.first { it.code == "risk_plan" }.status)
        assertTrue(trace.checks.first { it.code == "risk_plan" }.detail.contains("below the minimum"))
    }



    private fun audited(side: QualifiedSignalSide): Pair<QualifiedSignalSnapshot, MultiTimeframeConfluenceSnapshot> {
        val buy = side == QualifiedSignalSide.BUY
        val bias = if (buy) ConfluenceBias.BULLISH else ConfluenceBias.BEARISH
        val mtf = confluence(rows = listOf("H4","H1","M30","M15","M5").map { row(it, bias) }).copy(bias = bias)
        val original = signal(side = side, candidate = side, score = 100,
            stop = if (buy) 2345.0 else 2355.0, target = if (buy) 2359.0 else 2341.0)
        val parts = SignalEvidencePolicy.weights.map { (name, max) -> SignalScoreComponent(name, max, max, "fixture") }
        return original.copy(components = parts,
            guardrails = original.guardrails.copy(marketRegime = MarketRegimeSnapshot(regime = MarketRegime.TRENDING, bias = bias)),
            riskPlanValidation = RiskPlanValidationPolicy.assess(side, original.entryPrice, original.stopLoss, original.takeProfit, original.riskReward),
            sourceAnomalyGuard = SourceAnomalyGuardSnapshot(SourceAnomalyGuardStatus.CLEAR)) to mtf
    }

    @Test fun auditedBuyAndSellRequireEveryCoreRowAndIntactRisk() {
        for (side in listOf(QualifiedSignalSide.BUY, QualifiedSignalSide.SELL)) {
            val (clean, mtf) = audited(side)
            assertEquals(side, SignalEvidencePolicy.reviewed(clean, mtf).side)
            for (row in mtf.rows) {
                val duplicate = mtf.copy(rows = mtf.rows + row)
                assertFalse(SignalEvidencePolicy.reviewed(clean, duplicate).isQualified)
                assertFalse(SignalEvidencePolicy.reviewed(clean, mtf.copy(rows = mtf.rows - row)).isQualified)
            }
            val invalid = listOf(clean.copy(scorePercent = 99), clean.copy(stopLoss = Double.NaN),
                clean.copy(riskReward = 3.0), clean.copy(components = clean.components.dropLast(1)),
                clean.copy(components = clean.components.dropLast(1) + clean.components.first()),
                clean.copy(guardrails = clean.guardrails.copy(newsRiskStatus = NewsRiskStatus.BLACKOUT)),
                clean.copy(guardrails = clean.guardrails.copy(executionCostStatus = ExecutionCostStatus.EXCESSIVE)),
                clean.copy(sourceAnomalyGuard = SourceAnomalyGuardSnapshot(SourceAnomalyGuardStatus.REVIEW)))
            for (bad in invalid) {
                val safe = SignalEvidencePolicy.reviewed(bad, mtf)
                assertEquals(QualifiedSignalSide.WAIT, safe.side)
                assertEquals(0, safe.scorePercent)
                assertTrue(listOf(safe.entryPrice, safe.stopLoss, safe.takeProfit, safe.riskReward, safe.guardrails.netRiskReward).all { it == null })
            }
        }
    }

    @Test fun scoreCannotOverrideWaitOrLeakRisk() {
        val (clean, mtf) = audited(QualifiedSignalSide.BUY)
        val safe = SignalEvidencePolicy.reviewed(clean.copy(side = QualifiedSignalSide.WAIT), mtf)
        assertFalse(safe.isQualified)
        assertTrue(safe.entryPrice == null && safe.targetMethod == null)
        val wait = clean.copy(side = QualifiedSignalSide.WAIT, entryPrice = null, stopLoss = null,
            takeProfit = null, riskReward = null, targetMethod = null)
        assertEquals(wait, SignalEvidencePolicy.reviewed(wait, mtf))
    }

    @Test fun rawOhlcDirectionMapsTrendLabelsToSides() {
        assertTrue(SignalEvidencePolicy.trendMatches(QualifiedSignalSide.BUY, "Bullish"))
        assertTrue(SignalEvidencePolicy.trendMatches(QualifiedSignalSide.SELL, "Bearish"))
        assertFalse(SignalEvidencePolicy.trendMatches(QualifiedSignalSide.BUY, "Bearish"))
        assertFalse(SignalEvidencePolicy.trendMatches(QualifiedSignalSide.SELL, "Bullish"))
        for (side in QualifiedSignalSide.values()) {
            assertFalse(SignalEvidencePolicy.trendMatches(side, "Sideways"))
            assertFalse(SignalEvidencePolicy.trendMatches(side, null))
        }
    }
}
