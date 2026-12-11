package com.goldai.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val Background = Color(0xFF061219)
private val Panel = Color(0xFF0D2029)
private val PanelAlt = Color(0xFF091920)
private val Gold = Color(0xFFE8BD63)
private val GoldBright = Color(0xFFFFD978)
private val Teal = Color(0xFF35D6BD)
private val TealDark = Color(0xFF0B7168)
private val Muted = Color(0xFF9AAEB5)
private val White = Color(0xFFF4F7F8)
private val Warning = Color(0xFFFFC56A)
private val Red = Color(0xFFEF6666)
private val Green = Color(0xFF32D39A)
private val Border = Color(0xFF23404A)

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
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf("Outlook") }
    var selectedTimeframe by remember { mutableStateOf("M5") }
    var quote by remember { mutableStateOf<SpotQuote?>(null) }
    var quoteError by remember { mutableStateOf<String?>(null) }
    var m5Candles by remember { mutableStateOf<List<PriceCandle>>(emptyList()) }
    var chartCandles by remember { mutableStateOf<List<PriceCandle>>(emptyList()) }
    var m5Quality by remember { mutableStateOf<CandleDataQuality?>(null) }
    var chartQuality by remember { mutableStateOf<CandleDataQuality?>(null) }
    var chartError by remember { mutableStateOf<String?>(null) }
    var newsEvents by remember { mutableStateOf<List<CalendarEvent>>(emptyList()) }
    var newsError by remember { mutableStateOf<String?>(null) }
    var journalEntries by remember { mutableStateOf(JournalRepository.load(context)) }
    var quoteLoading by remember { mutableStateOf(false) }
    var chartLoading by remember { mutableStateOf(false) }
    var newsLoading by remember { mutableStateOf(false) }

    suspend fun refreshQuote() {
        quoteLoading = true
        try {
            quote = withContext(Dispatchers.IO) { MarketDataRepository.fetchSpotQuote() }
            quoteError = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            quoteError = error.message ?: "Unable to connect to the public gold-price feed."
        } finally {
            quoteLoading = false
        }
    }

    suspend fun refreshM5() {
        try {
            val snapshot = withContext(Dispatchers.IO) { MarketDataRepository.fetchCandleSnapshot("M5") }
            m5Candles = snapshot.candles
            m5Quality = snapshot.quality
            if (selectedTimeframe == "M5") {
                chartCandles = snapshot.candles
                chartQuality = snapshot.quality
                chartError = if (snapshot.candles.isEmpty()) "No 5-minute candles were returned." else null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (selectedTimeframe == "M5") chartError = error.message ?: "Chart request failed."
        }
    }

    suspend fun refreshChart(timeframe: String) {
        if (timeframe == "M5" && m5Candles.isNotEmpty()) {
            chartCandles = m5Candles
            chartQuality = m5Quality
            chartError = null
            return
        }
        chartLoading = true
        try {
            val snapshot = withContext(Dispatchers.IO) { MarketDataRepository.fetchCandleSnapshot(timeframe) }
            chartCandles = snapshot.candles
            chartQuality = snapshot.quality
            chartError = if (snapshot.candles.isEmpty()) "The provider returned no candles for $timeframe." else null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            chartError = error.message ?: "Unable to load $timeframe chart data."
        } finally {
            chartLoading = false
        }
    }

    suspend fun refreshNews() {
        newsLoading = true
        try {
            newsEvents = withContext(Dispatchers.IO) { EconomicCalendarRepository.fetchUsdEvents() }
            newsError = if (newsEvents.isEmpty()) "No USD high- or medium-impact events were returned for this week." else null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            newsError = error.message ?: "Economic calendar is unavailable."
        } finally {
            newsLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshQuote()
        refreshM5()
        while (isActive) {
            delay(60_000L)
            refreshQuote()
        }
    }

    LaunchedEffect(selectedTimeframe) {
        refreshChart(selectedTimeframe)
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == "News" && newsEvents.isEmpty()) refreshNews()
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(5 * 60_000L)
            refreshM5()
            if (selectedTimeframe != "M5") refreshChart(selectedTimeframe)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 8.dp)
        ) {
            GoldHeader(quote = quote, isLoading = quoteLoading)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                MainTabs.forEach { tab ->
                    TabPill(tab, selectedTab == tab) { selectedTab = tab }
                }
            }
            HorizontalDivider(color = Border.copy(alpha = 0.65f))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    "Outlook" -> OutlookScreen(
                        quote = quote,
                        quoteError = quoteError,
                        candles = m5Candles,
                        quality = m5Quality,
                        onRefresh = { scope.launch { refreshQuote(); refreshM5() } },
                        onSignals = { selectedTab = "Signals" }
                    )
                    "Signals" -> SignalsScreen(quote = quote, candles = chartCandles, timeframe = selectedTimeframe, dataQuality = chartQuality, onTimeframe = { selectedTimeframe = it }, journalEntries = journalEntries)
                    "Live Chart" -> LiveChartScreen(
                        quote = quote,
                        candles = chartCandles,
                        timeframe = selectedTimeframe,
                        dataQuality = chartQuality,
                        isLoading = chartLoading,
                        error = chartError,
                        onTimeframe = { selectedTimeframe = it },
                        onRefresh = { scope.launch { refreshQuote(); refreshChart(selectedTimeframe) } }
                    )
                    "Tools" -> ToolsScreen(
                        journalEntries = journalEntries,
                        onJournalChanged = { journalEntries = it },
                        onOpenNews = { selectedTab = "News" }
                    )
                    "Stats" -> StatsScreen(journalEntries)
                    "News" -> NewsScreen(
                        events = newsEvents,
                        isLoading = newsLoading,
                        error = newsError,
                        onRefresh = { scope.launch { refreshNews() } }
                    )
                }
                Text(
                    "GOLD AI  •  ANALYSIS & PAPER RESEARCH ONLY  •  NO BROKER ORDER EXECUTION",
                    color = Muted,
                    fontSize = 8.sp,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun GoldHeader(quote: SpotQuote?, isLoading: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            color = Color(0xFF211D12),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Gold.copy(alpha = 0.65f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("G", color = GoldBright, fontSize = 28.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("GOLD AI", color = GoldBright, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text("GOLD TRADING INTELLIGENCE", color = Muted, fontSize = 8.sp, letterSpacing = 1.5.sp)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val label = when {
                quote?.isFresh == true -> "● LIVE"
                quote != null -> "● STALE"
                isLoading -> "● CONNECTING"
                else -> "● OFFLINE"
            }
            Text(label, color = if (quote?.isFresh == true) Teal else Warning, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("XAUUSD", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun TabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) TealDark else Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 1.dp else 0.5.dp,
            color = if (selected) Teal else Border
        )
    ) {
        Text(
            label,
            color = if (selected) White else Muted,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun OutlookScreen(
    quote: SpotQuote?,
    quoteError: String?,
    candles: List<PriceCandle>,
    quality: CandleDataQuality?,
    onRefresh: () -> Unit,
    onSignals: () -> Unit
) {
    val context = PriceActionContextEngine.summarize(candles)
    val recentDay = candles.takeLast(288)
    val dayHigh = recentDay.maxOfOrNull { it.high }
    val dayLow = recentDay.minOfOrNull { it.low }
    val dayChange = if (recentDay.size >= 2 && recentDay.first().open > 0.0) {
        ((recentDay.last().close - recentDay.first().open) / recentDay.first().open) * 100.0
    } else null

    CardSurface {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("XAUUSD (Gold)", color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Gold / US Dollar • Indicative spot", color = Muted, fontSize = 9.sp)
                }
                StatusTag(if (quote?.isFresh == true) "LIVE" else "CHECK FEED", quote?.isFresh == true)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Au", color = GoldBright, fontSize = 42.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(quote?.let { "$" + price(it.priceUsdPerTroyOunce) } ?: "—", color = White, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    Text(
                        dayChange?.let { (if (it >= 0) "+" else "") + percent(it) + " (derived from recent 5m candles)" }
                            ?: (quoteError ?: "Waiting for verified market data"),
                        color = if ((dayChange ?: 0.0) >= 0) Teal else Red,
                        fontSize = 9.sp
                    )
                }
            }
            HorizontalDivider(color = Border)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniMetric("24H HIGH", dayHigh?.let { price(it) } ?: "—", Modifier.weight(1f))
                MiniMetric("24H LOW", dayLow?.let { price(it) } ?: "—", Modifier.weight(1f))
                MiniMetric("SPREAD", "N/A", Modifier.weight(1f))
            }
            Text("Spread is not supplied by the public spot feed. Values are not Market4You bid/ask prices.", color = Muted, fontSize = 8.sp)
            Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
                Text("↻   Refresh Gold Market")
            }
        }
    }

    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("◎", color = Teal, fontSize = 20.sp)
                Spacer(Modifier.width(8.dp))
                Text("AI MARKET OUTLOOK", color = White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                StatusTag(context?.let { it.trend.uppercase() + " BIAS" } ?: "WAITING", context != null)
            }
            Text(
                context?.summary ?: "Gold market context will appear after sufficient verified 5-minute candles are loaded.",
                color = White,
                fontSize = 11.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                InsightTile("TREND", context?.trend ?: "—", context?.trend == "Bullish", Modifier.weight(1f))
                InsightTile("MOMENTUM", context?.momentum ?: "—", context?.momentum == "Strong", Modifier.weight(1f))
                InsightTile("VOLATILITY", context?.volatility ?: "—", context?.volatility == "High", Modifier.weight(1f))
            }
            Text("Context uses recent raw OHLC price movement and candle ranges; no EMA, RSI or MACD.", color = Muted, fontSize = 8.sp)
        }
    }

    DataQualityCard(quality)

    CardSurface {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("SIGNAL STATUS", color = White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("WAIT", color = GoldBright, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("ENGINE VALIDATION PENDING", color = Warning, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Text("No unvalidated BUY/SELL recommendation is shown. The next development stage adds qualified price-action signals.", color = Muted, fontSize = 10.sp)
            GoldButton("View Latest Signals  →", onSignals)
        }
    }
}

@Composable
private fun SignalsScreen(
    quote: SpotQuote?,
    candles: List<PriceCandle>,
    timeframe: String,
    dataQuality: CandleDataQuality?,
    onTimeframe: (String) -> Unit,
    journalEntries: List<PaperTrade>
) {
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        SectionHeading("Trading Signals", "XAUUSD • Price-action setup monitor")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Timeframes.forEach {
                TabPill(it, timeframe == it) { onTimeframe(it) }
            }
        }
        DataQualityCard(dataQuality)
        val structure = remember(candles, timeframe) {
            MarketStructureEngine.analyze(candles, timeframe)
        }
        MarketStructureCard(structure)
        val zones = remember(candles, timeframe) {
            PriceZoneEngine.analyze(candles, timeframe)
        }
        PriceZonesCard(zones)
        CardSurface {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusTag("WAIT", false)
                    Spacer(Modifier.width(8.dp))
                    Text("XAUUSD  $timeframe", color = White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text("— pips", color = Muted, fontSize = 10.sp)
                }
                Text("NO QUALIFIED SIGNAL", color = GoldBright, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (quote?.isFresh == true && candles.size >= 12)
                        "Market data is available. Signal qualification and historical validation are still in development."
                    else "A fresh feed and sufficient candle history are required before a setup can be evaluated.",
                    color = Muted,
                    fontSize = 10.sp
                )
                HorizontalDivider(color = Border)
                val context = PriceActionContextEngine.summarize(candles)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniMetric("TREND", context?.trend ?: "—", Modifier.weight(1f))
                    MiniMetric("MOMENTUM", context?.momentum ?: "—", Modifier.weight(1f))
                    MiniMetric("VOLATILITY", context?.volatility ?: "—", Modifier.weight(1f))
                }
                MiniMetric("ENTRY / SL / TP", "Not generated — awaiting Stage 3 validation")
            }
        }
        SectionHeading("Signal History", "Only actual paper-journal records are shown")
        if (journalEntries.isEmpty()) {
            EmptyState("No paper trades recorded", "Use Tools → Trade Journal to record a paper setup. No sample signals or fake win-rate figures are displayed.")
        } else {
            journalEntries.take(8).forEach { TradeRow(it, onOutcome = null) }
        }
    }
}

