package com.goldai.mobile

/**
 * Runtime guard for a currently displayed directional signal.
 *
 * Qualification is calculated by SignalQualificationEngine. This policy does
 * not create or rescore signals; it re-checks the freshness and integrity of
 * the evidence supporting an already-qualified BUY/SELL snapshot as time moves
 * forward between provider refreshes.
 */
internal enum class LiveSignalIntegrityStatus {
    PASS,
    BLOCKED,
    NOT_APPLICABLE
}

internal data class LiveSignalIntegritySnapshot(
    val status: LiveSignalIntegrityStatus,
    val reasons: List<String>
) {
    val isValid: Boolean
        get() = status != LiveSignalIntegrityStatus.BLOCKED

    val detail: String
        get() = when (status) {
            LiveSignalIntegrityStatus.PASS ->
                "Live signal integrity passed: spot quote and all five required completed-candle feeds remain recent and consistent."
            LiveSignalIntegrityStatus.NOT_APPLICABLE ->
                "No active directional signal requires live integrity revalidation."
            LiveSignalIntegrityStatus.BLOCKED ->
                "Live signal withdrawn: ${reasons.joinToString(" ")}"
        }
}

/**
 * Revalidates the exact inputs required by a live directional decision.
 *
 * A recent M5 candle alone is insufficient: the spot quote and H4/H1/M30/M15/M5
 * data must all remain recent. The M5 completed-candle timestamp must also
 * match the candle on which the current signal was evaluated.
 */
internal object LiveSignalIntegrityPolicy {
    fun assess(
        signal: QualifiedSignalSnapshot,
        quote: SpotQuote?,
        qualityByTimeframe: Map<String, CandleDataQuality>,
        confluence: MultiTimeframeConfluenceSnapshot,
        nowEpochSeconds: Long
    ): LiveSignalIntegritySnapshot {
        if (!signal.isQualified) {
            return LiveSignalIntegritySnapshot(
                status = LiveSignalIntegrityStatus.NOT_APPLICABLE,
                reasons = emptyList()
            )
        }

        val failures = mutableListOf<String>()

        if (quote == null) {
            failures += "The public spot quote is unavailable."
        } else {
            if (!quote.priceUsdPerTroyOunce.isFinite() || quote.priceUsdPerTroyOunce <= 0.0) {
                failures += "The public spot quote contains an invalid price."
            }
            if (!quote.providerStatus.equals("fresh", ignoreCase = true)) {
                failures += "The provider has not marked the public spot quote as fresh."
            }
            if (!quote.isFreshAt(nowEpochSeconds)) {
                failures += "The public spot quote is stale or its age cannot be verified."
            }
        }

        if (!confluence.hasRecentCoreData) {
            failures += "One or more required H4/H1/M30/M15/M5 confluence rows are not recent and ready."
        }
        if (confluence.conflictDetected) {
            failures += "A multi-timeframe directional conflict is active."
        }
        if (!confluence.hierarchy.isFullyAligned) {
            failures += "The H4/H1 macro, M30/M15 confirmation and M5 setup hierarchy is not fully aligned."
        }

        val expectedBias = when (signal.side) {
            QualifiedSignalSide.BUY -> ConfluenceBias.BULLISH
            QualifiedSignalSide.SELL -> ConfluenceBias.BEARISH
            QualifiedSignalSide.WAIT -> ConfluenceBias.NEUTRAL
        }
        if (signal.candidateSide != signal.side) {
            failures += "The final decision no longer matches its directional candidate."
        }
        if (confluence.actionableBias != expectedBias) {
            failures += "The actionable multi-timeframe bias no longer matches the final decision."
        }

        val decisionTime = signal.asOfEpochSeconds
        val maximumSignalAge = (
            MarketTimeframe.M5.recentAfterSeconds - MarketTimeframe.M5.intervalSeconds
        ).coerceAtLeast(0L)
        when {
            decisionTime == null ->
                failures += "The signal's completed M5 decision timestamp is missing."
            decisionTime > nowEpochSeconds ->
                failures += "The signal's M5 decision timestamp is ahead of the device clock."
            nowEpochSeconds - decisionTime > maximumSignalAge ->
                failures += "The signal's completed M5 decision candle is no longer recent."
        }

        MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES.forEach { code ->
            val timeframe = MarketTimeframe.fromCode(code) ?: return@forEach
            val quality = qualityByTimeframe.entries
                .firstOrNull { it.key.equals(code, ignoreCase = true) }
                ?.value

            if (quality == null) {
                failures += "$code feed-quality evidence is unavailable."
                return@forEach
            }
            if (!quality.timeframe.equals(code, ignoreCase = true)) {
                failures += "$code feed-quality evidence is labelled for a different timeframe."
                return@forEach
            }
            val integrity = CandleFeedIntegrityPolicy.assess(quality, code)
            if (!integrity.isReliable) failures += integrity.message
            if (!quality.hasMinimumHistory) {
                failures += "$code does not contain the minimum validated analysis history."
            }

            val freshness = quality.freshnessAt(nowEpochSeconds)
            if (freshness != CandleFreshness.RECENT) {
                failures += "$code completed-candle data is ${freshness.name.lowercase().replace("_", " ")}."
            }
            if (quality.latestCandleAnomaly != null) {
                failures += "$code latest completed candle is flagged for anomaly review."
            }

            // Quality and confluence store the bar open. Signal timestamps store the close.
            val completedTimestamp = quality.lastCandleTimestampSeconds
                ?.takeIf { it <= nowEpochSeconds - timeframe.intervalSeconds }
                ?: quality.lastCompletedCandleTimestampSeconds
            if (completedTimestamp == null ||
                completedTimestamp > nowEpochSeconds - timeframe.intervalSeconds
            ) {
                failures += "$code has no independently verifiable completed-candle timestamp."
            } else if (completedTimestamp % timeframe.intervalSeconds != 0L) {
                failures += "$code completed-candle timestamp is not aligned to its expected timeframe boundary."
            }

            val evaluatedTimestamp = confluence.rows
                .firstOrNull { it.timeframe.equals(code, ignoreCase = true) }
                ?.lastCompletedCandleTimestampSeconds
            if (evaluatedTimestamp == null) {
                failures += "$code confluence evaluation timestamp is unavailable."
            } else if (completedTimestamp != null && evaluatedTimestamp != completedTimestamp) {
                failures += "$code has a newly completed candle that is newer than the confluence evidence currently displayed."
            }

            if (code == "M5" && decisionTime != null &&
                completedTimestamp != null && completedTimestamp + timeframe.intervalSeconds != decisionTime
            ) {
                failures += "The current signal was evaluated on a different M5 completed candle than the latest validated M5 snapshot."
            }
        }

        if (!signal.riskPlanValidation.isValid) {
            failures += "The signal's entry/stop-loss/take-profit risk plan is not independently valid."
        }

        val consistency = SignalDecisionConsistencyPolicy.assess(signal, confluence)
        if (!consistency.isConsistent) {
            failures += "Decision consistency failed: ${consistency.detail}"
        }

        val uniqueFailures = failures.distinct()
        return if (uniqueFailures.isEmpty()) {
            LiveSignalIntegritySnapshot(
                status = LiveSignalIntegrityStatus.PASS,
                reasons = emptyList()
            )
        } else {
            LiveSignalIntegritySnapshot(
                status = LiveSignalIntegrityStatus.BLOCKED,
                reasons = uniqueFailures
            )
        }
    }
}
