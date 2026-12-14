# Gold AI — Stage 4.23.1 GPT Astra UI Refinement

- App: standalone Gold AI only
- Package: `com.goldai.mobile`
- Previous release: v0.11.9 / versionCode 48
- Candidate release: v0.12.0 / versionCode 49
- Branch: `stage-ui-premium-redesign`
- Scope: UI refinement only; full audit is intentionally deferred until after implementation.

## Objective

Refine the GPT Astra-approved UI based on the user's latest device screenshot. Remove duplicated navigation and improve header and Tools dashboard readability without changing Stage 4.23 signal behaviour or other app functionality.

## Changes

1. Remove the upper duplicate six-item tab strip and its associated redundant divider. Keep the single persistent bottom navigation dock for Outlook, Signals, Live Chart, Tools, Stats and News.
2. Slightly increase the Gold AI brand mark, title and quote-price prominence and refine header spacing while retaining the existing charcoal/gold/teal theme.
3. Replace the four-across feed diagnostic summary with a two-by-two grid of readable metric cards: Recent, Needs Review, Circuits Open and Provider Failures.
4. Increase Tools dashboard vertical rhythm while preserving the existing app-version card, feed diagnostics, XAUUSD toolkit, calculators, journal, execution profile and news shortcut.
5. Preserve scroll behaviour and fixed bottom navigation placement.

## Explicitly unchanged

- Stage 4.23 MTF hierarchy: H4/H1 macro, M30/M15 confirmation and M5 setup.
- M1 remains optional and cannot resolve a core conflict.
- 65% weighted MTF agreement and 75/100 signal qualification thresholds.
- BUY/SELL/WAIT rules, point-in-time evaluation, replay parity, risk-plan validation and feed-integrity protections.
- Public XAUUSD spot/OHLC providers, refresh/recovery logic, journal storage and backup/restore.
- Package ID, signing identity and analysis-only/paper-research mode. Broker execution remains disabled.
- No code from Gold Quant AI is included.

## Update compatibility

- Keep `applicationId` and namespace `com.goldai.mobile`.
- Increase versionCode from 48 to 49 and versionName from 0.11.9 to 0.12.0.
- Preserve release certificate SHA-256: `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`.
- CI rejects a package change, signing mismatch, missing signing credentials or versionCode not greater than 48.
- Preserve SharedPreferences journal file `gold_ai_paper_journal`, keys `entries` and `entries_recovery_backup`, and the existing JSON data format.
- No destructive migration or app-data clearing.

## Build and delivery gates

- Full Gradle unit-test suite.
- Debug and signed release APK builds.
- Package, version, signing-certificate and zipalign verification.
- Full-source ZIP and All-in-One ZIP with SHA-256 verification.
- All-in-One archive integrity and standalone/embedded APK equality.

## Audit status

The user requested implementation first and a detailed audit later. Therefore, this stage document records the intended changes and release gates; the full code, regression, device-layout, data-preservation and signal-engine audit is deliberately pending after implementation.
