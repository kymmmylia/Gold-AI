package com.goldai.mobile

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import java.time.Instant

internal enum class QualifiedSignalSide(val label: String) {
    BUY("BUY"),
    SELL("SELL"),
    WAIT("WAIT")
}

internal data class SignalScoreComponent(
    val name: String,
    val points: Int,
    val maximumPoints: Int,
    val evidence: String
)

internal enum class MacroAlignmentStatus {
    ALIGNED,
    NOT_ALIGNED,
    UNAVAILABLE
}

internal data class SignalGuardrailSnapshot(
    val macroAlignment: MacroAlignmentStatus = MacroAlignmentStatus.UNAVAILABLE,
    val midTimeframeConfirmations: Int = 0,
    val volatilityExpansionRatio: Double? = null,
    val volatilityExpansionBlocked: Boolean = false,
    val entryExtensionDistance: Double? = null,
    val entryExtensionLimit: Double? = null,
    val entryOverextended: Boolean = false,
    val executionCostStatus: ExecutionCostStatus = ExecutionCostStatus.DISABLED,
    val estimatedRoundTripCostUsd: Double? = null,
    val netRiskReward: Double? = null,
    val newsRiskStatus: NewsRiskStatus = NewsRiskStatus.DISABLED,
    val newsEventTitle: String? = null,
    val newsMinutesFromEvent: Long? = null,
    val utcSessionLabel: String = "UNKNOWN",
    val marketRegime: MarketRegimeSnapshot = MarketRegimeSnapshot()
)

internal enum class SourceAnomalyGuardStatus {
    CLEAR,
    REVIEW,
    BLOCKED,
    UNAVAILABLE
}

internal data class SourceAnomalyGuardSnapshot(
    val status: SourceAnomalyGuardStatus = SourceAnomalyGuardStatus.UNAVAILABLE,
    val detail: String = "H1 source anomaly review is unavailable until a recent completed H4 candle and sufficient H1 source history are available.",
    val anomaly: CandleAnomaly? = null
)

internal data class QualifiedSignalSnapshot(
    val side: QualifiedSignalSide,
    val candidateSide: QualifiedSignalSide?,
    val scorePercent: Int,
    val components: List<SignalScoreComponent>,
    val entryPrice: Double?,
    val stopLoss: Double?,
    val takeProfit: Double?,
    val riskReward: Double?,
    val targetMethod: String?,
    val asOfEpochSeconds: Long?,
    val reason: String,
    val warning: String,
    val guardrails: SignalGuardrailSnapshot = SignalGuardrailSnapshot(),
    val sourceAnomalyGuard: SourceAnomalyGuardSnapshot = SourceAnomalyGuardSnapshot(),
    val riskPlanValidation: RiskPlanValidationSnapshot = RiskPlanValidationSnapshot(
        status = RiskPlanValidationStatus.UNAVAILABLE,
        detail = "Risk-plan validation has not been evaluated."
    )
) {
    val isQualified: Boolean
        get() = side != QualifiedSignalSide.WAIT
}

internal enum class HistoricalOutcome {
    WIN,
    LOSS,
    EXPIRED,
    AMBIGUOUS,
    DATA_GAP
}

internal data class HistoricalTradeResult(
    val outcome: HistoricalOutcome,
    val barsHeld: Int
)

internal data class PointInTimeSignalEvaluation(
    val evaluatedAtEpochSeconds: Long,
    val confluence: MultiTimeframeConfluenceSnapshot,
    val signal: QualifiedSignalSnapshot
)

internal data class HistoricalValidationSnapshot(
    val evaluationPoints: Int,
    val qualifiedSignals: Int,
    val wins: Int,
    val losses: Int,
    val expired: Int,
    val ambiguous: Int,
    val winRatePercent: Int?,
    val isReady: Boolean,
    val outOfSampleStartEpochSeconds: Long?,
    val outOfSampleEndEpochSeconds: Long?,
    val message: String,
    val warning: String,
    val regimeStatistics: List<RegimeReplayStatistics> = emptyList(),
    val dataGaps: Int = 0,
    val sourceCandlesReceived: Int = 0,
    val rejectedSourceCandles: Int = 0,
    val duplicateSourceCandles: Int = 0,
    val potentialMissingIntervals: Int = 0
) {
    val resolvedTrades: Int
        get() = wins + losses
}

/**
 * Transparent price-action qualification and rolling historical replay.
 *
 * Inputs are completed public OHLC candles, confirmed market structure,
 * displacement/FVG/OB context and the existing multi-timeframe snapshot.
 * No EMA, RSI, MACD, broker order-book assumption or order execution is used.
 *
 * Historical replay truncates every timeframe at each historical decision
 * time. Future candles are used only after the decision to label its outcome.
 * A candle touching both stop and target is marked ambiguous, not counted
 * as a win. Win rate is withheld until at least 30 resolved outcomes exist.
 */
internal object SignalQualificationEngine {
    private data class MutableRegimeReplayCounters(
        var evaluations: Int = 0,
        var qualifiedSignals: Int = 0,
        var wins: Int = 0,
        var losses: Int = 0,
        var expired: Int = 0,
        var ambiguous: Int = 0,
        var dataGaps: Int = 0
    )

    private const val MINIMUM_M5_HISTORY = 48
    internal const val MINIMUM_MTF_AGREEMENT = 65
    internal const val QUALIFICATION_THRESHOLD = 75
    private const val MAX_EVENT_AGE_BARS = 12
    private const val MAX_DISPLACEMENT_AGE_BARS = 8
    private const val MAX_SWEEP_AGE_BARS = 12
    private const val FORWARD_HORIZON_BARS = 12
    private const val MINIMUM_RESOLVED_FOR_WIN_RATE = 30
    private const val DEFAULT_MAX_REPLAY_POINTS = 80
    private const val MINIMUM_STOP_DISTANCE = 0.05
    private const val MINIMUM_MAX_STOP_DISTANCE = 0.50
    private const val MAX_STOP_DISTANCE_RANGE_MULTIPLE = 8.0
    private const val FALLBACK_TARGET_R = 1.8
    private const val MINIMUM_TARGET_R = 1.5
    private const val VOLATILITY_RECENT_WINDOW = 5
    private const val VOLATILITY_BASELINE_WINDOW = 20
    private const val MAX_VOLATILITY_EXPANSION_RATIO = 2.5
    private const val MAX_ENTRY_EXTENSION_RANGE_MULTIPLE = 2.5
    private const val MINIMUM_ENTRY_EXTENSION_DISTANCE = 0.50

