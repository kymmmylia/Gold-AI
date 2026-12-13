# Gold AI Stage 4.19.2 — Completed-Candle Freshness and Stale-Signal Protection

## Scope and release identity
- Application: standalone Gold AI Android app.
- Package: `com.goldai.mobile`.
- Candidate: v0.10.6, versionCode 35.
- Release stage: Stage 4.19.2 only.
- Base: main after Stage 4.19.1, v0.10.5, versionCode 34.
- Mode: XAUUSD analysis and paper research only; broker execution remains disabled.
- Gold Quant AI and NEXUS Quant AI are separate projects and are not modified.

## Audit finding
Provider chart responses can contain a latest raw candle that is still forming. The original `CandleDataQuality` freshness calculation used the timestamp of the newest raw candle, while the multi-timeframe and signal engines correctly exclude unfinished bars from structural analysis.

This created a mismatch: a recent forming bar could make a timeframe appear RECENT even when the newest completed candle was already delayed or stale. The same freshness snapshot is consumed by signal qualification, multi-timeframe readiness, feed-health diagnostics and chart/data-quality UI.

A second presentation risk existed when a previously qualified signal expired: the final side and price levels changed to WAIT/empty, but its old candidate direction and score/component evidence remained in the diagnostic snapshot.

## Implementation
1. Adds `lastCompletedCandleTimestampSeconds` to `CandleDataQuality`, while preserving the existing latest raw timestamp and raw age for source diagnostics.
2. Changes `CandleDataQuality.ageAt(now)` to measure the latest completed candle. If the newest raw candle is still forming, it falls back to the latest completed candle. When the raw candle later closes, the age calculation automatically advances to it without requiring a new snapshot.
3. Changes `freshnessAt(now)` to use the completed-candle age. A snapshot with only an unfinished candle reports NO DATA for completed-bar analysis.
4. Computes the initial `CandleDataQuality.freshness` from the latest completed candle and scopes `latestCandleAnomaly` to the latest completed candle. The full anomaly record list and raw source counts remain available.
5. Updates `MultiTimeframeConfluenceEngine` readiness and per-row freshness to use the completed-candle freshness calculation.
6. Updates `SignalQualificationEngine` M5 evidence gating and source/core freshness checks to use `freshnessAt(now)`.
7. Existing feed-health and chart/data-quality paths already call `ageAt`/`freshnessAt`; they now automatically report the same completed-candle age without duplicating a separate freshness implementation.
8. Strengthens `expireIfStale`: an expired qualified setup becomes WAIT, its candidate direction and score are cleared, score components are suppressed, entry/SL/TP/R:R are removed, and candidate-dependent guardrails are reset to unavailable/default context.

## Regression coverage
- A forming-only snapshot reports NO DATA and does not claim completed market data.
- A recent forming M5 candle cannot mask a stale completed M5 candle.
- Freshness advances dynamically when a forming candle reaches its close time without requiring a refetch.
- A forming candle cannot make stale completed core timeframes appear ready in multi-timeframe confluence.
- Stale completed M5 data suppresses all score evidence and returns WAIT without entry/SL/TP.
- An expired qualified signal clears candidate direction, score contributions and price levels.
- Existing spot quote freshness, MTF, signal qualification, historical replay, source-anomaly, feed recovery and data-quality tests remain in the full suite.

## Preserved behaviour
- Freshness thresholds in `MarketTimeframe` remain unchanged.
- Existing BUY/SELL/WAIT score weights, 65% MTF agreement threshold and 75/100 signal qualification threshold remain unchanged.
- Existing market-structure, displacement, FVG/OB, liquidity-sweep and risk-plan calculations remain unchanged.
- Existing quote freshness, spot/OHLC consistency, execution-cost and economic-calendar safeguards remain enabled.
- Existing six screens, UI design, paper journal and backup/restore remain unchanged.
- Package ID `com.goldai.mobile`, persistent release signing configuration and in-place update identity are preserved.
- Analysis-only/paper-research mode remains in force; no broker order execution is introduced.

## Interpretation and limitations
- Candle timestamps are treated as candle-open timestamps. A candle is completed only when its open timestamp plus its timeframe interval is at or before the evaluation time.
- A stale completed OHLC series remains stale even if a provider keeps returning a fresh timestamp for a forming bar.
- The estimated gold-market session context remains separate from candle freshness; a closed market may naturally have stale OHLC data and is not proof of a provider outage.
- Spot quote freshness remains independently assessed using its existing provider timestamp and age rules.
- This stage corrects stale-data interpretation and invalidates old signal evidence. It does not retune strategy logic or make public-feed prices executable broker quotes.

## Build and acceptance
- Candidate: v0.10.6, versionCode 35, Stage 4.19.2.
- Automated unit tests, debug APK build, signed release APK build, APK package/signature verification and complete source ZIP packaging passed in main-branch GitHub Actions run #318.
- Physical Android device installation and acceptance remain pending; do not mark the candidate device-verified until the user installs and checks it.
