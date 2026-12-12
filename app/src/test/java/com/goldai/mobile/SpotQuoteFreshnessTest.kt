package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotQuoteFreshnessTest {
    private fun quote(
        ageSeconds: Long? = 80L,
        isFresh: Boolean = true,
        fetchedAtEpochSeconds: Long = 1_000L
    ) = SpotQuote(
        priceUsdPerTroyOunce = 2_350.0,
        asOf = "2026-12-12T00:00:00Z",
        ageSeconds = ageSeconds,
        isFresh = isFresh,
        providerStatus = if (isFresh) "fresh" else "stale",
        source = "XAUS public spot feed",
        fetchedAtEpochSeconds = fetchedAtEpochSeconds
    )

    @Test
    fun quoteAgeAdvancesFromTheFetchTime() {
        assertEquals(90L, quote().ageAt(1_010L))
        assertEquals(95L, quote().ageAt(1_015L))
    }

    @Test
    fun quoteIsFreshAtNinetySecondsButNotAfterward() {
        val freshQuote = quote()

        assertTrue(freshQuote.isFreshAt(1_010L))
        assertFalse(freshQuote.isFreshAt(1_011L))
    }

    @Test
    fun quoteCannotBecomeFreshAgainWithoutANewFetch() {
        val staleQuote = quote(isFresh = false)

        assertFalse(staleQuote.isFreshAt(1_001L))
        assertFalse(staleQuote.isFreshAt(1_010L))
    }

    @Test
    fun missingQuoteAgeNeverReportsFreshness() {
        val unknownAgeQuote = quote(ageSeconds = null)

        assertNull(unknownAgeQuote.ageAt(1_010L))
        assertFalse(unknownAgeQuote.isFreshAt(1_010L))
    }

    @Test
    fun clockMovingBackwardsDoesNotReduceReportedQuoteAge() {
        val fetchedQuote = quote()

        assertEquals(80L, fetchedQuote.ageAt(999L))
    }
}
