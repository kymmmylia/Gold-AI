package com.goldai.mobile

import android.content.Context

internal data class PaperTrade(
    val id: Long,
    val side: String,
    val timeframe: String,
    val entry: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val createdAt: Long,
    val outcome: String
) {
    val isClosed: Boolean get() = outcome == "WIN" || outcome == "LOSS"
    val resultPips: Double?
        get() = when (outcome) {
            "WIN" -> if (side == "BUY") (takeProfit - entry) / 0.01 else (entry - takeProfit) / 0.01
            "LOSS" -> if (side == "BUY") (stopLoss - entry) / 0.01 else (entry - stopLoss) / 0.01
            else -> null
        }
}

internal object JournalRepository {
    private const val PREFS = "gold_ai_paper_journal"
    private const val KEY_ENTRIES = "entries"
    private const val KEY_RECOVERY_BACKUP = "entries_recovery_backup"

    // Serialize read/modify/write operations so two quick journal actions cannot
    // overwrite one another with snapshots loaded at different times.
    private val lock = Any()

    fun load(context: Context): List<PaperTrade> = synchronized(lock) {
        loadLocked(context)
    }

    fun hasRecoveryBackup(context: Context): Boolean = synchronized(lock) {
        preferences(context).contains(KEY_RECOVERY_BACKUP)
    }

    fun add(context: Context, trade: PaperTrade): List<PaperTrade> = synchronized(lock) {
        require(trade.outcome == "OPEN" && JournalIntegrity.isValidTrade(trade)) {
            "The paper-trade record is invalid."
        }
        val current = loadLocked(context)
        val safeTrade = trade.copy(id = JournalIntegrity.uniqueId(trade.id, current))
        val updated = (current + safeTrade).sortedByDescending { it.createdAt }
        saveLocked(context, updated)
        updated
    }

    fun mergeBackup(context: Context, imported: List<PaperTrade>): JournalMergeResult =
        synchronized(lock) {
            val current = loadLocked(context)
            val merged = JournalBackupMergePolicy.merge(current, imported)
            if (merged.entries != current) {
                val saved = preferences(context).edit()
                    .putString(KEY_ENTRIES, JournalIntegrity.encode(merged.entries))
                    .commit()
                check(saved) { "The imported journal could not be saved to this device." }
            }
            merged
        }

    fun setOutcome(context: Context, id: Long, outcome: String): List<PaperTrade> =
        synchronized(lock) {
            val normalizedOutcome = outcome.trim().uppercase()
            require(normalizedOutcome == "WIN" || normalizedOutcome == "LOSS")
            val current = loadLocked(context)
            var changed = false
            val updated = current.map { trade ->
                if (trade.id == id && trade.outcome == "OPEN") {
                    changed = true
                    trade.copy(outcome = normalizedOutcome)
                } else {
                    trade
                }
            }.sortedByDescending { it.createdAt }
            if (changed) saveLocked(context, updated)
            updated
        }

    private fun loadLocked(context: Context): List<PaperTrade> {
        val prefs = preferences(context)
        val raw = prefs.getString(KEY_ENTRIES, "[]") ?: "[]"
        val decoded = JournalIntegrity.decode(raw)

        if (decoded.recoveryRequired) preserveRecoveryCopy(prefs, raw)

        // Repair individually invalid/duplicate rows while retaining the original
        // serialized payload in a separate key for later recovery.
        if (!decoded.malformedDocument && decoded.recoveryRequired) {
            prefs.edit()
                .putString(KEY_ENTRIES, JournalIntegrity.encode(decoded.entries))
                .apply()
        }
        // If the entire document is malformed, leave it untouched until a new
        // valid write occurs; the original bytes have already been backed up.
        return decoded.entries
    }

    private fun preserveRecoveryCopy(
        prefs: android.content.SharedPreferences,
        raw: String
    ) {
        if (!prefs.contains(KEY_RECOVERY_BACKUP)) {
            prefs.edit().putString(KEY_RECOVERY_BACKUP, raw).apply()
        }
    }

    private fun saveLocked(context: Context, trades: List<PaperTrade>) {
        preferences(context).edit()
            .putString(KEY_ENTRIES, JournalIntegrity.encode(trades))
            .apply()
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
