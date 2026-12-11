package com.goldai.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val Background = Color(0xFF07131B)
private val Panel = Color(0xFF10232D)
private val PanelAlt = Color(0xFF0B1C25)
private val Gold = Color(0xFFE7B85B)
private val Teal = Color(0xFF40D6C2)
private val Muted = Color(0xFF8DA3AD)
private val White = Color(0xFFF4F7F8)
private val Warning = Color(0xFFFFC56A)
private val Red = Color(0xFFE76B6B)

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
    var selectedTab by remember { mutableStateOf("Overview") }
    var quote by remember { mutableStateOf<SpotQuote?>(null) }
    var quoteError by remember { mutableStateOf<String?>(null) }
    var candles by remember { mutableStateOf<List<PriceCandle>>(emptyList()) }
    var chartError by remember { mutableStateOf<String?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isChartLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tabs = listOf("Overview", "Analysis", "History", "Settings")

    suspend fun refreshQuote() {
        isRefreshing = true
        try {
            quote = withContext(Dispatchers.IO) { MarketDataRepository.fetchSpotQuote() }
            quoteError = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            quoteError = error.message ?: "Unable to reach the public gold-price feed."
        } finally {
            isRefreshing = false
        }
    }

    suspend fun refreshChart() {
        isChartLoading = true
        try {
            candles = withContext(Dispatchers.IO) { MarketDataRepository.fetchFiveMinuteCandles() }
            chartError = if (candles.isEmpty()) "The provider has not returned any 5-minute candles." else null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            chartError = error.message ?: "Unable to load chart data."
        } finally {
            isChartLoading = false
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            refreshQuote()
            delay(30_000L)
        }
    }

    LaunchedEffect(Unit) {
        refreshChart()
        while (isActive) {
            delay(5 * 60_000L)
            refreshChart()
        }
    }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = {
                            Text(
                                text = when (tab) {
                                    "Overview" -> "⌂"
                                    "Analysis" -> "◈"
                                    "History" -> "◷"
                                    else -> "⚙"
                                },
                                fontSize = 18.sp
                            )
                        },
                        label = { Text(tab, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Header()
            when (selectedTab) {
                "Overview" -> OverviewContent(
                    quote = quote,
                    quoteError = quoteError,
                    candles = candles,
                    chartError = chartError,
                    isChartLoading = isChartLoading,
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        scope.launch {
                            refreshQuote()
                            refreshChart()
                        }
                    }
                )
                "Analysis" -> AnalysisContent(quote, candles, chartError, isChartLoading)
                "History" -> HistoryContent()
                "Settings" -> SettingsContent(quote)
            }
            Text(
                text = "ANALYSIS ONLY  •  BROKER EXECUTION DISABLED",
                color = Muted,
                fontSize = 9.sp,
                letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text("GOLD AI", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text("QUANTITATIVE MARKET INTELLIGENCE", color = Muted, fontSize = 9.sp, letterSpacing = 1.3.sp)
        }
        Surface(color = Panel, shape = RoundedCornerShape(20.dp)) {
            Text("PAPER MODE", color = Teal, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OverviewContent(
    quote: SpotQuote?,
    quoteError: String?,
    candles: List<PriceCandle>,
    chartError: String?,
    isChartLoading: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    MarketQuoteCard(quote, quoteError, isRefreshing, onRefresh)
    MarketChartCard(candles, chartError, isChartLoading)

    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("AI SIGNAL ENGINE", color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("WAIT", color = Gold, fontSize = 31.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "Market data is connected, but validated signal logic is not implemented yet. Gold AI will not invent BUY or SELL calls.",
                color = Muted,
                fontSize = 11.sp
            )
            HorizontalDivider(color = Color(0xFF29404B))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("CONFIDENCE", "—")
                Metric("TIMEFRAME", "M5")
                Metric("MODEL", "Not trained")
            }
        }
    }
}

@Composable
private fun MarketQuoteCard(
    quote: SpotQuote?,
    quoteError: String?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("XAUUSD  /  GOLD", color = White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("SPOT", color = Gold, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }

            val statusText = when {
                quote == null -> "● CONNECTING TO PUBLIC FEED"
                quote.isFresh -> "● FRESH REFERENCE DATA"
                else -> "● STALE DATA — CHECK TIMESTAMP"
            }
            val statusColor = when {
                quote == null -> Warning
                quote.isFresh -> Teal
                else -> Warning
            }
            Text(statusText, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)

            Text(
                text = quote?.let { "$" + formatPrice(it.priceUsdPerTroyOunce) } ?: "—",
                color = White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold
            )
            Text("USD PER TROY OUNCE  •  INDICATIVE SPOT MID-PRICE", color = Muted, fontSize = 9.sp)
            Text(
                text = quote?.let {
                    "Price time: ${formatTimestamp(it.asOf)}  •  Age: ${it.ageSeconds?.let { age -> "${age}s" } ?: "unknown"}"
                } ?: (quoteError ?: "Waiting for the first verified price response."),
                color = if (quoteError != null && quote == null) Warning else Muted,
                fontSize = 10.sp
            )
            HorizontalDivider(color = Color(0xFF29404B))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("QUOTE", "Spot")
                Metric("BID / ASK", "Not supplied")
                Metric("SPREAD", "N/A")
            }
            Text("Source: ${quote?.source ?: "XAUS public market-data API"}", color = Muted, fontSize = 9.sp)
            Button(onClick = onRefresh, enabled = !isRefreshing, modifier = Modifier.fillMaxWidth()) {
                Text(if (isRefreshing) "Refreshing…" else "Refresh Market Data")
            }
            Text("The public spot quote is indicative, not a broker-dealable XAUUSD price.", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun MarketChartCard(
    candles: List<PriceCandle>,
    chartError: String?,
    isLoading: Boolean
) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GOLD PRICE CHART", color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("5 MIN", color = Gold, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
            when {
                candles.isNotEmpty() -> CandleChart(candles)
                isLoading -> ChartMessage("LOADING 5-MINUTE CHART…")
                else -> ChartMessage(chartError ?: "CHART DATA NOT AVAILABLE")
            }
            Text("5-minute OHLC reference chart • XAUS chart endpoint (Yahoo Finance proxy).", color = Muted, fontSize = 9.sp)
            Text("Chart prices may be delayed and are not a broker execution feed.", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun CandleChart(candles: List<PriceCandle>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .background(PanelAlt, RoundedCornerShape(12.dp))
            .padding(8.dp)
    ) {
        val visible = candles.takeLast(90)
        if (visible.isEmpty()) return@Canvas

        val minPrice = visible.minOf { it.low }
        val maxPrice = visible.maxOf { it.high }
        val range = (maxPrice - minPrice).coerceAtLeast(0.01)
        val spacing = size.width / visible.size
        val bodyWidth = (spacing * 0.58f).coerceAtLeast(2f)

        fun y(price: Double): Float =
            size.height - (((price - minPrice) / range).toFloat() * size.height)

        for (line in 0..3) {
            val yLine = size.height * line / 3f
            drawLine(
                color = Color(0xFF203943),
                start = Offset(0f, yLine),
                end = Offset(size.width, yLine),
                strokeWidth = 1f
            )
        }

        visible.forEachIndexed { index, candle ->
            val x = spacing * index + spacing / 2f
            val color = if (candle.close >= candle.open) Teal else Red
            val highY = y(candle.high)
            val lowY = y(candle.low)
            val openY = y(candle.open)
            val closeY = y(candle.close)

            drawLine(
                color = color,
                start = Offset(x, highY),
                end = Offset(x, lowY),
                strokeWidth = 1.5f
            )
            val top = minOf(openY, closeY)
            val bodyHeight = maxOf(abs(closeY - openY), 2f)
            drawRect(
                color = color,
                topLeft = Offset(x - bodyWidth / 2f, top),
                size = Size(bodyWidth, bodyHeight)
            )
        }
    }
}

@Composable
private fun ChartMessage(message: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .background(PanelAlt, RoundedCornerShape(12.dp)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(message, color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun AnalysisContent(
    quote: SpotQuote?,
    candles: List<PriceCandle>,
    chartError: String?,
    isChartLoading: Boolean
) {
    PageTitle("Market Analysis", "Read-only XAUUSD market workspace")
    MarketChartCard(candles, chartError, isChartLoading)
    InfoCard(
        "Reference price",
        quote?.let {
            "$" + formatPrice(it.priceUsdPerTroyOunce) + " USD per troy ounce. " +
                if (it.isFresh) "Provider data is currently marked fresh." else "Provider data is stale or its age could not be verified."
        } ?: "No verified spot price has been received."
    )
    InfoCard("Signal status", "WAIT — quantitative signal rules and validation are not implemented. A price feed alone is not a BUY or SELL signal.")
    InfoCard("Data limitation", "The spot endpoint provides an indicative mid-market reference price. It does not provide broker bid, ask, spread, tick-by-tick execution prices or guaranteed M5 CFD candles.")
}

@Composable
private fun HistoryContent() {
    PageTitle("Signal History", "Paper research journal")
    InfoCard("No recorded signals", "Signal history will populate after the signal engine and paper-journal functions are implemented. No sample trades or performance figures are presented as real results.")
}

@Composable
private fun SettingsContent(quote: SpotQuote?) {
    PageTitle("Settings", "Application configuration")
    InfoCard("Instrument", "XAUUSD — Gold")
    InfoCard("Operating mode", "Analysis and paper research only. Live broker execution is disabled.")
    InfoCard("Spot data provider", "XAUS public API — no API key required. Spot data is refreshed in the foreground about every 30 seconds and may be cached by the provider.")
    InfoCard("Chart provider", "XAUS chart endpoint using a Yahoo Finance proxy, requested as 5-minute OHLC reference data.")
    InfoCard("Feed status", quote?.let { if (it.isFresh) "Fresh reference quote; age ${it.ageSeconds ?: "unknown"} seconds." else "Stale or unverified quote; do not treat it as live." } ?: "Not connected.")
    InfoCard("Background operation", "Continuous background polling is not enabled in this stage. Updates run while Gold AI is open.")
    InfoCard("App version", "0.2.0 — Stage 2 public market-data integration")
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(body, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, fontSize = 8.sp)
        Text(value, color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

private fun formatPrice(value: Double): String = String.format(Locale.US, "%,.2f", value)

private fun formatTimestamp(value: String): String = runCatching {
    val formatter = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss", Locale.US)
        .withZone(ZoneId.systemDefault())
    formatter.format(Instant.parse(value))
}.getOrDefault(value)
