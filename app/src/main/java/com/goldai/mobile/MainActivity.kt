package com.goldai.mobile
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.heightIn
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val Background = Color(0xFF010C10)
private val Panel = Color(0xFF021719)
private val PanelAlt = Color(0xFF031419)
private val Gold = Color(0xFFE8BD63)
private val GoldBright = Color(0xFFFFD978)
private val Teal = Color(0xFF00E9C9)
private val TealDark = Color(0xFF0B7168)
private val Muted = Color(0xFFB3C8CE)
private val White = Color(0xFFF4F7F8)
private val Warning = Color(0xFFFFC56A)
private val Red = Color(0xFFFF8179)
private val Green = Color(0xFF32D39A)
private val Border = Color(0xFF29434D)
private val GoldPanel = Color(0xFF211A0D)
private val MainTabs = listOf("Outlook", "Signals", "Live Chart", "Tools", "Stats", "News")
private val Timeframes = MarketTimeframe.values().map { it.code }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Gold,
                    secondary = Teal,
                    background = Background,
                    surface = Panel,
                    onSurface = White
                )
            ) {
                GoldAiApp()
            }
        }
    }
}

@Composable
private fun GoldAiApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var appForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> appForeground = true
                Lifecycle.Event.ON_STOP -> appForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        appForeground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val marketPollingEnabled = ForegroundRefreshPolicy.shouldPoll(appForeground)
    val monitor by GoldMonitor.state.collectAsState()
    LaunchedEffect(appForeground) {
        if (appForeground) withContext(Dispatchers.IO) { GoldMonitor.configure(context.applicationContext) }
    }
    val scope = rememberCoroutineScope()
    val refreshCoordinator = remember { LatestRequestGate() }
    val newsRefreshMutex = remember { Mutex() }
    var selectedTab by remember { mutableStateOf("Outlook") }
    var selectedTimeframe by remember { mutableStateOf("M5") }
    var quote by remember { mutableStateOf<SpotQuote?>(null) }
    var quoteError by remember { mutableStateOf<String?>(null) }
    var clockEpochSeconds by remember { mutableStateOf(Instant.now().epochSecond) }
    val quoteFresh = quote?.isFreshAt(clockEpochSeconds) == true
    val quoteAgeSeconds = quote?.ageAt(clockEpochSeconds)
    val marketSession = remember(clockEpochSeconds) {
        MarketSessionPolicy.assess(clockEpochSeconds)
    }
    var m5Candles by remember { mutableStateOf<List<PriceCandle>>(emptyList()) }
    var chartCandles by remember { mutableStateOf<List<PriceCandle>>(emptyList()) }
    var m5Quality by remember { mutableStateOf<CandleDataQuality?>(null) }
    var chartQuality by remember { mutableStateOf<CandleDataQuality?>(null) }
    val m5Freshness = m5Quality?.freshnessAt(clockEpochSeconds) ?: CandleFreshness.NO_DATA
    val m5RefreshBucket = clockEpochSeconds / MarketTimeframe.M5.intervalSeconds
    val closeDue = m5Candles.lastOrNull()?.let {
        clockEpochSeconds >= it.timestampSeconds + 2 * MarketTimeframe.M5.intervalSeconds
    } ?: true
    val m5PriceConsistency = remember(
        closeDue, m5Quality,
        quote,
        m5Candles,
        quoteFresh,
        m5Freshness,
        marketSession.state,
        m5RefreshBucket
    ) {
        val integrity = CandleFeedIntegrityPolicy.assess(m5Quality, "M5")
        val comparison = SpotOhlcConsistencyPolicy.assess(
            quote = quote,
            candles = m5Candles,
            timeframeCode = "M5",
            session = marketSession,
            nowEpochSeconds = clockEpochSeconds
        )
        if (m5Quality != null && !integrity.isReliable && comparison.status != SpotOhlcConsistencyStatus.NOT_COMPARABLE)
            comparison.copy(status = SpotOhlcConsistencyStatus.UNVERIFIED, message = integrity.message)
        else comparison
    }
    var chartError by remember { mutableStateOf<String?>(null) }
    var newsEvents by remember { mutableStateOf<List<CalendarEvent>>(emptyList()) }
    var newsError by remember { mutableStateOf<String?>(null) }
    // The operational timestamp is cleared on refresh failure so the signal gate fails closed.
    // Keep the last successful timestamp separately for truthful News-screen diagnostics.
    var newsFetchedAtEpochMillis by remember { mutableStateOf<Long?>(null) }
    var newsLastSuccessfulFetchedAtEpochMillis by remember { mutableStateOf<Long?>(null) }
    var executionProfile by remember {
        mutableStateOf(ExecutionCostProfileRepository.load(context))
    }
    var journalEntries by remember { mutableStateOf(JournalRepository.load(context)) }
    var journalRecoveryAvailable by remember { mutableStateOf(JournalRepository.hasRecoveryBackup(context)) }
    var trackedSignalEntries by remember { mutableStateOf(SignalOutcomeRepository.load(context)) }
    var quoteLoading by remember { mutableStateOf(false) }
    var chartLoading by remember { mutableStateOf(false) }
    var newsLoading by remember { mutableStateOf(false) }
    var multiTimeframeCandles by remember { mutableStateOf<Map<String, List<PriceCandle>>>(emptyMap()) }
    var qualityByTimeframe by remember { mutableStateOf<Map<String, CandleDataQuality>>(emptyMap()) }
    var multiTimeframeLoading by remember { mutableStateOf(false) }
    var multiTimeframeError by remember { mutableStateOf<String?>(null) }
    val diagnosticFeedKeys = remember {
        listOf("spot") + MarketFeedRecoveryPolicy.MULTI_TIMEFRAME_FEED_CODES.map { "candles:$it" }
    }
    var feedCircuitSnapshots by remember {
        mutableStateOf<Map<String, FeedCircuitSnapshot>>(emptyMap())
    }
    var feedDiagnosticsSnapshots by remember {
        mutableStateOf<Map<String, FeedDiagnosticsSnapshot>>(emptyMap())
    }
    var feedDiagnosticEvents by remember { mutableStateOf<List<FeedDiagnosticEvent>>(emptyList()) }
    var feedDiagnosticsNowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val initialSignalEvaluation = remember {
        SignalQualificationEngine.evaluatePointInTime(
            candlesByTimeframe = emptyMap(),
            nowEpochSeconds = Instant.now().epochSecond,
            executionProfile = executionProfile,
            calendarEvents = newsEvents,
            calendarFetchedAtEpochMillis = newsFetchedAtEpochMillis
        )
    }
    var confluence by remember { mutableStateOf(initialSignalEvaluation.confluence) }
    var qualifiedSignal by remember { mutableStateOf(initialSignalEvaluation.signal) }
    // Hide a stale directional result immediately, even while a worker is evaluating.
    val visibleSignal = remember(qualifiedSignal, m5PriceConsistency, confluence, quote, qualityByTimeframe, clockEpochSeconds) {
        val reviewed = SignalEvidencePolicy.reviewed(qualifiedSignal, confluence)
        val integrity = LiveSignalIntegrityPolicy.assess(reviewed, quote, qualityByTimeframe, confluence, clockEpochSeconds)
        if (qualifiedSignal.side != QualifiedSignalSide.WAIT &&
            m5PriceConsistency.status != SpotOhlcConsistencyStatus.CONSISTENT)
            SignalQualificationEngine.invalidateDirectionalSignal(qualifiedSignal, m5PriceConsistency.message)
        else if (integrity.status == LiveSignalIntegrityStatus.BLOCKED)
            SignalQualificationEngine.invalidateDirectionalSignal(reviewed, integrity.detail)
        else reviewed
    }
    // Persist qualified signals separately from the manually maintained paper journal.
    // Only validated, recent M5 decisions are captured; pending outcomes are rechecked
    // whenever the foreground M5 snapshot changes or the app resumes.
    LaunchedEffect(marketPollingEnabled, visibleSignal, multiTimeframeCandles["M5"], qualityByTimeframe["M5"]) {
        if (!marketPollingEnabled) return@LaunchedEffect
        val latestM5 = multiTimeframeCandles["M5"].orEmpty()
        val latestM5Quality = qualityByTimeframe["M5"]
        val updated = withContext(Dispatchers.IO) {
            SignalOutcomeRepository.update(
                context.applicationContext,
                visibleSignal,
                latestM5,
                latestM5Quality,
                Instant.now().epochSecond
            )
        }
        trackedSignalEntries = updated
    }
    // Reuse the foreground snapshots. Enabling monitoring adds no foreground market polling.
    LaunchedEffect(monitor.token, marketPollingEnabled, visibleSignal, clockEpochSeconds / 30,
        newsFetchedAtEpochMillis, m5PriceConsistency, quote) {
        if (!marketPollingEnabled || monitor.minutes == 0 || !monitor.scheduled) return@LaunchedEffect
        val token = monitor.token
        val signal = visibleSignal
        val comparison = m5PriceConsistency
        val quality = qualityByTimeframe
        val latestQuote = quote
        val mtf = confluence
        val calendar = newsFetchedAtEpochMillis?.let { CalendarFeedSnapshot(newsEvents, it) }
        val profile = executionProfile
        withContext(Dispatchers.IO) {
            val c = context.applicationContext
            val now = System.currentTimeMillis()
            val alerts = MonitorPolicy.news(calendar, now).toMutableList()
            val integrity = LiveSignalIntegrityPolicy.assess(signal, latestQuote, quality, mtf, now / 1000L)
            if (ExecutionCostProfileRepository.load(c) == profile &&
                (!profile.newsFilterEnabled || ExecutionRiskEngine.assessNewsRisk(true, calendar?.events.orEmpty(),
                    calendar?.fetchedAtEpochMillis, now / 1000L).status == NewsRiskStatus.CLEAR)) {
                MonitorPolicy.signal(signal.side, signal.asOfEpochSeconds, now, integrity.status, comparison.status)
                    ?.let { alerts.add(it) }
            }
            try {
                GoldMonitor.record(c, token, GoldMonitor.online(c), alerts, null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                GoldMonitor.state.value = GoldMonitor.state.value.copy(error = "Unable to save alert history.")
            }
        }
    }
    var historicalValidation by remember {
        mutableStateOf(SignalQualificationEngine.replayHistorical(emptyMap()))
    }
    var historicalReplayLoading by remember { mutableStateOf(false) }
    fun selectInterval(code: String) {
        if (code == selectedTimeframe) return
        selectedTimeframe = code
        // Never label a previous interval's candles as the new interval.
        chartCandles = multiTimeframeCandles[code].orEmpty()
        chartQuality = qualityByTimeframe[code]
        chartError = null
        chartLoading = chartCandles.isEmpty() && (multiTimeframeLoading || code == "D1")
        if (!chartLoading && chartCandles.isEmpty()) chartError = "No validated $code candles. Refresh to retry."
    }
    suspend fun refreshQuote() {
        if (quoteLoading) return
        val generation = refreshCoordinator.begin("spot")
        quoteLoading = true
        try {
            val refreshed = withContext(Dispatchers.IO) { MarketDataRepository.fetchSpotQuote() }
            if (!refreshCoordinator.isLatest("spot", generation)) return
            clockEpochSeconds = Instant.now().epochSecond
            val previous = quote
            if (previous != null && Instant.parse(refreshed.asOf) < Instant.parse(previous.asOf)) {
                throw java.io.IOException("Spot timestamp moved backwards. Waiting for a newer quote.")
            }
            quote = refreshed
            quoteError = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (refreshCoordinator.isLatest("spot", generation)) {
                quote = quote?.copy(isFresh = false)
                quoteError = error.message ?: "Unable to connect to the public gold-price feed."
            }
        } finally {
            if (refreshCoordinator.isLatest("spot", generation)) quoteLoading = false
        }
    }
    suspend fun refreshChart(timeframe: String, force: Boolean = false) {
        // The coordinated six-timeframe refresh already owns M1–H4 requests.
        // D1 is outside that group and can still be loaded independently.
        if (multiTimeframeLoading && timeframe != "D1") return
        val chartKey = "chart:$timeframe"
        val chartGeneration = refreshCoordinator.begin(chartKey)
        val cachedCandles = multiTimeframeCandles[timeframe]?.takeIf { it.isNotEmpty() }
            ?: if (timeframe == "M5") m5Candles.takeIf { it.isNotEmpty() } else null
        if (cachedCandles != null && !force && timeframe != "D1") {
            chartCandles = cachedCandles
            chartQuality = qualityByTimeframe[timeframe] ?: QuantDataPipeline.prepare(cachedCandles, timeframe).quality
            chartError = null
            chartLoading = false
            return
        }
        val candleKey = "candles:$timeframe"
        val candleGeneration = refreshCoordinator.begin(candleKey)
        chartLoading = true
        try {
            val snapshot = withContext(Dispatchers.IO) {
                MarketDataRepository.fetchCandleSnapshot(timeframe)
            }
            if (
                !refreshCoordinator.isLatest(chartKey, chartGeneration) ||
                !refreshCoordinator.isLatest(candleKey, candleGeneration) || selectedTimeframe != timeframe
            ) return
            chartCandles = snapshot.candles
            chartQuality = snapshot.quality
            chartError = if (snapshot.candles.isEmpty()) {
                "The provider returned no candles for $timeframe."
            } else {
                null
            }
            if (snapshot.candles.isNotEmpty()) {
                val updatedCandles = multiTimeframeCandles + (timeframe to snapshot.candles)
                val updatedQuality = qualityByTimeframe + (timeframe to snapshot.quality)
                multiTimeframeCandles = updatedCandles
                qualityByTimeframe = updatedQuality
                if (timeframe == "M5") {
                    m5Candles = snapshot.candles
                    m5Quality = snapshot.quality
                }
                val analysis = withContext(Dispatchers.Default) {
                    val analysisNow = Instant.now().epochSecond
                    val nextConsistency = SpotOhlcConsistencyPolicy.assess(
                        quote = quote,
                        candles = updatedCandles["M5"].orEmpty(),
                        timeframeCode = "M5",
                        session = MarketSessionPolicy.assess(analysisNow),
                        nowEpochSeconds = analysisNow
                    )
                    SignalQualificationEngine.evaluatePointInTime(
                        candlesByTimeframe = updatedCandles,
                        nowEpochSeconds = analysisNow,
                        executionProfile = executionProfile,
                        calendarEvents = newsEvents,
                        calendarFetchedAtEpochMillis = newsFetchedAtEpochMillis,
                        priceConsistency = nextConsistency,
                        dataQualityByTimeframe = updatedQuality
                    )
                }
                if (
                    !refreshCoordinator.isLatest(chartKey, chartGeneration) ||
                    !refreshCoordinator.isLatest(candleKey, candleGeneration)
                ) return
                confluence = analysis.confluence
                qualifiedSignal = analysis.signal
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (
                refreshCoordinator.isLatest(chartKey, chartGeneration) &&
                refreshCoordinator.isLatest(candleKey, candleGeneration)
            ) {
                chartError = error.message ?: "Unable to load $timeframe chart data."
            }
        } finally {
            if (
                refreshCoordinator.isLatest(chartKey, chartGeneration) &&
                refreshCoordinator.isLatest(candleKey, candleGeneration)
            ) chartLoading = false
        }
    }
    suspend fun refreshMultiTimeframe() {
        if (multiTimeframeLoading) return
        val groupGeneration = refreshCoordinator.begin("multi-timeframe")
        multiTimeframeLoading = true
        val codes = MarketFeedRecoveryPolicy.MULTI_TIMEFRAME_FEED_CODES
        val candleGenerations = codes.associateWith { code ->
            refreshCoordinator.begin("candles:$code")
        }
        try {
            val results = coroutineScope {
                codes.map { code ->
                    async(Dispatchers.IO) {
                        val result = try {
                            MarketDataRepository.fetchCandleSnapshot(code) to null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            null to (error.message ?: "Reference data unavailable")
                        }
                        Triple(code, candleGenerations.getValue(code), result)
                    }
                }.awaitAll()
            }
            if (!refreshCoordinator.isLatest("multi-timeframe", groupGeneration)) return
            val updatedCandles = multiTimeframeCandles.toMutableMap()
            val updatedQuality = qualityByTimeframe.toMutableMap()
            val acceptedResults = results.filter { (code, generation, _) ->
                refreshCoordinator.isLatest("candles:$code", generation)
            }
            acceptedResults.forEach { (code, _, result) ->
                result.first?.let { snapshot ->
                    if (snapshot.candles.isNotEmpty()) {
                        updatedCandles[code] = snapshot.candles
                        updatedQuality[code] = snapshot.quality
                    }
                }
            }
            val mergedCandles = updatedCandles.toMap()
            val mergedQuality = updatedQuality.toMap()
            multiTimeframeCandles = mergedCandles
            qualityByTimeframe = mergedQuality
            acceptedResults.firstOrNull { it.first == "M5" }?.third?.first?.let { snapshot ->
                if (snapshot.candles.isNotEmpty()) {
                    m5Candles = snapshot.candles
                    m5Quality = snapshot.quality
                }
            }
            val selectedResult = acceptedResults.firstOrNull { it.first == selectedTimeframe }
            if (selectedResult != null) {
                val snapshot = selectedResult.third.first
                if (snapshot != null && snapshot.candles.isNotEmpty()) {
                    refreshCoordinator.begin("chart:$selectedTimeframe")
                    chartCandles = snapshot.candles
                    chartQuality = snapshot.quality
                    chartError = null
                } else {
                    val cached = mergedCandles[selectedTimeframe]?.takeIf { it.isNotEmpty() }
                        ?: if (selectedTimeframe == "M5") m5Candles.takeIf { it.isNotEmpty() } else null
                    if (cached != null) {
                        chartCandles = cached
                        chartQuality = qualityByTimeframe[selectedTimeframe] ?: QuantDataPipeline.prepare(cached, selectedTimeframe).quality
                    }
                    chartError = selectedResult.third.second
                        ?: "No validated $selectedTimeframe candles are currently available."
                }
                chartLoading = false
            }
            val acceptedGenerations = candleGenerations.map { (code, generation) ->
                "candles:$code" to generation
            }.toMap()
            val analysis = withContext(Dispatchers.Default) {
                val analysisNow = Instant.now().epochSecond
                val consistency = SpotOhlcConsistencyPolicy.assess(
                    quote = quote,
                    candles = mergedCandles["M5"].orEmpty(),
                    timeframeCode = "M5",
                    session = MarketSessionPolicy.assess(analysisNow),
                    nowEpochSeconds = analysisNow
                )
                SignalQualificationEngine.evaluatePointInTime(
                    candlesByTimeframe = mergedCandles,
                    nowEpochSeconds = analysisNow,
                    executionProfile = executionProfile,
                    calendarEvents = newsEvents,
                    calendarFetchedAtEpochMillis = newsFetchedAtEpochMillis,
                    priceConsistency = consistency,
                    dataQualityByTimeframe = mergedQuality
                )
            }
            if (
                !refreshCoordinator.isLatest("multi-timeframe", groupGeneration) ||
                acceptedGenerations.any { (key, generation) ->
                    !refreshCoordinator.isLatest(key, generation)
                }
            ) return
            confluence = analysis.confluence
            qualifiedSignal = analysis.signal
            val failed = acceptedResults
                .filter { it.third.first == null || it.third.first?.candles?.isEmpty() == true }
                .map { it.first }
            multiTimeframeError = if (failed.isEmpty()) {
                null
            } else {
                val recoveryDetail = acceptedResults.firstNotNullOfOrNull { result ->
                    if (result.third.first == null || result.third.first?.candles?.isEmpty() == true) {
                        result.third.second
                    } else null
                }
                buildString {
                    append("Latest refresh unavailable for: ${failed.joinToString(", ")}.")
                    recoveryDetail?.let { append(" $it") }
                    append(" Previous candles are retained only as historical context and are still freshness-gated.")
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (refreshCoordinator.isLatest("multi-timeframe", groupGeneration)) {
                multiTimeframeError = error.message ?: "Unable to refresh multi-timeframe reference data."
                val selectedGeneration = candleGenerations[selectedTimeframe]
                if (
                    selectedGeneration != null &&
                    refreshCoordinator.isLatest("candles:$selectedTimeframe", selectedGeneration)
                ) {
                    chartLoading = false
                    chartError = multiTimeframeError
                }
                qualifiedSignal = SignalQualificationEngine.invalidateDirectionalSignal(
                    qualifiedSignal,
                    "The latest multi-timeframe refresh failed. The previous directional setup has been invalidated until all required reference candles are refreshed."
                )
            }
        } finally {
            if (refreshCoordinator.isLatest("multi-timeframe", groupGeneration)) {
                multiTimeframeLoading = false
            }
        }
    }
    suspend fun refreshNews() {
        // Manual and scheduled refreshes share one serialized lane. This prevents
        // an older request from racing a newer result or clearing its loading state.
        if (!newsRefreshMutex.tryLock()) return
        try {
            newsLoading = true
            try {
                val snapshot = withContext(Dispatchers.IO) { EconomicCalendarRepository.fetchSnapshot() }
                newsEvents = snapshot.events
                newsFetchedAtEpochMillis = snapshot.fetchedAtEpochMillis
                newsLastSuccessfulFetchedAtEpochMillis = snapshot.fetchedAtEpochMillis
                newsError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                newsError = error.message ?: "Economic calendar is unavailable."
                newsFetchedAtEpochMillis = null
            } finally {
                newsLoading = false
            }
        } finally {
            newsRefreshMutex.unlock()
        }
    }
    LaunchedEffect(executionProfile, multiTimeframeCandles, quote, newsEvents, newsFetchedAtEpochMillis, qualityByTimeframe, marketPollingEnabled) {
        val currentCandles = multiTimeframeCandles
        if (marketPollingEnabled && currentCandles.isNotEmpty()) {
            val analysisNow = Instant.now().epochSecond
            val analysis = withContext(Dispatchers.Default) {
                val consistency = SpotOhlcConsistencyPolicy.assess(
                    quote = quote,
                    candles = currentCandles["M5"].orEmpty(),
                    timeframeCode = "M5",
                    session = MarketSessionPolicy.assess(analysisNow),
                    nowEpochSeconds = analysisNow
                )
                SignalQualificationEngine.evaluatePointInTime(
                    candlesByTimeframe = currentCandles,
                    nowEpochSeconds = analysisNow,
                    executionProfile = executionProfile,
                    calendarEvents = newsEvents,
                    calendarFetchedAtEpochMillis = newsFetchedAtEpochMillis,
                    priceConsistency = consistency,
                    dataQualityByTimeframe = qualityByTimeframe
                )
            }
            confluence = analysis.confluence
            qualifiedSignal = analysis.signal
        }
    }
    val historicalReplayKey = remember(multiTimeframeCandles, executionProfile, m5RefreshBucket) {
        HistoricalReplayRefreshPolicy.createKey(
            candlesByTimeframe = multiTimeframeCandles,
            executionProfile = executionProfile,
            nowEpochSeconds = clockEpochSeconds
        )
    }
    LaunchedEffect(historicalReplayKey, marketPollingEnabled) {
        if (marketPollingEnabled) {
        historicalReplayLoading = true
        try {
            val validation = if (historicalReplayKey.candlesByTimeframe.isNotEmpty()) {
                withContext(Dispatchers.Default) {
                    SignalQualificationEngine.replayHistorical(
                        candlesByTimeframe = historicalReplayKey.candlesByTimeframe,
                        nowEpochSeconds = clockEpochSeconds,
                        maxEvaluationPoints = 36,
                        executionProfile = historicalReplayKey.executionProfile
                    )
                }
            } else {
                // Do not leave an old replay result visible after all candle data is lost.
                SignalQualificationEngine.replayHistorical(emptyMap())
            }
            historicalValidation = validation
        } finally {
            historicalReplayLoading = false
        }
        }
    }
    LaunchedEffect(executionProfile.newsFilterEnabled, selectedTab, marketPollingEnabled) {
        val calendarNeedsFreshness = executionProfile.newsFilterEnabled || selectedTab == "News"
        if (marketPollingEnabled && calendarNeedsFreshness) {
            if (CalendarFreshnessPolicy.shouldRefresh(newsFetchedAtEpochMillis, System.currentTimeMillis())) {
                refreshNews()
            }
            while (isActive && marketPollingEnabled) {
                delay(CalendarFreshnessPolicy.REFRESH_INTERVAL_MILLIS)
                if (marketPollingEnabled) refreshNews()
            }
        }
    }
    LaunchedEffect(
        executionProfile,
        multiTimeframeCandles,
        newsEvents,
        newsFetchedAtEpochMillis,
        quote,
        qualityByTimeframe,
        marketPollingEnabled
    ) {
        if (marketPollingEnabled && executionProfile.newsFilterEnabled && multiTimeframeCandles.isNotEmpty()) {
            while (isActive && marketPollingEnabled) {
                delay(CalendarFreshnessPolicy.SIGNAL_REEVALUATION_INTERVAL_MILLIS)
                val analysisNow = Instant.now().epochSecond
                val analysis = withContext(Dispatchers.Default) {
                    val consistency = SpotOhlcConsistencyPolicy.assess(
                        quote = quote,
                        candles = multiTimeframeCandles["M5"].orEmpty(),
                        timeframeCode = "M5",
                        session = MarketSessionPolicy.assess(analysisNow),
                        nowEpochSeconds = analysisNow
                    )
                    SignalQualificationEngine.evaluatePointInTime(
                        candlesByTimeframe = multiTimeframeCandles,
                        nowEpochSeconds = analysisNow,
                        executionProfile = executionProfile,
                        calendarEvents = newsEvents,
                        calendarFetchedAtEpochMillis = newsFetchedAtEpochMillis,
                        priceConsistency = consistency,
                        dataQualityByTimeframe = qualityByTimeframe
                    )
                }
                confluence = analysis.confluence
                qualifiedSignal = analysis.signal
            }
        }
    }
    LaunchedEffect(marketPollingEnabled) {
        if (marketPollingEnabled) {
        while (isActive && marketPollingEnabled) {
            val now = Instant.now().epochSecond
            clockEpochSeconds = now
            var freshSignal = SignalQualificationEngine.expireIfStale(qualifiedSignal, now)
            val liveIntegrity = LiveSignalIntegrityPolicy.assess(
                signal = freshSignal,
                quote = quote,
                qualityByTimeframe = qualityByTimeframe,
                confluence = confluence,
                nowEpochSeconds = now
            )
            if (liveIntegrity.status == LiveSignalIntegrityStatus.BLOCKED) {
                freshSignal = SignalQualificationEngine.invalidateDirectionalSignal(
                    freshSignal,
                    liveIntegrity.detail
                )
            }
            qualifiedSignal = freshSignal.copy(
                guardrails = freshSignal.guardrails.copy(
                    utcSessionLabel = ExecutionRiskEngine.utcSessionLabel(now)
                )
            )
            delay(5_000L)
        }
        }
    }
    LaunchedEffect(marketPollingEnabled) {
        if (marketPollingEnabled) {
            androidx.compose.runtime.withFrameNanos { }
            coroutineScope {
                launch { refreshQuote() }
                launch { refreshMultiTimeframe() }
            }
        }
    }
    val spotRefreshIntervalMillis = MarketFeedRecoveryPolicy.refreshIntervalMillis(
        feedKey = "spot",
        session = marketSession
    )
    LaunchedEffect(spotRefreshIntervalMillis, marketPollingEnabled) {
        if (marketPollingEnabled) {
            while (isActive && marketPollingEnabled) {
                val recoveryDelay = MarketFeedRecoveryPolicy.nextRefreshDelayMillis(
                    normalIntervalMillis = spotRefreshIntervalMillis,
                    circuitSnapshots = listOf(MarketDataRepository.circuitSnapshot("spot"))
                )
                delay(recoveryDelay)
                if (marketPollingEnabled) refreshQuote()
            }
        }
    }
    // The group refresh applies the currently selected interval when it finishes.
    // Keep D1 independent so group state transitions cannot restart its request.
    LaunchedEffect(selectedTimeframe, marketPollingEnabled) {
        if (marketPollingEnabled && selectedTimeframe == "D1") refreshChart("D1")
    }
    LaunchedEffect(selectedTab, marketPollingEnabled) {
        if (marketPollingEnabled &&
            (selectedTab == "Signals" || selectedTab == "Live Chart") &&
            multiTimeframeCandles.isEmpty() && !multiTimeframeLoading
        ) refreshMultiTimeframe()
    }
    val multiTimeframeFreshnessByCode = MarketFeedRecoveryPolicy.MULTI_TIMEFRAME_FEED_CODES
        .associateWith { code ->
            qualityByTimeframe[code]?.freshnessAt(clockEpochSeconds) ?: CandleFreshness.NO_DATA
        }
    val ordinaryRefreshMillis =
        MarketFeedRecoveryPolicy.multiTimeframeRefreshIntervalMillis(
            session = marketSession,
            freshnessByTimeframe = multiTimeframeFreshnessByCode
        )
    val multiTimeframeRefreshIntervalMillis = MarketFeedRecoveryPolicy.comparisonIntervalMillis(
        ordinaryRefreshMillis, marketSession, m5PriceConsistency
    )
    LaunchedEffect(multiTimeframeRefreshIntervalMillis, marketPollingEnabled) {
        if (marketPollingEnabled) {
            while (isActive && marketPollingEnabled) {
                val circuitSnapshots = MarketFeedRecoveryPolicy.MULTI_TIMEFRAME_FEED_CODES.map { code ->
                    MarketDataRepository.circuitSnapshot("candles:$code")
                }
                val recoveryDelay = MarketFeedRecoveryPolicy.nextRefreshDelayMillis(
                    normalIntervalMillis = multiTimeframeRefreshIntervalMillis,
                    circuitSnapshots = circuitSnapshots
                )
                delay(recoveryDelay)
                if (marketPollingEnabled) refreshMultiTimeframe()
            }
        }
    }
    // Read-only diagnostics snapshots refresh only while the existing Tools screen
    // is visible. This is a local state read and does not add network polling.
    LaunchedEffect(selectedTab, marketPollingEnabled, diagnosticFeedKeys) {
        if (selectedTab == "Tools" && marketPollingEnabled) {
            while (isActive && selectedTab == "Tools" && marketPollingEnabled) {
                val nowMillis = System.currentTimeMillis()
                feedCircuitSnapshots = diagnosticFeedKeys.associateWith {
                    MarketDataRepository.circuitSnapshot(it)
                }
                feedDiagnosticsSnapshots = diagnosticFeedKeys.associateWith {
                    FeedDiagnosticsRegistry.snapshot(it)
                }
                feedDiagnosticEvents = FeedDiagnosticsRegistry.recentEvents(8)
                feedDiagnosticsNowMillis = nowMillis
                delay(1_000L)
            }
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF040A0F), Background, Color(0xFF0A1B22))
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 7.dp)
        ) {
            GoldHeader(
                quote = quote,
                isLoading = quoteLoading,
                quoteFresh = quoteFresh,
                marketSession = marketSession
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(androidx.compose.runtime.key(selectedTab) { rememberScrollState() })
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (selectedTab) {
                    "Outlook" -> OutlookScreen(
                        quote = quote,
                        quoteError = quoteError,
                        quoteFresh = quoteFresh,
                        quoteAgeSeconds = quoteAgeSeconds,
                        candles = m5Candles,
                        quality = m5Quality,
                        marketSession = marketSession,
                        qualifiedSignal = visibleSignal,
                        confluence = confluence,
                        onRefresh = { scope.launch { refreshQuote(); refreshMultiTimeframe() } },
                        onSignals = { selectedTab = "Signals" }
                    )
                    "Signals" -> SignalsScreen(
                        quote = quote,
                        candles = chartCandles,
                        timeframe = selectedTimeframe,
                        dataQuality = chartQuality,
                        marketSession = marketSession,
                        onTimeframe = ::selectInterval,
                        journalEntries = journalEntries,
                        trackedSignalEntries = trackedSignalEntries,
                        confluence = confluence,
                        confluenceLoading = multiTimeframeLoading,
                        confluenceError = multiTimeframeError,
                        qualifiedSignal = visibleSignal,
                        historicalValidation = historicalValidation,
                        historicalReplayLoading = historicalReplayLoading,
                        onRefreshConfluence = { scope.launch { refreshMultiTimeframe() } }
                    )
                    "Live Chart" -> LiveChartScreen(
                        quote = quote,
                        quoteFresh = quoteFresh,
                        quoteError = quoteError,
                        candles = chartCandles,
                        timeframe = selectedTimeframe,
                        dataQuality = chartQuality,
                        marketSession = marketSession,
                        clockEpochSeconds = clockEpochSeconds,
                        priceConsistency = m5PriceConsistency,
                        isLoading = chartLoading,
                        error = chartError,
                        onTimeframe = ::selectInterval,
                        onRefresh = { scope.launch { refreshQuote(); refreshMultiTimeframe(); if (selectedTimeframe == "D1") refreshChart("D1", force = true) } },
                        confluence = confluence,
                        confluenceLoading = multiTimeframeLoading,
                        confluenceError = multiTimeframeError,
                        onRefreshConfluence = { scope.launch { refreshMultiTimeframe() } }
                    )
                    "Tools" -> ToolsScreen(
                        journalEntries = journalEntries,
                        journalRecoveryAvailable = journalRecoveryAvailable,
                        onJournalChanged = { journalEntries = it },
                        executionProfile = executionProfile,
                        onExecutionProfileChanged = { updated ->
                            executionProfile = updated
                            ExecutionCostProfileRepository.save(context, updated)
                        },
                        quote = quote,
                        qualityByTimeframe = qualityByTimeframe,
                        circuitSnapshots = feedCircuitSnapshots,
                        diagnosticsSnapshots = feedDiagnosticsSnapshots,
                        diagnosticEvents = feedDiagnosticEvents,
                        diagnosticsNowMillis = feedDiagnosticsNowMillis,
                        marketSession = marketSession,
                        isFeedRefreshing = quoteLoading || multiTimeframeLoading,
                        onRefreshFeeds = {
                            scope.launch {
                                refreshQuote()
                                refreshMultiTimeframe()
                            }
                        },
                        onOpenNews = { selectedTab = "News" }
                    )
                    "Stats" -> StatsScreen(journalEntries, trackedSignalEntries)
                    "News" -> NewsScreen(
                        events = newsEvents,
                        fetchedAtEpochMillis = newsLastSuccessfulFetchedAtEpochMillis,
                        nowEpochMillis = clockEpochSeconds * 1_000L,
                        isLoading = newsLoading,
                        error = newsError,
                        onRefresh = { scope.launch { refreshNews() } }
                    )
                }
                Text(
                    "GOLD AI  •  v${BuildConfig.VERSION_NAME}  •  BUILD ${BuildConfig.VERSION_CODE}  •  ANALYSIS ONLY  •  NO BROKER EXECUTION",
                    color = Muted,
                    fontSize = 8.sp,
                    letterSpacing = 0.45.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 8.dp)
                )
            }
            MainBottomNavigation(selectedTab) { selectedTab = it }
        }
    }
}

