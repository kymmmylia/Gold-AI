package com.goldai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class EconomicCalendarRepositoryTest {
    @Test
    fun parserKeepsOnlyRelevantUsdEventsWithinTheSupportedWindow() {
        val now = Instant.parse("2026-12-12T12:00:00Z").toEpochMilli()
        val body = """
            [
              {"country":"USD","impact":"High","title":"US CPI","date":"2026-12-12T13:30:00-05:00","forecast":"2.8%","previous":"2.9%"},
              {"currency":"usd","impact":"medium","title":"US PPI","date":"2026-12-12T19:00:00Z"},
              {"country":"EUR","impact":"High","title":"ECB Rate Decision","date":"2026-12-12T20:00:00Z"},
              {"country":"USD","impact":"Low","title":"Low Impact Event","date":"2026-12-12T21:00:00Z"},
              {"country":"USD","impact":"High","title":"Old Event","date":"2026-12-12T07:59:00Z"},
              {"country":"USD","impact":"High","title":"Far Future Event","date":"2026-12-21T12:00:00Z"},
              {"country":"USD","impact":"High","title":"Malformed Date","date":"not-a-date"},
              {"country":"USD","impact":"High","title":"US CPI","date":"2026-12-12T13:30:00-05:00"}
            ]
        """.trimIndent()

        val events = EconomicCalendarRepository.parseUsdEvents(body, now)

        assertEquals(2, events.size)
        assertEquals("US CPI", events[0].title)
        assertEquals("High", events[0].impact)
        assertEquals("2.8%", events[0].forecast)
        assertEquals("2.9%", events[0].previous)
        assertEquals("US PPI", events[1].title)
        assertEquals("Medium", events[1].impact)
        assertTrue(events.zipWithNext().all { (first, second) ->
            first.timestampMillis <= second.timestampMillis
        })
    }

    @Test
    fun parserReturnsAnEmptyListForAnEmptyCalendar() {
        val now = Instant.parse("2026-12-12T12:00:00Z").toEpochMilli()
        assertTrue(EconomicCalendarRepository.parseUsdEvents("[]", now).isEmpty())
    }
    @Test(expected = java.io.IOException::class)
    fun strictLiveParserRejectsMalformedRelevantUsdEvent() {
        val now = Instant.parse("2026-12-12T12:00:00Z").toEpochMilli()
        val body = """[{"country":"USD","impact":"High","title":"CPI","date":"bad-date"}]"""
        EconomicCalendarRepository.parseUsdEvents(body, now, strict = true)
    }

    @Test
    fun strictLiveParserAcceptsValidEmptyCalendar() {
        val now = Instant.parse("2026-12-12T12:00:00Z").toEpochMilli()
        assertTrue(EconomicCalendarRepository.parseUsdEvents("[]", now, strict = true).isEmpty())
    }
}
