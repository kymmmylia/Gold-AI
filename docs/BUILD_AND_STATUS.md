# Gold AI — Build and Status

## Project
- Android application name: Gold AI
- Application ID: `com.goldai.mobile`
- Language: Kotlin
- UI: Jetpack Compose
- Minimum Android version: Android 8.0 (API 26)
- Current version: 0.2.0 (versionCode 2)
- Instrument target: XAUUSD (Gold)

## Stage 1 — Android foundation
- Kotlin / Jetpack Compose Android project.
- Gold-and-teal dark interface.
- Overview, Analysis, History and Settings navigation.
- Free GitHub Actions debug APK build.

## Stage 2 — Public market-data integration
Implemented in this version:
- Public XAUS spot endpoint: `GET https://xaus.com/api/v1/spot?compact=1`.
- No API key is required by the provider.
- Spot quote refreshes about every 30 seconds while the app is open.
- The app validates the returned price, provider state and timestamp.
- Quotes are marked stale if the provider reports stale/unavailable data, or the age cannot be verified / exceeds the app freshness threshold.
- 5-minute OHLC reference chart requested from `/api/v1/chart?symbol=xau&range=1d&interval=5m`.
- The chart endpoint is documented by XAUS as a Yahoo Finance proxy; it is not a broker execution feed.
- Manual refresh and explicit source/time labels are shown.

## Important market-data limitations
The XAUS spot endpoint supplies an indicative XAU/USD mid-market reference price, not a tradable broker quote. It does not provide bid, ask, spread or a Market4You quote. The chart endpoint is a separate proxy-based OHLC reference series and may be delayed. Do not use these public reference prices as if they were broker execution prices.

The app updates only while it is open in Stage 2. Continuous background polling and notifications are not implemented yet.

## Signal engine status
The app intentionally continues to display WAIT. Stage 2 adds data access and chart display only; it does not yet implement the quantitative signal engine, model training, validated BUY/SELL qualification, or paper-trade performance statistics. A live price is not itself a trade signal.

## Safety
- Analysis-only and paper-research architecture.
- No broker order execution.
- No guaranteed win rate or profitability claim.
- Never display synthetic prices as live market data.

## Free GitHub build
The workflow at `.github/workflows/android-debug-apk.yml` builds a debug APK on pushes to `main` and on manual dispatches. The APK is uploaded as a GitHub Actions artifact named `Gold-AI-debug-apk`.

A debug APK is for testing, not a production release. A release build requires secure signing; do not commit keystores or passwords to this public repository.

## Next stage
1. Add local persistence for validated quote/candle history.
2. Add data-quality checks and reconnect/backoff tests.
3. Implement real quantitative features and explicit BUY/SELL/WAIT qualification gates.
4. Add a paper-trading journal and verified statistics.
5. Add battery-aware background refresh/notifications with Android OS limits clearly stated.
