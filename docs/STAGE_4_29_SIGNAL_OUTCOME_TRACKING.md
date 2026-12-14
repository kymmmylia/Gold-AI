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
- Physical-device acceptance on the user's actual Android phone remains pending; emulator success does not count as phone acceptance. The emulator result does not claim that the user's physical phone has been tested. No claim of continuous background monitoring or real-world broker execution is made.

## Post-sync emulator verification and QA harness correction

- The isolated rerun of workflow run [49224870321, attempt 2](https://github.com/kymmmylia/Gold-AI/actions/runs/49224870321) passed the build, signed release, package/signature checks, background-monitor smoke and navigation smoke.
- Its chart-suite job stopped before reaching Live Chart controls because `qa/smoke.py` asserted that the Signals screen's `SIGNAL OUTCOME TRACKER` text was visible after only 12 large scroll gestures.
- Uploaded screenshot evidence shows the test had reached the end of the tall Qualified Signal card; the tracker is present immediately after that card in `SignalsScreen` in `MainActivity.kt`. The test stopped one scroll too early. The run did not fail on an ADB screenshot timeout and the captured crash log was empty.
- The QA harness was corrected in commit `3dc04f4ecd7b975f888f47a89387b84a55458aac` to allow 18 scrolls and report visible UI labels if the tracker is still not found. This changes test navigation only; it does not change app signal logic or thresholds.
- The corrected full CI run [49228303397](https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397) passed: 324 unit tests; debug and signed release builds; package/version/signature/zipalign checks; Word generation from 22 Markdown files; source and All-in-One ZIP packaging; and all three emulator suites (navigation, background monitor and Live Chart interactions). The expanded scroll search found the tracker and the chart suite completed successfully.
- Physical-device acceptance remains pending.

## Latest CI and release-package verification

- The latest docs/package commit `1d26897a2d04322073db96dad05c48e58030fb75` passed CI run [49229673054](https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054), including build, navigation, background-monitor and chart emulator jobs.
- The signed v0.12.5 Build 54 APK, full-source ZIP, Word checklist and All-in-One ZIP were downloaded from that run. The All-in-One ZIP contains the current Markdown continuity records and audit files; every SHA256SUMS entry and ZIP integrity check passed.
- Actual-phone acceptance is still pending. Stage 4.29 must remain open until physical-device update-over, tracker persistence, Live Chart and opt-in background-monitor checks are completed.