@Composable
private fun LiveChartScreen(
    quote: SpotQuote?,
    candles: List<PriceCandle>,
    timeframe: String,
    dataQuality: CandleDataQuality?,
    isLoading: Boolean,
    error: String?,
    onTimeframe: (String) -> Unit,
    onRefresh: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("XAUUSD", color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Gold / US Dollar • Reference chart", color = Muted, fontSize = 9.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(quote?.let { price(it.priceUsdPerTroyOunce) } ?: "—", color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(if (quote?.isFresh == true) "FRESH REFERENCE" else "CHECK DATA", color = if (quote?.isFresh == true) Teal else Warning, fontSize = 8.sp)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Timeframes.forEach { TabPill(it, timeframe == it) { onTimeframe(it) } }
        }
        val zones = remember(candles, timeframe) {
            PriceZoneEngine.analyze(candles, timeframe)
        }
        CardSurface {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("◆  XAUUSD", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(timeframe, color = Teal, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    TextButton(onClick = onRefresh) { Text("↻ Refresh", color = Gold, fontSize = 10.sp) }
                }
                when {
                    candles.isNotEmpty() -> CandleChart(candles, zones.activeZones)
                    isLoading -> ChartPlaceholder("LOADING $timeframe DATA…")
                    else -> ChartPlaceholder(error ?: "CHART DATA UNAVAILABLE")
                }
                Text("Overlay: active FVG bands and candidate OB outlines; historical candles remain visible.", color = Muted, fontSize = 7.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniMetric("HIGH", candles.maxOfOrNull { it.high }?.let { price(it) } ?: "—", Modifier.weight(1f))
                    MiniMetric("LOW", candles.minOfOrNull { it.low }?.let { price(it) } ?: "—", Modifier.weight(1f))
                    MiniMetric("CANDLES", candles.size.toString(), Modifier.weight(1f))
                }
                Text("Source: XAUS public chart API. Some intervals are proxy-based and may be delayed; not a broker execution chart.", color = Muted, fontSize = 8.sp)
            }
        }
        DataQualityCard(dataQuality)
        val structure = remember(candles, timeframe) {
            MarketStructureEngine.analyze(candles, timeframe)
        }
        MarketStructureCard(structure)
        PriceZonesCard(zones)
        val context = PriceActionContextEngine.summarize(candles)
        CardSurface {
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PRICE ACTION CONTEXT", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniMetric("STRUCTURE", context?.trend ?: "—", Modifier.weight(1f))
                    MiniMetric("MOMENTUM", context?.momentum ?: "—", Modifier.weight(1f))
                    MiniMetric("RANGE", context?.let { price(it.rangeLow) + " – " + price(it.rangeHigh) } ?: "—", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MarketStructureCard(snapshot: MarketStructureSnapshot) {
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
                StatusTag(snapshot.bias.label.uppercase(), snapshot.bias == StructureBias.BULLISH)
            }
            Text(snapshot.message, color = Muted, fontSize = 9.sp)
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
                            Text("${pool.touches} confirmed swing touch(es)", color = Muted, fontSize = 7.sp)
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
            Text(snapshot.warning, color = Muted, fontSize = 7.sp)
        }
    }
}

