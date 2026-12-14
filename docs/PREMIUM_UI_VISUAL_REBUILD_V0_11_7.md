# Gold AI — Premium UI Visual Rebuild

## Candidate
- App: Gold AI (standalone Android application; not Gold Quant AI)
- Version: 0.11.7
- Version code: 46
- Package: `com.goldai.mobile`
- UI framework: Kotlin / Jetpack Compose
- Release mode: analysis and paper research only; broker execution disabled

## Visual scope
1. Outlook — premium XAUUSD quote hero, actual M5 range, candle-derived sparkline, market overview and current signal summary.
2. Signals — prominent BUY / SELL / WAIT state, rule-evidence score, multi-timeframe context, entry / invalidation / target details, diagnostics and historical validation.
3. Live Chart — larger OHLC candlestick chart, timeframe selectors, validated FVG / order-block overlays, structure and data-integrity panels.
4. Tools — premium tool tiles, app version, feed diagnostics, calculators, execution-cost profile and local journal.
5. Stats — journal-derived KPIs, cumulative result chart, win/loss distribution and recent journal entries. Only real saved journal data is used.
6. News — event-impact snapshot, freshness state and the actual public USD economic-calendar events.

## Preserved behaviour
- Existing package identity and persistent release signing configuration.
- Existing spot and OHLC feeds, timeframe definitions, data-quality and anomaly protections.
- Existing quant / price-action analysis, BUY / SELL / WAIT qualification and multi-timeframe gates.
- Existing structural risk validation, execution-cost profile and news guardrails.
- Existing local journal format, backup and restore flows, calculators, statistics and news feed.
- No changes intended to strategy thresholds, direction rules, signal weights, data providers or journal persistence.
- No broker order execution.

## Release gates
- Run the full JUnit regression suite.
- Build debug and signed release APKs.
- Verify APK signature, zip alignment, package ID, version code and version name.
- Verify the signing certificate matches the previous update-safe release.
- Generate full source and all-in-one ZIP archives with SHA-256 checksums.
- Install over the existing Gold AI app without uninstalling.
- On device, review all six screens, navigation fit, narrow-screen layout, chart rendering, tools, journal persistence and News refresh behaviour.

The generated UI images are design references only. Production screens must use live app state and existing validated data, not static screenshot images or invented market/journal values.

Physical-device acceptance is not complete until the user installs the candidate and reviews the six screens.
