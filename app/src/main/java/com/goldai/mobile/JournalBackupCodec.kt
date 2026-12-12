package com.goldai.mobile

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

internal data class JournalBackupDecodeResult(
    val entries: List<PaperTrade>,
    val legacyArrayFormat: Boolean
)

internal data class JournalMergeResult(
    val entries: List<PaperTrade>,
    val addedCount: Int,
    val skippedDuplicateCount: Int,
    val remappedIdCount: Int
)

/**
 * Portable, versioned backup format for the local Gold AI paper journal.
 * The local SharedPreferences JSON-array format remains unchanged.
 */
internal object JournalBackupCodec {
    const val FORMAT_ID = "gold-ai-paper-journal"
    const val SCHEMA_VERSION = 1
    const val MAX_RECORDS = 5_000
    const val MAX_BACKUP_CHARACTERS = 2_000_000
    private const val APPLICATION_ID = "com.goldai.mobile"

    fun encode(
        entries: List<PaperTrade>,
        exportedAtEpochMillis: Long = System.currentTimeMillis()
    ): String {
        require(exportedAtEpochMillis > 0L) { "The backup timestamp is invalid." }
        require(entries.size <= MAX_RECORDS) { "The journal exceeds the $MAX_RECORDS-record backup limit." }
        require(entries.all { JournalIntegrity.isValidTrade(it) }) { "The journal contains an invalid paper-trade record." }
        val checked = JournalIntegrity.decode(JournalIntegrity.encode(entries))
        require(!checked.recoveryRequired && checked.entries.size == entries.size) {
            "The journal contains duplicate or invalid record IDs."
        }

        val canonicalEntries = JournalIntegrity.encode(entries)
        val payload = JSONObject()
            .put("format", FORMAT_ID)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("appName", "Gold AI")
            .put("package", APPLICATION_ID)
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("exportedAtEpochMillis", exportedAtEpochMillis)
            .put("entryCount", entries.size)
            .put("entriesSha256", entriesChecksum(entries))
            .put("entries", JSONArray(canonicalEntries))
        val encoded = payload.toString(2)
        require(encoded.length <= MAX_BACKUP_CHARACTERS) { "The backup exceeds the supported size limit." }
        return encoded
    }

    fun decode(raw: String): JournalBackupDecodeResult {
        require(raw.isNotBlank()) { "The selected backup file is empty." }
        require(raw.length <= MAX_BACKUP_CHARACTERS) { "The backup exceeds the supported 2 MB size limit." }
        val trimmed = raw.removePrefix("\uFEFF").trim()

        if (trimmed.startsWith("[")) {
            val decoded = JournalIntegrity.decode(trimmed)
            require(!decoded.malformedDocument) { "The journal JSON array is malformed." }
            require(decoded.rejectedRecordCount == 0) { "The journal contains invalid or duplicate records." }
            require(decoded.entries.size <= MAX_RECORDS) { "The backup exceeds the $MAX_RECORDS-record limit." }
            return JournalBackupDecodeResult(decoded.entries, legacyArrayFormat = true)
        }

        val payload = runCatching { JSONObject(trimmed) }.getOrElse {
            throw IllegalArgumentException("The selected file is not a valid Gold AI journal backup.")
        }
        require(payload.optString("format") == FORMAT_ID) { "This file is not a Gold AI paper-journal backup." }
        require(payload.optInt("schemaVersion", -1) == SCHEMA_VERSION) { "This backup uses an unsupported schema version." }
        require(payload.optString("package") == APPLICATION_ID) { "This backup belongs to a different application package." }
        require(payload.optLong("exportedAtEpochMillis", 0L) > 0L) { "The backup timestamp is missing or invalid." }

        val array = payload.optJSONArray("entries")
            ?: throw IllegalArgumentException("The backup does not contain a journal entry list.")
        require(array.length() <= MAX_RECORDS) { "The backup exceeds the $MAX_RECORDS-record limit." }
        require(payload.optInt("entryCount", -1) == array.length()) { "The backup record count does not match its contents." }

        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
                ?: throw IllegalArgumentException("Backup record ${index + 1} is not a JSON object.")
            val requiredFields = listOf(
                "id", "side", "timeframe", "entry", "stopLoss", "takeProfit", "createdAt", "outcome"
            )
            require(requiredFields.all(item::has)) {
                "Backup record ${index + 1} is missing required fields."
            }
        }

