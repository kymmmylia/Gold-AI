package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CandleFeedIntegrityPolicyTest {
    private fun quality(
        timeframe: String = "M5",
        analysisCandles: Int = 30,
        recentMissingCandles: Int = 0,
        recentConflictingDuplicateCandles: Int = 0
    ) = CandleDataQuality(
        timeframe = timeframe,
        sourceCandlesReceived = analysisCandles,
        validSourceCandles = analysisCandles,
        rejectedSourceCandles = 0,
        duplicateSourceCandles = recentConflictingDuplicateCandles,
        analysisCandles = analysisCandles,
        potentialMissingCandles = recentMissingCandles,
        recentMissingCandles = recentMissingCandles,
        conflictingDuplicateCandles = recentConflictingDuplicateCandles,
        recentConflictingDuplicateCandles = recentConflictingDuplicateCandles,
        lastCandleAgeSeconds = 300L,
        freshness = CandleFreshness.RECENT,
        hasMinimumHistory = analysisCandles >= QuantDataPipeline.MINIMUM_HISTORY_CANDLES,
        warnings = emptyList()
    )

    @Test
    fun cleanRecentWindowPassesIntegrity() {
        val result = CandleFeedIntegrityPolicy.assess(quality(), "M5")
        assertEquals(CandleFeedIntegrityStatus.CLEAN, result.status)
        assertTrue(result.isReliable)
    }

    @Test
    fun recentGapFailsClosed() {
        val result = CandleFeedIntegrityPolicy.assess(
            quality(recentMissingCandles = 2),
            "M5"
        )
        assertEquals(CandleFeedIntegrityStatus.RECENT_GAP, result.status)
        assertFalse(result.isReliable)
        assertTrue(result.message.contains("2 missing"))
    }

    @Test
    fun conflictingDuplicateFailsClosed() {
        val result = CandleFeedIntegrityPolicy.assess(
            quality(recentConflictingDuplicateCandles = 1),
            "M5"
        )
        assertEquals(CandleFeedIntegrityStatus.CONFLICTING_DUPLICATE, result.status)
        assertFalse(result.isReliable)
        assertTrue(result.message.contains("conflicting duplicate"))
    }

    @Test
    fun recentGapAndConflictingDuplicateAreReportedTogether() {
        val result = CandleFeedIntegrityPolicy.assess(
            quality(recentMissingCandles = 1, recentConflictingDuplicateCandles = 2),
            "M5"
        )
        assertEquals(CandleFeedIntegrityStatus.GAP_AND_CONFLICTING_DUPLICATE, result.status)
        assertFalse(result.isReliable)
        assertTrue(result.message.contains("1 recent missing"))
        assertTrue(result.message.contains("2 conflicting duplicate"))
    }

    @Test
    fun wrongTimeframeLabelFailsClosed() {
        val result = CandleFeedIntegrityPolicy.assess(quality(timeframe = "H1"), "M5")
        assertEquals(CandleFeedIntegrityStatus.TIMEFRAME_MISMATCH, result.status)
        assertFalse(result.isReliable)
    }

    @Test
    fun missingOrEmptyEvidenceDoesNotPass() {
        assertEquals(
            CandleFeedIntegrityStatus.NO_DATA,
            CandleFeedIntegrityPolicy.assess(null, "M5").status
        )
        assertFalse(
            CandleFeedIntegrityPolicy.assess(
                quality(analysisCandles = 0),
                "M5"
            ).isReliable
        )
    }
}