@Composable
private fun compactDisplay(): Boolean {
    val config = LocalConfiguration.current
    return config.screenWidthDp / config.fontScale < 375f || config.screenHeightDp < 500
}

@Composable
private fun GoldHeader(
    quote: SpotQuote?,
    isLoading: Boolean,
    quoteFresh: Boolean,
    marketSession: MarketSessionSnapshot
) {
    val compact = compactDisplay()
    val age = quote?.ageAt(Instant.now().epochSecond)
    Box(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Background, Color(0xFF032125), Background)))) {
        Image(painterResource(R.drawable.summit), null,
            Modifier.align(Alignment.BottomEnd).fillMaxWidth(.60f).height(49.dp), contentScale = ContentScale.FillBounds)
        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.shield), "Gold AI", Modifier.size(if (compact) 34.dp else 52.dp))
            Spacer(Modifier.width(6.dp))
            Spacer(Modifier.width(1.dp).height(42.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Gold, Color.Transparent))))
            Spacer(Modifier.width(7.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("GOLD AI", color = GoldBright, fontSize = if (compact) 16.sp else 21.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                if (!compact) Text("GOLD TRADING INTELLIGENCE", color = Muted, fontSize = 8.sp, letterSpacing = 0.65.sp)
                Text(
                    "v${BuildConfig.VERSION_NAME}  •  BUILD ${BuildConfig.VERSION_CODE}",
                    color = Gold,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("XAUUSD", color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
                Text(
                    quote?.let { "$" + price(it.priceUsdPerTroyOunce) } ?: "—",
                    color = White,
                    fontSize = if (compact) 14.sp else 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                StatusTag(if (marketSession.state == MarketSessionState.SESSION_POSSIBLY_OPEN) "POSSIBLY OPEN" else marketSession.state.label, false)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusTag(
                when {
                    quoteFresh -> "● QUOTE RECENT"
                    quote != null -> "● SPOT DELAYED"
                    isLoading -> "● SYNCING"
                    else -> "● SPOT OFFLINE"
                },
                quoteFresh
            )
            Text(
                if (quote != null) "Updated ${formatAge(age)} ago" else "Waiting for public spot reference",
                color = Muted,
                fontSize = 8.sp,
                modifier = Modifier.weight(1f).background(Background.copy(alpha = .72f), RoundedCornerShape(6.dp)).padding(3.dp)
            )
        }
        }
    }
}

@Composable
private fun MainNavItem(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = if (selected) Color(0xFF005654) else Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 1.2.dp else 0.6.dp,
            color = if (selected) Teal else Color.Transparent
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min=48.dp).background(Brush.verticalGradient(if (selected) listOf(Color(0xFF007C76),Panel,Color(0xFF004843)) else listOf(Color.Transparent,Color.Transparent))).padding(horizontal = 1.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = mainTabIcon(label),
                contentDescription = null,
                tint = if (selected) Teal else Muted,
                modifier = Modifier.size(21.dp)
            )
            Text(
                label,
                color = if (selected) White else Muted,
                fontSize = if (compactDisplay()) 9.sp else 10.sp,
                textAlign = TextAlign.Center,
                lineHeight = 12.sp,
                maxLines = 2,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MainBottomNavigation(selectedTab: String, onSelect: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF06131A),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Border.copy(alpha = 0.9f)),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MainTabs.forEach { tab ->
                MainNavItem(tab, selectedTab == tab, Modifier.weight(1f)) { onSelect(tab) }
            }
        }
    }
}

private fun mainTabIcon(label: String): ImageVector = when (label) {
    "Outlook" -> Icons.Outlined.Home
    "Signals" -> Icons.Outlined.ShowChart
    "Live Chart" -> Icons.Outlined.CandlestickChart
    "Tools" -> Icons.Outlined.Build
    "Stats" -> Icons.Outlined.BarChart
    else -> Icons.Outlined.Article
}

