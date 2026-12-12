package com.goldai.mobile

internal enum class MarketFeedHealthStatus(val label: String) {
    NO_DATA("NO MARKET DATA"),
    BOTH_FEEDS_RECENT("SPOT + OHLC RECENT"),
    SPOT_FRESH_WEEKEND_OHLC_STALE("SPOT FRESH / WEEKEND OHLC STALE"),
    SPOT_FRESH_OHLC_STALE("SPOT FRESH / OHLC STALE"),
    SPOT_FRESH_OHLC_DELAYED("SPOT FRESH / OHLC DELAYED"),
    OHLC_RECENT_SPOT_UNVERIFIED("OHLC RECENT / SPOT UNVERIFIED"),
    SUSPECTED_CANDLE_ANOMALY("SUSPECTED CANDLE ANOMALY"),
    PARTIAL_OR_UNAVAILABLE("PARTIAL / UNAVAILABLE")
}

internal data class MarketFeedHealthSnapshot(
    val status: MarketFeedHealthStatus,
    val spotIsFresh: Boolean,
    val ohlcFreshness: CandleFreshness,
    val lastCandleAgeSeconds: Long?,
    val message: String
)

/** Keeps spot-quote health separate from OHLC-candle health. */
internal object MarketFeedHealthMonitor {
    fun assess(
        quote: SpotQuote?,
        quality: CandleDataQuality?,
        session: MarketSessionSnapshot,
        nowEpochSeconds: Long
    ): MarketFeedHealthSnapshot {
        val spotFresh = quote?.isFreshAt(nowEpochSeconds) == true
        val candleFreshness = quality?.freshnessAt(nowEpochSeconds) ?: CandleFreshness.NO_DATA
        val candleAge = quality?.ageAt(nowEpochSeconds)
        val latestAnomaly = quality?.latestCandleAnomaly

        val status = when {
            quote == null && quality == null -> MarketFeedHealthStatus.NO_DATA
            candleFreshness == CandleFreshness.RECENT && latestAnomaly != null ->
                MarketFeedHealthStatus.SUSPECTED_CANDLE_ANOMALY
            spotFresh && candleFreshness == CandleFreshness.RECENT ->
                MarketFeedHealthStatus.BOTH_FEEDS_RECENT
            spotFresh && candleFreshness == CandleFreshness.STALE &&
                session.state == MarketSessionState.WEEKEND_CLOSED ->
                MarketFeedHealthStatus.SPOT_FRESH_WEEKEND_OHLC_STALE
            spotFresh && candleFreshness == CandleFreshness.STALE ->
                MarketFeedHealthStatus.SPOT_FRESH_OHLC_STALE
            spotFresh && candleFreshness == CandleFreshness.DELAYED ->
                MarketFeedHealthStatus.SPOT_FRESH_OHLC_DELAYED
            !spotFresh && candleFreshness == CandleFreshness.RECENT ->
                MarketFeedHealthStatus.OHLC_RECENT_SPOT_UNVERIFIED
            else -> MarketFeedHealthStatus.PARTIAL_OR_UNAVAILABLE
        }

        val message = when (status) {
            MarketFeedHealthStatus.NO_DATA ->
                "Waiting for separate public spot and OHLC snapshots."
            MarketFeedHealthStatus.BOTH_FEEDS_RECENT ->
                "The public spot quote and completed OHLC candles are both within their freshness windows."
            MarketFeedHealthStatus.SPOT_FRESH_WEEKEND_OHLC_STALE ->
                "The spot quote is fresh, but the candle feed is stale during the estimated weekend closure. No directional signal is permitted."
            MarketFeedHealthStatus.SPOT_FRESH_OHLC_STALE ->
                "The spot quote is fresh while OHLC candles are stale. Check the candle provider; no directional signal is permitted."
            MarketFeedHealthStatus.SPOT_FRESH_OHLC_DELAYED ->
                "The spot quote is fresh, but OHLC candles are delayed. Directional signals remain freshness-gated."
            MarketFeedHealthStatus.OHLC_RECENT_SPOT_UNVERIFIED ->
                "OHLC candles are recent, but the public spot quote is not currently verified."
            MarketFeedHealthStatus.SUSPECTED_CANDLE_ANOMALY ->
                latestAnomaly?.description ?: "The latest candle is flagged for review."
            MarketFeedHealthStatus.PARTIAL_OR_UNAVAILABLE ->
                "One or both public feeds are missing, delayed or unavailable. Keep analysis in WAIT."
        }

        return MarketFeedHealthSnapshot(
            status = status,
            spotIsFresh = spotFresh,
            ohlcFreshness = candleFreshness,
            lastCandleAgeSeconds = candleAge,
            message = message
        )
    }
}
