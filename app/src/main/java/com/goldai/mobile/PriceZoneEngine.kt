package com.goldai.mobile

import kotlin.math.abs

internal enum class ZoneDirection(val label: String) {
    BULLISH("Bullish"),
    BEARISH("Bearish")
}

internal enum class PriceZoneKind(val label: String) {
    FAIR_VALUE_GAP("Fair Value Gap"),
    ORDER_BLOCK("Order Block")
}

internal enum class PriceZoneStatus(val label: String) {
    FRESH("Fresh"),
    MITIGATED("Mitigated"),
    FILLED("Filled"),
    INVALIDATED("Invalidated")
}

internal data class DisplacementEvent(
    val candleIndex: Int,
    val candleTimestampSeconds: Long,
    val direction: ZoneDirection,
    val referenceAtr: Double,
    val candleRange: Double,
    val bodySize: Double,
    val bodyToRangeRatio: Double,
    val closeLocation: Double
)

internal data class PriceZone(
    val id: String,
    val kind: PriceZoneKind,
    val direction: ZoneDirection,
    val startTimestampSeconds: Long,
    val createdTimestampSeconds: Long,
    val originTimestampSeconds: Long,
    val lowerPrice: Double,
    val upperPrice: Double,
    val invalidationPrice: Double,
    val status: PriceZoneStatus,
    val displacementTimestampSeconds: Long
) {
    val isActive: Boolean
        get() = status == PriceZoneStatus.FRESH || status == PriceZoneStatus.MITIGATED
}

internal fun PriceZone.displayStatus(candleFreshness: CandleFreshness): String =
    when (candleFreshness) {
        CandleFreshness.RECENT -> status.label.uppercase()
        CandleFreshness.DELAYED -> "DELAYED DATA"
        CandleFreshness.STALE -> "STALE DATA"
        CandleFreshness.NO_DATA -> "UNVERIFIED"
    }

internal data class PriceZoneSnapshot(
    val timeframe: String,
    val confirmedCandleCount: Int,
    val displacements: List<DisplacementEvent>,
    val fairValueGaps: List<PriceZone>,
    val orderBlocks: List<PriceZone>,
    val isReady: Boolean,
    val message: String,
    val warning: String
) {
    val activeZones: List<PriceZone>
        get() = (fairValueGaps + orderBlocks)
            .filter { it.isActive }
            .sortedByDescending { it.createdTimestampSeconds }

    val latestFairValueGap: PriceZone?
        get() = fairValueGaps.lastOrNull()

    val latestOrderBlock: PriceZone?
        get() = orderBlocks.lastOrNull()
}

/**
 * Deterministic OHLC zone analysis for XAUUSD.
 *
 * FVGs use the classic three-candle non-overlap rule and require the middle
 * candle to pass a range/body/close-location displacement test. Candidate
 * order blocks use the body of the last opposing candle before that same
 * displacement. Zone status is replayed only over completed candles.
 *
 * These are price-action proxies, not exchange order-book data or trade signals.
 */
internal object PriceZoneEngine {
    private const val ATR_LOOKBACK = 14
    private const val MINIMUM_CONFIRMED_CANDLES = 16
    private const val MAX_ANALYSIS_CANDLES = 500
    private const val MAX_ZONES_PER_KIND = 10
    private const val MAX_DISPLACEMENTS = 10
    private const val MIN_RANGE_TO_ATR = 1.5
    private const val MIN_BODY_TO_ATR = 0.8
    private const val MIN_BODY_TO_RANGE = 0.65
    private const val CLOSE_EXTREME_FRACTION = 0.20
    private const val MINIMUM_GAP_PRICE = 0.05
    private const val MINIMUM_GAP_TO_ATR = 0.05
    private const val OPPOSING_CANDLE_LOOKBACK = 3
    private const val MINIMUM_ZONE_WIDTH = 0.01

    private data class ZoneCandidate(
        val zone: PriceZone,
        val createdIndex: Int
    )

    fun analyze(
        rawCandles: List<PriceCandle>,
        timeframeCode: String,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1_000L
    ): PriceZoneSnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
            ?: return emptySnapshot(timeframeCode.uppercase(), "Unsupported timeframe.")

