package com.goldai.mobile

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs

internal data class ExecutionCostProfile(
    val costFilterEnabled: Boolean = false,
    val spreadUsdPerOunce: Double? = null,
    val slippagePerSideUsd: Double? = null,
    val newsFilterEnabled: Boolean = false
)

internal enum class ExecutionCostStatus {
    DISABLED,
    ACCEPTABLE,
    EXCESSIVE,
    INVALID,
    UNAVAILABLE
}

internal data class ExecutionCostAssessment(
    val status: ExecutionCostStatus,
    val roundTripCostUsd: Double? = null,
    val grossRiskReward: Double? = null,
    val netRiskReward: Double? = null,
    val reason: String
)

internal enum class NewsRiskStatus {
    DISABLED,
    CLEAR,
    BLACKOUT,
    FEED_UNAVAILABLE
}

internal data class NewsRiskAssessment(
    val status: NewsRiskStatus,
    val eventTitle: String? = null,
    val minutesFromEvent: Long? = null,
    val reason: String
)

/**
 * Execution-aware checks for a public mid-price research feed.
 *
 * Spread and slippage are manual USD-per-troy-ounce estimates. The XAUS public
 * source does not provide Market4You bid/ask or executable spread, so this
 * engine deliberately does not invent broker costs.
 */
internal object ExecutionRiskEngine {
    const val MINIMUM_NET_RISK_REWARD = 1.5
    const val NEWS_BLACKOUT_MINUTES = 15L
    const val MAX_CALENDAR_AGE_MILLIS = 30L * 60L * 1_000L
    private const val MAX_MANUAL_COST_INPUT_USD = 100.0

    fun assessCosts(
        profile: ExecutionCostProfile,
        entry: Double?,
        stopLoss: Double?,
        takeProfit: Double?
    ): ExecutionCostAssessment {
        if (!profile.costFilterEnabled) {
            return ExecutionCostAssessment(
                status = ExecutionCostStatus.DISABLED,
                reason = "Manual spread/slippage filter is disabled."
            )
        }

        val spread = profile.spreadUsdPerOunce
        val slippage = profile.slippagePerSideUsd
        if (!isValidCostInput(spread) || !isValidCostInput(slippage)) {
            return ExecutionCostAssessment(
                status = ExecutionCostStatus.INVALID,
                reason = "Enter valid non-negative spread and per-side slippage estimates in USD per troy ounce."
            )
        }

        if (
            entry == null || stopLoss == null || takeProfit == null ||
            !entry.isFinite() || !stopLoss.isFinite() || !takeProfit.isFinite() ||
            entry <= 0.0 || stopLoss <= 0.0 || takeProfit <= 0.0
        ) {
            return ExecutionCostAssessment(
                status = ExecutionCostStatus.UNAVAILABLE,
                reason = "A complete structural entry, stop and target is required for cost analysis."
            )
        }

        val grossRisk = abs(entry - stopLoss)
        val grossReward = abs(takeProfit - entry)
        if (grossRisk <= 0.0 || grossReward <= 0.0) {
            return ExecutionCostAssessment(
                status = ExecutionCostStatus.UNAVAILABLE,
                reason = "The reference risk/reward plan is invalid."
            )
        }

        val roundTripCost = spread!! + 2.0 * slippage!!
        val netReward = grossReward - roundTripCost
        val netRisk = grossRisk + roundTripCost
        val netRiskReward = if (netReward > 0.0 && netRisk > 0.0) {
            netReward / netRisk
        } else {
            0.0
        }
        val grossRiskReward = grossReward / grossRisk
        val acceptable = netRiskReward >= MINIMUM_NET_RISK_REWARD

        return ExecutionCostAssessment(
            status = if (acceptable) ExecutionCostStatus.ACCEPTABLE else ExecutionCostStatus.EXCESSIVE,
            roundTripCostUsd = roundTripCost,
            grossRiskReward = grossRiskReward,
            netRiskReward = netRiskReward,
            reason = if (acceptable) {
                "Estimated net R:R remains \${formatRatio(netRiskReward)} after round-trip costs."
            } else {
                "Estimated net R:R is \${formatRatio(netRiskReward)}, below the \${formatRatio(MINIMUM_NET_RISK_REWARD)} minimum after round-trip costs."
            }
        )
    }

    fun isValidCostInput(value: Double?): Boolean =
        value != null && value.isFinite() && value >= 0.0 && value <= MAX_MANUAL_COST_INPUT_USD

    fun assessNewsRisk(
        enabled: Boolean,
        events: List<CalendarEvent>,
        fetchedAtEpochMillis: Long?,
        nowEpochSeconds: Long
    ): NewsRiskAssessment {
        if (!enabled) {
            return NewsRiskAssessment(
                status = NewsRiskStatus.DISABLED,
                reason = "High-impact USD news filter is disabled."
            )
        }

        val nowMillis = nowEpochSeconds * 1_000L
        val fetchedAt = fetchedAtEpochMillis
        val feedAge = fetchedAt?.let { nowMillis - it }
        if (
            fetchedAt == null || feedAge == null ||
            feedAge < 0L || feedAge > MAX_CALENDAR_AGE_MILLIS
        ) {
            return NewsRiskAssessment(
                status = NewsRiskStatus.FEED_UNAVAILABLE,
                reason = "The high-impact USD calendar is missing, future-dated or older than 30 minutes."
            )
        }

        val highImpactUsd = events.filter {
            it.currency.equals("USD", ignoreCase = true) &&
                it.impact.equals("High", ignoreCase = true)
        }
        val blackoutMillis = NEWS_BLACKOUT_MINUTES * 60L * 1_000L
        val activeEvent = highImpactUsd
            .filter { abs(it.timestampMillis - nowMillis) <= blackoutMillis }
            .minByOrNull { abs(it.timestampMillis - nowMillis) }

        if (activeEvent != null) {
            val minutesFromEvent = (activeEvent.timestampMillis - nowMillis) / 60_000L
            return NewsRiskAssessment(
                status = NewsRiskStatus.BLACKOUT,
                eventTitle = activeEvent.title,
                minutesFromEvent = minutesFromEvent,
                reason = "High-impact USD event window: \${activeEvent.title}. Avoid a new directional setup within 15 minutes before or after the scheduled event."
            )
        }

        val nextEvent = highImpactUsd
            .filter { it.timestampMillis > nowMillis }
            .minByOrNull { it.timestampMillis }
        val minutesUntilNext = nextEvent?.let { (it.timestampMillis - nowMillis) / 60_000L }
        return NewsRiskAssessment(
            status = NewsRiskStatus.CLEAR,
            eventTitle = nextEvent?.title,
            minutesFromEvent = minutesUntilNext,
            reason = if (nextEvent != null) {
                "No high-impact event is inside the 15-minute blackout. Next listed event: \${nextEvent.title}."
            } else {
                "No high-impact USD event is inside the blackout window in the current calendar snapshot."
            }
        )
    }

    /** Approximate UTC session context; it is informational, not a market-hours guarantee. */
    fun utcSessionLabel(nowEpochSeconds: Long): String {
        val hour = Instant.ofEpochSecond(nowEpochSeconds).atZone(ZoneOffset.UTC).hour
        return when (hour) {
            in 0..6 -> "ASIA"
            in 7..11 -> "LONDON"
            in 12..15 -> "LONDON / NY OVERLAP"
            in 16..20 -> "NEW YORK"
            else -> "LATE / ROLLOVER"
        }
    }

    private fun formatRatio(value: Double): String =
        String.format(java.util.Locale.US, "%.2f:1", value)
}
