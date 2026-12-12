package com.goldai.mobile

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

internal enum class SpotOhlcConsistencyStatus(val label: String) {
    CONSISTENT("ALIGNED"),
    DIVERGENT("DIVERGENCE"),
    NOT_COMPARABLE("NOT COMPARABLE"),
    UNVERIFIED("UNVERIFIED")
}

internal data class SpotOhlcConsistencySnapshot(
    val status: SpotOhlcConsistencyStatus,
    val spotPrice: Double? = null,
    val latestCompletedClose: Double? = null,
    val differenceUsd: Double? = null,
    val differencePercent: Double? = null,
    val toleranceUsd: Double? = null,
    val message: String
)

/**
 * Compares the fresh public spot endpoint with the latest completed M5 OHLC
 * close. Both endpoints currently come from the XAUS public reference service;
 * this is a sanity check, not independent multi-vendor or broker confirmation.
 */
internal object SpotOhlcConsistencyPolicy {
    private const val MINIMUM_TOLERANCE_PERCENT = 0.0015
    private const val MAXIMUM_TOLERANCE_PERCENT = 0.0035
    private const val MEDIAN_RANGE_MULTIPLIER = 2.5

    fun assess(
        quote: SpotQuote?,
        candles: List<PriceCandle>,
        timeframeCode: String,
        session: MarketSessionSnapshot,
        nowEpochSeconds: Long
    ): SpotOhlcConsistencySnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
            ?: return unverified("Unsupported timeframe; spot/OHLC comparison is unavailable.", quote)

        if (session.state != MarketSessionState.SESSION_POSSIBLY_OPEN) {
            return SpotOhlcConsistencySnapshot(
                status = SpotOhlcConsistencyStatus.NOT_COMPARABLE,
                spotPrice = quote?.priceUsdPerTroyOunce,
                message = "Comparison paused: the estimated market session is ${session.state.label}. A recent spot quote does not make closed-session OHLC candles current."
            )
        }

        if (quote == null || !quote.isFreshAt(nowEpochSeconds)) {
            return unverified("The public spot quote is stale or unverified; wait for a fresh quote before comparing it with M5 candles.", quote)
        }

        val completed = candles
            .filter { it.timestampSeconds + timeframe.intervalSeconds <= nowEpochSeconds }
            .sortedBy { it.timestampSeconds }
        if (completed.size < CandleAnomalyPolicy.BASELINE_CANDLES + 1) {
            return unverified(
                "Waiting for at least ${CandleAnomalyPolicy.BASELINE_CANDLES + 1} completed ${timeframe.code} candles before checking price consistency.",
                quote,
                completed.lastOrNull()?.close
            )
        }

        val prepared = QuantDataPipeline.prepare(completed, timeframe, nowEpochSeconds)
        val quality = prepared.quality
        val latest = prepared.candles.lastOrNull()
        if (quality.freshnessAt(nowEpochSeconds) != CandleFreshness.RECENT) {
            return unverified(
                "The latest completed ${timeframe.code} OHLC candle is ${quality.freshnessAt(nowEpochSeconds).name.lowercase().replace("_", " ")}; spot/OHLC comparison is not trusted.",
                quote,
                latest?.close
            )
        }
        if (quality.latestCandleAnomaly != null) {
            return unverified(
                "The latest completed ${timeframe.code} candle is flagged as a ${quality.latestCandleAnomaly.type.label.lowercase()} anomaly; comparison is paused until a clean candle arrives.",
                quote,
                latest?.close
            )
        }
        if (latest == null || !latest.close.isFinite() || latest.close <= 0.0) {
            return unverified("No valid completed ${timeframe.code} close is available for comparison.", quote)
        }

        val baselineRanges = prepared.candles
            .dropLast(1)
            .takeLast(CandleAnomalyPolicy.BASELINE_CANDLES)
            .map { it.high - it.low }
            .filter { it.isFinite() && it >= 0.0 }
        val medianRange = median(baselineRanges)
            ?: return unverified("The recent ${timeframe.code} candle range baseline is unavailable.", quote, latest.close)

        val minimumTolerance = quote.priceUsdPerTroyOunce * MINIMUM_TOLERANCE_PERCENT
        val volatilityTolerance = medianRange * MEDIAN_RANGE_MULTIPLIER
        val maximumTolerance = quote.priceUsdPerTroyOunce * MAXIMUM_TOLERANCE_PERCENT
        val tolerance = max(minimumTolerance, volatilityTolerance).coerceAtMost(maximumTolerance)
        val difference = abs(quote.priceUsdPerTroyOunce - latest.close)
        val differencePercent = difference / quote.priceUsdPerTroyOunce * 100.0
        val status = if (difference > tolerance) {
            SpotOhlcConsistencyStatus.DIVERGENT
        } else {
            SpotOhlcConsistencyStatus.CONSISTENT
        }
        val message = if (status == SpotOhlcConsistencyStatus.DIVERGENT) {
            "Public spot and latest completed ${timeframe.code} close differ by ${String.format(Locale.US, "%.2f", differencePercent)}% (adaptive tolerance ${String.format(Locale.US, "%.2f", tolerance / quote.priceUsdPerTroyOunce * 100.0)}%). Keep the signal at WAIT until the reference prices converge."
        } else {
            "Public spot and latest completed ${timeframe.code} close are within the adaptive reference tolerance. This check does not confirm a broker execution price."
        }

        return SpotOhlcConsistencySnapshot(
            status = status,
            spotPrice = quote.priceUsdPerTroyOunce,
            latestCompletedClose = latest.close,
            differenceUsd = difference,
            differencePercent = differencePercent,
            toleranceUsd = tolerance,
            message = message
        )
    }

    private fun unverified(
        message: String,
        quote: SpotQuote?,
        latestClose: Double? = null
    ) = SpotOhlcConsistencySnapshot(
        status = SpotOhlcConsistencyStatus.UNVERIFIED,
        spotPrice = quote?.priceUsdPerTroyOunce,
        latestCompletedClose = latestClose,
        message = message
    )

    private fun median(values: List<Double>): Double? {
        val sorted = values.sorted()
        if (sorted.isEmpty()) return null
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle]
        }
    }
}