    /**
     * Canonical entry point for one live or historical decision.
     *
     * Both multi-timeframe confluence and final qualification are computed
     * from the same candle map and the same explicit decision timestamp.
     * Live-only price/news/source-quality inputs remain optional; replay uses
     * the same calculation path with historical news filtering disabled.
     */
    internal fun evaluatePointInTime(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        nowEpochSeconds: Long,
        executionProfile: ExecutionCostProfile = ExecutionCostProfile(),
        calendarEvents: List<CalendarEvent> = emptyList(),
        calendarFetchedAtEpochMillis: Long? = null,
        priceConsistency: SpotOhlcConsistencySnapshot? = null,
        dataQualityByTimeframe: Map<String, CandleDataQuality> = emptyMap()
    ): PointInTimeSignalEvaluation {
        val confluence = MultiTimeframeConfluenceEngine.analyze(
            candlesByTimeframe = candlesByTimeframe,
            nowEpochSeconds = nowEpochSeconds
        )
        val signal = evaluate(
            candlesByTimeframe = candlesByTimeframe,
            confluence = confluence,
            nowEpochSeconds = nowEpochSeconds,
            executionProfile = executionProfile,
            calendarEvents = calendarEvents,
            calendarFetchedAtEpochMillis = calendarFetchedAtEpochMillis,
            priceConsistency = priceConsistency,
            dataQualityByTimeframe = dataQualityByTimeframe
        )
        return PointInTimeSignalEvaluation(
            evaluatedAtEpochSeconds = nowEpochSeconds,
            confluence = confluence,
            signal = signal
        )
    }

    /**
     * Historical decisions use the exact same point-in-time calculation as
     * live decisions. Only the current-news blackout is disabled because no
     * timestamped historical economic-calendar archive is available.
     */
    internal fun evaluateHistoricalDecision(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        decisionTimeEpochSeconds: Long,
        executionProfile: ExecutionCostProfile = ExecutionCostProfile()
    ): PointInTimeSignalEvaluation = evaluatePointInTime(
        candlesByTimeframe = candlesByTimeframe,
        nowEpochSeconds = decisionTimeEpochSeconds,
        executionProfile = executionProfile.copy(newsFilterEnabled = false)
    )

    internal fun applyFreshnessGate(points: Int, freshness: CandleFreshness): Int =
        if (freshness == CandleFreshness.RECENT) points.coerceAtLeast(0) else 0

    internal fun assessMacroAlignment(
        rows: List<TimeframeConfluenceRow>,
        candidateSide: QualifiedSignalSide?
    ): MacroAlignmentStatus {
        if (candidateSide == null || candidateSide == QualifiedSignalSide.WAIT) {
            return MacroAlignmentStatus.UNAVAILABLE
        }
        val byTimeframe = rows.associateBy { it.timeframe }
        val h4 = byTimeframe["H4"] ?: return MacroAlignmentStatus.UNAVAILABLE
        val h1 = byTimeframe["H1"] ?: return MacroAlignmentStatus.UNAVAILABLE
        if (!h4.isReady || !h1.isReady) return MacroAlignmentStatus.UNAVAILABLE

        val expected = when (candidateSide) {
            QualifiedSignalSide.BUY -> ConfluenceBias.BULLISH
            QualifiedSignalSide.SELL -> ConfluenceBias.BEARISH
            QualifiedSignalSide.WAIT -> return MacroAlignmentStatus.UNAVAILABLE
        }
        return if (h4.direction == expected && h1.direction == expected) {
            MacroAlignmentStatus.ALIGNED
        } else {
            MacroAlignmentStatus.NOT_ALIGNED
        }
    }

    internal fun countMidTimeframeConfirmations(
        rows: List<TimeframeConfluenceRow>,
        candidateSide: QualifiedSignalSide?
    ): Int {
        if (candidateSide == null || candidateSide == QualifiedSignalSide.WAIT) return 0
        val expected = when (candidateSide) {
            QualifiedSignalSide.BUY -> ConfluenceBias.BULLISH
            QualifiedSignalSide.SELL -> ConfluenceBias.BEARISH
            QualifiedSignalSide.WAIT -> return 0
        }
        return rows.filter {
            it.timeframe in setOf("M30", "M15") && it.isReady && it.direction == expected
        }.map { it.timeframe }.distinct().size
    }

    internal fun calculateVolatilityExpansionRatio(candles: List<PriceCandle>): Double? {
        val required = VOLATILITY_RECENT_WINDOW + VOLATILITY_BASELINE_WINDOW
        if (candles.size < required) return null
        val recent = candles.takeLast(VOLATILITY_RECENT_WINDOW)
        val baseline = candles.dropLast(VOLATILITY_RECENT_WINDOW).takeLast(VOLATILITY_BASELINE_WINDOW)
        val recentAverage = recent.map { it.high - it.low }.average()
        val baselineAverage = baseline.map { it.high - it.low }.average()
        if (!recentAverage.isFinite() || !baselineAverage.isFinite() || baselineAverage <= 0.0) {
            return null
        }
        return recentAverage / baselineAverage
    }

    internal fun isExtremeVolatilityExpansion(ratio: Double?): Boolean =
        ratio != null && ratio.isFinite() && ratio > MAX_VOLATILITY_EXPANSION_RATIO

    internal fun calculateEntryExtensionDistance(
        side: QualifiedSignalSide,
        entry: Double,
        displacementClose: Double
    ): Double? {
        if (
            side == QualifiedSignalSide.WAIT ||
            !entry.isFinite() || !displacementClose.isFinite() ||
            entry <= 0.0 || displacementClose <= 0.0
        ) return null
        return when (side) {
            QualifiedSignalSide.BUY -> (entry - displacementClose).coerceAtLeast(0.0)
            QualifiedSignalSide.SELL -> (displacementClose - entry).coerceAtLeast(0.0)
            QualifiedSignalSide.WAIT -> null
        }
    }

    internal fun isEntryOverextended(
        extensionDistance: Double?,
        averageRange: Double
    ): Boolean {
        if (
            extensionDistance == null || !extensionDistance.isFinite() ||
            !averageRange.isFinite() || extensionDistance < 0.0 || averageRange < 0.0
        ) return false
        val maximumExtension = max(
            MINIMUM_ENTRY_EXTENSION_DISTANCE,
            averageRange * MAX_ENTRY_EXTENSION_RANGE_MULTIPLE
        )
        return extensionDistance > maximumExtension
    }

    private data class RiskPlan(
        val entry: Double,
        val stop: Double,
        val target: Double,
        val riskReward: Double,
        val targetMethod: String
    )