@Composable
private fun TabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick),
        shape = RoundedCornerShape(19.dp),
        color = if (selected) TealDark.copy(alpha = 0.58f) else PanelAlt.copy(alpha = 0.52f),
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 1.2.dp else 0.8.dp,
            color = if (selected) Teal else Border.copy(alpha = 0.9f)
        )
    ) {
        Text(
            label,
            color = if (selected) White else Muted,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun OutlookScreen(
    quote: SpotQuote?,
    quoteError: String?,
    quoteFresh: Boolean,
    quoteAgeSeconds: Long?,
    candles: List<PriceCandle>,
    quality: CandleDataQuality?,
    marketSession: MarketSessionSnapshot,
    qualifiedSignal: QualifiedSignalSnapshot,
    confluence: MultiTimeframeConfluenceSnapshot,
    onRefresh: () -> Unit,
    onSignals: () -> Unit
) {
    val now = Instant.now().epochSecond
    val completed = remember(candles, now / MarketTimeframe.M5.intervalSeconds) {
        candles.filter { it.timestampSeconds + MarketTimeframe.M5.intervalSeconds <= now }
    }
    val context = remember(completed) { PriceActionContextEngine.summarize(completed) }
    val lastCloseTime = completed.lastOrNull()?.timestampSeconds?.plus(MarketTimeframe.M5.intervalSeconds)
    val recentDay = remember(completed, lastCloseTime) {
        completed.filter { lastCloseTime != null && it.timestampSeconds >= lastCloseTime - 86_400L }
    }
    val freshness = quality?.freshnessAt(now) ?: CandleFreshness.NO_DATA
    val historicalWindow = freshness != CandleFreshness.RECENT ||
        marketSession.state != MarketSessionState.SESSION_POSSIBLY_OPEN
    val dayHigh = remember(recentDay) { recentDay.maxOfOrNull { it.high } }
    val dayLow = remember(recentDay) { recentDay.minOfOrNull { it.low } }
    val dayChange = remember(recentDay) {
        if (recentDay.size >= 2 && recentDay.first().open > 0.0) {
            ((recentDay.last().close - recentDay.first().open) / recentDay.first().open) * 100.0
        } else null
    }
    val consistency = SignalDecisionConsistencyPolicy.assess(qualifiedSignal, confluence)
    val displayedDecision = consistency.displaySide
    val signalColor = when (displayedDecision) {
        QualifiedSignalSide.BUY -> Teal
        QualifiedSignalSide.SELL -> Red
        QualifiedSignalSide.WAIT -> GoldBright
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CardSurface {
            Image(painterResource(R.drawable.bullion), null, Modifier.fillMaxWidth(.46f).height(140.dp).align(Alignment.TopEnd), contentScale = ContentScale.FillBounds)
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Column(Modifier.fillMaxWidth(.65f).heightIn(min = 117.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("XAUUSD (GOLD)", color = White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Text("GOLD / US DOLLAR  •  INDICATIVE SPOT", color = Muted, fontSize = 8.sp, letterSpacing = .5.sp)
                    Text(quote?.let { "$" + price(it.priceUsdPerTroyOunce) } ?: "—",
                        color = White, fontSize = if (compactDisplay()) 24.sp else 32.sp, fontWeight = FontWeight.Black, letterSpacing = (-.8).sp)
                    Text(dayChange?.let { percent(it) + String.format(Locale.US, "  (%+.2f)  •  M5", recentDay.last().close - recentDay.first().open) }
                        ?: (quoteError ?: "Waiting for verified candles"),
                        color = if ((dayChange ?: 0.0) >= 0.0) Teal else Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(if (quote == null && quoteError == null) "Awaiting spot quote" else if (quote == null) "Spot offline" else "Updated ${formatAge(quoteAgeSeconds)} ago", color = if (quoteFresh) Muted else Warning, fontSize = 9.sp)
                    Text(marketSession.state.label + if (historicalWindow) "  •  Historical M5" else "", color = Warning, fontSize = 8.sp)
                }
                HorizontalDivider(color = Border)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MiniMetric("M5 WINDOW HIGH", dayHigh?.let { price(it) } ?: "—", Modifier.weight(1f))
                    MiniMetric("M5 WINDOW LOW", dayLow?.let { price(it) } ?: "—", Modifier.weight(1f))
                    MiniMetric("SPREAD", "N/A", Modifier.weight(1f))
                }
            }
        }
        SectionHeading("Market Overview", "Live XAUUSD intelligence  •  public spot reference")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            InsightTile("HIGH (M5)", dayHigh?.let { price(it) } ?: "—", false, Modifier.weight(1f))
            InsightTile("LOW (M5)", dayLow?.let { price(it) } ?: "—", false, Modifier.weight(1f))
            InsightTile("SPREAD", "N/A", false, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            InsightTile("TREND", context?.trend?.uppercase() ?: "WAITING", context?.trend == "Bullish", Modifier.weight(1f))
            InsightTile("MOMENTUM", context?.momentum?.uppercase() ?: "WAITING", context?.momentum == "Strong", Modifier.weight(1f))
            InsightTile("VOLATILITY", context?.volatility?.uppercase() ?: "WAITING", context?.volatility == "High", Modifier.weight(1f))
        }
        GoldButton("↻  REFRESH GOLD MARKET", onRefresh)
                Text(
                    "M5 range: up to 24 hours ending at the last completed bar; it may be historical or incomplete. Public spot is separate from a Market4You bid/ask quote.",
                    color = Muted,
                    fontSize = 9.sp,
                    lineHeight = 13.sp
                )
        CardSurface {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CURRENT SIGNAL", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    StatusTag("ANALYSIS ONLY", false)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = signalColor.copy(alpha = 0.13f),
                        shape = RoundedCornerShape(13.dp),
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, signalColor)
                    ) {
                        Text(displayedDecision.label, color = signalColor, fontSize = 25.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 17.dp, vertical = 7.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("RULE EVIDENCE SCORE", color = Muted, fontSize = 8.sp)
                        Text("${qualifiedSignal.scorePercent}/100", color = White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Box(Modifier.fillMaxWidth().height(6.dp).background(Border, RoundedCornerShape(8.dp))) {
                            Box(Modifier.fillMaxWidth(qualifiedSignal.scorePercent.coerceIn(0, 100) / 100f).height(6.dp).background(signalColor, RoundedCornerShape(8.dp)))
                        }
                    }
                }
                Text(if (consistency.isConsistent) qualifiedSignal.reason else consistency.detail, color = White, fontSize = 8.sp)
                Text("The score measures rule-based evidence, not win probability. Gold AI is analysis and paper research only.", color = Muted, fontSize = 8.sp)
                GoldButton("VIEW SIGNAL ANALYSIS  →", onSignals)
            }
        }
        DataQualityCard(quality, marketSession)
    }
}

@Composable
private fun MarketSparkline(candles: List<PriceCandle>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(Color(0xFF07151C), RoundedCornerShape(12.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp)
    ) {
        val visible = candles.takeLast(36)
        if (visible.size < 2) return@Canvas
        val minValue = visible.minOf { it.low }
        val maxValue = visible.maxOf { it.high }
        val range = (maxValue - minValue).coerceAtLeast(0.01)
        val step = size.width / (visible.size - 1)
        fun y(value: Double): Float = size.height - (((value - minValue) / range).toFloat() * size.height)
        for (i in 0..2) {
            val gridY = size.height * i / 2f
            drawLine(Border.copy(alpha = 0.55f), Offset(0f, gridY), Offset(size.width, gridY), 0.8f)
        }
        for (i in 1 until visible.size) {
            val previous = visible[i - 1].close
            val current = visible[i].close
            drawLine(
                if (current >= previous) Teal else GoldBright,
                Offset(step * (i - 1), y(previous)),
                Offset(step * i, y(current)),
                2.2f
            )
        }
    }
}

@Composable
private fun SignalsScreen(
    quote: SpotQuote?,
    candles: List<PriceCandle>,
    timeframe: String,
    dataQuality: CandleDataQuality?,
    marketSession: MarketSessionSnapshot,
    onTimeframe: (String) -> Unit,
    journalEntries: List<PaperTrade>,
    trackedSignalEntries: List<TrackedSignalRecord>,
    confluence: MultiTimeframeConfluenceSnapshot,
    confluenceLoading: Boolean,
    confluenceError: String?,
    qualifiedSignal: QualifiedSignalSnapshot,
    historicalValidation: HistoricalValidationSnapshot,
    historicalReplayLoading: Boolean,
    onRefreshConfluence: () -> Unit
) {
    val context = remember(candles) { PriceActionContextEngine.summarize(candles) }
    val structure = remember(candles, timeframe) {
        MarketStructureEngine.analyze(candles, timeframe)
    }
    val zones = remember(candles, timeframe) {
        PriceZoneEngine.analyze(candles, timeframe)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QualifiedSignalCard(qualifiedSignal, quote, confluence, confluenceLoading)
        SignalOutcomeTrackerCard(trackedSignalEntries)
        val signalDiagnostics = remember(qualifiedSignal, confluence) {
            SignalDiagnosticsEngine.build(qualifiedSignal, confluence)
        }
        SignalDecisionTraceCard(signalDiagnostics)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Timeframes.forEach { TabPill(it, timeframe == it) { onTimeframe(it) } }
        }
        HistoricalValidationCard(historicalValidation, historicalReplayLoading)
        CardSurface {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SELECTED CHART CONTEXT", color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Text("$timeframe chart • Signal qualification always uses completed M5 candles. Selected OHLC data: ${dataQuality?.freshnessAt(Instant.now().epochSecond)?.name?.replace("_", " ") ?: "UNKNOWN"}.", color = Muted, fontSize = 8.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MiniMetric("TREND", context?.trend ?: "—", Modifier.weight(1f))
                    MiniMetric("MOMENTUM", context?.momentum ?: "—", Modifier.weight(1f))
                    MiniMetric("VOLATILITY", context?.volatility ?: "—", Modifier.weight(1f))
                }
            }
        }
        MultiTimeframeConfluenceCard(confluence, confluenceLoading, confluenceError, onRefreshConfluence)
        DataQualityCard(dataQuality, marketSession)
        MarketStructureCard(structure, dataQuality)
        PriceZonesCard(zones, dataQuality)
        SectionHeading("Paper Journal History", "Manual paper setups • separate from automatic signal tracking")
        if (journalEntries.isEmpty()) {
            EmptyState("No paper trades recorded", "Use Tools → Trade Journal to record a paper setup. No sample signals or fake win-rate figures are displayed.")
        } else {
            journalEntries.take(8).forEach { TradeRow(it, onOutcome = null) }
        }
    }
}

