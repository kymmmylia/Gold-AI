package com.goldai.mobile

import java.time.Instant

/**
 * FXCM demo-only quote boundary.
 *
 * This file deliberately contains no ForexConnect SDK calls. The SDK adapter
 * must feed raw O2GOfferRow values through this policy before any value can
 * be considered by Gold AI. FXCM remains a parallel test source until a
 * separately approved provider migration.
 */
internal data class FxcmDemoRawQuote(
    val instrument: String,
    val bid: Double,
    val ask: Double,
    /** O2GOfferRow.getTime().timeInMillis; null if SDK time is invalid. */
    val providerTimeEpochMillis: Long?,
    /** Local receipt clock captured as soon as the SDK callback is received. */
    val receivedAtEpochMillis: Long
)

internal data class FxcmDemoValidatedQuote(
    val instrument: String,
    val bid: Double,
    val ask: Double,
    val mid: Double,
    val providerTimeEpochMillis: Long,
    val receivedAtEpochMillis: Long,
    val ageSecondsAtReceipt: Long
) {
    fun toSpotQuote(): SpotQuote = SpotQuote(
        priceUsdPerTroyOunce = mid,
        asOf = Instant.ofEpochMilli(providerTimeEpochMillis).toString(),
        ageSeconds = ageSecondsAtReceipt,
        isFresh = true,
        providerStatus = "fresh",
        source = FxcmDemoReadOnlyPolicy.SOURCE_LABEL,
        fetchedAtEpochSeconds = receivedAtEpochMillis / 1_000L
    )
}

internal enum class FxcmDemoQuoteRejectReason {
    WRONG_SYMBOL,
    INVALID_BID_ASK,
    MISSING_PROVIDER_TIMESTAMP,
    INVALID_RECEIPT_TIMESTAMP,
    FUTURE_PROVIDER_TIMESTAMP,
    STALE_PROVIDER_TIMESTAMP,
    INACTIVE_SESSION,
    OUT_OF_ORDER,
    DUPLICATE_QUOTE
}

internal sealed class FxcmDemoQuoteAssessment {
    data class Accepted(val quote: FxcmDemoValidatedQuote) : FxcmDemoQuoteAssessment()
    data class Rejected(
        val reason: FxcmDemoQuoteRejectReason,
        val message: String
    ) : FxcmDemoQuoteAssessment()
}

/**
 * Enforces the demo-only, XAU/USD-only and read-only boundary for the FXCM
 * evaluation. It does not infer a quote timestamp from callback arrival.
 */
internal object FxcmDemoReadOnlyPolicy {
    const val CONNECTION_NAME = "Demo"
    const val HOST_URL = "https://www.fxcorporate.com/Hosts.jsp"
    const val REQUESTED_SYMBOL = "XAU/USD"
    const val SOURCE_LABEL = "FXCM Demo (read-only test)"
    const val MAX_QUOTE_AGE_MILLIS = 90_000L

    fun normalizeSymbol(value: String): String =
        when (val symbol = value.trim().uppercase()) {
            "XAU/USD", "XAU-USD", "XAU_USD", "XAU USD" -> "XAUUSD"
            else -> symbol
        }

    fun isTargetSymbol(value: String): Boolean =
        value.trim().all { it.code in 32..126 } && normalizeSymbol(value) == "XAUUSD"

    fun assess(raw: FxcmDemoRawQuote): FxcmDemoQuoteAssessment {
        if (!isTargetSymbol(raw.instrument)) {
            return rejected(
                FxcmDemoQuoteRejectReason.WRONG_SYMBOL,
                "FXCM demo test accepts XAU/USD only; received '${raw.instrument}'."
            )
        }

        if (!raw.bid.isFinite() || !raw.ask.isFinite() ||
            raw.bid <= 0.0 || raw.ask <= 0.0 || raw.ask < raw.bid
        ) {
            return rejected(
                FxcmDemoQuoteRejectReason.INVALID_BID_ASK,
                "FXCM demo quote has invalid or crossed bid/ask values."
            )
        }

        val providerTime = raw.providerTimeEpochMillis
        if (providerTime == null || providerTime <= 0L) {
            return rejected(
                FxcmDemoQuoteRejectReason.MISSING_PROVIDER_TIMESTAMP,
                "FXCM demo quote has no valid provider timestamp; it cannot be used for analysis."
            )
        }

        if (raw.receivedAtEpochMillis <= 0L) {
            return rejected(
                FxcmDemoQuoteRejectReason.INVALID_RECEIPT_TIMESTAMP,
                "FXCM demo quote has no valid local receipt timestamp."
            )
        }

        if (providerTime > raw.receivedAtEpochMillis) {
            return rejected(
                FxcmDemoQuoteRejectReason.FUTURE_PROVIDER_TIMESTAMP,
                "FXCM demo provider timestamp is later than local receipt time."
            )
        }

        val ageMillis = raw.receivedAtEpochMillis - providerTime
        if (ageMillis > MAX_QUOTE_AGE_MILLIS) {
            return rejected(
                FxcmDemoQuoteRejectReason.STALE_PROVIDER_TIMESTAMP,
                "FXCM demo quote is older than the existing 90-second freshness limit."
            )
        }

        // Round age upward so 90.9 seconds cannot pass a 90-second gate.
        val ageSeconds = (ageMillis + 999L) / 1_000L
        val mid = raw.bid + (raw.ask - raw.bid) / 2.0
        if (!mid.isFinite() || mid <= 0.0) {
            return rejected(
                FxcmDemoQuoteRejectReason.INVALID_BID_ASK,
                "FXCM demo quote midpoint is invalid."
            )
        }

        return FxcmDemoQuoteAssessment.Accepted(
            FxcmDemoValidatedQuote(
                instrument = REQUESTED_SYMBOL,
                bid = raw.bid,
                ask = raw.ask,
                mid = mid,
                providerTimeEpochMillis = providerTime,
                receivedAtEpochMillis = raw.receivedAtEpochMillis,
                ageSecondsAtReceipt = ageSeconds
            )
        )
    }

