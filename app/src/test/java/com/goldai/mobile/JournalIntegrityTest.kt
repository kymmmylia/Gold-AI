package com.goldai.mobile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalIntegrityTest {
    @Test
    fun existingJournalArrayDecodesAndRoundTripsWithoutChangingItsShape() {
        val original = JSONArray()
            .put(record(id = 10L, createdAt = 1_000L))
            .put(record(id = 11L, createdAt = 2_000L, side = "SELL", entry = 2_300.0, stop = 2_310.0, target = 2_280.0))

        val decoded = JournalIntegrity.decode(original.toString())
        assertFalse(decoded.malformedDocument)
        assertEquals(0, decoded.rejectedRecordCount)
        assertEquals(listOf(11L, 10L), decoded.entries.map { it.id })

        val roundTrip = JournalIntegrity.decode(JournalIntegrity.encode(decoded.entries))
        assertEquals(decoded.entries, roundTrip.entries)
        assertFalse(roundTrip.recoveryRequired)
    }

    @Test
    fun invalidRowsAreSkippedAndOriginalPayloadIsMarkedForRecovery() {
        val payload = JSONArray()
            .put(record(id = 20L, createdAt = 2_000L))
            .put(record(id = 21L, createdAt = 2_100L, stop = 2_300.0))
            .put(JSONObject().put("id", 22L).put("entry", "not-a-price"))

        val decoded = JournalIntegrity.decode(payload.toString())
        assertEquals(listOf(20L), decoded.entries.map { it.id })
        assertEquals(2, decoded.rejectedRecordCount)
        assertTrue(decoded.recoveryRequired)
        assertFalse(decoded.malformedDocument)
    }

    @Test
    fun malformedDocumentIsNotMistakenForAnEmptyValidJournal() {
        val decoded = JournalIntegrity.decode("{broken journal")

        assertTrue(decoded.malformedDocument)
        assertTrue(decoded.recoveryRequired)
        assertTrue(decoded.entries.isEmpty())
    }

    @Test
    fun duplicateIdsKeepTheNewestRecordAndRequireRecoveryCopy() {
        val payload = JSONArray()
            .put(record(id = 30L, createdAt = 1_000L, entry = 2_300.0, stop = 2_290.0, target = 2_320.0))
            .put(record(id = 30L, createdAt = 2_000L, entry = 2_400.0, stop = 2_390.0, target = 2_420.0))

        val decoded = JournalIntegrity.decode(payload.toString())
        assertEquals(1, decoded.entries.size)
        assertEquals(2_000L, decoded.entries.single().createdAt)
        assertEquals(2_400.0, decoded.entries.single().entry, 0.0)
        assertEquals(1, decoded.rejectedRecordCount)
        assertTrue(decoded.recoveryRequired)
    }

    @Test
    fun duplicateProposedIdsAreReplacedWithAnUnusedId() {
        val existing = listOf(
            PaperTrade(40L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 1_000L, "OPEN")
        )

        assertEquals(41L, JournalIntegrity.uniqueId(40L, existing))
        assertEquals(50L, JournalIntegrity.uniqueId(50L, existing))
    }

    @Test
    fun invalidSideTimeframeOutcomeAndPriceGeometryAreRejected() {
        assertFalse(JournalIntegrity.isValidTrade(
            PaperTrade(1L, "HOLD", "M5", 2_300.0, 2_290.0, 2_320.0, 1_000L, "OPEN")
        ))
        assertFalse(JournalIntegrity.isValidTrade(
            PaperTrade(2L, "BUY", "M2", 2_300.0, 2_290.0, 2_320.0, 1_000L, "OPEN")
        ))
        assertFalse(JournalIntegrity.isValidTrade(
            PaperTrade(3L, "BUY", "M5", 2_300.0, 2_310.0, 2_320.0, 1_000L, "OPEN")
        ))
        assertFalse(JournalIntegrity.isValidTrade(
            PaperTrade(4L, "SELL", "M5", 2_300.0, 2_310.0, 2_320.0, 1_000L, "OPEN")
        ))
        assertFalse(JournalIntegrity.isValidTrade(
            PaperTrade(5L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 1_000L, "PENDING")
        ))
    }

    @Test
    fun nonFinitePricesAreRejected() {
        assertFalse(JournalIntegrity.isValidTrade(
            PaperTrade(6L, "BUY", "M5", Double.POSITIVE_INFINITY, 2_290.0, 2_320.0, 1_000L, "OPEN")
        ))
        assertFalse(JournalIntegrity.isValidTrade(
            PaperTrade(7L, "BUY", "M5", 2_300.0, Double.NaN, 2_320.0, 1_000L, "OPEN")
        ))
    }

    private fun record(
        id: Long,
        createdAt: Long,
        side: String = "BUY",
        entry: Double = 2_300.0,
        stop: Double = 2_290.0,
        target: Double = 2_320.0
    ) = JSONObject()
        .put("id", id)
        .put("side", side)
        .put("timeframe", "M5")
        .put("entry", entry)
        .put("stopLoss", stop)
        .put("takeProfit", target)
        .put("createdAt", createdAt)
        .put("outcome", "OPEN")
}
