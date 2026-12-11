package com.goldai.mobile

import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant

internal data class SpotQuote(
    val priceUsdPerTroyOunce: Double,
    val asOf: String,
    val ageSeconds: Long?,
    val isFresh: Boolean,
    val providerStatus: String,
    val source: String
)

internal data class PriceCandle(
    val timestampSeconds: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

internal object MarketDataRepository {
    private const val BASE_URL = "https://xaus.com"
    private const val USER_AGENT = "GoldAI-Android/0.3.0"

    fun fetchSpotQuote(): SpotQuote {
        val json = getJson("/api/v1/spot?compact=1")
        val price = json.optDouble("spot_usd_oz", Double.NaN)
        if (!price.isFinite() || price <= 0.0) {
            throw IOException("The market-data provider returned an invalid gold price.")
        }

        val dataState = json.optJSONObject("data_state") ?: JSONObject()
        val providerStatus = dataState.optString("status", "unknown").lowercase()
        if (providerStatus == "unavailable") {
            throw IOException("The provider currently has no verified gold price.")
        }

        val asOf = firstNonBlank(
            json.optString("price_as_of", ""),
            dataState.optString("as_of", ""),
            json.optString("updated_at", "")
        )
        if (asOf.isBlank()) {
            throw IOException("The provider response has no price timestamp.")
        }

        val providerAge = dataState.optLong("age_seconds", -1L).takeIf { it >= 0L }
        val localAge = runCatching {
            Duration.between(Instant.parse(asOf), Instant.now()).seconds.coerceAtLeast(0L)
        }.getOrNull()
        val age = listOfNotNull(providerAge, localAge).maxOrNull()
        val generatedAt = json.optString("updated_at", "")
        val responseAge = runCatching {
            Duration.between(Instant.parse(generatedAt), Instant.now()).seconds.coerceAtLeast(0L)
        }.getOrNull()
        val fresh = providerStatus == "fresh" && age != null && age <= 90L &&
            (responseAge == null || responseAge <= 180L)

        return SpotQuote(
            priceUsdPerTroyOunce = price,
            asOf = asOf,
            ageSeconds = age,
            isFresh = fresh,
            providerStatus = providerStatus,
            source = firstNonBlank(
                json.optString("price_source", ""),
                dataState.optString("source", ""),
                "XAUS public spot feed"
            )
        )
    }

    fun fetchFiveMinuteCandles(): List<PriceCandle> = fetchCandles("M5")

    fun fetchCandles(timeframe: String): List<PriceCandle> {
        val request = when (timeframe.uppercase()) {
            "M1" -> ChartRequest("1m", "1d", false)
            "M5" -> ChartRequest("5m", "5d", false)
            "M15" -> ChartRequest("15m", "5d", false)
            "M30" -> ChartRequest("30m", "1mo", false)
            "H1" -> ChartRequest("1h", "3mo", false)
            "H4" -> ChartRequest("1h", "3mo", true)
            "D1" -> ChartRequest("1d", "1y", false)
            else -> ChartRequest("5m", "5d", false)
        }
        val json = getJson(
            "/api/v1/chart?symbol=xau&range=${request.range}&interval=${request.interval}"
        )
        val points = json.optJSONArray("points")
            ?: throw IOException("The chart provider returned no candle list.")

        val candles = buildList {
            for (index in 0 until points.length()) {
                val point = points.optJSONObject(index) ?: continue
                val candle = PriceCandle(
                    timestampSeconds = point.optLong("t", 0L),
                    open = point.optDouble("o", Double.NaN),
                    high = point.optDouble("h", Double.NaN),
                    low = point.optDouble("l", Double.NaN),
                    close = point.optDouble("c", Double.NaN),
                    volume = point.optDouble("v", 0.0)
                )
                val validNumbers = candle.open.isFinite() && candle.high.isFinite() &&
                    candle.low.isFinite() && candle.close.isFinite()
                if (
                    candle.timestampSeconds > 0L && validNumbers &&
                    candle.open > 0.0 && candle.high > 0.0 && candle.low > 0.0 &&
                    candle.close > 0.0 && candle.volume.isFinite() &&
                    candle.high >= maxOf(candle.open, candle.close, candle.low) &&
                    candle.low <= minOf(candle.open, candle.close, candle.high)
                ) {
                    add(candle)
                }
            }
        }.sortedBy { it.timestampSeconds }

        val normalized = if (request.aggregateFourHours) aggregateFourHourCandles(candles) else candles
        return normalized.takeLast(1500)
    }

    private fun aggregateFourHourCandles(hourly: List<PriceCandle>): List<PriceCandle> {
        return hourly.groupBy { it.timestampSeconds / 14_400L }
            .toSortedMap()
            .mapNotNull { (bucket, group) ->
                val ordered = group.sortedBy { it.timestampSeconds }
                if (ordered.isEmpty()) return@mapNotNull null
                PriceCandle(
                    timestampSeconds = bucket * 14_400L,
                    open = ordered.first().open,
                    high = ordered.maxOf { it.high },
                    low = ordered.minOf { it.low },
                    close = ordered.last().close,
                    volume = ordered.sumOf { it.volume }
                )
            }
    }

    private fun getJson(path: String): JSONObject {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
            useCaches = true
        }

        try {
            val responseCode = connection.responseCode
            val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            }.orEmpty()

            if (responseCode !in 200..299) {
                throw IOException("Market-data request failed (HTTP $responseCode).")
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun firstNonBlank(vararg values: String): String =
        values.firstOrNull { it.isNotBlank() }.orEmpty()

    private data class ChartRequest(
        val interval: String,
        val range: String,
        val aggregateFourHours: Boolean
    )
}
