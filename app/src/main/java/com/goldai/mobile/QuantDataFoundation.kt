package com.goldai.mobile

/**
 * Canonical candle intervals used by every quantitative module.
 * Freshness thresholds are diagnostic windows, not exchange-session calendars.
 */
internal enum class MarketTimeframe(
    val code: String,
    val intervalSeconds: Long,
    val recentAfterSeconds: Long
) {
    M1("M1", 60L, 300L),
    M5("M5", 300L, 900L),
    M15("M15", 900L, 2_700L),
    M30("M30", 1_800L, 5_400L),
    H1("H1", 3_600L, 10_800L),
    H4("H4", 14_400L, 43_200L),
    D1("D1", 86_400L, 172_800L);

    companion object {
        fun fromCode(value: String): MarketTimeframe? =
            values().firstOrNull { it.code == value.trim().uppercase() }
    }
}

internal enum class CandleFreshness {
    NO_DATA,
    RECENT,
    DELAYED,
    STALE
}

/**
 * Diagnostics distinguish source-candle validation from the candles delivered
 * to the analysis timeframe. For H4, source candles are H1 and analysis candles
 * are aggregated H4 candles.
 */
internal data class CandleDataQuality(
    val timeframe: String,
    val sourceCandlesReceived: Int,
    val validSourceCandles: Int,
    val rejectedSourceCandles: Int,
    val duplicateSourceCandles: Int,
    val analysisCandles: Int,
    val potentialMissingCandles: Int,
    val recentMissingCandles: Int = 0,
    val conflictingDuplicateCandles: Int = 0,
    val recentConflictingDuplicateCandles: Int = 0,
    val lastCandleAgeSeconds: Long?,
    val freshness: CandleFreshness,
    val hasMinimumHistory: Boolean,
    val warnings: List<String>,
    val measuredAtEpochSeconds: Long = System.currentTimeMillis() / 1_000L,
    val lastCandleTimestampSeconds: Long? = null,
    val lastCompletedCandleTimestampSeconds: Long? = null,
    val suspectedAnomalyCandles: Int = 0,
    val latestCandleAnomaly: CandleAnomaly? = null,
    val anomalies: List<CandleAnomaly> = emptyList(),
    val sourceAnomalies: List<CandleAnomaly> = emptyList(),
    val closeJumpBaselineSamples: Int = 0,
    val sourceCloseJumpBaselineSamples: Int? = null
) {
    /**
     * Returns the age of the latest completed candle. A provider's newest
     * candle is often still forming, so it is used only after its interval
     * has elapsed. The result advances with the caller's clock without a
     * refetch and falls back to the previous completed candle in the meantime.
     *
     * Snapshots created by older callers without candle timestamps retain
     * the original measured-age behaviour for compatibility.
     */
    fun ageAt(nowEpochSeconds: Long): Long? {
        val interval = MarketTimeframe.fromCode(timeframe)?.intervalSeconds
        if (interval != null) {
            val latestRawCandleCompleted = lastCandleTimestampSeconds
                ?.takeIf { it <= nowEpochSeconds - interval }
            val completedTimestamp = latestRawCandleCompleted ?: lastCompletedCandleTimestampSeconds
            if (completedTimestamp != null) {
                return (nowEpochSeconds - completedTimestamp).coerceAtLeast(0L)
            }
            if (lastCandleTimestampSeconds != null || lastCompletedCandleTimestampSeconds != null) {
                return null
            }
        }
        return lastCandleAgeSeconds
            ?.plus((nowEpochSeconds - measuredAtEpochSeconds).coerceAtLeast(0L))
    }

    fun freshnessAt(nowEpochSeconds: Long): CandleFreshness {
        val age = ageAt(nowEpochSeconds) ?: return CandleFreshness.NO_DATA
        val interval = MarketTimeframe.fromCode(timeframe) ?: return CandleFreshness.NO_DATA
        return when {
            age <= interval.recentAfterSeconds -> CandleFreshness.RECENT
            age <= interval.recentAfterSeconds * 3L -> CandleFreshness.DELAYED
            else -> CandleFreshness.STALE
        }
    }
}

internal data class CandleSeriesSnapshot(
    val candles: List<PriceCandle>,
    val quality: CandleDataQuality
)

/**
 * Pure Kotlin OHLC processing. This class performs no network access and does
 * not generate trading signals.
 */
internal object QuantDataPipeline {
    const val MINIMUM_HISTORY_CANDLES = 12
    private const val MAX_FUTURE_CLOCK_SKEW_SECONDS = 120L
    private const val FOUR_HOURS_SECONDS = 14_400L
    private const val RECENT_GAP_LOOKBACK_INTERVALS = 6L

