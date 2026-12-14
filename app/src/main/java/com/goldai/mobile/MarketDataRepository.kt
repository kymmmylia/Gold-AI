package com.goldai.mobile

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CancellationException

internal data class SpotQuote(
    val priceUsdPerTroyOunce: Double,
    val asOf: String,
    val ageSeconds: Long?,
    val isFresh: Boolean,
    val providerStatus: String,
    val source: String,
    val fetchedAtEpochSeconds: Long = Instant.now().epochSecond
) {
    fun ageAt(nowEpochSeconds: Long): Long? =
        ageSeconds?.plus((nowEpochSeconds - fetchedAtEpochSeconds).coerceAtLeast(0L))

    fun isFreshAt(nowEpochSeconds: Long): Boolean =
        isFresh && nowEpochSeconds >= fetchedAtEpochSeconds &&
            ageAt(nowEpochSeconds)?.let { it in 0L..90L } == true
}

internal data class PriceCandle(
    val timestampSeconds: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

/** Small per-path cache that honours XAUS chart fair-use guidance. */
internal class ChartResponseCache(private val ttlSeconds: Long = 60L) {
    private data class Entry(val body: String, val fetchedAtEpochSeconds: Long)
    private val entries = mutableMapOf<String, Entry>()

    @Synchronized
    fun get(path: String, nowEpochSeconds: Long): String? {
        val entry = entries[path] ?: return null
        val age = nowEpochSeconds - entry.fetchedAtEpochSeconds
        if (age in 0 until ttlSeconds) return entry.body
        entries.remove(path)
        return null
    }

    @Synchronized
    fun put(path: String, body: String, fetchedAtEpochSeconds: Long) {
        entries[path] = Entry(body, fetchedAtEpochSeconds)
    }

    @Synchronized
    fun remove(path: String) {
        entries.remove(path)
    }
}

internal object MarketDataRepository {
    private const val BASE_URL = "https://xaus.com"
    private const val USER_AGENT = "GoldAI-Android/0.11.5"
    private const val CHART_RESPONSE_CACHE_TTL_SECONDS = 60L
    private const val MAXIMUM_CHART_RESPONSE_AGE_SECONDS = 300L
    private val chartResponseCache = ChartResponseCache(CHART_RESPONSE_CACHE_TTL_SECONDS)
    private val quoteRequests = SingleFlightRequestCoordinator<String, SpotQuote>()
    private val candleRequests = SingleFlightRequestCoordinator<String, CandleSeriesSnapshot>()
    private val jsonRequests = SingleFlightRequestCoordinator<String, JSONObject>()
    private val feedCircuitBreaker = FeedCircuitBreaker(
        cooldownPolicy = { feedKey, failures ->
            MarketFeedRecoveryPolicy.circuitCooldownMillis(
                feedKey = feedKey,
                session = MarketSessionPolicy.assess(Instant.now().epochSecond),
                consecutiveFailures = failures
            )
        }
    )

    /** Current circuit state for recovery scheduling; this performs no network work. */
    fun circuitSnapshot(feedKey: String): FeedCircuitSnapshot =
        feedCircuitBreaker.snapshot(feedKey)

    /**
     * Records one coalesced feed refresh cycle. Circuit-open rejections and
     * lifecycle cancellations are kept separate from actual provider failures.
     */
    private fun <T> withFeedDiagnostics(feedKey: String, operation: () -> T): T {
        FeedDiagnosticsRegistry.recordAttempt(feedKey)
        try {
            val result = operation()
            FeedDiagnosticsRegistry.recordSuccess(feedKey)
            return result
        } catch (cancelled: CancellationException) {
            FeedDiagnosticsRegistry.recordCancelled(
                feedKey,
                cancelled.message ?: "Refresh cancelled by app lifecycle."
            )
            throw cancelled
        } catch (blocked: FeedCircuitOpenException) {
            FeedDiagnosticsRegistry.recordCircuitOpen(
                feedKey,
                blocked.message ?: "Circuit breaker is open."
            )
            throw blocked
        } catch (error: Exception) {
            FeedDiagnosticsRegistry.recordFailure(
                feedKey,
                error.message ?: error::class.simpleName ?: "Unknown provider failure."
            )
            throw error
        }
    }

    fun fetchSpotQuote(): SpotQuote =
        quoteRequests.execute("spot") {
            withFeedDiagnostics("spot") {
                feedCircuitBreaker.execute("spot") { fetchSpotQuoteFromProvider() }
            }
        }

    private fun fetchSpotQuoteFromProvider(): SpotQuote {
        val json = getJson("/api/v1/spot?compact=1", "spot")
        return parseSpotQuote(json, Instant.now())
    }

    internal fun parseSpotQuote(json: JSONObject, now: Instant): SpotQuote {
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
            dataState.optString("as_of", "")
        )
        if (asOf.isBlank()) {
            throw IOException("The provider response has no price timestamp.")
        }

        val parsedAsOf = runCatching { Instant.parse(asOf) }.getOrNull()
            ?: throw IOException("The gold-price timestamp could not be verified.")
        if (parsedAsOf.isAfter(now)) {
            throw IOException("The gold-price timestamp is unexpectedly in the future.")
        }
        val providerAge = dataState.optLong("age_seconds", -1L).takeIf { it >= 0L }
        val localAge = Duration.between(parsedAsOf, now).seconds.coerceAtLeast(0L)
        val age = listOfNotNull(providerAge, localAge).maxOrNull()
        val generatedAt = json.optString("updated_at", "")
        val parsedGeneratedAt = runCatching { Instant.parse(generatedAt) }.getOrNull()
        if (generatedAt.isNotBlank() && parsedGeneratedAt == null) {
            throw IOException("Invalid response timestamp.")
        }
        if (parsedGeneratedAt != null && parsedGeneratedAt.isAfter(now.plusSeconds(120L))) {
            throw IOException("The market-data response timestamp is unexpectedly in the future.")
        }
        val responseAge = parsedGeneratedAt?.let {
            Duration.between(it, now).seconds.coerceAtLeast(0L)
        }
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
            ),
            fetchedAtEpochSeconds = now.epochSecond
        )
    }

    fun fetchFiveMinuteCandles(): List<PriceCandle> = fetchCandles("M5")

    fun fetchCandles(timeframe: String): List<PriceCandle> =
        fetchCandleSnapshot(timeframe).candles

    fun fetchCandleSnapshot(timeframeCode: String): CandleSeriesSnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
            ?: throw IOException("Unsupported chart timeframe: $timeframeCode")
        return candleRequests.execute(timeframe.code) {
            withFeedDiagnostics("candles:${timeframe.code}") {
                feedCircuitBreaker.execute("candles:${timeframe.code}") {
                    fetchCandleSnapshotFromProvider(timeframe)
                }
            }
        }
    }

    private fun fetchCandleSnapshotFromProvider(timeframe: MarketTimeframe): CandleSeriesSnapshot {
        val request = when (timeframe) {
            MarketTimeframe.M1 -> ChartRequest("1m", "1d")
            MarketTimeframe.M5 -> ChartRequest("5m", "5d")
            MarketTimeframe.M15 -> ChartRequest("15m", "5d")
            MarketTimeframe.M30 -> ChartRequest("30m", "1mo")
            MarketTimeframe.H1 -> ChartRequest("1h", "3mo")
            MarketTimeframe.H4 -> ChartRequest("1h", "3mo")
            MarketTimeframe.D1 -> ChartRequest("1d", "1y")
        }
        // Never certify a partial response when a request straddles a bar boundary.
        val requestedAt = Instant.now().epochSecond
        val path = "/api/v1/chart?symbol=xau&range=${request.range}&interval=${request.interval}"
        val json = getChartJson(path, "candles:${timeframe.code}")
        val points = json.optJSONArray("points")
            ?: throw IOException("The chart provider returned no candle list.")

        val rawCandles = buildList {
            for (index in 0 until points.length()) {
                val point = points.optJSONObject(index) ?: throw IOException("Invalid chart row at index $index.")
                add(
                    PriceCandle(
                        timestampSeconds = chartTimestampSeconds(point),
                        open = point.optDouble("o", Double.NaN),
                        high = point.optDouble("h", Double.NaN),
                        low = point.optDouble("l", Double.NaN),
                        close = point.optDouble("c", Double.NaN),
                        volume = point.optDouble("v", 0.0)
                    )
                )
            }
        }

        val snapshot = prepareProviderSnapshot(rawCandles, timeframe, minOf(requestedAt, Instant.now().epochSecond))
        return requireUsableProviderSnapshot(snapshot, timeframe.code)
    }

    // optLong can silently truncate a fractional time onto a valid candle boundary.
    internal fun chartTimestampSeconds(point: JSONObject): Long {
        val seconds = when (val value = point.opt("t")) {
            is Int -> value.toLong()
            is Long -> value
            else -> throw IOException("Chart timestamp must be an integer Unix second.")
        }
        if (seconds <= 0L) throw IOException("Chart timestamp must be positive.")
        return seconds // Keep off-grid seconds intact for the independent alignment gate.
    }

    /**
     * The live XAUS /chart payload carries data_state but may omit updated_at.
     * Require data_state.status=fresh. If updated_at is supplied, validate it;
     * otherwise rely on completed-candle timestamps and signal freshness gates.
     */
    internal fun validateChartResponseFreshness(json: JSONObject, now: Instant) {
        val dataState = json.optJSONObject("data_state")
            ?: throw IOException("The chart provider response has no data_state freshness metadata.")
        val status = dataState.optString("status", "unknown").trim().lowercase()
        if (status != "fresh") {
            throw IOException("The chart provider OHLC data is $status; waiting for a fresh chart response.")
        }
        if (json.has("updated_at") && !json.isNull("updated_at")) {
            val updatedAtText = json.optString("updated_at", "").trim()
            if (updatedAtText.isBlank()) throw IOException("The chart provider updated_at timestamp is blank.")
            val updatedAt = runCatching { Instant.parse(updatedAtText) }.getOrNull()
                ?: throw IOException("The chart provider updated_at timestamp could not be verified.")
            if (updatedAt.isAfter(now.plusSeconds(120L))) {
                throw IOException("The chart provider response timestamp is unexpectedly in the future.")
            }
            val age = Duration.between(updatedAt, now).seconds.coerceAtLeast(0L)
            if (age > MAXIMUM_CHART_RESPONSE_AGE_SECONDS) {
                throw IOException("The chart provider response is ${age}s old; waiting for a fresh OHLC response.")
            }
        }
    }

    private fun getChartJson(path: String, feedKey: String): JSONObject {
        fun cached(nowEpochSeconds: Long): JSONObject? {
            val body = chartResponseCache.get(path, nowEpochSeconds) ?: return null
            val parsed = runCatching { JSONObject(body) }.getOrNull()
            if (parsed == null) { chartResponseCache.remove(path); return null }
            return try {
                validateChartResponseFreshness(parsed, Instant.ofEpochSecond(nowEpochSeconds))
                parsed
            } catch (_: IOException) {
                chartResponseCache.remove(path)
                null
            }
        }
        cached(Instant.now().epochSecond)?.let { return it }
        val response = jsonRequests.execute(path) {
            cached(Instant.now().epochSecond) ?: run {
                val fresh = getJsonWithRetry(path, feedKey)
                validateChartResponseFreshness(fresh, Instant.now())
                chartResponseCache.put(path, fresh.toString(), Instant.now().epochSecond)
                fresh
            }
        }
        return JSONObject(response.toString())
    }

    internal fun requireUsableProviderSnapshot(
        snapshot: CandleSeriesSnapshot,
        timeframeCode: String
    ): CandleSeriesSnapshot {
        if (snapshot.candles.isEmpty()) {
            throw IOException("The chart provider returned no valid $timeframeCode candles after validation.")
        }
        return snapshot
    }

    /** Preserve raw-provider diagnostics; aggregate H4 only from complete H1 buckets. */
    internal fun prepareProviderSnapshot(
        rawCandles: List<PriceCandle>,
        timeframe: MarketTimeframe,
        nowEpochSeconds: Long = Instant.now().epochSecond
    ): CandleSeriesSnapshot {
        val sourceTimeframe = if (timeframe == MarketTimeframe.H4) MarketTimeframe.H1 else timeframe
        val sourceSnapshot = QuantDataPipeline.prepare(rawCandles, sourceTimeframe, nowEpochSeconds)
        val snapshot = if (timeframe == MarketTimeframe.H4) {
            val aggregated = QuantDataPipeline.aggregateFourHourCandles(sourceSnapshot.candles, nowEpochSeconds)
            val analysis = QuantDataPipeline.prepare(aggregated, timeframe, nowEpochSeconds)
            analysis.copy(quality = analysis.quality.copy(
                sourceCandlesReceived = sourceSnapshot.quality.sourceCandlesReceived,
                validSourceCandles = sourceSnapshot.quality.validSourceCandles,
                rejectedSourceCandles = sourceSnapshot.quality.rejectedSourceCandles,
                duplicateSourceCandles = sourceSnapshot.quality.duplicateSourceCandles,
                recentMissingCandles = maxOf(
                    analysis.quality.recentMissingCandles,
                    sourceSnapshot.quality.recentMissingCandles
                ),
                conflictingDuplicateCandles = maxOf(
                    analysis.quality.conflictingDuplicateCandles,
                    sourceSnapshot.quality.conflictingDuplicateCandles
                ),
                recentConflictingDuplicateCandles = maxOf(
                    analysis.quality.recentConflictingDuplicateCandles,
                    sourceSnapshot.quality.recentConflictingDuplicateCandles
                ),
                warnings = (sourceSnapshot.quality.warnings + analysis.quality.warnings).distinct(),
                sourceAnomalies = sourceSnapshot.quality.anomalies,
                sourceCloseJumpBaselineSamples = sourceSnapshot.quality.closeJumpBaselineSamples
            ))
        } else sourceSnapshot
        // An in-progress value cannot become a verified close by sitting in memory.
        // Keep raw counts and anomaly evidence, but require a refetch after close.
        val completed = snapshot.candles.filter { it.timestampSeconds <= nowEpochSeconds - timeframe.intervalSeconds }
        val retained = completed.takeLast(1_500)
        val excluded = snapshot.candles.size - completed.size
        val last = retained.lastOrNull()?.timestampSeconds
        return snapshot.copy(
            candles = retained,
            quality = snapshot.quality.copy(
                analysisCandles = retained.size,
                lastCandleTimestampSeconds = last,
                lastCandleAgeSeconds = last?.let { nowEpochSeconds - it },
                hasMinimumHistory = retained.size >= QuantDataPipeline.MINIMUM_HISTORY_CANDLES,
                warnings = if (excluded == 0) snapshot.quality.warnings else
                    snapshot.quality.warnings + "Excluded $excluded unfinished bar(s) pending a post-close refresh."
            )
        )
    }

    private fun getJson(path: String, feedKey: String): JSONObject =
        jsonRequests.execute(path) { getJsonWithRetry(path, feedKey) }

    private fun getJsonWithRetry(path: String, feedKey: String): JSONObject {
        var attempt = 1
        while (true) {
            try {
                return getJsonOnce(path)
            } catch (error: IOException) {
                if (!MarketDataRetryPolicy.shouldRetry(error, attempt)) throw error
                val waitMillis = MarketFeedRecoveryPolicy.retryDelayMillis(
                    feedKey = feedKey,
                    session = MarketSessionPolicy.assess(Instant.now().epochSecond),
                    failedAttemptNumber = attempt
                )
                try {
                    Thread.sleep(waitMillis)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw CancellationException("Market-data retry was cancelled.").also {
                        it.initCause(interrupted)
                    }
                }
                attempt += 1
            }
        }
    }

    private fun getJsonOnce(path: String): JSONObject {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Cache-Control", "no-cache")
            useCaches = false
        }

        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                // Consume a small error body before disconnecting where available.
                connection.errorStream?.use { stream ->
                    runCatching {
                        BoundedResponseReader.readUtf8(
                            stream,
                            BoundedResponseReader.MAX_ERROR_BODY_BYTES,
                            "Market-data error response"
                        )
                    }
                }
                throw MarketDataHttpException(responseCode)
            }

            val body = connection.inputStream.use { input ->
                BoundedResponseReader.readUtf8(
                    input,
                    BoundedResponseReader.MAX_MARKET_DATA_BYTES,
                    "Market-data response"
                )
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
        val range: String
    )
}
