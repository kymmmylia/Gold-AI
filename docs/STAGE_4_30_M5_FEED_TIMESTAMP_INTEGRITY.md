# Stage 4.30 — M5 Feed Timestamp Integrity

## Objective

Ensure a directional Gold AI signal is never validated using a public spot quote that is materially out of time alignment with the latest completed M5 close, or OHLC bars whose timestamps do not align with their declared intraday timeframe.

## Scope

- Maximum pre-close spot quote skew: 30 seconds. A quote up to 30 seconds before the latest completed M5 close remains comparable; more than 30 seconds is UNVERIFIED and the live directional signal must fail closed to WAIT.
- The existing 90-second spot quote freshness threshold remains unchanged.
- The latest completed M5 candle open timestamp must be aligned to its 300-second epoch boundary.
- The completed-candle timestamps used by live signal integrity for H4, H1, M30, M15 and M5 must align to their corresponding timeframe interval boundaries.
- No signal score weights, BUY/SELL thresholds, MTF directional rules, risk-plan rules, journal/tracker storage, package ID or signing identity may be changed.

## Required deterministic tests

- 30-second pre-close skew boundary is accepted.
- More than 30 seconds of pre-close skew is UNVERIFIED.
- A quote after the completed M5 close remains comparable when otherwise fresh.
- An off-boundary M5 candle timestamp is UNVERIFIED.
- Off-boundary M5 and higher-timeframe completed timestamps block directional live integrity.
- Existing WAIT, stale quote, missing feed, conflict, gap, duplicate, anomaly and risk-plan tests remain passing.

## Verification / release gates

- [ ] Full unit regression passes with zero skips, errors or failures.
- [ ] Debug and signed release builds pass.
- [ ] Package ID remains com.goldai.mobile; version is 0.12.6 / versionCode 55.
- [ ] Existing release certificate and zipalign verification pass.
- [ ] Build 54 to Build 55 in-place emulator update passes.
- [ ] Navigation, background-monitor and Live Chart emulator suites pass.
- [ ] Word handover is regenerated from current Markdown records.
- [ ] All-in-One ZIP includes APKs, full source, README, current progress/checklist/handover, stage audits, BUILD-INFO and SHA256SUMS.
- [ ] ZIP integrity and every SHA256 entry verify.
- [ ] Physical-device acceptance is recorded separately from emulator results.

## Status

IN PROGRESS. Implementation commit and CI evidence are pending. Stage 4.29 remains the parent candidate; its latest fully green CI is run 49229673054. Physical-device acceptance for Build 54 remains pending.