@Composable
private fun PriceZonesCard(snapshot: PriceZoneSnapshot) {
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
                    if (snapshot.isReady) "ANALYZED" else "BUILDING",
                    snapshot.isReady
                )
            }
            Text(snapshot.message, color = Muted, fontSize = 9.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetric("RECENT DISPL.", snapshot.displacements.size.toString(), Modifier.weight(1f))
                MiniMetric(
                    "ACTIVE FVG",
                    snapshot.fairValueGaps.count { it.isActive }.toString(),
                    Modifier.weight(1f)
                )
                MiniMetric(
                    "ACTIVE OB",
                    snapshot.orderBlocks.count { it.isActive }.toString(),
                    Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = Border)
            Text("LATEST FAIR VALUE GAP", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            PriceZoneRow("FVG", snapshot.latestFairValueGap)
            HorizontalDivider(color = Border)
            Text("LATEST ORDER BLOCK CANDIDATE", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            PriceZoneRow("OB", snapshot.latestOrderBlock)
            snapshot.displacements.lastOrNull()?.let { event ->
                Text(
                    "Latest displacement: ${event.direction.label} • range/ATR ${"%.2f".format(Locale.US, event.candleRange / event.referenceAtr)}× • body ${"%.0f".format(Locale.US, event.bodyToRangeRatio * 100)}%",
                    color = GoldBright,
                    fontSize = 8.sp
                )
            }
            Text(snapshot.warning, color = Muted, fontSize = 7.sp)
            Text("Zone labels are analytical context only. No BUY/SELL signal is generated.", color = Warning, fontSize = 7.sp)
        }
    }
}

