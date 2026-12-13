package com.goldai.mobile

internal enum class MarketFeedHealthStatus(val label: String) {
    NO_DATA("NO MARKET DATA"),
    BOTH_FEEDS_RECENT("SPOT + OHLC RECENT"),
    SPOT_FRESH_WEEKEND_OHLC_STALE("SPOT FRESH / WEEKEND OHLC STALE"),
    SPOT_FRESH_DAILY_BREAK_OHLC_STALE("SPOT FRESH / DAILY BREAK OHLC STALE"),
    EXPECTED_SESSION_DATA_DELAY("EXPECTED SESSION DATA DELAY"),
    SPOT_FRESH_OHLC_STALE("SPOT FRESH / OHLC STALE"),
    SPOT_FRESH_OHLC_DELAYED("SPOT FRESH / OHLC DELAYED"),
    OHLC_RECENT_SPOT_UNVERIFIED("OHLC RECENT / SPOT UNVERIFIED"),
    SUSPECTED_CANDLE_ANOMALY("SUSPECTED CANDLE ANOMALY"),
    RECENT_CANDLE_GAP("RECENT CANDLE GAP"),
    CONFLICTING_DUPLICATE_OHLC("CONFLICTING DUPLICATE OHLC"),
    CANDLE_FEED_INTEGRITY_ISSUE("CANDLE FEED INTEGRITY ISSUE"),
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
        val integrity = CandleFeedIntegrityPolicy.assess(quality, quality?.timeframe.orEmpty())

        val status = when {
            quote == null && quality == null -> MarketFeedHealthStatus.NO_DATA
            candleFreshness == CandleFreshness.RECENT && latestAnomaly != null ->
                MarketFeedHealthStatus.SUSPECTED_CANDLE_ANOMALY
            integrity.status == CandleFeedIntegrityStatus.GAP_AND_CONFLICTING_DUPLICATE ->
                MarketFeedHealthStatus.CANDLE_FEED_INTEGRITY_ISSUE
            integrity.status == CandleFeedIntegrityStatus.RECENT_GAP ->
                MarketFeedHealthStatus.RECENT_CANDLE_GAP
            integrity.status == CandleFeedIntegrityStatus.CONFLICTING_DUPLICATE ->
                MarketFeedHealthStatus.CONFLICTING_DUPLICATE_OHLC
            spotFresh && candleFreshness == CandleFreshness.RECENT ->
                MarketFeedHealthStatus.BOTH_FEEDS_RECENT
            !spotFresh &&
                candleFreshness in setOf(CandleFreshness.STALE, CandleFreshness.DELAYED) &&
                session.state != MarketSessionState.SESSION_POSSIBLY_OPEN ->
                MarketFeedHealthStatus.EXPECTED_SESSION_DATA_DELAY
            spotFresh && candleFreshness == CandleFreshness.STALE &&
                session.state == MarketSessionState.WEEKEND_CLOSED ->
                MarketFeedHealthStatus.SPOT_FRESH_WEEKEND_OHLC_STALE
            spotFresh && candleFreshness == CandleFreshness.STALE &&
                session.state == MarketSessionState.POSSIBLE_DAILY_MAINTENANCE ->
                MarketFeedHealthStatus.SPOT_FRESH_DAILY_BREAK_OHLC_STALE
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
                "The spot quote is fresh, but the candle feed is stale during the estimated weekend closure. This is expected-session context, not provider confirmation. No directional signal is permitted."
            MarketFeedHealthStatus.SPOT_FRESH_DAILY_BREAK_OHLC_STALE ->
                "The spot quote is fresh, but OHLC candles are stale during the estimated daily maintenance window. Provider hours may differ; no directional signal is permitted."
            MarketFeedHealthStatus.EXPECTED_SESSION_DATA_DELAY ->
                when (session.state) {
                    MarketSessionState.WEEKEND_CLOSED ->
                        "Spot/OHLC data is delayed during the estimated weekend closure. Provider availability is not confirmed; keep analysis in WAIT until fresh validated data returns."
                    MarketSessionState.POSSIBLE_DAILY_MAINTENANCE ->
                        "Spot/OHLC data is delayed during the possible daily maintenance window. This is not proof of a provider outage; keep analysis in WAIT until fresh validated data returns."
                    MarketSessionState.SESSION_POSSIBLY_OPEN ->
                        "Market data is delayed while the estimated session may be open. Check provider availability; keep analysis in WAIT."
                }
            MarketFeedHealthStatus.SPOT_FRESH_OHLC_STALE ->
                "The spot quote is fresh while OHLC candles are stale. Check the candle provider; no directional signal is permitted."
            MarketFeedHealthStatus.SPOT_FRESH_OHLC_DELAYED ->
                when (session.state) {
                    MarketSessionState.WEEKEND_CLOSED ->
                        "The spot quote is fresh, but OHLC candles are delayed during the estimated weekend closure. Directional signals remain freshness-gated."
                    MarketSessionState.POSSIBLE_DAILY_MAINTENANCE ->
                        "The spot quote is fresh, but OHLC candles are delayed during the possible daily maintenance window. Directional signals remain freshness-gated."
                    MarketSessionState.SESSION_POSSIBLY_OPEN ->
                        "The spot quote is fresh, but OHLC candles are delayed. Directional signals remain freshness-gated."
                }
            MarketFeedHealthStatus.OHLC_RECENT_SPOT_UNVERIFIED ->
                "OHLC candles are recent, but the public spot quote is not currently verified."
            MarketFeedHealthStatus.SUSPECTED_CANDLE_ANOMALY ->
                latestAnomaly?.description ?: "The latest candle is flagged for review."
            MarketFeedHealthStatus.RECENT_CANDLE_GAP,
            MarketFeedHealthStatus.CONFLICTING_DUPLICATE_OHLC,
            MarketFeedHealthStatus.CANDLE_FEED_INTEGRITY_ISSUE ->
                integrity.message + " Directional analysis remains at WAIT until a clean provider snapshot is received."
            MarketFeedHealthStatus.PARTIAL_OR_UNAVAILABLE ->
                when {
                    session.state == MarketSessionState.WEEKEND_CLOSED &&
                        candleFreshness in setOf(CandleFreshness.STALE, CandleFreshness.DELAYED) ->
                        "One or both public feeds are delayed during the estimated weekend closure. Provider availability is unconfirmed; keep analysis in WAIT."
                    session.state == MarketSessionState.POSSIBLE_DAILY_MAINTENANCE &&
                        candleFreshness in setOf(CandleFreshness.STALE, CandleFreshness.DELAYED) ->
                        "One or both public feeds are delayed during the possible daily maintenance window. Provider availability is unconfirmed; keep analysis in WAIT."
                    else ->
                        "One or both public feeds are missing, delayed or unavailable. Check provider availability and keep analysis in WAIT."
                }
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
