package com.goldai.mobile

import kotlin.math.abs
import kotlin.math.max

internal enum class StructureBias(val label: String) {
    BULLISH("Bullish"),
    BEARISH("Bearish"),
    NEUTRAL("Neutral")
}

internal enum class SwingKind {
    HIGH,
    LOW
}

internal enum class StructureDirection(val label: String) {
    BULLISH("Bullish"),
    BEARISH("Bearish")
}

internal enum class StructureEventType(val label: String) {
    BOS("Break of Structure"),
    CHOCH("Change of Character"),
    INITIAL_BREAK("Initial Structure Break")
}

internal enum class LiquiditySide(val label: String, val shortLabel: String) {
    BUY_SIDE("Buy-side liquidity", "BSL"),
    SELL_SIDE("Sell-side liquidity", "SSL")
}

internal enum class LiquidityClass(val label: String) {
    EXTERNAL("External"),
    INTERNAL("Internal")
}

internal data class SwingPoint(
    val index: Int,
    val timestampSeconds: Long,
    val price: Double,
    val kind: SwingKind
)

internal data class StructureEvent(
    val type: StructureEventType,
    val direction: StructureDirection,
    val level: Double,
    val candleTimestampSeconds: Long,
    val swingTimestampSeconds: Long
)

internal data class LiquidityPool(
    val side: LiquiditySide,
    val classification: LiquidityClass,
    val price: Double,
    val touches: Int,
    val firstTimestampSeconds: Long,
    val lastTimestampSeconds: Long
)

internal data class LiquiditySweep(
    val side: LiquiditySide,
    val level: Double,
    val wickExtreme: Double,
    val timestampSeconds: Long
)

internal data class MarketStructureSnapshot(
    val timeframe: String,
    val bias: StructureBias,
    val confirmedCandleCount: Int,
    val swingHighs: List<SwingPoint>,
    val swingLows: List<SwingPoint>,
    val events: List<StructureEvent>,
    val liquidityPools: List<LiquidityPool>,
    val sweeps: List<LiquiditySweep>,
    val isReady: Boolean,
    val message: String,
    val warning: String
) {
    val latestEvent: StructureEvent?
        get() = events.lastOrNull()

    val latestSweep: LiquiditySweep?
        get() = sweeps.lastOrNull()
}

/**
 * Confirmed-candle market-structure analysis for XAUUSD.
 *
 * Pivots require two completed bars on both sides. BOS/CHoCH events are only
 * recorded on a candle close crossing a previously confirmed swing level.
 * This module describes price structure; it does not create trade signals.
 */
internal object MarketStructureEngine {
    private const val PIVOT_STRENGTH = 2
    private const val MINIMUM_CONFIRMED_CANDLES = 24
    private const val MAX_ANALYSIS_CANDLES = 240
    private const val LIQUIDITY_LOOKBACK_CANDLES = 120
    private const val MAX_SWINGS_FOR_SWEEP_SCAN = 8
    private const val MAX_DISPLAY_SWINGS = 8
    private const val MAX_DISPLAY_EVENTS = 8
    private const val MAX_DISPLAY_SWEEPS = 6
    private const val MINIMUM_LIQUIDITY_TOLERANCE = 0.05
    private const val SWEEP_EPSILON = 0.01

    private data class ConfirmedPivot(
        val point: SwingPoint,
        val confirmationIndex: Int
    )

    fun analyze(
        rawCandles: List<PriceCandle>,
        timeframeCode: String,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L
    ): MarketStructureSnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
            ?: return emptySnapshot(timeframeCode.uppercase(), "Unsupported timeframe.")

