package com.goldai.mobile

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FxcmDemoReadOnlyPolicyTest {
    private val receivedAt = 1_800_000_000_000L

    private fun raw(
        instrument: String = "XAU/USD",
        bid: Double = 2_650.10,
        ask: Double = 2_650.30,
        providerTime: Long? = receivedAt - 1_000L,
        received: Long = receivedAt
    ) = FxcmDemoRawQuote(instrument, bid, ask, providerTime, received)

    @Test
    fun acceptsOnlyTargetXauUsdSymbolAliases() {
        assertTrue(FxcmDemoReadOnlyPolicy.isTargetSymbol("XAU/USD"))
        assertTrue(FxcmDemoReadOnlyPolicy.isTargetSymbol("xauusd"))
        assertTrue(FxcmDemoReadOnlyPolicy.isTargetSymbol(" XAU_USD "))
        assertFalse(FxcmDemoReadOnlyPolicy.isTargetSymbol("XAG/USD"))
        assertFalse(FxcmDemoReadOnlyPolicy.isTargetSymbol("XAU/USD.a"))
    }

    @Test
    fun acceptedQuotePreservesProviderAndReceiptTimesAndUsesMidpoint() {
        val providerTime = receivedAt - 1_250L
        val result = FxcmDemoReadOnlyPolicy.assess(raw(providerTime = providerTime))
        assertTrue(result is FxcmDemoQuoteAssessment.Accepted)
        val quote = (result as FxcmDemoQuoteAssessment.Accepted).quote
        assertEquals(2_650.20, quote.mid, 0.000001)
        assertEquals(providerTime, quote.providerTimeEpochMillis)
        assertEquals(receivedAt, quote.receivedAtEpochMillis)
        assertEquals(2L, quote.ageSecondsAtReceipt)

        val spot = quote.toSpotQuote()
        assertEquals(Instant.ofEpochMilli(providerTime).toString(), spot.asOf)
        assertEquals(FxcmDemoReadOnlyPolicy.SOURCE_LABEL, spot.source)
        assertTrue(spot.isFreshAt(receivedAt / 1_000L))
    }

    @Test
    fun rejectsNonTargetSymbol() {
        val result = FxcmDemoReadOnlyPolicy.assess(raw(instrument = "EUR/USD"))
        assertEquals(
            FxcmDemoQuoteRejectReason.WRONG_SYMBOL,
            (result as FxcmDemoQuoteAssessment.Rejected).reason
        )
    }

    @Test
    fun rejectsInvalidOrCrossedPrices() {
        val invalid = listOf(
            raw(bid = Double.NaN),
            raw(ask = Double.POSITIVE_INFINITY),
            raw(bid = 0.0),
            raw(bid = 2_651.0, ask = 2_650.0)
        )
        invalid.forEach { sample ->
            val result = FxcmDemoReadOnlyPolicy.assess(sample)
            assertEquals(
                FxcmDemoQuoteRejectReason.INVALID_BID_ASK,
                (result as FxcmDemoQuoteAssessment.Rejected).reason
            )
        }
    }

    @Test
    fun rejectsMissingZeroAndFutureProviderTimes() {
        val missing = FxcmDemoReadOnlyPolicy.assess(raw(providerTime = null))
        assertEquals(
            FxcmDemoQuoteRejectReason.MISSING_PROVIDER_TIMESTAMP,
            (missing as FxcmDemoQuoteAssessment.Rejected).reason
        )

        val zero = FxcmDemoReadOnlyPolicy.assess(raw(providerTime = 0L))
        assertEquals(
            FxcmDemoQuoteRejectReason.MISSING_PROVIDER_TIMESTAMP,
            (zero as FxcmDemoQuoteAssessment.Rejected).reason
        )

        val future = FxcmDemoReadOnlyPolicy.assess(raw(providerTime = receivedAt + 1L))
        assertEquals(
            FxcmDemoQuoteRejectReason.FUTURE_PROVIDER_TIMESTAMP,
            (future as FxcmDemoQuoteAssessment.Rejected).reason
        )
    }

    @Test
    fun enforcesNinetySecondFreshnessLimitIncludingFractionalSecond() {
        val exactlyNinetySeconds = FxcmDemoReadOnlyPolicy.assess(
            raw(providerTime = receivedAt - 90_000L)
        )
        assertTrue(exactlyNinetySeconds is FxcmDemoQuoteAssessment.Accepted)

        val overNinetySeconds = FxcmDemoReadOnlyPolicy.assess(
            raw(providerTime = receivedAt - 90_001L)
        )
        assertEquals(
            FxcmDemoQuoteRejectReason.STALE_PROVIDER_TIMESTAMP,
            (overNinetySeconds as FxcmDemoQuoteAssessment.Rejected).reason
        )
    }

    @Test
    fun receiptTimestampMustBePositive() {
        val result = FxcmDemoReadOnlyPolicy.assess(raw(received = 0L))
        assertEquals(
            FxcmDemoQuoteRejectReason.INVALID_RECEIPT_TIMESTAMP,
            (result as FxcmDemoQuoteAssessment.Rejected).reason
        )
    }

    @Test
    fun demoConnectionAndHostArePinnedToDemoEnvironment() {
        assertEquals("Demo", FxcmDemoReadOnlyPolicy.CONNECTION_NAME)
        assertEquals(
            "https://www.fxcorporate.com/Hosts.jsp",
            FxcmDemoReadOnlyPolicy.HOST_URL
        )
        assertEquals("XAU/USD", FxcmDemoReadOnlyPolicy.REQUESTED_SYMBOL)
    }

    @Test
    fun readOnlyAllowListBlocksAllOrderOperations() {
        assertTrue(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.CONNECT_DEMO))
        assertTrue(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.SUBSCRIBE_QUOTES))
        assertTrue(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.READ_HISTORY))
        assertTrue(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.DISCONNECT))

        assertFalse(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.PLACE_ORDER))
        assertFalse(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.MODIFY_ORDER))
        assertFalse(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.CANCEL_ORDER))
        assertFalse(FxcmDemoOperationGuard.isAllowed(FxcmDemoOperation.CLOSE_POSITION))
    }

    @Test(expected = IllegalStateException::class)
    fun requireAllowedRejectsOrderPlacement() {
        FxcmDemoOperationGuard.requireAllowed(FxcmDemoOperation.PLACE_ORDER)
    }
}
