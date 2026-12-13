# Gold AI Premium UI Upgrade — v0.11.6 Build 45

## Scope

This is a UI-only release stage for the standalone Gold AI Android application in this repository. It is not Gold Quant AI and does not merge or share its app identity.

- App: Gold AI
- Package: `com.goldai.mobile`
- Version: `0.11.6`
- Version code: `45`
- Release stage: Premium UI Upgrade
- Theme: premium charcoal/black, metallic gold and electric teal
- Platform: Android, Kotlin and Jetpack Compose

## Visual changes

- Introduces a more polished deep-black to blue-charcoal background palette.
- Uses layered dark panels, larger rounded cards, restrained borders and subtle elevation.
- Redesigns the Gold AI header with the shield/candlestick brand mark, installed version/build, XAUUSD reference price, quote freshness and estimated market-session label.
- Adds consistent Material outlined icons to all six main navigation destinations: Outlook, Signals, Live Chart, Tools, Stats and News.
- Refreshes tool tiles and feature-strip icons to use a consistent icon family rather than mixed text glyphs.
- Improves section hierarchy, metric typography, status pills, empty states and primary gold buttons.
- Gives the qualified signal card a more prominent BUY/SELL/WAIT treatment and a visual rule-score bar. The score remains rule evidence, not win probability.

## Launcher icon

The adaptive launcher icon uses a gold shield, stylised G and teal market-trend accent. It includes a monochrome layer for supported Android launchers and a legacy drawable fallback. The manifest keeps the same application ID.

## Preserved functionality and data

No trading-engine or data-provider logic is intentionally changed by this stage.

- Existing public XAUUSD spot and OHLC feed implementations.
- Existing M1/M5/M15/M30/H1/H4/D1 timeframe support.
- Existing quant, structure, liquidity, FVG, order-block, multi-timeframe, signal and risk-validation engines.
- Existing BUY/SELL/WAIT decision rules and qualification thresholds.
- Existing feed recovery, freshness, anomaly and integrity protections.
- Existing paper journal, journal backup/restore and locally stored records.
- Existing Stats, News and all working Tools/calculators.
- Existing analysis/paper-research-only design. Broker order execution remains disabled.
- Existing package identity and persistent release-signing configuration for in-place updates.

## Automated verification

The GitHub Actions workflow is updated to:
- Run the full existing unit-test suite.
- Build the debug APK.
- Build the signed release APK when the persistent signing secrets are configured.
- Verify the release signature, package name, version code/name and APK alignment.
- Package full source and an All-in-One delivery ZIP with SHA-256 checksums.

## Device acceptance still required

A successful CI build does not replace real-device visual testing. On the target Android phone, verify:
- Launcher icon appearance on the home screen and app drawer.
- Header, navigation and all six main sections on narrow screens.
- Scrolling, tap targets, text wrapping and status-bar/navigation-bar insets.
- Chart readability and tool interactions.
- Existing paper-journal data remains present after an in-place update.
- Quote freshness and stale-candle WAIT protection remain accurate.

The UI stage is complete only after automated checks pass and the user confirms the new APK looks correct on the phone. Do not proceed to Stage 4.23 until this UI acceptance is complete.
