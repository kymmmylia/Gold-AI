# Stage 4.29 — Persistent Signal & Outcome Tracking

## Scope

Gold AI only: `com.goldai.mobile`. This stage does not import, combine or claim parity with Gold Quant AI's separate 28-feature engine. The original 28-feature model specification and source remain unavailable in this repository.

## Implementation

- Capture only fresh, qualified BUY/SELL decisions from the existing Gold AI M5 engine.
- Require the existing candidate/final-side consistency and a valid independently checked risk plan.
- Store one record per M5 decision candle so repeated refreshes or a same-candle direction change cannot inflate the sample.
- Persist history in a dedicated SharedPreferences store, separate from the manually maintained paper journal.
- Keep the most recent 500 tracked records.
- Update pending outcomes from subsequent completed M5 public-reference candles in foreground refreshes and, when opted in, Stage 4.28 background checks.
- Reuse `SignalQualificationEngine.resolveHistoricalOutcome` to preserve the established historical outcome rules and the 12-bar forward horizon.

## Outcome rules

- **WIN:** the target is reached first.
- **LOSS:** the stop is reached first, including a gap through the stop.
- **EXPIRED:** neither level is reached in 12 completed future M5 bars.
- **AMBIGUOUS:** one M5 candle touches both stop and target; excluded from win/loss totals.
- **DATA_GAP:** invalid OHLC, a short missing interval, a conflicting duplicate or a flagged post-signal anomaly prevents a trustworthy result.

Only resolved WIN/LOSS records are eligible for a descriptive hit rate. The UI hides that rate until at least 30 resolved outcomes exist. It is not a win probability, executed-trade record, broker fill or forecast.

## UI

- Signals: a dedicated Signal Outcome Tracker card with pending, win, loss, expired, ambiguous and data-gap counts plus recent records.
- Stats: a separate Auto Signal Tracking summary.
- Manual Trade Journal remains unchanged and is clearly labelled separately.

## Preserved safeguards

- Existing BUY/SELL/WAIT qualification and score weights.
- Existing 75/100 qualification threshold and 65% weighted MTF agreement.
- Existing M5 completed-candle, freshness, anomaly, spot/OHLC consistency, risk-plan and live-integrity guards.
- Existing manual paper journal, backup format and Mark Win / Mark Loss controls.
- Analysis/paper-research only; no broker order execution.
- Background monitoring remains opt-in and subject to Android JobScheduler deferrals.

## Regression coverage

- Fresh-only capture, WAIT rejection, stale/future timestamp rejection and invalid risk-plan rejection.
- One-record-per-M5-decision identity, including opposite-side same-candle deduplication.
- BUY and SELL target/stop outcomes.
- Same-candle ambiguity, gap-through-stop, short missing interval and 12-bar expiry.
- Stale/missing feed-quality gating and anomaly exclusion.
- Persistence codec round-trip, duplicate rejection and malformed-document recovery.

## Release verification

- Candidate: Gold AI v0.12.5 / versionCode 54.
- Package: `com.goldai.mobile`.
- Release signing identity must remain unchanged.
- CI run [49220148047](https://github.com/kymmmylia/Gold-AI/actions/runs/49220148047) passed: 324 unit tests; debug and signed release builds; package, version, signing-certificate and zipalign checks; source and All-in-One ZIP checksum verification; Build 53 → Build 54 in-place emulator update; and all three emulator suites covering background monitor/recovery, six-screen navigation, Signals tracker scrolling, Stats tracking summary and Live Chart controls.
- Physical-device acceptance remains pending. The emulator result does not claim that the user's physical phone has been tested. No claim of continuous background monitoring or real-world broker execution is made.