    fun evaluate(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        confluence: MultiTimeframeConfluenceSnapshot,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L,
        executionProfile: ExecutionCostProfile = ExecutionCostProfile(),
        calendarEvents: List<CalendarEvent> = emptyList(),
        calendarFetchedAtEpochMillis: Long? = null,
        priceConsistency: SpotOhlcConsistencySnapshot? = null,
        dataQualityByTimeframe: Map<String, CandleDataQuality> = emptyMap()
    ): QualifiedSignalSnapshot {
        val m5 = candlesByTimeframe.entries
            .firstOrNull { it.key.equals("M5", ignoreCase = true) }
            ?.value.orEmpty()
        val prepared = QuantDataPipeline.prepare(m5, MarketTimeframe.M5, nowEpochSeconds)
        val completed = prepared.candles
            .filter { it.timestampSeconds + MarketTimeframe.M5.intervalSeconds <= nowEpochSeconds }
            .takeLast(240)
        val latest = completed.lastOrNull()
        // The M5 series above is already validated, sorted and completed. Reuse it
        // across downstream engines instead of repeating OHLC/anomaly scans.
        val structure = MarketStructureEngine.analyzeValidatedCompleted(completed, "M5")
        val zones = PriceZoneEngine.analyzeValidatedCompleted(completed, "M5")
        val context = PriceActionContextEngine.summarize(completed)
        val marketRegime = MarketRegimeEngine.analyzeValidatedCompleted(completed)

        val candidateSide = when (confluence.actionableBias) {
            ConfluenceBias.BULLISH -> QualifiedSignalSide.BUY
            ConfluenceBias.BEARISH -> QualifiedSignalSide.SELL
            ConfluenceBias.NEUTRAL -> null
        }
        val expectedStructureBias = when (candidateSide) {
            QualifiedSignalSide.BUY -> StructureBias.BULLISH
            QualifiedSignalSide.SELL -> StructureBias.BEARISH
            else -> StructureBias.NEUTRAL
        }
        val expectedStructureDirection = when (candidateSide) {
            QualifiedSignalSide.BUY -> StructureDirection.BULLISH
            QualifiedSignalSide.SELL -> StructureDirection.BEARISH
            else -> null
        }
        val expectedZoneDirection = when (candidateSide) {
            QualifiedSignalSide.BUY -> ZoneDirection.BULLISH
            QualifiedSignalSide.SELL -> ZoneDirection.BEARISH
            else -> null
        }

        val requiredRows = confluence.rows.filter {
            it.timeframe in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES
        }
        val allCoreRecent = requiredRows.size == MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.size &&
            requiredRows.all { it.isReady && it.dataFreshness == CandleFreshness.RECENT }
        val confluenceRowsByTimeframe = confluence.rows.associateBy { it.timeframe.trim().uppercase() }
        val confluenceHasCompleteAnomalyReview =
            MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.all { code ->
                confluenceRowsByTimeframe[code]?.anomalyReviewAvailable == true
            }
        val anomalousCoreTimeframes = if (confluenceHasCompleteAnomalyReview) {
            // MTF already prepared each core feed at this exact decision timestamp.
            // Reuse its latest-completed-candle anomaly result and avoid five more
            // full normalization, sorting and anomaly-detection passes.
            MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.filter { code ->
                val row = confluenceRowsByTimeframe[code]
                row?.dataFreshness == CandleFreshness.RECENT &&
                    row.latestCompletedAnomaly != null
            }
        } else {
            // Compatibility fallback for manually constructed or older snapshots.
            MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.mapNotNull { code ->
                val timeframe = MarketTimeframe.fromCode(code) ?: return@mapNotNull null
                val raw = candlesByTimeframe.entries
                    .firstOrNull { it.key.equals(code, ignoreCase = true) }
                    ?.value.orEmpty()
                val completedBars = raw.filter {
                    it.timestampSeconds + timeframe.intervalSeconds <= nowEpochSeconds
                }
                val quality = QuantDataPipeline.prepare(completedBars, timeframe, nowEpochSeconds).quality
                code.takeIf {
                    quality.freshnessAt(nowEpochSeconds) == CandleFreshness.RECENT &&
                        quality.latestCandleAnomaly != null
                }
            }
        }
        val sourceAnomalyGuard = assessH1SourceAnomalyGuard(
            candlesByTimeframe = candlesByTimeframe,
            dataQualityByTimeframe = dataQualityByTimeframe,
            nowEpochSeconds = nowEpochSeconds
        )
        val macroAlignment = assessMacroAlignment(requiredRows, candidateSide)
        val midTimeframeConfirmations = countMidTimeframeConfirmations(requiredRows, candidateSide)

        val latestEvent = structure.latestEvent
        val eventAgeBars = latest?.let { candle ->
            latestEvent?.let {
                ((candle.timestampSeconds - it.candleTimestampSeconds) /
                    MarketTimeframe.M5.intervalSeconds).coerceAtLeast(0L).toInt()
            }
        }
        val eventAligned = expectedStructureDirection != null &&
            latestEvent != null &&
            latestEvent.direction == expectedStructureDirection &&
            latestEvent.type in setOf(StructureEventType.BOS, StructureEventType.CHOCH) &&
            eventAgeBars != null && eventAgeBars <= MAX_EVENT_AGE_BARS

        val latestDisplacement = zones.displacements.maxByOrNull { it.candleTimestampSeconds }
        val displacementAgeBars = latest?.let { candle ->
            latestDisplacement?.let {
                ((candle.timestampSeconds - it.candleTimestampSeconds) /
                    MarketTimeframe.M5.intervalSeconds).coerceAtLeast(0L).toInt()
            }
        }
        val displacementAligned = expectedZoneDirection != null &&
            latestDisplacement?.direction == expectedZoneDirection &&
            displacementAgeBars != null && displacementAgeBars <= MAX_DISPLACEMENT_AGE_BARS

        val entry = latest?.close
        val recentAverageRange = completed.takeLast(20)
            .map { it.high - it.low }
            .average()
            .takeIf { it.isFinite() && it > 0.0 }
            ?: 0.0
        val volatilityExpansionRatio = calculateVolatilityExpansionRatio(completed)
        val volatilityExpansionBlocked = isExtremeVolatilityExpansion(volatilityExpansionRatio)
        val displacementCandle = latestDisplacement?.let { event ->
            completed.firstOrNull { it.timestampSeconds == event.candleTimestampSeconds }
        }
        val entryExtensionDistance = if (
            entry != null && candidateSide != null && displacementAligned && displacementCandle != null
        ) {
            calculateEntryExtensionDistance(candidateSide, entry, displacementCandle.close)
        } else null
        val entryExtensionLimit = max(
            MINIMUM_ENTRY_EXTENSION_DISTANCE,
            recentAverageRange * MAX_ENTRY_EXTENSION_RANGE_MULTIPLE
        )
        val entryOverextended = isEntryOverextended(entryExtensionDistance, recentAverageRange)
        val guardrails = SignalGuardrailSnapshot(
            macroAlignment = macroAlignment,
            midTimeframeConfirmations = midTimeframeConfirmations,
            volatilityExpansionRatio = volatilityExpansionRatio,
            volatilityExpansionBlocked = volatilityExpansionBlocked,
            entryExtensionDistance = entryExtensionDistance,
            entryExtensionLimit = entryExtensionLimit,
            entryOverextended = entryOverextended,
            utcSessionLabel = ExecutionRiskEngine.utcSessionLabel(nowEpochSeconds),
            marketRegime = marketRegime
        )
        val zoneTolerance = max(0.10, recentAverageRange * 0.5)
        val alignedZoneNearPrice = entry != null && expectedZoneDirection != null &&
            zones.activeZones.any { zone ->
                if (zone.direction != expectedZoneDirection) {
                    false
                } else {
                    val distance = when {
                        entry in zone.lowerPrice..zone.upperPrice -> 0.0
                        entry < zone.lowerPrice -> zone.lowerPrice - entry
                        else -> entry - zone.upperPrice
                    }
                    distance <= zoneTolerance
                }
            }

        val latestSweep = structure.latestSweep
        val sweepAgeBars = latest?.let { candle ->
            latestSweep?.let {
                ((candle.timestampSeconds - it.timestampSeconds) /
                    MarketTimeframe.M5.intervalSeconds).coerceAtLeast(0L).toInt()
            }
        }
        val supportiveSweepSide = when (candidateSide) {
            QualifiedSignalSide.BUY -> LiquiditySide.SELL_SIDE
            QualifiedSignalSide.SELL -> LiquiditySide.BUY_SIDE
            else -> null
        }
        val supportiveSweep = supportiveSweepSide != null &&
            latestSweep?.side == supportiveSweepSide &&
            sweepAgeBars != null && sweepAgeBars <= MAX_SWEEP_AGE_BARS
        val regimeDirectionAligned = when (candidateSide) {
            QualifiedSignalSide.BUY -> marketRegime.bias == ConfluenceBias.BULLISH
            QualifiedSignalSide.SELL -> marketRegime.bias == ConfluenceBias.BEARISH
            QualifiedSignalSide.WAIT, null -> false
        }
        val regimeContextConfirmed = supportiveSweep || alignedZoneNearPrice

        val trendAligned = SignalEvidencePolicy.trendMatches(candidateSide, context?.trend)
        val m5Freshness = prepared.quality.freshnessAt(nowEpochSeconds)
        val m5IsRecent = m5Freshness == CandleFreshness.RECENT
        val suppressedEvidence = "Suppressed: M5 candle data is ${m5Freshness.name.lowercase().replace("_", " ")}."
        fun gatedPoints(points: Int) = applyFreshnessGate(points, m5Freshness)
        fun gatedEvidence(evidence: String) = if (m5IsRecent) evidence else suppressedEvidence
        val mtfPoints = if (confluence.isReady && candidateSide != null) {
            (confluence.agreementPercent * 0.30).roundToInt().coerceIn(0, 30)
        } else 0
        val components = listOf(
            SignalScoreComponent(
                "Multi-timeframe agreement",
                gatedPoints(mtfPoints),
                30,
                gatedEvidence(if (confluence.isReady) "${confluence.agreementPercent}% directional agreement" else "Core timeframes are not ready")
            ),
            SignalScoreComponent(
                "M5 market structure",
                gatedPoints(if (structure.isReady && candidateSide != null && structure.bias == expectedStructureBias) 20 else 0),
                20,
                gatedEvidence("M5 structure: ${structure.bias.label}")
            ),
            SignalScoreComponent(
                "Confirmed BOS / CHoCH",
                gatedPoints(if (eventAligned) 15 else 0),
                15,
                gatedEvidence(latestEvent?.let { "${it.type.label} ${it.direction.label}; age ${eventAgeBars ?: "—"} bars" }
                    ?: "No confirmed structure break")
            ),
            SignalScoreComponent(
                "Displacement",
                gatedPoints(if (displacementAligned) 15 else 0),
                15,
                gatedEvidence(latestDisplacement?.let { "${it.direction.label}; age ${displacementAgeBars ?: "—"} bars" }
                    ?: "No completed displacement event")
            ),
            SignalScoreComponent(
                "Active FVG / order block",
                gatedPoints(if (alignedZoneNearPrice) 10 else 0),
                10,
                gatedEvidence(if (alignedZoneNearPrice) "Aligned active zone is near the latest M5 close" else "No nearby active aligned zone")
            ),
            SignalScoreComponent(
                "Liquidity sweep",
                gatedPoints(if (supportiveSweep) 5 else 0),
                5,
                gatedEvidence(latestSweep?.let { "${it.side.shortLabel} sweep; age ${sweepAgeBars ?: "—"} bars" }
                    ?: "No recent sweep")
            ),
            SignalScoreComponent(
                "Raw OHLC direction",
                gatedPoints(if (trendAligned) 5 else 0),
                5,
                gatedEvidence("M5 price-action trend: ${context?.trend ?: "Unavailable"}")
            )
        )
        val score = components.sumOf { it.points }.coerceIn(0, 100)
        val proposedRiskPlan = if (entry != null && candidateSide != null && structure.isReady) {
            buildRiskPlan(candidateSide, entry, structure, recentAverageRange)
        } else null
        val riskPlanValidation = RiskPlanValidationPolicy.assess(
            side = candidateSide ?: QualifiedSignalSide.WAIT,
            entry = proposedRiskPlan?.entry,
            stopLoss = proposedRiskPlan?.stop,
            takeProfit = proposedRiskPlan?.target,
            reportedRiskReward = proposedRiskPlan?.riskReward
        )
        // Only independently validated risk geometry may reach cost analysis or the UI.
        val riskPlan = proposedRiskPlan?.takeIf { riskPlanValidation.isValid }
        val executionCost = ExecutionRiskEngine.assessCosts(
            profile = executionProfile,
            entry = riskPlan?.entry,
            stopLoss = riskPlan?.stop,
            takeProfit = riskPlan?.target
        )
        val newsRisk = ExecutionRiskEngine.assessNewsRisk(
            enabled = executionProfile.newsFilterEnabled,
            events = calendarEvents,
            fetchedAtEpochMillis = calendarFetchedAtEpochMillis,
            nowEpochSeconds = nowEpochSeconds
        )
        val qualifiedGuardrails = guardrails.copy(
            executionCostStatus = executionCost.status,
            estimatedRoundTripCostUsd = executionCost.roundTripCostUsd,
            netRiskReward = executionCost.netRiskReward,
            newsRiskStatus = newsRisk.status,
            newsEventTitle = newsRisk.eventTitle,
            newsMinutesFromEvent = newsRisk.minutesFromEvent
        )

        val sourceFault = MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.firstNotNullOfOrNull { code ->
            val quality = dataQualityByTimeframe[code] ?: return@firstNotNullOfOrNull null
            val integrity = CandleFeedIntegrityPolicy.assess(quality, code)
            when {
                !integrity.isReliable -> integrity.message
                quality.latestCandleAnomaly != null -> "$code source candle is flagged for anomaly review."
                else -> null
            }
        }
        val blockReason = when {
            completed.size < MINIMUM_M5_HISTORY ->
                "Waiting for at least ${MINIMUM_M5_HISTORY} completed M5 candles."
            anomalousCoreTimeframes.isNotEmpty() ->
                "A suspected extreme OHLC candle was detected on ${anomalousCoreTimeframes.joinToString(", ")}. Maintain WAIT until the provider data is reviewed and a clean completed candle arrives."
            sourceAnomalyGuard.status == SourceAnomalyGuardStatus.BLOCKED ->
                sourceAnomalyGuard.detail
            sourceFault != null -> sourceFault
            priceConsistency != null && priceConsistency.status != SpotOhlcConsistencyStatus.CONSISTENT ->
                priceConsistency.message
            !m5IsRecent && confluence.conflictDetected ->
                "M5 candle data is ${m5Freshness.name.lowercase().replace("_", " ")} and the available timeframes also conflict. Maintain WAIT until fresh core candles align."
            !m5IsRecent ->
                "M5 candle data is ${m5Freshness.name.lowercase().replace("_", " ")}. Wait for fresh completed market data."
            confluence.conflictDetected ->
                "Multi-timeframe conflict detected. Maintain WAIT until the core timeframes align."
            !confluence.isReady ->
                confluence.message
            !allCoreRecent ->
                "At least one required timeframe is delayed, stale or not validated. No fresh signal is shown."
            confluence.hierarchy.alignmentStatus == MultiTimeframeAlignmentStatus.UNCONFIRMED ->
                confluence.hierarchy.detail
            candidateSide == null ->
                "No dominant multi-timeframe direction. Maintain WAIT."
            macroAlignment == MacroAlignmentStatus.UNAVAILABLE ->
                "H4/H1 macro confirmation is unavailable. Wait for both higher-timeframe contexts to validate."
            macroAlignment == MacroAlignmentStatus.NOT_ALIGNED ->
                "H4/H1 macro context does not align with the multi-timeframe candidate. Maintain WAIT until both macro timeframes confirm."
            midTimeframeConfirmations < 2 ->
                "Both M30 and M15 must confirm the candidate direction. Maintain WAIT until both middle timeframes align."
            confluence.agreementPercent < MINIMUM_MTF_AGREEMENT ->
                "Directional agreement is below the ${MINIMUM_MTF_AGREEMENT}% qualification threshold."
            !structure.isReady ->
                "M5 confirmed market structure is not ready."
            structure.bias != expectedStructureBias ->
                "M5 structure does not confirm the higher-timeframe direction."
            !eventAligned ->
                "A recent, direction-aligned M5 BOS or CHoCH is required."
            !displacementAligned ->
                "A recent, direction-aligned completed displacement is required."
            volatilityExpansionBlocked ->
                "M5 range expansion is unusually high (${String.format(java.util.Locale.US, "%.2f", volatilityExpansionRatio)}x its prior baseline). Wait for volatility to normalize."
            entryOverextended ->
                "Entry is extended ${String.format(java.util.Locale.US, "%.2f", entryExtensionDistance)} beyond the latest aligned displacement. Wait for a pullback or new setup."
            riskPlan == null ->
                if (riskPlanValidation.status == RiskPlanValidationStatus.INVALID) {
                    "Structural risk plan rejected: ${riskPlanValidation.detail}"
                } else {
                    "No valid structural stop-loss level is available."
                }
            marketRegime.regime == MarketRegime.INSUFFICIENT_DATA ->
                marketRegime.reason
            marketRegime.regime == MarketRegime.HIGH_VOLATILITY ->
                marketRegime.reason
            marketRegime.regime == MarketRegime.COMPRESSION ->
                marketRegime.reason
            marketRegime.regime == MarketRegime.TRENDING && !regimeDirectionAligned ->
                "The M5 regime is trending in the opposite or an unconfirmed direction. Wait for regime bias and the candidate setup to align."
            marketRegime.regime == MarketRegime.RANGING && score < 82 ->
                "Range-bound conditions require a stronger price-action score of at least 82/100."
            marketRegime.regime == MarketRegime.RANGING && !regimeContextConfirmed ->
                "Range-bound conditions require a recent aligned liquidity sweep or nearby directional zone."
            marketRegime.regime == MarketRegime.TRANSITION && score < 80 ->
                "Transition conditions require a stronger price-action score of at least 80/100."
            marketRegime.regime == MarketRegime.TRANSITION && !regimeContextConfirmed ->
                "Transition conditions require a recent aligned liquidity sweep or nearby directional zone."
            executionProfile.costFilterEnabled && executionCost.status == ExecutionCostStatus.INVALID ->
                executionCost.reason
            executionProfile.costFilterEnabled && executionCost.status == ExecutionCostStatus.UNAVAILABLE ->
                executionCost.reason
            executionProfile.costFilterEnabled && executionCost.status == ExecutionCostStatus.EXCESSIVE ->
                executionCost.reason
            executionProfile.newsFilterEnabled && newsRisk.status == NewsRiskStatus.FEED_UNAVAILABLE ->
                "High-impact USD news filter is enabled, but the calendar snapshot is unavailable or stale. Maintain WAIT until it refreshes."
            executionProfile.newsFilterEnabled && newsRisk.status == NewsRiskStatus.BLACKOUT ->
                newsRisk.reason
            score < QUALIFICATION_THRESHOLD ->
                "Price-action score is ${score}/100; at least ${QUALIFICATION_THRESHOLD} is required."
            else -> null
        }

        val qualified = blockReason == null && riskPlan != null && candidateSide != null
        val decision = QualifiedSignalSnapshot(
            side = if (qualified) candidateSide!! else QualifiedSignalSide.WAIT,
            candidateSide = candidateSide,
            scorePercent = score,
            components = components,
            entryPrice = if (qualified) riskPlan?.entry else null,
            stopLoss = if (qualified) riskPlan?.stop else null,
            takeProfit = if (qualified) riskPlan?.target else null,
            riskReward = if (qualified) riskPlan?.riskReward else null,
            targetMethod = if (qualified) riskPlan?.targetMethod else null,
            asOfEpochSeconds = latest?.let { it.timestampSeconds + MarketTimeframe.M5.intervalSeconds },
            reason = blockReason ?: "All qualification gates passed using completed M5 candles, aligned H4/H1 macro context, validated multi-timeframe confirmation and a " + marketRegime.regime.name.lowercase().replace("_", " ") + " regime.",
            warning = "Research and paper-analysis only. Prices are public-feed references, not Market4You bid/ask quotes or executable orders. A score is not a win probability.",
            guardrails = if (qualified) qualifiedGuardrails else qualifiedGuardrails.copy(netRiskReward = null),
            sourceAnomalyGuard = sourceAnomalyGuard,
            riskPlanValidation = riskPlanValidation
        )
        return SignalEvidencePolicy.reviewed(decision, confluence)
    }

