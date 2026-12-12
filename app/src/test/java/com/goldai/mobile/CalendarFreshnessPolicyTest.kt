package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarFreshnessPolicyTest {
    @Test
    fun missingOrFutureDatedSnapshotsAreNotFreshAndMustRefresh() {
        val now = 1_800_000_000_000L

        assertNull(CalendarFreshnessPolicy.ageMillis(null, now))
        assertFalse(CalendarFreshnessPolicy.isFresh(null, now))
        assertTrue(CalendarFreshnessPolicy.shouldRefresh(null, now))

        assertNull(CalendarFreshnessPolicy.ageMillis(now + 1L, now))
        assertFalse(CalendarFreshnessPolicy.isFresh(now + 1L, now))
        assertTrue(CalendarFreshnessPolicy.shouldRefresh(now + 1L, now))
    }

    @Test
    fun thirtyMinuteFreshnessBoundaryIsInclusive() {
        val now = 1_800_000_000_000L
        val exactlyThirtyMinutesOld = now - ExecutionRiskEngine.MAX_CALENDAR_AGE_MILLIS
        val thirtyMinutesAndOneMillisecondOld = exactlyThirtyMinutesOld - 1L

        assertTrue(CalendarFreshnessPolicy.isFresh(exactlyThirtyMinutesOld, now))
        assertFalse(CalendarFreshnessPolicy.isFresh(thirtyMinutesAndOneMillisecondOld, now))
    }

    @Test
    fun refreshIsDueAtFifteenMinutesAndNotBeforeIt() {
        val now = 1_800_000_000_000L
        val fourteenMinutesOld = now - 14L * 60L * 1_000L
        val exactlyFifteenMinutesOld = now - CalendarFreshnessPolicy.REFRESH_INTERVAL_MILLIS

        assertFalse(CalendarFreshnessPolicy.shouldRefresh(fourteenMinutesOld, now))
        assertTrue(CalendarFreshnessPolicy.shouldRefresh(exactlyFifteenMinutesOld, now))
        assertEquals(14L * 60L * 1_000L, CalendarFreshnessPolicy.ageMillis(fourteenMinutesOld, now))
    }
}
