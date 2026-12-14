package com.goldai.mobile

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class SignalDiagnosticStatus { PASS, BLOCKED, REVIEW, INFO, UNAVAILABLE }

internal data class SignalDiagnosticCheck(
    val code: String,
    val title: String,
    val status: SignalDiagnosticStatus,
    val detail: String
)

internal data class SignalTimeframeDiagnostic(
    val timeframe: String,
    val role: String,
    val direction: ConfluenceBias,
    val structureBias: StructureBias,
    val freshness: CandleFreshness,
    val isReady: Boolean,
    val confirmedCandleCount: Int,
    val priceActionTrend: String,
    val latestEventLabel: String,
    val activeBullishZones: Int,
    val activeBearishZones: Int,
    val latestSweepLabel: String,
    val traceStatus: SignalDiagnosticStatus
)

internal data class SignalDiagnosticsSnapshot(
    val decisionSide: QualifiedSignalSide,
    val candidateSide: QualifiedSignalSide?,
    val candidateLabel: String,
    val scorePercent: Int,
    val decisionTimeLabel: String,
    val primaryReason: String,
    val checks: List<SignalDiagnosticCheck>,
    val timeframes: List<SignalTimeframeDiagnostic>,
    val evidence: List<SignalScoreComponent>,
    val warning: String
)

internal data class SignalDecisionConsistencySnapshot(
    val isConsistent: Boolean,
    val displaySide: QualifiedSignalSide,
    val detail: String
)

/**
 * Shared presentation/diagnostic guard for the final decision.
 * It does not change the strategy or create a signal; it prevents a
 * contradictory snapshot from being displayed as actionable BUY/SELL.
 */
internal object SignalDecisionConsistencyPolicy {
    fun assess(
        signal: QualifiedSignalSnapshot,
        confluence: MultiTimeframeConfluenceSnapshot
    ): SignalDecisionConsistencySnapshot {
        val candidate = signal.candidateSide?.takeIf { it != QualifiedSignalSide.WAIT }
        val candidateBias = when (candidate) {
            QualifiedSignalSide.BUY -> ConfluenceBias.BULLISH
            QualifiedSignalSide.SELL -> ConfluenceBias.BEARISH
            else -> null
        }
        val hasPublishedRiskLevels = signal.entryPrice != null || signal.stopLoss != null ||
            signal.takeProfit != null || signal.riskReward != null || signal.targetMethod != null
        val directionalRiskValidation = RiskPlanValidationPolicy.assess(
            side = signal.side,
            entry = signal.entryPrice,
            stopLoss = signal.stopLoss,
            takeProfit = signal.takeProfit,
            reportedRiskReward = signal.riskReward
        )
        val directionalRiskGeometryValid =
            signal.side != QualifiedSignalSide.WAIT && directionalRiskValidation.isValid
        val problem = when {
            signal.side != QualifiedSignalSide.WAIT && !confluence.isReady ->
                "A directional ${signal.side.label} decision cannot be published while required core timeframes are incomplete."
            signal.side != QualifiedSignalSide.WAIT && confluence.conflictDetected ->
                "A directional ${signal.side.label} decision cannot be published while multi-timeframe conflict is active."
            signal.side != QualifiedSignalSide.WAIT && candidate != signal.side ->
                "Final ${signal.side.label} does not match the directional candidate ${candidate?.label ?: "NEUTRAL"}."
            signal.side != QualifiedSignalSide.WAIT && candidateBias != confluence.actionableBias ->
                "Final ${signal.side.label} does not match the actionable multi-timeframe bias ${confluence.actionableBias.label}."
            signal.side != QualifiedSignalSide.WAIT && signal.scorePercent < SignalQualificationEngine.QUALIFICATION_THRESHOLD ->
                "A directional decision is published below the existing ${SignalQualificationEngine.QUALIFICATION_THRESHOLD}/100 qualification threshold."
            signal.side != QualifiedSignalSide.WAIT && !directionalRiskGeometryValid ->
                "A directional decision has an invalid structural risk plan: ${directionalRiskValidation.detail}"
            signal.side == QualifiedSignalSide.WAIT && hasPublishedRiskLevels ->
                "WAIT must not publish entry, stop-loss, take-profit or risk/reward levels."
            candidateBias != null && candidateBias != confluence.actionableBias ->
                "The provisional ${candidate!!.label} candidate does not match the actionable multi-timeframe bias ${confluence.actionableBias.label}."
            candidateBias == null && confluence.actionableBias != ConfluenceBias.NEUTRAL ->
                "The actionable multi-timeframe bias is ${confluence.actionableBias.label}, but no matching directional candidate is recorded."
            else -> null
        }
        val detail = problem ?: if (signal.side == QualifiedSignalSide.WAIT) {
            if (candidate != null) {
                "Final decision is WAIT. ${candidate.label} is provisional context only; another qualification gate remains blocked: ${signal.reason} No risk levels are published."
            } else {
                "Final WAIT is consistent with the absence of a complete, conflict-free actionable direction. ${signal.reason}"
            }
        } else {
            "Final ${signal.side.label}, candidate ${candidate!!.label}, actionable MTF bias ${confluence.actionableBias.label} and the existing score threshold are aligned."
        }
        return SignalDecisionConsistencySnapshot(
            isConsistent = problem == null,
            displaySide = if (problem == null) signal.side else QualifiedSignalSide.WAIT,
            detail = detail
        )
    }
}

