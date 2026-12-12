package com.goldai.mobile

import org.json.JSONArray
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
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

internal object EconomicCalendarRepository {
    private const val CALENDAR_URL = "https://nfs.faireconomy.media/ff_calendar_thisweek.json"
    private const val MAX_CACHED_RESPONSE_AGE_SECONDS = 30L * 60L
    private val requests = SingleFlightRequestCoordinator<String, List<CalendarEvent>>()

    fun fetchUsdEvents(): List<CalendarEvent> =
        requests.execute("usd-weekly-calendar") { fetchUsdEventsWithRetry() }

    private fun fetchUsdEventsWithRetry(): List<CalendarEvent> {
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

    private fun fetchUsdEventsOnce(): List<CalendarEvent> {
        val connection = (URL(CALENDAR_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "GoldAI-Android/0.8.9")
            setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
            setRequestProperty("Pragma", "no-cache")
            useCaches = false
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                connection.errorStream?.use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                }
                throw MarketDataHttpException(status)
            }

            val ageHeader = connection.getHeaderField("Age")?.trim()?.toLongOrNull()
            if (ageHeader != null && ageHeader > MAX_CACHED_RESPONSE_AGE_SECONDS) {
                throw IOException("The economic calendar provider returned a cached response older than 30 minutes.")
            }

            val body = connection.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            }
            return parseUsdEvents(body, System.currentTimeMillis())
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseUsdEvents(body: String, nowMillis: Long): List<CalendarEvent> {
        val array = JSONArray(body)
        val earliestMillis = nowMillis - 3 * 60 * 60 * 1_000L
        val latestMillis = nowMillis + 8 * 24 * 60 * 60 * 1_000L

        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val currency = item.optString("country", item.optString("currency", ""))
                    .trim()
                    .uppercase()
                val impact = item.optString("impact", "")
                    .trim()
                    .lowercase()
                    .replaceFirstChar { it.uppercase() }
                val title = item.optString("title", "").trim()
                val dateText = item.optString("date", "").trim()

                if (currency != "USD" || title.isBlank() || impact !in setOf("High", "Medium")) continue

                val eventTime = runCatching { OffsetDateTime.parse(dateText).toInstant() }
                    .recoverCatching { Instant.parse(dateText) }
                    .getOrNull() ?: continue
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
