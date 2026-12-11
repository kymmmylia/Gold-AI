package com.goldai.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF07131B)
private val Panel = Color(0xFF10232D)
private val PanelAlt = Color(0xFF0B1C25)
private val Gold = Color(0xFFE7B85B)
private val Teal = Color(0xFF40D6C2)
private val Muted = Color(0xFF8DA3AD)
private val White = Color(0xFFF4F7F8)
private val Warning = Color(0xFFFFC56A)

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
    val tabs = listOf("Overview", "Analysis", "History", "Settings")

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
                "Overview" -> OverviewContent()
                "Analysis" -> AnalysisContent()
                "History" -> HistoryContent()
                "Settings" -> SettingsContent()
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
private fun OverviewContent() {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("XAUUSD  /  GOLD", color = White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("M5", color = Gold, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("●", color = Warning, fontSize = 11.sp)
                Spacer(Modifier.width(7.dp))
                Text("MARKET FEED NOT CONNECTED", color = Warning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text("—", color = White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text("Live price will appear after a verified data source is connected.", color = Muted, fontSize = 11.sp)
            HorizontalDivider(color = Color(0xFF29404B))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("24H CHANGE", "—")
                Metric("BID / ASK", "—")
                Metric("SPREAD", "—")
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("AI SIGNAL ENGINE", color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("WAIT", color = Gold, fontSize = 31.sp, fontWeight = FontWeight.ExtraBold)
            Text("No validated signal — waiting for verified market data.", color = Muted, fontSize = 11.sp)
            HorizontalDivider(color = Color(0xFF29404B))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("CONFIDENCE", "—")
                Metric("TIMEFRAME", "M5")
                Metric("MODEL", "Not trained")
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("MARKET STRUCTURE", color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("Chart and structure analysis are awaiting a live XAUUSD feed.", color = Muted, fontSize = 11.sp)
            Column(
                Modifier.fillMaxWidth().height(120.dp).background(PanelAlt, RoundedCornerShape(12.dp)),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("NO MARKET DATA", color = Muted, fontSize = 11.sp, letterSpacing = 1.sp)
                Text("Chart will initialise when feed is available.", color = Muted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun AnalysisContent() {
    PageTitle("Market Analysis", "Quantitative analysis workspace")
    InfoCard("Signal status", "WAIT — no live feed connected. The app will not invent BUY or SELL signals.")
    InfoCard("Technical context", "Structure, volatility, momentum and multi-timeframe analysis modules are not connected yet.")
    InfoCard("Model qualification", "Model status: NOT TRAINED. Real historical XAUUSD data and validation are required.")
}

@Composable
private fun HistoryContent() {
    PageTitle("Signal History", "Persistent signal journal")
    InfoCard("No recorded signals", "The journal will populate after the feed and signal engine are implemented. No sample trades are presented as real results.")
}

@Composable
private fun SettingsContent() {
    PageTitle("Settings", "Application configuration")
    InfoCard("Instrument", "XAUUSD — Gold")
    InfoCard("Operating mode", "Analysis and paper research only. Live broker execution is disabled.")
    InfoCard("Data connection", "Not configured. A public read-only market-data source will be integrated in a later stage.")
    InfoCard("App version", "0.1.0 — initial project foundation")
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
        Text(value, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