    /**
     * Checks H1 source bars that were aggregated into the latest completed H4
     * candle. A source anomaly can be hidden by the wider H4 range threshold
     * and by later clean H1 bars, so it must be reviewed independently.
     */
    private fun assessH1SourceAnomalyGuard(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        dataQualityByTimeframe: Map<String, CandleDataQuality>,
        nowEpochSeconds: Long
    ): SourceAnomalyGuardSnapshot {
        val rawH4 = candlesByTimeframe.entries
            .firstOrNull { it.key.equals("H4", ignoreCase = true) }
            ?.value.orEmpty()
        val preparedH4 = QuantDataPipeline.prepare(rawH4, MarketTimeframe.H4, nowEpochSeconds)
        val latestH4 = preparedH4.candles.lastOrNull {
            it.timestampSeconds + MarketTimeframe.H4.intervalSeconds <= nowEpochSeconds
        } ?: return SourceAnomalyGuardSnapshot(
            status = SourceAnomalyGuardStatus.UNAVAILABLE,
            detail = "H1 source anomaly review is unavailable because no completed H4 candle is available."
        )

        if (preparedH4.quality.freshnessAt(nowEpochSeconds) != CandleFreshness.RECENT) {
            return SourceAnomalyGuardSnapshot(
                status = SourceAnomalyGuardStatus.UNAVAILABLE,
                detail = "H1 source anomaly review is unavailable because the latest completed H4 candle is not recent."
            )
        }

        val suppliedH4Quality = dataQualityByTimeframe.entries
            .firstOrNull { it.key.equals("H4", ignoreCase = true) }
            ?.value
            ?.takeIf { it.lastCandleTimestampSeconds == latestH4.timestampSeconds }

        // Use only completed H1 source bars for both the anomaly fallback and
        // the close-jump baseline. Live provider snapshots can also contain the
        // still-forming H1 candle; replay correctly excludes that candle.
        val rawH1 = candlesByTimeframe.entries
            .firstOrNull { it.key.equals("H1", ignoreCase = true) }
            ?.value.orEmpty()
        val completedH1 = rawH1.filter {
            it.timestampSeconds + MarketTimeframe.H1.intervalSeconds <= nowEpochSeconds
        }
        val completedH1Quality = if (rawH1.isNotEmpty()) {
            QuantDataPipeline.prepare(completedH1, MarketTimeframe.H1, nowEpochSeconds).quality
        } else {
            null
        }
        if (completedH1Quality == null && suppliedH4Quality == null) {
            return SourceAnomalyGuardSnapshot(
                status = SourceAnomalyGuardStatus.UNAVAILABLE,
                detail = "H1 source anomaly review is unavailable because H1 source candles are missing."
            )
        }

        // Either endpoint may expose an anomaly absent from its sibling snapshot.
        val sourceAnomalies = (suppliedH4Quality?.sourceAnomalies.orEmpty() +
            completedH1Quality?.anomalies.orEmpty()).distinctBy { Triple(it.timeframe, it.timestampSeconds, it.type) }
        val sourceCloseJumpBaselineSamples = completedH1Quality?.closeJumpBaselineSamples
            ?: suppliedH4Quality?.sourceCloseJumpBaselineSamples
        val validSourceCount = completedH1Quality?.validSourceCandles
            ?: suppliedH4Quality?.validSourceCandles
            ?: 0

        if (validSourceCount <= CandleAnomalyPolicy.BASELINE_CANDLES) {
            return SourceAnomalyGuardSnapshot(
                status = SourceAnomalyGuardStatus.UNAVAILABLE,
                detail = "H1 source anomaly review has only $validSourceCount valid source candles; at least ${CandleAnomalyPolicy.BASELINE_CANDLES + 1} are required."
            )
        }

        val latestH4End = latestH4.timestampSeconds + MarketTimeframe.H4.intervalSeconds
        val relevantAnomalies = sourceAnomalies.filter { anomaly ->
            anomaly.timeframe.equals("H1", ignoreCase = true) &&
                anomaly.timestampSeconds >= latestH4.timestampSeconds &&
                anomaly.timestampSeconds < latestH4End &&
                anomaly.timestampSeconds + MarketTimeframe.H1.intervalSeconds <= latestH4End
        }
        val latestAnomaly = relevantAnomalies.maxByOrNull { it.timestampSeconds }
        if (latestAnomaly != null) {
            val timestamp = Instant.ofEpochSecond(latestAnomaly.timestampSeconds).toString()
            return SourceAnomalyGuardSnapshot(
                status = SourceAnomalyGuardStatus.BLOCKED,
                detail = "${relevantAnomalies.size} suspected H1 source-candle anomaly record(s) were detected inside the latest completed H4 candle. Latest: ${latestAnomaly.type.label} (${latestAnomaly.severity.label}) at $timestamp. Maintain WAIT until a clean completed H4 source bucket is available.",
                anomaly = latestAnomaly
            )
        }

        val limitedCloseJumpReview = when {
            sourceCloseJumpBaselineSamples == null ->
                "H1 source close-jump baseline sample count is unavailable; range review remains active."
            sourceCloseJumpBaselineSamples < CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES ->
                "H1 source close-jump review has only $sourceCloseJumpBaselineSamples contiguous baseline move(s); at least ${CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES} are required. Range review remains active."
            else -> null
        }
        if (limitedCloseJumpReview != null) {
            return SourceAnomalyGuardSnapshot(
                status = SourceAnomalyGuardStatus.REVIEW,
                detail = "No H1 source anomaly was flagged inside the latest completed H4 candle by the available checks. $limitedCloseJumpReview"
            )
        }

        return SourceAnomalyGuardSnapshot(
            status = SourceAnomalyGuardStatus.CLEAR,
            detail = "No suspected H1 source-candle anomalies were detected inside the latest completed H4 candle."
        )
    }

