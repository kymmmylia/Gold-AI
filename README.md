# Gold AI

Android-first XAUUSD quantitative market-analysis application.

## Project status

**Initial Android foundation committed.** The project includes a Kotlin/Jetpack Compose app, dark gold-and-teal UI, bottom navigation, and a GitHub Actions workflow that builds a debug APK.

- App name: Gold AI
- Package: `com.goldai.mobile`
- Instrument: XAUUSD
- Minimum Android: API 26 (Android 8.0)
- Current version: 0.1.0
- Build: Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17

## Current functionality

- Overview, Analysis, History and Settings screens
- Interactive bottom navigation
- Explicit feed-disconnected and model-not-trained states
- WAIT state until validated data and signal qualification are implemented

**Not implemented yet:** live market feed, live candle chart, model training, validated BUY/SELL signals, persistent trading journal and notifications. The app does not invent live prices or signal results.

## Build a free test APK

A GitHub Actions workflow is configured at `.github/workflows/android-debug-apk.yml`. It runs on pushes to `main` and manual dispatches.

1. Open the repository's **Actions** tab.
2. Select **Android Debug APK**.
3. Open a completed successful run.
4. Download the `Gold-AI-debug-apk` artifact.
5. Extract the ZIP and install `app-debug.apk` on Android.

This is a debug APK for testing, not a signed production release. No paid service or secret key is required for this initial build.

## Build locally

Open the repository in Android Studio, allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Safety

- Analysis-only and paper-research architecture.
- Broker order execution is not included.
- No guaranteed win rate or profitability claim.
- Real market data and realistic execution costs must be validated before assessing model performance.

See [docs/BUILD_AND_STATUS.md](docs/BUILD_AND_STATUS.md) for detailed status and next stages.
