package com.goldai.mobile

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

internal enum class CandleAnomalyType(val label: String) {
    EXTREME_RANGE("EXTREME RANGE"),
    EXTREME_CLOSE_JUMP("CLOSE JUMP")
}

internal enum class CandleAnomalySeverity(val label: String) {
    REVIEW("REVIEW"),
    HIGH("HIGH PRIORITY")
}

/**
 * A reviewable anomaly record. The original bar and the exact comparison
 * evidence are retained so a user can inspect why a flag was raised.
 */
internal data class CandleAnomaly(
    val timestampSeconds: Long,
    val type: CandleAnomalyType,
    val observedMultiple: Double,
    val description: String,
    val severity: CandleAnomalySeverity,
    val timeframe: String,
    val observedValue: Double,
    val baselineMedian: Double,
    val thresholdValue: Double,
    val baselineSampleCount: Int,
    val previousClose: Double?,
    val candle: PriceCandle
)

/**
 * Conservative, lookback-only anomaly flags for suspicious public-feed candles.
 *
 * Flags are diagnostics, not proof that a candle is wrong. Original OHLC bars
 * are retained. Close-jump baselines use only contiguous candle pairs so
 * session/data gaps cannot inflate the reference movement and hide a jump.
 */
internal object CandleAnomalyPolicy {
    const val BASELINE_CANDLES = 20
    const val MINIMUM_CLOSE_MOVE_SAMPLES = 5
    private const val MULTIPLE_OF_BASELINE = 8.0
    private const val HIGH_SEVERITY_MULTIPLE = 16.0

    fun latestCloseMoveBaselineSampleCount(
        candles: List<PriceCandle>,
        timeframe: MarketTimeframe
    ): Int {
        if (candles.size <= BASELINE_CANDLES) return 0
        return latestCloseMoveBaselineSampleCountOrdered(
            candles.sortedBy { it.timestampSeconds },
            timeframe
        )
    }

    /** Internal fast path for a list already sorted by timestamp. */
    internal fun latestCloseMoveBaselineSampleCountOrdered(
        ordered: List<PriceCandle>,
        timeframe: MarketTimeframe
    ): Int {
        if (ordered.size <= BASELINE_CANDLES) return 0
        val baseline = ordered.takeLast(BASELINE_CANDLES + 1).dropLast(1)
        return contiguousCloseMoveCount(baseline, timeframe)
    }

    fun detect(
        candles: List<PriceCandle>,
        timeframe: MarketTimeframe
    ): List<CandleAnomaly> {
        if (candles.size <= BASELINE_CANDLES) return emptyList()
        return detectOrdered(candles.sortedBy { it.timestampSeconds }, timeframe)
    }

    /** Internal fast path for a list already sorted by timestamp. */
    internal fun detectOrdered(
        ordered: List<PriceCandle>,
        timeframe: MarketTimeframe
    ): List<CandleAnomaly> {
        if (ordered.size <= BASELINE_CANDLES) return emptyList()
        val anomalies = mutableListOf<CandleAnomaly>()

        for (index in BASELINE_CANDLES until ordered.size) {
            val current = ordered[index]
            val previous = ordered[index - 1]
            if (previous.close <= 0.0) continue

            val baseline = ordered.subList(index - BASELINE_CANDLES, index)
            val baselineRanges = baseline.map { it.high - it.low }
            val medianRange = median(baselineRanges) ?: continue
            val baselineCloseMoves = baseline.zipWithNext { left, right ->
                if (isContiguous(left, right, timeframe)) {
                    abs(right.close - left.close)
                } else {
                    null
                }
            }.filterNotNull()
            val medianCloseMove = median(baselineCloseMoves)
                .takeIf { baselineCloseMoves.size >= MINIMUM_CLOSE_MOVE_SAMPLES }

            val rangeFloor = previous.close * rangeFloorFraction(timeframe)
            val rangeThreshold = max(medianRange * MULTIPLE_OF_BASELINE, rangeFloor)
            val currentRange = current.high - current.low
            val closeJump = abs(current.close - previous.close)
            val contiguous = isContiguous(previous, current, timeframe)

            when {
                currentRange > rangeThreshold -> {
                    val multiple = currentRange / medianRange.coerceAtLeast(0.000001)
                    anomalies += CandleAnomaly(
                        timestampSeconds = current.timestampSeconds,
                        type = CandleAnomalyType.EXTREME_RANGE,
                        observedMultiple = multiple,
                        description = "Range is ${formatMultiple(multiple)}x the preceding 20-candle median; verify this public-feed bar.",
                        severity = classifySeverity(multiple),
                        timeframe = timeframe.code,
                        observedValue = currentRange,
                        baselineMedian = medianRange,
                        thresholdValue = rangeThreshold,
                        baselineSampleCount = baselineRanges.size,
                        previousClose = null,
                        candle = current
                    )
                }
                contiguous && medianCloseMove != null -> {
                    val jumpFloor = previous.close * jumpFloorFraction(timeframe)
                    val jumpThreshold = max(medianCloseMove * MULTIPLE_OF_BASELINE, jumpFloor)
                    if (closeJump > jumpThreshold) {
                        val multiple = closeJump / medianCloseMove.coerceAtLeast(0.000001)
                        anomalies += CandleAnomaly(
                            timestampSeconds = current.timestampSeconds,
                            type = CandleAnomalyType.EXTREME_CLOSE_JUMP,
                            observedMultiple = multiple,
                            description = "Close moved ${formatMultiple(multiple)}x the preceding contiguous-candle median; verify this public-feed bar.",
                            severity = classifySeverity(multiple),
                            timeframe = timeframe.code,
                            observedValue = closeJump,
                            baselineMedian = medianCloseMove,
                            thresholdValue = jumpThreshold,
                            baselineSampleCount = baselineCloseMoves.size,
                            previousClose = previous.close,
                            candle = current
                        )
                    }
                }
            }
        }

        return anomalies
    }

    private fun contiguousCloseMoveCount(
        candles: List<PriceCandle>,
        timeframe: MarketTimeframe
    ): Int = candles.zipWithNext().count { (left, right) -> isContiguous(left, right, timeframe) }

    private fun isContiguous(
        left: PriceCandle,
        right: PriceCandle,
        timeframe: MarketTimeframe
    ): Boolean {
        val delta = right.timestampSeconds - left.timestampSeconds
        return delta > 0L && delta <= timeframe.intervalSeconds * 3L / 2L
    }

    private fun classifySeverity(observedMultiple: Double): CandleAnomalySeverity =
        if (observedMultiple >= HIGH_SEVERITY_MULTIPLE) CandleAnomalySeverity.HIGH else CandleAnomalySeverity.REVIEW

    private fun median(values: List<Double>): Double? {
        val sorted = values.filter { it.isFinite() && it >= 0.0 }.sorted()
        if (sorted.isEmpty()) return null
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle]
        }
    }

    private fun rangeFloorFraction(timeframe: MarketTimeframe): Double = when (timeframe) {
        MarketTimeframe.M1 -> 0.0035
        MarketTimeframe.M5 -> 0.0045
        MarketTimeframe.M15 -> 0.0060
        MarketTimeframe.M30 -> 0.0080
        MarketTimeframe.H1 -> 0.0120
        MarketTimeframe.H4 -> 0.0200
        MarketTimeframe.D1 -> 0.0400
    }

    private fun jumpFloorFraction(timeframe: MarketTimeframe): Double =
        rangeFloorFraction(timeframe) * 0.65

    private fun formatMultiple(value: Double): String =
        String.format(Locale.US, "%.1f", value)
}