        val decoded = JournalIntegrity.decode(array.toString())
        require(!decoded.malformedDocument && decoded.rejectedRecordCount == 0) {
            "The backup contains invalid or duplicate paper-trade records."
        }
        require(decoded.entries.size == array.length()) { "Some backup records could not be validated." }
        val declaredChecksum = payload.optString("entriesSha256")
        require(declaredChecksum.matches(Regex("[0-9a-f]{64}"))) {
            "The backup integrity checksum is missing or invalid."
        }
        require(entriesChecksum(decoded.entries) == declaredChecksum) {
            "The backup integrity check failed. The journal data may have been changed or corrupted."
        }
        return JournalBackupDecodeResult(decoded.entries, legacyArrayFormat = false)
    }

    private fun entriesChecksum(entries: List<PaperTrade>): String {
        val canonical = entries.sortedByDescending { it.createdAt }.joinToString("\\n") { trade ->
            listOf(
                trade.id.toString(),
                trade.side,
                trade.timeframe,
                trade.entry.toBits().toString(),
                trade.stopLoss.toBits().toString(),
                trade.takeProfit.toBits().toString(),
                trade.createdAt.toString(),
                trade.outcome
            ).joinToString("|")
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }
}

/**
 * Deterministic merge policy. Existing records are never replaced or removed.
 * A duplicate record is recognized by all trade fields except its local ID.
 */
internal object JournalBackupMergePolicy {
    fun merge(
        existing: List<PaperTrade>,
        imported: List<PaperTrade>,
        maxRecords: Int = JournalBackupCodec.MAX_RECORDS
    ): JournalMergeResult {
        require(maxRecords in 1..JournalBackupCodec.MAX_RECORDS)
        require(existing.size <= maxRecords) { "The current journal already exceeds the supported record limit." }
        require(existing.all { JournalIntegrity.isValidTrade(it) }) { "The current journal contains invalid records." }
        require(imported.size <= maxRecords) { "The imported journal exceeds the supported record limit." }
        require(imported.all { JournalIntegrity.isValidTrade(it) }) { "The backup contains an invalid paper-trade record." }
        require(existing.map { it.id }.distinct().size == existing.size) { "The current journal contains duplicate IDs." }
        require(imported.map { it.id }.distinct().size == imported.size) { "The backup contains duplicate IDs." }

        val merged = existing.toMutableList()
        var added = 0
        var skipped = 0
        var remapped = 0

        imported.forEach { candidate ->
            val duplicate = merged.any { it.sameBackupRecord(candidate) }
            if (duplicate) {
                skipped += 1
            } else {
                require(merged.size < maxRecords) {
                    "Import would exceed the $maxRecords-record journal limit."
                }
                val idCollision = merged.any { it.id == candidate.id }
                val safeCandidate = if (idCollision) {
                    candidate.copy(id = JournalIntegrity.uniqueId(candidate.id, merged + imported))
                } else {
                    candidate
                }
                if (idCollision) remapped += 1
                merged += safeCandidate
                added += 1
            }
        }

        return JournalMergeResult(
            entries = merged.sortedByDescending { it.createdAt },
            addedCount = added,
            skippedDuplicateCount = skipped,
            remappedIdCount = remapped
        )
    }

    private fun PaperTrade.sameBackupRecord(other: PaperTrade): Boolean =
        side == other.side &&
            timeframe == other.timeframe &&
            entry == other.entry &&
            stopLoss == other.stopLoss &&
            takeProfit == other.takeProfit &&
            createdAt == other.createdAt &&
            outcome == other.outcome
}
