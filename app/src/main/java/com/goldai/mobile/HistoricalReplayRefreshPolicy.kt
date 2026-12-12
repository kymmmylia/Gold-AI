package com.goldai.mobile

/**
 * Identifies the inputs that can change a rolling historical replay.
 *
 * Historical replay intentionally disables the live news filter because a
 * timestamped historical calendar archive is not available. Therefore a
 * news-filter-only toggle must not trigger another replay.
 */
internal data class HistoricalReplayRefreshKey(
    val candlesByTimeframe: Map<String, List<PriceCandle>>,
    val executionProfile: ExecutionCostProfile,
    val completedM5Bucket: Long
)

internal object HistoricalReplayRefreshPolicy {
    fun createKey(
        candlesByTimeframe: Map<String, List<PriceCandle>>,
        executionProfile: ExecutionCostProfile,
        nowEpochSeconds: Long
    ): HistoricalReplayRefreshKey {
        val replayProfile = if (executionProfile.costFilterEnabled) {
            executionProfile.copy(newsFilterEnabled = false)
        } else {
            ExecutionCostProfile()
        }

        return HistoricalReplayRefreshKey(
            candlesByTimeframe = candlesByTimeframe,
            executionProfile = replayProfile,
            completedM5Bucket = nowEpochSeconds / MarketTimeframe.M5.intervalSeconds
        )
    }
}