    /**
     * Removes all directional and score evidence when its source data can no
     * longer be trusted. The decision timestamp and non-directional warning
     * context remain available for diagnostics.
     */
    internal fun invalidateDirectionalSignal(
        snapshot: QualifiedSignalSnapshot,
        reason: String
    ): QualifiedSignalSnapshot = snapshot.copy(
        side = QualifiedSignalSide.WAIT,
        candidateSide = null,
        scorePercent = 0,
        components = snapshot.components.map { component ->
            component.copy(points = 0, evidence = "Suppressed: $reason")
        },
        entryPrice = null,
        stopLoss = null,
        takeProfit = null,
        riskReward = null,
        targetMethod = null,
        reason = reason,
        riskPlanValidation = RiskPlanValidationSnapshot(
            status = RiskPlanValidationStatus.UNAVAILABLE,
            detail = "Risk-plan validation was cleared because the signal was invalidated: $reason"
        ),
        guardrails = snapshot.guardrails.copy(
            macroAlignment = MacroAlignmentStatus.UNAVAILABLE,
            midTimeframeConfirmations = 0,
            volatilityExpansionRatio = null,
            volatilityExpansionBlocked = false,
            entryExtensionDistance = null,
            entryExtensionLimit = null,
            entryOverextended = false,
            marketRegime = MarketRegimeSnapshot()
        )
    )