@Composable
private fun PriceZoneRow(label: String, zone: PriceZone?) {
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
                fontSize = 7.sp
            )
        }
        StatusTag(zone.status.label.uppercase(), zone.isActive)
    }
}

@Composable
private fun DataQualityCard(quality: CandleDataQuality?) {
    CardSurface {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DATA QUALITY", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                val freshness = quality?.freshness ?: CandleFreshness.NO_DATA
                StatusTag(freshness.name.replace("_", " "), freshness == CandleFreshness.RECENT)
            }
            if (quality == null) {
                Text("Waiting for a validated candle snapshot.", color = Muted, fontSize = 9.sp)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniMetric("ANALYSIS BARS", quality.analysisCandles.toString(), Modifier.weight(1f))
                    MiniMetric("REJECTED", quality.rejectedSourceCandles.toString(), Modifier.weight(1f))
                    MiniMetric("POTENTIAL GAPS", quality.potentialMissingCandles.toString(), Modifier.weight(1f))
                }
                Text(
                    "Last candle timestamp age: ${formatAge(quality.lastCandleAgeSeconds)}  •  Duplicates consolidated: ${quality.duplicateSourceCandles}",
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
            Text("RECENT is a data-age category, not a trading-signal freshness guarantee. Public feeds may be delayed.", color = Muted, fontSize = 7.sp)
        }
    }
}

