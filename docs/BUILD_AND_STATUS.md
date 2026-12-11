# Gold AI — Build and Functional Status

## Application identity
- Display name: Gold AI
- Application ID: `com.goldai.mobile`
- Version: 0.3.0
- Version code: 3
- Minimum Android: API 26
- Kotlin + Jetpack Compose
- Analysis-only and paper-research mode; no broker execution.

## UI redesign
Six reference-inspired top-level sections:
- Outlook
- Signals
- Live Chart
- Tools
- Stats
- News

Theme: dark charcoal/emerald background, gold branding and teal highlights. App launcher label is Gold AI.

## Functional modules in this build
- **Outlook:** public XAUUSD reference spot quote, data timestamp/freshness, 24-hour high/low derived from the available M5 candles, and raw OHLC trend/momentum/range context.
- **Signals:** WAIT-first monitor. It does not invent BUY/SELL calls. Full qualified signal engine and backtest validation remain a later stage.
- **Live Chart:** selectable M1, M5, M15, M30, H1, H4 and D1 candles. H4 candles are aggregated from hourly candles. The chart draws OHLC candles and available volume.
- **Tools:** position-size calculator, risk calculator, XAUUSD pip-value calculator, reward/risk calculator, paper journal and navigation to economic calendar.
- **Journal:** records are saved locally with SharedPreferences. BUY/SELL entry, stop-loss and take-profit are validated. A user can mark an open paper record WIN or LOSS.
- **Stats:** period filters and actual win rate, net pips, average win/loss and profit factor calculated from journal records only.
- **News:** fetches public Forex Factory weekly JSON, filters upcoming USD high/medium impact events within the current weekly window, and discards stale past events. Times are shown in the phone's local timezone.

## Data source notes
XAUS documentation: `https://xaus.com/api/`.
- `/api/v1/spot?compact=1` supplies an indicative spot mid-price and a data_state timestamp. It is not a broker-dealable quote and does not supply bid/ask or spread.
- `/api/v1/chart` supports documented intervals: 1m, 2m, 5m, 15m, 30m, 60m, 90m, 1h and 1d. H4 is aggregated locally from hourly candles.
- Public data may be delayed/cached. The app does not claim tick-by-tick broker data.
- Forex Factory calendar JSON is a public weekly schedule feed; verify important event times against official issuers.

## Update/signing policy
The application ID remains `com.goldai.mobile`; version code is incremented for future releases. Android requires the same signing certificate to update an installed app in place.

GitHub Actions reads these repository secrets when configured:
- `GOLD_AI_KEYSTORE_BASE64`
- `GOLD_AI_KEYSTORE_PASSWORD`

Never commit the private keystore or password. Install the signed release artifact for the persistent update channel. A previously installed debug APK with another signing key can require a one-time uninstall during migration; subsequent releases signed with the persistent key update in place.

## Build workflow
`.github/workflows/android-debug-apk.yml`:
- builds debug APK for test;
- builds signed release APK only when the persistent signing secrets are available;
- uploads complete source ZIP as a separate artifact.

## Not yet implemented
- Fully qualified quantitative BUY/SELL/WAIT signal engine and out-of-sample validation.
- Persistent cloud sync.
- Reliable 24/7 background updates; Android background execution is subject to OS battery/network restrictions.
- Broker integration or order execution.
