package com.goldai.mobile

/**
 * Session-aware polling and recovery policy for public XAUUSD spot/OHLC feeds.
 *
 * Session windows are approximate context only. They never establish provider
 * availability, change signal qualification, or authorize broker execution.
 * The economic calendar is independent of gold-market session hours.
 */
internal object MarketFeedRecoveryPolicy {
    /** All feeds refreshed together by the coordinated multi-timeframe request. */
    val MULTI_TIMEFRAME_FEED_CODES = listOf("H4", "H1", "M30", "M15", "M5", "M1")

    const val SPOT_OPEN_REFRESH_INTERVAL_MILLIS = 60_000L
    const val SPOT_MAINTENANCE_REFRESH_INTERVAL_MILLIS = 180_000L
    const val SPOT_WEEKEND_REFRESH_INTERVAL_MILLIS = 600_000L

    const val CANDLE_OPEN_STALE_REFRESH_INTERVAL_MILLIS = 60_000L
    const val CANDLE_OPEN_DELAYED_REFRESH_INTERVAL_MILLIS = 90_000L
    const val CANDLE_OPEN_RECENT_REFRESH_INTERVAL_MILLIS = 300_000L
    const val CANDLE_MAINTENANCE_REFRESH_INTERVAL_MILLIS = 300_000L
    const val CANDLE_WEEKEND_REFRESH_INTERVAL_MILLIS = 900_000L

    const val STANDARD_CIRCUIT_INITIAL_COOLDOWN_MILLIS = 90_000L
    const val STANDARD_CIRCUIT_MAXIMUM_COOLDOWN_MILLIS = 300_000L
    const val MAINTENANCE_CIRCUIT_INITIAL_COOLDOWN_MILLIS = 180_000L
    const val MAINTENANCE_CIRCUIT_MAXIMUM_COOLDOWN_MILLIS = 600_000L
    const val WEEKEND_CIRCUIT_INITIAL_COOLDOWN_MILLIS = 900_000L
    const val WEEKEND_CIRCUIT_MAXIMUM_COOLDOWN_MILLIS = 3_600_000L

    private const val MAINTENANCE_RETRY_MULTIPLIER = 2L
    private const val WEEKEND_RETRY_MULTIPLIER = 4L
    private const val DEFAULT_CIRCUIT_FAILURE_THRESHOLD = 3

    fun refreshIntervalMillis(
        feedKey: String,
        session: MarketSessionSnapshot,
        candleFreshness: CandleFreshness? = null
    ): Long = when {
        feedKey == "calendar" -> CalendarFreshnessPolicy.REFRESH_INTERVAL_MILLIS
        feedKey == "spot" -> when (session.state) {
            MarketSessionState.SESSION_POSSIBLY_OPEN -> SPOT_OPEN_REFRESH_INTERVAL_MILLIS
            MarketSessionState.POSSIBLE_DAILY_MAINTENANCE -> SPOT_MAINTENANCE_REFRESH_INTERVAL_MILLIS
            MarketSessionState.WEEKEND_CLOSED -> SPOT_WEEKEND_REFRESH_INTERVAL_MILLIS
        }
        feedKey.startsWith("candles:") -> when (session.state) {
            MarketSessionState.WEEKEND_CLOSED -> CANDLE_WEEKEND_REFRESH_INTERVAL_MILLIS
            MarketSessionState.POSSIBLE_DAILY_MAINTENANCE -> CANDLE_MAINTENANCE_REFRESH_INTERVAL_MILLIS
            MarketSessionState.SESSION_POSSIBLY_OPEN -> when (candleFreshness) {
                CandleFreshness.STALE, CandleFreshness.NO_DATA, null ->
                    CANDLE_OPEN_STALE_REFRESH_INTERVAL_MILLIS
                CandleFreshness.DELAYED -> CANDLE_OPEN_DELAYED_REFRESH_INTERVAL_MILLIS
                CandleFreshness.RECENT -> CANDLE_OPEN_RECENT_REFRESH_INTERVAL_MILLIS
            }
        }
        else -> SPOT_OPEN_REFRESH_INTERVAL_MILLIS
    }

    /**
     * Poll at the most urgent freshness requirement across every coordinated
     * timeframe. A recent M5 candle must not hide a stale H4/H1/M30/M15/M1 feed.
     */
    fun multiTimeframeRefreshIntervalMillis(
        session: MarketSessionSnapshot,
        freshnessByTimeframe: Map<String, CandleFreshness>
    ): Long = MULTI_TIMEFRAME_FEED_CODES
        .map { code ->
            refreshIntervalMillis(
                feedKey = "candles:$code",
                session = session,
                candleFreshness = freshnessByTimeframe[code] ?: CandleFreshness.NO_DATA
            )
        }
        .minOrNull()
        ?: CANDLE_OPEN_STALE_REFRESH_INTERVAL_MILLIS

