package com.goldai.mobile

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset

internal enum class MarketSessionState(val label: String) {
    WEEKEND_CLOSED("WEEKEND CLOSED"),
    POSSIBLE_DAILY_MAINTENANCE("POSSIBLE DAILY BREAK"),
    SESSION_POSSIBLY_OPEN("SESSION POSSIBLY OPEN")
}

internal data class MarketSessionSnapshot(
    val state: MarketSessionState,
    val asOfEpochSeconds: Long,
    val detail: String
)

/**
 * Approximate global spot-gold schedule used only to explain stale-feed context.
 * It is not a broker calendar, an exchange status feed, or a trading permission.
 * Provider/broker schedules and daylight-saving transitions can shift the UTC
 * windows. Candle freshness and validation gates always remain authoritative.
 */
internal object MarketSessionPolicy {
    private const val WEEKLY_CLOSE_MINUTE_UTC = 21 * 60
    private const val WEEKLY_OPEN_MINUTE_UTC = 22 * 60
    private const val DAILY_BREAK_START_MINUTE_UTC = 21 * 60
    private const val DAILY_BREAK_END_MINUTE_UTC = 22 * 60

    fun assess(nowEpochSeconds: Long): MarketSessionSnapshot {
        val utc = Instant.ofEpochSecond(nowEpochSeconds).atZone(ZoneOffset.UTC)
        val minuteOfDay = utc.hour * 60 + utc.minute

        val state = when {
            utc.dayOfWeek == DayOfWeek.SATURDAY -> MarketSessionState.WEEKEND_CLOSED
            utc.dayOfWeek == DayOfWeek.FRIDAY && minuteOfDay >= WEEKLY_CLOSE_MINUTE_UTC ->
                MarketSessionState.WEEKEND_CLOSED
            utc.dayOfWeek == DayOfWeek.SUNDAY && minuteOfDay < WEEKLY_OPEN_MINUTE_UTC ->
                MarketSessionState.WEEKEND_CLOSED
            utc.dayOfWeek in setOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY
            ) && minuteOfDay in DAILY_BREAK_START_MINUTE_UTC until DAILY_BREAK_END_MINUTE_UTC ->
                MarketSessionState.POSSIBLE_DAILY_MAINTENANCE
            else -> MarketSessionState.SESSION_POSSIBLY_OPEN
        }

        val detail = when (state) {
            MarketSessionState.WEEKEND_CLOSED ->
                "Approximate global spot-gold weekend closure window (UTC). Broker/provider hours and daylight-saving changes may differ."
            MarketSessionState.POSSIBLE_DAILY_MAINTENANCE ->
                "Possible daily rollover or maintenance window (UTC estimate). This does not confirm that the provider is closed."
            MarketSessionState.SESSION_POSSIBLY_OPEN ->
                "The approximate weekly schedule suggests a session may be available; this is not confirmation from the provider or broker."
        }

        return MarketSessionSnapshot(
            state = state,
            asOfEpochSeconds = nowEpochSeconds,
            detail = detail
        )
    }
}
