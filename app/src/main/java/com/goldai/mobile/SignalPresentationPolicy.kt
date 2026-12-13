package com.goldai.mobile

/**
 * Prevents the last completed decision from being presented as current while
 * quote, candle or enabled calendar inputs are being synchronized.
 *
 * The stored signal is not mutated. A neutral presentation snapshot is
 * derived for the loading state and replaced when the next evaluation lands.
 */
internal object SignalPresentationPolicy {
    private const val REFRESH_REASON =
        "Synchronizing market data. The previous directional decision is temporarily withheld until the current evaluation completes."

    fun forDisplay(
        snapshot: QualifiedSignalSnapshot,
        isRefreshing: Boolean
    ): QualifiedSignalSnapshot {
        if (!isRefreshing) return snapshot
        return SignalQualificationEngine.invalidateDirectionalSignal(
            snapshot = snapshot,
            reason = REFRESH_REASON
        ).copy(
            asOfEpochSeconds = null,
            guardrails = SignalGuardrailSnapshot(
                utcSessionLabel = snapshot.guardrails.utcSessionLabel
            ),
            sourceAnomalyGuard = SourceAnomalyGuardSnapshot(
                status = SourceAnomalyGuardStatus.UNAVAILABLE,
                detail = "Source-anomaly status is temporarily withheld during synchronized market-data refresh."
            ),
            warning = "Analysis-only presentation state. Previous BUY/SELL direction, score evidence and risk levels are hidden until current inputs have been evaluated."
        )
    }
}
