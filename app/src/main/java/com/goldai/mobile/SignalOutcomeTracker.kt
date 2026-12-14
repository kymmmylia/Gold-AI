package com.goldai.mobile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal enum class TrackedSignalOutcome {
    PENDING,
    WIN,
    LOSS,
    EXPIRED,
    AMBIGUOUS,
    DATA_GAP
}

internal data class TrackedSignalRecord(
    val id: String,
    val side: QualifiedSignalSide,
    val timeframe: String,
    val decisionTimeEpochSeconds: Long,
    val createdAtEpochSeconds: Long,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val riskReward: Double,
    val scorePercent: Int,
    val outcome: TrackedSignalOutcome = TrackedSignalOutcome.PENDING,
    val barsHeld: Int = 0,
    val resolvedAtEpochSeconds: Long? = null,
    val detail: String = "Waiting for subsequent validated M5 candles."
)

internal object SignalOutcomePolicy {
    const val MAX_RECORDS = 500
    const val FORWARD_HORIZON_BARS = 12
    private val MAX_CAPTURE_AGE_SECONDS =
        MarketTimeframe.M5.recentAfterSeconds - MarketTimeframe.M5.intervalSeconds

    fun capture(
        signal: QualifiedSignalSnapshot,
        nowEpochSeconds: Long
    ): TrackedSignalRecord? {
        if (!signal.isQualified || signal.side == QualifiedSignalSide.WAIT) return null
        if (signal.candidateSide != signal.side) return null
        if (signal.scorePercent < SignalQualificationEngine.QUALIFICATION_THRESHOLD) return null
        val decisionTime = signal.asOfEpochSeconds ?: return null
        if (decisionTime <= 0L || decisionTime > nowEpochSeconds) return null
        if (nowEpochSeconds - decisionTime > MAX_CAPTURE_AGE_SECONDS) return null

        val entry = signal.entryPrice ?: return null
        val stop = signal.stopLoss ?: return null
        val target = signal.takeProfit ?: return null
        val ratio = signal.riskReward ?: return null
        val validation = RiskPlanValidationPolicy.assess(signal.side, entry, stop, target, ratio)
        if (!validation.isValid || !signal.riskPlanValidation.isValid) return null

        return TrackedSignalRecord(
            id = "M5:${decisionTime}",
            side = signal.side,
            timeframe = "M5",
            decisionTimeEpochSeconds = decisionTime,
            createdAtEpochSeconds = nowEpochSeconds,
            entryPrice = entry,
            stopLoss = stop,
            takeProfit = target,
            riskReward = ratio,
            scorePercent = signal.scorePercent.coerceIn(0, 100),
            detail = "Qualified M5 signal captured from the existing Gold AI decision engine."
        )
    }