    /**
     * Prevents an old qualified setup from remaining actionable after its
     * completed M5 decision candle leaves the recent-data window.
     */
    fun expireIfStale(
        snapshot: QualifiedSignalSnapshot,
        nowEpochSeconds: Long
    ): QualifiedSignalSnapshot {
        if (!snapshot.isQualified) return snapshot
        val decisionTime = snapshot.asOfEpochSeconds
        val ageSeconds = decisionTime?.let { nowEpochSeconds - it }
        val reason = when {
            decisionTime == null ->
                "Signal expired: the decision-candle timestamp is unavailable. Refresh market data."
            ageSeconds == null || ageSeconds < 0L ->
                "Signal expired: the decision-candle timestamp is invalid or ahead of the device clock."
            ageSeconds > (MarketTimeframe.M5.recentAfterSeconds - MarketTimeframe.M5.intervalSeconds).coerceAtLeast(0L) ->
                "Signal expired: its completed M5 candle is no longer recent. Refresh market data before evaluating another setup."
            else -> return snapshot
        }
        return invalidateDirectionalSignal(snapshot, reason)
    }

    fun replayHistorical(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L,
        maxEvaluationPoints: Int = DEFAULT_MAX_REPLAY_POINTS,
        executionProfile: ExecutionCostProfile = ExecutionCostProfile()
    ): HistoricalValidationSnapshot {
        val rawM5 = candlesByTimeframe.entries
            .firstOrNull { it.key.equals("M5", ignoreCase = true) }
            ?.value.orEmpty()
        val preparedM5 = QuantDataPipeline.prepare(rawM5, MarketTimeframe.M5, nowEpochSeconds)
        val m5 = preparedM5.candles
            .filter { it.timestampSeconds + MarketTimeframe.M5.intervalSeconds <= nowEpochSeconds }
        val startIndex = maxOf(MINIMUM_M5_HISTORY, (m5.size * 0.70).toInt())
        val lastEntryIndex = m5.size - FORWARD_HORIZON_BARS - 1

        if (m5.size < 120 || startIndex > lastEntryIndex || maxEvaluationPoints <= 0) {
            return HistoricalValidationSnapshot(
                evaluationPoints = 0,
                qualifiedSignals = 0,
                wins = 0,
                losses = 0,
                expired = 0,
                ambiguous = 0,
                winRatePercent = null,
                isReady = false,
                outOfSampleStartEpochSeconds = m5.getOrNull(startIndex)?.timestampSeconds,
                outOfSampleEndEpochSeconds = m5.getOrNull(lastEntryIndex)?.timestampSeconds,
                message = "Insufficient completed M5 history for a rolling out-of-sample replay. At least 120 completed candles are required.",
                warning = "No historical win rate is estimated from an insufficient sample.",
                sourceCandlesReceived = preparedM5.quality.sourceCandlesReceived,
                rejectedSourceCandles = preparedM5.quality.rejectedSourceCandles,
                duplicateSourceCandles = preparedM5.quality.duplicateSourceCandles,
                potentialMissingIntervals = preparedM5.quality.potentialMissingCandles
            )
        }

        val eligiblePoints = lastEntryIndex - startIndex + 1
        val stride = ceil(eligiblePoints.toDouble() / maxEvaluationPoints.toDouble())
            .toInt()
            .coerceAtLeast(1)
        var index = startIndex
        var evaluationPoints = 0
        var qualifiedSignals = 0
        var wins = 0
        var losses = 0
        var expired = 0
        var ambiguous = 0
        var dataGaps = 0
        val regimeCounters = linkedMapOf<MarketRegime, MutableRegimeReplayCounters>()

        while (index <= lastEntryIndex && evaluationPoints < maxEvaluationPoints) {
            val decisionTime = m5[index].timestampSeconds + MarketTimeframe.M5.intervalSeconds
            val historicalData = completedCandlesAt(candlesByTimeframe, decisionTime)
            val signal = evaluateHistoricalDecision(
                candlesByTimeframe = historicalData,
                decisionTimeEpochSeconds = decisionTime,
                executionProfile = executionProfile
            ).signal
            evaluationPoints += 1
            val regimeCounter = regimeCounters.getOrPut(signal.guardrails.marketRegime.regime) {
                MutableRegimeReplayCounters()
            }
            regimeCounter.evaluations += 1

            if (signal.isQualified) {
                qualifiedSignals += 1
                regimeCounter.qualifiedSignals += 1
                val future = m5.subList(
                    index + 1,
                    minOf(index + 1 + FORWARD_HORIZON_BARS, m5.size)
                )
                val outcome = resolveHistoricalOutcome(
                    side = signal.side,
                    entry = signal.entryPrice!!,
                    stopLoss = signal.stopLoss!!,
                    takeProfit = signal.takeProfit!!,
                    futureCandles = future,
                    decisionTimeEpochSeconds = decisionTime
                )
                when (outcome.outcome) {
                    HistoricalOutcome.WIN -> {
                        wins += 1
                        regimeCounter.wins += 1
                    }
                    HistoricalOutcome.LOSS -> {
                        losses += 1
                        regimeCounter.losses += 1
                    }
                    HistoricalOutcome.EXPIRED -> {
                        expired += 1
                        regimeCounter.expired += 1
                    }
                    HistoricalOutcome.AMBIGUOUS -> {
                        ambiguous += 1
                        regimeCounter.ambiguous += 1
                    }
                    HistoricalOutcome.DATA_GAP -> {
                        dataGaps += 1
                        regimeCounter.dataGaps += 1
                    }
                }
                index += maxOf(stride, outcome.barsHeld + 1)
            } else {
                index += stride
            }
        }

        val resolved = wins + losses
        val winRate = if (resolved >= MINIMUM_RESOLVED_FOR_WIN_RATE) {
            (wins.toDouble() / resolved.toDouble() * 100.0).roundToInt()
        } else null
        val gapNote = if (dataGaps > 0) {
            " ${dataGaps} setup outcome(s) were excluded because a short or inconsistent M5 data gap interrupted the forward window."
        } else {
            ""
        }
        val message = when {
            qualifiedSignals == 0 ->
                "No qualified setups were found in the out-of-sample replay window. No win rate is displayed."
            winRate == null ->
                "${qualifiedSignals} historical setup(s) found; ${resolved} resolved outcome(s). At least ${MINIMUM_RESOLVED_FOR_WIN_RATE} resolved outcomes are required before displaying a win rate.$gapNote"
            else ->
                "Out-of-sample replay: ${winRate}% historical hit rate across ${resolved} resolved setups.$gapNote This is descriptive history, not a forecast."
        }

        return HistoricalValidationSnapshot(
            evaluationPoints = evaluationPoints,
            qualifiedSignals = qualifiedSignals,
            wins = wins,
            losses = losses,
            expired = expired,
            ambiguous = ambiguous,
            winRatePercent = winRate,
            isReady = true,
            outOfSampleStartEpochSeconds = m5.getOrNull(startIndex)?.timestampSeconds,
            outOfSampleEndEpochSeconds = m5.getOrNull(lastEntryIndex)?.timestampSeconds,
            message = message,
            warning = "Rolling out-of-sample OHLC replay; each decision uses only candles completed at that time. Short M5 gaps (more than 1.5 and up to 6 intervals), invalid bars or non-chronological timestamps before an outcome are excluded as DATA GAP, not counted as wins or losses. Larger gaps are treated as possible session closures under the existing OHLC policy. Same-candle stop/target touches remain ambiguous. Manual spread/slippage filtering is applied when enabled; historical news blackout is not replayed because a timestamped historical calendar archive is unavailable. Public historical data may be delayed or incomplete.",
            regimeStatistics = regimeCounters.map { (regime, counters) ->
                RegimeReplayStatistics(
                    regime = regime,
                    evaluations = counters.evaluations,
                    qualifiedSignals = counters.qualifiedSignals,
                    wins = counters.wins,
                    losses = counters.losses,
                    expired = counters.expired,
                    ambiguous = counters.ambiguous,
                    dataGaps = counters.dataGaps
                )
            }.sortedByDescending { it.evaluations },
            dataGaps = dataGaps,
            sourceCandlesReceived = preparedM5.quality.sourceCandlesReceived,
            rejectedSourceCandles = preparedM5.quality.rejectedSourceCandles,
            duplicateSourceCandles = preparedM5.quality.duplicateSourceCandles,
            potentialMissingIntervals = preparedM5.quality.potentialMissingCandles
        )
    }

