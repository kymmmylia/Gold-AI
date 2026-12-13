package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskPlanValidationPolicyTest {
    @Test
    fun validBuyPlanPassesIndependentGeometryAndRatioValidation() {
        val result = RiskPlanValidationPolicy.assess(
            side = QualifiedSignalSide.BUY,
            entry = 2_350.0,
            stopLoss = 2_345.0,
            takeProfit = 2_360.0,
            reportedRiskReward = 2.0
        )

        assertEquals(RiskPlanValidationStatus.VALID, result.status)
        assertEquals(5.0, result.riskDistance!!, 0.000001)
        assertEquals(10.0, result.rewardDistance!!, 0.000001)
        assertEquals(2.0, result.calculatedRiskReward!!, 0.000001)
    }

    @Test
    fun validSellPlanPassesWithMirroredPriceOrdering() {
        val result = RiskPlanValidationPolicy.assess(
            side = QualifiedSignalSide.SELL,
            entry = 2_350.0,
            stopLoss = 2_355.0,
            takeProfit = 2_340.0,
            reportedRiskReward = 2.0
        )

        assertTrue(result.isValid)
        assertEquals(RiskPlanValidationStatus.VALID, result.status)
    }

    @Test
    fun buyPlanWithStopAboveEntryIsRejected() {
        val result = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, 100.0, 101.0, 104.0, 2.0
        )

        assertEquals(RiskPlanValidationStatus.INVALID, result.status)
        assertTrue(result.detail.contains("BUY geometry"))
    }

    @Test
    fun sellPlanWithTargetAboveEntryIsRejected() {
        val result = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.SELL, 100.0, 102.0, 101.0, 0.5
        )

        assertEquals(RiskPlanValidationStatus.INVALID, result.status)
        assertTrue(result.detail.contains("SELL geometry"))
    }

    @Test
    fun calculatedRewardRiskBelowMinimumIsRejected() {
        val result = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, 100.0, 98.0, 102.9, 1.45
        )

        assertEquals(RiskPlanValidationStatus.INVALID, result.status)
        assertTrue(result.detail.contains("below the minimum"))
    }

    @Test
    fun mismatchedReportedRiskRewardIsRejected() {
        val result = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, 100.0, 98.0, 104.0, 2.4
        )

        assertEquals(RiskPlanValidationStatus.INVALID, result.status)
        assertTrue(result.detail.contains("does not match"))
        assertEquals(2.0, result.calculatedRiskReward!!, 0.000001)
    }

    @Test
    fun incompletePlanIsRejectedButEntirelyMissingPlanIsUnavailable() {
        val incomplete = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, 100.0, 98.0, null, 2.0
        )
        val missing = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, null, null, null, null
        )

        assertEquals(RiskPlanValidationStatus.INVALID, incomplete.status)
        assertEquals(RiskPlanValidationStatus.UNAVAILABLE, missing.status)
    }

    @Test
    fun nonFiniteAndNonPositiveValuesAreRejected() {
        val nonFinite = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, 100.0, 98.0, Double.POSITIVE_INFINITY, 2.0
        )
        val nonPositive = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, 100.0, 0.0, 104.0, 2.0
        )

        assertEquals(RiskPlanValidationStatus.INVALID, nonFinite.status)
        assertEquals(RiskPlanValidationStatus.INVALID, nonPositive.status)
    }

    @Test
    fun stopDistanceBelowMinimumIsRejected() {
        val result = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.BUY, 100.0, 99.99, 100.10, 11.0
        )

        assertEquals(RiskPlanValidationStatus.INVALID, result.status)
        assertTrue(result.detail.contains("Stop distance"))
    }

    @Test
    fun waitCannotCarryDirectionalRiskLevels() {
        val emptyWait = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.WAIT, null, null, null, null
        )
        val leakingWait = RiskPlanValidationPolicy.assess(
            QualifiedSignalSide.WAIT, 100.0, 98.0, 104.0, 2.0
        )

        assertEquals(RiskPlanValidationStatus.UNAVAILABLE, emptyWait.status)
        assertEquals(RiskPlanValidationStatus.INVALID, leakingWait.status)
        assertFalse(leakingWait.isValid)
    }
}
