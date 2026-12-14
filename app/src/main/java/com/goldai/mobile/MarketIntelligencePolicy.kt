package com.goldai.mobile

/**
 * One-screen summary of the existing market/session/feed/regime/decision evidence.
 * This policy does not calculate a new trading signal or change any qualification gate.
 */
internal enum class MarketIntelligenceStatus(val label: String) {
    SESSION_CONTEXT("SESSION BREAK"),
    DATA_REVIEW("DATA REVIEW"),
    PRICE_DIVERGENCE("PRICE DIVERGENCE"),
    MTF_CONFLICT("MTF CONFLICT"),
    MTF_INCOMPLETE("MTF INCOMPLETE"),
    MTF_UNCONFIRMED("MTF UNCONFIRMED"),
    HIGH_VOLATILITY("HIGH VOLATILITY"),
    COMPRESSION("COMPRESSION"),
    SIGNAL_GUARD("SIGNAL GUARD"),
    QUALIFIED_SETUP("QUALIFIED SETUP"),
    TRENDING_CONTEXT("TREND CONTEXT"),
    RANGING_CONTEXT("RANGE CONTEXT"),
    TRANSITION("TRANSITION"),
    NO_QUALIFIED_SETUP("NO QUALIFIED SETUP")
}

internal enum class MarketEvidenceStatus {
    PASS,
    REVIEW,
    BLOCKED,
    INFO
}

internal data class MarketIntelligenceMetric(
    val label: String,
    val value: String,
    val detail: String,
    val status: MarketEvidenceStatus
)

internal data class MarketIntelligenceSnapshot(
    val status: MarketIntelligenceStatus,
    val headline: String,
    val summary: String,
    val primaryReason: String,
    val metrics: List<MarketIntelligenceMetric>
)

/**
 * Combines already-computed evidence into an explainable market-context summary.
 *
 * Priority is deliberately conservative: estimated session closure, spot freshness,
 * M5 freshness/consistency and required MTF integrity are reviewed before regime or
 * signal context. A regime label is descriptive, never a BUY/SELL recommendation.
 */
