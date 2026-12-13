package com.goldai.mobile

import kotlin.math.abs
import kotlin.math.max
import java.util.Locale

internal enum class RiskPlanValidationStatus {
    VALID,
    INVALID,
    UNAVAILABLE
}

internal data class RiskPlanValidationSnapshot(
    val status: RiskPlanValidationStatus,
    val riskDistance: Double? = null,
    val rewardDistance: Double? = null,
    val calculatedRiskReward: Double? = null,
    val detail: String
) {
    val isValid: Boolean
        get() = status == RiskPlanValidationStatus.VALID
}

/**
 * Independent structural validation for a proposed paper-analysis risk plan.
 *
 * This policy verifies price ordering, finite positive prices, minimum stop
 * distance, minimum reward/risk and consistency between the displayed and
 * independently calculated R:R. It does not estimate broker execution costs.
 */
internal object RiskPlanValidationPolicy {
    const val MINIMUM_STOP_DISTANCE = 0.05
    const val MINIMUM_RISK_REWARD = 1.5
    private const val RISK_REWARD_ABSOLUTE_TOLERANCE = 0.02
    private const val RISK_REWARD_RELATIVE_TOLERANCE = 0.01

    fun assess(
        side: QualifiedSignalSide,
        entry: Double?,
        stopLoss: Double?,
        takeProfit: Double?,
        reportedRiskReward: Double?
    ): RiskPlanValidationSnapshot {
        val suppliedValues = listOf(entry, stopLoss, takeProfit, reportedRiskReward)
        val hasAnyValue = suppliedValues.any { it != null }

        if (side == QualifiedSignalSide.WAIT) {
            return if (hasAnyValue) {
                invalid("WAIT cannot carry entry, stop-loss, take-profit or risk/reward values.")
            } else {
                unavailable("No directional risk plan is expected while the final decision is WAIT.")
            }
        }

        if (!hasAnyValue) {
            return unavailable("No structural entry, stop-loss and take-profit plan is available.")
        }
        if (suppliedValues.any { it == null }) {
            return invalid("The risk plan is incomplete; entry, stop-loss, take-profit and reported R:R must all be present.")
        }

        val entryPrice = entry!!
        val stopPrice = stopLoss!!
        val targetPrice = takeProfit!!
        val reportedRatio = reportedRiskReward!!

        if (!listOf(entryPrice, stopPrice, targetPrice, reportedRatio).all { it.isFinite() }) {
            return invalid("The risk plan contains a non-finite price or risk/reward value.")
        }
        if (entryPrice <= 0.0 || stopPrice <= 0.0 || targetPrice <= 0.0 || reportedRatio <= 0.0) {
            return invalid("Entry, stop-loss, take-profit and risk/reward values must be positive.")
        }

        val correctlyOrdered = when (side) {
            QualifiedSignalSide.BUY -> stopPrice < entryPrice && targetPrice > entryPrice
            QualifiedSignalSide.SELL -> stopPrice > entryPrice && targetPrice < entryPrice
            QualifiedSignalSide.WAIT -> false
        }
        if (!correctlyOrdered) {
            return invalid(
                if (side == QualifiedSignalSide.BUY) {
                    "BUY geometry requires stop-loss below entry and take-profit above entry."
                } else {
                    "SELL geometry requires stop-loss above entry and take-profit below entry."
                }
            )
        }

        val riskDistance = abs(entryPrice - stopPrice)
        val rewardDistance = abs(targetPrice - entryPrice)
        if (!riskDistance.isFinite() || riskDistance < MINIMUM_STOP_DISTANCE) {
            return invalid(
                "Stop distance ${formatPrice(riskDistance)} is below the minimum ${formatPrice(MINIMUM_STOP_DISTANCE)}."
            )
        }
        if (!rewardDistance.isFinite() || rewardDistance <= 0.0) {
            return invalid("The take-profit must provide a positive reward distance.")
        }

        val calculatedRatio = rewardDistance / riskDistance
        if (!calculatedRatio.isFinite() || calculatedRatio < MINIMUM_RISK_REWARD) {
            return RiskPlanValidationSnapshot(
                status = RiskPlanValidationStatus.INVALID,
                riskDistance = riskDistance,
                rewardDistance = rewardDistance,
                calculatedRiskReward = calculatedRatio.takeIf { it.isFinite() },
                detail = "Calculated R:R is ${formatRatio(calculatedRatio)}, below the minimum ${formatRatio(MINIMUM_RISK_REWARD)}."
            )
        }

        val tolerance = max(
            RISK_REWARD_ABSOLUTE_TOLERANCE,
            calculatedRatio * RISK_REWARD_RELATIVE_TOLERANCE
        )
        if (abs(reportedRatio - calculatedRatio) > tolerance) {
            return RiskPlanValidationSnapshot(
                status = RiskPlanValidationStatus.INVALID,
                riskDistance = riskDistance,
                rewardDistance = rewardDistance,
                calculatedRiskReward = calculatedRatio,
                detail = "Reported R:R ${formatRatio(reportedRatio)} does not match the independently calculated ${formatRatio(calculatedRatio)}."
            )
        }

        return RiskPlanValidationSnapshot(
            status = RiskPlanValidationStatus.VALID,
            riskDistance = riskDistance,
            rewardDistance = rewardDistance,
            calculatedRiskReward = calculatedRatio,
            detail = "Directional price ordering, minimum stop distance and calculated R:R ${formatRatio(calculatedRatio)} are valid."
        )
    }

    private fun invalid(detail: String) = RiskPlanValidationSnapshot(
        status = RiskPlanValidationStatus.INVALID,
        detail = detail
    )

    private fun unavailable(detail: String) = RiskPlanValidationSnapshot(
        status = RiskPlanValidationStatus.UNAVAILABLE,
        detail = detail
    )

    private fun formatRatio(value: Double): String =
        if (value.isFinite()) String.format(Locale.US, "%.2f:1", value) else "invalid"

    private fun formatPrice(value: Double): String =
        if (value.isFinite()) String.format(Locale.US, "%.4f", value) else "invalid"
}
