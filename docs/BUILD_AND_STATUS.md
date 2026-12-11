# Gold AI — Build and Status

## Project
- Android application name: Gold AI
- Application ID: com.goldai.mobile
- Language: Kotlin
- UI: Jetpack Compose
- Minimum Android version: Android 8.0 (API 26)
- Current version: 0.1.0
- Instrument target: XAUUSD (Gold)

## Current scope
This is the initial Android project foundation. It includes a dark gold-and-teal interface, working bottom navigation, overview, analysis, history and settings placeholder screens.

The app currently does **not** connect to a market feed, render live candles, train a model, or generate validated trading signals. It deliberately displays WAIT and blank market values until verified data and signal logic are implemented.

## Safety
- Analysis-only and paper-research architecture.
- No broker order execution.
- No profitability or win-rate guarantee.
- Never treat placeholder values or synthetic test data as live market evidence.

## Build locally
Open the repository in Android Studio (Hedgehog or newer), allow Gradle sync, then select Build > Build Bundle(s) / APK(s) > Build APK(s).

The project uses Android Gradle Plugin 8.7.3, Gradle 8.9 and JDK 17.

## Free GitHub build
The workflow at `.github/workflows/android-debug-apk.yml` builds a debug APK on pushes to `main` and on manual workflow dispatch. The APK is uploaded as a GitHub Actions artifact named `Gold-AI-debug-apk`.

A debug APK is for testing, not a production release. A release build requires a secure signing process; do not commit keystores or passwords to this public repository.

## Next development stage
1. Add a documented public XAUUSD read-only market-data adapter.
2. Implement feed freshness, reconnect and source-integrity checks.
3. Build tick/candle storage and chart rendering.
4. Implement quantitative features and BUY/SELL/WAIT qualification gates.
5. Add paper journal, alerts and regression tests.