    fun resolve(
        record: TrackedSignalRecord,
        m5Candles: List<PriceCandle>,
        quality: CandleDataQuality?,
        nowEpochSeconds: Long
    ): TrackedSignalRecord {
        if (record.outcome != TrackedSignalOutcome.PENDING) return record
        val feed = quality ?: return record
        if (feed.timeframe != "M5" || !feed.hasMinimumHistory ||
            feed.freshnessAt(nowEpochSeconds) != CandleFreshness.RECENT ||
            feed.lastCompletedCandleTimestampSeconds == null ||
            feed.lastCompletedCandleTimestampSeconds < record.decisionTimeEpochSeconds
        ) return record
        if (feed.recentConflictingDuplicateCandles > 0) {
            return record.copy(
                outcome = TrackedSignalOutcome.DATA_GAP,
                resolvedAtEpochSeconds = nowEpochSeconds,
                detail = "Outcome excluded because recent M5 source data contains conflicting duplicate candles."
            )
        }

        val interval = MarketTimeframe.M5.intervalSeconds
        val future = m5Candles
            .asSequence()
            .filter {
                it.timestampSeconds > record.decisionTimeEpochSeconds &&
                    it.timestampSeconds + interval <= nowEpochSeconds
            }
            .sortedBy { it.timestampSeconds }
            .take(FORWARD_HORIZON_BARS)
            .toList()
        if (future.isEmpty()) return record

        val futureTimes = future.mapTo(mutableSetOf()) { it.timestampSeconds }
        val hasAnomaly = feed.anomalies.any { it.timestampSeconds in futureTimes } ||
            feed.sourceAnomalies.any { it.timestampSeconds in futureTimes }
        if (hasAnomaly) {
            return record.copy(
                outcome = TrackedSignalOutcome.DATA_GAP,
                barsHeld = 0,
                resolvedAtEpochSeconds = nowEpochSeconds,
                detail = "Outcome excluded because the post-signal M5 evidence contains a conflicting duplicate or flagged candle."
            )
        }

        val result = runCatching {
            SignalQualificationEngine.resolveHistoricalOutcome(
                side = record.side,
                entry = record.entryPrice,
                stopLoss = record.stopLoss,
                takeProfit = record.takeProfit,
                futureCandles = future,
                decisionTimeEpochSeconds = record.decisionTimeEpochSeconds
            )
        }.getOrElse {
            return record.copy(
                outcome = TrackedSignalOutcome.DATA_GAP,
                resolvedAtEpochSeconds = nowEpochSeconds,
                detail = "Outcome excluded because the post-signal M5 evidence could not be validated."
            )
        }

        val terminal = when (result.outcome) {
            HistoricalOutcome.WIN -> TrackedSignalOutcome.WIN
            HistoricalOutcome.LOSS -> TrackedSignalOutcome.LOSS
            HistoricalOutcome.AMBIGUOUS -> TrackedSignalOutcome.AMBIGUOUS
            HistoricalOutcome.DATA_GAP -> TrackedSignalOutcome.DATA_GAP
            HistoricalOutcome.EXPIRED -> if (future.size >= FORWARD_HORIZON_BARS) {
                TrackedSignalOutcome.EXPIRED
            } else {
                TrackedSignalOutcome.PENDING
            }
        }
        if (terminal == TrackedSignalOutcome.PENDING) {
            return record.copy(
                barsHeld = future.size,
                detail = "Tracking through the next $FORWARD_HORIZON_BARS completed M5 candles."
            )
        }

        val detail = when (terminal) {
            TrackedSignalOutcome.WIN -> "The target level was reached in subsequent validated M5 reference candles."
            TrackedSignalOutcome.LOSS -> "The stop level was reached in subsequent validated M5 reference candles."
            TrackedSignalOutcome.EXPIRED -> "Neither target nor stop was reached within the $FORWARD_HORIZON_BARS-candle observation window."
            TrackedSignalOutcome.AMBIGUOUS -> "Both target and stop were touched in the same M5 candle; the outcome is excluded from win/loss statistics."
            TrackedSignalOutcome.DATA_GAP -> "The post-signal M5 sequence contains an invalid or incomplete data interval; the outcome is excluded."
            TrackedSignalOutcome.PENDING -> "Outcome is still being tracked."
        }
        return record.copy(
            outcome = terminal,
            barsHeld = result.barsHeld,
            resolvedAtEpochSeconds = nowEpochSeconds,
            detail = detail
        )
    }

    fun isValid(record: TrackedSignalRecord): Boolean {
        if (record.id.isBlank() || record.timeframe != "M5") return false
        if (record.side == QualifiedSignalSide.WAIT) return false
        if (record.decisionTimeEpochSeconds <= 0L || record.createdAtEpochSeconds <= 0L) return false
        if (record.scorePercent !in SignalQualificationEngine.QUALIFICATION_THRESHOLD..100 || record.barsHeld !in 0..FORWARD_HORIZON_BARS) return false
        if (!listOf(record.entryPrice, record.stopLoss, record.takeProfit, record.riskReward).all { it.isFinite() && it > 0.0 }) return false
        val plan = RiskPlanValidationPolicy.assess(
            record.side, record.entryPrice, record.stopLoss, record.takeProfit, record.riskReward
        )
        if (!plan.isValid) return false
        return if (record.outcome == TrackedSignalOutcome.PENDING) {
            record.resolvedAtEpochSeconds == null
        } else {
            record.resolvedAtEpochSeconds != null && record.resolvedAtEpochSeconds > 0L
        }
    }
}

internal object SignalOutcomeRepository {
    private const val PREFERENCES = "gold_ai_signal_outcomes"
    private const val KEY_RECORDS = "records"
    private const val KEY_RECOVERY_BACKUP = "records_recovery_backup"
    private val lock = Any()

