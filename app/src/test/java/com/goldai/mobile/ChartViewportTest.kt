package com.goldai.mobile

import org.junit.Assert.*
import org.junit.Test

class ChartViewportTest {
    private val bars = (1..500).map { PriceCandle(it * 300L, 100.0, 102.0, 99.0, 101.0, 1.0) }
    private val view = ChartViewport()

    @Test fun latestFollowsButPannedHistoryStaysOnSameTimes() {
        val earlier = bars.dropLast(1)
        val history = view.transform(earlier, 1f, .5f, 25)
        assertEquals(earlier.takeLast(75), view.window(earlier))
        assertEquals(bars.last(), view.window(bars).last())
        assertEquals(history.window(earlier), history.window(bars.drop(1)))
        assertEquals(bars[473], history.window(bars).last())
    }

    @Test fun boundsAndZoomAnchor() {
        val left = view.transform(bars, 1f, .5f, 900)
        assertEquals(bars.first(), left.window(bars).first())
        assertNull(left.transform(bars, 1f, .5f, -900).rightTime)
        val smaller = view.transform(bars, 1.5f, 1f, 0)
        assertEquals(bars.takeLast(50), smaller.window(bars))
        assertEquals(12, view.transform(bars, 100f, 0f, 0).count)
        assertEquals(240, view.transform(bars, .01f, .5f, 0).count)
        assertEquals(bars[425], view.transform(bars, 1.5f, 0f, 0).window(bars).first())
    }

    @Test fun cursorUsesTimestampAndClampsEdges() {
        val selected = view.select(bars, 1f)
        assertEquals(bars.last().timestampSeconds, selected.cursor)
        assertNull(selected.select(bars,1f).cursor)
        assertNull(selected.transform(bars,1f,.5f,100).cursor)
        assertEquals(bars[425].timestampSeconds,view.select(bars,-.5f).cursor)
        assertEquals(bars[462].timestampSeconds,view.select(bars,.5f).cursor)
    }

    @Test fun shortAndInvalidInputIsSafe() {
        assertTrue(view.window(emptyList()).isEmpty())
        assertEquals(view,view.transform(bars,Float.NaN,.5f,0))
        assertEquals(view,view.transform(bars,0f,.5f,0))
        assertEquals(view,view.select(bars,Float.NaN))
        val first = bars.take(1)
        assertEquals(first,view.transform(first,4f,.5f,4).window(first))
        assertEquals(first,view.copy(rightTime=1L).window(first))
    }

    @Test fun noBridgingFeedGapsOrPrematureZoneDisplay() {
        assertTrue(ChartEvidence.contiguous(bars[0],bars[1],300L))
        assertFalse(ChartEvidence.contiguous(bars[0],bars[2],300L))
        val zone = PriceZone("test",PriceZoneKind.ORDER_BLOCK,ZoneDirection.BULLISH,
            300L,900L,300L,100.0,101.0,99.0,PriceZoneStatus.FRESH,600L)
        assertEquals(2,ChartEvidence.zoneStart(zone,bars))
        assertNull(ChartEvidence.zoneStart(zone,bars.take(2)))
        assertNull(ChartEvidence.zoneStart(zone.copy(status=PriceZoneStatus.INVALIDATED),bars))
        assertNull(ChartEvidence.zoneStart(zone.copy(lowerPrice=Double.NaN),bars))
    }

    @Test fun repeatedResizesAndPanStayInsideFeed() {
        var state = view
        repeat(3000) { i ->
            val data = bars.take(1 + (i * 43) % 500)
            state = state.transform(data, if (i % 2 == 0) 1.4f else .7f, (i % 10)/10f, (i % 101)-50)
            val shown = state.window(data)
            assertTrue(shown.size in 1..minOf(240,data.size))
            assertTrue(shown.first().timestampSeconds >= data.first().timestampSeconds)
            assertTrue(shown.last().timestampSeconds <= data.last().timestampSeconds)
        }
    }
}
