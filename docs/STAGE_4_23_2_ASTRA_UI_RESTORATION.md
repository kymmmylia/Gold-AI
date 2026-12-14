# Gold AI — Stage 4.23.2 Astra UI Restoration

- App: standalone Gold AI only
- Package: `com.goldai.mobile`
- Previous release: v0.12.0 / versionCode 49
- Candidate release: v0.12.1 / versionCode 50
- Branch: `stage-ui-premium-redesign`
- Purpose: restore the user's previously approved GPT Astra visual baseline after Build 49 drifted from it.

## Astra visual restoration

1. Restore the mountain artwork behind the Gold AI header, the shield identity, premium gold brand title, XAUUSD quote, session badge and quote-freshness row.
2. Keep a single persistent bottom navigation dock for Outlook, Signals, Live Chart, Tools, Stats and News.
3. Restore the bullion hero art and earlier premium card presentation on Outlook.
4. Restore the original four-across feed diagnostic metric strip and earlier Tools typography/card layout.
5. Restore the richer Stats period filters and journal performance presentation.
6. Restore the earlier News typography and supporting component styling.
7. Keep M15/M30 chart interval labels on one line and allow horizontal scrolling on narrow devices.
8. Keep the Tools version badge short as `STAGE 4.23`, and explicitly identify the retained Stage 4.23 MTF hierarchy.

## Stage 4.23 engine — must remain available

- Preserve H4/H1 macro → M30/M15 confirmation → M5 setup.
- Preserve optional-only M1 behaviour.
- Preserve 65% weighted MTF agreement and 75/100 qualification threshold.
- Preserve all hierarchy conflict vetoes, signal invalidation, completed-candle checks, data integrity gates, replay parity and risk-plan validation.
- Keep the current Stage 4.23 `MultiTimeframeConfluenceCard`, live/replay evaluation and supporting regression tests.
- No Stage 4.23 engine source files are reverted as part of the UI restoration.

## Release identity and data

- Increase versionName from 0.12.0 to 0.12.1 and versionCode from 49 to 50.
- Keep namespace/applicationId `com.goldai.mobile`.
- Preserve release certificate SHA-256 `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`.
- CI rejects missing signing credentials, package mismatch, signing mismatch or versionCode not greater than 49.
- Preserve SharedPreferences `gold_ai_paper_journal`, keys `entries` and `entries_recovery_backup`, and the existing JSON format.
- No destructive migration, uninstall requirement or app-data clearing.
- Build 50 must be an in-place update over Build 49.

## Safety

- Standalone Gold AI only; do not touch Gold Quant AI.
- Analysis and paper research only; broker order execution remains disabled.

## Validation and audit

- Full Gradle unit-test suite.
- Signed release APK, signature, package, version and zipalign verification.
- Full-source and All-in-One ZIP integrity and checksum verification.
- Confirm standalone APK matches embedded All-in-One APK.
- Physical phone installation over Build 49 and visual review of all six screens remain device-side acceptance checks.
- The detailed engine audit remains the next separate step after this UI restoration build.
