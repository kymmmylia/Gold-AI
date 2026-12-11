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
    private const val USER_AGENT = "GoldAI-Android/0.2.0"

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
        val fresh = providerStatus == "fresh" && age != null && age <= 90L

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

    fun fetchFiveMinuteCandles(): List<PriceCandle> {
        val json = getJson("/api/v1/chart?symbol=xau&range=1d&interval=5m")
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
                if (
                    candle.timestampSeconds > 0L &&
                    candle.open.isFinite() &&
                    candle.high.isFinite() &&
                    candle.low.isFinite() &&
                    candle.close.isFinite() &&
                    candle.high >= candle.low &&
                    candle.open > 0.0 &&
                    candle.close > 0.0
                ) {
                    add(candle)
                }
            }
        }
        return candles.takeLast(120)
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
}
