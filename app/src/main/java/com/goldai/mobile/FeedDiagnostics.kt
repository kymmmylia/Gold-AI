package com.goldai.mobile

/** Outcomes shown in the in-app, current-session feed recovery history. */
internal enum class FeedDiagnosticOutcome(val label: String) {
    SUCCESS("RECOVERED"),
    PROVIDER_FAILURE("PROVIDER FAILURE"),
    CIRCUIT_OPEN("CIRCUIT OPEN"),
    CANCELLED("CANCELLED")
}

internal data class FeedDiagnosticEvent(
    val feedKey: String,
    val outcome: FeedDiagnosticOutcome,
    val occurredAtEpochMillis: Long,
    val message: String
)

internal data class FeedDiagnosticsSnapshot(
    val attemptCount: Long = 0L,
    val successCount: Long = 0L,
    val providerFailureCount: Long = 0L,
    val circuitBlockCount: Long = 0L,
    val cancellationCount: Long = 0L,
    val inFlightCount: Int = 0,
    val lastAttemptAtEpochMillis: Long? = null,
    val lastSuccessAtEpochMillis: Long? = null,
    val lastFailureAtEpochMillis: Long? = null,
    val lastFailureMessage: String? = null
)

/**
 * Lightweight process-session telemetry for public market feeds.
 *
 * It stores timestamps, counters and short exception messages only; it does
 * not retain prices, candle payloads, credentials or request bodies. History
 * is intentionally bounded and resets when the app process is restarted.
 */
internal object FeedDiagnosticsRegistry {
    const val MAX_HISTORY_EVENTS = 48

    private data class MutableFeedState(
        var attemptCount: Long = 0L,
        var successCount: Long = 0L,
        var providerFailureCount: Long = 0L,
        var circuitBlockCount: Long = 0L,
        var cancellationCount: Long = 0L,
        var inFlightCount: Int = 0,
        var lastAttemptAtEpochMillis: Long? = null,
        var lastSuccessAtEpochMillis: Long? = null,
        var lastFailureAtEpochMillis: Long? = null,
        var lastFailureMessage: String? = null
    )

    private val lock = Any()
    private val states = mutableMapOf<String, MutableFeedState>()
    private val history = mutableListOf<FeedDiagnosticEvent>()

    fun recordAttempt(feedKey: String, atEpochMillis: Long = System.currentTimeMillis()) {
        require(feedKey.isNotBlank())
        synchronized(lock) {
            val state = states.getOrPut(feedKey) { MutableFeedState() }
            state.attemptCount += 1L
            state.inFlightCount += 1
            state.lastAttemptAtEpochMillis = atEpochMillis
        }
    }

    fun recordSuccess(
        feedKey: String,
        message: String = "Provider refresh succeeded.",
        atEpochMillis: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            val state = states.getOrPut(feedKey) { MutableFeedState() }
            state.successCount += 1L
            state.inFlightCount = (state.inFlightCount - 1).coerceAtLeast(0)
            state.lastSuccessAtEpochMillis = atEpochMillis
            appendEvent(feedKey, FeedDiagnosticOutcome.SUCCESS, atEpochMillis, message)
        }
    }

    fun recordFailure(
        feedKey: String,
        message: String,
        atEpochMillis: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            val state = states.getOrPut(feedKey) { MutableFeedState() }
            state.providerFailureCount += 1L
            state.inFlightCount = (state.inFlightCount - 1).coerceAtLeast(0)
            state.lastFailureAtEpochMillis = atEpochMillis
            state.lastFailureMessage = cleanMessage(message)
            appendEvent(feedKey, FeedDiagnosticOutcome.PROVIDER_FAILURE, atEpochMillis, message)
        }
    }

    /** A circuit-open rejection is not counted as a new provider failure. */
    fun recordCircuitOpen(
        feedKey: String,
        message: String,
        atEpochMillis: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            val state = states.getOrPut(feedKey) { MutableFeedState() }
            state.circuitBlockCount += 1L
            state.inFlightCount = (state.inFlightCount - 1).coerceAtLeast(0)
            appendEvent(feedKey, FeedDiagnosticOutcome.CIRCUIT_OPEN, atEpochMillis, message)
        }
    }

    /** Lifecycle cancellation is tracked separately and never counted as provider failure. */
    fun recordCancelled(
        feedKey: String,
        message: String = "Refresh cancelled by app lifecycle.",
        atEpochMillis: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            val state = states.getOrPut(feedKey) { MutableFeedState() }
            state.cancellationCount += 1L
            state.inFlightCount = (state.inFlightCount - 1).coerceAtLeast(0)
            appendEvent(feedKey, FeedDiagnosticOutcome.CANCELLED, atEpochMillis, message)
        }
    }

    fun snapshot(feedKey: String): FeedDiagnosticsSnapshot = synchronized(lock) {
        val state = states[feedKey] ?: return@synchronized FeedDiagnosticsSnapshot()
        FeedDiagnosticsSnapshot(
            attemptCount = state.attemptCount,
            successCount = state.successCount,
            providerFailureCount = state.providerFailureCount,
            circuitBlockCount = state.circuitBlockCount,
            cancellationCount = state.cancellationCount,
            inFlightCount = state.inFlightCount,
            lastAttemptAtEpochMillis = state.lastAttemptAtEpochMillis,
            lastSuccessAtEpochMillis = state.lastSuccessAtEpochMillis,
            lastFailureAtEpochMillis = state.lastFailureAtEpochMillis,
            lastFailureMessage = state.lastFailureMessage
        )
    }

    fun recentEvents(limit: Int = 8): List<FeedDiagnosticEvent> = synchronized(lock) {
        if (limit <= 0) return@synchronized emptyList()
        history.takeLast(limit).asReversed()
    }

    internal fun clearForTests() {
        synchronized(lock) {
            states.clear()
            history.clear()
        }
    }

    private fun appendEvent(
        feedKey: String,
        outcome: FeedDiagnosticOutcome,
        atEpochMillis: Long,
        message: String
    ) {
        history += FeedDiagnosticEvent(
            feedKey = feedKey,
            outcome = outcome,
            occurredAtEpochMillis = atEpochMillis,
            message = cleanMessage(message)
        )
        while (history.size > MAX_HISTORY_EVENTS) history.removeAt(0)
    }

    private fun cleanMessage(message: String): String =
        message.replace('\n', ' ').replace('\r', ' ').trim().take(180)
}
