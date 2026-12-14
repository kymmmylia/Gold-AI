# Gold AI

Android-first XAUUSD market-analysis and paper-research app.

- App name: **Gold AI**
- Package: `com.goldai.mobile`
- Version: `0.12.1` (versionCode 50) — Stage 4.23.2 Astra UI Restoration
- Android: API 26+
- Stack: Kotlin, Jetpack Compose, GitHub Actions

## Current candidate — Stage 4.23.2 Astra UI Restoration (v0.12.1, Build 50)

- Restores the previously approved GPT Astra appearance using the premium charcoal/black, metallic-gold and electric-teal design system.
- Restores the mountain artwork in the Gold AI quote header, shield identity, gold title, current XAUUSD quote, quote-freshness status and compact version/build label.
- Keeps one persistent six-section bottom navigation dock: Outlook, Signals, Live Chart, Tools, Stats and News.
- Restores the premium XAUUSD bullion hero on Outlook, the original Astra card treatments, readable typography and original four-across feed-diagnostic metric strip.
- Restores the richer journal Stats filters and performance presentation and the earlier News typography.
- Fixes Live Chart interval labels so M15 and M30 remain on one line and the interval row can scroll horizontally on narrow phones.
- Keeps the Tools version badge concise as **STAGE 4.23** and explicitly displays the retained MTF hierarchy.
- This is a restoration of the user's earlier Astra visual baseline, not a new theme or a redesign from scratch.

## Stage 4.23 engine — preserved

- H4/H1 macro → M30/M15 confirmation → M5 setup hierarchy remains active.
- M1 remains optional and cannot override a core timeframe conflict.
- Existing 65% weighted MTF agreement and 75/100 signal qualification thresholds remain unchanged.
- Conflict vetoes, completed-candle/freshness checks, data-integrity protections, live/replay parity and risk-plan validation remain unchanged.
- The current Stage 4.23 `MultiTimeframeConfluenceCard` and decision diagnostics are retained.
- No Stage 4.23 engine file is reverted by the Astra UI restoration.

## Forward-update compatibility

- Previous installed release: v0.12.0 / versionCode 49.
- Candidate release: v0.12.1 / versionCode 50.
- Package/application ID remains `com.goldai.mobile`.
- The persistent release signing certificate remains pinned to SHA-256 `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`.
- CI rejects package-ID changes, a versionCode not greater than 49, missing persistent signing credentials or a signing-certificate mismatch.
- Existing local paper journal storage and JSON record format are preserved. No app-data clearing, package rename or destructive migration is introduced.
- The signed APK, full-source ZIP and All-in-One ZIP are generated with checksum and archive-integrity checks. The standalone APK must match the APK inside the All-in-One package byte-for-byte.
- Build 50 is intended to install directly over Build 49 without uninstalling. Actual phone installation and preservation of local data remain device-side acceptance checks.

## Product safeguards

- Standalone Gold AI only; not Gold Quant AI.
- XAUUSD analysis and paper research only.
- Broker order execution remains disabled.
