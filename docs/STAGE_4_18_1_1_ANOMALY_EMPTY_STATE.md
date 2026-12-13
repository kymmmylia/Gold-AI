# Gold AI Stage 4.18.1.1 — Anomaly Evidence Empty-State Visibility

## Scope
- App: Gold AI only
- Package: `com.goldai.mobile`
- Candidate: v0.10.1, versionCode 30
- Release stage: Stage 4.18.1.1
- Base: merged Stage 4.18.1, v0.10.0, versionCode 29
- Gold Quant AI remains separate and untouched.

## User-observed issue
The user installed the Stage 4.18.1 candidate but reported that the ANOMALY EVIDENCE section/data was not present.

## Root cause identified in the UI
The anomaly evidence heading and records were rendered only inside `if (anomalyEvidence.isNotEmpty())`. When the current selected timeframe contained zero detected anomalies, the entire evidence section was hidden. This made it impossible to distinguish a valid zero-flag result from a missing/failed diagnostic display.

## Change
- Always display `ANOMALY EVIDENCE` in the Data Quality card.
- If the detector returns no records, show `NO FLAGS` and explain that no candles crossed the configured thresholds in the current analysis window.
- Show analysis-bar count and validated source-bar count.
- Explain the 20-bar range baseline and the minimum contiguous sample requirement for close-jump review.
- State explicitly that no flags do not certify every provider value.
- If anomalies are present, preserve the existing latest-five detailed record display.

## Preserved
- Stage 4.18.1 detection policy and threshold constants.
- Original OHLC data and anomaly evidence records.
- BUY/SELL/WAIT scoring and qualification thresholds.
- Six screens, local journal, package identity, persistent signing identity and analysis-only/no-broker-execution safeguards.

## Regression
- The normal-candle test now also verifies that the anomaly list is explicitly empty and that the expected analysis-bar count is retained.
- Existing extreme-range, close-jump, gap-aware baseline, H4 source anomaly, data integrity and signal WAIT tests remain unchanged.

## Acceptance
- CI must pass unit tests, debug APK, signed release APK, package/signature verification and full source ZIP packaging.
- Physical-device check must confirm that Data Quality always shows either detailed records or the explicit NO FLAGS empty state.