        val validated = QuantDataPipeline.prepare(rawCandles, timeframe, nowEpochSeconds).candles
        val completed = validated.filter {
            it.timestampSeconds + timeframe.intervalSeconds <= nowEpochSeconds
        }
        return analyzeValidatedCompleted(completed, timeframe.code)
    }

    /**
     * Fast path for already validated, chronological, completed OHLC candles.
     * Raw-input callers must use analyze() so validation is never bypassed.
     */
    internal fun analyzeValidatedCompleted(
        completedCandles: List<PriceCandle>,
        timeframeCode: String
    ): PriceZoneSnapshot {
        val timeframe = MarketTimeframe.fromCode(timeframeCode)
            ?: return emptySnapshot(timeframeCode.uppercase(), "Unsupported timeframe.")
        val completed = completedCandles.takeLast(MAX_ANALYSIS_CANDLES)

        if (completed.isEmpty()) {
            return emptySnapshot(timeframe.code, "Waiting for completed market candles.")
        }

        val displacementByIndex = mutableMapOf<Int, DisplacementEvent>()
        for (index in ATR_LOOKBACK until completed.size) {
            detectDisplacement(completed, index)?.let { displacementByIndex[index] = it }
        }

        val fvgCandidates = mutableListOf<ZoneCandidate>()
        val orderBlockCandidates = mutableListOf<ZoneCandidate>()

        // The first and third candles define the gap; the middle candle must
        // be a confirmed displacement candle. The third candle must be closed.
        for (middleIndex in ATR_LOOKBACK until completed.lastIndex) {
            val displacement = displacementByIndex[middleIndex] ?: continue
            val first = completed[middleIndex - 1]
            val third = completed[middleIndex + 1]
            val referenceAtr = displacement.referenceAtr
            val minimumGap = maxOf(MINIMUM_GAP_PRICE, referenceAtr * MINIMUM_GAP_TO_ATR)

            val gap = when (displacement.direction) {
                ZoneDirection.BULLISH -> {
                    val width = third.low - first.high
                    if (width >= minimumGap) {
                        createZone(
                            kind = PriceZoneKind.FAIR_VALUE_GAP,
                            direction = ZoneDirection.BULLISH,
                            startTimestamp = first.timestampSeconds,
                            createdTimestamp = third.timestampSeconds,
                            originTimestamp = first.timestampSeconds,
                            lower = first.high,
                            upper = third.low,
                            invalidation = first.high,
                            displacementTimestamp = displacement.candleTimestampSeconds,
                            candles = completed,
                            createdIndex = middleIndex + 1
                        )
                    } else null
                }
                ZoneDirection.BEARISH -> {
                    val width = first.low - third.high
                    if (width >= minimumGap) {
                        createZone(
                            kind = PriceZoneKind.FAIR_VALUE_GAP,
                            direction = ZoneDirection.BEARISH,
                            startTimestamp = first.timestampSeconds,
                            createdTimestamp = third.timestampSeconds,
                            originTimestamp = first.timestampSeconds,
                            lower = third.high,
                            upper = first.low,
                            invalidation = first.low,
                            displacementTimestamp = displacement.candleTimestampSeconds,
                            candles = completed,
                            createdIndex = middleIndex + 1
                        )
                    } else null
                }
            }

            if (gap != null) {
                fvgCandidates.add(gap)

                val opposing = findLastOpposingCandle(completed, middleIndex, displacement.direction)
                if (opposing != null) {
                    val lowerBody = minOf(opposing.open, opposing.close)
                    val upperBody = maxOf(opposing.open, opposing.close)
                    if (upperBody - lowerBody >= MINIMUM_ZONE_WIDTH) {
                        val orderBlock = createZone(
                            kind = PriceZoneKind.ORDER_BLOCK,
                            direction = displacement.direction,
                            startTimestamp = opposing.timestampSeconds,
                            createdTimestamp = third.timestampSeconds,
                            originTimestamp = opposing.timestampSeconds,
                            lower = lowerBody,
                            upper = upperBody,
                            invalidation = if (displacement.direction == ZoneDirection.BULLISH) {
                                opposing.low
                            } else {
                                opposing.high
                            },
                            displacementTimestamp = displacement.candleTimestampSeconds,
                            candles = completed,
                            createdIndex = middleIndex + 1
                        )
                        orderBlockCandidates.add(orderBlock)
                    }
                }
            }
        }

        val ready = completed.size >= MINIMUM_CONFIRMED_CANDLES
        val fvgZones = fvgCandidates
            .map { it.zone }
            .distinctBy { it.id }
            .takeLast(MAX_ZONES_PER_KIND)
        val orderBlocks = orderBlockCandidates
            .map { it.zone }
            .distinctBy { it.id }
            .takeLast(MAX_ZONES_PER_KIND)
        val displacements = displacementByIndex.values.toList().takeLast(MAX_DISPLACEMENTS)

        val message = when {
            !ready -> "Waiting for at least $MINIMUM_CONFIRMED_CANDLES completed candles. Any detected zones remain provisional."
            fvgZones.isEmpty() && orderBlocks.isEmpty() ->
                "No displacement-confirmed FVG or candidate order block in the loaded history."
            else ->
                "Completed-candle FVG and candidate order-block analysis is ready. Zones are context only, not trade signals."
        }

        return PriceZoneSnapshot(
            timeframe = timeframe.code,
            confirmedCandleCount = completed.size,
            displacements = displacements,
            fairValueGaps = fvgZones,
            orderBlocks = orderBlocks,
            isReady = ready,
            message = message,
            warning = "FVGs require a three-candle gap and a displacement middle candle. Order blocks are body-based OHLC candidates; they do not prove institutional orders or order-book activity."
        )
    }

    private fun detectDisplacement(
        candles: List<PriceCandle>,
        index: Int
    ): DisplacementEvent? {
        val candle = candles[index]
        val candleRange = candle.high - candle.low
        val bodySize = abs(candle.close - candle.open)
        if (candleRange <= 0.0 || bodySize <= 0.0) return null

        val baseline = (index - ATR_LOOKBACK until index)
            .map { trueRange(candles, it) }
            .average()
        if (!baseline.isFinite() || baseline <= 0.0) return null

        val bodyRatio = bodySize / candleRange
        val closeLocation = (candle.close - candle.low) / candleRange
        if (
            candleRange < baseline * MIN_RANGE_TO_ATR ||
            bodySize < baseline * MIN_BODY_TO_ATR ||
            bodyRatio < MIN_BODY_TO_RANGE
        ) return null

        val direction = when {
            candle.close > candle.open && closeLocation >= 1.0 - CLOSE_EXTREME_FRACTION ->
                ZoneDirection.BULLISH
            candle.close < candle.open && closeLocation <= CLOSE_EXTREME_FRACTION ->
                ZoneDirection.BEARISH
            else -> return null
        }

        return DisplacementEvent(
            candleIndex = index,
            candleTimestampSeconds = candle.timestampSeconds,
            direction = direction,
            referenceAtr = baseline,
            candleRange = candleRange,
            bodySize = bodySize,
            bodyToRangeRatio = bodyRatio,
            closeLocation = closeLocation
        )
    }

    private fun trueRange(candles: List<PriceCandle>, index: Int): Double {
        val candle = candles[index]
        val previousClose = candles.getOrNull(index - 1)?.close
        return if (previousClose == null) {
            candle.high - candle.low
        } else {
            maxOf(
                candle.high - candle.low,
                abs(candle.high - previousClose),
                abs(candle.low - previousClose)
            )
        }
    }

    private fun findLastOpposingCandle(
        candles: List<PriceCandle>,
        displacementIndex: Int,
        direction: ZoneDirection
    ): PriceCandle? {
        val firstCandidate = displacementIndex - 1
        val lastCandidate = (displacementIndex - OPPOSING_CANDLE_LOOKBACK).coerceAtLeast(0)
        if (firstCandidate < lastCandidate) return null

        for (index in firstCandidate downTo lastCandidate) {
            val candle = candles[index]
            val isOpposing = when (direction) {
                ZoneDirection.BULLISH -> candle.close < candle.open
                ZoneDirection.BEARISH -> candle.close > candle.open
            }
            if (isOpposing) return candle
        }
        return null
    }

    private fun createZone(
        kind: PriceZoneKind,
        direction: ZoneDirection,
        startTimestamp: Long,
        createdTimestamp: Long,
        originTimestamp: Long,
        lower: Double,
        upper: Double,
        invalidation: Double,
        displacementTimestamp: Long,
        candles: List<PriceCandle>,
        createdIndex: Int
    ): ZoneCandidate {
        val normalizedLower = minOf(lower, upper)
        val normalizedUpper = maxOf(lower, upper)
        val id = "${kind.name}_${direction.name}_$createdTimestamp"
        val initial = PriceZone(
            id = id,
            kind = kind,
            direction = direction,
            startTimestampSeconds = startTimestamp,
            createdTimestampSeconds = createdTimestamp,
            originTimestampSeconds = originTimestamp,
            lowerPrice = normalizedLower,
            upperPrice = normalizedUpper,
            invalidationPrice = invalidation,
            status = PriceZoneStatus.FRESH,
            displacementTimestampSeconds = displacementTimestamp
        )
        val status = replayZoneStatus(initial, candles, createdIndex)
        return ZoneCandidate(initial.copy(status = status), createdIndex)
    }

    private fun replayZoneStatus(
        zone: PriceZone,
        candles: List<PriceCandle>,
        createdIndex: Int
    ): PriceZoneStatus {
        var status = PriceZoneStatus.FRESH
        for (index in createdIndex + 1 until candles.size) {
            val candle = candles[index]
            when (zone.direction) {
                ZoneDirection.BULLISH -> {
                    if (candle.close < zone.invalidationPrice) {
                        status = PriceZoneStatus.INVALIDATED
                        break
                    }
                    if (candle.low <= zone.lowerPrice) {
                        status = PriceZoneStatus.FILLED
                    } else if (status == PriceZoneStatus.FRESH && candle.low <= zone.upperPrice) {
                        status = PriceZoneStatus.MITIGATED
                    }
                }
                ZoneDirection.BEARISH -> {
                    if (candle.close > zone.invalidationPrice) {
                        status = PriceZoneStatus.INVALIDATED
                        break
                    }
                    if (candle.high >= zone.upperPrice) {
                        status = PriceZoneStatus.FILLED
                    } else if (status == PriceZoneStatus.FRESH && candle.high >= zone.lowerPrice) {
                        status = PriceZoneStatus.MITIGATED
                    }
                }
            }
        }
        return status
    }

    private fun emptySnapshot(timeframe: String, message: String) = PriceZoneSnapshot(
        timeframe = timeframe,
        confirmedCandleCount = 0,
        displacements = emptyList(),
        fairValueGaps = emptyList(),
        orderBlocks = emptyList(),
        isReady = false,
        message = message,
        warning = "Zone detection requires valid, completed OHLC candles."
    )
}
