package com.goldai.mobile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class JournalBackupCodecTest {
    @Test
    fun versionedBackupRoundTripsAllJournalFields() {
        val trades = listOf(
            trade(100L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 1_000L, "WIN"),
            trade(101L, "SELL", "M15", 2_310.0, 2_320.0, 2_290.0, 2_000L, "OPEN")
        )

        val encoded = JournalBackupCodec.encode(trades, exportedAtEpochMillis = 99_000L)
        val root = JSONObject(encoded)
        val decoded = JournalBackupCodec.decode(encoded)

        assertEquals(JournalBackupCodec.FORMAT_ID, root.getString("format"))
        assertEquals(1, root.getInt("schemaVersion"))
        assertEquals("com.goldai.mobile", root.getString("package"))
        assertEquals(99_000L, root.getLong("exportedAtEpochMillis"))
        assertEquals(2, root.getInt("entryCount"))
        assertEquals(trades.sortedByDescending { it.createdAt }, decoded.entries)
        assertFalse(decoded.legacyArrayFormat)
    }

    @Test
    fun importsLegacyRawJournalArray() {
        val trades = listOf(trade(200L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 3_000L, "OPEN"))
        val decoded = JournalBackupCodec.decode(JournalIntegrity.encode(trades))

        assertTrue(decoded.legacyArrayFormat)
        assertEquals(trades, decoded.entries)
    }

    @Test
    fun rejectsWrongPackageAndUnsupportedSchema() {
        val valid = JSONObject(JournalBackupCodec.encode(emptyList(), 10_000L))
        val wrongPackage = JSONObject(valid.toString()).put("package", "com.other.app")
        val wrongSchema = JSONObject(valid.toString()).put("schemaVersion", 99)

        assertThrows(IllegalArgumentException::class.java) {
            JournalBackupCodec.decode(wrongPackage.toString())
        }
        assertThrows(IllegalArgumentException::class.java) {
            JournalBackupCodec.decode(wrongSchema.toString())
        }
    }

    @Test
    fun rejectsMismatchedCountsMalformedDocumentsAndInvalidRows() {
        val valid = JSONObject(JournalBackupCodec.encode(emptyList(), 10_000L))
        val mismatched = JSONObject(valid.toString()).put("entryCount", 1)
        val invalidRow = trade(300L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 4_000L, "OPEN")
        val invalidRecord = JSONObject(JournalIntegrity.encode(listOf(invalidRow)).let { JSONArray(it).getJSONObject(0).toString() })
            .put("stopLoss", 2_310.0)
        val invalidRows = JSONObject(valid.toString())
            .put("entryCount", 1)
            .put("entries", JSONArray().put(invalidRecord))

        assertThrows(IllegalArgumentException::class.java) { JournalBackupCodec.decode("{broken") }
        assertThrows(IllegalArgumentException::class.java) { JournalBackupCodec.decode(mismatched.toString()) }
        assertThrows(IllegalArgumentException::class.java) { JournalBackupCodec.decode(invalidRows.toString()) }
        assertThrows(IllegalArgumentException::class.java) {
            JournalBackupCodec.decode("x".repeat(JournalBackupCodec.MAX_BACKUP_CHARACTERS + 1))
        }
    }

    @Test
    fun rejectsBackupWhoseValidTradeValuesWereChangedAfterExport() {
        val original = trade(350L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 4_500L, "OPEN")
        val encoded = JournalBackupCodec.encode(listOf(original), exportedAtEpochMillis = 10_000L)
        val tampered = JSONObject(encoded)
        val entries = tampered.getJSONArray("entries")
        entries.getJSONObject(0).put("entry", 2_301.0)
        tampered.put("entries", entries)

        assertThrows(IllegalArgumentException::class.java) {
            JournalBackupCodec.decode(tampered.toString())
        }
    }

    @Test
    fun rejectsDuplicateIdsWithinBackup() {
        val one = trade(400L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 5_000L, "OPEN")
        val two = one.copy(entry = 2_400.0, stopLoss = 2_390.0, takeProfit = 2_420.0)
        val entries = JSONArray()
            .put(JSONObject(JournalIntegrity.encode(listOf(one)).let { JSONArray(it).getJSONObject(0).toString() }))
            .put(JSONObject(JournalIntegrity.encode(listOf(two)).let { JSONArray(it).getJSONObject(0).toString() }))
        val payload = JSONObject()
            .put("format", JournalBackupCodec.FORMAT_ID)
            .put("schemaVersion", JournalBackupCodec.SCHEMA_VERSION)
            .put("appName", "Gold AI")
            .put("package", "com.goldai.mobile")
            .put("appVersion", "0.9.7")
            .put("exportedAtEpochMillis", 10_000L)
            .put("entryCount", 2)
            .put("entries", entries)

        assertThrows(IllegalArgumentException::class.java) {
            JournalBackupCodec.decode(payload.toString())
        }
    }

    @Test
    fun mergeSkipsExactDuplicatesAndRemapsConflictingIdsWithoutDeletingExistingRecords() {
        val existing = listOf(
            trade(500L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 6_000L, "OPEN")
        )
        val exactDuplicateWithDifferentId =
            trade(900L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 6_000L, "OPEN")
        val idCollisionDifferentTrade =
            trade(500L, "SELL", "M15", 2_310.0, 2_320.0, 2_290.0, 7_000L, "LOSS")
        val fresh =
            trade(501L, "BUY", "M1", 2_350.0, 2_340.0, 2_370.0, 8_000L, "OPEN")

        val merged = JournalBackupMergePolicy.merge(
            existing,
            listOf(exactDuplicateWithDifferentId, idCollisionDifferentTrade, fresh)
        )

        assertEquals(3, merged.entries.size)
        assertEquals(2, merged.addedCount)
        assertEquals(1, merged.skippedDuplicateCount)
        assertEquals(1, merged.remappedIdCount)
        assertTrue(merged.entries.any { it.id == 500L && it.side == "BUY" })
        assertTrue(merged.entries.any { it.id == 501L && it.side == "BUY" })
        assertTrue(merged.entries.any { it.id == 901L && it.side == "SELL" })
    }

    @Test
    fun mergeEnforcesMaximumRecordCount() {
        val existing = listOf(
            trade(600L, "BUY", "M5", 2_300.0, 2_290.0, 2_320.0, 9_000L, "OPEN")
        )
        val incoming = trade(601L, "SELL", "M5", 2_310.0, 2_320.0, 2_290.0, 10_000L, "OPEN")

        assertThrows(IllegalArgumentException::class.java) {
            JournalBackupMergePolicy.merge(existing, listOf(incoming), maxRecords = 1)
        }
    }

    private fun trade(
        id: Long,
        side: String,
        timeframe: String,
        entry: Double,
        stop: Double,
        target: Double,
        createdAt: Long,
        outcome: String
    ) = PaperTrade(id, side, timeframe, entry, stop, target, createdAt, outcome)
}
