package com.goldai.mobile

import kotlin.math.abs

internal enum class MarketRegime {
    INSUFFICIENT_DATA,
    HIGH_VOLATILITY,
    COMPRESSION,
    TRENDING,
    RANGING,
    TRANSITION
}

internal data class MarketRegimeSnapshot(
    val regime: MarketRegime = MarketRegime.INSUFFICIENT_DATA,
    val bias: ConfluenceBias = ConfluenceBias.NEUTRAL,
    val efficiencyRatio: Double? = null,
    val volatilityRatio: Double? = null,
    val directionalPersistence: Double? = null,
    val compressionRatio: Double? = null,
    val bodyDominance: Double? = null,
    val sampleSize: Int = 0,
    val reason: String = "At least 60 completed M5 candles are required for regime analysis."
)

internal data class RegimeReplayStatistics(
    val regime: MarketRegime,
    val evaluations: Int,
    val qualifiedSignals: Int,
    val wins: Int,
    val losses: Int,
    val expired: Int,
    val ambiguous: Int,
    val dataGaps: Int = 0
) {
    val resolvedTrades: Int
        get() = wins + losses
}

/**
 * Deterministic M5 regime classification from completed OHLC candles only.
 * No EMA, RSI, MACD, broker order-book data or machine-learning model is used.
 */
internal object MarketRegimeEngine {
    const val MINIMUM_CANDLES = 60
    const val HIGH_VOLATILITY_RATIO = 2.5
    const val COMPRESSION_RATIO_LIMIT = 0.60
    const val TREND_EFFICIENCY_MINIMUM = 0.40
    const val TREND_PERSISTENCE_MINIMUM = 0.65
    const val RANGE_EFFICIENCY_MAXIMUM = 0.22

    private const val DIRECTIONAL_MOVE_RANGE_MULTIPLE = 1.5
    private const val RECENT_RANGE_COUNT = 5
    private const val BASELINE_RANGE_COUNT = 20
    private const val DIRECTIONAL_WINDOW = 20
    private const val MINIMUM_RANGE = 1e-9

    fun analyze(candles: List<PriceCandle>): MarketRegimeSnapshot {
        val valid = candles.filter {
            it.open.isFinite() && it.high.isFinite() && it.low.isFinite() &&
                it.close.isFinite() && it.open > 0.0 && it.high > 0.0 &&
                it.low > 0.0 && it.close > 0.0 &&
                it.high >= it.low &&
                it.high >= maxOf(it.open, it.close) &&
                it.low <= minOf(it.open, it.close)
        }.sortedBy { it.timestampSeconds }
        return analyzeValidatedCompleted(valid)
    }