internal object MarketIntelligencePolicy {
    fun assess(
        quote: SpotQuote?,
        nowEpochSeconds: Long,
        m5Freshness: CandleFreshness,
        session: MarketSessionSnapshot,
        priceConsistency: SpotOhlcConsistencySnapshot,
        confluence: MultiTimeframeConfluenceSnapshot,
        regime: MarketRegimeSnapshot,
        signal: QualifiedSignalSnapshot
    ): MarketIntelligenceSnapshot {
        val quoteFresh = quote?.isFreshAt(nowEpochSeconds) == true
        val decision = SignalDecisionConsistencyPolicy.assess(signal, confluence)
        val hierarchy = confluence.hierarchy

        val mtfValue = when {
            confluence.conflictDetected || hierarchy.alignmentStatus == MultiTimeframeAlignmentStatus.CONFLICTED ->
                "CONFLICTED"
            !confluence.isReady || !confluence.hasRecentCoreData -> "INCOMPLETE"
            hierarchy.alignmentStatus != MultiTimeframeAlignmentStatus.CONFIRMED || !hierarchy.isFullyAligned ->
                "UNCONFIRMED"
            else -> "${confluence.actionableBias.label.uppercase()} ALIGNED"
        }
        val regimeValue = when (regime.regime) {
            MarketRegime.INSUFFICIENT_DATA -> "INSUFFICIENT"
            MarketRegime.HIGH_VOLATILITY -> "HIGH VOL"
            MarketRegime.COMPRESSION -> "COMPRESSION"
            MarketRegime.TRENDING -> "TREND ${regime.bias.label.uppercase()}"
            MarketRegime.RANGING -> "RANGING"
            MarketRegime.TRANSITION -> "TRANSITION"
        }
        val spotValue = when {
            quote == null -> "NO DATA"
            quoteFresh -> "RECENT"
            else -> "STALE"
        }
        val ohlcValue = when {
            m5Freshness != CandleFreshness.RECENT -> m5Freshness.name.replace("_", " ")
            else -> priceConsistency.status.label
        }
        val decisionValue = decision.displaySide.label

        val status = when {
            session.state != MarketSessionState.SESSION_POSSIBLY_OPEN ->
                MarketIntelligenceStatus.SESSION_CONTEXT
            !quoteFresh -> MarketIntelligenceStatus.DATA_REVIEW
            m5Freshness != CandleFreshness.RECENT -> MarketIntelligenceStatus.DATA_REVIEW
            priceConsistency.status == SpotOhlcConsistencyStatus.DIVERGENT ->
                MarketIntelligenceStatus.PRICE_DIVERGENCE
            priceConsistency.status != SpotOhlcConsistencyStatus.CONSISTENT ->
                MarketIntelligenceStatus.DATA_REVIEW
            confluence.conflictDetected || hierarchy.alignmentStatus == MultiTimeframeAlignmentStatus.CONFLICTED ->
                MarketIntelligenceStatus.MTF_CONFLICT
            !confluence.isReady || !confluence.hasRecentCoreData ->
                MarketIntelligenceStatus.MTF_INCOMPLETE
            hierarchy.alignmentStatus != MultiTimeframeAlignmentStatus.CONFIRMED || !hierarchy.isFullyAligned ->
                MarketIntelligenceStatus.MTF_UNCONFIRMED
            regime.regime == MarketRegime.INSUFFICIENT_DATA ->
                MarketIntelligenceStatus.DATA_REVIEW
            regime.regime == MarketRegime.HIGH_VOLATILITY ->
                MarketIntelligenceStatus.HIGH_VOLATILITY
            regime.regime == MarketRegime.COMPRESSION ->
                MarketIntelligenceStatus.COMPRESSION
            !decision.isConsistent ->
                MarketIntelligenceStatus.SIGNAL_GUARD
            signal.side != QualifiedSignalSide.WAIT && decision.displaySide == signal.side ->
                MarketIntelligenceStatus.QUALIFIED_SETUP
            regime.regime == MarketRegime.TRENDING ->
                MarketIntelligenceStatus.TRENDING_CONTEXT
            regime.regime == MarketRegime.RANGING ->
                MarketIntelligenceStatus.RANGING_CONTEXT
            regime.regime == MarketRegime.TRANSITION ->
                MarketIntelligenceStatus.TRANSITION
            else -> MarketIntelligenceStatus.NO_QUALIFIED_SETUP
        }

        val sessionMetric = MarketIntelligenceMetric(
            label = "SESSION",
            value = session.state.label,
            detail = session.detail,
            status = if (session.state == MarketSessionState.SESSION_POSSIBLY_OPEN)
                MarketEvidenceStatus.INFO else MarketEvidenceStatus.REVIEW
        )
        val spotMetric = MarketIntelligenceMetric(
            label = "SPOT",
            value = spotValue,
            detail = when {
                quote == null -> "No XAUS public spot quote is available."
                else -> "Age ${quote.ageAt(nowEpochSeconds)?.let { "${it}s" } ?: "unknown"} • ${quote.source}. Indicative reference, not broker bid/ask."
            },
            status = if (quoteFresh) MarketEvidenceStatus.PASS else MarketEvidenceStatus.BLOCKED
        )
        val ohlcMetric = MarketIntelligenceMetric(
            label = "M5 OHLC",
            value = ohlcValue,
            detail = priceConsistency.message +
                " Spot and OHLC are both from the XAUS public reference service; this is internal consistency, not independent vendor confirmation.",
            status = when {
                m5Freshness != CandleFreshness.RECENT -> MarketEvidenceStatus.BLOCKED
                priceConsistency.status == SpotOhlcConsistencyStatus.CONSISTENT -> MarketEvidenceStatus.PASS
                priceConsistency.status == SpotOhlcConsistencyStatus.DIVERGENT -> MarketEvidenceStatus.BLOCKED
                else -> MarketEvidenceStatus.REVIEW
            }
        )
        val mtfMetric = MarketIntelligenceMetric(
            label = "MTF",
            value = mtfValue,
            detail = when {
                confluence.conflictDetected -> hierarchy.detail
                !confluence.isReady || !confluence.hasRecentCoreData -> confluence.message
                else -> hierarchy.detail
            },
            status = when {
                confluence.conflictDetected || hierarchy.alignmentStatus == MultiTimeframeAlignmentStatus.CONFLICTED ->
                    MarketEvidenceStatus.BLOCKED
                confluence.actionableBias != ConfluenceBias.NEUTRAL -> MarketEvidenceStatus.PASS
                else -> MarketEvidenceStatus.REVIEW
            }
        )
        val regimeMetric = MarketIntelligenceMetric(
            label = "REGIME",
            value = regimeValue,
            detail = regime.reason,
            status = when (regime.regime) {
                MarketRegime.INSUFFICIENT_DATA -> MarketEvidenceStatus.REVIEW
                MarketRegime.TRENDING -> MarketEvidenceStatus.PASS
                else -> MarketEvidenceStatus.REVIEW
            }
        )
        val decisionMetric = MarketIntelligenceMetric(
            label = "DECISION",
            value = decisionValue,
            detail = when {
                !decision.isConsistent -> decision.detail
                signal.side == QualifiedSignalSide.WAIT -> decision.detail
                else -> "The existing Gold AI signal engine qualified ${decision.displaySide.label}. This summary does not alter that decision."
            },
            status = when {
                !decision.isConsistent -> MarketEvidenceStatus.BLOCKED
                signal.side == QualifiedSignalSide.WAIT -> MarketEvidenceStatus.INFO
                else -> MarketEvidenceStatus.PASS
            }
        )

        val primaryReason = when (status) {
            MarketIntelligenceStatus.SESSION_CONTEXT -> session.detail
            MarketIntelligenceStatus.DATA_REVIEW -> when {
                !quoteFresh -> spotMetric.detail
                m5Freshness != CandleFreshness.RECENT -> "M5 OHLC is ${m5Freshness.name.lowercase().replace("_", " ")}. Wait for a recent completed candle."
                priceConsistency.status != SpotOhlcConsistencyStatus.CONSISTENT -> priceConsistency.message
                else -> regime.reason
            }
            MarketIntelligenceStatus.PRICE_DIVERGENCE -> priceConsistency.message
            MarketIntelligenceStatus.MTF_CONFLICT -> hierarchy.detail
            MarketIntelligenceStatus.MTF_INCOMPLETE -> confluence.message
            MarketIntelligenceStatus.MTF_UNCONFIRMED -> hierarchy.detail
            MarketIntelligenceStatus.HIGH_VOLATILITY,
            MarketIntelligenceStatus.COMPRESSION,
            MarketIntelligenceStatus.TRANSITION -> regime.reason
            MarketIntelligenceStatus.SIGNAL_GUARD -> decision.detail
            MarketIntelligenceStatus.QUALIFIED_SETUP -> decision.detail
            MarketIntelligenceStatus.TRENDING_CONTEXT,
            MarketIntelligenceStatus.RANGING_CONTEXT,
            MarketIntelligenceStatus.NO_QUALIFIED_SETUP -> signal.reason
        }

        val summary = when (status) {
            MarketIntelligenceStatus.SESSION_CONTEXT ->
                "The UTC session schedule is only an estimate. Treat displayed prices as reference context until fresh open-session candles are available."
            MarketIntelligenceStatus.DATA_REVIEW ->
                "At least one required market-data check is not current or verified. The existing signal safeguards remain authoritative."
            MarketIntelligenceStatus.PRICE_DIVERGENCE ->
                "The public spot quote and latest completed M5 close are outside the adaptive consistency tolerance. Directional output must remain WAIT."
            MarketIntelligenceStatus.MTF_CONFLICT ->
                "Required timeframes contain conflicting directional evidence. The multi-timeframe safeguard prevents a directional decision."
            MarketIntelligenceStatus.MTF_INCOMPLETE ->
                "The required H4/H1/M30/M15/M5 evidence is incomplete or not recent enough for an aligned market view."
            MarketIntelligenceStatus.MTF_UNCONFIRMED ->
                "The required timeframes are present, but the macro, confirmation and setup hierarchy is not fully aligned."
            MarketIntelligenceStatus.HIGH_VOLATILITY ->
                "Recent completed M5 ranges are unusually elevated versus baseline. A directional market context is not a qualified entry."
            MarketIntelligenceStatus.COMPRESSION ->
                "Recent M5 ranges are compressed versus baseline. Wait for confirmed expansion and structure; no signal is created here."
            MarketIntelligenceStatus.SIGNAL_GUARD ->
                "A signal snapshot failed its existing consistency or risk-plan guard. The displayed decision remains WAIT."
            MarketIntelligenceStatus.QUALIFIED_SETUP ->
                "The existing Gold AI qualification engine has produced a validated directional decision. This card is explanatory only."
            MarketIntelligenceStatus.TRENDING_CONTEXT ->
                "A directional M5 trend regime is present, but trend context alone is not a BUY/SELL signal."
            MarketIntelligenceStatus.RANGING_CONTEXT ->
                "M5 price behaviour is classified as range-bound. No directional entry is inferred by this summary."
            MarketIntelligenceStatus.TRANSITION ->
                "Recent price behaviour does not establish a stable trending or ranging regime."
            MarketIntelligenceStatus.NO_QUALIFIED_SETUP ->
                "The current market context does not establish a qualified directional setup."
        }

        val headline = when (status) {
            MarketIntelligenceStatus.SESSION_CONTEXT -> "SESSION BREAK • REFERENCE ONLY"
            MarketIntelligenceStatus.DATA_REVIEW -> "DATA REVIEW • WAIT"
            MarketIntelligenceStatus.PRICE_DIVERGENCE -> "SPOT / M5 DIVERGENCE • WAIT"
            MarketIntelligenceStatus.MTF_CONFLICT -> "TIMEFRAME CONFLICT • WAIT"
            MarketIntelligenceStatus.MTF_INCOMPLETE -> "MTF DATA INCOMPLETE • WAIT"
            MarketIntelligenceStatus.MTF_UNCONFIRMED -> "MTF ALIGNMENT UNCONFIRMED • WAIT"
            MarketIntelligenceStatus.HIGH_VOLATILITY -> "HIGH VOLATILITY • WAIT"
            MarketIntelligenceStatus.COMPRESSION -> "COMPRESSION • WAIT FOR CONFIRMATION"
            MarketIntelligenceStatus.SIGNAL_GUARD -> "SIGNAL GUARDRAIL • WAIT"
            MarketIntelligenceStatus.QUALIFIED_SETUP -> "${decision.displaySide.label} QUALIFIED"
            MarketIntelligenceStatus.TRENDING_CONTEXT -> "TREND CONTEXT • NO QUALIFIED ENTRY"
            MarketIntelligenceStatus.RANGING_CONTEXT -> "RANGE CONTEXT • NO QUALIFIED ENTRY"
            MarketIntelligenceStatus.TRANSITION -> "TRANSITION • WAIT"
            MarketIntelligenceStatus.NO_QUALIFIED_SETUP -> "NO QUALIFIED SETUP • WAIT"
        }

        return MarketIntelligenceSnapshot(
            status = status,
            headline = headline,
            summary = summary,
            primaryReason = primaryReason,
            metrics = listOf(sessionMetric, spotMetric, ohlcMetric, mtfMetric, regimeMetric, decisionMetric)
        )
    }
}
