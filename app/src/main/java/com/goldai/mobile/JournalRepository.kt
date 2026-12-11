package com.goldai.mobile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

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

    fun load(context: Context): List<PaperTrade> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ENTRIES, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val trade = PaperTrade(
                        id = item.optLong("id"),
                        side = item.optString("side", "BUY"),
                        timeframe = item.optString("timeframe", "M5"),
                        entry = item.optDouble("entry", Double.NaN),
                        stopLoss = item.optDouble("stopLoss", Double.NaN),
                        takeProfit = item.optDouble("takeProfit", Double.NaN),
                        createdAt = item.optLong("createdAt"),
                        outcome = item.optString("outcome", "OPEN")
                    )
                    if (
                        trade.id > 0L && trade.entry.isFinite() && trade.stopLoss.isFinite() &&
                        trade.takeProfit.isFinite() && trade.entry > 0.0 &&
                        trade.stopLoss > 0.0 && trade.takeProfit > 0.0
                    ) add(trade)
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, trade: PaperTrade): List<PaperTrade> {
        val updated = (load(context) + trade).sortedByDescending { it.createdAt }
        save(context, updated)
        return updated
    }

    fun setOutcome(context: Context, id: Long, outcome: String): List<PaperTrade> {
        require(outcome == "WIN" || outcome == "LOSS")
        val updated = load(context).map {
            if (it.id == id && it.outcome == "OPEN") it.copy(outcome = outcome) else it
        }.sortedByDescending { it.createdAt }
        save(context, updated)
        return updated
    }

    private fun save(context: Context, trades: List<PaperTrade>) {
        val array = JSONArray()
        trades.forEach { trade ->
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
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, array.toString())
            .apply()
    }
}
