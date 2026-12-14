package com.goldai.mobile

import kotlin.math.roundToInt

internal enum class ConfluenceBias(val label: String) {
    BULLISH("Bullish"),
    BEARISH("Bearish"),
    NEUTRAL("Neutral")
}

internal enum class MultiTimeframeAlignmentStatus {
    CONFIRMED,
    UNCONFIRMED,
    CONFLICTED,
    UNAVAILABLE
}

internal enum class MultiTimeframeConflictType(val label: String) {
    WEIGHTED_DIVERGENCE("weighted directional divergence"),
    MACRO_SPLIT("H4/H1 macro split"),
    CONFIRMATION_SPLIT("M30/M15 confirmation split"),
    MACRO_CONFIRMATION_OPPOSITION("macro and confirmation layers oppose"),
    SETUP_COUNTERTREND("M5 setup opposes the macro direction"),
    STRUCTURE_DIRECTION_MISMATCH("structure and composite direction disagree")
}

internal data class MultiTimeframeHierarchySnapshot(
    val macroBias: ConfluenceBias = ConfluenceBias.NEUTRAL,
    val confirmationBias: ConfluenceBias = ConfluenceBias.NEUTRAL,
    val setupBias: ConfluenceBias = ConfluenceBias.NEUTRAL,
    val alignmentStatus: MultiTimeframeAlignmentStatus = MultiTimeframeAlignmentStatus.UNAVAILABLE,
    val conflictTypes: List<MultiTimeframeConflictType> = emptyList(),
    val conflictTimeframes: List<String> = emptyList(),
    val isFullyAligned: Boolean = false,
    val detail: String = "Multi-timeframe hierarchy is unavailable until all five core timeframes have recent completed candles."
)

internal data class TimeframeConfluenceRow(
    val timeframe: String,
    val role: String,
    val weight: Double,
    val structureBias: StructureBias,
    val priceActionTrend: String,
    val latestEventLabel: String,
    val activeBullishZones: Int,
    val activeBearishZones: Int,
    val latestSweepLabel: String,
    val confirmedCandleCount: Int,
    val dataFreshness: CandleFreshness,
    val normalizedScore: Double,
    val direction: ConfluenceBias,
    val isReady: Boolean,
    val lastCompletedCandleTimestampSeconds: Long? = null,
    // Carries the exact anomaly review produced while this timeframe was prepared.
    // Manual/legacy snapshots default to unavailable and retain the safe fallback path.
    val anomalyReviewAvailable: Boolean = false,
    val latestCompletedAnomaly: CandleAnomaly? = null,
    val feedIntegrity: CandleFeedIntegritySnapshot? = null
)

internal data class MultiTimeframeConfluenceSnapshot(
    val rows: List<TimeframeConfluenceRow>,
    val bias: ConfluenceBias,
    val agreementPercent: Int,
    val bullishTimeframeCount: Int,
    val bearishTimeframeCount: Int,
    val readyTimeframeCount: Int,
    val requiredTimeframeCount: Int,
    val conflictDetected: Boolean,
    val isReady: Boolean,
    val message: String,
    val warning: String,
    val hierarchy: MultiTimeframeHierarchySnapshot = MultiTimeframeHierarchySnapshot()
) {
    /**
     * Weighted context remains available for research, but it is actionable
     * only when every required core timeframe is ready and no directional
     * conflict is detected.
     */
    val hasRecentCoreData: Boolean
        get() = isReady && REQUIRED_TIMEFRAMES.all { code ->
            rows.any { it.timeframe == code && it.isReady && it.dataFreshness == CandleFreshness.RECENT }
        }

    val actionableBias: ConfluenceBias
        get() = if (hasRecentCoreData && !conflictDetected && hierarchy.isFullyAligned) bias else ConfluenceBias.NEUTRAL

    val readyRequiredTimeframeCount: Int
        get() = rows.count { it.timeframe in REQUIRED_TIMEFRAMES && it.isReady }

    val missingRequiredTimeframes: List<String>
        get() = rows.filter { it.timeframe in REQUIRED_TIMEFRAMES && !it.isReady }
            .map { it.timeframe }

    companion object {
        val REQUIRED_TIMEFRAMES = listOf("H4", "H1", "M30", "M15", "M5")
    }
}

