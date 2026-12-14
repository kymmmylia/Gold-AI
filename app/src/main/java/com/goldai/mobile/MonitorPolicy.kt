package com.goldai.mobile

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class AlertKind(val title: String) {
    SIGNAL("Signal analysis"), NEWS("USD news"), NETWORK("Connectivity")
}

internal data class MonitorAlert(val kind: AlertKind, val key: String, val text: String, val expires: Long)

internal object MonitorPolicy {
    const val HISTORY_LIMIT = 100
    private val malaysia = DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.ENGLISH)
        .withZone(ZoneId.of("Asia/Kuala_Lumpur"))

    fun time(ms: Long): String = malaysia.format(Instant.ofEpochMilli(ms)) + " MYT"

    fun connection(previous: Boolean?, online: Boolean, now: Long): MonitorAlert? {
        if (previous == online || (previous == null && online)) return null
        val text = if (online) "Internet restored. Feed validation is still required."
            else "No validated internet connection. Monitoring will retry."
        return MonitorAlert(AlertKind.NETWORK, "network:$online:$now", text, now + 30 * 60_000L)
    }

    fun news(feed: CalendarFeedSnapshot?, now: Long): List<MonitorAlert> {
        if (feed == null || !CalendarFreshnessPolicy.isFresh(feed.fetchedAtEpochMillis, now)) return emptyList()
        return feed.events.filter {
            it.currency.equals("USD", true) && it.impact.equals("High", true) &&
                it.timestampMillis > now && it.timestampMillis <= now + 30 * 60_000L && it.title.isNotBlank()
        }.sortedBy { it.timestampMillis }.map {
            val title = it.title.trim().replace(Regex("\\s+"), " ").take(120)
            MonitorAlert(AlertKind.NEWS, "usd:${it.timestampMillis}:${title.lowercase(Locale.ROOT)}",
                "High impact • ${time(it.timestampMillis)} • $title", it.timestampMillis)
        }.distinctBy { it.key }
    }

    fun signal(side: QualifiedSignalSide, close: Long?, now: Long, integrity: LiveSignalIntegrityStatus,
               consistency: SpotOhlcConsistencyStatus): MonitorAlert? {
        if (side == QualifiedSignalSide.WAIT || close == null || close <= 0 ||
            integrity != LiveSignalIntegrityStatus.PASS || consistency != SpotOhlcConsistencyStatus.CONSISTENT ||
            close > now / 1000 || now / 1000 - close >= MarketTimeframe.M5.intervalSeconds ||
            MarketSessionPolicy.assess(now / 1000).state != MarketSessionState.SESSION_POSSIBLY_OPEN) return null
        return MonitorAlert(AlertKind.SIGNAL, "M5:$close:${side.name}",
            "XAUUSD ${side.label} • M5 close ${time(close * 1000)} • Analysis only",
            (close + MarketTimeframe.M5.intervalSeconds) * 1000)
    }

    fun pending(alerts: List<MonitorAlert>, seen: Set<String>, now: Long) =
        alerts.filter { it.expires > now && it.key !in seen }.distinctBy { it.key }
}
