# Gold AI — Build and Functional Status

## Application identity
- Display name: Gold AI
- Application ID: `com.goldai.mobile`
- Version: 0.4.1
- Version code: 5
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
- **Outlook:** public XAUUSD reference spot quote, data timestamp/freshness, 24-hour high/low derived from available M5 candles, raw OHLC trend/momentum/range context, and validated candle-quality diagnostics.
- **Signals:** WAIT-first monitor with candle-quality diagnostics. It does not invent BUY/SELL calls. Full qualified signal engine and backtest validation remain later stages.
- **Live Chart:** selectable M1, M5, M15, M30, H1, H4 and D1 candles. H4 candles are aggregated from validated hourly candles. The chart draws OHLC candles and available volume, with source-data quality diagnostics.
- **Tools:** position-size calculator, risk calculator, XAUUSD pip-value calculator, reward/risk calculator, paper journal and navigation to economic calendar.
- **Journal:** records are saved locally with SharedPreferences. BUY/SELL entry, stop-loss and take-profit are validated. A user can mark an open paper record WIN or LOSS.
- **Stats:** period filters and actual win rate, net pips, average win/loss and profit factor calculated from journal records only.
- **News:** fetches public Forex Factory weekly JSON, filters upcoming USD high/medium impact events within the current weekly window, and discards stale past events. Times are shown in the phone's local timezone.

## Stage 3.1 — Quantitative data foundation

Implemented:
- Canonical timeframe definitions for M1, M5, M15, M30, H1, H4 and D1.
- Pure Kotlin OHLC validation and chronological normalization.
- Rejects non-positive/non-finite OHLC prices, malformed high/low relationships, negative/non-finite volume, invalid timestamps and timestamps more than 120 seconds ahead of the device clock.
- Consolidates duplicate timestamps deterministically by keeping the last valid record.
- Reports source candle counts, rejected and duplicate records, potential short missing intervals, latest-candle age, freshness class and minimum history readiness.
- Potential gaps are limited to short intervals; larger gaps are not automatically classified as missing bars because they may represent closed-market/session gaps.
- H4 candles are aggregated only when all four expected consecutive H1 bars are present and the H4 interval has closed. Incomplete, misaligned and still-forming H4 buckets are excluded.
- Unit tests cover OHLC validation, ordering, duplicate handling, future timestamps, gap diagnostics, stale data, H4 aggregation and timeframe lookup.
- Data-quality diagnostics are visible on Outlook, Signals and Live Chart. The mobile metric rows use equal-width responsive columns with text ellipsis to avoid horizontal clipping.
- The displayed candle age is explicitly labelled as timestamp age; the RECENT category is not treated as a trading-signal freshness guarantee.
- Existing UI, paper journal, calculators, statistics and news modules are preserved.
- This stage is a data foundation only. It does not generate BUY/SELL signals, use machine learning, or establish predictive accuracy.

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

## Remaining Stage 3 work
- Stage 3.2: swing structure, BOS/CHoCH and liquidity detection.
- Stage 3.3: FVG, order-block and displacement analysis.
- Stage 3.4: multi-timeframe confluence.
- Stage 3.5: transparent signal scoring and structural risk planning.
- Stage 3.6: integrated audit and release validation.

## Not yet implemented
- Fully qualified quantitative BUY/SELL/WAIT signal engine and out-of-sample validation.
- Persistent cloud sync.
- Reliable 24/7 background updates; Android background execution is subject to OS battery/network restrictions.
- Broker integration or order execution.