    /**
     * Wake when the earliest open circuit becomes eligible for a half-open
     * probe, bounded by the ordinary freshness cadence.
     */
    fun nextRefreshDelayMillis(
        normalIntervalMillis: Long,
        circuitSnapshots: Collection<FeedCircuitSnapshot>
    ): Long {
        require(normalIntervalMillis > 0L)
        val nextCircuitWake = circuitSnapshots.mapNotNull { snapshot ->
            when {
                snapshot.state == FeedCircuitState.OPEN ->
                    snapshot.retryAfterMillis.takeIf { it > 0L }
                snapshot.state == FeedCircuitState.HALF_OPEN && snapshot.probeInFlight ->
                    1_000L
                else -> null
            }
        }.minOrNull()

        return nextCircuitWake?.let { minOf(normalIntervalMillis, it.coerceAtLeast(1_000L)) }
            ?: normalIntervalMillis
    }

    // Reuse the existing foreground loop and breaker. A price discrepancy does
    // not authorize a second loop, immediate retries or faster closed-session polling.
    fun comparisonIntervalMillis(
        ordinary: Long, session: MarketSessionSnapshot, comparison: SpotOhlcConsistencySnapshot
    ): Long = if (session.state == MarketSessionState.SESSION_POSSIBLY_OPEN &&
        (comparison.status == SpotOhlcConsistencyStatus.DIVERGENT ||
            comparison.status == SpotOhlcConsistencyStatus.UNVERIFIED)
    ) minOf(ordinary, CANDLE_OPEN_STALE_REFRESH_INTERVAL_MILLIS) else ordinary

    /** Retry delay inside one bounded request cycle; calendar retries stay unchanged. */
    fun retryDelayMillis(
        feedKey: String,
        session: MarketSessionSnapshot,
        failedAttemptNumber: Int
    ): Long {
        val baseDelay = MarketDataRetryPolicy.delayBeforeRetryMillis(failedAttemptNumber)
        val multiplier = when {
            !isSessionSensitiveMarketFeed(feedKey) -> 1L
            session.state == MarketSessionState.WEEKEND_CLOSED -> WEEKEND_RETRY_MULTIPLIER
            session.state == MarketSessionState.POSSIBLE_DAILY_MAINTENANCE ->
                MAINTENANCE_RETRY_MULTIPLIER
            else -> 1L
        }
        return baseDelay * multiplier
    }

    /**
     * Cooldown after a failed half-open probe. Calendar and unknown feeds keep
     * the Stage 4.16 defaults; only spot and OHLC feeds use session context.
     */
    fun circuitCooldownMillis(
        feedKey: String,
        session: MarketSessionSnapshot,
        consecutiveFailures: Int,
        failureThreshold: Int = DEFAULT_CIRCUIT_FAILURE_THRESHOLD
    ): Long {
        require(consecutiveFailures > 0)
        require(failureThreshold > 0)

        val (initialCooldown, maximumCooldown) = when {
            !isSessionSensitiveMarketFeed(feedKey) ->
                STANDARD_CIRCUIT_INITIAL_COOLDOWN_MILLIS to
                    STANDARD_CIRCUIT_MAXIMUM_COOLDOWN_MILLIS
            session.state == MarketSessionState.WEEKEND_CLOSED ->
                WEEKEND_CIRCUIT_INITIAL_COOLDOWN_MILLIS to
                    WEEKEND_CIRCUIT_MAXIMUM_COOLDOWN_MILLIS
            session.state == MarketSessionState.POSSIBLE_DAILY_MAINTENANCE ->
                MAINTENANCE_CIRCUIT_INITIAL_COOLDOWN_MILLIS to
                    MAINTENANCE_CIRCUIT_MAXIMUM_COOLDOWN_MILLIS
            else ->
                STANDARD_CIRCUIT_INITIAL_COOLDOWN_MILLIS to
                    STANDARD_CIRCUIT_MAXIMUM_COOLDOWN_MILLIS
        }

        val exponent = (consecutiveFailures - failureThreshold).coerceAtLeast(0).coerceAtMost(20)
        val multiplier = 1L shl exponent
        return if (initialCooldown > maximumCooldown / multiplier) {
            maximumCooldown
        } else {
            (initialCooldown * multiplier).coerceAtMost(maximumCooldown)
        }
    }

    fun scheduleDescription(
        session: MarketSessionSnapshot,
        candleFreshness: CandleFreshness
    ): String {
        val spotInterval = refreshIntervalMillis("spot", session)
        val candleInterval = refreshIntervalMillis("candles:M5", session, candleFreshness)
        return "SESSION-AWARE RECOVERY • spot ${formatInterval(spotInterval)} • OHLC ${formatInterval(candleInterval)} • estimated UTC session only"
    }

    private fun isSessionSensitiveMarketFeed(feedKey: String): Boolean =
        feedKey == "spot" || feedKey.startsWith("candles:")

    private fun formatInterval(intervalMillis: Long): String = when {
        intervalMillis % 60_000L == 0L -> "${intervalMillis / 60_000L} min"
        intervalMillis % 1_000L == 0L -> "${intervalMillis / 1_000L} sec"
        else -> "${intervalMillis} ms"
    }
}