    internal fun completedCandlesAt(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        decisionTimeEpochSeconds: Long
    ): Map<String, List<PriceCandle>> = buildMap {
        candlesByTimeframe.forEach { (code, candles) ->
            val timeframe = MarketTimeframe.fromCode(code) ?: return@forEach
            put(
                timeframe.code,
                candles.filter {
                    it.timestampSeconds + timeframe.intervalSeconds <= decisionTimeEpochSeconds
                }
            )
        }
    }

    internal fun resolveHistoricalOutcome(
        side: QualifiedSignalSide,
        entry: Double,
        stopLoss: Double,
        takeProfit: Double,
        futureCandles: List<PriceCandle>,
        decisionTimeEpochSeconds: Long? = null
    ): HistoricalTradeResult {
        require(side != QualifiedSignalSide.WAIT)
        require(entry.isFinite() && stopLoss.isFinite() && takeProfit.isFinite())
        require(entry > 0.0 && stopLoss > 0.0 && takeProfit > 0.0)

        val intervalSeconds = MarketTimeframe.M5.intervalSeconds
        val maximumContinuousDelta = intervalSeconds * 3L / 2L
        val maximumShortGapDelta = intervalSeconds * 6L
        var previousTimestamp = decisionTimeEpochSeconds

        for ((index, candle) in futureCandles.withIndex()) {
            val validOhlc = candle.timestampSeconds > 0L &&
                candle.open.isFinite() && candle.high.isFinite() &&
                candle.low.isFinite() && candle.close.isFinite() &&
                candle.open > 0.0 && candle.high > 0.0 &&
                candle.low > 0.0 && candle.close > 0.0 &&
                candle.volume.isFinite() && candle.volume >= 0.0 &&
                candle.high >= maxOf(candle.open, candle.close) &&
                candle.low <= minOf(candle.open, candle.close) &&
                candle.high >= candle.low
            if (!validOhlc) {
                return HistoricalTradeResult(HistoricalOutcome.DATA_GAP, index)
            }

            previousTimestamp?.let { previous ->
                val delta = candle.timestampSeconds - previous
                val isOutOfOrderOrDuplicate = delta <= 0L
                val isShortMissingInterval = delta > maximumContinuousDelta &&
                    delta <= maximumShortGapDelta
                if (isOutOfOrderOrDuplicate || isShortMissingInterval) {
                    return HistoricalTradeResult(HistoricalOutcome.DATA_GAP, index)
                }
            }

            val stopHit = when (side) {
                QualifiedSignalSide.BUY -> candle.low <= stopLoss
                QualifiedSignalSide.SELL -> candle.high >= stopLoss
                QualifiedSignalSide.WAIT -> false
            }
            val targetHit = when (side) {
                QualifiedSignalSide.BUY -> candle.high >= takeProfit
                QualifiedSignalSide.SELL -> candle.low <= takeProfit
                QualifiedSignalSide.WAIT -> false
            }
            val gapThroughStop = when (side) {
                QualifiedSignalSide.BUY -> candle.open <= stopLoss
                QualifiedSignalSide.SELL -> candle.open >= stopLoss
                QualifiedSignalSide.WAIT -> false
            }
            val gapThroughTarget = when (side) {
                QualifiedSignalSide.BUY -> candle.open >= takeProfit
                QualifiedSignalSide.SELL -> candle.open <= takeProfit
                QualifiedSignalSide.WAIT -> false
            }

            val outcome = when {
                gapThroughStop -> HistoricalOutcome.LOSS
                gapThroughTarget -> HistoricalOutcome.WIN
                stopHit && targetHit -> HistoricalOutcome.AMBIGUOUS
                stopHit -> HistoricalOutcome.LOSS
                targetHit -> HistoricalOutcome.WIN
                else -> null
            }
            if (outcome != null) return HistoricalTradeResult(outcome, index + 1)
            previousTimestamp = candle.timestampSeconds
        }
        return HistoricalTradeResult(HistoricalOutcome.EXPIRED, futureCandles.size)
    }

