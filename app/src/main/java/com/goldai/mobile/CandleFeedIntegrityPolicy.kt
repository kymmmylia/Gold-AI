package com.goldai.mobile

/**
 * Integrity of the most recent completed candle window for one timeframe.
 *
 * Historical gaps remain visible in diagnostics but do not block a current
 * setup forever. Only gaps and conflicting duplicate OHLC records inside the
 * trailing completed-candle window are fail-closed.
 */
internal enum class CandleFeedIntegrityStatus {
    CLEAN,
    RECENT_GAP,
    CONFLICTING_DUPLICATE,
    GAP_AND_CONFLICTING_DUPLICATE,
    NO_DATA,
    TIMEFRAME_MISMATCH
}

internal data class CandleFeedIntegritySnapshot(
    val status: CandleFeedIntegrityStatus,
    val recentMissingCandles: Int,
    val recentConflictingDuplicateCandles: Int,
    val message: String
) {
    val isReliable: Boolean
        get() = status == CandleFeedIntegrityStatus.CLEAN
}

/** Pure policy; it never fetches, repairs, interpolates or invents candles. */
internal object CandleFeedIntegrityPolicy {
    fun assess(
        quality: CandleDataQuality?,
        expectedTimeframe: String
    ): CandleFeedIntegritySnapshot {
        if (quality == null || quality.analysisCandles <= 0) {
            return CandleFeedIntegritySnapshot(
                status = CandleFeedIntegrityStatus.NO_DATA,
                recentMissingCandles = 0,
                recentConflictingDuplicateCandles = 0,
                message = "No validated candle evidence is available."
            )
        }

        if (!quality.timeframe.equals(expectedTimeframe, ignoreCase = true)) {
            return CandleFeedIntegritySnapshot(
                status = CandleFeedIntegrityStatus.TIMEFRAME_MISMATCH,
                recentMissingCandles = quality.recentMissingCandles.coerceAtLeast(0),
                recentConflictingDuplicateCandles =
                    quality.recentConflictingDuplicateCandles.coerceAtLeast(0),
                message = "Candle evidence is labelled " + quality.timeframe + ", not " + expectedTimeframe + "."
            )
        }

        val gaps = quality.recentMissingCandles.coerceAtLeast(0)
        val conflicts = quality.recentConflictingDuplicateCandles.coerceAtLeast(0)
        val status = when {
            gaps > 0 && conflicts > 0 ->
                CandleFeedIntegrityStatus.GAP_AND_CONFLICTING_DUPLICATE
            gaps > 0 -> CandleFeedIntegrityStatus.RECENT_GAP
            conflicts > 0 -> CandleFeedIntegrityStatus.CONFLICTING_DUPLICATE
            else -> CandleFeedIntegrityStatus.CLEAN
        }
        val message = when (status) {
            CandleFeedIntegrityStatus.CLEAN ->
                expectedTimeframe + " recent completed-candle sequence is intact."
            CandleFeedIntegrityStatus.RECENT_GAP ->
                expectedTimeframe + " has " + gaps + " missing candle interval(s) in its recent completed-candle window."
            CandleFeedIntegrityStatus.CONFLICTING_DUPLICATE ->
                expectedTimeframe + " has " + conflicts + " conflicting duplicate OHLC timestamp(s) in its recent completed-candle window."
            CandleFeedIntegrityStatus.GAP_AND_CONFLICTING_DUPLICATE ->
                expectedTimeframe + " has " + gaps + " recent missing interval(s) and " + conflicts + " conflicting duplicate OHLC timestamp(s)."
            CandleFeedIntegrityStatus.NO_DATA ->
                "No validated candle evidence is available."
            CandleFeedIntegrityStatus.TIMEFRAME_MISMATCH ->
                "Candle timeframe does not match the requested feed."
        }
        return CandleFeedIntegritySnapshot(status, gaps, conflicts, message)
    }
}
