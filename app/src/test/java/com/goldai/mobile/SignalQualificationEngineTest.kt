package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalQualificationEngineTest {
    private fun candle(
        timestamp: Long = 1_700_000_000L,
        open: Double = 100.0,
        high: Double = 101.0,
        low: Double = 99.0,
        close: Double = 100.5
    ) = PriceCandle(
        timestampSeconds = timestamp,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = 10.0
    )


    private fun multiTimeframeFixture(nowEpochSeconds: Long): Map<String, List<PriceCandle>> =
        listOf(
            MarketTimeframe.H4,
            MarketTimeframe.H1,
            MarketTimeframe.M30,
            MarketTimeframe.M15,
            MarketTimeframe.M5
        ).associate { timeframe ->
            timeframe.code to (0 until 60).map { index ->
                val close = 2_300.0 + index * 0.05
                candle(
                    timestamp = nowEpochSeconds -
                        (60L - index) * timeframe.intervalSeconds,
                    open = close - 0.02,
                    high = close + 0.08,
                    low = close - 0.08,
                    close = close
                )
            }
        }


    private fun hierarchicalFixture(
        nowEpochSeconds: Long,
        bullishTimeframes: Set<String>
    ): Map<String, List<PriceCandle>> =
        listOf("H4", "H1", "M30", "M15", "M5", "M1").associateWith { code ->
            val timeframe = MarketTimeframe.fromCode(code)!!
            val direction = if (code in bullishTimeframes) 1.0 else -1.0
            (0 until 60).map { index ->
                val wave = when (index % 8) {
                    0 -> 0.0
                    1 -> 0.8
                    2 -> 1.4
                    3 -> 0.8
                    4 -> 0.0
                    5 -> -0.8
                    6 -> -1.4
                    else -> -0.8
                }
                val base = (if (direction > 0.0) 2_300.0 else 2_600.0) +
                    direction * index * 0.3 + wave
                val close = base + direction * 0.15
                candle(
                    timestamp = nowEpochSeconds - (60L - index) * timeframe.intervalSeconds,
                    open = base,
                    high = maxOf(base, close) + 0.2,
                    low = minOf(base, close) - 0.2,
                    close = close
                )
            }
        }

    @Test
    fun historicalInputsExcludeFormingAndFutureCandlesPerTimeframe() {
        val decisionTime = 10_000L
        val source = mapOf(
            "M5" to listOf(
                candle(timestamp = 9_400L),
                candle(timestamp = 9_700L),
                candle(timestamp = 10_000L)
            ),
            "H1" to listOf(
                candle(timestamp = 6_400L),
                candle(timestamp = 6_401L),
                candle(timestamp = 10_000L)
            )
        )

        val completed = SignalQualificationEngine.completedCandlesAt(source, decisionTime)

        assertEquals(listOf(9_400L, 9_700L), completed.getValue("M5").map { it.timestampSeconds })
        assertEquals(listOf(6_400L), completed.getValue("H1").map { it.timestampSeconds })
    }

    @Test
    fun pointInTimeEvaluationUsesOneTimestampForConfluenceAndSignal() {
        val now = 1_700_000_000L
        val candles = multiTimeframeFixture(now)

        val result = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = candles,
            nowEpochSeconds = now
        )
        val expectedConfluence = MultiTimeframeConfluenceEngine.analyze(candles, now)
        val expectedSignal = SignalQualificationEngine.evaluate(
            candlesByTimeframe = candles,
            confluence = expectedConfluence,
            nowEpochSeconds = now
        )

        assertEquals(now, result.evaluatedAtEpochSeconds)
        assertEquals(expectedConfluence, result.confluence)
        assertEquals(expectedSignal, result.signal)
    }

    @Test
    fun pointInTimeEvaluationRecalculatesTimeframeFreshnessAtRequestedTimestamp() {
        val now = 1_700_000_000L
        val candles = multiTimeframeFixture(now)

        val current = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = candles,
            nowEpochSeconds = now
        )
        val later = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = candles,
            nowEpochSeconds = now + 30_000L
        )

        assertEquals(
            CandleFreshness.RECENT,
            current.confluence.rows.first { it.timeframe == "H4" }.dataFreshness
        )
        assertEquals(
            CandleFreshness.DELAYED,
            later.confluence.rows.first { it.timeframe == "H4" }.dataFreshness
        )
        assertEquals(now + 30_000L, later.evaluatedAtEpochSeconds)
    }

    @Test
    fun historicalDecisionUsesSameCanonicalCalculationAsLiveWhenNewsFilterIsDisabled() {
        val now = 1_700_000_000L
        val candles = multiTimeframeFixture(now)
        val profileWithNewsFilter = ExecutionCostProfile().copy(newsFilterEnabled = true)

        val liveWithoutNewsFilter = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = candles,
            nowEpochSeconds = now,
            executionProfile = profileWithNewsFilter.copy(newsFilterEnabled = false)
        )
        val historical = SignalQualificationEngine.evaluateHistoricalDecision(
            candlesByTimeframe = candles,
            decisionTimeEpochSeconds = now,
            executionProfile = profileWithNewsFilter
        )

        assertEquals(liveWithoutNewsFilter, historical)
    }

    @Test
    fun buyTargetTouchIsWin() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(candle(open = 101.0, high = 111.0, low = 99.0, close = 110.5))
        )

        assertEquals(HistoricalOutcome.WIN, result.outcome)
        assertEquals(1, result.barsHeld)
    }

    @Test
    fun sellStopTouchIsLoss() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.SELL,
            entry = 100.0,
            stopLoss = 110.0,
            takeProfit = 90.0,
            futureCandles = listOf(candle(open = 99.0, high = 111.0, low = 95.0, close = 105.0))
        )

        assertEquals(HistoricalOutcome.LOSS, result.outcome)
    }

    @Test
    fun sameCandleStopAndTargetTouchIsAmbiguous() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(candle(open = 100.0, high = 112.0, low = 88.0, close = 101.0))
        )

        assertEquals(HistoricalOutcome.AMBIGUOUS, result.outcome)
    }

    @Test
    fun gapThroughBuyStopIsLoss() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(candle(open = 88.0, high = 92.0, low = 87.0, close = 90.0))
        )

        assertEquals(HistoricalOutcome.LOSS, result.outcome)
    }

    @Test
    fun noFutureBarsProducesExpiredOutcome() {
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.SELL,
            entry = 100.0,
            stopLoss = 110.0,
            takeProfit = 90.0,
            futureCandles = emptyList()
        )

        assertEquals(HistoricalOutcome.EXPIRED, result.outcome)
        assertEquals(0, result.barsHeld)
    }

    @Test
    fun shortMissingM5IntervalBeforeTargetExcludesOutcomeAsDataGap() {
        val decisionTime = 1_700_000_000L
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(
                candle(timestamp = decisionTime + 300L),
                candle(timestamp = decisionTime + 900L, high = 111.0, close = 110.5)
            ),
            decisionTimeEpochSeconds = decisionTime
        )

        assertEquals(HistoricalOutcome.DATA_GAP, result.outcome)
        assertEquals(1, result.barsHeld)
    }

    @Test
    fun outcomeResolvedBeforeLaterDataGapRemainsResolved() {
        val decisionTime = 1_700_000_000L
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(
                candle(timestamp = decisionTime + 300L, high = 111.0, close = 110.5),
                candle(timestamp = decisionTime + 900L)
            ),
            decisionTimeEpochSeconds = decisionTime
        )

        assertEquals(HistoricalOutcome.WIN, result.outcome)
        assertEquals(1, result.barsHeld)
    }

    @Test
    fun largeSessionGapIsNotMisclassifiedAsShortMissingM5Data() {
        val decisionTime = 1_700_000_000L
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(
                candle(timestamp = decisionTime + 7_200L, high = 111.0, close = 110.5)
            ),
            decisionTimeEpochSeconds = decisionTime
        )

        assertEquals(HistoricalOutcome.WIN, result.outcome)
    }

    @Test
    fun duplicateOrOutOfOrderFutureCandleIsExcludedAsDataGap() {
        val decisionTime = 1_700_000_000L
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(
                candle(timestamp = decisionTime + 300L),
                candle(timestamp = decisionTime + 300L, high = 111.0, close = 110.5)
            ),
            decisionTimeEpochSeconds = decisionTime
        )

        assertEquals(HistoricalOutcome.DATA_GAP, result.outcome)
        assertEquals(1, result.barsHeld)
    }

    @Test
    fun invalidFutureOhlcIsExcludedAsDataGap() {
        val decisionTime = 1_700_000_000L
        val result = SignalQualificationEngine.resolveHistoricalOutcome(
            side = QualifiedSignalSide.BUY,
            entry = 100.0,
            stopLoss = 90.0,
            takeProfit = 110.0,
            futureCandles = listOf(
                candle(timestamp = decisionTime + 300L, open = 100.0, high = 99.0, low = 98.0, close = 100.0)
            ),
            decisionTimeEpochSeconds = decisionTime
        )

        assertEquals(HistoricalOutcome.DATA_GAP, result.outcome)
        assertEquals(0, result.barsHeld)
    }

    private fun qualifiedSnapshot(asOfEpochSeconds: Long?) = QualifiedSignalSnapshot(
        side = QualifiedSignalSide.BUY,
        candidateSide = QualifiedSignalSide.BUY,
        scorePercent = 80,
        components = listOf(
            SignalScoreComponent(
                name = "M5 market structure",
                points = 20,
                maximumPoints = 20,
                evidence = "Confirmed bullish structure"
            )
        ),
        entryPrice = 2_350.0,
        stopLoss = 2_345.0,
        takeProfit = 2_359.0,
        riskReward = 1.8,
        targetMethod = "1.8R planning target",
        asOfEpochSeconds = asOfEpochSeconds,
        reason = "Qualified test setup",
        warning = "Paper research only"
    )

    @Test
    fun structuralStopDistanceMustStayWithinRecentRangeEnvelope() {
        assertTrue(SignalQualificationEngine.isAcceptableStopDistance(8.0, 1.0))
        assertFalse(SignalQualificationEngine.isAcceptableStopDistance(8.01, 1.0))
        assertTrue(SignalQualificationEngine.isAcceptableStopDistance(0.50, 0.0))
        assertFalse(SignalQualificationEngine.isAcceptableStopDistance(0.51, 0.0))
    }

    @Test
    fun incompleteMultiTimeframeContextCannotGenerateDirectionalSignal() {
        val now = 1_700_000_000L
        val m5 = (0 until 100).map { index ->
            val close = 2_300.0 + index * 0.10
            candle(
                timestamp = now - (100L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.10,
                low = close - 0.10,
                close = close
            )
        }
        val confluence = MultiTimeframeConfluenceEngine.analyze(emptyMap(), now)

        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = mapOf("M5" to m5),
            confluence = confluence,
            nowEpochSeconds = now
        )

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.entryPrice)
        assertNull(result.stopLoss)
        assertNull(result.takeProfit)
    }

    @Test
    fun qualifiedSignalRemainsValidAtTheFreshnessBoundary() {
        val now = 10_000L
        val maximumAge = MarketTimeframe.M5.recentAfterSeconds - MarketTimeframe.M5.intervalSeconds
        val result = SignalQualificationEngine.expireIfStale(
            qualifiedSnapshot(now - maximumAge),
            now
        )

        assertTrue(result.isQualified)
        assertEquals(2_350.0, result.entryPrice!!, 0.000001)
    }

    @Test
    fun qualifiedSignalExpiresImmediatelyAfterFreshnessBoundary() {
        val now = 10_000L
        val result = SignalQualificationEngine.expireIfStale(
            qualifiedSnapshot(now - (MarketTimeframe.M5.recentAfterSeconds - MarketTimeframe.M5.intervalSeconds) - 1L),
            now
        )

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.candidateSide)
        assertEquals(0, result.scorePercent)
        assertTrue(result.components.all { it.points == 0 })
        assertTrue(result.components.all { it.evidence.contains("Suppressed: Signal expired") })
        assertNull(result.entryPrice)
        assertNull(result.stopLoss)
        assertNull(result.takeProfit)
        assertEquals(MacroAlignmentStatus.UNAVAILABLE, result.guardrails.macroAlignment)
        assertTrue(result.reason.contains("no longer recent"))
    }

    @Test
    fun unavailableMultiTimeframeRefreshClearsOldCandidateAndScoreEvidence() {
        val invalidated = SignalQualificationEngine.invalidateDirectionalSignal(
            qualifiedSnapshot(10_000L),
            "The latest multi-timeframe refresh failed."
        )

        assertEquals(QualifiedSignalSide.WAIT, invalidated.side)
        assertNull(invalidated.candidateSide)
        assertEquals(0, invalidated.scorePercent)
        assertTrue(invalidated.components.all { it.points == 0 })
        assertTrue(invalidated.components.all { it.evidence.contains("Suppressed:") })
        assertNull(invalidated.entryPrice)
        assertNull(invalidated.stopLoss)
        assertNull(invalidated.takeProfit)
        assertEquals(MacroAlignmentStatus.UNAVAILABLE, invalidated.guardrails.macroAlignment)
    }

    @Test
    fun qualifiedSignalWithMissingTimestampExpires() {
        val result = SignalQualificationEngine.expireIfStale(qualifiedSnapshot(null), 10_000L)

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.entryPrice)
        assertTrue(result.reason.contains("timestamp is unavailable"))
    }

    @Test
    fun qualifiedSignalWithFutureTimestampExpires() {
        val result = SignalQualificationEngine.expireIfStale(qualifiedSnapshot(10_001L), 10_000L)

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertNull(result.entryPrice)
        assertTrue(result.reason.contains("ahead of the device clock"))
    }

    @Test
    fun staleOrDelayedM5DataSuppressesEveryEvidenceScore() {
        assertEquals(0, SignalQualificationEngine.applyFreshnessGate(5, CandleFreshness.STALE))
        assertEquals(0, SignalQualificationEngine.applyFreshnessGate(30, CandleFreshness.DELAYED))
        assertEquals(0, SignalQualificationEngine.applyFreshnessGate(15, CandleFreshness.NO_DATA))
        assertEquals(15, SignalQualificationEngine.applyFreshnessGate(15, CandleFreshness.RECENT))
    }

    @Test
    fun staleM5CandlesReturnWaitAndSuppressScoreEvidence() {
        val now = 1_700_000_000L + 4L * 60L * 60L
        val m5 = (0 until 100).map { index ->
            val close = 2_300.0 + index * 0.05
            candle(
                timestamp = now - 4L * 60L * 60L - (100L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close
            )
        }
        val confluence = MultiTimeframeConfluenceEngine.analyze(emptyMap(), now)
        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = mapOf("M5" to m5),
            confluence = confluence,
            nowEpochSeconds = now
        )

        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertEquals(0, result.scorePercent)
        assertTrue(result.reason.contains("M5 candle data is stale"))
        assertTrue(result.components.all { it.points == 0 })
        assertTrue(result.components.all { it.evidence.contains("Suppressed: M5 candle data is stale") })
        assertNull(result.entryPrice)
        assertNull(result.stopLoss)
        assertNull(result.takeProfit)
    }

    @Test
    fun recentFormingM5CandleCannotQualifySignalWhenCompletedM5DataIsStale() {
        val now = 1_700_000_000L
        val current = multiTimeframeFixture(now).toMutableMap()
        val staleCompletedM5 = current.getValue("M5").map {
            it.copy(
                timestampSeconds = it.timestampSeconds -
                    MarketTimeframe.M5.recentAfterSeconds * 4L
            )
        }
        val previous = staleCompletedM5.last()
        val formingM5 = previous.copy(
            timestampSeconds = now - MarketTimeframe.M5.intervalSeconds / 2L
        )
        current["M5"] = staleCompletedM5 + formingM5

        val result = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = current,
            nowEpochSeconds = now
        )

        assertEquals(
            CandleFreshness.STALE,
            result.confluence.rows.first { it.timeframe == "M5" }.dataFreshness
        )
        assertEquals(QualifiedSignalSide.WAIT, result.signal.side)
        assertEquals(0, result.signal.scorePercent)
        assertTrue(result.signal.components.all { it.points == 0 })
        assertTrue(result.signal.reason.contains("M5 candle data is stale"))
        assertNull(result.signal.entryPrice)
        assertNull(result.signal.stopLoss)
        assertNull(result.signal.takeProfit)
    }

    @Test
    fun conflictingMtfContextCannotCreateBuyOrSellCandidate() {
        val now = 1_700_000_000L
        val candles = multiTimeframeFixture(now)
        val rawConfluence = MultiTimeframeConfluenceEngine.analyze(candles, now)
        val conflicting = rawConfluence.copy(
            bias = ConfluenceBias.BULLISH,
            conflictDetected = true
        )

        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = candles,
            confluence = conflicting,
            nowEpochSeconds = now
        )

        assertEquals(ConfluenceBias.NEUTRAL, conflicting.actionableBias)
        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertEquals(null, result.candidateSide)
        assertEquals(0, result.scorePercent)
        assertTrue(result.reason.contains("conflict", ignoreCase = true))
        assertNull(result.entryPrice)
        assertNull(result.stopLoss)
        assertNull(result.takeProfit)
    }

    @Test
    fun incompleteCoreContextCannotCreateDirectionalCandidate() {
        val now = 1_700_000_000L
        val candles = multiTimeframeFixture(now)
        val partial = MultiTimeframeConfluenceEngine.analyze(candles - "H4", now)

        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = candles,
            confluence = partial,
            nowEpochSeconds = now
        )

        assertFalse(partial.isReady)
        assertEquals(ConfluenceBias.NEUTRAL, partial.actionableBias)
        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertEquals(null, result.candidateSide)
        assertEquals(0, result.scorePercent)
        assertTrue(result.reason.contains("H4"))
    }

    @Test
    fun delayedCoreContextCannotCreateDirectionalCandidate() {
        val now = 1_700_000_000L
        val candles = multiTimeframeFixture(now).toMutableMap()
        val delay = MarketTimeframe.H4.recentAfterSeconds * 2L
        candles["H4"] = candles.getValue("H4").map {
            it.copy(timestampSeconds = it.timestampSeconds - delay)
        }
        val raw = MultiTimeframeConfluenceEngine.analyze(candles, now)
        // Isolate the signal gate with a complete, structurally-ready MTF
        // snapshot whose H4 row is delayed but whose other rows are recent.
        val delayed = raw.copy(
            rows = raw.rows.map { row ->
                row.copy(
                    isReady = true,
                    dataFreshness = if (row.timeframe == "H4") CandleFreshness.DELAYED else CandleFreshness.RECENT
                )
            },
            isReady = true,
            conflictDetected = false,
            bias = ConfluenceBias.BULLISH
        )

        val result = SignalQualificationEngine.evaluate(
            candlesByTimeframe = candles,
            confluence = delayed,
            nowEpochSeconds = now
        )

        assertTrue(delayed.isReady)
        assertFalse(delayed.hasRecentCoreData)
        assertEquals(ConfluenceBias.NEUTRAL, delayed.actionableBias)
        assertEquals(QualifiedSignalSide.WAIT, result.side)
        assertEquals(null, result.candidateSide)
        assertEquals(0, result.scorePercent)
        assertTrue(result.reason.contains("delayed", ignoreCase = true))
    }

    @Test
    fun historicalReplayAccountsForEveryDecisionInRegimeBreakdown() {
        val now = 1_700_000_000L
        val m5 = (0 until 150).map { index ->
            val close = 2_300.0 + index * 0.05
            candle(
                timestamp = now - (150L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close
            )
        }

        val result = SignalQualificationEngine.replayHistorical(
            candlesByTimeframe = mapOf("M5" to m5),
            nowEpochSeconds = now
        )

        assertTrue(result.isReady)
        assertTrue(result.regimeStatistics.isNotEmpty())
        assertEquals(
            result.evaluationPoints,
            result.regimeStatistics.sumOf { it.evaluations }
        )
        assertTrue(result.regimeStatistics.all { it.qualifiedSignals <= it.evaluations })
        assertEquals(result.dataGaps, result.regimeStatistics.sumOf { it.dataGaps })
    }

    @Test
    fun replayPreservesRawM5InputIntegrityCountsWhenHistoryIsInsufficient() {
        val now = 1_700_000_000L
        val m5 = (0 until 119).map { index ->
            val close = 2_300.0 + index * 0.05
            candle(
                timestamp = now - (119L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close
            )
        }
        val invalid = candle(
            timestamp = now - 120L * MarketTimeframe.M5.intervalSeconds,
            open = 2_300.0,
            high = 2_299.0,
            low = 2_298.0,
            close = 2_300.0
        )

        val result = SignalQualificationEngine.replayHistorical(
            candlesByTimeframe = mapOf("M5" to (m5 + m5.first() + invalid)),
            nowEpochSeconds = now
        )

        assertFalse(result.isReady)
        assertEquals(121, result.sourceCandlesReceived)
        assertEquals(1, result.rejectedSourceCandles)
        assertEquals(1, result.duplicateSourceCandles)
        assertEquals(0, result.potentialMissingIntervals)
    }

    @Test
    fun insufficientHistoryNeverDisplaysAWinRate() {
        val now = 1_700_000_000L
        val m5 = (0 until 119).map { index ->
            val close = 2_300.0 + index * 0.05
            candle(
                timestamp = now - (119L - index) * MarketTimeframe.M5.intervalSeconds,
                open = close - 0.02,
                high = close + 0.08,
                low = close - 0.08,
                close = close
            )
        }

        val result = SignalQualificationEngine.replayHistorical(
            candlesByTimeframe = mapOf("M5" to m5),
            nowEpochSeconds = now
        )

        assertFalse(result.isReady)
        assertNull(result.winRatePercent)
        assertEquals(0, result.resolvedTrades)
        assertTrue(result.message.contains("120"))
    }
    private fun confluenceRow(
        timeframe: String,
        direction: ConfluenceBias,
        ready: Boolean = true
    ) = TimeframeConfluenceRow(
        timeframe = timeframe,
        role = timeframe,
        weight = 1.0,
        structureBias = when (direction) {
            ConfluenceBias.BULLISH -> StructureBias.BULLISH
            ConfluenceBias.BEARISH -> StructureBias.BEARISH
            ConfluenceBias.NEUTRAL -> StructureBias.NEUTRAL
        },
        priceActionTrend = direction.label,
        latestEventLabel = "Test event",
        activeBullishZones = 0,
        activeBearishZones = 0,
        latestSweepLabel = "No sweep",
        confirmedCandleCount = 50,
        dataFreshness = CandleFreshness.RECENT,
        normalizedScore = when (direction) {
            ConfluenceBias.BULLISH -> 1.0
            ConfluenceBias.BEARISH -> -1.0
            ConfluenceBias.NEUTRAL -> 0.0
        },
        direction = direction,
        isReady = ready
    )

    @Test
    fun macroAlignmentRequiresBothH4AndH1ToSupportCandidate() {
        val aligned = listOf(
            confluenceRow("H4", ConfluenceBias.BULLISH),
            confluenceRow("H1", ConfluenceBias.BULLISH)
        )
        val conflicting = listOf(
            confluenceRow("H4", ConfluenceBias.BEARISH),
            confluenceRow("H1", ConfluenceBias.BULLISH)
        )

        assertEquals(
            MacroAlignmentStatus.ALIGNED,
            SignalQualificationEngine.assessMacroAlignment(aligned, QualifiedSignalSide.BUY)
        )
        assertEquals(
            MacroAlignmentStatus.NOT_ALIGNED,
            SignalQualificationEngine.assessMacroAlignment(conflicting, QualifiedSignalSide.BUY)
        )
    }

    @Test
    fun macroAlignmentIsUnavailableWhenEitherCoreMacroTimeframeIsMissingOrUnready() {
        assertEquals(
            MacroAlignmentStatus.UNAVAILABLE,
            SignalQualificationEngine.assessMacroAlignment(
                listOf(confluenceRow("H4", ConfluenceBias.BULLISH)),
                QualifiedSignalSide.BUY
            )
        )
        assertEquals(
            MacroAlignmentStatus.UNAVAILABLE,
            SignalQualificationEngine.assessMacroAlignment(
                listOf(
                    confluenceRow("H4", ConfluenceBias.BULLISH),
                    confluenceRow("H1", ConfluenceBias.BULLISH, ready = false)
                ),
                QualifiedSignalSide.BUY
            )
        )
    }

    @Test
    fun atLeastOneReadyM30OrM15MustConfirmCandidate() {
        val rows = listOf(
            confluenceRow("H4", ConfluenceBias.BULLISH),
            confluenceRow("H1", ConfluenceBias.BULLISH),
            confluenceRow("M30", ConfluenceBias.BEARISH),
            confluenceRow("M15", ConfluenceBias.BULLISH),
            confluenceRow("M1", ConfluenceBias.BULLISH)
        )

        assertEquals(
            1,
            SignalQualificationEngine.countMidTimeframeConfirmations(rows, QualifiedSignalSide.BUY)
        )
        assertEquals(
            0,
            SignalQualificationEngine.countMidTimeframeConfirmations(
                rows.filterNot { it.timeframe == "M15" },
                QualifiedSignalSide.BUY
            )
        )
    }

    @Test
    fun volatilityExpansionRatioComparesLatestFiveRangesWithPriorTwenty() {
        val candles = (0 until 25).map { index ->
            val range = if (index >= 20) 3.0 else 1.0
            candle(
                timestamp = 1_700_000_000L + index * 300L,
                open = 100.0,
                high = 100.0 + range,
                low = 100.0,
                close = 100.5
            )
        }

        val ratio = SignalQualificationEngine.calculateVolatilityExpansionRatio(candles)

        assertEquals(3.0, ratio!!, 0.000001)
        assertTrue(SignalQualificationEngine.isExtremeVolatilityExpansion(ratio))
        assertFalse(SignalQualificationEngine.isExtremeVolatilityExpansion(2.5))
        assertFalse(SignalQualificationEngine.isExtremeVolatilityExpansion(null))
    }

    @Test
    fun volatilityExpansionIsUnavailableWithoutTwentyFiveCandles() {
        assertNull(SignalQualificationEngine.calculateVolatilityExpansionRatio(emptyList()))
        assertNull(
            SignalQualificationEngine.calculateVolatilityExpansionRatio(
                (0 until 24).map { candle(timestamp = 1_700_000_000L + it * 300L) }
            )
        )
    }

    @Test
    fun entryExtensionMeasuresOnlyMovementInCandidateDirection() {
        assertEquals(
            10.0,
            SignalQualificationEngine.calculateEntryExtensionDistance(
                QualifiedSignalSide.BUY, 110.0, 100.0
            )!!,
            0.000001
        )
        assertEquals(
            10.0,
            SignalQualificationEngine.calculateEntryExtensionDistance(
                QualifiedSignalSide.SELL, 90.0, 100.0
            )!!,
            0.000001
        )
        assertEquals(
            0.0,
            SignalQualificationEngine.calculateEntryExtensionDistance(
                QualifiedSignalSide.BUY, 95.0, 100.0
            )!!,
            0.000001
        )
        assertNull(
            SignalQualificationEngine.calculateEntryExtensionDistance(
                QualifiedSignalSide.WAIT, 100.0, 100.0
            )
        )
    }

    @Test
    fun entryExtensionBlocksOnlyBeyondTheRangeBasedLimit() {
        assertFalse(SignalQualificationEngine.isEntryOverextended(5.0, 2.0))
        assertTrue(SignalQualificationEngine.isEntryOverextended(5.01, 2.0))
        assertTrue(SignalQualificationEngine.isEntryOverextended(0.51, 0.0))
        assertFalse(SignalQualificationEngine.isEntryOverextended(null, 2.0))
    }


    @Test
    fun recentRequiredTimeframeGapForcesFinalSignalToWait() {
        val now = 1_700_000_000L
        val source = multiTimeframeFixture(now)
        val m5 = source.getValue("M5")
        val withRecentGap = source + (
            "M5" to m5.filterIndexed { index, _ -> index != m5.lastIndex - 1 }
        )

        val result = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = withRecentGap,
            nowEpochSeconds = now
        )

        assertEquals(QualifiedSignalSide.WAIT, result.signal.side)
        assertEquals(ConfluenceBias.NEUTRAL, result.confluence.actionableBias)
        assertTrue(result.signal.reason.contains("Market-data integrity gate"))
        assertTrue(result.signal.reason.contains("M5"))
    }


    @Test
    fun historicalReplayAndLiveEvaluationBothWaitWhenM30M15Conflict() {
        val now = 1_700_000_000L
        // M15 is bearish while H4/H1, M30 and M5 are bullish.
        // The weighted majority remains bullish, but the confirmation tier is split.
        val candles = hierarchicalFixture(now, setOf("H4", "H1", "M30", "M5", "M1"))
        val live = SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = candles,
            nowEpochSeconds = now
        )
        val replay = SignalQualificationEngine.evaluateHistoricalDecision(
            candlesByTimeframe = candles,
            decisionTimeEpochSeconds = now
        )

        assertEquals(live, replay)
        assertTrue(live.confluence.conflictDetected)
        assertTrue(live.confluence.hierarchy.conflictTypes.contains(MultiTimeframeConflictType.CONFIRMATION_SPLIT))
        assertEquals(MultiTimeframeAlignmentStatus.CONFLICTED, live.confluence.hierarchy.alignmentStatus)
        assertEquals(QualifiedSignalSide.WAIT, live.signal.side)
        assertNull(live.signal.candidateSide)
        assertEquals(0, live.signal.scorePercent)
        assertNull(live.signal.entryPrice)
        assertNull(live.signal.stopLoss)
        assertNull(live.signal.takeProfit)
        assertTrue(live.signal.reason.contains("conflict", ignoreCase = true))
    }

    @Test
    fun historicalReplayAndLiveEvaluationBothWaitWhenM5SetupOpposesMacro() {
        val now = 1_700_000_000L
        // M5 is bearish while H4/H1 and M30/M15 are bullish.
        val candles = hierarchicalFixture(now, setOf("H4", "H1", "M30", "M15", "M1"))
        val live = SignalQualificationEngine.evaluatePointInTime(candles, now)
        val replay = SignalQualificationEngine.evaluateHistoricalDecision(candles, now)

        assertEquals(live, replay)
        assertTrue(live.confluence.conflictDetected)
        assertTrue(live.confluence.hierarchy.conflictTypes.contains(MultiTimeframeConflictType.SETUP_COUNTERTREND))
        assertEquals(QualifiedSignalSide.WAIT, live.signal.side)
        assertNull(live.signal.candidateSide)
        assertTrue(live.signal.reason.contains("conflict", ignoreCase = true))
    }

}