@Composable
private fun CandleChart(candles: List<PriceCandle>, zones: List<PriceZone>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(PanelAlt, RoundedCornerShape(12.dp))
            .padding(8.dp)
    ) {
        val visible = candles.takeLast(75)
        if (visible.isEmpty()) return@Canvas
        val minPrice = visible.minOf { it.low }
        val maxPrice = visible.maxOf { it.high }
        val range = (maxPrice - minPrice).coerceAtLeast(0.01)
        val spacing = size.width / visible.size
        val bodyWidth = (spacing * 0.56f).coerceAtLeast(2f)
        val priceHeight = size.height * 0.82f
        val volumeHeight = size.height * 0.14f
        val maxVolume = visible.maxOfOrNull { it.volume }?.coerceAtLeast(1.0) ?: 1.0
        fun y(price: Double): Float = priceHeight - (((price - minPrice) / range).toFloat() * priceHeight)
        for (line in 0..4) {
            val yLine = priceHeight * line / 4f
            drawLine(Color(0xFF1A3540), Offset(0f, yLine), Offset(size.width, yLine), 1f)
        }

        val visibleZones = zones.filter { it.isActive && it.upperPrice >= minPrice && it.lowerPrice <= maxPrice }
        val chartZones = PriceZoneKind.values().flatMap { kind ->
            visibleZones.filter { it.kind == kind }
                .sortedByDescending { it.createdTimestampSeconds }
                .take(2)
        }
        chartZones.forEach { zone ->
                val foundIndex = visible.indexOfFirst { it.timestampSeconds >= zone.startTimestampSeconds }
                val startIndex = when {
                    foundIndex >= 0 -> foundIndex
                    zone.startTimestampSeconds < visible.first().timestampSeconds -> 0
                    else -> -1
                }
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
            val color = if (up) Teal else Red
            val highY = y(candle.high)
            val lowY = y(candle.low)
            val openY = y(candle.open)
            val closeY = y(candle.close)
            drawLine(color, Offset(x, highY), Offset(x, lowY), 1.4f)
            drawRect(
                color = color,
                topLeft = Offset(x - bodyWidth / 2f, minOf(openY, closeY)),
                size = Size(bodyWidth, maxOf(abs(closeY - openY), 2f))
            )
            val volumeBar = (candle.volume / maxVolume).toFloat() * volumeHeight
            drawRect(
                color = color.copy(alpha = 0.38f),
                topLeft = Offset(x - bodyWidth / 2f, size.height - volumeBar),
                size = Size(bodyWidth, volumeBar)
            )
        }
    }
}