    private fun rejected(
        reason: FxcmDemoQuoteRejectReason,
        message: String
    ) = FxcmDemoQuoteAssessment.Rejected(reason, message)
}

/**
 * Allow-list for the SDK adapter. There are intentionally no order creation,
 * modification, cancellation, close-position or account-funding operations.
 */
internal enum class FxcmDemoOperation {
    CONNECT_DEMO,
    READ_OFFERS,
    SUBSCRIBE_QUOTES,
    READ_HISTORY,
    DISCONNECT,
    PLACE_ORDER,
    MODIFY_ORDER,
    CANCEL_ORDER,
    CLOSE_POSITION
}

internal object FxcmDemoOperationGuard {
    private val allowed = setOf(
        FxcmDemoOperation.CONNECT_DEMO,
        FxcmDemoOperation.READ_OFFERS,
        FxcmDemoOperation.SUBSCRIBE_QUOTES,
        FxcmDemoOperation.READ_HISTORY,
        FxcmDemoOperation.DISCONNECT
    )

    fun isAllowed(operation: FxcmDemoOperation): Boolean = operation in allowed

    fun requireAllowed(operation: FxcmDemoOperation) {
        check(isAllowed(operation)) {
            "FXCM demo integration is read-only; operation $operation is prohibited."
        }
    }
}



/**
 * Local callback state for one isolated demo adapter. Call connected only after
 * the SDK confirms a Demo session. A listener must retain its original token.
 * No network, credentials, persistence or production feed dependencies.
 */
internal class FxcmDemoQuoteSession {
    class Token internal constructor()

    private var active: Token? = null
    private var latest: FxcmDemoValidatedQuote? = null
    private var lastAccepted: FxcmDemoValidatedQuote? = null

    @Synchronized
    fun connected(environment: String): Token? {
        latest = null
        lastAccepted = null
        active = if (environment == FxcmDemoReadOnlyPolicy.CONNECTION_NAME) Token() else null
        return active
    }

    @Synchronized
    fun disconnected(token: Token) {
        if (token !== active) return
        active = null
        latest = null
        lastAccepted = null
    }

    @Synchronized
    fun onQuote(token: Token, raw: FxcmDemoRawQuote): FxcmDemoQuoteAssessment {
        if (token !== active) {
            return FxcmDemoQuoteAssessment.Rejected(
                FxcmDemoQuoteRejectReason.INACTIVE_SESSION, "Inactive FXCM demo session."
            )
        }
        val result = FxcmDemoReadOnlyPolicy.assess(raw)
        if (result is FxcmDemoQuoteAssessment.Rejected) {
            latest = null
            return result
        }
        val quote = (result as FxcmDemoQuoteAssessment.Accepted).quote
        val previous = lastAccepted
        if (previous != null) {
            if (quote.providerTimeEpochMillis < previous.providerTimeEpochMillis ||
                quote.receivedAtEpochMillis < previous.receivedAtEpochMillis
            ) {
                latest = null
                return FxcmDemoQuoteAssessment.Rejected(
                    FxcmDemoQuoteRejectReason.OUT_OF_ORDER, "Demo quote time regressed."
                )
            }
            // A repeated tick must never refresh its receipt time. Distinct
            // prices can share a provider timestamp when time resolution is low.
            if (quote.providerTimeEpochMillis == previous.providerTimeEpochMillis &&
                quote.bid == previous.bid && quote.ask == previous.ask
            ) {
                return FxcmDemoQuoteAssessment.Rejected(
                    FxcmDemoQuoteRejectReason.DUPLICATE_QUOTE, "Repeated demo quote."
                )
            }
        }
        lastAccepted = quote
        latest = quote
        return result
    }

    @Synchronized
    fun current(token: Token, nowMillis: Long): FxcmDemoValidatedQuote? {
        if (token !== active) return null
        val quote = latest ?: return null
        if (nowMillis < quote.receivedAtEpochMillis ||
            nowMillis - quote.providerTimeEpochMillis > FxcmDemoReadOnlyPolicy.MAX_QUOTE_AGE_MILLIS
        ) {
            latest = null
            return null
        }
        return quote
    }
}