@Composable
private fun SignalOutcomeTrackerCard(records: List<TrackedSignalRecord>) {
    val pending = records.count { it.outcome == TrackedSignalOutcome.PENDING }
    val wins = records.count { it.outcome == TrackedSignalOutcome.WIN }
    val losses = records.count { it.outcome == TrackedSignalOutcome.LOSS }
    val expired = records.count { it.outcome == TrackedSignalOutcome.EXPIRED }
    val ambiguous = records.count { it.outcome == TrackedSignalOutcome.AMBIGUOUS }
    val dataGaps = records.count { it.outcome == TrackedSignalOutcome.DATA_GAP }
    val resolved = wins + losses
    val observedRate = if (resolved >= 30) wins.toDouble() / resolved.toDouble() * 100.0 else null
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("SIGNAL OUTCOME TRACKER", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("Automatic qualified M5 records • public OHLC reference only", color = Muted, fontSize = 8.sp)
                }
                StatusTag("AUTO / PAPER", false)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniMetric("PENDING", pending.toString(), Modifier.weight(1f))
                MiniMetric("WINS", wins.toString(), Modifier.weight(1f))
                MiniMetric("LOSSES", losses.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniMetric("EXPIRED", expired.toString(), Modifier.weight(1f))
                MiniMetric("AMBIGUOUS", ambiguous.toString(), Modifier.weight(1f))
                MiniMetric("DATA GAP", dataGaps.toString(), Modifier.weight(1f))
            }
            if (records.isEmpty()) {
                Text("No qualified M5 signals have been captured yet. WAIT decisions are not recorded.", color = Muted, fontSize = 9.sp)
            } else {
                records.take(4).forEach { record ->
                    HorizontalDivider(color = Border)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${record.side.label} • M5 • ${record.scorePercent}/100", color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            StatusTag(record.outcome.name.replace('_', ' '), record.outcome == TrackedSignalOutcome.WIN)
                        }
                        Text(
                            "Entry ${String.format(Locale.US, "%.2f", record.entryPrice)}  •  SL ${String.format(Locale.US, "%.2f", record.stopLoss)}  •  TP ${String.format(Locale.US, "%.2f", record.takeProfit)}",
                            color = Muted,
                            fontSize = 8.sp
                        )
                        Text(
                            "Decision ${formatDate(record.decisionTimeEpochSeconds * 1_000L)}  •  ${record.barsHeld}/${SignalOutcomePolicy.FORWARD_HORIZON_BARS} bars",
                            color = Muted,
                            fontSize = 8.sp
                        )
                        Text(record.detail, color = Muted, fontSize = 8.sp)
                    }
                }
                if (records.size > 4) Text("Showing the latest 4 of ${records.size} saved signals.", color = Muted, fontSize = 8.sp)
            }
            Text(
                observedRate?.let { "Observed hit rate ${String.format(Locale.US, "%.1f", it)}% across $resolved resolved WIN/LOSS records. Descriptive history only." }
                    ?: "Win rate hidden until 30 resolved WIN/LOSS outcomes. Ambiguous, expired and data-gap records are excluded.",
                color = GoldBright,
                fontSize = 8.sp
            )
            Text("This tracker evaluates reference candles, not broker fills or executed trades. It does not change BUY / SELL / WAIT qualification.", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun SignalDecisionTraceCard(snapshot: SignalDiagnosticsSnapshot) {
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("DIAGNOSTICS & SAFEGUARDS", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("Rule-by-rule explanation • no probability claims", color = Muted, fontSize = 8.sp)
                }
                StatusTag(snapshot.decisionSide.label, snapshot.decisionSide != QualifiedSignalSide.WAIT)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetric("FINAL DECISION", snapshot.decisionSide.label, Modifier.weight(1f))
                MiniMetric("DIRECTION CANDIDATE", snapshot.candidateLabel, Modifier.weight(1f))
                MiniMetric("SCORE", "${snapshot.scorePercent}/100", Modifier.weight(1f))
            }
            Text("PRIMARY DECISION REASON", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            Text(snapshot.primaryReason, color = White, fontSize = 9.sp)
            Text("QUALIFICATION CHECKLIST", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            snapshot.checks.forEach { check ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(check.title, color = White, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(check.status.name.replace("_", " "), color = diagnosticStatusColor(check.status), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(check.detail, color = Muted, fontSize = 8.sp)
                }
            }
            HorizontalDivider(color = Border)
            Text("TIMEFRAME EVIDENCE TRACE", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            snapshot.timeframes.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${row.timeframe}  •  ${row.role}", color = White, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(row.traceStatus.name.replace("_", " "), color = diagnosticStatusColor(row.traceStatus), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Bias ${row.direction.label} • Structure ${row.structureBias.label} • Data ${row.freshness.name.replace("_", " ")} • ${row.confirmedCandleCount} confirmed candles",
                        color = Muted,
                        fontSize = 8.sp
                    )
                    Text(
                        "Trend: ${row.priceActionTrend} • ${row.latestEventLabel} • Zones B${row.activeBullishZones}/S${row.activeBearishZones} • ${row.latestSweepLabel}",
                        color = Muted,
                        fontSize = 8.sp
                    )
                }
            }
            HorizontalDivider(color = Border)
            Text("SCORING EVIDENCE BREAKDOWN", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            snapshot.evidence.forEach { evidence ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(evidence.name, color = White, fontSize = 8.sp, modifier = Modifier.weight(1f))
                    Text("${evidence.points}/${evidence.maximumPoints}", color = if (evidence.points > 0) Teal else Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
                Text(evidence.evidence, color = Muted, fontSize = 8.sp)
            }
            Text("DECISION CANDLE: ${snapshot.decisionTimeLabel}", color = Muted, fontSize = 8.sp)
            Text(snapshot.warning, color = Warning, fontSize = 8.sp)
        }
    }
}

private fun diagnosticStatusColor(status: SignalDiagnosticStatus): Color = when (status) {
    SignalDiagnosticStatus.PASS -> Teal
    SignalDiagnosticStatus.BLOCKED -> Red
    SignalDiagnosticStatus.REVIEW -> Warning
    SignalDiagnosticStatus.INFO -> Muted
    SignalDiagnosticStatus.UNAVAILABLE -> Warning
}

@Composable
private fun LiveChartScreen(
    quote: SpotQuote?,
    quoteFresh: Boolean,
    quoteError: String?,
    candles: List<PriceCandle>,
    timeframe: String,
    dataQuality: CandleDataQuality?,
    marketSession: MarketSessionSnapshot,
    clockEpochSeconds: Long,
    priceConsistency: SpotOhlcConsistencySnapshot,
    isLoading: Boolean,
    error: String?,
    onTimeframe: (String) -> Unit,
    onRefresh: () -> Unit,
    confluence: MultiTimeframeConfluenceSnapshot,
    confluenceLoading: Boolean,
    confluenceError: String?,
    onRefreshConfluence: () -> Unit
) {
    val zones = remember(candles, timeframe) { PriceZoneEngine.analyze(candles, timeframe) }
    val structure = remember(candles, timeframe) { MarketStructureEngine.analyze(candles, timeframe) }
    val context = remember(candles) { PriceActionContextEngine.summarize(candles) }
    val candleHigh = remember(candles) { candles.maxOfOrNull { it.high } }
    val candleLow = remember(candles) { candles.minOfOrNull { it.low } }
    val chartPrice = quote?.priceUsdPerTroyOunce ?: candles.lastOrNull()?.close
    val candleFreshness = dataQuality?.freshnessAt(clockEpochSeconds) ?: CandleFreshness.NO_DATA
    val overlaysTrusted = zones.isReady && SignalEvidencePolicy.zoneFreshness(dataQuality, timeframe, clockEpochSeconds) == CandleFreshness.RECENT
    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {

        CardSurface {
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("XAUUSD (GOLD)", color = White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Gold / US Dollar  •  Public spot reference", color = Muted, fontSize = 8.sp)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(chartPrice?.let { "$" + price(it) } ?: "—", color = White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Text(
                            context?.let { percent(it.changePercent) } ?: if (quoteFresh) "SPOT QUOTE" else "CHECK DATA",
                            color = if ((context?.changePercent ?: 0.0) >= 0.0) Teal else Red,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Spot age ${formatAge(quote?.ageAt(clockEpochSeconds))}", color = if (quoteFresh) Teal else Warning, fontSize = 8.sp)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Timeframes.forEach { code ->
                        TabPill(code, timeframe == code) { onTimeframe(code) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("$timeframe  •  PRICE CHART", color = GoldBright, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text("FVG / order-block overlays appear only on trusted recent data", color = Muted, fontSize = 8.sp)
                    }
                    StatusTag(candleFreshness.name.replace("_", " "), candleFreshness == CandleFreshness.RECENT)
                    TextButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, "Refresh chart", tint = GoldBright) }
                }
                when {
                    candles.isNotEmpty() -> InteractiveChart(candles, timeframe, zones.activeZones,
                        structure.events, overlaysTrusted && structure.isReady, candleFreshness)
                    isLoading -> ChartPlaceholder("Loading $timeframe candles…", loading = true)
                    else -> ChartPlaceholder(error ?: "CHART DATA UNAVAILABLE")
                }
                if (candles.isNotEmpty() && !overlaysTrusted) {
                    Text(
                        "Overlays hidden until recent, complete OHLC data and zone checks are available.",
                        color = Warning,
                        fontSize = 8.sp
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MiniMetric("FEED HIGH", candleHigh?.let { price(it) } ?: "—", Modifier.weight(1f))
                    MiniMetric("FEED LOW", candleLow?.let { price(it) } ?: "—", Modifier.weight(1f))
                    MiniMetric("FEED BARS", candles.size.toString(), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(Modifier.size(7.dp), color = Teal, shape = CircleShape) {}
                        Text("FVG BAND", color = Muted, fontSize = 8.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(Modifier.size(7.dp), color = GoldBright, shape = CircleShape) {}
                        Text("ORDER BLOCK", color = Muted, fontSize = 8.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("OHLC ONLY", color = Muted, fontSize = 8.sp)
                }
                Text("Source: XAUS public chart API. Some intervals may be proxy-based or delayed; this is not a broker execution chart.", color = Muted, fontSize = 8.sp)
            }
        }
        SpotOhlcConsistencyCard(priceConsistency, onRefresh)
        SectionHeading("Chart Analysis", "XAUUSD  •  ${timeframe}  •  ${candleFreshness.name.replace("_", " ")}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            InsightTile("TREND", context?.trend?.uppercase() ?: "—", context?.trend == "Bullish", Modifier.weight(1f))
            InsightTile("MOMENTUM", context?.momentum?.uppercase() ?: "—", context?.momentum == "Strong", Modifier.weight(1f))
            InsightTile("VOLATILITY", context?.volatility?.uppercase() ?: "—", false, Modifier.weight(1f))
        }
        MarketFeedIntegrityCard(
            quote,
            dataQuality,
            marketSession,
            clockEpochSeconds,
            listOf(error, confluenceError, quoteError)
                .firstOrNull { it?.contains("temporarily paused", ignoreCase = true) == true }
                ?: error ?: confluenceError ?: quoteError
        )
        MultiTimeframeConfluenceCard(confluence, confluenceLoading, confluenceError, onRefreshConfluence)
        DataQualityCard(dataQuality, marketSession)
        MarketStructureCard(structure, dataQuality)
        PriceZonesCard(zones, dataQuality)
    }
}

@Composable
private fun QualifiedSignalCard(
    snapshot: QualifiedSignalSnapshot,
    quote: SpotQuote?,
    confluence: MultiTimeframeConfluenceSnapshot,
    isLoading: Boolean
) {
    val consistency = SignalDecisionConsistencyPolicy.assess(snapshot, confluence)
    val displayedDecision = consistency.displaySide
    val signalColor = when (displayedDecision) {
        QualifiedSignalSide.BUY -> Teal
        QualifiedSignalSide.SELL -> Red
        QualifiedSignalSide.WAIT -> GoldBright
    }
    val asOf = snapshot.asOfEpochSeconds?.let {
        DateTimeFormatter.ofPattern("dd MMM, HH:mm:ss", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(it))
    } ?: "Not available"
    CardSurface {
        val compact = compactDisplay()
        if (!compact) Image(painterResource(R.drawable.bullion), null, Modifier.align(Alignment.TopEnd).fillMaxWidth(.32f).height(109.dp), contentScale = ContentScale.FillBounds)
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(if (compact) 1f else .77f), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("CURRENT SIGNAL", color = White, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 0.5.sp)
                    Text("XAUUSD  •  COMPLETED M5 ANALYSIS", color = Muted, fontSize = 8.sp, letterSpacing = 0.7.sp)
                }
                StatusTag(
                    when {
                        isLoading -> "ANALYSING"
                        displayedDecision != QualifiedSignalSide.WAIT -> "QUALIFIED"
                        else -> "WAIT"
                    },
                    displayedDecision != QualifiedSignalSide.WAIT && !isLoading
                )
            }
            Row(Modifier.fillMaxWidth(if (compact) 1f else .77f), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = signalColor.copy(alpha = 0.13f),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.4.dp, signalColor)
                ) {
                    Text(
                        displayedDecision.label,
                        color = signalColor,
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                    )
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("RULE SCORE", color = Muted, fontSize = 8.sp)
                    Text("${snapshot.scorePercent}/100", color = White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(10) { index ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .background(
                                        if (snapshot.scorePercent >= (index + 1) * 10) signalColor else Border,
                                        RoundedCornerShape(4.dp)
                                    )
                            )
                        }
                    }
                }
            }
            Text("7 evidence groups • rule points only", color = Muted, fontSize = 9.sp)
            if (displayedDecision == QualifiedSignalSide.WAIT && snapshot.scorePercent > 0) {
                Text("WAIT • Evidence points alone cannot qualify a signal.", color = Warning, fontSize = 10.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                InsightTile("TREND", confluence.actionableBias.label.uppercase(), confluence.actionableBias == ConfluenceBias.BULLISH, Modifier.weight(1f))
                InsightTile("ALIGNMENT", confluence.hierarchy.alignmentStatus.name, confluence.hierarchy.isFullyAligned, Modifier.weight(1f))
            }
            Text("MULTI-TIMEFRAME ALIGNMENT", color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                confluence.rows.forEach { frame ->
                    val direction = frame.direction.takeIf { frame.isReady && frame.dataFreshness == CandleFreshness.RECENT && frame.latestCompletedAnomaly == null }
                    val tint = when(direction) {
                        ConfluenceBias.BULLISH -> Teal
                        ConfluenceBias.BEARISH -> Red
                        else -> Muted
                    }
                    Column(Modifier.weight(1f).border(1.dp, tint.copy(alpha=.55f), RoundedCornerShape(8.dp)).padding(vertical=4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(frame.timeframe, color = White, fontSize = 9.sp)
                        Text(when(direction) { ConfluenceBias.BULLISH -> "↑"; ConfluenceBias.BEARISH -> "↓"; ConfluenceBias.NEUTRAL -> "–"; null -> "?" }, color=tint, fontSize=15.sp)
                    }
                }
            }
            Text("ANALYSIS SUMMARY", color = GoldBright, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(if (consistency.isConsistent) snapshot.reason else consistency.detail, color = White, fontSize = 9.sp, fontWeight = FontWeight.Medium)
            HorizontalDivider(color = Border)
            Text("RISK PLAN  •  ANALYSIS GUIDANCE ONLY", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniMetric("ENTRY", if (displayedDecision == QualifiedSignalSide.WAIT) "—" else snapshot.entryPrice?.let { price(it) } ?: "—", Modifier.weight(1f))
                MiniMetric("INVALIDATION", if (displayedDecision == QualifiedSignalSide.WAIT) "—" else snapshot.stopLoss?.let { price(it) } ?: "—", Modifier.weight(1f))
                MiniMetric("TARGET", if (displayedDecision == QualifiedSignalSide.WAIT) "—" else snapshot.takeProfit?.let { price(it) } ?: "—", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("REFERENCE", quote?.let { price(it.priceUsdPerTroyOunce) } ?: "—", Modifier.weight(1f))
                MiniMetric("R:R", if (displayedDecision == QualifiedSignalSide.WAIT) "—" else snapshot.riskReward?.let { String.format(Locale.US, "%.2f:1", it) } ?: "—", Modifier.weight(1f))
            }
            Text("Decision candle closed: $asOf", color = Muted, fontSize = 8.sp)
            Text("Analysis only. Not a trading recommendation or guarantee. No broker orders are sent.", color = Muted, fontSize = 8.sp)
            HorizontalDivider(color = Border)
            Text("SIGNAL GUARDRAILS", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("H4 / H1 MACRO", snapshot.guardrails.macroAlignment.name.replace("_", " "), Modifier.weight(1f))
                MiniMetric("M30 / M15", "${snapshot.guardrails.midTimeframeConfirmations}/2", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric(
                    "RANGE EXPANSION",
                    snapshot.guardrails.volatilityExpansionRatio?.let { String.format(Locale.US, "%.2fx", it) } ?: "N/A",
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "ENTRY EXTENSION",
                    when {
                        snapshot.guardrails.entryOverextended -> "BLOCKED"
                        snapshot.guardrails.entryExtensionDistance == null -> "N/A"
                        else -> "WITHIN LIMIT"
                    },
                    Modifier.weight(1f)
                )
            }
            Text("QUANTITATIVE MARKET REGIME", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric(
                    "REGIME",
                    snapshot.guardrails.marketRegime.regime.name.replace("_", " "),
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "EFFICIENCY",
                    snapshot.guardrails.marketRegime.efficiencyRatio?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                    Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric(
                    "RANGE RATIO",
                    snapshot.guardrails.marketRegime.volatilityRatio?.let { String.format(Locale.US, "%.2fx", it) } ?: "—",
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "PERSISTENCE",
                    snapshot.guardrails.marketRegime.directionalPersistence?.let { String.format(Locale.US, "%.0f%%", it * 100.0) } ?: "—",
                    Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("REGIME BIAS", snapshot.guardrails.marketRegime.bias.label.uppercase(), Modifier.weight(1f))
                MiniMetric(
                    "BODY DOMINANCE",
                    snapshot.guardrails.marketRegime.bodyDominance?.let { String.format(Locale.US, "%.0f%%", it * 100.0) } ?: "—",
                    Modifier.weight(1f)
                )
                MiniMetric("SAMPLE", snapshot.guardrails.marketRegime.sampleSize.toString(), Modifier.weight(1f))
            }
            Text(snapshot.guardrails.marketRegime.reason, color = Muted, fontSize = 8.sp)
            Text("EXECUTION & NEWS GUARDRAILS", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric(
                    "COST FILTER",
                    snapshot.guardrails.executionCostStatus.name.replace("_", " "),
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "NET R:R",
                    snapshot.guardrails.netRiskReward?.let { String.format(Locale.US, "%.2f:1", it) } ?: "—",
                    Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric(
                    "USD NEWS",
                    snapshot.guardrails.newsRiskStatus.name.replace("_", " "),
                    Modifier.weight(1f)
                )
                MiniMetric("UTC SESSION", snapshot.guardrails.utcSessionLabel, Modifier.weight(1f))
            }
            snapshot.guardrails.estimatedRoundTripCostUsd?.let {
                Text("Estimated round-trip spread/slippage: ${String.format(Locale.US, "$%.2f", it)} per oz.", color = Muted, fontSize = 8.sp)
            }
            snapshot.guardrails.newsEventTitle?.let { eventTitle ->
                Text(
                    "High-impact USD event: $eventTitle (${snapshot.guardrails.newsMinutesFromEvent ?: 0L} min from event).",
                    color = Warning,
                    fontSize = 8.sp
                )
            }
            Text("Cost inputs are manual estimates, not live broker quotes. UTC session windows are approximate. Calendar blackout is 15 minutes before/after high-impact USD events.", color = Muted, fontSize = 8.sp)
            HorizontalDivider(color = Border)
            Text("SCORING EVIDENCE", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
            snapshot.components.forEach { component ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(component.name, color = White, fontSize = 8.sp, modifier = Modifier.weight(1f))
                    Text("${component.points}/${component.maximumPoints}", color = signalColor, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
                Text(component.evidence, color = Muted, fontSize = 8.sp)
            }
            Text(snapshot.warning, color = Warning, fontSize = 8.sp)
            Text("The score measures rule-based evidence only. It is not a probability of winning or a guarantee of future performance.", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun HistoricalValidationCard(
    snapshot: HistoricalValidationSnapshot,
    isLoading: Boolean
) {
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("HISTORICAL VALIDATION", color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    Text("Rolling out-of-sample M5 replay", color = Muted, fontSize = 8.sp)
                }
                StatusTag(
                    when {
                        isLoading -> "UPDATING"
                        snapshot.isReady -> "REPLAYED"
                        else -> "INSUFFICIENT"
                    },
                    snapshot.isReady && snapshot.resolvedTrades >= 30
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetric("TEST POINTS", snapshot.evaluationPoints.toString(), Modifier.weight(1f))
                MiniMetric("QUALIFIED", snapshot.qualifiedSignals.toString(), Modifier.weight(1f))
                MiniMetric("RESOLVED", snapshot.resolvedTrades.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetric("WINS", snapshot.wins.toString(), Modifier.weight(1f))
                MiniMetric("LOSSES", snapshot.losses.toString(), Modifier.weight(1f))
                MiniMetric("EXPIRED / AMBIG / GAP", "${snapshot.expired} / ${snapshot.ambiguous} / ${snapshot.dataGaps}", Modifier.weight(1f))
            }
            if (snapshot.sourceCandlesReceived > 0) {
                Text(
                    "M5 INPUT AUDIT • ${snapshot.sourceCandlesReceived} received • ${snapshot.rejectedSourceCandles} rejected • ${snapshot.duplicateSourceCandles} duplicates • ${snapshot.potentialMissingIntervals} potential gaps",
                    color = Muted,
                    fontSize = 8.sp
                )
            }
            if (snapshot.regimeStatistics.isNotEmpty()) {
                HorizontalDivider(color = Border)
                Text("REGIME REPLAY BREAKDOWN", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 8.sp)
                snapshot.regimeStatistics.take(6).forEach { stats ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stats.regime.name.replace("_", " "), color = White, fontSize = 8.sp, modifier = Modifier.weight(1f))
                        Text(
                            "${stats.evaluations} checks • ${stats.qualifiedSignals} qualified • ${stats.wins}W / ${stats.losses}L • ${stats.dataGaps} gaps",
                            color = Muted,
                            fontSize = 8.sp
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("HISTORICAL HIT RATE", color = Muted, fontSize = 8.sp, modifier = Modifier.weight(1f))
                Text(
                    snapshot.winRatePercent?.let { "${it}%" } ?: "WITHHELD",
                    color = if (snapshot.winRatePercent != null) Teal else GoldBright,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(snapshot.message, color = White, fontSize = 8.sp)
            Text(snapshot.warning, color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun MultiTimeframeConfluenceCard(
    snapshot: MultiTimeframeConfluenceSnapshot,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit
) {
    val hierarchyStatus = snapshot.hierarchy.alignmentStatus
    val hierarchyConfirmed = hierarchyStatus == MultiTimeframeAlignmentStatus.CONFIRMED
    val hierarchyColor = when (hierarchyStatus) {
        MultiTimeframeAlignmentStatus.CONFIRMED -> Teal
        MultiTimeframeAlignmentStatus.CONFLICTED -> Red
        MultiTimeframeAlignmentStatus.UNCONFIRMED -> Warning
        MultiTimeframeAlignmentStatus.UNAVAILABLE -> Muted
    }
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("MULTI-TIMEFRAME CONFLUENCE", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("H4/H1 macro → M30/M15 confirmation → M5 setup • M1 optional", color = Muted, fontSize = 7.sp)
                }
                StatusTag(
                    when {
                        hierarchyStatus == MultiTimeframeAlignmentStatus.CONFLICTED -> "CONFLICT"
                        hierarchyConfirmed -> "ALIGNED"
                        hierarchyStatus == MultiTimeframeAlignmentStatus.UNCONFIRMED -> "UNCONFIRMED"
                        snapshot.isReady -> "DELAYED"
                        isLoading -> "LOADING"
                        else -> "PARTIAL"
                    },
                    hierarchyConfirmed
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("ACTIONABLE BIAS", snapshot.actionableBias.label.uppercase(), Modifier.weight(1f))
                MiniMetric("AGREEMENT", if (snapshot.isReady) "${snapshot.agreementPercent}%" else "—", Modifier.weight(1f))
                MiniMetric("CORE READY", "${snapshot.readyRequiredTimeframeCount}/5", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("MACRO", snapshot.hierarchy.macroBias.label.uppercase(), Modifier.weight(1f))
                MiniMetric("CONFIRM", snapshot.hierarchy.confirmationBias.label.uppercase(), Modifier.weight(1f))
                MiniMetric("SETUP", snapshot.hierarchy.setupBias.label.uppercase(), Modifier.weight(1f))
            }
            Text(snapshot.hierarchy.detail, color = hierarchyColor, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
            if (snapshot.message != snapshot.hierarchy.detail) {
                Text(snapshot.message, color = White, fontSize = 8.sp, fontWeight = FontWeight.Medium)
            }
            if (!hierarchyConfirmed) {
                Text(
                    "Weighted context: ${snapshot.bias.label} (non-actionable). All five core timeframes must align before a BUY or SELL can qualify.",
                    color = Warning,
                    fontSize = 8.sp
                )
            }
            if (snapshot.hierarchy.conflictTypes.isNotEmpty()) {
                Text(
                    "CONFLICT EVIDENCE  •  ${snapshot.hierarchy.conflictTypes.joinToString(" / ") { it.label }}",
                    color = Red,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(color = Border)
            snapshot.rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${row.timeframe}  •  ${row.role}", color = White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Structure ${row.structureBias.label}  •  OHLC ${row.priceActionTrend}  •  FVG/OB ${row.activeBullishZones}/${row.activeBearishZones}",
                            color = Muted,
                            fontSize = 7.sp
                        )
                        Text(
                            "${row.latestEventLabel}  •  ${row.latestSweepLabel}  •  ${row.dataFreshness.name}",
                            color = Muted.copy(alpha = 0.82f),
                            fontSize = 7.sp
                        )
                    }
                    StatusTag(
                        if (!row.isReady) "WAITING" else row.direction.label.uppercase(),
                        row.isReady && row.direction == ConfluenceBias.BULLISH
                    )
                }
            }
            if (error != null) Text(error, color = Warning, fontSize = 8.sp)
            Text(snapshot.warning, color = Muted, fontSize = 7.sp)
            TextButton(onClick = onRefresh, modifier = Modifier.align(Alignment.End)) {
                Text(if (isLoading) "REFRESHING…" else "↻ REFRESH TIMEFRAMES", color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MarketStructureCard(snapshot: MarketStructureSnapshot, dataQuality: CandleDataQuality?) {
    val candleFreshness = dataQuality?.freshnessAt(Instant.now().epochSecond) ?: CandleFreshness.NO_DATA
    val contextStatus = when (candleFreshness) {
        CandleFreshness.RECENT -> snapshot.bias.label.uppercase()
        CandleFreshness.DELAYED -> "DELAYED CONTEXT"
        CandleFreshness.STALE -> "STALE CONTEXT"
        CandleFreshness.NO_DATA -> "UNVERIFIED"
    }
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("MARKET STRUCTURE", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text(
                        "${snapshot.timeframe} • ${snapshot.confirmedCandleCount} completed candles",
                        color = Muted,
                        fontSize = 8.sp
                    )
                }
                StatusTag(
                    contextStatus,
                    candleFreshness == CandleFreshness.RECENT && snapshot.bias == StructureBias.BULLISH
                )
            }
            Text(snapshot.message, color = Muted, fontSize = 9.sp)
            if (candleFreshness != CandleFreshness.RECENT) {
                Text(
                    "Historical structure only — latest ${snapshot.timeframe} candle data is ${candleFreshness.name.lowercase().replace("_", " ")}.",
                    color = Warning,
                    fontSize = 8.sp
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniMetric(
                    "LAST SWING HIGH",
                    snapshot.swingHighs.lastOrNull()?.price?.let { price(it) } ?: "—",
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "LAST SWING LOW",
                    snapshot.swingLows.lastOrNull()?.price?.let { price(it) } ?: "—",
                    Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = Border)
            Text("LATEST STRUCTURE EVENT", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            val event = snapshot.latestEvent
            if (event == null) {
                Text("No confirmed BOS / CHoCH close-cross in the loaded window.", color = White, fontSize = 9.sp)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusTag(event.type.name.replace("_", " "), event.direction == StructureDirection.BULLISH)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "${event.direction.label} • ${price(event.level)}",
                        color = White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            HorizontalDivider(color = Border)
            Text("LIQUIDITY LEVELS", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            if (snapshot.liquidityPools.isEmpty()) {
                Text("Waiting for confirmed swing levels.", color = Muted, fontSize = 9.sp)
            } else {
                snapshot.liquidityPools.take(4).forEach { pool ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                "${pool.classification.label.uppercase()} ${pool.side.shortLabel}",
                                color = White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text("${pool.touches} confirmed swing touch(es)", color = Muted, fontSize = 8.sp)
                        }
                        Text(price(pool.price), color = GoldBright, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            snapshot.latestSweep?.let { sweep ->
                Text(
                    "Latest sweep candidate: ${sweep.side.shortLabel} at ${price(sweep.level)} (wick ${price(sweep.wickExtreme)})",
                    color = Teal,
                    fontSize = 8.sp
                )
            }
            Text(snapshot.warning, color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun PriceZonesCard(snapshot: PriceZoneSnapshot, dataQuality: CandleDataQuality?) {
    val candleFreshness = SignalEvidencePolicy.zoneFreshness(dataQuality, snapshot.timeframe, Instant.now().epochSecond)
    val zoneCardStatus = when (candleFreshness) {
        CandleFreshness.RECENT -> if (snapshot.isReady) "ANALYZED" else "BUILDING"
        CandleFreshness.DELAYED -> "DELAYED DATA"
        CandleFreshness.STALE -> "STALE DATA"
        CandleFreshness.NO_DATA -> "UNVERIFIED"
    }
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("FVG & ORDER BLOCKS", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text(
                        "${snapshot.timeframe} • ${snapshot.confirmedCandleCount} completed candles",
                        color = Muted,
                        fontSize = 8.sp
                    )
                }
                StatusTag(
                    zoneCardStatus,
                    candleFreshness == CandleFreshness.RECENT && snapshot.isReady
                )
            }
            Text(snapshot.message, color = Muted, fontSize = 9.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetric("RECENT DISPL.", snapshot.displacements.size.toString(), Modifier.weight(1f))
                MiniMetric(
                    if (candleFreshness == CandleFreshness.RECENT) "ACTIVE FVG" else "LAST FVG",
                    snapshot.fairValueGaps.count { it.isActive }.toString(),
                    Modifier.weight(1f)
                )
                MiniMetric(
                    if (candleFreshness == CandleFreshness.RECENT) "ACTIVE OB" else "LAST OB",
                    snapshot.orderBlocks.count { it.isActive }.toString(),
                    Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = Border)
            Text("LATEST FAIR VALUE GAP", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            PriceZoneRow("FVG", snapshot.latestFairValueGap, candleFreshness)
            HorizontalDivider(color = Border)
            Text("LATEST ORDER BLOCK CANDIDATE", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            PriceZoneRow("OB", snapshot.latestOrderBlock, candleFreshness)
            if (candleFreshness != CandleFreshness.RECENT) {
                Text(
                    "Zone lifecycle is based on the last completed OHLC snapshot; current status is unverified until fresh ${snapshot.timeframe} candles arrive.",
                    color = Warning,
                    fontSize = 8.sp
                )
            }
            snapshot.displacements.lastOrNull()?.let { event ->
                Text(
                    "Latest displacement: ${event.direction.label} • range/ATR ${"%.2f".format(Locale.US, event.candleRange / event.referenceAtr)}× • body ${"%.0f".format(Locale.US, event.bodyToRangeRatio * 100)}%",
                    color = GoldBright,
                    fontSize = 8.sp
                )
            }
            Text(snapshot.warning, color = Muted, fontSize = 8.sp)
            Text("Zone labels are analytical context only. No BUY/SELL signal is generated.", color = Warning, fontSize = 8.sp)
        }
    }
}

@Composable
private fun PriceZoneRow(label: String, zone: PriceZone?, candleFreshness: CandleFreshness) {
    if (zone == null) {
        Text("No confirmed ${label} candidate in the loaded window.", color = Muted, fontSize = 9.sp)
        return
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "${zone.direction.label} • ${price(zone.lowerPrice)} – ${price(zone.upperPrice)}",
                color = if (zone.direction == ZoneDirection.BULLISH) Teal else Red,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Created ${Instant.ofEpochSecond(zone.createdTimestampSeconds).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.US))}",
                color = Muted,
                fontSize = 8.sp
            )
        }
        StatusTag(
            zone.displayStatus(candleFreshness),
            candleFreshness == CandleFreshness.RECENT && zone.isActive
        )
    }
}

@Composable
private fun DataQualityCard(quality: CandleDataQuality?, marketSession: MarketSessionSnapshot) {
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DATA QUALITY", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                val freshness = quality?.freshnessAt(Instant.now().epochSecond) ?: CandleFreshness.NO_DATA
                StatusTag(freshness.name.replace("_", " "), freshness == CandleFreshness.RECENT)
            }
            Text(
                MarketFeedRecoveryPolicy.scheduleDescription(
                    marketSession,
                    quality?.freshnessAt(Instant.now().epochSecond) ?: CandleFreshness.NO_DATA
                ),
                color = Muted,
                fontSize = 8.sp
            )
            if (quality == null) {
                Text("Waiting for a validated candle snapshot.", color = Muted, fontSize = 9.sp)
                Text(
                    "ANOMALY EVIDENCE • WAITING FOR DATA",
                    color = Warning,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "No validated OHLC snapshot is available yet, so the app cannot report whether any candle crossed the anomaly thresholds.",
                    color = Muted,
                    fontSize = 8.sp
                )
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniMetric("ANALYSIS BARS", quality.analysisCandles.toString(), Modifier.weight(1f))
                    MiniMetric("REJECTED", quality.rejectedSourceCandles.toString(), Modifier.weight(1f))
                    MiniMetric("POTENTIAL GAPS", quality.potentialMissingCandles.toString(), Modifier.weight(1f))
                }
                Text(
                    "Last candle age: ${formatAge(quality.ageAt(Instant.now().epochSecond))}  •  Duplicates consolidated: ${quality.duplicateSourceCandles}",
                    color = Muted,
                    fontSize = 8.sp
                )
                Text(
                    "Last candle timestamp (device local): ${quality.lastCandleTimestampSeconds?.let { formatDate(it * 1_000L) } ?: "N/A"}",
                    color = Muted,
                    fontSize = 8.sp
                )
                Text(
                    "Suspected OHLC anomalies: ${quality.suspectedAnomalyCandles}",
                    color = if (quality.suspectedAnomalyCandles == 0) Teal else Warning,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Medium
                )
                quality.latestCandleAnomaly?.let { anomaly ->
                    Text(
                        "Latest candle classification: ${anomaly.type.label} • ${anomaly.severity.label}",
                        color = if (anomaly.severity == CandleAnomalySeverity.HIGH) Red else Warning,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("Latest candle flagged: ${anomaly.description}", color = Warning, fontSize = 8.sp)
                }
                Text(
                    "Close-jump baseline samples: ${quality.closeJumpBaselineSamples}/${CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES} contiguous",
                    color = if (quality.closeJumpBaselineSamples >= CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES) Muted else Warning,
                    fontSize = 8.sp
                )
                if (quality.sourceAnomalies.isNotEmpty()) {
                    Text(
                        "H1 source anomalies feeding H4: ${quality.sourceAnomalies.size}",
                        color = Warning,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                val limited = quality.analysisCandles <= CandleAnomalyPolicy.BASELINE_CANDLES ||
                    quality.closeJumpBaselineSamples < CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES ||
                    (quality.timeframe == "H4" && (quality.sourceCloseJumpBaselineSamples ?: 0) < CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES)
                val anomalyEvidence = (quality.anomalies + quality.sourceAnomalies)
                    .distinctBy { Triple(it.timeframe, it.timestampSeconds, it.type) }
                    .sortedWith(compareBy<CandleAnomaly> { it.timestampSeconds }.thenBy { it.timeframe })
                Text(
                    if (anomalyEvidence.isEmpty()) {
                        if (limited) "ANOMALY EVIDENCE • LIMITED HISTORY" else "ANOMALY EVIDENCE • NO FLAGS"
                    } else {
                        "ANOMALY EVIDENCE • LATEST ${minOf(5, anomalyEvidence.size)} OF ${anomalyEvidence.size}"
                    },
                    color = if (anomalyEvidence.isEmpty() && !limited) Teal else Warning,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
                if (anomalyEvidence.isEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(PanelAlt, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (limited) "Insufficient baseline for a full anomaly check. No flags from available checks."
                            else "No candles crossed the configured anomaly thresholds in this analysis window.",
                            color = if (limited) Warning else Teal,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "${quality.analysisCandles} ${quality.timeframe} analysis bars checked • ${quality.validSourceCandles} validated source bars.",
                            color = Muted,
                            fontSize = 8.sp
                        )
                        Text(
                            "Range review compares each bar with the preceding 20-bar median and timeframe floor. Close-jump review requires at least ${CandleAnomalyPolicy.MINIMUM_CLOSE_MOVE_SAMPLES} contiguous baseline moves.",
                            color = Muted,
                            fontSize = 8.sp
                        )
                        Text(
                            "No flags does not certify every provider value; it means no checked bar crossed these review thresholds.",
                            color = Muted,
                            fontSize = 8.sp
                        )
                    }
                } else {
                    anomalyEvidence.takeLast(5).asReversed().forEach { anomaly ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(PanelAlt, RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                "${anomaly.timeframe} • ${formatDate(anomaly.timestampSeconds * 1_000L)} • ${anomaly.type.label} • ${anomaly.severity.label}",
                                color = White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "O ${price(anomaly.candle.open)}  H ${price(anomaly.candle.high)}  L ${price(anomaly.candle.low)}  C ${price(anomaly.candle.close)}",
                                color = Muted,
                                fontSize = 8.sp
                            )
                            Text(
                                "Observed ${price(anomaly.observedValue)} • baseline ${price(anomaly.baselineMedian)} • trigger ${price(anomaly.thresholdValue)}",
                                color = Muted,
                                fontSize = 8.sp
                            )
                            Text(
                                "${String.format(Locale.US, "%.1f", anomaly.observedMultiple)}x baseline • ${anomaly.baselineSampleCount} samples" +
                                    (anomaly.previousClose?.let { " • previous close ${price(it)}" } ?: ""),
                                color = Muted,
                                fontSize = 8.sp
                            )
                        }
                    }
                }
                Text(
                    "Anomaly flags are review priorities, not proof of bad data. Original OHLC bars are retained; the live signal gate holds when a latest completed core candle is flagged.",
                    color = Muted,
                    fontSize = 8.sp
                )
                Text(
                    if (quality.hasMinimumHistory) "Initial analysis history: sufficient" else "Initial analysis history: insufficient (minimum 12 valid candles)",
                    color = if (quality.hasMinimumHistory) Teal else Warning,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Medium
                )
                quality.warnings.take(3).forEach { warning ->
                    Text("• $warning", color = Warning, fontSize = 8.sp)
                }
            }
            Text(
                "Estimated market session: ${marketSession.state.label}",
                color = Warning,
                fontSize = 8.sp,
                fontWeight = FontWeight.Medium
            )
            Text("Spot quotes and OHLC candles are separate feeds. A fresh spot quote does not make stale candles current; public feeds may be delayed.", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun MarketFeedIntegrityCard(
    quote: SpotQuote?,
    quality: CandleDataQuality?,
    marketSession: MarketSessionSnapshot,
    nowEpochSeconds: Long,
    recoveryMessage: String? = null
) {
    val health = MarketFeedHealthMonitor.assess(quote, quality, marketSession, nowEpochSeconds)
    val isHealthy = health.status == MarketFeedHealthStatus.BOTH_FEEDS_RECENT
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "LIVE FEED INTEGRITY",
                    color = White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusTag(health.status.label, isHealthy)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric(
                    "SPOT",
                    if (health.spotIsFresh) "FRESH" else "UNVERIFIED",
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "OHLC",
                    health.ohlcFreshness.name.replace("_", " "),
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "SESSION (UTC)",
                    marketSession.state.label,
                    Modifier.weight(1f)
                )
            }
            Text(
                "Last candle: ${quality?.lastCandleTimestampSeconds?.let { formatDate(it * 1_000L) } ?: "N/A"} • age ${formatAge(health.lastCandleAgeSeconds)}",
                color = Muted,
                fontSize = 8.sp
            )
            Text(health.message, color = if (isHealthy) Teal else Warning, fontSize = 8.sp)
            recoveryMessage?.takeIf { it.isNotBlank() }?.let {
                Text("RECOVERY: $it", color = Warning, fontSize = 8.sp, fontWeight = FontWeight.Medium)
            }
            Text(marketSession.detail, color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun SpotOhlcConsistencyCard(
    snapshot: SpotOhlcConsistencySnapshot,
    onRefresh: () -> Unit
) {
    val isAligned = snapshot.status == SpotOhlcConsistencyStatus.CONSISTENT
    val statusColor = when (snapshot.status) {
        SpotOhlcConsistencyStatus.CONSISTENT -> Teal
        SpotOhlcConsistencyStatus.DIVERGENT -> Red
        SpotOhlcConsistencyStatus.NOT_COMPARABLE,
        SpotOhlcConsistencyStatus.UNVERIFIED -> Warning
    }
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SPOT / M5 CLOSE CHECK", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusTag(snapshot.status.label, isAligned)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("SPOT", snapshot.spotPrice?.let { price(it) } ?: "—", Modifier.weight(1f))
                MiniMetric("M5 CLOSE", snapshot.latestCompletedClose?.let { price(it) } ?: "—", Modifier.weight(1f))
                MiniMetric("DIFFERENCE", snapshot.differencePercent?.let { String.format(Locale.US, "%.2f%%", it) } ?: "N/A", Modifier.weight(1f))
            }
            val spotTime = snapshot.spotEpochSeconds
            val closeTime = snapshot.closeEpochSeconds
            Text("Spot UTC  " + (spotTime?.let { Instant.ofEpochSecond(it).toString() } ?: "—"),
                color = White, fontSize = 10.sp)
            Text("M5 close UTC  " + (closeTime?.let { Instant.ofEpochSecond(it).toString() } ?: "—"),
                color = White, fontSize = 10.sp)
            if (spotTime != null && closeTime != null) {
                Text(String.format(Locale.US, "Spot minus close time  %+,d s", spotTime - closeTime),
                    color = Muted, fontSize = 10.sp)
            }
            snapshot.toleranceUsd?.let { limit ->
                Text("Absolute gap USD " + (snapshot.differenceUsd?.let { price(it) } ?: "—") +
                    "  •  Limit USD " + price(limit), color = statusColor, fontSize = 10.sp)
            }
            Text(snapshot.message, color = statusColor, fontSize = 10.sp)
            Text(
                "XAUS public endpoints • same provider • completed bars only. Session estimate: " + snapshot.sessionLabel.orEmpty(),
                color = Muted,
                fontSize = 8.sp
            )
            TextButton(onClick = onRefresh) { Text("↻ RECHECK MARKET FEEDS", color = Gold, fontSize = 8.sp) }
        }
    }
}

@Composable
private fun InteractiveChart(
    candles: List<PriceCandle>, timeframe: String, zones: List<PriceZone>,
    events: List<StructureEvent>, trusted: Boolean, freshness: CandleFreshness
) {
    var view by remember(timeframe) { mutableStateOf(ChartViewport()) }
    var full by remember(timeframe) { mutableStateOf(false) }
    var line by remember { mutableStateOf(false) }
    var levels by remember { mutableStateOf(true) }
    val window = view.window(candles)
    val selected = window.firstOrNull { it.timestampSeconds == view.cursor }
    val seconds = MarketTimeframe.fromCode(timeframe)?.intervalSeconds ?: 0L
    val gaps = remember(window, seconds) { window.zipWithNext().any { (a,b) -> !ChartEvidence.contiguous(a,b,seconds) } }
    val history = window.last().timestampSeconds != candles.last().timestampSeconds
    val enabled = trusted && levels && !gaps && !history
    val content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TabPill(if (full) "Exit" else "Full", full) { full = !full }
            TabPill("Candles", !line) { line = false }
            TabPill("Line", line) { line = true }
            TabPill("+", false) { view = view.transform(candles, 1.5f, if (history) .5f else 1f, 0) }
            TabPill("−", false) { view = view.transform(candles, 1f / 1.5f, if (history) .5f else 1f, 0) }
            TabPill("Reset", false) { view = ChartViewport() }
            TabPill("Levels", levels) { levels = !levels }
        }
        val status = when {
            !levels -> "Levels off"
            gaps -> "Gap • levels hidden"
            history -> "Levels hidden"
            !trusted -> "Levels unverified"
            else -> "FVG • OB • BOS • CHoCH"
        }
        val mode = if (line) "Line" else "Candles"
        val position = if (history) "History" else "Latest"
        Text("$mode  •  ${window.size} bars  •  $position  •  $status", color = if (enabled) Teal else GoldBright, fontSize = 10.sp)
        if (selected != null) {
            val utc = Instant.ofEpochSecond(selected.timestampSeconds).toString()
            Text("Open UTC  $utc\nO ${price(selected.open)}   H ${price(selected.high)}   L ${price(selected.low)}   C ${price(selected.close)}",
                color = White, fontSize = 10.sp, lineHeight = 14.sp)
        } else {
            Text("Pinch to zoom • drag sideways • tap a bar for OHLC", color = Muted, fontSize = 10.sp)
        }
        val gestures = Modifier
            .semantics { contentDescription = "Price plot" }
            .pointerInput(candles, timeframe) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var locked = false
                    var pinch = false
                    var fraction = 0f
                    var scale = 1f
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        val active = event.changes.filter { it.pressed }
                        if (active.isEmpty()) {
                            if (!locked && !pinch && size.width > 0)
                                view = view.select(candles, down.position.x / size.width)
                            break
                        }
                        if (size.width <= 0) break
                        if (active.size >= 2) {
                            pinch = true
                            locked = true
                        } else if (!locked) {
                            val travel = active.first().position - down.position
                            if (travel.getDistance() < viewConfiguration.touchSlop) continue
                            if (abs(travel.y) >= abs(travel.x)) break
                            locked = true
                        }
                        if (locked) {
                            val before = view.window(candles).size
                            fraction += event.calculatePan().x * before / size.width
                            val shift = fraction.toInt()
                            fraction -= shift
                            scale = (scale * event.calculateZoom()).coerceIn(.25f, 4f)
                            val anchor = active.map { it.position.x }.average().toFloat() / size.width
                            val updated = view.transform(candles, scale, anchor, shift)
                            if (updated.count != before) scale = 1f
                            view = updated
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        if (full) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                CandleChart(window, if (enabled) zones else emptyList(), if (enabled) events else emptyList(),
                    selected, line, seconds, Modifier.fillMaxSize(), gestures)
            }
        } else {
            CandleChart(window, if (enabled) zones else emptyList(), if (enabled) events else emptyList(),
                selected, line, seconds, Modifier.fillMaxWidth().height(246.dp), gestures)
        }
    }
    if (full) {
        Dialog(onDismissRequest = { full = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Background).statusBarsPadding().navigationBarsPadding().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("XAUUSD  •  $timeframe  •  ${freshness.name.replace('_', ' ')}", color = GoldBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                content()
            }
        }
        Spacer(Modifier.height(360.dp))
    } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

@Composable
private fun CandleChart(
    visible: List<PriceCandle>, zones: List<PriceZone>, events: List<StructureEvent>,
    selected: PriceCandle?, lineMode: Boolean, seconds: Long, modifier: Modifier, gestures: Modifier
) {
    Canvas(
        modifier = modifier
            .background(Color(0xFF06131A), RoundedCornerShape(14.dp))
            .padding(start=5.dp, top=12.dp, end=49.dp, bottom=22.dp)
            .then(gestures)
    ) {
        if (visible.isEmpty() || size.width <= 0f || size.height <= 0f) return@Canvas
        val minPrice = visible.minOf { it.low }
        val maxPrice = visible.maxOf { it.high }
        val range = (maxPrice - minPrice).coerceAtLeast(0.01)
        val spacing = size.width / visible.size
        val bodyWidth = (spacing * 0.56f).coerceAtLeast(1f)
        val priceHeight = size.height * 0.82f
        val volumeHeight = size.height * 0.14f
        val maxVolume = visible.maxOfOrNull { it.volume }?.coerceAtLeast(1.0) ?: 1.0
        fun y(price: Double): Float = priceHeight - (((price - minPrice) / range).toFloat() * priceHeight)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xffc4d6d9.toInt()
            textSize = 9.dp.toPx()
        }
        val canvas = drawContext.canvas.nativeCanvas
        val lastY = y(visible.last().close)
        val time = DateTimeFormatter.ofPattern(if (visible.last().timestampSeconds - visible.first().timestampSeconds >= 345600L) "MMM d" else "HH:mm")
            .withZone(ZoneId.systemDefault())
        val ticks = minOf(3, visible.lastIndex).coerceAtLeast(1)
        for (tick in 0..ticks) {
            if (visible.size == 1 && tick > 0) break
            val tickIndex = visible.lastIndex * tick / ticks
            val x = spacing * (tickIndex + .5f)
            drawLine(Border.copy(alpha=.5f), Offset(x,0f), Offset(x,size.height), 1f)
            val label = time.format(Instant.ofEpochSecond(visible[tickIndex].timestampSeconds))
            canvas.drawText(label, (x-paint.measureText(label)/2).coerceIn(0f, (size.width-paint.measureText(label)).coerceAtLeast(0f)), size.height+14.dp.toPx(), paint)
        }
        for (line in 0..4) {
            val yLine = priceHeight * line / 4f
            drawLine(Color(0xFF1A3540), Offset(0f, yLine), Offset(size.width, yLine), 1f)
            if (abs(lastY-yLine)>13.dp.toPx()) canvas.drawText(price(minPrice+range*(4-line)/4), size.width+4.dp.toPx(), yLine+3.dp.toPx(),paint)
        }
        drawLine(Teal.copy(alpha=.55f),Offset(0f,lastY),Offset(size.width,lastY),1f)
        drawRect(Teal,Offset(size.width,lastY-7.dp.toPx()),Size(46.dp.toPx(),14.dp.toPx()))
        paint.color = 0xff02161a.toInt()
        canvas.drawText(price(visible.last().close),size.width+3.dp.toPx(),lastY+3.dp.toPx(),paint)
        val visibleZones = zones.filter { ChartEvidence.zoneStart(it, visible) != null && it.upperPrice >= minPrice && it.lowerPrice <= maxPrice }
        val chartZones = PriceZoneKind.values().flatMap { kind ->
            visibleZones.filter { it.kind == kind }
                .sortedByDescending { it.createdTimestampSeconds }
                .take(2)
        }
        chartZones.forEach { zone ->
                val startIndex = ChartEvidence.zoneStart(zone, visible) ?: return@forEach
                if (startIndex >= 0) {
                    val zoneColor = when (zone.kind) {
                        PriceZoneKind.FAIR_VALUE_GAP ->
                            if (zone.direction == ZoneDirection.BULLISH) Teal else Red
                        PriceZoneKind.ORDER_BLOCK ->
                            if (zone.direction == ZoneDirection.BULLISH) GoldBright else Warning
                    }
                    val top = minOf(y(zone.upperPrice), y(zone.lowerPrice))
                    val bottom = maxOf(y(zone.upperPrice), y(zone.lowerPrice))
                    val rectTop = top.coerceIn(0f, priceHeight)
                    val rectBottom = bottom.coerceIn(0f, priceHeight)
                    val left = spacing * startIndex
                    val zoneSize = Size(
                        (size.width - left).coerceAtLeast(1f),
                        (rectBottom - rectTop).coerceAtLeast(1f)
                    )
                    if (zone.kind == PriceZoneKind.FAIR_VALUE_GAP) {
                        drawRect(
                            color = zoneColor.copy(alpha = 0.10f),
                            topLeft = Offset(left, rectTop),
                            size = zoneSize
                        )
                        drawLine(
                            zoneColor.copy(alpha = 0.72f),
                            Offset(left, rectTop),
                            Offset(size.width, rectTop),
                            1f
                        )
                        drawLine(
                            zoneColor.copy(alpha = 0.72f),
                            Offset(left, rectBottom),
                            Offset(size.width, rectBottom),
                            1f
                        )
                    } else {
                        drawRect(
                            color = zoneColor.copy(alpha = 0.055f),
                            topLeft = Offset(left, rectTop),
                            size = zoneSize
                        )
                        drawRect(
                            color = zoneColor.copy(alpha = 0.72f),
                            topLeft = Offset(left, rectTop),
                            size = zoneSize,
                            style = Stroke(width = 1f)
                        )
                    }
                }
            }
        visible.forEachIndexed { index, candle ->
            val x = spacing * index + spacing / 2f
            val up = candle.close >= candle.open
            val color = if (up) Teal else GoldBright
            val highY = y(candle.high)
            val lowY = y(candle.low)
            val openY = y(candle.open)
            val closeY = y(candle.close)
            if (lineMode) {
                val previous = visible.getOrNull(index - 1)
                if (previous != null && ChartEvidence.contiguous(previous, candle, seconds)) {
                    drawLine(Teal, Offset(x - spacing, y(previous.close)), Offset(x, closeY), 1.6.dp.toPx())
                } else drawCircle(Teal, 1.8.dp.toPx(), Offset(x, closeY))
            } else {
                drawLine(color, Offset(x, highY), Offset(x, lowY), 1.4f)
                drawRect(
                    color = color,
                    topLeft = Offset(x - bodyWidth / 2f, minOf(openY, closeY)),
                    size = Size(bodyWidth, maxOf(abs(closeY - openY), 2f))
                )
            }
            val volumeBar = (candle.volume / maxVolume).toFloat() * volumeHeight
            drawRect(
                color = color.copy(alpha = 0.38f),
                topLeft = Offset(x - bodyWidth / 2f, size.height - volumeBar),
                size = Size(bodyWidth, volumeBar)
            )
        }
        // Draw only confirmed breaks on the matching candle, never on an earlier swing.
        val labels = mutableListOf<Offset>()
        paint.color = 0xfff6d590.toInt()
        if (priceHeight > 28.dp.toPx()) events.asReversed().forEach { event ->
            if (labels.size >= 3 || event.type == StructureEventType.INITIAL_BREAK ||
                !event.level.isFinite() || event.level !in minPrice..maxPrice) return@forEach
            val i = visible.indexOfFirst { it.timestampSeconds == event.candleTimestampSeconds }
            if (i < 0) return@forEach
            val label = if (event.type == StructureEventType.BOS) "BOS" else "CHoCH"
            val x = (i + .5f) * spacing
            val levelY = y(event.level)
            val labelX = (x - paint.measureText(label) / 2).coerceIn(0f, (size.width - paint.measureText(label)).coerceAtLeast(0f))
            val labelY = (levelY - 7.dp.toPx()).coerceIn(12.dp.toPx(), priceHeight - 4.dp.toPx())
            if (labels.any { abs(it.x-labelX) < 40.dp.toPx() && abs(it.y-labelY) < 15.dp.toPx() }) return@forEach
            labels.add(Offset(labelX,labelY))
            drawCircle(GoldBright, 2.dp.toPx(), Offset(x, levelY))
            drawRect(Background.copy(alpha=.92f), Offset(labelX,labelY-10.dp.toPx()), Size(paint.measureText(label),13.dp.toPx()))
            canvas.drawText(label,labelX,labelY,paint)
        }
        if (selected != null) {
            val i = visible.indexOfFirst { it.timestampSeconds == selected.timestampSeconds }
            if (i >= 0) {
                val x = (i + .5f) * spacing
                val cursorY = y(selected.close)
                drawLine(White.copy(alpha=.78f), Offset(x,0f), Offset(x,size.height), 1.dp.toPx())
                drawLine(White.copy(alpha=.78f), Offset(0f,cursorY), Offset(size.width,cursorY), 1.dp.toPx())
                drawCircle(Background, 5.dp.toPx(), Offset(x,cursorY))
                drawCircle(GoldBright, 3.dp.toPx(), Offset(x,cursorY))
            }
        }
    }
}

@Composable
private fun ToolsScreen(
    journalEntries: List<PaperTrade>,
    journalRecoveryAvailable: Boolean,
    onJournalChanged: (List<PaperTrade>) -> Unit,
    executionProfile: ExecutionCostProfile,
    onExecutionProfileChanged: (ExecutionCostProfile) -> Unit,
    quote: SpotQuote?,
    qualityByTimeframe: Map<String, CandleDataQuality>,
    circuitSnapshots: Map<String, FeedCircuitSnapshot>,
    diagnosticsSnapshots: Map<String, FeedDiagnosticsSnapshot>,
    diagnosticEvents: List<FeedDiagnosticEvent>,
    diagnosticsNowMillis: Long,
    marketSession: MarketSessionSnapshot,
    isFeedRefreshing: Boolean,
    onRefreshFeeds: () -> Unit,
    onOpenNews: () -> Unit
) {
    var activeTool by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Gold AI Toolkit", "Calculators  •  journal  •  feed diagnostics  •  paper research")
        if (activeTool == null) {
            MonitoringCard()
            AppVersionCard()
            FeedDiagnosticsDashboard(
                quote = quote,
                qualityByTimeframe = qualityByTimeframe,
                circuitSnapshots = circuitSnapshots,
                diagnosticsSnapshots = diagnosticsSnapshots,
                diagnosticEvents = diagnosticEvents,
                nowEpochMillis = diagnosticsNowMillis,
                marketSession = marketSession,
                isRefreshing = isFeedRefreshing,
                onRefresh = onRefreshFeeds
            )
            CardSurface {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(54.dp),
                        color = Color(0xFF2B210D),
                        shape = RoundedCornerShape(15.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Gold.copy(alpha = 0.65f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Au", color = GoldBright, fontSize = 28.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("XAUUSD TOOLKIT", color = White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Risk planning, pip calculations and paper-trade tracking.", color = Muted, fontSize = 9.sp)
                    }
                    StatusTag("PAPER", false)
                }
            }
            val tools = listOf(
                Triple("Position Size", "▱", "Calculate risk & lot size"),
                Triple("Risk Calculator", "▤", "Plan maximum trade risk"),
                Triple("Pip Value", "▥", "Estimate value per 0.01 move"),
                Triple("R:R Calculator", "◎", "Evaluate reward to risk"),
                Triple("Trade Journal", "▣", "Track paper setups & outcomes"),
                Triple("Economic Calendar", "▦", "USD events and impact"),
                Triple("Execution Profile", "⌁", "Spread, slippage & news filters")
            )
            tools.chunked(2).forEach { rowTools ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    rowTools.forEach { item ->
                        ToolTile(item.first, item.second, item.third, Modifier.weight(1f)) {
                            if (item.first == "Economic Calendar") onOpenNews() else activeTool = item.first
                        }
                    }
                    if (rowTools.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Text("All calculators use the values you enter. Confirm your broker's XAUUSD contract and pip specifications before relying on a result.", color = Muted, fontSize = 8.sp)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { activeTool = null }) { Text("← ALL TOOLS", color = Gold) }
                Spacer(Modifier.width(7.dp))
                Text(activeTool ?: "", color = White, fontWeight = FontWeight.Bold)
            }
            when (activeTool) {
                "Position Size" -> PositionSizeTool()
                "Risk Calculator" -> RiskCalculatorTool()
                "Pip Value" -> PipValueTool()
                "R:R Calculator" -> RewardRiskTool()
                "Trade Journal" -> JournalTool(journalEntries, onJournalChanged, journalRecoveryAvailable)
                "Execution Profile" -> ExecutionProfileTool(executionProfile, onExecutionProfileChanged)
            }
        }
    }
}

@Composable
private fun FeedDiagnosticsDashboard(
    quote: SpotQuote?,
    qualityByTimeframe: Map<String, CandleDataQuality>,
    circuitSnapshots: Map<String, FeedCircuitSnapshot>,
    diagnosticsSnapshots: Map<String, FeedDiagnosticsSnapshot>,
    diagnosticEvents: List<FeedDiagnosticEvent>,
    nowEpochMillis: Long,
    marketSession: MarketSessionSnapshot,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    val nowEpochSeconds = nowEpochMillis / 1_000L
    val feedKeys = listOf("spot") + MarketFeedRecoveryPolicy.MULTI_TIMEFRAME_FEED_CODES.map { "candles:$it" }
    fun freshnessFor(feedKey: String): CandleFreshness {
        if (feedKey == "spot") {
            val age = quote?.ageAt(nowEpochSeconds)
            return when {
                quote == null -> CandleFreshness.NO_DATA
                quote.isFreshAt(nowEpochSeconds) -> CandleFreshness.RECENT
                age == null -> CandleFreshness.NO_DATA
                age <= 180L -> CandleFreshness.DELAYED
                else -> CandleFreshness.STALE
            }
        }
        return qualityByTimeframe[feedKey.removePrefix("candles:")]
            ?.freshnessAt(nowEpochSeconds)
            ?: CandleFreshness.NO_DATA
    }
    val freshnessByKey = feedKeys.associateWith(::freshnessFor)
    val recentCount = freshnessByKey.values.count { it == CandleFreshness.RECENT }
    val attentionCount = feedKeys.size - recentCount
    val openCircuitCount = feedKeys.count {
        circuitSnapshots[it]?.state == FeedCircuitState.OPEN
    }
    val providerFailureCount = diagnosticsSnapshots.values.sumOf { it.providerFailureCount }
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("LIVE FEED DIAGNOSTICS", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("Public XAUUSD reference feed • local recovery monitor", color = Muted, fontSize = 8.sp)
                }
                FeedDiagnosticTag(
                    if (isRefreshing) "SYNCING" else "MONITORING",
                    if (isRefreshing) Warning else Teal
                )
            }
            Text(
                "Estimated session: ${marketSession.state.name.replace("_", " ")} • snapshot ${formatEventTime(nowEpochMillis)} local time",
                color = Muted,
                fontSize = 8.sp
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("RECENT", "$recentCount/${feedKeys.size}", Modifier.weight(1f))
                MiniMetric("NEEDS REVIEW", attentionCount.toString(), Modifier.weight(1f))
                MiniMetric("CIRCUITS OPEN", openCircuitCount.toString(), Modifier.weight(1f))
                MiniMetric("PROVIDER FAILURES", providerFailureCount.toString(), Modifier.weight(1f))
            }
            HorizontalDivider(color = Border)
            Text("FEED STATUS • SPOT + SIX TIMEFRAMES", color = GoldBright, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            feedKeys.forEachIndexed { index, feedKey ->
                val timeframe = feedKey.removePrefix("candles:")
                val label = if (feedKey == "spot") "GOLD SPOT" else timeframe
                val freshness = freshnessByKey.getValue(feedKey)
                val quality = qualityByTimeframe[timeframe]
                val circuit = circuitSnapshots[feedKey]
                    ?: FeedCircuitSnapshot(FeedCircuitState.CLOSED, 0, 0L, null)
                val diagnostics = diagnosticsSnapshots[feedKey] ?: FeedDiagnosticsSnapshot()
                val dataAge = if (feedKey == "spot") {
                    quote?.ageAt(nowEpochSeconds)
                } else {
                    quality?.ageAt(nowEpochSeconds)
                }
                val freshnessColor = when (freshness) {
                    CandleFreshness.RECENT -> Green
                    CandleFreshness.DELAYED -> Warning
                    CandleFreshness.STALE -> Red
                    CandleFreshness.NO_DATA -> Muted
                }
                val circuitLabel = when (circuit.state) {
                    FeedCircuitState.CLOSED -> "CIRCUIT CLOSED"
                    FeedCircuitState.OPEN -> "CIRCUIT OPEN"
                    FeedCircuitState.HALF_OPEN ->
                        if (circuit.probeInFlight) "PROBE RUNNING" else "RETRY ELIGIBLE"
                }
                val circuitColor = when (circuit.state) {
                    FeedCircuitState.CLOSED -> Teal
                    FeedCircuitState.OPEN -> Red
                    FeedCircuitState.HALF_OPEN -> Warning
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        FeedDiagnosticTag(freshness.name.replace("_", " "), freshnessColor)
                        Spacer(Modifier.width(4.dp))
                        FeedDiagnosticTag(circuitLabel, circuitColor)
                    }
                    val candleDetails = if (feedKey == "spot") {
                        "Source: ${quote?.source ?: "not yet verified"}"
                    } else {
                        "${quality?.analysisCandles ?: 0} validated candles • ${quality?.rejectedSourceCandles ?: 0} rejected • ${quality?.potentialMissingCandles ?: 0} potential gaps"
                    }
                    Text(
                        "Data age ${formatAge(dataAge)} • $candleDetails",
                        color = Muted,
                        fontSize = 8.sp
                    )
                    Text(
                        "Last success ${diagnostics.lastSuccessAtEpochMillis?.let(::formatEventTime) ?: "—"}  •  " +
                            "last attempt ${diagnostics.lastAttemptAtEpochMillis?.let(::formatEventTime) ?: "—"}",
                        color = Muted,
                        fontSize = 8.sp
                    )
                    Text(
                        "Cycles ${diagnostics.attemptCount}  •  successful ${diagnostics.successCount}  •  " +
                            "provider failures ${diagnostics.providerFailureCount}  •  active ${diagnostics.inFlightCount}",
                        color = Muted,
                        fontSize = 8.sp
                    )
                    if (circuit.state == FeedCircuitState.OPEN) {
                        val retrySeconds = ((circuit.retryAfterMillis + 999L) / 1_000L).coerceAtLeast(1L)
                        Text(
                            "Circuit probe eligible in ${formatCountdown(retrySeconds)} • automatic foreground recovery",
                            color = Warning,
                            fontSize = 8.sp
                        )
                    } else if (circuit.state == FeedCircuitState.HALF_OPEN) {
                        Text(
                            if (circuit.probeInFlight) "A single recovery probe is currently running."
                            else "Cooldown elapsed; the next scheduled refresh can test recovery.",
                            color = Warning,
                            fontSize = 8.sp
                        )
                    } else if (circuit.consecutiveFailures > 0) {
                        Text(
                            "Failure streak ${circuit.consecutiveFailures} before circuit threshold.",
                            color = Warning,
                            fontSize = 8.sp
                        )
                    }
                    diagnostics.lastFailureMessage?.let { message ->
                        val lastFailureAt = diagnostics.lastFailureAtEpochMillis
                        val lastSuccessAt = diagnostics.lastSuccessAtEpochMillis
                        val recovered = lastFailureAt != null &&
                            lastSuccessAt != null &&
                            lastSuccessAt > lastFailureAt
                        Text(
                            "${if (recovered) "Last issue (recovered)" else "Last provider issue"}: $message",
                            color = if (recovered) Muted else Warning,
                            fontSize = 8.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (index < feedKeys.lastIndex) HorizontalDivider(color = Border.copy(alpha = 0.65f))
                }
            }
            HorizontalDivider(color = Border)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("RECOVERY HISTORY", color = GoldBright, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("THIS APP SESSION", color = Muted, fontSize = 8.sp)
            }
            if (diagnosticEvents.isEmpty()) {
                Text(
                    "No completed refresh events recorded yet. The first successful or failed feed refresh will appear here.",
                    color = Muted,
                    fontSize = 8.sp
                )
            } else {
                diagnosticEvents.take(6).forEach { event ->
                    val eventColor = when (event.outcome) {
                        FeedDiagnosticOutcome.SUCCESS -> Teal
                        FeedDiagnosticOutcome.PROVIDER_FAILURE, FeedDiagnosticOutcome.CIRCUIT_OPEN -> Red
                        FeedDiagnosticOutcome.CANCELLED -> Muted
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (event.feedKey == "spot") "SPOT" else event.feedKey.removePrefix("candles:"),
                            color = White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(40.dp)
                        )
                        Text(event.outcome.label, color = eventColor, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(formatEventTime(event.occurredAtEpochMillis), color = Muted, fontSize = 8.sp)
                    }
                    Text(event.message, color = Muted, fontSize = 8.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                "Session history resets when the app process restarts. Session windows are estimates, not provider or broker availability confirmation. Dashboard status does not change signal qualification.",
                color = Muted,
                fontSize = 8.sp
            )
            TextButton(onClick = onRefresh, modifier = Modifier.align(Alignment.End)) {
                Text(if (isRefreshing) "REFRESHING…" else "↻ REFRESH ALL FEEDS", color = Gold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FeedDiagnosticTag(label: String, tint: Color) {
    Surface(
        color = tint.copy(alpha = 0.13f),
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(0.7.dp, tint.copy(alpha = 0.8f))
    ) {
        Text(
            label,
            color = tint,
            fontSize = 6.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

private fun formatCountdown(totalSeconds: Long): String = when {
    totalSeconds >= 3_600L -> "${totalSeconds / 3_600L}h ${(totalSeconds % 3_600L) / 60L}m"
    totalSeconds >= 60L -> "${totalSeconds / 60L}m ${totalSeconds % 60L}s"
    else -> "${totalSeconds}s"
}

@Composable
private fun MonitoringCard() {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by GoldMonitor.state.collectAsState()
    val active = state.minutes > 0
    var interval by remember(state.minutes) { mutableStateOf(if (active) state.minutes else 15) }
    var busy by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(-1) }
    var allowed by remember { mutableStateOf(GoldMonitor.permitted(c)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = GoldMonitor.permitted(c)
    }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) allowed = GoldMonitor.permitted(c)
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    fun setPeriod(minutes: Int) {
        if (busy) return
        busy = true
        scope.launch {
            try { withContext(Dispatchers.IO) { GoldMonitor.configure(c.applicationContext, minutes) } }
            finally { busy = false }
        }
    }
    CardSurface {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("BACKGROUND MONITOR", color = White, fontWeight = FontWeight.Bold,
                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                StatusTag(when {
                    !active -> "OFF"
                    state.scheduled -> "ON • ${state.minutes} MIN"
                    else -> "PAUSED"
                }, active && state.scheduled)
            }
            Text("Qualified M5 signals, high-impact USD news within 30 minutes and connection changes. Uses mobile data and pauses scheduled checks on low battery.",
                color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15,30).forEach { minutes ->
                    TabPill(if (minutes == 15) "15 min" else "30 min • Saver", interval == minutes) {
                        if (!busy && interval != minutes) {
                            interval = minutes
                            if (active) setPeriod(minutes)
                        }
                    }
                }
            }
            GoldButton(if (busy) "Updating…" else if (active) "Stop monitoring" else "Enable monitoring") {
                setPeriod(if (active) 0 else interval)
            }
            Text("Android may delay checks or miss short signals. Reopen after force-stop. Alerts are for analysis only.",
                color = GoldBright, fontSize = 10.sp, lineHeight = 14.sp)
            if (state.error.isNotBlank()) Text(state.error, color = Warning, fontSize = 11.sp)
            if (active && !state.scheduled) TextButton(onClick = { setPeriod(interval) }) {
                Text("Retry scheduling", color = Teal)
            }
            if (active) {
                Text(if (allowed) "Notifications allowed • manage channels in Android" else "History only • notifications disabled",
                    color = if (allowed) Teal else Warning, fontSize = 11.sp)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    if (!allowed && android.os.Build.VERSION.SDK_INT >= 33) {
                        TextButton(onClick = { permission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Allow alerts", color = Teal)
                        }
                    }
                    TextButton(onClick = {
                        runCatching { c.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName)) }
                    }) { Text("Android settings", color = GoldBright) }
                }
            }
            Text("Last scheduled check • " + state.last.ifBlank { "None yet" }, color = Muted, fontSize = 10.sp)
            HorizontalDivider(color = Border)
            Text("ALERT HISTORY  •  ${state.history.size}", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text("Last 100 local events, including muted alerts. Times shown in Malaysia time.",
                color = Muted, fontSize = 10.sp)
            if (state.history.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { page = if (page < 0) 0 else -1 }) {
                        Text(if (page < 0) "Show history" else "Hide history", color = Teal)
                    }
                    if (page > 0) TextButton(onClick = { page-- }) { Text("Newer", color = Teal) }
                    if (page >= 0 && (page + 1) * 5 < state.history.size)
                        TextButton(onClick = { page++ }) { Text("Older", color = Teal) }
                }
                if (page >= 0) state.history.drop(page * 5).take(5).forEach {
                    Text(it, color = White, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun AppVersionCard() {
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(Icons.Outlined.Settings, null, tint = GoldBright, modifier = Modifier.size(20.dp))
                    Text("GOLD AI APP VERSION", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("Installed on this device", color = Muted, fontSize = 11.sp)
                }
                StatusTag(BuildConfig.RELEASE_STAGE.uppercase(Locale.US), true)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiniMetric("VERSION", "v${BuildConfig.VERSION_NAME}", Modifier.weight(1f))
                MiniMetric("BUILD", BuildConfig.VERSION_CODE.toString(), Modifier.weight(1f))
                MiniMetric("TYPE", BuildConfig.BUILD_TYPE.uppercase(Locale.US), Modifier.weight(1f))
            }
            Text("Package ID: ${BuildConfig.APPLICATION_ID}", color = Muted, fontSize = 8.sp)
            Text("Release stage: ${BuildConfig.RELEASE_STAGE}", color = GoldBright, fontSize = 8.sp)
            Text("Gold AI • XAUUSD analysis and paper research only • no broker order execution.", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun ExecutionProfileTool(
    profile: ExecutionCostProfile,
    onChanged: (ExecutionCostProfile) -> Unit
) {
    var costFilterEnabled by remember(profile) { mutableStateOf(profile.costFilterEnabled) }
    var newsFilterEnabled by remember(profile) { mutableStateOf(profile.newsFilterEnabled) }
    var spread by remember(profile) {
        mutableStateOf(profile.spreadUsdPerOunce?.let { String.format(Locale.US, "%.2f", it) } ?: "")
    }
    var slippage by remember(profile) {
        mutableStateOf(profile.slippagePerSideUsd?.let { String.format(Locale.US, "%.2f", it) } ?: "")
    }
    val spreadValue = spread.toDoubleOrNull()
    val slippageValue = slippage.toDoubleOrNull()
    val costsValid = ExecutionRiskEngine.isValidCostInput(spreadValue) &&
        ExecutionRiskEngine.isValidCostInput(slippageValue)
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        SectionHeading("Execution-Aware Profile", "Optional broker-cost estimates and USD event protection")
        CardSurface {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("MANUAL SPREAD & SLIPPAGE MODEL", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Text(
                    "The public XAUS feed is an indicative mid-price and does not supply Market4You bid/ask or live spread. Enter your own broker estimate; these values are not fetched or guessed by Gold AI.",
                    color = Muted,
                    fontSize = 8.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Enable cost-aware signal gate", color = White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text("Require estimated net R:R of at least 1.50:1", color = Muted, fontSize = 8.sp)
                    }
                    ChoiceButton(if (costFilterEnabled) "ON" else "OFF", costFilterEnabled, Teal) {
                        costFilterEnabled = !costFilterEnabled
                    }
                }
                NumberField("Spread (USD per troy ounce)", spread) { spread = it }
                NumberField("Slippage per side (USD per troy ounce)", slippage) { slippage = it }
                if (costFilterEnabled && !costsValid) {
                    Text("Enter both non-negative values (0 to 100 USD/oz). When enabled, missing or invalid inputs hold directional signals at WAIT.", color = Warning, fontSize = 8.sp)
                } else if (costsValid) {
                    val roundTrip = spreadValue!! + 2.0 * slippageValue!!
                    ResultLine("Estimated round-trip friction", String.format(Locale.US, "$%.2f / oz", roundTrip))
                }
                Text("Formula: spread + (2 × per-side slippage). Commission and lot-size fees are not included.", color = Muted, fontSize = 8.sp)
            }
        }
        CardSurface {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("HIGH-IMPACT USD NEWS FILTER", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Enable event blackout", color = White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text("Hold new directional setups 15 minutes before/after High-impact USD events", color = Muted, fontSize = 8.sp)
                    }
                    ChoiceButton(if (newsFilterEnabled) "ON" else "OFF", newsFilterEnabled, Teal) {
                        newsFilterEnabled = !newsFilterEnabled
                    }
                }
                Text("If enabled, a missing or older-than-30-minute calendar snapshot holds BUY/SELL at WAIT. Medium-impact and non-USD events do not trigger this blackout.", color = Muted, fontSize = 8.sp)
            }
        }
        CardSurface {
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("UTC SESSION CONTEXT", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                Text("The Signals screen shows approximate Asia, London, London/New York overlap, New York or late/rollover UTC windows. This is context only, not a broker-hours or liquidity guarantee.", color = Muted, fontSize = 8.sp)
            }
        }
        GoldButton("SAVE EXECUTION PROFILE") {
            onChanged(
                profile.copy(
                    costFilterEnabled = costFilterEnabled,
                    spreadUsdPerOunce = spreadValue,
                    slippagePerSideUsd = slippageValue,
                    newsFilterEnabled = newsFilterEnabled
                )
            )
        }
        Text("Historical replay applies the configured spread/slippage gate when enabled. It does not replay news blackouts because a timestamped historical calendar archive is not available.", color = Muted, fontSize = 8.sp)
    }
}

@Composable
private fun ToolTile(title: String, glyph: String, description: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = PanelAlt,
        shape = RoundedCornerShape(19.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Border.copy(alpha = 0.95f))
    ) {
        Column(
            Modifier
                .background(Brush.linearGradient(listOf(Color(0xFF102A32), PanelAlt, GoldPanel.copy(alpha = 0.55f))))
                .padding(13.dp)
                .height(112.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = GoldPanel,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(0.8.dp, Gold.copy(alpha = 0.75f))
                ) {
                    Icon(imageVector = toolIcon(title), contentDescription = title, tint = GoldBright, modifier = Modifier.padding(8.dp).size(21.dp))
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Outlined.Timeline, contentDescription = null, tint = Teal, modifier = Modifier.size(16.dp))
            }
            Text(title, color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            Text(description, color = Muted, fontSize = 8.sp, lineHeight = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun toolIcon(title: String): ImageVector = when (title) {
    "Position Size" -> Icons.Outlined.Calculate
    "Risk Calculator" -> Icons.Outlined.Security
    "Pip Value" -> Icons.Outlined.ShowChart
    "R:R Calculator" -> Icons.Outlined.Timeline
    "Trade Journal" -> Icons.Outlined.History
    "Economic Calendar" -> Icons.Outlined.CalendarToday
    else -> Icons.Outlined.Settings
}

@Composable
private fun PositionSizeTool() {
    var equity by remember { mutableStateOf("1000") }
    var risk by remember { mutableStateOf("1") }
    var entry by remember { mutableStateOf("") }
    var stop by remember { mutableStateOf("") }
    var contract by remember { mutableStateOf("100") }
    val eq = number(equity)
    val riskPct = number(risk)
    val e = number(entry)
    val s = number(stop)
    val size = number(contract)
    val riskCash = eq * riskPct / 100.0
    val distance = abs(e - s)
    val lots = if (eq > 0 && riskPct > 0 && distance > 0 && size > 0) riskCash / (distance * size) else null
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("POSITION SIZE CALCULATOR", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            NumberField("Account equity (USD)", equity) { equity = it }
            NumberField("Risk per trade (%)", risk) { risk = it }
            NumberField("Entry price", entry) { entry = it }
            NumberField("Stop-loss price", stop) { stop = it }
            NumberField("Contract size (oz per lot)", contract) { contract = it }
            ResultLine("Cash risk", if (riskCash > 0) "$" + price(riskCash) else "—")
            ResultLine("Stop distance", if (distance > 0) price(distance) + " USD/oz" else "—")
            ResultLine("Estimated position", lots?.let { String.format(Locale.US, "%.3f lots", it) } ?: "Enter valid values")
            Text("Assumes USD account currency and the contract size entered above. Confirm your broker's XAUUSD contract specification before use.", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun RiskCalculatorTool() {
    var equity by remember { mutableStateOf("1000") }
    var risk by remember { mutableStateOf("1") }
    var entry by remember { mutableStateOf("") }
    var stop by remember { mutableStateOf("") }
    val amount = number(equity) * number(risk) / 100.0
    val distance = abs(number(entry) - number(stop))
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("RISK CALCULATOR", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            NumberField("Account equity (USD)", equity) { equity = it }
            NumberField("Risk (%)", risk) { risk = it }
            NumberField("Entry price", entry) { entry = it }
            NumberField("Stop-loss price", stop) { stop = it }
            ResultLine("Maximum planned loss", if (amount > 0) "$" + price(amount) else "—")
            ResultLine("Price distance to stop", if (distance > 0) price(distance) else "—")
            ResultLine("Risk as % of equity", if (number(equity) > 0) String.format(Locale.US, "%.2f%%", amount / number(equity) * 100) else "—")
        }
    }
}

@Composable
private fun PipValueTool() {
    var lots by remember { mutableStateOf("0.01") }
    var contract by remember { mutableStateOf("100") }
    var pipSize by remember { mutableStateOf("0.01") }
    val value = number(lots) * number(contract) * number(pipSize)
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("XAUUSD PIP VALUE", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            NumberField("Lots", lots) { lots = it }
            NumberField("Contract size (oz per lot)", contract) { contract = it }
            NumberField("Pip / price step (USD)", pipSize) { pipSize = it }
            ResultLine("Value per price step", if (value > 0) "$" + price(value) else "—")
            Text("This calculation uses your entered contract size and pip convention. Gold brokers may define points/pips differently.", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun RewardRiskTool() {
    var entry by remember { mutableStateOf("") }
    var stop by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    val risk = abs(number(entry) - number(stop))
    val reward = abs(number(target) - number(entry))
    val ratio = if (risk > 0) reward / risk else null
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("REWARD / RISK CALCULATOR", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            NumberField("Entry price", entry) { entry = it }
            NumberField("Stop-loss price", stop) { stop = it }
            NumberField("Take-profit price", target) { target = it }
            ResultLine("Potential risk", if (risk > 0) price(risk) else "—")
            ResultLine("Potential reward", if (reward > 0) price(reward) else "—")
            ResultLine("Reward : Risk", ratio?.let { String.format(Locale.US, "%.2f : 1", it) } ?: "Enter valid values")
        }
    }
}

@Composable
private fun JournalTool(
    entries: List<PaperTrade>,
    onChanged: (List<PaperTrade>) -> Unit,
    recoveryAvailable: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backupBusy by remember { mutableStateOf(false) }
    var side by remember { mutableStateOf("BUY") }
    var timeframe by remember { mutableStateOf("M5") }
    var entry by remember { mutableStateOf("") }
    var stop by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) {
            message = "Backup export cancelled."
        } else {
            scope.launch {
                backupBusy = true
                try {
                    val backupJson = withContext(Dispatchers.Default) {
                        JournalBackupCodec.encode(entries)
                    }
                    withContext(Dispatchers.IO) {
                        JournalBackupFileAccess.writeUtf8(context, uri, backupJson)
                    }
                    message = "Backup exported successfully: ${entries.size} records."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    message = "Backup export failed: ${error.message ?: "unknown error"}"
                } finally {
                    backupBusy = false
                }
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) {
            message = "Backup import cancelled."
        } else {
            scope.launch {
                backupBusy = true
                try {
                    val rawBackup = withContext(Dispatchers.IO) {
                        JournalBackupFileAccess.readUtf8(context, uri)
                    }
                    val decoded = withContext(Dispatchers.Default) {
                        JournalBackupCodec.decode(rawBackup)
                    }
                    val merged = withContext(Dispatchers.IO) {
                        JournalRepository.mergeBackup(context, decoded.entries)
                    }
                    onChanged(merged.entries)
                    message = "Backup merged: ${merged.addedCount} added, ${merged.skippedDuplicateCount} duplicates skipped, ${merged.remappedIdCount} ID conflicts resolved."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    message = "Backup import failed: ${error.message ?: "unknown error"}"
                } finally {
                    backupBusy = false
                }
            }
        }
    }
    if (recoveryAvailable) {
        CardSurface {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("JOURNAL RECOVERY COPY RETAINED", color = Warning, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Text(
                    "Some older journal records could not be fully read. The original journal data has been retained locally for recovery. Do not clear app storage.",
                    color = Muted,
                    fontSize = 9.sp
                )
            }
        }
    }
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("JOURNAL BACKUP", color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(
                "Export a portable JSON backup or restore one from your phone. Import merges records and never deletes your existing journal.",
                color = Muted,
                fontSize = 8.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        exportBackupLauncher.launch("Gold-AI-Paper-Journal-${System.currentTimeMillis()}.json")
                    },
                    enabled = !backupBusy,
                    modifier = Modifier.weight(1f)
                ) { Text("Export JSON", color = Teal, fontSize = 9.sp) }
                OutlinedButton(
                    onClick = {
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    },
                    enabled = !backupBusy,
                    modifier = Modifier.weight(1f)
                ) { Text("Import Backup", color = GoldBright, fontSize = 9.sp) }
            }
            if (backupBusy) Text("Processing journal backup…", color = Teal, fontSize = 8.sp)
        }
    }
    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("NEW PAPER TRADE", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton("BUY", side == "BUY", Green) { side = "BUY" }
                ChoiceButton("SELL", side == "SELL", Red) { side = "SELL" }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Timeframes.forEach { ChoiceButton(it, timeframe == it, Teal) { timeframe = it } }
            }
            NumberField("Entry price", entry) { entry = it }
            NumberField("Stop-loss price", stop) { stop = it }
            NumberField("Take-profit price", target) { target = it }
            Button(
                onClick = {
                    val e = number(entry)
                    val s = number(stop)
                    val t = number(target)
                    val valid = e.isFinite() && s.isFinite() && t.isFinite() &&
                        e > 0 && s > 0 && t > 0 &&
                        if (side == "BUY") s < e && t > e else s > e && t < e
                    if (!valid) {
                        message = "Check prices: BUY requires SL below entry and TP above; SELL is the reverse."
                    } else {
                        val updated = JournalRepository.add(
                            context,
                            PaperTrade(System.currentTimeMillis(), side, timeframe, e, s, t, System.currentTimeMillis(), "OPEN")
                        )
                        onChanged(updated)
                        entry = ""; stop = ""; target = ""
                        message = "Paper setup saved on this device."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Paper Setup") }
            message?.let {
                val successful = it.startsWith("Paper setup saved") || it.startsWith("Backup exported") || it.startsWith("Backup merged")
                Text(it, color = if (successful) Teal else Warning, fontSize = 9.sp)
            }
            Text("Entries are stored locally on this phone. No broker order is sent.", color = Muted, fontSize = 8.sp)
        }
    }
    SectionHeading("Trade Journal", "${entries.size} recorded setups")
    if (entries.isEmpty()) {
        EmptyState("Your journal is empty", "Save a paper setup above. Mark it as a win or loss only after you have reviewed its outcome.")
    } else {
        entries.take(30).forEach { trade ->
            TradeRow(trade) { id, won ->
                onChanged(JournalRepository.setOutcome(context, id, if (won) "WIN" else "LOSS"))
            }
        }
    }
}

@Composable
private fun TradeRow(trade: PaperTrade, onOutcome: ((Long, Boolean) -> Unit)?) {
    CardSurface {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusTag(trade.side, trade.side == "BUY")
                Spacer(Modifier.width(7.dp))
                Text("XAUUSD  ${trade.timeframe}", color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.weight(1f))
                Text(trade.outcome, color = when (trade.outcome) { "WIN" -> Teal; "LOSS" -> Red; else -> Warning }, fontWeight = FontWeight.Bold, fontSize = 9.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniMetric("ENTRY", price(trade.entry), Modifier.weight(1f))
                MiniMetric("STOP LOSS", price(trade.stopLoss), Modifier.weight(1f))
                MiniMetric("TAKE PROFIT", price(trade.takeProfit), Modifier.weight(1f))
            }
            if (trade.isClosed) {
                ResultLine("Recorded result", trade.resultPips?.let { String.format(Locale.US, "%+.1f pips (0.01 step)", it) } ?: "—")
            } else if (onOutcome != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedButton(onClick = { onOutcome(trade.id, true) }, modifier = Modifier.weight(1f)) { Text("Mark Win", color = Teal, fontSize = 10.sp) }
                    OutlinedButton(onClick = { onOutcome(trade.id, false) }, modifier = Modifier.weight(1f)) { Text("Mark Loss", color = Red, fontSize = 10.sp) }
                }
            }
            Text(formatDate(trade.createdAt), color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun StatsScreen(entries: List<PaperTrade>, trackedSignals: List<TrackedSignalRecord>) {
    var period by remember { mutableStateOf("30D") }
    val today = LocalDate.now()
    val filtered = remember(entries, period, today) { entries.filter { trade ->
        val date = Instant.ofEpochMilli(trade.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
        when (period) {
            "Today" -> date == today
            "Yesterday" -> date == today.minusDays(1)
            "7D" -> !date.isBefore(today.minusDays(6))
            "90D" -> !date.isBefore(today.minusDays(89))
            "YTD" -> date.year == today.year
            "30D" -> !date.isBefore(today.minusDays(29))
            else -> true
        }
    }
    }
    val closed = filtered.filter { it.isClosed }
    val wins = closed.filter { it.outcome == "WIN" }
    val losses = closed.filter { it.outcome == "LOSS" }
    val open = filtered.count { it.outcome == "OPEN" }
    val winRate = if (closed.isNotEmpty()) wins.size.toDouble() / closed.size else 0.0
    val netPips = closed.sumOf { it.resultPips ?: 0.0 }
    val winningPips = wins.sumOf { it.resultPips ?: 0.0 }
    val losingPips = abs(losses.sumOf { it.resultPips ?: 0.0 })
    val profitFactor = if (losingPips > 0.0) winningPips / losingPips else null
    val buyCount = filtered.count { it.side == "BUY" }
    val sellCount = filtered.count { it.side == "SELL" }
    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Analysis Journal — Stats", color = White, fontSize = if (compactDisplay()) 15.sp else 18.sp, fontWeight = FontWeight.Black)
                Text("PAPER TRADING  •  ACTUAL LOCAL RECORDS", color = Muted, fontSize = 8.sp, letterSpacing = 0.8.sp)
            }
            StatusTag("PAPER / DEMO", false)
        }
        SignalOutcomeStatsCard(trackedSignals)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("7D", "30D", "90D", "YTD", "Total", "Today", "Yesterday").forEach { TabPill(it, period == it) { period = it } }
        }
        CardSurface {
            Row(Modifier.fillMaxWidth().padding(11.dp), horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                MiniMetric("IDEAS", filtered.size.toString(), Modifier.weight(.7f))
                MiniMetric("NET PIPS", if (closed.isNotEmpty()) String.format(Locale.US, "%+.1f", netPips) else "—", Modifier.weight(1.2f))
                MiniMetric("OUTCOMES", "${wins.size}W / ${losses.size}L", Modifier.weight(1.3f))
                MiniMetric("WIN RATE", if (closed.isEmpty()) "—" else String.format(Locale.US,"%.1f%%",winRate*100), Modifier.weight(1f))
            }
        }
        JournalPerformanceChart(closed)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) {
                CardSurface {
                    Column(Modifier.padding(10.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text("Idea Distribution",color=White,fontSize=12.sp,fontWeight=FontWeight.Bold)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp),contentAlignment=Alignment.Center) {
                                Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                                    val ring = Stroke(7.dp.toPx())
                                    drawCircle(if(filtered.isEmpty()) Border else Gold, style=ring)
                                    drawArc(Teal,-90f,360f*buyCount/filtered.size.coerceAtLeast(1),false,style=ring)
                                }
                                Text(filtered.size.toString(),color=White,fontSize=11.sp)
                            }
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text("BUY  $buyCount",color=Teal,fontSize=9.sp)
                                Text("SELL  $sellCount",color=Gold,fontSize=9.sp)
                            }
                        }
                        Text("$open open • ${closed.size} closed",color=Muted,fontSize=9.sp)
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                CardSurface {
                    Column(Modifier.padding(10.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text("Recent Performance",color=White,fontSize=12.sp,fontWeight=FontWeight.Bold)
                        listOf(7L,30L,90L).forEach { days ->
                            val results = entries.filter { it.isClosed && !Instant.ofEpochMilli(it.createdAt).atZone(ZoneId.systemDefault()).toLocalDate().isBefore(today.minusDays(days-1)) }
                            val total = results.sumOf { it.resultPips ?: 0.0 }
                            Row {
                                Text("${days}D",Modifier.weight(1f),color=Muted,fontSize=9.sp)
                                Text(if(results.isEmpty()) "—" else String.format(Locale.US,"%+.1f pips",total),color=if(total<0) Gold else Teal,fontSize=10.sp)
                            }
                        }
                    }
                }
            }
        }
        CardSurface {
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text("Journal Insight", color=GoldBright,fontWeight=FontWeight.Bold,fontSize=12.sp)
                Text("Profit factor  ${profitFactor?.let { String.format(Locale.US,"%.2f",it) } ?: "—"}   •   $period",color=White,fontSize=11.sp)
                Text("Only closed paper setups count toward performance. Periods use the date each idea was recorded.",color=Muted,fontSize=9.sp)
            }
        }
        SectionHeading("Recent Journal Entries", "${filtered.size} saved paper setups")
        if (filtered.isEmpty()) {
            EmptyState("No journal data for this period", "Record paper setups in Tools → Trade Journal. Statistics will update automatically.")
        } else {
            filtered.sortedByDescending { it.createdAt }.take(15).forEach { TradeRow(it, onOutcome = null) }
        }
        Text("This is a paper-trading / analysis journal for educational purposes only. It does not guarantee future results, returns or profitability.", color = Muted, fontSize = 8.sp)
    }
}

@Composable
private fun SignalOutcomeStatsCard(records: List<TrackedSignalRecord>) {
    val pending = records.count { it.outcome == TrackedSignalOutcome.PENDING }
    val wins = records.count { it.outcome == TrackedSignalOutcome.WIN }
    val losses = records.count { it.outcome == TrackedSignalOutcome.LOSS }
    val resolved = wins + losses
    val ambiguous = records.count { it.outcome == TrackedSignalOutcome.AMBIGUOUS }
    val excluded = records.count { it.outcome == TrackedSignalOutcome.DATA_GAP || it.outcome == TrackedSignalOutcome.EXPIRED }
    val observedRate = if (resolved >= 30) wins.toDouble() / resolved.toDouble() * 100.0 else null
    CardSurface {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("AUTO SIGNAL TRACKING", color = GoldBright, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text("Separate from the manual Trade Journal. Outcomes are evaluated from subsequent validated M5 public-reference candles.", color = Muted, fontSize = 8.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniMetric("PENDING", pending.toString(), Modifier.weight(1f))
                MiniMetric("WINS", wins.toString(), Modifier.weight(1f))
                MiniMetric("LOSSES", losses.toString(), Modifier.weight(1f))
                MiniMetric("AMBIGUOUS", ambiguous.toString(), Modifier.weight(1f))
            }
            Text(
                observedRate?.let { "Observed hit rate ${String.format(Locale.US, "%.1f", it)}% • $resolved resolved WIN/LOSS records." }
                    ?: "No hit rate shown: $resolved resolved WIN/LOSS records; at least 30 are required.",
                color = White,
                fontSize = 9.sp
            )
            Text("${records.size} tracked • $excluded expired or excluded by data quality. No broker executions or win-rate guarantees.", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun JournalPerformanceChart(entries: List<PaperTrade>) {
    val cumulative = remember(entries) {
        var running = 0.0
        entries.sortedBy { it.createdAt }.mapNotNull { trade ->
            trade.resultPips?.let {
                running += it
                running
            }
        }
    }
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("PERFORMANCE  •  PAPER JOURNAL", color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    Text("CUMULATIVE PIPS FROM CLOSED RECORDS", color = Muted, fontSize = 8.sp, letterSpacing = 0.6.sp)
                }
                Text(
                    cumulative.lastOrNull()?.let { String.format(Locale.US, "%+.1f", it) + " pips" } ?: "NO DATA",
                    color = if ((cumulative.lastOrNull() ?: 0.0) >= 0.0) Teal else Red,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (cumulative.isEmpty()) {
                Text("No closed results yet. Mark saved paper setups as WIN or LOSS to populate this chart. No example performance is shown.", color = Muted, fontSize = 8.sp)
            } else {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .background(Color(0xFF07151C), RoundedCornerShape(12.dp))
                        .padding(9.dp)
                ) {
                    val low = minOf(0.0, cumulative.minOrNull() ?: 0.0)
                    val high = maxOf(0.0, cumulative.maxOrNull() ?: 0.0)
                    val range = (high - low).coerceAtLeast(1.0)
                    val xStep = if (cumulative.size > 1) size.width / (cumulative.size - 1) else 0f
                    fun y(value: Double): Float = size.height - (((value - low) / range).toFloat() * size.height)
                    for (i in 0..3) {
                        val gy = size.height * i / 3f
                        drawLine(Border.copy(alpha = 0.65f), Offset(0f, gy), Offset(size.width, gy), 0.8f)
                    }
                    if (cumulative.size == 1) {
                        drawCircle(Teal, 4.5f, Offset(size.width / 2f, y(cumulative.first())))
                    } else {
                        val area = androidx.compose.ui.graphics.Path().apply {
                            moveTo(0f,size.height)
                            cumulative.forEachIndexed { i,v -> lineTo(i*xStep,y(v)) }
                            lineTo(size.width,size.height)
                            close()
                        }
                        drawPath(area, Brush.verticalGradient(listOf(Teal.copy(alpha=.36f), Color.Transparent)))
                        for (i in 1 until cumulative.size) {
                            drawLine(
                                if (cumulative[i] >= cumulative[i - 1]) Teal else GoldBright,
                                Offset(xStep * (i - 1), y(cumulative[i - 1])),
                                Offset(xStep * i, y(cumulative[i])),
                                2.3f
                            )
                        }
                        drawCircle(Teal, 4.5f, Offset(xStep * (cumulative.size - 1), y(cumulative.last())))
                    }
                }
            }
        }
    }
}

@Composable
private fun WinRateDonut(winRate: Float, hasClosed: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val stroke = 13.dp.toPx()
        drawArc(
            color = Border,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(stroke)
        )
        if (hasClosed) {
            drawArc(
                color = Teal,
                startAngle = -90f,
                sweepAngle = 360f * winRate.coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(stroke)
            )
            drawArc(
                color = Red,
                startAngle = -90f + 360f * winRate.coerceIn(0f, 1f),
                sweepAngle = 360f * (1f - winRate.coerceIn(0f, 1f)),
                useCenter = false,
                style = Stroke(stroke)
            )
        }
    }
}

@Composable
private fun NewsScreen(
    events: List<CalendarEvent>,
    fetchedAtEpochMillis: Long?,
    nowEpochMillis: Long,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit
) {
    val highCount = events.count { it.impact == "High" }
    val mediumCount = events.count { it.impact == "Medium" }
    val feedAgeMillis = CalendarFreshnessPolicy.ageMillis(fetchedAtEpochMillis, nowEpochMillis)
    val feedFresh = CalendarFreshnessPolicy.isFresh(fetchedAtEpochMillis, nowEpochMillis)
    fun eventCount(count: Int) = if (events.isEmpty() && (!feedFresh || error != null || isLoading)) "—" else count.toString()
    val feedAgeLabel = when {
        feedAgeMillis == null -> "Not refreshed yet"
        feedAgeMillis < 60_000L -> "Updated just now"
        feedAgeMillis < 60L * 60L * 1_000L -> "Updated ${feedAgeMillis / 60_000L} min ago"
        else -> "Updated ${feedAgeMillis / (60L * 60L * 1_000L)} h ago"
    }
    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Market News & Calendar", color = White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text("USD economic events relevant to XAUUSD", color = Muted, fontSize = 8.sp)
            }
            TextButton(onClick = onRefresh) { Text("↻ REFRESH", color = GoldBright, fontSize = 8.sp, fontWeight = FontWeight.Bold) }
        }
        CardSurface {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = GoldBright, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("EVENT IMPACT SNAPSHOT", color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    StatusTag("CALENDAR ONLY", false)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MiniMetric("HIGH IMPACT", eventCount(highCount), Modifier.weight(1f))
                    MiniMetric("MEDIUM IMPACT", eventCount(mediumCount), Modifier.weight(1f))
                    MiniMetric("USD EVENTS", eventCount(events.size), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().height(8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (highCount > 0) Box(Modifier.weight(highCount.toFloat()).fillMaxSize().background(Red, RoundedCornerShape(8.dp)))
                    if (mediumCount > 0) Box(Modifier.weight(mediumCount.toFloat()).fillMaxSize().background(GoldBright, RoundedCornerShape(8.dp)))
                    if (events.size - highCount - mediumCount > 0) {
                        Box(Modifier.weight((events.size - highCount - mediumCount).toFloat()).fillMaxSize().background(Teal, RoundedCornerShape(8.dp)))
                    }
                    if (events.isEmpty()) Box(Modifier.fillMaxWidth().fillMaxSize().background(Border, RoundedCornerShape(8.dp)))
                }
                Text("Impact mix describes calendar labels only. It is not bullish/bearish sentiment or a price forecast.", color = Muted, fontSize = 8.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("LAST SUCCESSFUL REFRESH  •  $feedAgeLabel", color = if (feedFresh) Muted else Warning, fontSize = 8.sp, modifier = Modifier.weight(1f))
                    StatusTag(
                        when {
                            fetchedAtEpochMillis == null -> "NO DATA"
                            feedFresh -> "FRESH"
                            else -> "STALE"
                        },
                        feedFresh
                    )
                }
                if (isLoading && events.isNotEmpty()) Text("Refreshing calendar…", color = Teal, fontSize = 8.sp)
                if (error != null && events.isNotEmpty()) {
                    Text("Refresh failed. Showing the last successful snapshot: $error", color = Warning, fontSize = 8.sp)
                }
            }
        }
        SectionHeading("Upcoming USD Events", "${events.size} events in the current verified feed")
        when {
            isLoading && events.isEmpty() -> EmptyState("Loading calendar", "Fetching this week's USD economic events.", loading = true)
            events.isEmpty() && feedFresh && error == null -> EmptyState("No relevant scheduled events", "The verified weekly response contains no USD high- or medium-impact events in the supported time window.", icon = Icons.Outlined.CalendarToday)
            events.isEmpty() -> EmptyState("Calendar unavailable", error ?: "No verified events are available. Refresh to try again.", icon = Icons.Outlined.CalendarToday)
            else -> events.forEach { event -> CalendarEventCard(event) }
        }
        Text("Source: public Forex Factory weekly JSON feed via Fair Economy. Times use your phone's local timezone. Confirm important releases with the official issuer; schedules can change.", color = Muted, fontSize = 8.sp)
    }
}

@Composable
private fun CalendarEventCard(event: CalendarEvent) {
    CardSurface {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(68.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(formatEventTime(event.timestampMillis), color = White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text(formatEventDate(event.timestampMillis), color = Muted, fontSize = 8.sp)
                Surface(
                    color = if (event.impact == "High") Color(0xFF642B30) else Color(0xFF65502A),
                    shape = RoundedCornerShape(7.dp),
                    border = androidx.compose.foundation.BorderStroke(0.7.dp, if (event.impact == "High") Red.copy(alpha = 0.7f) else Gold.copy(alpha = 0.7f))
                ) {
                    Text(
                        event.impact.uppercase(),
                        color = if (event.impact == "High") Color(0xFFFFA0A0) else GoldBright,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(event.title, color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Text("${event.currency}  •  Forecast: ${event.forecast}  •  Previous: ${event.previous}", color = Muted, fontSize = 8.sp)
                if (event.actual != "—") Text("Actual: ${event.actual}", color = Teal, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("♧", color = GoldBright, fontSize = 17.sp)
        }
    }
}

@Composable
private fun ChoiceButton(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        color = if (selected) accent.copy(alpha = 0.18f) else PanelAlt,
        shape = RoundedCornerShape(9.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) accent else Border)
    ) {
        Text(label, color = if (selected) accent else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
    }
}

@Composable
private fun NumberField(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValue(text.filter { it.isDigit() || it == '.' || it == '-' }) },
        label = { Text(label, fontSize = 10.sp) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ResultLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 9.sp)
        Text(value, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, fontSize = 8.sp, letterSpacing = 0.45.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InsightTile(label: String, value: String, positive: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = PanelAlt,
        shape = RoundedCornerShape(15.dp),
        border = androidx.compose.foundation.BorderStroke(0.9.dp, Border.copy(alpha = 0.9f))
    ) {
        Row(Modifier.background(Brush.linearGradient(listOf(Color(0xFF123337), PanelAlt, Color(0xFF082625))))
            .heightIn(min=46.dp).padding(vertical = 7.dp, horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(
                imageVector = when (label) {
                    "TREND" -> Icons.Outlined.ShowChart
                    "MOMENTUM" -> Icons.Outlined.Timeline
                    "HIGH (M5)", "LOW (M5)" -> Icons.Outlined.BarChart
                    else -> Icons.Outlined.Security
                },
                contentDescription = label,
                tint = if (positive) Teal else GoldBright,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(label, color = Muted, fontSize = 8.sp, maxLines = 1)
                Text(value, color = if (positive) Teal else if (label=="VOLATILITY") GoldBright else White,
                    fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Surface(modifier = modifier, color = Panel, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, color = Muted, fontSize = 9.sp, letterSpacing = 0.35.sp)
            Text(value, color = if (label == "NET PIPS" && value.startsWith("+")) Teal else White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun LegendDot(label: String, count: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(Modifier.size(7.dp), color = color, shape = CircleShape) {}
        Text(label, color = Muted, fontSize = 9.sp, modifier = Modifier.weight(1f))
        Text(count.toString(), color = White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatusTag(label: String, positive: Boolean) {
    Surface(
        color = if (positive) TealDark.copy(alpha = 0.40f) else Color(0xFF4A391D).copy(alpha = 0.62f),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(0.9.dp, if (positive) Teal else Gold)
    ) {
        Text(label, color = if (positive) Teal else GoldBright, fontSize = 8.sp, letterSpacing = 0.35.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.width(4.dp).height(35.dp),
            color = GoldBright,
            shape = RoundedCornerShape(5.dp)
        ) {}
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = White, fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 0.05.sp)
            Text(subtitle, color = Muted, fontSize = 11.sp, letterSpacing = 0.2.sp)
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String, loading: Boolean = false, icon: ImageVector = Icons.Outlined.History) {
    CardSurface {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(modifier = Modifier.size(48.dp), color = GoldPanel, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Gold.copy(alpha = 0.65f))) {
                Box(contentAlignment = Alignment.Center) {
                    if (loading) CircularProgressIndicator(Modifier.size(24.dp), color = Teal, strokeWidth = 2.dp)
                    else Icon(icon, contentDescription = null, tint = GoldBright, modifier = Modifier.size(25.dp))
                }
            }
            Text(title, color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(body, color = Muted, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun GoldButton(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(50.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(17.dp),
        color = GoldBright,
        border = androidx.compose.foundation.BorderStroke(1.dp, GoldBright),
        shadowElevation = 4.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(listOf(Color(0xFFB77A24), GoldBright, Color(0xFFFFE596), Gold, Color(0xFFBF852F)))),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = Color(0xFF17130A), fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 0.35.sp)
        }
    }
}

@Composable
private fun ChartPlaceholder(message: String, loading: Boolean = false) {
    Box(
        Modifier.fillMaxWidth().height(210.dp).background(PanelAlt, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (loading) CircularProgressIndicator(Modifier.size(26.dp), color = Teal, strokeWidth = 2.dp)
            else Icon(Icons.Outlined.CandlestickChart, null, tint = GoldBright)
            Text(message, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun FeatureStrip() {
    val features = listOf(
        Triple("AI ANALYSIS", Icons.Outlined.ShowChart, "Raw price action"),
        Triple("CHARTING", Icons.Outlined.Timeline, "Live reference data"),
        Triple("ZONE TOOLS", Icons.Outlined.Security, "FVG and OB context"),
        Triple("ANALYTICS", Icons.Outlined.BarChart, "Paper performance"),
        Triple("MARKET NEWS", Icons.Outlined.Article, "USD event calendar"),
        Triple("PAPER ONLY", Icons.Outlined.History, "No broker execution")
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        features.forEach { feature ->
            Surface(
                color = PanelAlt,
                shape = RoundedCornerShape(15.dp),
                border = androidx.compose.foundation.BorderStroke(0.8.dp, Border)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(feature.second, contentDescription = feature.first, tint = GoldBright, modifier = Modifier.size(21.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(feature.first, color = White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        Text(feature.third, color = Muted, fontSize = 8.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CardSurface(content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(listOf(Gold, Border, GoldBright, Border, Border, Gold))),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0D3133), Panel, Color(0xFF001215), Color(0xFF092523))
                    )
                )
        ) {
            content()
        }
    }
}

private fun formatAge(seconds: Long?): String {
    if (seconds == null) return "N/A"
    return when {
        seconds < 60L -> "${seconds}s"
        seconds < 3_600L -> "${seconds / 60L}m"
        seconds < 86_400L -> "${seconds / 3_600L}h ${(seconds % 3_600L) / 60L}m"
        else -> "${seconds / 86_400L}d ${(seconds % 86_400L) / 3_600L}h"
    }
}

private fun number(value: String): Double = value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0

private fun price(value: Double): String = String.format(Locale.US, "%,.2f", value)

private fun percent(value: Double): String = String.format(Locale.US, "%+.2f%%", value)

private fun formatDate(epochMillis: Long): String = runCatching {
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))
}.getOrDefault("")

private fun formatEventTime(epochMillis: Long): String = runCatching {
    DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))
}.getOrDefault("--:--")

private fun formatEventDate(epochMillis: Long): String = runCatching {
    DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))
}.getOrDefault("Date N/A")
