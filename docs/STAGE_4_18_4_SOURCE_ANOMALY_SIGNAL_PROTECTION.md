# Gold AI Stage 4.18.4 — H1 Source Anomaly Signal Protection

## Scope and identity
- Application: standalone Gold AI Android app.
- Package: `com.goldai.mobile`.
- Candidate: v0.10.4, versionCode 33.
- Release stage: Stage 4.18.4.
- Base: merged Stage 4.18.3, v0.10.3, versionCode 32.
- Operating mode: XAUUSD analysis and paper research only; broker order execution remains disabled.
- Gold Quant AI and NEXUS Quant AI are separate projects and are not modified.

## Problem addressed
Stage 4.18.1 retained H1 source-candle anomaly records separately when the public H1 feed is aggregated into H4 analysis candles. The existing live signal gate reviewed the latest completed candle for each analysis timeframe, but it did not consume the H1 source-anomaly list retained by the H4 provider snapshot.

A suspected H1 anomaly can therefore occur earlier within the current four-hour source bucket, be followed by clean H1 bars, and remain below the wider H4 anomaly threshold after aggregation. Looking only at the latest H1 candle and aggregated H4 candle can miss that source-level warning.

## Implementation
1. `SignalQualificationEngine.evaluate` accepts the repository's per-timeframe `CandleDataQuality` snapshots as an optional input.
2. For H4, the engine uses the retained `sourceAnomalies` list only when its `lastCandleTimestampSeconds` matches the latest H4 candle being evaluated. If the snapshot does not match, the engine rebuilds H1 anomaly evidence from the supplied H1 candles.
3. The guard considers only H1 anomaly records whose timestamps fall inside the latest completed H4 candle's four-hour bucket. Older source anomalies do not block a newer clean H4 bucket.
4. When a source anomaly is found in the current completed H4 bucket, the final signal is forced to WAIT. Entry, stop-loss and take-profit levels are withheld. The diagnostic reason includes anomaly type, severity and UTC timestamp.
5. Historical evaluations, which do not carry the live repository quality map, rebuild H1 anomaly evidence from the time-truncated H1 history at each historical decision time. Future candles are not used to make the historical decision.
6. The Signals qualification checklist now displays H1 source anomaly protection as PASS, BLOCKED, REVIEW or UNAVAILABLE with its explanation. Insufficient contiguous H1 close-jump baseline samples are reported as REVIEW while range checks remain active.
7. All live signal evaluation paths pass the corresponding quality map, including chart refresh, coordinated multi-timeframe refresh, normal reevaluation and optional news-filter reevaluation.

## Fail-closed behaviour and interpretation
- Any detected H1 source anomaly inside the latest completed H4 bucket is treated as a review trigger and blocks a directional signal.
- The guard does not claim that a flagged candle is definitely wrong. It may be an unusual but legitimate market move; the evidence must be reviewed.
- A missing or stale H4 candle does not produce a false CLEAR result. The guard reports UNAVAILABLE and the existing core-timeframe readiness/freshness gates continue to apply.
- Source anomalies from earlier H4 buckets are retained for review but do not cause indefinite signal blocking.
- The existing direct latest-candle anomaly gate remains in place for H4/H1/M30/M15/M5.

## Preserved behaviour
- Existing anomaly threshold constants and baseline rules.
- BUY/SELL/WAIT scoring weights, score thresholds and qualification rules other than the additional source-integrity block.
- Existing market structure, multi-timeframe confluence, risk-plan construction, execution-cost and news-filter rules.
- Six primary screens, UI theme, local paper journal and journal backup/restore.
- Package ID `com.goldai.mobile`, persistent release signing identity and in-place update compatibility.
- Analysis-only / paper-research operation; no broker execution or live order placement.

## Regression coverage
- An H1 anomaly inside the latest completed H4 bucket forces WAIT even when later H1 bars are clean and the aggregated H4 candle is not independently flagged.
- Historical evaluation rebuilds the source anomaly list when a repository quality snapshot is not available.
- An H1 anomaly outside the latest completed H4 bucket does not block the current clean H4 bucket.
- Signal diagnostics report BLOCKED, PASS and UNAVAILABLE states accurately.
- Existing Stage 4.18.1–4.18.3 anomaly, market-integrity, replay, freshness and signal tests remain in the full unit-test suite.

## Build and acceptance
- Candidate version: v0.10.4, versionCode 33.
- Automated unit tests, debug APK build, signed release APK build, APK signature/package verification and full source ZIP packaging must pass.
- Physical-device installation and audit remain pending and are intentionally deferred until requested.
- This document describes the candidate implementation; it must not be marked release-verified until the corresponding GitHub Actions run passes.
