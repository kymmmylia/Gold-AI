package com.goldai.mobile

import kotlin.math.roundToInt

/** null right edge follows the newest bar. History and cursor use source times, not shifting indices. */
internal data class ChartViewport(
    val count: Int = 75,
    val rightTime: Long? = null,
    val cursor: Long? = null
) {
    fun window(bars: List<PriceCandle>): List<PriceCandle> {
        if (bars.isEmpty()) return emptyList()
        val width = count.coerceIn(1, bars.size)
        val right = rightTime?.let { time ->
            val i = bars.binarySearchBy(time) { it.timestampSeconds }
            (if (i < 0) -i - 1 else i + 1).coerceIn(width, bars.size)
        } ?: bars.size
        return bars.subList(right - width, right)
    }

    fun transform(bars: List<PriceCandle>, zoom: Float, anchor: Float, shift: Int): ChartViewport {
        if (bars.isEmpty() || !zoom.isFinite() || zoom <= 0f || !anchor.isFinite()) return this
        val current = window(bars)
        val first = bars.binarySearchBy(current.first().timestampSeconds) { it.timestampSeconds }
        val width = (current.size / zoom).roundToInt().coerceIn(minOf(12, bars.size), minOf(240, bars.size))
        val left = (first + ((current.size - width) * anchor.coerceIn(0f, 1f)).roundToInt() - shift)
            .coerceIn(0, bars.size - width)
        val right = left + width
        return copy(count = width, rightTime = if (right == bars.size) null else bars[right - 1].timestampSeconds,
            cursor = cursor?.takeIf { it in bars[left].timestampSeconds..bars[right - 1].timestampSeconds })
    }

    fun select(bars: List<PriceCandle>, fraction: Float): ChartViewport {
        val visible = window(bars)
        if (visible.isEmpty() || !fraction.isFinite()) return this
        val i = (fraction.coerceIn(0f, 1f) * visible.size).toInt().coerceAtMost(visible.lastIndex)
        return copy(cursor = visible[i].timestampSeconds.takeUnless { it == cursor })
    }
}

internal object ChartEvidence {
    fun contiguous(a: PriceCandle, b: PriceCandle, seconds: Long) =
        seconds > 0 && b.timestampSeconds - a.timestampSeconds == seconds

    // Suppress projections across holes, outside the audited window or before confirmation.
    fun zoneStart(zone: PriceZone, visible: List<PriceCandle>): Int? {
        if (visible.isEmpty() || !zone.isActive || !zone.lowerPrice.isFinite() || !zone.upperPrice.isFinite() ||
            zone.lowerPrice <= 0 || zone.lowerPrice > zone.upperPrice) return null
        val start = maxOf(zone.startTimestampSeconds, zone.createdTimestampSeconds)
        return visible.indexOfFirst { it.timestampSeconds >= start }.takeIf { it >= 0 }
    }
}
