package com.goldai.mobile

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal data class JournalDecodeResult(
    val entries: List<PaperTrade>,
    val rejectedRecordCount: Int,
    val malformedDocument: Boolean
) {
    val recoveryRequired: Boolean
        get() = malformedDocument || rejectedRecordCount > 0
}

/**
 * Backward-compatible codec and validation policy for the existing local paper journal.
 * The serialized top-level JSON array and SharedPreferences key remain unchanged.
 */
internal object JournalIntegrity {
    fun decode(raw: String): JournalDecodeResult {
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: return JournalDecodeResult(
                entries = emptyList(),
                rejectedRecordCount = 0,
                malformedDocument = true
            )

        val byId = linkedMapOf<Long, PaperTrade>()
        var rejected = 0
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                rejected += 1
                continue
            }
            val trade = parseTrade(item)
            if (trade == null) {
                rejected += 1
                continue
            }

            val existing = byId[trade.id]
            if (existing == null) {
                byId[trade.id] = trade
            } else {
                rejected += 1
                if (trade.createdAt > existing.createdAt) {
                    byId[trade.id] = trade
                }
            }
        }

        return JournalDecodeResult(
            entries = byId.values.sortedByDescending { it.createdAt },
            rejectedRecordCount = rejected,
            malformedDocument = false
        )
    }

    fun isValidTrade(trade: PaperTrade): Boolean {
        if (trade.id <= 0L || trade.createdAt <= 0L) return false
        if (trade.side != "BUY" && trade.side != "SELL") return false
        if (MarketTimeframe.fromCode(trade.timeframe) == null) return false
        if (trade.outcome !in setOf("OPEN", "WIN", "LOSS")) return false
        if (
            !trade.entry.isFinite() || !trade.stopLoss.isFinite() || !trade.takeProfit.isFinite() ||
            trade.entry <= 0.0 || trade.stopLoss <= 0.0 || trade.takeProfit <= 0.0
        ) return false

        return if (trade.side == "BUY") {
            trade.stopLoss < trade.entry && trade.takeProfit > trade.entry
        } else {
            trade.stopLoss > trade.entry && trade.takeProfit < trade.entry
        }
    }

    fun uniqueId(proposedId: Long, existing: List<PaperTrade>): Long {
        if (proposedId > 0L && existing.none { it.id == proposedId }) return proposedId
        val maxId = existing.maxOfOrNull { it.id } ?: 0L
        check(maxId < Long.MAX_VALUE) { "No unique paper-journal ID remains." }
        return maxOf(proposedId.coerceAtLeast(1L), maxId + 1L)
    }

    fun encode(entries: List<PaperTrade>): String {
        val array = JSONArray()
        entries.sortedByDescending { it.createdAt }.forEach { trade ->
            array.put(
                JSONObject()
                    .put("id", trade.id)
                    .put("side", trade.side)
                    .put("timeframe", trade.timeframe)
                    .put("entry", trade.entry)
                    .put("stopLoss", trade.stopLoss)
                    .put("takeProfit", trade.takeProfit)
                    .put("createdAt", trade.createdAt)
                    .put("outcome", trade.outcome)
            )
        }
        return array.toString()
    }

    private fun parseTrade(item: JSONObject): PaperTrade? {
        val trade = PaperTrade(
            id = item.optLong("id", 0L),
            side = item.optString("side", "BUY").trim().uppercase(Locale.US),
            timeframe = item.optString("timeframe", "M5").trim().uppercase(Locale.US),
            entry = item.optDouble("entry", Double.NaN),
            stopLoss = item.optDouble("stopLoss", Double.NaN),
            takeProfit = item.optDouble("takeProfit", Double.NaN),
            createdAt = item.optLong("createdAt", 0L),
            outcome = item.optString("outcome", "OPEN").trim().uppercase(Locale.US)
        )
        return trade.takeIf(::isValidTrade)
    }
}
