package com.goldai.mobile

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime

internal data class CalendarEvent(
    val title: String,
    val currency: String,
    val impact: String,
    val timestampMillis: Long,
    val forecast: String,
    val previous: String,
    val actual: String
)

internal data class CalendarFeedSnapshot(
    val events: List<CalendarEvent>,
    val fetchedAtEpochMillis: Long
)

internal object EconomicCalendarRepository {
    private const val CALENDAR_URL = "https://nfs.faireconomy.media/ff_calendar_thisweek.json"
    private const val MAX_CACHED_RESPONSE_AGE_SECONDS = 30L * 60L
    private val feedCircuitBreaker = FeedCircuitBreaker()
    private val requests = SingleFlightRequestCoordinator<String, CalendarFeedSnapshot>()

    fun fetchSnapshot(): CalendarFeedSnapshot =
        requests.execute("usd-weekly-calendar") {
            feedCircuitBreaker.execute("calendar") { fetchUsdEventsWithRetry() }
        }

    fun fetchUsdEvents(): List<CalendarEvent> = fetchSnapshot().events

    private fun fetchUsdEventsWithRetry(): CalendarFeedSnapshot {
        var attempt = 1
        while (true) {
            try {
                return fetchUsdEventsOnce()
            } catch (error: IOException) {
                if (!MarketDataRetryPolicy.shouldRetry(error, attempt)) throw error
                try {
                    Thread.sleep(MarketDataRetryPolicy.delayBeforeRetryMillis(attempt))
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Economic calendar retry was interrupted.", interrupted)
                }
                attempt += 1
            }
        }
    }

    private fun fetchUsdEventsOnce(): CalendarFeedSnapshot {
        val connection = (URL(CALENDAR_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "GoldAI-Android/0.10.2")
            setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
            setRequestProperty("Pragma", "no-cache")
            useCaches = false
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                connection.errorStream?.use { stream ->
                    runCatching {
                        BoundedResponseReader.readUtf8(
                            stream,
                            BoundedResponseReader.MAX_ERROR_BODY_BYTES,
                            "Economic-calendar error response"
                        )
                    }
                }
                throw MarketDataHttpException(status)
            }

            val nowMillis = System.currentTimeMillis()
            val ageHeaderText = connection.getHeaderField("Age")?.trim()
            val ageHeaderSeconds = ageHeaderText?.toLongOrNull()
                ?: if (ageHeaderText == null) 0L else throw IOException("The economic calendar response has an invalid cache-age header.")
            if (ageHeaderSeconds < 0L) {
                throw IOException("The economic calendar response has an invalid cache-age header.")
            }
            val dateHeaderMillis = connection.getHeaderFieldDate("Date", -1L)
            val ageFromDateSeconds = if (dateHeaderMillis > 0L) {
                ((nowMillis - dateHeaderMillis).coerceAtLeast(0L) / 1_000L)
            } else {
                0L
            }
            val responseAgeSeconds = maxOf(ageHeaderSeconds, ageFromDateSeconds)
            if (responseAgeSeconds > MAX_CACHED_RESPONSE_AGE_SECONDS) {
                throw IOException("The economic calendar provider returned a cached response older than 30 minutes.")
            }

            val body = connection.inputStream.use { stream ->
                BoundedResponseReader.readUtf8(
                    stream,
                    BoundedResponseReader.MAX_CALENDAR_BYTES,
                    "Economic-calendar response"
                )
            }
            return CalendarFeedSnapshot(
                events = parseUsdEvents(body, nowMillis, strict = true),
                fetchedAtEpochMillis = nowMillis - responseAgeSeconds * 1_000L
            )
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseUsdEvents(body: String, nowMillis: Long, strict: Boolean = false): List<CalendarEvent> {
        val array = JSONArray(body)
        val earliestMillis = nowMillis - 3 * 60 * 60 * 1_000L
        val latestMillis = nowMillis + 8 * 24 * 60 * 60 * 1_000L

        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index)
                if (item == null) {
                    if (strict) throw IOException("The economic calendar contains an invalid event record.")
                    continue
                }
                val currency = item.optString("country", "")
                    .ifBlank { item.optString("currency", "") }
                    .trim()
                    .uppercase()
                val impact = item.optString("impact", "")
                    .trim()
                    .lowercase()
                    .replaceFirstChar { it.uppercase() }
                val title = item.optString("title", "").trim()
                val dateText = item.optString("date", "").trim()

                if (strict && (currency.isBlank() || impact.isBlank())) throw IOException("The economic calendar contains an event with missing currency or impact.")
                if (currency != "USD" || impact !in setOf("High", "Medium")) continue
                if (title.isBlank()) {
                    if (strict) throw IOException("A relevant USD calendar event has no title.")
                    continue
                }

                val eventTime = runCatching { OffsetDateTime.parse(dateText).toInstant() }
                    .recoverCatching { Instant.parse(dateText) }
                    .getOrNull()
                if (eventTime == null) {
                    if (strict) throw IOException("A relevant USD calendar event has an invalid timestamp.")
                    continue
                }
                val eventMillis = eventTime.toEpochMilli()
                if (eventMillis !in earliestMillis..latestMillis) continue

                add(
                    CalendarEvent(
                        title = title,
                        currency = currency,
                        impact = impact,
                        timestampMillis = eventMillis,
                        forecast = item.optString("forecast", "").ifBlank { "—" },
                        previous = item.optString("previous", "").ifBlank { "—" },
                        actual = item.optString("actual", "").ifBlank { "—" }
                    )
                )
            }
        }
            .distinctBy { Triple(it.timestampMillis, it.currency, it.title.lowercase()) }
            .sortedBy { it.timestampMillis }
    }
}