/** Explains existing outputs without recalculating or changing signal qualification. */
internal object SignalDiagnosticsEngine {
    private val timeframeOrder = listOf("H4", "H1", "M30", "M15", "M5", "M1")

    fun build(signal: QualifiedSignalSnapshot, confluence: MultiTimeframeConfluenceSnapshot): SignalDiagnosticsSnapshot {
        val candidate = signal.candidateSide
        val expectedBias = when (candidate) {
            QualifiedSignalSide.BUY -> ConfluenceBias.BULLISH
            QualifiedSignalSide.SELL -> ConfluenceBias.BEARISH
            QualifiedSignalSide.WAIT, null -> null
        }
        val requiredRows = MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.mapNotNull { code ->
            confluence.rows.firstOrNull { it.timeframe == code }
        }
        val missing = MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.filter { code ->
            requiredRows.none { it.timeframe == code }
        }
        val unready = requiredRows.filter { !it.isReady }
        val notRecent = requiredRows.filter { it.isReady && it.dataFreshness != CandleFreshness.RECENT }
        val coreReady = missing.isEmpty() && unready.isEmpty() && notRecent.isEmpty()
        val checks = mutableListOf<SignalDiagnosticCheck>()

        checks += SignalDiagnosticCheck(
            "core_data", "Required core timeframe data",
            if (coreReady) SignalDiagnosticStatus.PASS else SignalDiagnosticStatus.BLOCKED,
            when {
                missing.isNotEmpty() -> "Missing required timeframe rows: ${missing.joinToString()}."
                unready.isNotEmpty() -> "Not ready: ${unready.joinToString { it.timeframe }}."
                notRecent.isNotEmpty() -> "Not recent: ${notRecent.joinToString { "${it.timeframe} (${it.dataFreshness.name})" }}."
                else -> "H4, H1, M30, M15 and M5 are ready with RECENT data."
            }
        )
        checks += SignalDiagnosticCheck(
            "h1_source_anomaly", "H1 source anomaly protection",
            when (signal.sourceAnomalyGuard.status) {
                SourceAnomalyGuardStatus.CLEAR -> SignalDiagnosticStatus.PASS
                SourceAnomalyGuardStatus.REVIEW -> SignalDiagnosticStatus.REVIEW
                SourceAnomalyGuardStatus.BLOCKED -> SignalDiagnosticStatus.BLOCKED
                SourceAnomalyGuardStatus.UNAVAILABLE -> SignalDiagnosticStatus.UNAVAILABLE
            },
            signal.sourceAnomalyGuard.detail
        )
        checks += SignalDiagnosticCheck(
            "mtf_conflict", "Multi-timeframe conflict",
            when {
                confluence.conflictDetected -> SignalDiagnosticStatus.BLOCKED
                !confluence.isReady -> SignalDiagnosticStatus.REVIEW
                else -> SignalDiagnosticStatus.PASS
            },
            when {
                confluence.conflictDetected -> "Bullish and bearish timeframe evidence conflict; the signal engine requires WAIT."
                !confluence.isReady -> "Conflict status is provisional because required timeframe data is incomplete."
                else -> "No weighted or hierarchical timeframe conflict is detected."
            }
        )
        checks += SignalDiagnosticCheck(
            "mtf_hierarchy", "H4/H1 → M30/M15 → M5 hierarchy",
            when (confluence.hierarchy.alignmentStatus) {
                MultiTimeframeAlignmentStatus.CONFIRMED -> SignalDiagnosticStatus.PASS
                MultiTimeframeAlignmentStatus.CONFLICTED -> SignalDiagnosticStatus.BLOCKED
                MultiTimeframeAlignmentStatus.UNCONFIRMED -> SignalDiagnosticStatus.BLOCKED
                MultiTimeframeAlignmentStatus.UNAVAILABLE -> SignalDiagnosticStatus.REVIEW
            },
            confluence.hierarchy.detail
        )
        val hasPublishedRiskLevels = signal.entryPrice != null || signal.stopLoss != null ||
            signal.takeProfit != null || signal.riskReward != null || signal.targetMethod != null
        val consistency = SignalDecisionConsistencyPolicy.assess(signal, confluence)
        checks += SignalDiagnosticCheck(
            "decision_consistency", "BUY / SELL / WAIT consistency",
            if (consistency.isConsistent) SignalDiagnosticStatus.PASS else SignalDiagnosticStatus.BLOCKED,
            consistency.detail
        )
        checks += SignalDiagnosticCheck(
            "candidate", "Directional candidate",
            when {
                expectedBias != null -> SignalDiagnosticStatus.PASS
                signal.side == QualifiedSignalSide.WAIT && confluence.actionableBias == ConfluenceBias.NEUTRAL -> SignalDiagnosticStatus.INFO
                else -> SignalDiagnosticStatus.BLOCKED
            },
            if (expectedBias == null) "No actionable bullish or bearish candidate is available; the final WAIT state is expected."
            else "Candidate is ${candidate!!.label}; the final decision can still be WAIT if another gate blocks it."
        )
        checks += SignalDiagnosticCheck(
            "macro_alignment", "H4 / H1 macro alignment",
            when (signal.guardrails.macroAlignment) {
                MacroAlignmentStatus.ALIGNED -> SignalDiagnosticStatus.PASS
                MacroAlignmentStatus.NOT_ALIGNED -> SignalDiagnosticStatus.BLOCKED
                MacroAlignmentStatus.UNAVAILABLE -> SignalDiagnosticStatus.UNAVAILABLE
            },
            when (signal.guardrails.macroAlignment) {
                MacroAlignmentStatus.ALIGNED -> "Both H4 and H1 support the candidate direction."
                MacroAlignmentStatus.NOT_ALIGNED -> "H4 and H1 do not both support the candidate direction."
                MacroAlignmentStatus.UNAVAILABLE -> "H4/H1 candidate alignment cannot be confirmed from ready rows."
            }
        )
        checks += SignalDiagnosticCheck(
            "mid_confirmation", "M30 / M15 confirmation",
            when {
                candidate == null -> SignalDiagnosticStatus.INFO
                signal.guardrails.midTimeframeConfirmations < 2 -> SignalDiagnosticStatus.BLOCKED
                else -> SignalDiagnosticStatus.PASS
            },
            if (candidate == null) "No directional candidate; confirmation count is not applicable."
            else "${signal.guardrails.midTimeframeConfirmations}/2 middle timeframes confirm the candidate; both M30 and M15 must confirm."
        )
        checks += SignalDiagnosticCheck(
            "agreement", "Directional agreement",
            when {
                candidate == null -> SignalDiagnosticStatus.INFO
                !confluence.isReady -> SignalDiagnosticStatus.REVIEW
                confluence.agreementPercent >= SignalQualificationEngine.MINIMUM_MTF_AGREEMENT -> SignalDiagnosticStatus.PASS
                else -> SignalDiagnosticStatus.BLOCKED
            },
            when {
                candidate == null -> "No directional candidate; agreement is not applicable."
                !confluence.isReady -> "Agreement is provisional because the required multi-timeframe snapshot is not ready."
                else -> "${confluence.agreementPercent}% agreement; existing minimum is ${SignalQualificationEngine.MINIMUM_MTF_AGREEMENT}%."
            }
        )

        fun component(name: String) = signal.components.firstOrNull { it.name == name }
        fun addComponentGate(code: String, title: String, componentName: String) {
            val item = component(componentName)
            val status = when {
                candidate == null -> SignalDiagnosticStatus.INFO
                item == null -> SignalDiagnosticStatus.UNAVAILABLE
                item.points > 0 -> SignalDiagnosticStatus.PASS
                else -> SignalDiagnosticStatus.BLOCKED
            }
            checks += SignalDiagnosticCheck(code, title, status, item?.evidence ?: "Evidence component unavailable.")
        }
        addComponentGate("m5_structure", "M5 market structure", "M5 market structure")
        addComponentGate("bos_choch", "Confirmed BOS / CHoCH", "Confirmed BOS / CHoCH")
        addComponentGate("displacement", "Directional displacement", "Displacement")

        val regime = signal.guardrails.marketRegime
        val zonePoints = component("Active FVG / order block")?.points ?: 0
        val sweepPoints = component("Liquidity sweep")?.points ?: 0
        val regimeStatus = when (regime.regime) {
            MarketRegime.INSUFFICIENT_DATA, MarketRegime.HIGH_VOLATILITY, MarketRegime.COMPRESSION -> SignalDiagnosticStatus.BLOCKED
            MarketRegime.TRENDING -> when {
                expectedBias == null -> SignalDiagnosticStatus.REVIEW
                regime.bias == expectedBias -> SignalDiagnosticStatus.PASS
                else -> SignalDiagnosticStatus.BLOCKED
            }
            MarketRegime.RANGING -> if (signal.scorePercent >= 82 && (zonePoints > 0 || sweepPoints > 0)) SignalDiagnosticStatus.PASS else SignalDiagnosticStatus.BLOCKED
            MarketRegime.TRANSITION -> if (signal.scorePercent >= 80 && (zonePoints > 0 || sweepPoints > 0)) SignalDiagnosticStatus.PASS else SignalDiagnosticStatus.BLOCKED
        }
        val regimeDetail = when (regime.regime) {
            MarketRegime.INSUFFICIENT_DATA, MarketRegime.HIGH_VOLATILITY, MarketRegime.COMPRESSION -> regime.reason
            MarketRegime.TRENDING -> "Regime bias ${regime.bias.label}; candidate ${candidate?.label ?: "unavailable"}. Regime must align with the candidate."
            MarketRegime.RANGING -> "Range gate: score at least 82/100 plus aligned zone or sweep. Score ${signal.scorePercent}; zone evidence ${zonePoints > 0}; sweep evidence ${sweepPoints > 0}."
            MarketRegime.TRANSITION -> "Transition gate: score at least 80/100 plus aligned zone or sweep. Score ${signal.scorePercent}; zone evidence ${zonePoints > 0}; sweep evidence ${sweepPoints > 0}."
        }
        checks += SignalDiagnosticCheck("regime", "M5 market-regime gate", regimeStatus, regimeDetail)
        checks += SignalDiagnosticCheck(
            "volatility", "Volatility expansion",
            when {
                signal.guardrails.volatilityExpansionBlocked -> SignalDiagnosticStatus.BLOCKED
                signal.guardrails.volatilityExpansionRatio == null -> SignalDiagnosticStatus.UNAVAILABLE
                else -> SignalDiagnosticStatus.PASS
            },
            signal.guardrails.volatilityExpansionRatio?.let {
                "Recent-to-baseline range ratio ${String.format(Locale.US, "%.2f", it)}x; blocked=${signal.guardrails.volatilityExpansionBlocked}."
            } ?: "The 25-candle volatility sample is unavailable."
        )
        checks += SignalDiagnosticCheck(
            "extension", "Entry extension guard",
            when {
                signal.guardrails.entryOverextended -> SignalDiagnosticStatus.BLOCKED
                signal.guardrails.entryExtensionDistance == null -> SignalDiagnosticStatus.UNAVAILABLE
                else -> SignalDiagnosticStatus.PASS
            },
            if (signal.guardrails.entryExtensionDistance == null) "No aligned displacement distance is available."
            else "Extension ${String.format(Locale.US, "%.2f", signal.guardrails.entryExtensionDistance)}; limit ${signal.guardrails.entryExtensionLimit?.let { String.format(Locale.US, "%.2f", it) } ?: "unavailable"}."
        )
        checks += SignalDiagnosticCheck(
            "cost_filter", "Manual execution-cost filter",
            when (signal.guardrails.executionCostStatus) {
                ExecutionCostStatus.DISABLED -> SignalDiagnosticStatus.INFO
                ExecutionCostStatus.ACCEPTABLE -> SignalDiagnosticStatus.PASS
                ExecutionCostStatus.EXCESSIVE, ExecutionCostStatus.INVALID, ExecutionCostStatus.UNAVAILABLE -> SignalDiagnosticStatus.BLOCKED
            },
            when (signal.guardrails.executionCostStatus) {
                ExecutionCostStatus.DISABLED -> "Disabled; no live broker spread or slippage is assumed."
                ExecutionCostStatus.ACCEPTABLE -> "Configured manual cost estimate passes the existing net risk/reward guard."
                ExecutionCostStatus.EXCESSIVE -> "Configured manual costs reduce net risk/reward below the existing minimum."
                ExecutionCostStatus.INVALID -> "Manual spread/slippage inputs are invalid."
                ExecutionCostStatus.UNAVAILABLE -> "Manual cost estimate cannot be calculated."
            }
        )
        checks += SignalDiagnosticCheck(
            "news_filter", "High-impact USD news filter",
            when (signal.guardrails.newsRiskStatus) {
                NewsRiskStatus.DISABLED -> SignalDiagnosticStatus.INFO
                NewsRiskStatus.CLEAR -> SignalDiagnosticStatus.PASS
                NewsRiskStatus.BLACKOUT, NewsRiskStatus.FEED_UNAVAILABLE -> SignalDiagnosticStatus.BLOCKED
            },
            when (signal.guardrails.newsRiskStatus) {
                NewsRiskStatus.DISABLED -> "Disabled; no calendar blackout is applied."
                NewsRiskStatus.CLEAR -> "No active high-impact USD blackout was found in the valid calendar snapshot."
                NewsRiskStatus.BLACKOUT -> "High-impact USD event inside the blackout window: ${signal.guardrails.newsEventTitle ?: "event details unavailable"}."
                NewsRiskStatus.FEED_UNAVAILABLE -> "News filter is enabled but the calendar feed is unavailable or stale."
            }
        )
        checks += SignalDiagnosticCheck(
            "score", "Price-action evidence score",
            when {
                signal.scorePercent >= SignalQualificationEngine.QUALIFICATION_THRESHOLD &&
                    consistency.displaySide == QualifiedSignalSide.WAIT -> SignalDiagnosticStatus.REVIEW
                signal.scorePercent >= SignalQualificationEngine.QUALIFICATION_THRESHOLD -> SignalDiagnosticStatus.PASS
                else -> SignalDiagnosticStatus.BLOCKED
            },
            if (consistency.displaySide == QualifiedSignalSide.WAIT &&
                signal.scorePercent >= SignalQualificationEngine.QUALIFICATION_THRESHOLD
            ) {
                "${signal.scorePercent}/100 reaches the score threshold, but score alone does not qualify a trade. Final decision remains WAIT: ${signal.reason}"
            } else {
                "${signal.scorePercent}/100; existing minimum is ${SignalQualificationEngine.QUALIFICATION_THRESHOLD}/100. This is a rule score, not win probability."
            }
        )
        val computedRiskValidation = RiskPlanValidationPolicy.assess(
            side = signal.side,
            entry = signal.entryPrice,
            stopLoss = signal.stopLoss,
            takeProfit = signal.takeProfit,
            reportedRiskReward = signal.riskReward
        )
        // A rejected plan is retained in the WAIT snapshot so diagnostics can explain the block.
        val riskValidation = signal.riskPlanValidation.takeIf {
            it.status == RiskPlanValidationStatus.INVALID
        } ?: computedRiskValidation
        val riskValid = consistency.displaySide != QualifiedSignalSide.WAIT && riskValidation.isValid
        checks += SignalDiagnosticCheck(
            "risk_plan", "Structural entry / SL / TP plan",
            when {
                consistency.displaySide == QualifiedSignalSide.WAIT && hasPublishedRiskLevels -> SignalDiagnosticStatus.BLOCKED
                consistency.displaySide == QualifiedSignalSide.WAIT && riskValidation.status == RiskPlanValidationStatus.INVALID -> SignalDiagnosticStatus.BLOCKED
                consistency.displaySide == QualifiedSignalSide.WAIT -> SignalDiagnosticStatus.INFO
                riskValid -> SignalDiagnosticStatus.PASS
                else -> SignalDiagnosticStatus.BLOCKED
            },
            if (consistency.displaySide == QualifiedSignalSide.WAIT && hasPublishedRiskLevels) {
                "WAIT is inconsistent because one or more directional risk levels remain published. ${riskValidation.detail}"
            } else if (consistency.displaySide == QualifiedSignalSide.WAIT && riskValidation.status == RiskPlanValidationStatus.INVALID) {
                "Directional risk plan was rejected; final decision remains WAIT. ${riskValidation.detail}"
            } else if (consistency.displaySide == QualifiedSignalSide.WAIT) {
                "No entry, stop-loss or take-profit levels are published while the final decision is WAIT."
            } else if (riskValid) {
                "Entry, stop-loss, take-profit and positive risk/reward geometry are present."
            } else {
                "Qualified decision has an invalid structural entry/stop/target plan: ${riskValidation.detail}"
            }
        )

        val timeframeDiagnostics = confluence.rows.sortedBy { row ->
            timeframeOrder.indexOf(row.timeframe).let { if (it < 0) Int.MAX_VALUE else it }
        }.map { row ->
            val required = row.timeframe in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES
            val status = when {
                !row.isReady -> SignalDiagnosticStatus.UNAVAILABLE
                required && row.dataFreshness != CandleFreshness.RECENT -> SignalDiagnosticStatus.BLOCKED
                !required && row.dataFreshness != CandleFreshness.RECENT -> SignalDiagnosticStatus.REVIEW
                expectedBias == null -> SignalDiagnosticStatus.INFO
                row.timeframe in setOf("H4", "H1") && row.direction != expectedBias -> SignalDiagnosticStatus.BLOCKED
                row.direction == expectedBias -> SignalDiagnosticStatus.PASS
                else -> SignalDiagnosticStatus.REVIEW
            }
            SignalTimeframeDiagnostic(
                timeframe = row.timeframe, role = row.role, direction = row.direction,
                structureBias = row.structureBias, freshness = row.dataFreshness, isReady = row.isReady,
                confirmedCandleCount = row.confirmedCandleCount, priceActionTrend = row.priceActionTrend,
                latestEventLabel = row.latestEventLabel, activeBullishZones = row.activeBullishZones,
                activeBearishZones = row.activeBearishZones, latestSweepLabel = row.latestSweepLabel,
                traceStatus = status
            )
        }
        val timeLabel = signal.asOfEpochSeconds?.let {
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss", Locale.getDefault())
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(it))
        } ?: "Unavailable"
        return SignalDiagnosticsSnapshot(
            decisionSide = consistency.displaySide, candidateSide = candidate, candidateLabel = candidate?.label ?: "NEUTRAL",
            scorePercent = signal.scorePercent, decisionTimeLabel = timeLabel,
            primaryReason = if (consistency.isConsistent) signal.reason else consistency.detail,
            checks = checks, timeframes = timeframeDiagnostics, evidence = signal.components,
            warning = "${signal.warning} ${confluence.warning}"
        )
    }
}
