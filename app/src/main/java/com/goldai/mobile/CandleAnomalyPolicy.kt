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

internal data class CandleAnomaly(
    val timestampSeconds: Long,
    val type: CandleAnomalyType,
    val observedMultiple: Double,
    val description: String,
    val severity: CandleAnomalySeverity
)

/**
 * Conservative, lookback-only anomaly flags for suspicious public-feed candles.
 *
 * Flags are diagnostics, not proof that a candle is wrong. The original OHLC
 * record is retained for chart inspection; signal qualification separately
 * fails closed when the latest completed core-timeframe candle is flagged.
 */
internal object CandleAnomalyPolicy {
    const val BASELINE_CANDLES = 20
    private const val MULTIPLE_OF_BASELINE = 8.0
    private const val HIGH_SEVERITY_MULTIPLE = 16.0

    fun detect(
        candles: List<PriceCandle>,
        timeframe: MarketTimeframe
    ): List<CandleAnomaly> {
        if (candles.size <= BASELINE_CANDLES) return emptyList()

        val ordered = candles.sortedBy { it.timestampSeconds }
        val anomalies = mutableListOf<CandleAnomaly>()

        for (index in BASELINE_CANDLES until ordered.size) {
            val current = ordered[index]
            val previous = ordered[index - 1]
            if (previous.close <= 0.0) continue

            val baseline = ordered.subList(index - BASELINE_CANDLES, index)
            val medianRange = median(baseline.map { it.high - it.low }) ?: continue
            val medianCloseMove = median(
                baseline.zipWithNext { left, right -> abs(right.close - left.close) }
            ) ?: continue

            val rangeFloor = previous.close * rangeFloorFraction(timeframe)
            val jumpFloor = previous.close * jumpFloorFraction(timeframe)
            val rangeThreshold = max(medianRange * MULTIPLE_OF_BASELINE, rangeFloor)
            val jumpThreshold = max(medianCloseMove * MULTIPLE_OF_BASELINE, jumpFloor)
            val currentRange = current.high - current.low
            val closeJump = abs(current.close - previous.close)
            val contiguous = current.timestampSeconds > previous.timestampSeconds &&
                current.timestampSeconds - previous.timestampSeconds <=
                timeframe.intervalSeconds * 3L / 2L

            when {
                currentRange > rangeThreshold -> {
                    val multiple = currentRange / medianRange.coerceAtLeast(0.000001)
                    anomalies += CandleAnomaly(
                        timestampSeconds = current.timestampSeconds,
                        type = CandleAnomalyType.EXTREME_RANGE,
                        observedMultiple = multiple,
                        description = "Range is ${formatMultiple(multiple)}x the preceding 20-candle median; verify this public-feed bar.",
                        severity = classifySeverity(multiple)
                    )
                }
                contiguous && closeJump > jumpThreshold -> {
                    val multiple = closeJump / medianCloseMove.coerceAtLeast(0.000001)
                    anomalies += CandleAnomaly(
                        timestampSeconds = current.timestampSeconds,
                        type = CandleAnomalyType.EXTREME_CLOSE_JUMP,
                        observedMultiple = multiple,
                        description = "Close moved ${formatMultiple(multiple)}x the preceding 20-candle median; verify this public-feed bar.",
                        severity = classifySeverity(multiple)
                    )
                }
            }
        }

        return anomalies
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