    fun prepare(
        rawCandles: List<PriceCandle>,
        timeframeCode: String,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L
    ): CandleSeriesSnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
            ?: throw IllegalArgumentException("Unsupported timeframe: $timeframeCode")
        return prepare(rawCandles, timeframe, nowEpochSeconds)
    }

    fun prepare(
        rawCandles: List<PriceCandle>,
        timeframe: MarketTimeframe,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L
    ): CandleSeriesSnapshot {
        var rejected = 0
        var duplicates = 0
        val conflictingDuplicateTimestamps = mutableSetOf<Long>()
        val byTimestamp = linkedMapOf<Long, PriceCandle>()

        rawCandles.forEach { candle ->
            if (!isValid(candle, nowEpochSeconds)) {
                rejected += 1
            } else {
                val previous = byTimestamp[candle.timestampSeconds]
                if (previous != null) {
                    duplicates += 1
                    if (!hasSameOhlc(previous, candle)) {
                        conflictingDuplicateTimestamps += candle.timestampSeconds
                    }
                }
                // The last valid record for a timestamp wins deterministically.
                byTimestamp[candle.timestampSeconds] = candle
            }
        }

        val ordered = byTimestamp.values.sortedBy { it.timestampSeconds }
        val potentialGaps = countPotentialMissingCandles(ordered, timeframe)
        // The provider bars have already been validated, deduplicated and sorted above.
        // Reuse that canonical order instead of sorting twice more during anomaly review.
        val anomalies = CandleAnomalyPolicy.detectOrdered(ordered, timeframe)
        val closeJumpBaselineSamples =
            CandleAnomalyPolicy.latestCloseMoveBaselineSampleCountOrdered(ordered, timeframe)
        val lastTimestamp = ordered.lastOrNull()?.timestampSeconds
        val completedCandles = ordered.filter {
            it.timestampSeconds <= nowEpochSeconds - timeframe.intervalSeconds
        }
        val lastCompletedTimestamp = completedCandles.lastOrNull()?.timestampSeconds
        val recentMissing = lastCompletedTimestamp?.let {
            countRecentPotentialMissingCandles(completedCandles, timeframe, it)
        } ?: 0
        val recentConflictingDuplicates = lastCompletedTimestamp?.let { latest ->
            val windowStart = latest -
                timeframe.intervalSeconds * RECENT_GAP_LOOKBACK_INTERVALS
            conflictingDuplicateTimestamps.count { it in windowStart..latest }
        } ?: 0
        val latestAnomaly = anomalies.lastOrNull {
            it.timestampSeconds == lastCompletedTimestamp
        }
        val lastAge = ordered.lastOrNull()?.let {
            (nowEpochSeconds - it.timestampSeconds).coerceAtLeast(0L)
        }
        val lastCompletedAge = lastCompletedTimestamp?.let {
            (nowEpochSeconds - it).coerceAtLeast(0L)
        }
        val freshness = determineFreshness(lastCompletedAge, timeframe)
        val warnings = buildList {
            if (rejected > 0) add("$rejected invalid source candle(s) were excluded.")
            if (duplicates > 0) add("$duplicates duplicate timestamp(s) were consolidated.")
            if (potentialGaps > 0) add("$potentialGaps potential missing candle interval(s) detected.")
            if (recentMissing > 0) {
                add("$recentMissing missing candle interval(s) detected in the recent completed-candle window; directional analysis is paused.")
            }
            if (recentConflictingDuplicates > 0) {
                add("$recentConflictingDuplicates conflicting duplicate OHLC timestamp(s) detected in the recent completed-candle window; directional analysis is paused.")
            }
            if (lastCompletedTimestamp == null && ordered.isNotEmpty()) {
                add("No completed candle is currently available; the newest provider bar may still be forming or its timestamp may be ahead of the evaluation time.")
            }
            if (ordered.size < MINIMUM_HISTORY_CANDLES) {
                add("At least $MINIMUM_HISTORY_CANDLES valid candles are required for the initial analysis window.")
            }
            if (anomalies.isNotEmpty()) {
                add("${anomalies.size} suspected candle anomaly/anomalies detected in the analysis window.")
            }
            if (ordered.size > CandleAnomalyPolicy.BASELINE_CANDLES &&
                closeJumpBaselineSamples < CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES
            ) {
                add("Close-jump review has only $closeJumpBaselineSamples contiguous baseline move(s); at least ${CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES} are required. Range review remains active.")
            }
            latestAnomaly?.let {
                add("Latest candle is flagged for review: ${it.description}")
            }
            if (freshness == CandleFreshness.DELAYED) {
                add("The latest completed candle is older than the recent-data window.")
            } else if (freshness == CandleFreshness.STALE) {
                add("The latest completed candle is stale; a closed market can also cause an older timestamp.")
            }
        }

        val quality = CandleDataQuality(
            timeframe = timeframe.code,
            sourceCandlesReceived = rawCandles.size,
            validSourceCandles = ordered.size,
            rejectedSourceCandles = rejected,
            duplicateSourceCandles = duplicates,
            analysisCandles = ordered.size,
            potentialMissingCandles = potentialGaps,
            recentMissingCandles = recentMissing,
            conflictingDuplicateCandles = conflictingDuplicateTimestamps.size,
            recentConflictingDuplicateCandles = recentConflictingDuplicates,
            lastCandleAgeSeconds = lastAge,
            freshness = freshness,
            hasMinimumHistory = ordered.size >= MINIMUM_HISTORY_CANDLES,
            warnings = warnings,
            measuredAtEpochSeconds = nowEpochSeconds,
            lastCandleTimestampSeconds = lastTimestamp,
            lastCompletedCandleTimestampSeconds = lastCompletedTimestamp,
            suspectedAnomalyCandles = anomalies.size,
            latestCandleAnomaly = latestAnomaly,
            anomalies = anomalies,
            closeJumpBaselineSamples = closeJumpBaselineSamples
        )
        return CandleSeriesSnapshot(ordered, quality)
    }

    fun aggregateFourHourCandles(
        hourlyCandles: List<PriceCandle>,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L
    ): List<PriceCandle> {
        return hourlyCandles
            .groupBy { it.timestampSeconds / FOUR_HOURS_SECONDS }
            .toSortedMap()
            .mapNotNull { (bucket, group) ->
                val bucketStart = bucket * FOUR_HOURS_SECONDS
                val bucketEnd = bucketStart + FOUR_HOURS_SECONDS
                val ordered = group.distinctBy { it.timestampSeconds }.sortedBy { it.timestampSeconds }
                val expectedTimestamps = (0L..3L).map { bucketStart + it * 3_600L }

                // Never present a partial or still-forming H4 bucket as a completed candle.
                if (nowEpochSeconds < bucketEnd) return@mapNotNull null
                if (ordered.size != 4 || ordered.map { it.timestampSeconds } != expectedTimestamps) {
                    return@mapNotNull null
                }

                PriceCandle(
                    timestampSeconds = bucketStart,
                    open = ordered.first().open,
                    high = ordered.maxOf { it.high },
                    low = ordered.minOf { it.low },
                    close = ordered.last().close,
                    volume = ordered.sumOf { it.volume }
                )
            }
    }

    private fun hasSameOhlc(left: PriceCandle, right: PriceCandle): Boolean =
        left.open == right.open &&
            left.high == right.high &&
            left.low == right.low &&
            left.close == right.close

    private fun countRecentPotentialMissingCandles(
        completedCandles: List<PriceCandle>,
        timeframe: MarketTimeframe,
        latestCompletedTimestamp: Long
    ): Int {
        if (completedCandles.size < 2) return 0
        val windowStart = latestCompletedTimestamp -
            timeframe.intervalSeconds * RECENT_GAP_LOOKBACK_INTERVALS
        var missing = 0
        completedCandles.zipWithNext().forEach { (previous, next) ->
            val delta = next.timestampSeconds - previous.timestampSeconds
            if (
                next.timestampSeconds >= windowStart &&
                delta > timeframe.intervalSeconds * 3L / 2L &&
                delta <= timeframe.intervalSeconds * RECENT_GAP_LOOKBACK_INTERVALS
            ) {
                val intervals = delta / timeframe.intervalSeconds
                missing += (intervals - 1L).coerceAtLeast(1L).toInt()
            }
        }
        return missing
    }

    private fun isValid(candle: PriceCandle, nowEpochSeconds: Long): Boolean {
        val validPrices = candle.open.isFinite() &&
            candle.high.isFinite() &&
            candle.low.isFinite() &&
            candle.close.isFinite() &&
            candle.open > 0.0 &&
            candle.high > 0.0 &&
            candle.low > 0.0 &&
            candle.close > 0.0

        return candle.timestampSeconds > 0L &&
            candle.timestampSeconds <= nowEpochSeconds + MAX_FUTURE_CLOCK_SKEW_SECONDS &&
            validPrices &&
            candle.volume.isFinite() &&
            candle.volume >= 0.0 &&
            candle.high >= maxOf(candle.open, candle.close) &&
            candle.low <= minOf(candle.open, candle.close) &&
            candle.high >= candle.low
    }

    private fun countPotentialMissingCandles(
        candles: List<PriceCandle>,
        timeframe: MarketTimeframe
    ): Int {
        if (candles.size < 2) return 0
        // Larger gaps are treated as possible session closures, not missing bars.
        // Daily candles use a tighter limit so normal weekend closures are ignored.
        val maximumGapIntervals = if (timeframe == MarketTimeframe.D1) 2L else 6L
        var missing = 0
        candles.zipWithNext().forEach { (previous, next) ->
            val delta = next.timestampSeconds - previous.timestampSeconds
            if (
                delta > timeframe.intervalSeconds * 3L / 2L &&
                delta <= timeframe.intervalSeconds * maximumGapIntervals
            ) {
                val intervals = delta / timeframe.intervalSeconds
                missing += (intervals - 1L).coerceAtLeast(1L).toInt()
            }
        }
        return missing
    }

    private fun determineFreshness(
        ageSeconds: Long?,
        timeframe: MarketTimeframe
    ): CandleFreshness {
        if (ageSeconds == null) return CandleFreshness.NO_DATA
        return when {
            ageSeconds <= timeframe.recentAfterSeconds -> CandleFreshness.RECENT
            ageSeconds <= timeframe.recentAfterSeconds * 3L -> CandleFreshness.DELAYED
            else -> CandleFreshness.STALE
        }
    }
}