    fun load(context: Context): List<TrackedSignalRecord> = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECORDS, "[]") ?: "[]"
        val decoded = decode(raw)
        if (decoded.second) preserveRecoveryCopy(prefs, raw)
        if (decoded.second) {
            check(prefs.edit().putString(KEY_RECORDS, encode(decoded.first)).commit()) {
                "Signal outcome history recovery could not be saved."
            }
        }
        decoded.first
    }

    fun update(
        context: Context,
        signal: QualifiedSignalSnapshot,
        m5Candles: List<PriceCandle>,
        quality: CandleDataQuality?,
        nowEpochSeconds: Long
    ): List<TrackedSignalRecord> = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECORDS, "[]") ?: "[]"
        val decoded = decode(raw)
        if (decoded.second) preserveRecoveryCopy(prefs, raw)

        val current = decoded.first
        val byId = current.associateBy { it.id }.toMutableMap()
        val candidate = SignalOutcomePolicy.capture(signal, nowEpochSeconds)
        if (candidate != null && candidate.id !in byId) byId[candidate.id] = candidate

        val updated = byId.values.map { record ->
            SignalOutcomePolicy.resolve(record, m5Candles, quality, nowEpochSeconds)
        }.sortedByDescending { it.createdAtEpochSeconds }
            .take(SignalOutcomePolicy.MAX_RECORDS)

        if (decoded.second || updated != current) {
            check(prefs.edit().putString(KEY_RECORDS, encode(updated)).commit()) {
                "Signal outcome history could not be saved to this device."
            }
        }
        updated
    }

    internal fun encode(records: List<TrackedSignalRecord>): String {
        require(records.size <= SignalOutcomePolicy.MAX_RECORDS)
        require(records.all(SignalOutcomePolicy::isValid))
        val array = JSONArray()
        records.sortedByDescending { it.createdAtEpochSeconds }.forEach { record ->
            val item = JSONObject()
                .put("id", record.id)
                .put("side", record.side.name)
                .put("timeframe", record.timeframe)
                .put("decisionTimeEpochSeconds", record.decisionTimeEpochSeconds)
                .put("createdAtEpochSeconds", record.createdAtEpochSeconds)
                .put("entryPrice", record.entryPrice)
                .put("stopLoss", record.stopLoss)
                .put("takeProfit", record.takeProfit)
                .put("riskReward", record.riskReward)
                .put("scorePercent", record.scorePercent)
                .put("outcome", record.outcome.name)
                .put("barsHeld", record.barsHeld)
                .put("detail", record.detail.take(500))
            record.resolvedAtEpochSeconds?.let { item.put("resolvedAtEpochSeconds", it) }
            array.put(item)
        }
        return array.toString()
    }

    internal fun decode(raw: String): Pair<List<TrackedSignalRecord>, Boolean> {
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList<TrackedSignalRecord>() to true
        val byId = linkedMapOf<String, TrackedSignalRecord>()
        var rejected = false
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                rejected = true
                continue
            }
            val record = runCatching {
                TrackedSignalRecord(
                    id = item.optString("id"),
                    side = QualifiedSignalSide.valueOf(item.optString("side")),
                    timeframe = item.optString("timeframe"),
                    decisionTimeEpochSeconds = item.optLong("decisionTimeEpochSeconds", 0L),
                    createdAtEpochSeconds = item.optLong("createdAtEpochSeconds", 0L),
                    entryPrice = item.optDouble("entryPrice", Double.NaN),
                    stopLoss = item.optDouble("stopLoss", Double.NaN),
                    takeProfit = item.optDouble("takeProfit", Double.NaN),
                    riskReward = item.optDouble("riskReward", Double.NaN),
                    scorePercent = item.optInt("scorePercent", -1),
                    outcome = TrackedSignalOutcome.valueOf(item.optString("outcome")),
                    barsHeld = item.optInt("barsHeld", 0),
                    resolvedAtEpochSeconds = if (item.has("resolvedAtEpochSeconds")) item.optLong("resolvedAtEpochSeconds") else null,
                    detail = item.optString("detail").take(500)
                )
            }.getOrNull()
            if (record == null || !SignalOutcomePolicy.isValid(record) || record.id in byId) {
                rejected = true
                continue
            }
            byId[record.id] = record
        }
        return byId.values.sortedByDescending { it.createdAtEpochSeconds } to rejected
    }

    private fun preserveRecoveryCopy(prefs: android.content.SharedPreferences, raw: String) {
        if (!prefs.contains(KEY_RECOVERY_BACKUP)) {
            prefs.edit().putString(KEY_RECOVERY_BACKUP, raw).commit()
        }
    }
}
