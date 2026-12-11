package com.goldai.mobile

import kotlin.math.abs

internal data class PriceActionContext(
    val trend: String,
    val momentum: String,
    val volatility: String,
    val changePercent: Double,
    val rangeHigh: Double,
    val rangeLow: Double,
    val summary: String
)

internal object PriceActionContextEngine {
    fun summarize(candles: List<PriceCandle>): PriceActionContext? {
        if (candles.size < 12) return null
        val recent = candles.takeLast(12)
        val start = recent.first().open
        val end = recent.last().close
        if (start <= 0.0) return null
        val change = ((end - start) / start) * 100.0
        val trend = when {
            change > 0.08 -> "Bullish"
            change < -0.08 -> "Bearish"
            else -> "Sideways"
        }
        val momentum = when {
            abs(change) >= 0.30 -> "Strong"
            abs(change) >= 0.12 -> "Moderate"
            else -> "Weak"
        }
        val averageRangePct = recent.map { ((it.high - it.low) / it.close) * 100.0 }.average()
        val volatility = when {
            averageRangePct >= 0.22 -> "High"
            averageRangePct >= 0.10 -> "Medium"
            else -> "Low"
        }
        val window = candles.takeLast(48)
        val high = window.maxOf { it.high }
        val low = window.minOf { it.low }
        val summary = when (trend) {
            "Bullish" -> "Gold is trading higher across the latest 12 candles. Watch whether price can hold above recent structure."
            "Bearish" -> "Gold is trading lower across the latest 12 candles. Watch for continuation or a rejection from recent lows."
            else -> "Recent candles show limited directional movement. Wait for a clear break and close beyond the recent range."
        }
        return PriceActionContext(trend, momentum, volatility, change, high, low, summary)
    }
}
