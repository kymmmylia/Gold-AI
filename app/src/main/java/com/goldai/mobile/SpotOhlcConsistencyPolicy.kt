package com.goldai.mobile

import java.util.Locale
import java.time.Instant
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
    val message: String,
    val spotEpochSeconds: Long? = null,
    val closeEpochSeconds: Long? = null,
    val sessionLabel: String? = null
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
    // Keep the public spot quote temporally close to the completed M5 reference close.
    private const val MAXIMUM_PRE_CLOSE_SPOT_SKEW_SECONDS = 30L

    fun assess(
        quote: SpotQuote?,
        candles: List<PriceCandle>,
        timeframeCode: String,
        session: MarketSessionSnapshot,
        nowEpochSeconds: Long
    ): SpotOhlcConsistencySnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
        val observed = quote?.let { runCatching { Instant.parse(it.asOf).epochSecond }.getOrNull() }
        val end = timeframe?.let { tf ->
            candles.asSequence().map { it.timestampSeconds }
                .filter { it > 0 && it <= nowEpochSeconds - tf.intervalSeconds }
                .maxOrNull()?.plus(tf.intervalSeconds)
        }
        return compare(quote, candles, timeframe, session, nowEpochSeconds, observed).copy(
            spotEpochSeconds = observed, closeEpochSeconds = end, sessionLabel = session.state.label
        )
    }

    private fun compare(
        quote: SpotQuote?, candles: List<PriceCandle>, interval: MarketTimeframe?,
        session: MarketSessionSnapshot, nowEpochSeconds: Long, observed: Long?
    ): SpotOhlcConsistencySnapshot {
        val timeframe = interval
            ?: return unverified("Unsupported timeframe; spot/OHLC comparison is unavailable.", quote)

        if (session.state != MarketSessionState.SESSION_POSSIBLY_OPEN) {
            return SpotOhlcConsistencySnapshot(
                status = SpotOhlcConsistencyStatus.NOT_COMPARABLE,
                spotPrice = quote?.priceUsdPerTroyOunce,
                message = "Comparison paused: the estimated market session is ${session.state.label}. A recent spot quote does not make closed-session OHLC candles current."
            )
        }

        if (quote == null || !quote.isFreshAt(nowEpochSeconds) ||
            !quote.priceUsdPerTroyOunce.isFinite() || quote.priceUsdPerTroyOunce <= 0.0 ||
            !quote.providerStatus.equals("fresh", true) || observed == null ||
            observed !in (nowEpochSeconds - 90L)..nowEpochSeconds
        ) {
            return unverified("The public spot quote is stale or unverified; wait for a fresh quote before comparing it with M5 candles.", quote)
        }

        val completed = candles
            .filter { it.timestampSeconds <= nowEpochSeconds - timeframe.intervalSeconds }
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

        val integrity = CandleFeedIntegrityPolicy.assess(quality, timeframe.code)
        if (!integrity.isReliable) return unverified(integrity.message, quote, latest.close)
        val closeTime = latest.timestampSeconds + timeframe.intervalSeconds
        if (timeframe == MarketTimeframe.M5) {
            if (latest.timestampSeconds % timeframe.intervalSeconds != 0L) {
                return unverified(
                    "The latest completed M5 candle timestamp is not aligned to its five-minute boundary; comparison is paused.",
                    quote,
                    latest.close
                )
            }
            val preCloseSkewSeconds = closeTime - observed
            if (preCloseSkewSeconds > MAXIMUM_PRE_CLOSE_SPOT_SKEW_SECONDS) {
                return unverified(
                    "The public spot quote predates the latest completed M5 close by more than 30 seconds; waiting for a post-close quote.",
                    quote,
                    latest.close
                )
            }
            if (MarketSessionPolicy.assess(observed).state != MarketSessionState.SESSION_POSSIBLY_OPEN ||
                MarketSessionPolicy.assess(latest.timestampSeconds).state != MarketSessionState.SESSION_POSSIBLY_OPEN) {
                return unverified("Spot or M5 belongs to an estimated break. Wait for fresh open-session data.", quote, latest.close)
            }
            if (nowEpochSeconds - closeTime >= timeframe.intervalSeconds) {
                return unverified("A newer M5 close is due. Waiting for a post-close refresh.", quote, latest.close)
            }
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
