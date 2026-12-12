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

    fun fetchUsdEvents(): List<CalendarEvent> {
        val connection = (URL(CALENDAR_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "GoldAI-Android/0.8.6")
            useCaches = true
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("Economic calendar request failed (HTTP $status).")
            val body = connection.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            }
            val array = JSONArray(body)
            val nowMillis = System.currentTimeMillis()
            val earliestMillis = nowMillis - 3 * 60 * 60 * 1000L
            val latestMillis = nowMillis + 8 * 24 * 60 * 60 * 1000L
            return buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val currency = item.optString("country", item.optString("currency", "")).uppercase()
                    val impact = item.optString("impact", "").replaceFirstChar { it.uppercase() }
                    val title = item.optString("title", "").trim()
                    val dateText = item.optString("date", "")
                    if (currency != "USD" || title.isBlank() || impact !in setOf("High", "Medium")) continue
                    val time = runCatching { OffsetDateTime.parse(dateText).toInstant() }
                        .recoverCatching { Instant.parse(dateText) }
                        .getOrNull() ?: continue
                    val eventMillis = time.toEpochMilli()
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
            }.sortedBy { it.timestampMillis }
        } finally {
            connection.disconnect()
        }
    }
}