@Composable
private fun ToolsScreen(
    journalEntries: List<PaperTrade>,
    onJournalChanged: (List<PaperTrade>) -> Unit,
    onOpenNews: () -> Unit
) {
    var activeTool by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading("Trading Toolkit", "Practical XAUUSD planning tools")
        if (activeTool == null) {
            val tools = listOf(
                Triple("Position Size", "◈", "Calculate risk & lot size"),
                Triple("Risk Calculator", "▤", "Plan maximum trade risk"),
                Triple("Pip Value", "▥", "Estimate value per 0.01 move"),
                Triple("R:R Calculator", "◎", "Evaluate reward to risk"),
                Triple("Trade Journal", "▣", "Track paper setups & outcomes"),
                Triple("Economic Calendar", "▦", "USD events and impact")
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
            CardSurface {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Au", color = GoldBright, fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("XAUUSD TOOLKIT", color = White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Calculators, local paper journal and event calendar.", color = Muted, fontSize = 9.sp)
                    }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { activeTool = null }) { Text("← All tools", color = Gold) }
                Text(activeTool ?: "", color = White, fontWeight = FontWeight.Bold)
            }
            when (activeTool) {
                "Position Size" -> PositionSizeTool()
                "Risk Calculator" -> RiskCalculatorTool()
                "Pip Value" -> PipValueTool()
                "R:R Calculator" -> RewardRiskTool()
                "Trade Journal" -> JournalTool(journalEntries, onJournalChanged)
            }
        }
    }
}