        val validated = QuantDataPipeline.prepare(rawCandles, timeframe, nowEpochSeconds).candles
        val completed = validated.filter {
            it.timestampSeconds + timeframe.intervalSeconds <= nowEpochSeconds
        }
        return analyzeValidatedCompleted(completed, timeframe.code)
    }

    /**
     * Fast path for callers that already hold QuantDataPipeline-validated,
     * chronological, completed candles. This deliberately skips duplicate
     * validation, sorting and anomaly scans; raw-input callers must use analyze().
     */
    internal fun analyzeValidatedCompleted(
        completedCandles: List<PriceCandle>,
        timeframeCode: String
    ): MarketStructureSnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
            ?: return emptySnapshot(timeframeCode.uppercase(), "Unsupported timeframe.")
        val completed = completedCandles.takeLast(MAX_ANALYSIS_CANDLES)

        if (completed.isEmpty()) {
            return emptySnapshot(timeframe.code, "Waiting for completed market candles.")
        }

        val pivots = findConfirmedPivots(completed)
        val confirmedHighs = mutableListOf<SwingPoint>()
        val confirmedLows = mutableListOf<SwingPoint>()
        val pivotsByConfirmation = pivots.groupBy { it.confirmationIndex }
        val brokenHighIndices = mutableSetOf<Int>()
        val brokenLowIndices = mutableSetOf<Int>()
        val sweptHighIndices = mutableSetOf<Int>()
        val sweptLowIndices = mutableSetOf<Int>()
        val events = mutableListOf<StructureEvent>()
        val sweeps = mutableListOf<LiquiditySweep>()
        var bias = StructureBias.NEUTRAL

        completed.indices.forEach { candleIndex ->
            pivotsByConfirmation[candleIndex].orEmpty().forEach { confirmed ->
                when (confirmed.point.kind) {
                    SwingKind.HIGH -> confirmedHighs.add(confirmed.point)
                    SwingKind.LOW -> confirmedLows.add(confirmed.point)
                }
            }

            if (bias == StructureBias.NEUTRAL) {
                bias = inferInitialBias(confirmedHighs, confirmedLows)
            }

            val candle = completed[candleIndex]
            val previousClose = completed.getOrNull(candleIndex - 1)?.close

            if (previousClose != null) {
                confirmedHighs.asReversed().take(MAX_SWINGS_FOR_SWEEP_SCAN).forEach { swing ->
                    if (
                        swing.index < candleIndex &&
                        swing.index !in brokenHighIndices &&
                        swing.index !in sweptHighIndices &&
                        previousClose <= swing.price &&
                        candle.high > swing.price + SWEEP_EPSILON &&
                        candle.close < swing.price
                    ) {
                        sweeps.add(
                            LiquiditySweep(
                                side = LiquiditySide.BUY_SIDE,
                                level = swing.price,
                                wickExtreme = candle.high,
                                timestampSeconds = candle.timestampSeconds
                            )
                        )
                        sweptHighIndices.add(swing.index)
                    }
                }

                confirmedLows.asReversed().take(MAX_SWINGS_FOR_SWEEP_SCAN).forEach { swing ->
                    if (
                        swing.index < candleIndex &&
                        swing.index !in brokenLowIndices &&
                        swing.index !in sweptLowIndices &&
                        previousClose >= swing.price &&
                        candle.low < swing.price - SWEEP_EPSILON &&
                        candle.close > swing.price
                    ) {
                        sweeps.add(
                            LiquiditySweep(
                                side = LiquiditySide.SELL_SIDE,
                                level = swing.price,
                                wickExtreme = candle.low,
                                timestampSeconds = candle.timestampSeconds
                            )
                        )
                        sweptLowIndices.add(swing.index)
                    }
                }
            }

            if (previousClose != null) {
                val latestHigh = confirmedHighs.lastOrNull()
                if (
                    latestHigh != null &&
                    latestHigh.index < candleIndex &&
                    latestHigh.index !in brokenHighIndices &&
                    previousClose <= latestHigh.price &&
                    candle.close > latestHigh.price
                ) {
                    val direction = StructureDirection.BULLISH
                    val type = when (bias) {
                        StructureBias.BEARISH -> StructureEventType.CHOCH
                        StructureBias.BULLISH -> StructureEventType.BOS
                        StructureBias.NEUTRAL -> StructureEventType.INITIAL_BREAK
                    }
                    events.add(
                        StructureEvent(
                            type = type,
                            direction = direction,
                            level = latestHigh.price,
                            candleTimestampSeconds = candle.timestampSeconds,
                            swingTimestampSeconds = latestHigh.timestampSeconds
                        )
                    )
                    brokenHighIndices.add(latestHigh.index)
                    bias = StructureBias.BULLISH
                } else {
                    val latestLow = confirmedLows.lastOrNull()
                    if (
                        latestLow != null &&
                        latestLow.index < candleIndex &&
                        latestLow.index !in brokenLowIndices &&
                        previousClose >= latestLow.price &&
                        candle.close < latestLow.price
                    ) {
                        val direction = StructureDirection.BEARISH
                        val type = when (bias) {
                            StructureBias.BULLISH -> StructureEventType.CHOCH
                            StructureBias.BEARISH -> StructureEventType.BOS
                            StructureBias.NEUTRAL -> StructureEventType.INITIAL_BREAK
                        }
                        events.add(
                            StructureEvent(
                                type = type,
                                direction = direction,
                                level = latestLow.price,
                                candleTimestampSeconds = candle.timestampSeconds,
                                swingTimestampSeconds = latestLow.timestampSeconds
                            )
                        )
                        brokenLowIndices.add(latestLow.index)
                        bias = StructureBias.BEARISH
                    }
                }
            }
        }

        val liquidityPools = buildLiquidityPools(
            highs = confirmedHighs.filter { it.index !in brokenHighIndices && it.index !in sweptHighIndices },
            lows = confirmedLows.filter { it.index !in brokenLowIndices && it.index !in sweptLowIndices },
            candles = completed
        )
        val ready = completed.size >= MINIMUM_CONFIRMED_CANDLES &&
            confirmedHighs.size >= 2 &&
            confirmedLows.size >= 2

        val message = if (ready) {
            "Structure analysis ready. BOS/CHoCH are confirmed from completed candle closes; this is not a trade signal."
        } else {
            "Insufficient completed history or confirmed swing points. Structure remains provisional."
        }

        return MarketStructureSnapshot(
            timeframe = timeframe.code,
            bias = bias,
            confirmedCandleCount = completed.size,
            swingHighs = confirmedHighs.takeLast(MAX_DISPLAY_SWINGS),
            swingLows = confirmedLows.takeLast(MAX_DISPLAY_SWINGS),
            events = events.takeLast(MAX_DISPLAY_EVENTS),
            liquidityPools = liquidityPools,
            sweeps = sweeps.takeLast(MAX_DISPLAY_SWEEPS),
            isReady = ready,
            message = message,
            warning = "OHLC-based liquidity is a price-action proxy, not broker order-book or exchange liquidity data. Pivots are confirmed only after two right-hand candles."
        )
    }

    private fun findConfirmedPivots(candles: List<PriceCandle>): List<ConfirmedPivot> {
        if (candles.size < PIVOT_STRENGTH * 2 + 1) return emptyList()
        val result = mutableListOf<ConfirmedPivot>()

        for (index in PIVOT_STRENGTH until candles.size - PIVOT_STRENGTH) {
            val candidate = candles[index]
            var confirmedHigh = true
            var confirmedLow = true
            for (offset in 1..PIVOT_STRENGTH) {
                val left = candles[index - offset]
                val right = candles[index + offset]
                if (candidate.high <= left.high || candidate.high <= right.high) {
                    confirmedHigh = false
                }
                if (candidate.low >= left.low || candidate.low >= right.low) {
                    confirmedLow = false
                }
                if (!confirmedHigh && !confirmedLow) break
            }

            if (confirmedHigh) {
                result.add(
                    ConfirmedPivot(
                        point = SwingPoint(index, candidate.timestampSeconds, candidate.high, SwingKind.HIGH),
                        confirmationIndex = index + PIVOT_STRENGTH
                    )
                )
            }

            if (confirmedLow) {
                result.add(
                    ConfirmedPivot(
                        point = SwingPoint(index, candidate.timestampSeconds, candidate.low, SwingKind.LOW),
                        confirmationIndex = index + PIVOT_STRENGTH
                    )
                )
            }
        }
        // The scan visits pivot indices in ascending order and assigns a
        // fixed confirmation offset, so this list is already stably ordered.
        return result
    }

    private fun inferInitialBias(
        highs: List<SwingPoint>,
        lows: List<SwingPoint>
    ): StructureBias {
        if (highs.size < 2 || lows.size < 2) return StructureBias.NEUTRAL
        val previousHigh = highs[highs.lastIndex - 1].price
        val latestHigh = highs.last().price
        val previousLow = lows[lows.lastIndex - 1].price
        val latestLow = lows.last().price

        return when {
            latestHigh > previousHigh && latestLow > previousLow -> StructureBias.BULLISH
            latestHigh < previousHigh && latestLow < previousLow -> StructureBias.BEARISH
            else -> StructureBias.NEUTRAL
        }
    }

    private fun buildLiquidityPools(
        highs: List<SwingPoint>,
        lows: List<SwingPoint>,
        candles: List<PriceCandle>
    ): List<LiquidityPool> {
        if (candles.isEmpty()) return emptyList()
        val startIndex = (candles.size - LIQUIDITY_LOOKBACK_CANDLES).coerceAtLeast(0)
        val recentHighs = highs.filter { it.index >= startIndex }
        val recentLows = lows.filter { it.index >= startIndex }
        val recentRanges = candles.takeLast(20).map { it.high - it.low }.sorted()
        val medianRange = median(recentRanges) ?: MINIMUM_LIQUIDITY_TOLERANCE
        val tolerance = max(MINIMUM_LIQUIDITY_TOLERANCE, medianRange * 0.15)
        val currentPrice = candles.last().close
        val pools = mutableListOf<LiquidityPool>()

        addExternalPool(recentHighs, LiquiditySide.BUY_SIDE, true, tolerance)?.let(pools::add)
        addExternalPool(recentLows, LiquiditySide.SELL_SIDE, false, tolerance)?.let(pools::add)
        pools.addAll(
            buildInternalPools(recentHighs, LiquiditySide.BUY_SIDE, tolerance)
        )
        pools.addAll(
            buildInternalPools(recentLows, LiquiditySide.SELL_SIDE, tolerance)
        )

        return pools.sortedBy { abs(it.price - currentPrice) }.take(8)
    }

    private fun addExternalPool(
        points: List<SwingPoint>,
        side: LiquiditySide,
        highest: Boolean,
        tolerance: Double
    ): LiquidityPool? {
        val extreme = (if (highest) points.maxByOrNull { it.price } else points.minByOrNull { it.price })
            ?: return null
        val cluster = points.filter { abs(it.price - extreme.price) <= tolerance }
        return LiquidityPool(
            side = side,
            classification = LiquidityClass.EXTERNAL,
            price = cluster.map { it.price }.average(),
            touches = cluster.size,
            firstTimestampSeconds = cluster.minOf { it.timestampSeconds },
            lastTimestampSeconds = cluster.maxOf { it.timestampSeconds }
        )
    }

    private fun buildInternalPools(
        points: List<SwingPoint>,
        side: LiquiditySide,
        tolerance: Double
    ): List<LiquidityPool> {
        if (points.size < 2) return emptyList()
        val externalExtreme = if (side == LiquiditySide.BUY_SIDE) {
            points.maxOfOrNull { it.price }
        } else {
            points.minOfOrNull { it.price }
        } ?: return emptyList()

        val candidates = points
            .filter { abs(it.price - externalExtreme) > tolerance }
            .sortedBy { it.price }
        if (candidates.size < 2) return emptyList()

        val clusters = mutableListOf<MutableList<SwingPoint>>()
        candidates.forEach { point ->
            val current = clusters.lastOrNull()
            if (current == null || abs(point.price - current.map { it.price }.average()) > tolerance) {
                clusters.add(mutableListOf(point))
            } else {
                current.add(point)
            }
        }

        return clusters.filter { it.size >= 2 }.map { cluster ->
            LiquidityPool(
                side = side,
                classification = LiquidityClass.INTERNAL,
                price = cluster.map { it.price }.average(),
                touches = cluster.size,
                firstTimestampSeconds = cluster.minOf { it.timestampSeconds },
                lastTimestampSeconds = cluster.maxOf { it.timestampSeconds }
            )
        }
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val middle = values.size / 2
        return if (values.size % 2 == 0) {
            (values[middle - 1] + values[middle]) / 2.0
        } else {
            values[middle]
        }
    }

    private fun emptySnapshot(timeframe: String, message: String) = MarketStructureSnapshot(
        timeframe = timeframe,
        bias = StructureBias.NEUTRAL,
        confirmedCandleCount = 0,
        swingHighs = emptyList(),
        swingLows = emptyList(),
        events = emptyList(),
        liquidityPools = emptyList(),
        sweeps = emptyList(),
        isReady = false,
        message = message,
        warning = "OHLC-based liquidity is a price-action proxy, not broker order-book or exchange liquidity data."
    )
}