/**
 * Multi-timeframe price-action context using completed, validated OHLC candles.
 *
 * H4/H1 define macro context, M30/M15 provide confirmation, M5 provides setup
 * context and M1 is optional entry refinement. No EMA, RSI, MACD or other
 * lagging indicator is used. This engine reports confluence only; it does not
 * create BUY/SELL instructions or a probability of winning.
 */
internal object MultiTimeframeConfluenceEngine {
    private data class Spec(
        val code: String,
        val role: String,
        val weight: Double,
        val required: Boolean
    )

    private val specs = listOf(
        Spec("H4", "Macro context", 4.0, true),
        Spec("H1", "Primary context", 3.0, true),
        Spec("M30", "Confirmation", 2.0, true),
        Spec("M15", "Confirmation", 2.0, true),
        Spec("M5", "Setup context", 1.5, true),
        Spec("M1", "Entry refinement", 0.5, false)
    )

    private const val MAX_ABSOLUTE_SCORE = 2.5
    private const val DIRECTION_THRESHOLD = 0.12
    private const val CONFLICT_SHARE_THRESHOLD = 0.20

    fun analyze(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L
    ): MultiTimeframeConfluenceSnapshot {
        val normalizedCandles = candlesByTimeframe.entries.associate {
            it.key.trim().uppercase() to it.value
        }

        val rows = specs.map { spec ->
            val timeframe = MarketTimeframe.fromCode(spec.code)!!
            val raw = normalizedCandles[spec.code].orEmpty()
            val prepared = QuantDataPipeline.prepare(raw, timeframe, nowEpochSeconds)
            val validated = prepared.candles
            val completed = validated.filter {
                it.timestampSeconds + timeframe.intervalSeconds <= nowEpochSeconds
            }

            val structure = MarketStructureEngine.analyzeValidatedCompleted(completed, spec.code)
            val zones = PriceZoneEngine.analyzeValidatedCompleted(completed, spec.code)
            val context = PriceActionContextEngine.summarize(completed)
            val activeZones = zones.activeZones
            val bullishZones = activeZones.count { it.direction == ZoneDirection.BULLISH }
            val bearishZones = activeZones.count { it.direction == ZoneDirection.BEARISH }
            val event = structure.latestEvent
            val sweep = structure.latestSweep

            val structureScore = when (structure.bias) {
                StructureBias.BULLISH -> 1.0
                StructureBias.BEARISH -> -1.0
                StructureBias.NEUTRAL -> 0.0
            }
            val contextScore = when (context?.trend) {
                "Bullish" -> 0.5
                "Bearish" -> -0.5
                else -> 0.0
            }
            val eventScore = when (event?.direction) {
                StructureDirection.BULLISH -> 0.5
                StructureDirection.BEARISH -> -0.5
                null -> 0.0
            }
            val zoneScore = when {
                bullishZones > bearishZones -> 0.25
                bearishZones > bullishZones -> -0.25
                else -> 0.0
            }
            // A sell-side sweep followed by a close back above its level is
            // a bullish liquidity-reclaim proxy; buy-side is the reverse.
            val sweepScore = when (sweep?.side) {
                LiquiditySide.SELL_SIDE -> 0.25
                LiquiditySide.BUY_SIDE -> -0.25
                null -> 0.0
            }

            val rawScore = structureScore + contextScore + eventScore + zoneScore + sweepScore
            val normalizedScore = (rawScore / MAX_ABSOLUTE_SCORE).coerceIn(-1.0, 1.0)
            val direction = when {
                normalizedScore >= DIRECTION_THRESHOLD -> ConfluenceBias.BULLISH
                normalizedScore <= -DIRECTION_THRESHOLD -> ConfluenceBias.BEARISH
                else -> ConfluenceBias.NEUTRAL
            }
            val completedCandleFreshness = prepared.quality.freshnessAt(nowEpochSeconds)
            val feedIntegrity = CandleFeedIntegrityPolicy.assess(prepared.quality, spec.code)
            val ready = structure.isReady && zones.isReady && context != null &&
                feedIntegrity.isReliable &&
                completedCandleFreshness in setOf(CandleFreshness.RECENT, CandleFreshness.DELAYED)

            TimeframeConfluenceRow(
                timeframe = spec.code,
                role = spec.role,
                weight = spec.weight,
                structureBias = structure.bias,
                priceActionTrend = context?.trend ?: "Unavailable",
                latestEventLabel = event?.let { "${it.type.label} ${it.direction.label}" } ?: "No confirmed break",
                activeBullishZones = bullishZones,
                activeBearishZones = bearishZones,
                latestSweepLabel = sweep?.let { "${it.side.shortLabel} sweep" } ?: "No recent sweep",
                confirmedCandleCount = structure.confirmedCandleCount,
                dataFreshness = completedCandleFreshness,
                normalizedScore = normalizedScore,
                direction = direction,
                isReady = ready,
                lastCompletedCandleTimestampSeconds = prepared.quality.lastCompletedCandleTimestampSeconds,
                anomalyReviewAvailable = true,
                latestCompletedAnomaly = prepared.quality.latestCandleAnomaly,
                feedIntegrity = feedIntegrity
            )
        }

        val readyRows = rows.filter { it.isReady }
        val totalWeight = readyRows.sumOf { it.weight }
        val weightedScore = if (totalWeight > 0.0) {
            readyRows.sumOf { it.normalizedScore * it.weight } / totalWeight
        } else 0.0
        val bullishWeight = readyRows.filter { it.direction == ConfluenceBias.BULLISH }.sumOf { it.weight }
        val bearishWeight = readyRows.filter { it.direction == ConfluenceBias.BEARISH }.sumOf { it.weight }
        val bias = when {
            weightedScore >= DIRECTION_THRESHOLD -> ConfluenceBias.BULLISH
            weightedScore <= -DIRECTION_THRESHOLD -> ConfluenceBias.BEARISH
            else -> ConfluenceBias.NEUTRAL
        }
        val agreement = if (totalWeight > 0.0) {
            (maxOf(bullishWeight, bearishWeight) / totalWeight * 100.0).roundToInt().coerceIn(0, 100)
        } else 0
        val requiredRows = rows.filter { it.timeframe in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES }
        val allRequiredReady = requiredRows.size == MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.size &&
            requiredRows.all { it.isReady }
        val allCoreRecent = allRequiredReady &&
            requiredRows.all { it.dataFreshness == CandleFreshness.RECENT }
        // The five core timeframes are evaluated as a hierarchy:
        // H4/H1 macro -> M30/M15 confirmation -> M5 setup.
        // M1 remains optional and cannot repair or overrule a core-layer conflict.
        val rowsByTimeframe = requiredRows.associateBy { it.timeframe }
        val h4 = rowsByTimeframe["H4"]
        val h1 = rowsByTimeframe["H1"]
        val m30 = rowsByTimeframe["M30"]
        val m15 = rowsByTimeframe["M15"]
        val m5 = rowsByTimeframe["M5"]

        fun sameDirectionalBias(first: TimeframeConfluenceRow?, second: TimeframeConfluenceRow?): ConfluenceBias {
            if (first?.isReady != true || second?.isReady != true) return ConfluenceBias.NEUTRAL
            return if (
                first.direction != ConfluenceBias.NEUTRAL &&
                first.direction == second.direction
            ) first.direction else ConfluenceBias.NEUTRAL
        }

        val macroBias = sameDirectionalBias(h4, h1)
        val confirmationBias = sameDirectionalBias(m30, m15)
        val setupBias = m5?.takeIf { it.isReady }?.direction ?: ConfluenceBias.NEUTRAL

        // Preserve the original weighted-divergence veto and add explicit
        // hierarchy/structure conflict detection. These become authoritative
        // only when all five core feeds are recent and fully validated.
        val weightedConflict = allCoreRecent && totalWeight > 0.0 &&
            bullishWeight >= totalWeight * CONFLICT_SHARE_THRESHOLD &&
            bearishWeight >= totalWeight * CONFLICT_SHARE_THRESHOLD
        val conflictTypes = mutableListOf<MultiTimeframeConflictType>()
        val conflictTimeframes = linkedSetOf<String>()
        if (allCoreRecent) {
            val h4Direction = h4?.direction
            val h1Direction = h1?.direction
            val macroSplit =
                (h4Direction == ConfluenceBias.BULLISH || h4Direction == ConfluenceBias.BEARISH) &&
                (h1Direction == ConfluenceBias.BULLISH || h1Direction == ConfluenceBias.BEARISH) &&
                h4Direction != h1Direction
            if (macroSplit) {
                conflictTypes += MultiTimeframeConflictType.MACRO_SPLIT
                conflictTimeframes += listOf("H4", "H1")
            }

            val m30Direction = m30?.direction
            val m15Direction = m15?.direction
            val confirmationSplit =
                (m30Direction == ConfluenceBias.BULLISH || m30Direction == ConfluenceBias.BEARISH) &&
                (m15Direction == ConfluenceBias.BULLISH || m15Direction == ConfluenceBias.BEARISH) &&
                m30Direction != m15Direction
            if (confirmationSplit) {
                conflictTypes += MultiTimeframeConflictType.CONFIRMATION_SPLIT
                conflictTimeframes += listOf("M30", "M15")
            }

            if (
                macroBias != ConfluenceBias.NEUTRAL &&
                confirmationBias != ConfluenceBias.NEUTRAL &&
                macroBias != confirmationBias
            ) {
                conflictTypes += MultiTimeframeConflictType.MACRO_CONFIRMATION_OPPOSITION
                conflictTimeframes += listOf("H4", "H1", "M30", "M15")
            }

            if (
                macroBias != ConfluenceBias.NEUTRAL &&
                setupBias != ConfluenceBias.NEUTRAL &&
                setupBias != macroBias
            ) {
                conflictTypes += MultiTimeframeConflictType.SETUP_COUNTERTREND
                conflictTimeframes += listOf("H4", "H1", "M5")
            }

            val structureMismatches = requiredRows.filter { row ->
                val structureDirection = when (row.structureBias) {
                    StructureBias.BULLISH -> ConfluenceBias.BULLISH
                    StructureBias.BEARISH -> ConfluenceBias.BEARISH
                    StructureBias.NEUTRAL -> ConfluenceBias.NEUTRAL
                }
                structureDirection != ConfluenceBias.NEUTRAL &&
                    row.direction != ConfluenceBias.NEUTRAL &&
                    structureDirection != row.direction
            }
            if (structureMismatches.isNotEmpty()) {
                conflictTypes += MultiTimeframeConflictType.STRUCTURE_DIRECTION_MISMATCH
                conflictTimeframes += structureMismatches.map { it.timeframe }
            }

            if (weightedConflict) {
                conflictTypes += MultiTimeframeConflictType.WEIGHTED_DIVERGENCE
                conflictTimeframes += requiredRows
                    .filter { it.direction == ConfluenceBias.BULLISH || it.direction == ConfluenceBias.BEARISH }
                    .map { it.timeframe }
            }
        }

        val hierarchyConflict = allCoreRecent && conflictTypes.isNotEmpty()
        val hierarchyFullyAligned = allCoreRecent &&
            macroBias != ConfluenceBias.NEUTRAL &&
            confirmationBias == macroBias &&
            setupBias == macroBias &&
            bias == macroBias &&
            !hierarchyConflict
        val hierarchyStatus = when {
            !allCoreRecent -> MultiTimeframeAlignmentStatus.UNAVAILABLE
            hierarchyConflict -> MultiTimeframeAlignmentStatus.CONFLICTED
            hierarchyFullyAligned -> MultiTimeframeAlignmentStatus.CONFIRMED
            else -> MultiTimeframeAlignmentStatus.UNCONFIRMED
        }
        val hierarchyDetail = when {
            !allCoreRecent ->
                "MTF hierarchy unavailable: all five core timeframes must have recent, completed and validated candles."
            hierarchyConflict -> {
                val labels = conflictTypes.distinct().joinToString(", ") { it.label }
                val frames = conflictTimeframes.joinToString("/")
                "MTF conflict: $labels${if (frames.isNotBlank()) " ($frames)" else ""}. Directional confirmation is invalidated; maintain WAIT until the five core timeframes realign."
            }
            macroBias == ConfluenceBias.NEUTRAL ->
                "H4/H1 macro layer is not aligned. Both higher timeframes must confirm the same directional bias."
            confirmationBias == ConfluenceBias.NEUTRAL ->
                "M30/M15 confirmation layer is incomplete. Both middle timeframes must confirm the macro direction."
            setupBias == ConfluenceBias.NEUTRAL ->
                "M5 setup layer is neutral. Wait for a completed M5 direction that confirms the macro and confirmation layers."
            setupBias != macroBias ->
                "M5 setup direction does not confirm the H4/H1 macro direction. Maintain WAIT."
            bias != macroBias ->
                "Weighted multi-timeframe bias does not match the H4/H1, M30/M15 and M5 hierarchy. Maintain WAIT."
            else ->
                "H4/H1 macro, M30/M15 confirmation and M5 setup are aligned."
        }
        val hierarchy = MultiTimeframeHierarchySnapshot(
            macroBias = macroBias,
            confirmationBias = confirmationBias,
            setupBias = setupBias,
            alignmentStatus = hierarchyStatus,
            conflictTypes = conflictTypes.distinct(),
            conflictTimeframes = conflictTimeframes.toList(),
            isFullyAligned = hierarchyFullyAligned,
            detail = hierarchyDetail
        )
        val conflict = hierarchyConflict
        val integrityProblems = rows.filter { row ->
            row.timeframe in MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES &&
                row.feedIntegrity?.let {
                    !it.isReliable && it.status != CandleFeedIntegrityStatus.NO_DATA
                } == true
        }

        val message = when {
            integrityProblems.isNotEmpty() -> {
                val details = integrityProblems.joinToString("; ") { row ->
                    row.feedIntegrity?.message ?: row.timeframe + " integrity evidence is unavailable."
                }
                "Market-data integrity gate: $details Wait for a complete, consistent provider snapshot before directional analysis."
            }
            !allRequiredReady -> {
                val missing = requiredRows.filter { !it.isReady }.joinToString(", ") { it.timeframe }
                "Waiting for completed, validated candles on: $missing."
            }
            conflict -> hierarchy.detail
            !hierarchy.isFullyAligned -> hierarchy.detail
            bias == ConfluenceBias.NEUTRAL -> "No dominant multi-timeframe direction. Price-action evidence is mixed or sideways; maintain WAIT."
            readyRows.any { it.dataFreshness == CandleFreshness.DELAYED } ->
                "${bias.label} context across ${readyRows.size} timeframes, but some reference candles are delayed. This is not a trade signal."
            else -> "${bias.label} context across ${readyRows.size} validated timeframes with ${agreement}% directional agreement. This is not a trade signal."
        }

        return MultiTimeframeConfluenceSnapshot(
            rows = rows,
            bias = bias,
            agreementPercent = agreement,
            bullishTimeframeCount = readyRows.count { it.direction == ConfluenceBias.BULLISH },
            bearishTimeframeCount = readyRows.count { it.direction == ConfluenceBias.BEARISH },
            readyTimeframeCount = readyRows.size,
            requiredTimeframeCount = MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.size,
            conflictDetected = conflict,
            isReady = allRequiredReady,
            message = message,
            warning = "Weighted scores summarize completed OHLC structure, raw price movement, active FVG/OB zones and sweep context. BUY/SELL requires aligned H4/H1 macro, both M30/M15 confirmations and M5 setup. Recent candle gaps, conflicting duplicates and cross-layer structure conflicts fail closed. Agreement is not confidence, win probability or a BUY/SELL trigger.",
            hierarchy = hierarchy
        )
    }
}