@Composable
private fun ToolTile(title: String, glyph: String, description: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = Panel,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Border)
    ) {
        Column(Modifier.padding(13.dp).height(92.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(glyph, color = Gold, fontSize = 21.sp)
            Text(title, color = White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            Text(description, color = Muted, fontSize = 8.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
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
private fun JournalTool(entries: List<PaperTrade>, onChanged: (List<PaperTrade>) -> Unit) {
    val context = LocalContext.current
    var side by remember { mutableStateOf("BUY") }
    var timeframe by remember { mutableStateOf("M5") }
    var entry by remember { mutableStateOf("") }
    var stop by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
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
                    val valid = e > 0 && s > 0 && t > 0 &&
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
            message?.let { Text(it, color = if (it.startsWith("Paper")) Teal else Warning, fontSize = 9.sp) }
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
private fun StatsScreen(entries: List<PaperTrade>) {
    var period by remember { mutableStateOf("Last 30 Days") }
    val today = LocalDate.now()
    val filtered = entries.filter { trade ->
        val date = Instant.ofEpochMilli(trade.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
        when (period) {
            "Today" -> date == today
            "Yesterday" -> date == today.minusDays(1)
            "Last 30 Days" -> !date.isBefore(today.minusDays(29))
            else -> true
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
    val profitFactor = if (losingPips > 0) winningPips / losingPips else null
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        SectionHeading("Performance Analytics", "Statistics from your local paper journal")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Total", "Today", "Yesterday", "Last 30 Days").forEach { TabPill(it, period == it) { period = it } }
        }
        CardSurface {
            Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(126.dp), contentAlignment = Alignment.Center) {
                    WinRateDonut(winRate.toFloat(), closed.isNotEmpty())
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (closed.isNotEmpty()) String.format(Locale.US, "%.0f%%", winRate * 100) else "—", color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Win Rate", color = Muted, fontSize = 9.sp)
                    }
                }
                Spacer(Modifier.width(13.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendDot("Wins", wins.size, Teal)
                    LegendDot("Losses", losses.size, Red)
                    LegendDot("Open", open, Gold)
                    LegendDot("Closed", closed.size, Muted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("NET PIPS", if (closed.isNotEmpty()) String.format(Locale.US, "%+.1f", netPips) else "—", Modifier.weight(1f))
            StatTile("PROFIT FACTOR", profitFactor?.let { String.format(Locale.US, "%.2f", it) } ?: "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("TRADES TRACKED", filtered.size.toString(), Modifier.weight(1f))
            StatTile("AVG WIN / LOSS", if (wins.isNotEmpty() || losses.isNotEmpty()) {
                val avgWin = if (wins.isNotEmpty()) winningPips / wins.size else 0.0
                val avgLoss = if (losses.isNotEmpty()) losses.sumOf { it.resultPips ?: 0.0 } / losses.size else 0.0
                String.format(Locale.US, "%+.1f / %+.1f", avgWin, avgLoss)
            } else "—", Modifier.weight(1f))
        }
        Text("Win rate and profit factor are calculated only from trades manually marked WIN or LOSS. Pip value uses a 0.01 XAUUSD price step.", color = Muted, fontSize = 8.sp)
        SectionHeading("Recent Results", "Recorded paper trades")
        if (filtered.isEmpty()) EmptyState("No journal data for this period", "Record paper setups in Tools → Trade Journal. Statistics will update automatically.")
        else filtered.take(15).forEach { TradeRow(it, onOutcome = null) }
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
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("High Impact News (XAUUSD)", color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("USD high- and medium-impact events • This week", color = Muted, fontSize = 9.sp)
            }
            TextButton(onClick = onRefresh) { Text("↻ Refresh", color = Gold, fontSize = 10.sp) }
        }
        CardSurface {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("NEWS SENTIMENT", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text("Event calendar only — no bullish/bearish sentiment is inferred from the event schedule.", color = Muted, fontSize = 9.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniMetric("HIGH IMPACT", events.count { it.impact == "High" }.toString(), Modifier.weight(1f))
                    MiniMetric("MEDIUM IMPACT", events.count { it.impact == "Medium" }.toString(), Modifier.weight(1f))
                    MiniMetric("USD EVENTS", events.size.toString(), Modifier.weight(1f))
                }
            }
        }
        when {
            isLoading && events.isEmpty() -> EmptyState("Loading calendar", "Fetching this week's USD economic events.")
            events.isEmpty() -> EmptyState("Calendar unavailable", error ?: "No events were returned. Refresh to try again.")
            else -> events.forEach { event ->
                CalendarEventCard(event)
            }
        }
        Text("Source: public Forex Factory weekly JSON feed via Fair Economy. Event times are converted to your phone's local timezone. Verify important releases with the official issuing institution; schedules can change.", color = Muted, fontSize = 8.sp)
    }
}

@Composable
private fun CalendarEventCard(event: CalendarEvent) {
    CardSurface {
        Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.width(67.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(formatEventTime(event.timestampMillis), color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(formatEventDate(event.timestampMillis), color = Muted, fontSize = 8.sp)
                Surface(color = if (event.impact == "High") Color(0xFF642B30) else Color(0xFF65502A), shape = RoundedCornerShape(6.dp)) {
                    Text(event.impact.uppercase(), color = if (event.impact == "High") Color(0xFFFFA0A0) else GoldBright, fontSize = 7.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(event.title, color = White, fontWeight = FontWeight.SemiBold, fontSize = 10.sp)
                Text("${event.currency}  •  Forecast: ${event.forecast}  •  Previous: ${event.previous}", color = Muted, fontSize = 8.sp)
                if (event.actual != "—") Text("Actual: ${event.actual}", color = Teal, fontSize = 8.sp)
            }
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
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = Muted, fontSize = 7.sp, letterSpacing = 0.4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InsightTile(label: String, value: String, positive: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = PanelAlt,
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(0.6.dp, Border)
    ) {
        Column(Modifier.padding(vertical = 10.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(when (label) { "TREND" -> "↗"; "MOMENTUM" -> "▥"; else -> "∿" }, color = if (positive) Teal else Gold, fontSize = 17.sp)
            Text(label, color = Muted, fontSize = 7.sp)
            Text(value, color = if (positive) Teal else White, fontWeight = FontWeight.Bold, fontSize = 9.sp)
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Surface(modifier = modifier, color = Panel, shape = RoundedCornerShape(12.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, color = Muted, fontSize = 8.sp)
            Text(value, color = if (label == "NET PIPS" && value.startsWith("+")) Teal else White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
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
        color = if (positive) TealDark.copy(alpha = 0.45f) else Color(0xFF5A4727).copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(0.7.dp, if (positive) Teal else Gold)
    ) {
        Text(label, color = if (positive) Teal else GoldBright, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 9.sp)
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    CardSurface {
        Column(Modifier.fillMaxWidth().padding(17.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("◇", color = Gold, fontSize = 23.sp)
            Text(title, color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(body, color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun GoldButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Text(label, color = Color(0xFF17130A), fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }
}

@Composable
private fun ChartPlaceholder(message: String) {
    Box(
        Modifier.fillMaxWidth().height(210.dp).background(PanelAlt, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(message, color = Muted, fontSize = 9.sp)
    }
}

@Composable
private fun CardSurface(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(0.7.dp, Border)
    ) { content() }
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
