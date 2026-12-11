# Gold AI

Android-first XAUUSD quantitative market-analysis application.

## Project
- App name: Gold AI
- Package: `com.goldai.mobile`
- Instrument: XAUUSD (gold)
- Minimum Android: API 26 (Android 8.0)
- Current version: 0.2.0
- Stack: Kotlin, Jetpack Compose, GitHub Actions

## Implemented

### Stage 1 — Android foundation
- Dark gold-and-teal Android interface.
- Overview, Analysis, History and Settings screens.
- Free GitHub Actions debug APK build.

### Stage 2 — Public market data
- Public XAUS XAU/USD spot endpoint; no API key required.
- Spot refresh about every 30 seconds while the app is open.
- Price timestamp and provider freshness checks.
- 5-minute OHLC reference chart from the XAUS chart endpoint.
- Manual refresh and data-source disclosure.
- Stale or invalid data is not presented as fresh.

## Data limitations

The spot endpoint provides an indicative mid-market XAU/USD reference price, not a tradable broker quote. It does not supply broker bid/ask or spread. The chart endpoint uses a Yahoo Finance proxy and may be delayed. This is not a Market4You feed.

Stage 2 refresh runs only while the app is open. Continuous background polling and notifications are not implemented.

## Signal status

The app deliberately displays **WAIT**. Stage 2 connects public data and a reference chart; it does not yet implement validated BUY/SELL signals, model training, paper-trade statistics or broker execution. No profitability or win-rate guarantee is made.

## Free test APK

The workflow `.github/workflows/android-debug-apk.yml` builds a debug APK on pushes to `main` and manual dispatches.

1. Open the repository's **Actions** tab.
2. Select **Android Debug APK**.
3. Open the latest completed successful run.
4. Download the `Gold-AI-debug-apk` artifact ZIP.
5. Extract it and install `app-debug.apk` on Android.

A debug APK is for testing, not a signed production release.

See [docs/BUILD_AND_STATUS.md](docs/BUILD_AND_STATUS.md) for detailed implementation status.