    internal fun isAcceptableStopDistance(
        riskDistance: Double,
        averageRange: Double
    ): Boolean {
        if (!riskDistance.isFinite() || !averageRange.isFinite() ||
            riskDistance <= 0.0 || averageRange < 0.0
        ) return false
        val maximumDistance = max(
            MINIMUM_MAX_STOP_DISTANCE,
            averageRange * MAX_STOP_DISTANCE_RANGE_MULTIPLE
        )
        return riskDistance <= maximumDistance
    }

    private fun buildRiskPlan(
        side: QualifiedSignalSide,
        entry: Double,
        structure: MarketStructureSnapshot,
        averageRange: Double
    ): RiskPlan? {
        if (side == QualifiedSignalSide.WAIT || !entry.isFinite() || entry <= 0.0) return null
        val buffer = max(MINIMUM_STOP_DISTANCE, averageRange * 0.10)
        val stopReference = when (side) {
            QualifiedSignalSide.BUY -> structure.swingLows
                .filter { it.price < entry }
                .maxByOrNull { it.price }
                ?.price
            QualifiedSignalSide.SELL -> structure.swingHighs
                .filter { it.price > entry }
                .minByOrNull { it.price }
                ?.price
            QualifiedSignalSide.WAIT -> null
        } ?: return null

        val stop = when (side) {
            QualifiedSignalSide.BUY -> stopReference - buffer
            QualifiedSignalSide.SELL -> stopReference + buffer
            QualifiedSignalSide.WAIT -> return null
        }
        val risk = abs(entry - stop)
        if (!risk.isFinite() || risk < MINIMUM_STOP_DISTANCE ||
            !isAcceptableStopDistance(risk, averageRange)
        ) return null

        val liquidityTarget = when (side) {
            QualifiedSignalSide.BUY -> structure.liquidityPools
                .filter { it.side == LiquiditySide.BUY_SIDE && it.price > entry }
                .map { it.price }
                .filter { (it - entry) / risk >= MINIMUM_TARGET_R }
                .minOrNull()
            QualifiedSignalSide.SELL -> structure.liquidityPools
                .filter { it.side == LiquiditySide.SELL_SIDE && it.price < entry }
                .map { it.price }
                .filter { (entry - it) / risk >= MINIMUM_TARGET_R }
                .maxOrNull()
            QualifiedSignalSide.WAIT -> null
        }
        val target = liquidityTarget ?: when (side) {
            QualifiedSignalSide.BUY -> entry + risk * FALLBACK_TARGET_R
            QualifiedSignalSide.SELL -> entry - risk * FALLBACK_TARGET_R
            QualifiedSignalSide.WAIT -> return null
        }
        val reward = abs(target - entry)
        val riskReward = reward / risk
        if (!riskReward.isFinite() || riskReward < MINIMUM_TARGET_R) return null

        return RiskPlan(
            entry = entry,
            stop = stop,
            target = target,
            riskReward = riskReward,
            targetMethod = if (liquidityTarget != null) "Nearest qualifying opposing liquidity pool" else "1.8R planning target"
        )
    }
}
