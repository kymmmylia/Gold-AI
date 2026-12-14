package com.goldai.mobile

import kotlin.math.roundToInt

/** Independent checks on the existing deterministic score. No inferred inputs. */
internal object SignalEvidencePolicy {
    val weights = linkedMapOf(
        "Multi-timeframe agreement" to 30, "M5 market structure" to 20,
        "Confirmed BOS / CHoCH" to 15, "Displacement" to 15,
        "Active FVG / order block" to 10, "Liquidity sweep" to 5, "Raw OHLC direction" to 5
    ).toMap()

    fun trendMatches(side: QualifiedSignalSide?, trend: String?): Boolean = when (side) {
        QualifiedSignalSide.BUY -> trend == "Bullish"
        QualifiedSignalSide.SELL -> trend == "Bearish"
        else -> false
    }

    fun scoreValid(signal: QualifiedSignalSnapshot): Boolean {
        val parts = signal.components
        if (parts.size != weights.size || parts.map { it.name }.toSet() != weights.keys) return false
        return parts.all {
            it.maximumPoints == weights[it.name] && it.points in 0..it.maximumPoints &&
                (it.name == "Multi-timeframe agreement" || it.points == 0 || it.points == it.maximumPoints)
        } && signal.scorePercent == parts.sumOf { it.points }
    }

    fun rejection(signal: QualifiedSignalSnapshot, mtf: MultiTimeframeConfluenceSnapshot): String? {
        if (!scoreValid(signal)) return "The seven evidence components do not reconcile with the rule score."
        if (!signal.isQualified) {
            return if (signal.entryPrice != null || signal.stopLoss != null || signal.takeProfit != null ||
                signal.riskReward != null || signal.targetMethod != null || signal.guardrails.netRiskReward != null) "WAIT cannot publish risk levels." else null
        }
        val consistency = SignalDecisionConsistencyPolicy.assess(signal, mtf)
        if (!consistency.isConsistent) return consistency.detail
        val g = signal.guardrails
        val points = signal.components.associate { it.name to it.points }
        val expected = if (signal.side == QualifiedSignalSide.BUY) ConfluenceBias.BULLISH else ConfluenceBias.BEARISH
        for (code in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES) {
            val row = mtf.rows.singleOrNull { it.timeframe == code }
                ?: return "Missing or duplicate $code evidence."
            if (!row.isReady || row.dataFreshness != CandleFreshness.RECENT || row.direction != expected ||
                row.latestCompletedAnomaly != null || row.feedIntegrity?.isReliable == false)
                return "$code evidence is incomplete, conflicting or flagged."
        }
        if (mtf.agreementPercent !in SignalQualificationEngine.MINIMUM_MTF_AGREEMENT..100 ||
            points["Multi-timeframe agreement"] != (mtf.agreementPercent * 0.30).roundToInt())
            return "The agreement points disagree with current confluence."
        if (points["M5 market structure"] != 20 || points["Confirmed BOS / CHoCH"] != 15 ||
            points["Displacement"] != 15) return "Required M5 evidence is incomplete."
        if (g.macroAlignment != MacroAlignmentStatus.ALIGNED || g.midTimeframeConfirmations != 2 ||
            g.entryOverextended || g.volatilityExpansionBlocked) return "A required confirmation or volatility check failed."
        if (signal.sourceAnomalyGuard.status != SourceAnomalyGuardStatus.CLEAR)
            return signal.sourceAnomalyGuard.detail
        if (!signal.riskPlanValidation.isValid || signal.asOfEpochSeconds == null)
            return "Missing validated risk plan or decision time."
        if (g.executionCostStatus !in setOf(ExecutionCostStatus.ACCEPTABLE, ExecutionCostStatus.DISABLED) ||
            g.newsRiskStatus !in setOf(NewsRiskStatus.CLEAR, NewsRiskStatus.DISABLED))
            return "Cost or news protection blocks this decision."
        val context = points.getValue("Active FVG / order block") > 0 || points.getValue("Liquidity sweep") > 0
        val allowed = when (g.marketRegime.regime) {
            MarketRegime.TRENDING -> g.marketRegime.bias == expected
            MarketRegime.RANGING -> context && signal.scorePercent >= 82
            MarketRegime.TRANSITION -> context && signal.scorePercent >= 80
            else -> false
        }
        return if (allowed) null else "The market regime does not confirm this decision."
    }

    fun reviewed(signal: QualifiedSignalSnapshot, mtf: MultiTimeframeConfluenceSnapshot): QualifiedSignalSnapshot {
        val reason = rejection(signal, mtf) ?: return signal
        return SignalQualificationEngine.invalidateDirectionalSignal(signal, reason)
    }

    fun zoneFreshness(quality: CandleDataQuality?, code: String, now: Long): CandleFreshness {
        if (quality == null || !CandleFeedIntegrityPolicy.assess(quality, code).isReliable ||
            quality.latestCandleAnomaly != null || !quality.hasMinimumHistory) return CandleFreshness.NO_DATA
        val open = quality.lastCompletedCandleTimestampSeconds ?: return CandleFreshness.NO_DATA
        val interval = MarketTimeframe.fromCode(code)?.intervalSeconds ?: return CandleFreshness.NO_DATA
        if (open > now - interval || quality.sourceAnomalies.any {
                it.timestampSeconds >= open && it.timestampSeconds < open + interval
            }) return CandleFreshness.NO_DATA
        return quality.freshnessAt(now)
    }
}
