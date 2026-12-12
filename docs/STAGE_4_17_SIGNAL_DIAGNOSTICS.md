# Gold AI Stage 4.17 — Advanced Signal Diagnostics

## Scope
Diagnostics-only enhancement for the standalone Gold AI Android application (`com.goldai.mobile`), not Gold Quant AI.

## Behaviour
- Adds a deterministic explanation layer that consumes the existing `QualifiedSignalSnapshot` and `MultiTimeframeConfluenceSnapshot`.
- Does not alter BUY/SELL/WAIT qualification logic, scoring weights, thresholds, feeds, historical replay, structural risk planning or broker safeguards.
- Shows final decision, candidate direction, existing score, primary decision reason and completed-M5 decision timestamp.
- Exposes checks for core data readiness/freshness, timeframe conflict, candidate direction, H4/H1 alignment, M30/M15 confirmation, the existing 65% agreement threshold, M5 structure, BOS/CHoCH, displacement, regime gate, volatility expansion, entry extension, 75/100 score threshold, optional cost/news filters and risk-plan publication.
- Shows H4/H1/M30/M15/M5/M1 confluence rows with direction, structure bias, freshness, confirmed candle count, latest event, active-zone counts and sweep context.
- Shows existing scoring components and their point contributions. Score is rule-based evidence, not a probability or guarantee.
- Optional filters set to DISABLED are informational, not marked as passed or failed.
- WAIT does not publish entry, stop-loss or take-profit levels.

## Release identity
- App: Gold AI
- Version: 0.9.9
- Version code: 28
- Release stage: Stage 4.17
- Package: `com.goldai.mobile`
- Android minimum: API 26
- Mode: analysis / paper research only; broker execution remains disabled.

## Validation
Automated unit tests and Android debug/release build verification run in GitHub Actions. Physical-device acceptance is separate and is not complete until tested on a phone.
