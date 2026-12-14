package com.goldai.mobile

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class MonitorPolicyTest {
    private val now = Instant.parse("2026-12-14T04:00:00Z").toEpochMilli()
    private val event = CalendarEvent("  Price   Index ", "USD", "High", now + 600_000L, "", "", "")
    private fun signal(side: QualifiedSignalSide = QualifiedSignalSide.BUY, close: Long? = now / 1000,
        live: LiveSignalIntegrityStatus = LiveSignalIntegrityStatus.PASS,
        comparison: SpotOhlcConsistencyStatus = SpotOhlcConsistencyStatus.CONSISTENT) =
        MonitorPolicy.signal(side, close, now, live, comparison)

    @Test fun waitMissingExpiredOrFutureCannotAlert() {
        assertNull(signal(QualifiedSignalSide.WAIT))
        assertNull(signal(close = null))
        assertNull(signal(close = now / 1000 - 300))
        assertNull(signal(close = now / 1000 + 1))
        assertNotNull(signal(close = now / 1000 - 299))
    }

    @Test fun everyNonPassingIntegrityOrComparisonBlocks() {
        for (status in LiveSignalIntegrityStatus.values().filter { it != LiveSignalIntegrityStatus.PASS })
            assertNull(signal(live = status))
        for (comparison in SpotOhlcConsistencyStatus.values().filter { it != SpotOhlcConsistencyStatus.CONSISTENT })
            assertNull(signal(comparison = comparison))
        val saturday = Instant.parse("2026-12-12T04:00:00Z").toEpochMilli()
        assertNull(MonitorPolicy.signal(QualifiedSignalSide.BUY, saturday/1000, saturday,
            LiveSignalIntegrityStatus.PASS, SpotOhlcConsistencyStatus.CONSISTENT))
    }

    @Test fun repeatedSamplesAndAlreadyRecordedKeysAreSuppressed() {
        val buy = signal()!!
        val sell = signal(QualifiedSignalSide.SELL)!!
        val next = signal(close = now / 1000 - 1)!!
        assertEquals(listOf(buy, sell, next), MonitorPolicy.pending(listOf(buy,buy,sell,next),emptySet(),now))
        assertTrue(MonitorPolicy.pending(listOf(buy), setOf(buy.key),now).isEmpty())
        assertTrue(MonitorPolicy.pending(listOf(buy), emptySet(),buy.expires).isEmpty())
    }

    @Test fun staleMissingAndFutureCalendarCannotNotify() {
        assertTrue(MonitorPolicy.news(null, now).isEmpty())
        for (stamp in listOf(now + 1, now - ExecutionRiskEngine.MAX_CALENDAR_AGE_MILLIS - 1))
            assertTrue(MonitorPolicy.news(CalendarFeedSnapshot(listOf(event),stamp),now).isEmpty())
    }

    @Test fun newsIsHighImpactUsdOnlyWithinUpcomingWindowAndDeduplicated() {
        val events = listOf(event, event.copy(title="PRICE INDEX"),event.copy(currency="EUR"),
            event.copy(impact="Medium"), event.copy(timestampMillis=now),
            event.copy(timestampMillis=now+1_800_001L), event.copy(title=" "))
        val alert = MonitorPolicy.news(CalendarFeedSnapshot(events,now),now).single()
        assertEquals(AlertKind.NEWS, alert.kind)
        assertTrue(alert.text.contains("12:10 MYT"))
        assertEquals(event.timestampMillis,alert.expires)
    }

    @Test fun connectivityOnlyReportsOutageAndRecoveryTransitions() {
        assertNull(MonitorPolicy.connection(null,true,now))
        assertNull(MonitorPolicy.connection(false,false,now))
        assertNull(MonitorPolicy.connection(true,true,now))
        assertNotNull(MonitorPolicy.connection(null,false,now))
        assertTrue(MonitorPolicy.connection(true,false,now)!!.text.contains("No validated"))
        assertTrue(MonitorPolicy.connection(false,true,now)!!.text.contains("restored"))
    }
}