    /** Fast path for chronological, validated, completed M5 candles. */
    internal fun analyzeValidatedCompleted(valid: List<PriceCandle>): MarketRegimeSnapshot {
        if (valid.size < MINIMUM_CANDLES) {
            return MarketRegimeSnapshot(
                sampleSize = valid.size,
                reason = "Regime analysis needs at least " + MINIMUM_CANDLES +
                    " valid completed M5 candles; " + valid.size + " are available."
            )
        }

        val recent = valid.takeLast(DIRECTIONAL_WINDOW)
        val recentRanges = recent.map { it.high - it.low }
        val recentAverageRange = recentRanges.takeLast(RECENT_RANGE_COUNT).average()
        val baselineRanges = valid
            .dropLast(RECENT_RANGE_COUNT)
            .takeLast(BASELINE_RANGE_COUNT)
            .map { it.high - it.low }
        if (baselineRanges.size < BASELINE_RANGE_COUNT) {
            return MarketRegimeSnapshot(
                sampleSize = valid.size,
                reason = "A stable 20-candle baseline is not available for regime comparison."
            )
        }

        val baselineAverageRange = baselineRanges.average()
        if (
            !recentAverageRange.isFinite() || !baselineAverageRange.isFinite() ||
            recentAverageRange <= MINIMUM_RANGE || baselineAverageRange <= MINIMUM_RANGE
        ) {
            return MarketRegimeSnapshot(
                sampleSize = valid.size,
                reason = "OHLC ranges are too small or invalid for reliable regime analysis."
            )
        }

        val volatilityRatio = recentAverageRange / baselineAverageRange
        val compressionRatio = volatilityRatio
        val netMove = recent.last().close - recent.first().close
        val pathLength = recent.zipWithNext().sumOf { (left, right) ->
            abs(right.close - left.close)
        }
        val efficiencyRatio = if (pathLength > MINIMUM_RANGE) {
            (abs(netMove) / pathLength).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val bias = when {
            netMove >= baselineAverageRange * DIRECTIONAL_MOVE_RANGE_MULTIPLE -> ConfluenceBias.BULLISH
            netMove <= -baselineAverageRange * DIRECTIONAL_MOVE_RANGE_MULTIPLE -> ConfluenceBias.BEARISH
            else -> ConfluenceBias.NEUTRAL
        }
        val returns = recent.zipWithNext().map { (left, right) -> right.close - left.close }
            .filter { abs(it) > MINIMUM_RANGE }
        val directionalPersistence = if (returns.isEmpty()) {
            0.0
        } else {
            val alignedCount = when (bias) {
                ConfluenceBias.BULLISH -> returns.count { it > 0.0 }
                ConfluenceBias.BEARISH -> returns.count { it < 0.0 }
                ConfluenceBias.NEUTRAL -> maxOf(
                    returns.count { it > 0.0 },
                    returns.count { it < 0.0 }
                )
            }
            alignedCount.toDouble() / returns.size.toDouble()
        }
        val bodyDominance = recent.map { candle ->
            val range = (candle.high - candle.low).coerceAtLeast(MINIMUM_RANGE)
            (abs(candle.close - candle.open) / range).coerceIn(0.0, 1.0)
        }.average()

        val regime = when {
            volatilityRatio >= HIGH_VOLATILITY_RATIO -> MarketRegime.HIGH_VOLATILITY
            compressionRatio <= COMPRESSION_RATIO_LIMIT &&
                efficiencyRatio <= 0.30 -> MarketRegime.COMPRESSION
            efficiencyRatio >= TREND_EFFICIENCY_MINIMUM &&
                directionalPersistence >= TREND_PERSISTENCE_MINIMUM &&
                bias != ConfluenceBias.NEUTRAL -> MarketRegime.TRENDING
            efficiencyRatio <= RANGE_EFFICIENCY_MAXIMUM &&
                volatilityRatio in 0.65..1.60 -> MarketRegime.RANGING
            else -> MarketRegime.TRANSITION
        }

        val reason = when (regime) {
            MarketRegime.INSUFFICIENT_DATA ->
                "Insufficient completed M5 history for regime classification."
            MarketRegime.HIGH_VOLATILITY ->
                "Recent M5 range is " + format(volatilityRatio) + "x its baseline. Wait for volatility to normalize."
            MarketRegime.COMPRESSION ->
                "Recent M5 ranges are compressed versus baseline. Wait for confirmed expansion and structure."
            MarketRegime.TRENDING ->
                "Directional efficiency and persistence support a " + bias.label.lowercase() + " regime."
            MarketRegime.RANGING ->
                "Directional efficiency is low while volatility remains near baseline; treat the market as range-bound."
            MarketRegime.TRANSITION ->
                "Directional efficiency, persistence and range behaviour do not yet establish a stable regime."
        }

        return MarketRegimeSnapshot(
            regime = regime,
            bias = bias,
            efficiencyRatio = efficiencyRatio,
            volatilityRatio = volatilityRatio,
            directionalPersistence = directionalPersistence,
            compressionRatio = compressionRatio,
            bodyDominance = bodyDominance,
            sampleSize = valid.size,
            reason = reason
        )
    }

    private fun format(value: Double): String =
        String.format(java.util.Locale.US, "%.2f", value)
}
