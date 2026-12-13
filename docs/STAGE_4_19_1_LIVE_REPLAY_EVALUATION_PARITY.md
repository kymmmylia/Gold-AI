# Gold AI Stage 4.19.1 — Live/Replay Evaluation Consistency

## Scope and identity
- Application: standalone Gold AI Android app.
- Package: `com.goldai.mobile`.
- Candidate: v0.10.5, versionCode 34.
- Release stage: Stage 4.19.1 only.
- Base: main branch after Stage 4.18.4, v0.10.4, versionCode 33.
- Operating mode: XAUUSD analysis and paper research only; broker execution remains disabled.
- Gold Quant AI and NEXUS Quant AI are separate projects and are not modified.

## Audit findings
1. Live UI refresh paths separately calculated multi-timeframe confluence and final signal qualification. Some paths used separate clock reads, so a timeframe candle could cross a freshness boundary between the two calculations.
2. Periodic news-filter reevaluation reused the confluence snapshot held in UI state instead of rebuilding it at the current decision timestamp.
3. Historical replay rebuilt confluence at each historical decision timestamp and passed that exact timestamp to qualification. The different live and replay orchestration paths could therefore produce different freshness context even when the same candles were supplied.
4. The H1 source-anomaly guard could consume source-anomaly records from a live H4 quality snapshot without confirming that the source H1 candle had completed. Historical replay prefilters incomplete H1 candles, so a still-forming source bar could be treated differently between live and replay.

## Implementation
1. Adds `PointInTimeSignalEvaluation`, containing the explicit evaluation timestamp, multi-timeframe confluence snapshot and qualified signal snapshot.
2. Adds `SignalQualificationEngine.evaluatePointInTime`. It calculates confluence and final signal qualification from one candle map and one caller-supplied timestamp. Live-only quote-consistency and provider-quality inputs remain optional parameters.
3. Routes single-chart refresh, coordinated multi-timeframe refresh, state-change reevaluation and periodic news-filter reevaluation through the canonical point-in-time evaluator.
4. State-change and periodic news reevaluation now calculate quote/OHLC consistency at the same timestamp used by confluence and final signal qualification.
5. Periodic news-filter reevaluation recalculates confluence on every scheduled evaluation; it no longer reuses a previously captured confluence snapshot.
6. Adds `evaluateHistoricalDecision`. Historical replay delegates to the same canonical evaluator at the historical decision timestamp. It disables the current-news filter only because the app has no timestamped historical economic-calendar archive.
7. The H1 source-anomaly guard calculates source quality and close-jump baseline counts from completed H1 bars. When a matching H4 provider-quality snapshot is supplied, its source-anomaly records are retained but an H1 record is eligible to block only if that source candle completed by the end of the latest completed H4 bucket.

## Preserved behaviour
- Existing BUY/SELL/WAIT score weights, score threshold, qualification threshold, confluence weights, structure rules and risk-plan calculations.
- Existing execution-cost and current economic-calendar filters in live analysis.
- Existing live quote/OHLC consistency checks and provider quality evidence.
- Existing six screens, visual design, local paper journal and journal backup/restore.
- Package ID `com.goldai.mobile`, persistent release signing configuration and in-place update compatibility.
- Analysis-only/paper-research mode; no broker order execution or live order placement.

## Regression coverage
- The canonical evaluator returns confluence and final signal calculated at the same explicit timestamp.
- Timeframe freshness is recalculated when the evaluation timestamp advances across a freshness boundary.
- Historical decisions produce the same core calculation as live evaluation when live-only news filtering is disabled.
- An incomplete H1 source anomaly inside a still-forming H4 bucket does not block the live result when historical replay excludes that incomplete bar.
- Existing source anomaly, replay data-integrity, market-data, confluence, signal qualification and UI-related unit tests remain in the full test suite.

## Interpretation and limitations
- This substage standardizes calculation orchestration; it does not claim that live and historical data providers always return identical candle histories.
- Live analysis may additionally be blocked by current quote consistency, current news events or exact provider-quality evidence. Historical replay cannot reproduce those live-only inputs without archived point-in-time records.
- Historical news filtering remains disabled; this is disclosed in the replay warning.
- No strategy thresholds, weights or signal rules are intentionally retuned in this substage.

## Build and acceptance
- Candidate: v0.10.5, versionCode 34, Stage 4.19.1.
- Automated unit tests, debug APK build, signed release APK build, APK signature/package verification and complete source ZIP packaging must pass.
- Physical-device installation and audit remain pending and are intentionally deferred until requested.
- This is a candidate implementation document; do not mark it release-verified until the matching GitHub Actions run succeeds.
