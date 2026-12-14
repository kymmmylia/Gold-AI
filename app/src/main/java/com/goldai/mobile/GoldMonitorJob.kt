package com.goldai.mobile

import android.app.job.JobParameters
import android.app.job.JobService
import kotlinx.coroutines.*
import java.time.Instant

/** Periodic, battery-constrained sampling. No exact alarm, wake lock or trading endpoint. */
class GoldMonitorJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var active: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        active?.cancel()
        active = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val token = GoldMonitor.activeToken(this@GoldMonitorJob) ?: return@withContext
                    val done = withTimeoutOrNull(100_000L) {
                        sample(token)
                        true
                    }
                    if (done == null) GoldMonitor.record(this@GoldMonitorJob, token, GoldMonitor.online(this@GoldMonitorJob),
                        emptyList(), "Check timed out. Retry on next cycle.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                GoldMonitor.state.value = GoldMonitor.state.value.copy(error = "Check failed. Retry on next cycle.")
            } finally {
                if (isActive) jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        active?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun <T> attempt(fetch: () -> T): T? = try {
        runInterruptible(Dispatchers.IO) { fetch() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun sample(token: String) = coroutineScope {
        val c = applicationContext
        if (!GoldMonitor.online(c)) {
            GoldMonitor.record(c, token, false, emptyList(), "Offline • next scheduled retry")
            return@coroutineScope
        }
        val calendar = async { attempt { EconomicCalendarRepository.fetchSnapshot() } }
        val session = MarketSessionPolicy.assess(Instant.now().epochSecond)
        val open = session.state == MarketSessionState.SESSION_POSSIBLY_OPEN
        val codes = MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES + "M1"
        val series = if (open) codes.map { code ->
            async { code to attempt { MarketDataRepository.fetchCandleSnapshot(code) } }
        }.awaitAll().mapNotNull { (code, snapshot) -> snapshot?.let { code to it } }.toMap()
        else emptyMap()
        val feed = calendar.await()
        ensureActive()
        val quote = if (open) attempt { MarketDataRepository.fetchSpotQuote() } else null
        val profile = ExecutionCostProfileRepository.load(c)
        val now = Instant.now().epochSecond
        val status = MarketSessionPolicy.assess(now)
        val alerts = mutableListOf<MonitorAlert>()
        val summary = when {
            !open -> session.state.label
            status.state != MarketSessionState.SESSION_POSSIBLY_OPEN -> status.state.label
            quote == null || !series.keys.containsAll(MultiTimeframeConfluenceSnapshot.REQUIRED_TIMEFRAMES) ->
                "WAIT • incomplete market feeds"
            else -> {
                val bars = series.mapValues { it.value.candles }
                val quality = series.mapValues { it.value.quality }
                val comparison = SpotOhlcConsistencyPolicy.assess(quote, bars.getValue("M5"), "M5", status, now)
                val analysis = SignalQualificationEngine.evaluatePointInTime(bars, now, profile,
                    feed?.events.orEmpty(), feed?.fetchedAtEpochMillis, comparison, quality)
                val signal = analysis.signal
                val checkedAt = System.currentTimeMillis()
                val live = LiveSignalIntegrityPolicy.assess(signal, quote, quality, analysis.confluence, checkedAt / 1000)
                val trackableSignal = if (
                    live.status == LiveSignalIntegrityStatus.PASS &&
                    comparison.status == SpotOhlcConsistencyStatus.CONSISTENT
                ) signal else SignalQualificationEngine.invalidateDirectionalSignal(
                    signal,
                    "Background outcome tracking requires a fresh, consistent spot quote and complete M5/H4/H1/M30/M15 evidence."
                )
                SignalOutcomeRepository.update(
                    c,
                    trackableSignal,
                    bars["M5"].orEmpty(),
                    quality["M5"],
                    checkedAt / 1000
                )
                val alert = MonitorPolicy.signal(signal.side, signal.asOfEpochSeconds, checkedAt, live.status, comparison.status)
                if (alert != null && profile == ExecutionCostProfileRepository.load(c)) {
                    alerts.add(alert)
                    "Qualified ${signal.side.label} • M5"
                } else "WAIT • " + if (signal.isQualified) "revalidation required" else signal.reason.take(130)
            }
        }
        ensureActive()
        val checked = System.currentTimeMillis()
        alerts.addAll(MonitorPolicy.news(feed, checked))
        val online = GoldMonitor.online(c)
        val result = if (!online) "Offline • next scheduled retry" else summary +
            if (!CalendarFreshnessPolicy.isFresh(feed?.fetchedAtEpochMillis, checked)) " • calendar unavailable" else ""
        GoldMonitor.record(c, token, online, alerts, result)
    }
}
