package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalOutcomeTrackerTest {
    private val decisionTime = 1_000_000L

    private fun signal(
        side: QualifiedSignalSide = QualifiedSignalSide.BUY,
        asOf: Long = decisionTime,
        entry: Double = 2_000.0,
        stop: Double? = null,
        target: Double? = null,
        ratio: Double = 2.0
    ): QualifiedSignalSnapshot {
        val actualStop = stop ?: if (side == QualifiedSignalSide.SELL) 2_010.0 else 1_990.0
        val actualTarget = target ?: if (side == QualifiedSignalSide.SELL) 1_980.0 else 2_020.0
        return QualifiedSignalSnapshot(
            side = side,
            candidateSide = side,
            scorePercent = 88,
            components = emptyList(),
            entryPrice = entry,
            stopLoss = actualStop,
            takeProfit = actualTarget,
            riskReward = ratio,
            targetMethod = "2R",
            asOfEpochSeconds = asOf,
            reason = "Qualified test signal.",
            warning = "Analysis only.",
            riskPlanValidation = RiskPlanValidationPolicy.assess(side, entry, actualStop, actualTarget, ratio)
        )
    }

    private fun candle(
        timestamp: Long,
        open: Double = 2_000.0,
        high: Double = 2_010.0,
        low: Double = 1_995.0,
        close: Double = 2_005.0
    ) = PriceCandle(timestamp, open, high, low, close, 1.0)

    private fun quality(now: Long, lastTimestamp: Long = now - 300L) = CandleDataQuality(
        timeframe = "M5",
        sourceCandlesReceived = 40,
        validSourceCandles = 40,
        rejectedSourceCandles = 0,
        duplicateSourceCandles = 0,
        analysisCandles = 40,
        potentialMissingCandles = 0,
        lastCandleAgeSeconds = 0L,
        freshness = CandleFreshness.RECENT,
        hasMinimumHistory = true,
        warnings = emptyList(),
        measuredAtEpochSeconds = now,
        lastCandleTimestampSeconds = lastTimestamp,
        lastCompletedCandleTimestampSeconds = lastTimestamp
    )

    private fun record(side: QualifiedSignalSide = QualifiedSignalSide.BUY) =
        SignalOutcomePolicy.capture(signal(side), decisionTime)!!

    @Test
    fun capturesOnlyFreshQualifiedSignalsWithValidatedRiskPlans() {
        assertEquals("M5:${decisionTime}", record().id)
        assertEquals(record().id, SignalOutcomePolicy.capture(signal(QualifiedSignalSide.SELL), decisionTime)?.id)
        assertNull(SignalOutcomePolicy.capture(signal(QualifiedSignalSide.WAIT), decisionTime))
        assertNull(SignalOutcomePolicy.capture(signal(asOf = decisionTime - 601L), decisionTime))
        assertNull(SignalOutcomePolicy.capture(signal(asOf = decisionTime + 1L), decisionTime))
        assertNull(SignalOutcomePolicy.capture(signal(entry = 2_000.0, stop = 1_999.99, target = 2_020.0, ratio = 2.0), decisionTime))
    }

    @Test
    fun buyAndSellTargetAndStopTouchesResolveConservatively() {
        val buyWin = SignalOutcomePolicy.resolve(
            record(), listOf(candle(decisionTime + 300L, high = 2_021.0)), quality(decisionTime + 600L, decisionTime + 300L),
            decisionTime + 600L
        )
        assertEquals(TrackedSignalOutcome.WIN, buyWin.outcome)

        val buyLoss = SignalOutcomePolicy.resolve(
            record(), listOf(candle(decisionTime + 300L, low = 1_989.0)), quality(decisionTime + 600L, decisionTime + 300L),
            decisionTime + 600L
        )
        assertEquals(TrackedSignalOutcome.LOSS, buyLoss.outcome)

        val sellRecord = record(QualifiedSignalSide.SELL)
        val sellWin = SignalOutcomePolicy.resolve(
            sellRecord, listOf(candle(decisionTime + 300L, high = 2_005.0, low = 1_979.0)),
            quality(decisionTime + 600L, decisionTime + 300L), decisionTime + 600L
        )
        assertEquals(TrackedSignalOutcome.WIN, sellWin.outcome)

        val sellLoss = SignalOutcomePolicy.resolve(
            sellRecord, listOf(candle(decisionTime + 300L, open = 2_011.0, high = 2_012.0, low = 1_995.0)),
            quality(decisionTime + 600L, decisionTime + 300L), decisionTime + 600L
        )
        assertEquals(TrackedSignalOutcome.LOSS, sellLoss.outcome)
    }

    @Test
    fun sameCandleStopAndTargetTouchIsAmbiguousNotAWinOrLoss() {
        val result = SignalOutcomePolicy.resolve(
            record(),
            listOf(candle(decisionTime + 300L, high = 2_021.0, low = 1_989.0)),
            quality(decisionTime + 600L, decisionTime + 300L),
            decisionTime + 600L
        )
        assertEquals(TrackedSignalOutcome.AMBIGUOUS, result.outcome)
    }

    @Test
    fun shortMissingIntervalIsExcludedAsDataGap() {
        val result = SignalOutcomePolicy.resolve(
            record(),
            listOf(candle(decisionTime + 600L, high = 2_010.0, low = 1_995.0)),
            quality(decisionTime + 900L, decisionTime + 600L),
            decisionTime + 900L
        )
        assertEquals(TrackedSignalOutcome.DATA_GAP, result.outcome)
    }

    @Test
    fun twelveCompletedBarsWithoutTouchExpireAndShorterWindowsRemainPending() {
        val short = (0 until 3).map { candle(decisionTime + (it + 1) * 300L) }
        val pending = SignalOutcomePolicy.resolve(
            record(), short, quality(decisionTime + 1_200L, decisionTime + 900L), decisionTime + 1_200L
        )
        assertEquals(TrackedSignalOutcome.PENDING, pending.outcome)
        assertEquals(3, pending.barsHeld)

        val full = (0 until SignalOutcomePolicy.FORWARD_HORIZON_BARS).map {
            candle(decisionTime + (it + 1) * 300L)
        }
        val expired = SignalOutcomePolicy.resolve(
            record(), full, quality(decisionTime + 3_900L, decisionTime + 3_600L), decisionTime + 3_900L
        )
        assertEquals(TrackedSignalOutcome.EXPIRED, expired.outcome)
        assertEquals(12, expired.barsHeld)
    }

    @Test
    fun staleOrMissingQualityDoesNotResolveAnOutcome() {
        val staleQuality = quality(decisionTime + 10_000L, decisionTime)
        val candles = listOf(candle(decisionTime + 300L, high = 2_021.0))
        val result = SignalOutcomePolicy.resolve(
            record(), candles, staleQuality, decisionTime + 10_000L
        )
        assertEquals(TrackedSignalOutcome.PENDING, result.outcome)
        assertEquals(record(), SignalOutcomePolicy.resolve(record(), candles, null, decisionTime + 300L))
    }

    @Test
    fun flaggedFutureAnomalyIsExcludedFromOutcomeStatistics() {
        val base = quality(decisionTime + 600L, decisionTime + 300L)
        val flagged = base.copy(
            anomalies = listOf(
                CandleAnomaly(
                    timestampSeconds = decisionTime + 300L,
                    type = CandleAnomalyType.EXTREME_RANGE,
                    observedMultiple = 9.0,
                    description = "Test anomaly",
                    severity = CandleAnomalySeverity.REVIEW,
                    timeframe = "M5",
                    observedValue = 30.0,
                    baselineMedian = 3.0,
                    thresholdValue = 24.0,
                    baselineSampleCount = 20,
                    previousClose = 2_000.0,
                    candle = candle(decisionTime + 300L, high = 2_021.0)
                )
            )
        )
        val result = SignalOutcomePolicy.resolve(
            record(), listOf(candle(decisionTime + 300L, high = 2_021.0)), flagged, decisionTime + 600L
        )
        assertEquals(TrackedSignalOutcome.DATA_GAP, result.outcome)
    }

    @Test
    fun outcomeCodecRoundTripsAndRejectsCorruptOrDuplicateRecords() {
        val pending = record()
        val resolved = pending.copy(
            outcome = TrackedSignalOutcome.WIN,
            barsHeld = 2,
            resolvedAtEpochSeconds = decisionTime + 600L,
            detail = "Target reached."
        )
        val encoded = SignalOutcomeRepository.encode(listOf(pending, resolved.copy(id = "M5:1000001:BUY", decisionTimeEpochSeconds = 1_000_001L, createdAtEpochSeconds = 1_000_001L)))
        val decoded = SignalOutcomeRepository.decode(encoded)
        assertFalse(decoded.second)
        assertEquals(2, decoded.first.size)
        assertEquals(TrackedSignalOutcome.WIN, decoded.first.first { it.outcome == TrackedSignalOutcome.WIN }.outcome)

        val duplicate = SignalOutcomeRepository.decode(SignalOutcomeRepository.encode(listOf(pending, pending)))
        assertTrue(duplicate.second)
        assertEquals(1, duplicate.first.size)
        assertTrue(SignalOutcomeRepository.decode("{broken").second)
    }
}
