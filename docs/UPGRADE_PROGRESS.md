# Gold AI Android upgrades
Base integration branch: `gold-ai-upgrades`. Work on the current approved Gold AI feature branch / PR; do not commit directly to the base branch unless explicitly approved. Current candidate branch: `stage-4.30-m5-feed-timestamp-integrity` (PR #33, draft/open), stacked on Stage 4.29 branch `stage-4.29-persistent-signal-outcome-tracking` (PR #32, draft/open against `gold-ai-upgrades`).
## Stage 4.23 • 0.11.9 Build 48
Implemented separate scroll state on tab changes, immediate interval isolation, coalesced concurrent refreshes, grouped chart fetches, cached display calculations and frame-aware startup. Actions 49182574231 at 6ad8110 passed build, regression, signing/package verification and API 34 upgrade smoke from Build 47. Includes Stage 4.23 advanced MTF validation from e74fa4c, preserving the premium design from df69c0f. No additional change to trading rules. Real phone and extended performance checks remain open for Stage 5.
## Stage 4.24 • 0.12.0 Build 49
One bottom navigation bar with selected tab semantics, responsive header, Outlook quote, Signals card, scrolling chart intervals, tool version details, journal empty states and calendar loading/error counts. Retain premium artwork, gold and teal. No analysis, storage or key changes.
Actions 49184857429 at 30aa070 passed build, regression and 48 → 49 smoke. Standard and 1.3× captures reviewed, source and delivery hashes checked. Four original user references unavailable for exact comparison. Physical phone, extended monitoring and visual acceptance remain open.
## Stage 4.25 • 0.12.1 Build 50
Build 49 showed 0.79% vs 0.30% tolerance, correctly WAIT. No original paired timestamps, so cause remains unresolved. Both references are XAUS and can represent different moments. No price substitution or threshold widening.
Require a price timestamp, reject future and regressing quotes, mark failed refreshes untrusted. Restrict live snapshots to bars complete at request start so cached partial data cannot become a close. Block missing M5 closes, estimated break overlap and integrity faults. Display UTC pair, signed time gap, absolute difference and tolerance in Live Chart. Use existing foreground circuit-controlled recovery, with open-session comparison retries at up to once per minute under normal scheduling.
Actions 49191606103 at c73ff03 passed regression and 49 → 50 smoke after emulator disconnect and job retry. Delivery hashes checked. Paired captures showed 324s skew and a stale quote on retry. Physical device, sustained feed and session-transition monitoring remain for Stage 5.
## Stage 4.26 • 0.12.2 Build 51
See STAGE_4_26_SIGNAL_AUDIT.md. Correct OHLC trend scoring and M5 open/close comparison. Validate component totals, required rows, risk geometry, news, costs and regime before publishing. Preserve raw feed conflicts, combine hourly anomaly evidence, distinguish limited baselines and suppress untrusted zone overlays.
The original 28-feature model specification and source remain missing as documented in README. Do not claim model parity or import from another project. Actions 49198470704 at 4827083 passed 304 tests and signed 50 → 51 smoke. Package, source and hashes verified. Physical phone and long-duration verification remain open.
## Stage 4.27 • 0.12.3 Build 52
Live Chart supports horizontal drag, pinch and button zoom, fullscreen, line/candle modes and tap crosshair with UTC open and OHLC. Reset returns to the latest 75 bars. The chart follows the newest completed bar until panned away. It retains a timestamp anchor while browsing older data. Timeframe changes reset the viewport. The axis uses device time.
Levels shows active FVG and order blocks from their confirmation bar, plus up to three confirmed BOS/CHoCH markers. Hide projections for historical windows, gaps and untrusted data. Never join closes across gaps. Calculation, signing and local storage policies unchanged.
Actions 49205284793 at 2bb16ba passed 310 tests and upgrade smoke from 51. Source and hashes verified. Real chart captures showed pan, button zoom, line/candles, crosshair and hidden levels on gaps. Two-finger touch, physical-device acceptance and prolonged monitoring remain open.
## Stage 4.28 • 0.12.4 Build 53
Tools → Background Monitor. Off by default. One persisted Android job with battery-not-low constraint, 15 min standard or 30 min saver. Android may defer execution. No continuous service or exact alarms. Reopen after a force-stop. Checks resume on the next cycle after network or provider failure. Connectivity is sampled, so short outages may be missed.
Monitor uses shared Gold AI qualification, integrity and execution profile checks. Foreground reuses existing snapshots. Notify only qualified M5 decisions, fresh upcoming high-impact USD events and connection changes. Separate Android permission and channels. Device-local 100-event history includes muted events, distinct from journal and future outcome tracking. Turning off cancels scheduling, clears posted alerts and invalidates outstanding work.
Verify regression, actual 52 → 53 upgrade, opt-in, re-open, forced offline probes, permission and stop captures. Real-device battery, reboot, Doze/OEM behavior, long-running reliability and real qualified alert delivery remain open.
## Stage 4.29 • 0.12.5 Build 54 — Persistent Signal & Outcome Tracking
Adds a separate device-local store for fresh, qualified BUY/SELL M5 decisions. One record per M5 decision candle; WAIT, stale, conflicted and invalid-risk snapshots are not captured. The store is independent from the manual Trade Journal and does not alter its records, backup schema or manual outcome buttons.
Pending records are evaluated from subsequent completed M5 public-reference candles through the existing conservative historical outcome resolver. The observation horizon is 12 completed M5 bars. Outcomes are WIN, LOSS, EXPIRED, AMBIGUOUS or DATA_GAP; same-bar stop/target touches, recent conflicting duplicates, flagged anomalies and short missing intervals are excluded from win/loss counts. A descriptive hit rate remains hidden until 30 resolved WIN/LOSS records exist.
Foreground refreshes update the tracker. When Stage 4.28 background monitoring is explicitly enabled, background checks also update it only after fresh spot, M5 consistency and required timeframe evidence pass. No broker execution or additional market polling is added. Keeps the 75/100 qualification threshold, 65% MTF agreement, existing score weights and BUY/SELL/WAIT engine unchanged. Retains the newest 500 records in a separate local store.
Candidate: v0.12.5 / versionCode 54. CI run [49220148047](https://github.com/kymmmylia/Gold-AI/actions/runs/49220148047) passed 324 unit tests, debug and signed release builds, package/version/certificate/zipalign checks, source and All-in-One ZIP checksum verification, Build 53 → Build 54 in-place emulator update, and all three emulator suites (background monitor, navigation/tracker/Stats, Live Chart). Physical phone acceptance remains required. Stage 4.28's separate Build 53 smoke run previously encountered an ADB transport failure during airplane-mode recovery; this is recorded as a historical emulator limitation, not an app-engine failure.

## Next
4.30–4.33, Stage 5 audit and Stage 6 release. Keep com.goldai.mobile analysis only. Original 28-feature model equivalence remains unverified.


## Living documentation and account-continuity contract — mandatory for every stage

The canonical handover files are:
- `docs/UPGRADE_PROGRESS.md` — chronological implementation/build evidence.
- `docs/STAGE_CHECKLIST.md` — current stage status, completed work, next roadmap, test and deployment checklist.
- `docs/GPT_HANDOVER.md` — project identity, strict constraints, current state, build/test commands, known risks and copy/paste prompt for a new GPT account.

At the start of every stage, read all three files plus README and the relevant stage audit. Mark the stage IN PROGRESS in STAGE_CHECKLIST before code changes.

Before marking any stage COMPLETE, update all three files in the same feature branch/PR, update README's current candidate, and update relevant stage audit/QA notes. Record exact scope, user decisions, version/versionCode/build, commit SHA, CI run links, test totals, signed build/package/certificate/zipalign/checksum evidence, emulator and physical-device acceptance separately, failures, unresolved items, next stage and real artifact links. Never invent results or mark a failed/pending check complete.

For every new signed APK, regenerate a fresh Word (.docx) checklist from the latest Markdown documents and a full-source ZIP. The All-in-One ZIP must include the signed release APK, debug APK if available, full-source ZIP, BUILD-INFO, SHA256SUMS, latest Word checklist, latest STAGE_CHECKLIST.md, latest GPT_HANDOVER.md and relevant stage audit/release notes. Recalculate and verify all checksums after packaging and run a ZIP integrity test. Commit canonical Markdown documents to GitHub and provide actual downloadable APK, All-in-One ZIP and Word checklist links. If any packaging/document generation step is unavailable, record a concrete blocker and do not claim delivery complete.

New GPT accounts must read README, UPGRADE_PROGRESS, STAGE_CHECKLIST and GPT_HANDOVER first, then verify live branch/PR/CI. Never rely only on ChatGPT Memory or this account's conversation history.

## Historical chart smoke failures — superseded by successful reruns

Run [49221538920](https://github.com/kymmmylia/Gold-AI/actions/runs/49221538920) and isolated attempt [49224870321](https://github.com/kymmmylia/Gold-AI/actions/runs/49224870321) did not complete the chart suite. Investigation showed the latter failure was a QA harness scroll-limit false negative: the tracker card was below the long Qualified Signal card and the test stopped after 12 swipes. The harness was corrected to 18 swipes in commit `3dc04f4`. The corrected full run [49228303397](https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397) passed all emulator suites. Do not treat the historical failures as current blockers. Physical-device acceptance remains pending.

Current PR at last check: [#32](https://github.com/kymmmylia/Gold-AI/pull/32), draft/open. Verify current state before any merge or release.

## 2026-12-14 — Stage 4.29 post-sync chart smoke investigation

- Confirmed the post-sync chart smoke failure was not the previously suspected screenshot timeout. Workflow run [49224870321, attempt 2](https://github.com/kymmmylia/Gold-AI/actions/runs/49224870321) passed build/signing, monitor and navigation; the chart job failed at the tracker visibility assertion after 12 scrolls.
- Reviewed the uploaded `ui54-chart` artifact and `MainActivity.kt`: the tracker card is in `SignalsScreen` directly after the long Qualified Signal card. Screenshot evidence at the final failed iteration showed the bottom of the Qualified Signal card; the test had not scrolled far enough to reach the tracker. No app crash was recorded.
- Corrected `qa/smoke.py` in commit `3dc04f4ecd7b975f888f47a89387b84a55458aac` to allow 18 scrolls and include visible UI labels in a failure message. This is a test-harness correction only; no app logic, scoring, thresholds or signal rules changed.
- Corrected full CI run [49228303397](https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397) passed all emulator suites. Follow-up documentation/package run [49229673054](https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054) also passed all four jobs. Physical-device acceptance is still pending.
- The Android workflow now generates a fresh Word handover and includes the current Markdown continuity records and stage audits in every signed All-in-One delivery ZIP, with checksums covering all included files.

## 2026-12-14 — Stage 4.29 verification passed and portable delivery pipeline validated

- Workflow run [49228303397](https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397) completed successfully on commit `f33a1afe28d5faf1ae1eae1ae3c5adc9d4a7a854`.
- Regression: 324 tests, zero skipped, zero errors and zero failures.
- Debug and signed release builds passed. Package `com.goldai.mobile`, version `0.12.5`, versionCode `54`, release certificate SHA-256 and zipalign checks passed.
- Emulator smoke suites all passed: six-screen navigation, background monitor/recovery, and Signals tracker plus Live Chart controls.
- The QA harness scroll limit correction (12 to 18 scrolls) resolved the false-negative tracker assertion; no app logic or scoring thresholds were changed.
- The workflow generated a current Word handover from 22 Markdown files and packaged it with the APKs, full-source ZIP, README, current continuity Markdown and stage audits. The internal SHA256SUMS manifest and ZIP integrity were verified locally.
- Actual physical-device acceptance remains pending. PR #32 remains open/draft; no merge or public release was performed.

## Stage 4.30 — M5 feed timestamp integrity (IN PROGRESS)

- Branch: `stage-4.30-m5-feed-timestamp-integrity`, stacked on the Stage 4.29 candidate branch.
- Candidate release version: v0.12.6 / versionCode 55 / Build 55.
- Scope: enforce maximum 30-second pre-close skew between the public spot quote and latest completed M5 close; reject off-boundary M5 candle timestamps; validate completed-candle timestamp alignment across H4/H1/M30/M15/M5 in live signal integrity.
- Preserve the existing 90-second spot freshness gate, BUY/SELL/WAIT scoring weights and thresholds, MTF hierarchy, risk/news/anomaly/gap checks, journal/tracker storage, package ID and release signing identity.
- Tests and full CI verification are pending. Do not mark Stage 4.30 complete or deliver Build 55 until regression, signed build, signature/zipalign and all emulator suites pass.
- Stage 4.29 latest fully green CI: [49229673054](https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054). Its physical-device acceptance remains pending.

## 2026-12-14 — Stage 4.30 post-close test fixture corrected

- Initial Stage 4.30 push run [49232011856](https://github.com/kymmmylia/Gold-AI/actions/runs/49232011856) and PR run [49231986619](https://github.com/kymmmylia/Gold-AI/actions/runs/49231986619) each ran 330 unit tests and failed only `SpotOhlcConsistencyPolicyTest.postCloseSpotQuoteCanBeComparedWithTheCompletedM5Close` at line 202.
- Root cause: the test used `lastTimestamp = now - 360`, which is not aligned to the 300-second M5 epoch boundary. The new Stage 4.30 integrity rule correctly rejected the fixture. This was a test setup defect, not evidence that the production check should be relaxed.
- Test correction commit `6eadc7e98a310de1458d548c3dca16dd5ad75da5` now uses an aligned M5 open at `now - 300`, a quote timestamp five seconds after the close, and explicit assertions for the close and quote timestamps.
- No production code, 30-second pre-close skew limit, 90-second freshness limit, BUY/SELL thresholds or scoring weights were changed by this correction. Full regression and CI rerun are required.

## 2026-12-14 — Stage 4.30 Build 55 metadata and emulator baseline correction

- The corrected Stage 4.30 regression passed: 330 tests, zero skipped/errors/failures in run [49240177738](https://github.com/kymmmylia/Gold-AI/actions/runs/49240177738). Debug and signed release APK builds succeeded.
- `apksigner` reported the expected existing Gold AI release certificate SHA-256 `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`; zipalign verification passed.
- The release verification step failed only because the workflow's `aapt dump badging` grep still expected versionCode 54 / versionName 0.12.5 although Gradle declares 55 / 0.12.6. This was a stale workflow assertion, not a certificate mismatch.
- Corrected `app/build.gradle.kts` RELEASE_STAGE to Stage 4.30; corrected workflow package/version assertion to `com.goldai.mobile` versionCode 55 / versionName 0.12.6; updated emulator smoke UI assertion to BUILD 55; and replaced the stale Build 54 baseline checksum with the verified SHA-256 from run 49229673054 (`bb1dd5786533b1aa3328dd84ddedb1f5a5935d90e38a18bd7cdc08b0dda24a9d`).
- Fresh CI is required to validate the metadata corrections, signed Build 55, Build 54-to-55 install-over, all emulator suites and refreshed handover package. No Build 55 release is available until then.

## 2026-12-14 — Stage 4.30 Build 55 automated verification passed; live-feed acceptance remains open

- Current branch at verification: `stage-4.30-m5-feed-timestamp-integrity`; PR #33 remains open/draft against `stage-4.29-persistent-signal-outcome-tracking`. Stage 4.29 PR #32 remains open/draft against `gold-ai-upgrades`. Neither PR was merged.
- Latest CI run [49241728231](https://github.com/kymmmylia/Gold-AI/actions/runs/49241728231) passed all four jobs on commit `bf2039e799dff414a945d0d90e5b7c7e003c5b90`.
- Regression: 330 tests, zero skipped, zero errors, zero failures.
- Debug APK and signed release APK built. Release package identity verified as `com.goldai.mobile`, version `0.12.6`, versionCode `55`. Existing release certificate SHA-256 remained `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`; zipalign passed.
- Emulator update smoke installed Build 54 then Build 55 with `adb install -r` and no uninstall; six-screen navigation, background-monitor/recovery and Live Chart interaction suites all passed.
- Build 55 artifacts were generated: signed APK, debug APK, full-source ZIP, Word master checklist and All-in-One ZIP. The downloaded All-in-One archive passed ZIP CRC validation and all 28 SHA256SUMS entries verified. This package predates the present documentation refresh; the next CI run must regenerate the Word/ZIP with these latest continuity notes.
- **Live-feed finding:** the chart emulator showed spot timestamp `2026-12-14T08:18:00Z` and M5 close `2026-12-14T08:11:41Z`, a `+379 s` difference. The M5 timestamp was not aligned to a 300-second UTC boundary. The app correctly displayed `UNVERIFIED` and kept the signal at `WAIT`.
- XAUS public API documentation identifies `/api/v1/chart` as a Yahoo Finance-proxy OHLCV endpoint and says `points[].t` is Unix seconds, but it does not explicitly specify aligned candle-open semantics. `MarketDataRepository.fetchCandleSnapshotFromProvider` reads `points[].t` directly and currently does not inspect chart-response `data_state`. Do not round/floor/shift timestamps or loosen the 30-second pre-close / 90-second spot-freshness rules. Verify timestamp semantics and response freshness metadata, or replace the OHLC source with one that documents them.
- Stage 4.30 status is **PARTIAL**, not COMPLETE, until the provider timestamp/freshness contract is verified and the live M5 feed is accepted. Keep WAIT fail-closed. Stage 4.29 physical-device acceptance and Build 55 physical-phone acceptance remain separate pending checks.
- No signal scoring weights, BUY/SELL thresholds, risk gates, journal/tracker data, package identity, signing identity or broker-execution restrictions changed. No public deployment or PR merge occurred.

## 2026-12-14 — XAUS chart response contract correction

- Emulator feed diagnostics in CI run [49249001088](https://github.com/kymmmylia/Gold-AI/actions/runs/49249001088) showed six chart intervals failing with `The chart provider response has no updated_at timestamp.` Spot requests succeeded. This was caused by the app's over-strict validator, not evidence of HTTP 429.
- The live XAUS `/api/v1/chart` payload includes `data_state` but omits `updated_at`; the public chart example likewise shows `data_state` without `updated_at`. The validator now requires `data_state.status=fresh` and checks `updated_at` only when the field exists.
- Added a per-path 60-second in-memory chart response cache, matching XAUS's fair-use request to cache chart responses for at least 60 seconds. Added tests for cache TTL/path isolation and optional `updated_at`.
- Fixed the monitor smoke scroll-back assertion: the script now requires both `Enable monitoring` and `30 min • Saver` to be visible before tapping the monitor interval. The previous failure was a QA scroll-position IndexError, not an app crash.
- Next CI run must confirm fresh chart candles are accepted and expose the M5 close timestamp. The separate 30-second pre-close skew and timeframe boundary gates remain authoritative. If the provider timestamp is still off-boundary, keep the decision at WAIT and investigate its candle timestamp convention; do not normalize timestamps.
- Stage 4.30 remains PARTIAL pending fresh-feed verification, M5 timestamp alignment and Build 55 physical-device acceptance. No Stage 4.31 work until these checks are complete.


## Stage 4.30 • 14 December 2026 • Build 55 PARTIAL

[Run 49259470798](https://github.com/kymmmylia/Gold-AI/actions/runs/49259470798) passed monitor enable and restart persistence (ON • 30 MIN). Chart capture lost ADB. [Run 49262096832](https://github.com/kymmmylia/Gold-AI/actions/runs/49262096832) on `87decdd81dfac46d2d6bff72013eb617598c8740` passed 342 tests with zero failures, errors or skips, debug and signed builds, package/version, certificate, zipalign, emulator install-over, navigation and chart. The monitor return swipe lost ADB (exit 255). The isolated rerun was cancelled. [Run 49264811206](https://github.com/kymmmylia/Gold-AI/actions/runs/49264811206) at 03e776b129bd4f4dd15b1635e100d8323b85788d introduced serial emulator suites, swipe retry and a Biquote probe. The follow-up keeps swipes within the monitor scroll area and checks reported and observed quote age, explicit isOpen and unrounded bar times. Biquote remains QA only. The chart showed spot 10:18:00Z vs M5 close 10:12:46Z (+314 s) on 14 December. UNVERIFIED was correct. This is a failed feed acceptance check despite passing UI assertions.

The follow-up replaces truncating optLong with positive integer timestamp validation, preserves off-grid seconds, retries the return swipe and records an independent raw M5 sample in build logs. The sample is diagnostic only. Compare its tail offsets, gaps, duplicate and malformed counts with the emulator. A clean sample alone cannot establish candle-open semantics. The [XAUS schema](https://github.com/misix-git/xaus-api/blob/main/openapi.yaml) does not guarantee aligned opens. Require fresh data_state, validate supplied updated_at, keep the 60 s cache, 30 s pre-close and 90 s quote gates. Never normalize timestamps. Keep WAIT for unverified evidence.

The updated workflow uses a tracked-source ZIP and versioned Word file, includes the audit as release notes, tests ZIPs, verifies extracted SHA256SUMS entries and prints final hashes. Local QA covered retry exhaustion/recovery, malformed and duplicate sample rows, workflow syntax and a temporary packaging fixture including corruption detection. New Android CI, actual package verification and separate Build 54 and 55 phone acceptance are pending. No Stage 4.31.

Build identity for the cited run: com.goldai.mobile v0.12.6 (55), certificate SHA-256 66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f. The prior workflow generated a manifest but did not check the extracted archive. Do not transfer previous hashes to the new candidate.


## Verified Build 55 snapshot • 14 December 2026 • Stage 4.30 PARTIAL

[Run 49265128744](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744) at `23bb888243dd3068a65f7eaa29ae764f86c88d85` supersedes the cancelled 49264811206. All four jobs passed for com.goldai.mobile v0.12.6 / versionCode 55. 344 tests, zero failures, errors or skips. Debug and signed APK, package, signing identity and zipalign passed. Build 54 → 55 emulator installation, navigation, monitor (ON • 30 MIN persisted after restart) and Live Chart passed. All three archive integrity tests and 29 extracted manifest entries passed. These artifacts include the Markdown and Word snapshot at the tested commit, before this post-run evidence entry.

[Signed APK](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744/artifacts/16739994277) · [Word](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744/artifacts/16739264445) · [Source](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744/artifacts/16740158432) · [All-in-One](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744/artifacts/16741115163) · [Biquote probe](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744/artifacts/16740162608)

**Live acceptance failed.** At 10:32:28 UTC, XAUS status fresh, updated_at null or absent. Of 892 rows, zero malformed or duplicate times and one off-grid timestamp, the final point at 10:22:07 UTC (127 s off-grid). Four adjacent deltas differed from 300 s. Chart smoke later showed spot 10:42:00 UTC vs M5 close 10:37:07 UTC, UNVERIFIED. Monitor recorded WAIT. The matching offset does not establish timestamp semantics. Do not adjust timestamps or treat fresh status as proof of a valid bar.

Biquote QA at 10:29:27 UTC passed one snapshot (100 closed bars, last close 10:25 UTC). No production switch. Repeat across rollovers and session changes. Verify documented open/closed semantics, freshness, gaps, coverage for all required timeframes and provider use terms before proposing adoption. Preserve fail-closed gates. Build 54 and 55 physical phone checks remain separate and pending. Do not start 4.31.

SHA-256 from the verified build job (inner files, not GitHub wrappers)

```text
c69a2869c01f7802f269e702505770be98d985cab0d10200b2c779834afd7535  delivery/Gold-AI-v0.12.6-Build-55-debug.apk
f2eba65eca528688685abe32e3d6792842ba4dd6d2205aa463594057cd08600f  delivery/Gold-AI-v0.12.6-Build-55.apk
ce4dad8539fe679edba4fd9a25c188a15b9a2cd8cf2a28d3659d131df784a109  delivery/Gold-AI-v0.12.6-Build-55-Master-Checklist-and-Handover.docx
fef45abb990c231a070befea1d3f9b162edeeb1dd9fcda8bb8cb309f3fc2e68c  delivery/Gold-AI-v0.12.6-Build-55-Full-Source.zip
858d87daf41b8126ffe48e8fd19ce86561727df0ec8b87c8e642a5de298d7878  Gold-AI-v0.12.6-Build-55-ALL-IN-ONE.zip
```


## 2026-12-14 — Stage 4.30 alternative-feed verification expanded

- The Build 55 CI run [49265128744](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744) passed 344 unit tests, debug/signed APK, package identity, existing signing certificate, zipalign, Build 54-to-55 emulator install-over, navigation, background monitor and Live Chart. The chart smoke observed spot 10:42:00Z versus M5 close 10:37:07Z; the close was off the 300-second boundary, so UNVERIFIED/WAIT remains correct.
- XAUS raw M5 sample: 892 rows, zero malformed and duplicate timestamps, one off-grid final timestamp (10:22:07Z, offset 127 seconds), and four non-300-second adjacent steps. The endpoint reports fresh status but no updated_at; freshness does not establish candle timestamp semantics.
- Biquote was independently probed in two CI builds: 10:27:36Z (mid 3683.893, source ScoreCM.com, reported quote age 1 second, 100 closed M5 bars, latest closed age 155 seconds) and 10:29:29Z (mid 3680.954, source ScoreCM.com, reported quote age 0 seconds, 100 closed bars, latest closed age 269.5 seconds). Both snapshots had zero off-grid closed bars, duplicates, malformed OHLC rows or gaps in the latest 30 closed bars. Both snapshots occurred in the same 10:25–10:30 candle window; they do not yet prove a rollover transition.
- Biquote documentation specifies UTC bar-open timestamps and an explicit isOpen flag for the forming candle. It identifies ScoreCM.com as the XAUUSD tick source. Its terms permit using data inside an app, but describe the data as indicative, without an SLA, and potentially different from a particular broker. It is not Market4You price parity.
- QA is being expanded to validate every bar timestamp (including the forming bar), strict isOpen typing, duplicates, continuity, a second sample after the next M5 boundary, and same-window comparison against XAUS spot. Price difference will be recorded without inventing an acceptance threshold. No app provider switch until repeatable evidence and user approval.
- Stage 4.30 remains PARTIAL. Preserve XAUS fail-closed WAIT, the 30-second pre-close and 90-second quote-freshness gates. No Stage 4.31 until the feed contract is accepted. Build 54 and Build 55 physical-phone acceptance remain separate pending checks.


## 14 December 2026 • Two observed M5 rollovers • PARTIAL

[Build 55 run 49269483466](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466) at `c370f96e4fc02886a6090f2ac041a44b7bacc4cf` passed all four jobs. Gold AI com.goldai.mobile v0.12.6 (versionCode 55) passed 344 Android unit tests (zero skips, failures or errors), 8 Python QA tests, debug and signed release builds, certificate, package/version and zipalign checks. Build 54 → 55 install-over, navigation, Live Chart and background monitor passed on emulators. ON • 30 MIN persisted on restart. All 29 extracted manifest entries and source, Word and delivery archive integrity checks passed. Android can defer scheduled work. Physical Build 54 and 55 checks remain separate and pending.

[Signed APK](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466/artifacts/16741817290) · [Original Word](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466/artifacts/16742156776) · [Original source](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466/artifacts/16741068750) · [Original bundle](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466/artifacts/16740973853) · [First rollover](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466/artifacts/16742455849)

**Production XAUS feed acceptance failed.** The independent chart response had one off-grid tail among 897 rows (111 s offset). Chart smoke showed 11:05:30 UTC spot vs 11:00:51 UTC M5 close, UNVERIFIED. Monitor logged WAIT. A later independent response marked fresh had one off-grid tail among 902 rows (190 s offset). No rounding, discarding the tail to promote an earlier bar, or relaxing the 30 s pre-close or 90 s freshness guards.

[Evidence-only run 49275158979](https://github.com/kymmmylia/Gold-AI/actions/runs/49275158979) at `55fedf9835f8e4a9775b0d680307b7e8e0aa7879` passed 13 Python tests. It did not rebuild Android. Strict QA now rejects submicrosecond candle fractions, absent, multiple, future or nonadjacent forming bars in open sessions, and stale or invalid quote pairs. [Second rollover evidence](https://github.com/kymmmylia/Gold-AI/actions/runs/49275158979/artifacts/16745555735).

Biquote M5 passed two individual rollover observations at 10:55 and 11:25 UTC. In each, the forming bar became the latest closed bar and the close advanced 300 s. All four samples had 100 closed bars. These are isolated observations, not a continuous session test. Price differences below are absolute, relative to XAUS. Gaps between quote times limit interpretation.

| Sample UTC | ScoreCM.com via Biquote age (s) | XAUS age (s) | Quote gap (s) | Difference |
| --- | ---: | ---: | ---: | ---: |
| 10:53:30 | 2.05 | 33.23 | 30 | 0.017962% |
| 10:55:15 | 0.79 | 106.49 | — | excluded, stale XAUS |
| 11:24:43 | 1.13 | 74.68 | 73 | 0.020377% |
| 11:25:15 | 1.40 | 16.00 | 14 | 0.013915% |

The seven-interval probe observed 100 closed bars and one current forming bar per interval with no duplicate, off-grid, malformed or invalid OHLC rows. Nonstandard steps in the last 30 closed bars were M1/M5/M15 zero, M30/H1/H4 one each and D1 five. Session breaks were not classified. Direct H4 evidence does not validate Gold AI’s existing H1-to-H4 aggregation.

[API reference](https://biquote.io/docs/) and [terms](https://api.biquote.io/terms.html) checked 14 December. In-app display, caching and derived analysis are permitted subject to upstream rights. No raw-feed redistribution or guaranteed tradable prices. Data is indicative without an SLA. No timestamp-matched Market4You bid/ask observations were available. ScoreCM.com cannot establish broker parity. No price-deviation cutoff was inferred.

Next, capture gap endpoints, distinguish provider outages from documented session breaks, check H1 aggregation and repeat at a session transition. Compare synchronized Market4You bid/ask midpoint observations if provided. Keep the production XAUS feed and WAIT safeguards. Obtain explicit approval before any provider change. No Stage 4.31 until live acceptance is resolved.

Original run 49269483466 SHA-256 values (files inside GitHub wrappers). Signing certificate 66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f. A documentation refresh retains both APK hashes and generates new archive and Word hashes in its own job log.

```text
de0a3cf4c45a7d6167d3f8e345e7fdf3b590f95f6699cc4acf84b89145d0d1c0  delivery/Gold-AI-v0.12.6-Build-55-debug.apk
60e055b0fde9f98f3e2dfaf7993d9c292ef46f0416b215175bf262f7207c5677  delivery/Gold-AI-v0.12.6-Build-55.apk
e9b0dc67364650b8049e25089feda3a121ab363bf491e58f9979fcc2d05ad963  delivery/Gold-AI-v0.12.6-Build-55-Master-Checklist-and-Handover.docx
292554904daabc6adf6f811a663b1537b96215b2f104460d5f8019182efc4194  delivery/Gold-AI-v0.12.6-Build-55-Full-Source.zip
3942c8215cfd4d291d7b0b51249838751b948ffc3c9f9631ed590779c9ff8e64  Gold-AI-v0.12.6-Build-55-ALL-IN-ONE.zip
```


## 14 December 2026 • Evidence-only run 49278281583 • Stage 4.30 PARTIAL

[Run 49278281583](https://github.com/kymmmylia/Gold-AI/actions/runs/49278281583) on commit `1b6601b56836017404590036ab5786c67a7aa47d` completed successfully. It was intentionally evidence-only: 18 Python QA tests passed, the independent M5 probe ran, and the Biquote probe artifact [16747471784](https://github.com/kymmmylia/Gold-AI/actions/runs/49278281583/artifacts/16747471784) was uploaded. Android smoke/build/refresh jobs were skipped; this run did not produce a new APK.

**Production XAUS still fails M5 timestamp acceptance.** At 11:42:54 UTC, the raw chart response reported `data_state.status=fresh`, `updated_at=null`, 906 rows, zero malformed rows and duplicates, but one off-grid tail at `2026-12-14T11:32:21Z` (141 seconds off the 300-second grid) and four non-300-second adjacent steps. Fresh status does not prove valid candle-open semantics. Keep the raw timestamp unchanged and retain UNVERIFIED / WAIT; do not round, floor, shift or discard the latest bar.

**Biquote M5 rollover candidate passed again.** Two snapshots at 11:42:55 and 11:45:15 UTC each returned 100 closed bars and one forming bar, with zero off-grid timestamps, duplicates, malformed/invalid OHLC and gaps in the latest 30 closed bars. The latest closed M5 open advanced exactly 300 seconds (11:35 → 11:40 UTC), and the prior forming bar became the latest closed bar. The tick source was ScoreCM.com. This remains a QA candidate, not production acceptance.

Two Biquote-vs-XAUS comparisons were descriptive only: quote-time gaps were 86 seconds and 45 seconds; absolute differences were 0.014449% and 0.051693%. These are not synchronized Market4You bid/ask comparisons and no price-deviation threshold has been approved.

**Interval-gap diagnostics (100 closed bars per interval):** M1 and M5 had no observed gaps; M15 had one historical gap outside the latest 30; M30 had two historical gaps (one overlapped the documented ScoreCM daily break, one was a weekend-sized gap); H1 had four (three daily-break overlaps as context only and one recent weekend-sized gap); H4 had four (one recent weekend-sized gap); D1 had 17, including five recent weekend missing-day gaps. A no-tick window may produce no candle, but each gap is not thereby proven legitimate. ScoreCM's published XAUUSD schedule effective 1 November 2026 is 23:00–21:59 GMT with a 22:00–22:59 daily break ([source](https://www.scorecm.com/en/insights/news/forex/updated-trading-hours-due-to-us-daylight-saving-time)). Biquote documents that its OHLC history combines Yahoo Finance bootstrap, live tick aggregation and MT5 historical feeds; bars use UTC openTime and a window with no ticks produces no candle ([API reference](https://biquote.io/docs/)). Therefore ScoreCM hours are context only, not proof of the source or cause of every OHLC gap.

**H1-to-H4 comparison:** the Biquote snapshot contained 100 closed H1 and 100 closed direct-H4 bars. Within the shared H1 history window (8 December 04:00 to 14 December 04:00 UTC), the strict four-contiguous-H1 aggregation produced 21 complete H4 buckets; all 21 shared buckets matched direct H4 OHLC exactly. Five direct-H4-only buckets at 20:00 UTC (8, 9, 10, 11 and 13 December) had no matching complete H1-derived bucket. The app's strict aggregator intentionally rejects incomplete H1 buckets; do not synthesize them. This is a Biquote diagnostic, not validation of the XAUS runtime feed or Market4You.

**Session-policy caution:** Gold AI's generic `MarketSessionPolicy` currently estimates a 21:00–22:00 UTC daily maintenance window. ScoreCM's published winter XAUUSD window is one hour later. Biquote's OHLC is multi-source and Gold AI's production feed remains XAUS, whose applicable session schedule is not verified here. Do not copy ScoreCM's hours into the app or change session policy without the production provider's documented schedule; review this as an open source-specific risk.

Biquote's terms allow in-product display, caching and derived analysis, but prohibit raw-feed redistribution and state that prices can be delayed, interrupted, incomplete, wrong or different from a particular market ([terms](https://api.biquote.io/terms.html)). No provider switch, code change to production feed, PR merge or broker execution was made.

**Remaining gates:** verify XAUS candle-open timestamp semantics and obtain repeated aligned live M5 samples; investigate session/weekend gap endpoints without assuming all gaps are expected; repeat at a relevant session transition; obtain synchronized Market4You bid/ask midpoint evidence if available; complete separate Build 54 and Build 55 physical-phone acceptance. Stage 4.30 remains PARTIAL. Do not start Stage 4.31.


## 14 December 2026 • XAUS timestamp persistence and age • Stage 4.30 PARTIAL

**Signed Android snapshot.** Gold AI com.goldai.mobile v0.12.6 / versionCode 55. [Run 49285889107](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107) at `c1b587010d315760b883b719f742d07a4a66d50c` passed 345 Kotlin tests (zero failures, errors or skips) and 24 Python tests. The new H1 gap regression checks that an incomplete four-hour bucket is excluded and RECENT_GAP reaches H4. Debug, release, signature, package/version, zipalign and 29 extracted manifest checks passed. Original source, Word and All-in-One archive integrity passed. Certificate SHA-256 66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f.

[Signed APK](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107/artifacts/16751068151) · [Original Word](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107/artifacts/16750298812) · [Original source](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107/artifacts/16750833544) · [Original bundle](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107/artifacts/16750233749)

**Emulators.** Navigation and Live Chart passed. Chart showed spot 12:42:30 UTC vs M5 close 12:37:43 UTC, UNVERIFIED. Monitor first lost ADB during a swipe (exit 255, emulator connection refused). [Isolated rerun](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107/job/151651859147) passed Build 54 → 55 install-over, ON • 30 MIN after restart and WAIT on the off-grid close. Android can defer jobs. Separate Build 54 and 55 phone checks remain pending.

**Feed QA.** [Initial series](https://github.com/kymmmylia/Gold-AI/actions/runs/49285471990) was cancelled by another push after one sample. QA and Android now use separate concurrency groups. [Run 49287276421](https://github.com/kymmmylia/Gold-AI/actions/runs/49287276421) at `a54c34c3e8e274bc80b6b2a62f3c1795fe88c3d5` passed 27 tests. [Run 49289331748](https://github.com/kymmmylia/Gold-AI/actions/runs/49289331748) at `e75eec8badaafd69828eb1960b6ff68d2ed633d3` passed 29 tests including freshness metadata. These checks do not rebuild Android. [Latest JSON evidence](https://github.com/kymmmylia/Gold-AI/actions/runs/49289331748/artifacts/16752523089).

| UTC observation | Raw final t (UTC) | Seconds off grid | Observed age (s) |
| --- | --- | ---: | ---: |
| 12:34:12 | 12:23:29 | 209 | 643 |
| 12:36:57 | 12:26:24 | 84 | 633 |
| 12:39:42 | 12:29:24 | 264 | 618 |
| 12:45:43 | 12:35:32 | 32 | 611 |
| 12:48:28 | 12:37:32 | 152 | 656 |
| 12:51:13 | 12:40:03 | 3 | 670 |

**Live acceptance failed.** All six responses were marked fresh with exactly one off-grid point each. In both series, the first two final timestamps disappeared inside later overlapping history while the preceding aligned timestamps persisted. In the second series, data_state.as_of matched the final t, source was upstream and reported age_seconds was zero despite the observed ages. No usable updated_at was supplied. The [XAUS API](https://xaus.com/api/) documents Unix seconds but does not establish a stable M5 open or the applicable session schedule. This is evidence of changing final timestamps, not proof of their intended meaning. Never drop, round or shift them. Keep UNVERIFIED / WAIT, 30 s pre-close and 90 s quote gates.

XAUS irregular M5 steps included 21:55 → 23:00 UTC on 9 and 10 December and 11 December 21:55 → 13 December 23:10. These do not establish an official session rule. Do not substitute ScoreCM hours for the approximate app schedule.

**Candidate only.** Biquote passed additional M5 transitions at 12:35 and 12:50 UTC. Run 49287276421 matched all 22 shared complete H1-derived and direct H4 buckets, with five direct-only buckets. The gap-endpoint check identified a missing D1 window [4 December 00:00, 6 December 00:00) UTC containing an observed H4 open on 4 December at 16:00. This was also present in run 49278281583. A weekend-only explanation is insufficient. No missing bar was synthesized. Mixed OHLC provenance and ScoreCM.com quotes do not demonstrate Market4You parity.

**Next.** Obtain a documented XAUS definition of the final point, upstream age and applicable session window. Check at a documented transition and verify repeated aligned, current live bars. Investigate the D1 discrepancy and compare synchronized Market4You bid/ask midpoints if available. No score, provider or session change. Explicit approval required for any provider change. No Stage 4.31.

Original inner file SHA-256 from 49285889107. Refreshed documentation changes Word and archive hashes. The refresh job verifies both APKs and logs the new hashes.

```text
7c6c0f582a7863ffcfb4bec685d02e28cb5040a8784674dfda3392739de15f12  delivery/Gold-AI-v0.12.6-Build-55-debug.apk
6e615c520293e945fbd848b3e7de267ef5209d02fc5fa28e42780ebb5d57fe7e  delivery/Gold-AI-v0.12.6-Build-55.apk
3efc1b5c5fc368b6f270857873c15735a9290ad39b0cb14c33900807fb612e67  delivery/Gold-AI-v0.12.6-Build-55-Master-Checklist-and-Handover.docx
0a093a82bc672cf134ee6d1216517af401ec007c0958e23607b1c3d1e1eea06f  delivery/Gold-AI-v0.12.6-Build-55-Full-Source.zip
5dbb99db06bee41fe6f8d58490afef61000b442b2e83566ad8a89cf9e33c200e  Gold-AI-v0.12.6-Build-55-ALL-IN-ONE.zip
```


## 14 December 2026 • HTTP timing versus chart timestamps • PARTIAL

[Evidence run 49291159679](https://github.com/kymmmylia/Gold-AI/actions/runs/49291159679) at `b5e9d1de0c01dbf3eaeeeb9fec6d9f2377a7650c` passed 35 Python tests, including absent/malformed headers, signed time differences, clock skew, different grids and failure isolation. [JSON reports](https://github.com/kymmmylia/Gold-AI/actions/runs/49291159679/artifacts/16752779858). This QA change made no Android, provider, scoring, session or signing change. The signed candidate remains com.goldai.mobile v0.12.6 (55) from [run 49285889107](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107) at c1b587010d315760b883b719f742d07a4a66d50c. Its 345 Kotlin tests and emulator checks passed after the isolated monitor retry.

**XAUS live acceptance failed.** Three sequential rounds requested the same M1, M5 and M15 chart paths used by the app. All nine responses reported fresh and zero provider age, yet every series had exactly one off-grid point at its end. HTTP Date was within one second of receipt for each request. Across the nine, HTTP Age ranged from 7 to 59 seconds. The observed lag of the final point ranged from 613 to 710 seconds, rounded to whole seconds. A recent HTTP response cannot establish a recent market observation.

| M5 receipt UTC | Raw final t / as_of UTC | Offset (s) | HTTP Age (s) | M5 point age (s) | M1 point age (s) | M15 point age (s) |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 12:55:55 | 12:45:31 | 31 | 21 | 624 | 648 | 617 |
| 12:58:40 | 12:48:27 | 207 | 7 | 613 | 687 | 664 |
| 13:01:25 | 12:49:35 | 275 | 52 | 710 | 655 | 678 |

Each interval used its own receipt time. Earlier M5 final timestamps disappeared inside later overlapping history while the preceding aligned point remained. All three M5 responses reported source upstream and lacked a usable updated_at. [XAUS documentation](https://xaus.com/api/) describes generation-time freshness and Unix-second t. It does not confirm an aligned open for the final point. The measured HTTP cache age alone does not explain these observations. Do not infer a specific upstream cause or impose an M5 response-age rule on longer interval opens. Never normalize or discard the last bar. Preserve UNVERIFIED / WAIT and the 30 s and 90 s safeguards.

Biquote passed the 13:00 UTC M5 rollover. The two absolute differences against XAUS were 0.122305% and 0.107904% at 55 and 76 seconds of quote skew. No synchronized Market4You reference or approved price threshold was available. All 21 shared H4 buckets matched the strict H1 aggregation. The 4 December H4 observation inside the D1 gap remains unresolved.

**Next checks.** Obtain the production provider's documented final-point meaning and session calendar, verify fresh aligned samples across a documented transition, and check synchronized Market4You observations if available. Do not infer acceptance from additional midday samples. Keep XAUS until explicit approval for any provider change. Physical Builds 54 and 55 remain separate pending checks. Hold Stage 4.31.


## 2026-12-14 — Stage 4.29 carry-forward verification

- The latest Stage 4.29 documentation/package commit `1d26897a2d04322073db96dad05c48e58030fb75` passed CI run [49229673054](https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054); build, navigation, background-monitor and chart jobs all passed.
- The signed Build 54 release package and All-in-One ZIP were verified, including ZIP integrity and SHA256SUMS.
- Actual-phone acceptance remains pending. Stage 4.29 is not closed until Build 54 is installed over the existing app and the tracker, six-screen navigation, Live Chart and opt-in monitor are checked on the physical phone.


## 2026-12-14 — Stage 4.30 cross-endpoint evidence • PARTIAL

Evidence-only run [49293935091](https://github.com/kymmmylia/Gold-AI/actions/runs/49293935091) passed 42 Python QA tests. One observed comparison recorded spot quote age 44 seconds, first-party intraday age 327 seconds and Yahoo-proxy chart M5 tail age 639 seconds. The chart M5 point was approximately 312 seconds older than the first-party intraday point. This does not establish root cause or candle open/close semantics. No production provider, parser, signal, session or signing change. Preserve raw timestamps, keep WAIT on unverified data and hold Stage 4.31.


## 2026-12-14 — Stage 4.30 Build 55 branch-sync verification

[PR CI run 49302158216](https://github.com/kymmmylia/Gold-AI/actions/runs/49302158216) passed 345 Kotlin tests and 42 Python QA tests. Debug and signed release APK builds passed; package identity is `com.goldai.mobile`, versionName `0.12.6`, versionCode 55, and the persistent signing certificate SHA-256 remained `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`. Build 54 → 55 emulator install-over, background monitor/restart persistence, six-screen navigation and Live Chart interactions passed. All three emulator suites passed. The generated Build 55 APK, full-source ZIP, Word handover and All-in-One ZIP passed packaging, ZIP integrity and checksum verification. This is a QA candidate, not a production-approved release; actual-phone acceptance remains pending.

The emulator correctly kept the signal at WAIT and displayed UNVERIFIED when the M5 timestamp was off-grid. The Live Chart comparison showed spot UTC `14:08:31Z` and M5 close UTC `14:03:32Z`; the timestamp alignment gate prevented directional output. No scoring thresholds, strategy rules, provider configuration or broker-execution capability changed.

## 2026-12-14 — XAUS chart timestamp contract review • Stage 4.30 PARTIAL

Reviewed the [live XAUS API documentation](https://xaus.com/api/) and [machine-readable OpenAPI YAML](https://github.com/misix-git/xaus-api/blob/main/openapi.yaml). The chart endpoint documents OHLCV `points[].t` as Unix seconds but does not define candle-open versus candle-close semantics, boundary-alignment guarantees or final-point completion state. The general `data_state` block describes core gold-price freshness at response generation, not per-candle age. The chart example omits `updated_at`; live probes also returned it absent/null. The live docs changelog lists v1.7 while the checked-in OpenAPI YAML is v1.5. The live docs describe `/intraday` as five-minute `t,p` samples, whereas the older OpenAPI summary says two minutes; neither representation supplies OHLC.

Independent raw M5 probe [49302146499](https://github.com/kymmmylia/Gold-AI/actions/runs/49302146499) recorded 934 rows, zero malformed/duplicate/out-of-order timestamps, one off-grid tail at `13:51:52Z` (112-second offset), four non-300-second steps and tail age 672.61 seconds at receipt `14:03:04.610Z`. The payload said `data_state.status=fresh` and `age_seconds=0`, but `as_of` was 672.61 seconds old and `updated_at` was absent; HTTP Age was 27 seconds. Cross-endpoint run [49293935091](https://github.com/kymmmylia/Gold-AI/actions/runs/49293935091) separately observed spot age 44 seconds, first-party intraday tail age 327 seconds and chart M5 tail age 639 seconds. These observations show freshness metadata/transport cannot substitute for chart-candle validation; they do not prove the upstream root cause.

No provider switch, timestamp normalization, synthetic OHLC, session-policy change, score/threshold change or PR merge was made. Keep WAIT fail-closed. Obtain written provider semantics, repeat observations across a documented session transition, compare synchronized Market4You bid/ask evidence if available, and complete separate Build 54/55 phone acceptance. Stage 4.30 remains PARTIAL; hold Stage 4.31.


## 2026-12-14 — Repeated XAUS M5 evidence and latest Build 55 CI

[Feed QA run 49306797342](https://github.com/kymmmylia/Gold-AI/actions/runs/49306797342) passed 42 Python tests. The cross-endpoint sample recorded spot quote age 67.50 s, first-party intraday tail age 379.62 s and chart M5 tail age 659.78 s. The chart tail was 280 s older than intraday. Three sequential M5 tails were 14:05:38Z, 14:08:42Z and 14:11:14Z; measured ages were 659.54 s, 641.12 s and 654.61 s, and grid offsets were 38 s, 222 s and 74 s. Every response still reported `data_state.status=fresh` and `age_seconds=0`, with no usable `updated_at`, one off-grid tail and four non-300-second steps. No candle timestamp semantics can be inferred from these observations.

The Biquote probe returned PASS_CANDIDATE for its limited rollover tests, but its documented ScoreCM.com source does not establish Market4You parity. No provider switch was made.

[PR CI run 49306810427](https://github.com/kymmmylia/Gold-AI/actions/runs/49306810427) passed 345 Kotlin tests, 42 Python tests, signed Build 55 package/certificate/zipalign checks, Build 54 → 55 emulator install-over and all three emulator suites. The Live Chart emulator retained UNVERIFIED and the Signals screen retained WAIT. The latest signed APK, All-in-One ZIP, full-source ZIP and Word handover were generated and checksum/ZIP-integrity verified. Actual-phone acceptance for Builds 54 and 55 remains pending. Stage 4.30 remains PARTIAL; hold Stage 4.31.


## 2026-12-14 — Stage 4.30 latest feed evidence and Build 55 CI retry • PARTIAL

Evidence-only run [49310468777](https://github.com/kymmmylia/Gold-AI/actions/runs/49310468777) passed 42 Python QA tests. The cross-endpoint sample recorded spot age 80.00 s, first-party intraday tail age 244.24 s and chart M5 tail age 683.48 s. The chart tail was 439 s older than the intraday tail. Chart `data_state` said fresh/age 0 while its `as_of` was 683.48 s old and `updated_at` was absent. Three sequential M5 tails were 14:22:57Z, 14:26:50Z and 14:28:55Z; their ages were 683.06 s, 615.78 s and 656.53 s, with grid offsets 177/110/235 s. Every sample had one off-grid tail and four non-300-second adjacent steps. Earlier tail timestamps disappeared inside later overlapping responses while the preceding aligned bar remained.

Biquote passed two limited M5 rollover snapshots (closed-bar age 261.16 s before and 19.65 s after rollover), but its ScoreCM.com tick source and 77–80 s quote-time gaps do not establish Market4You parity. Price differences of 0.10014% and 0.046383% are descriptive only. No production provider switch.

PR CI [49310485840](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840) passed on attempt 2: 345 Kotlin tests, zero skips/errors/failures, debug and signed builds, package/version/certificate/zipalign checks, Build 54 → 55 emulator install-over, and monitor/navigation/chart suites. The first monitor attempt lost ADB during the airplane-mode probe; the isolated retry passed. Monitor ON 30 MIN persisted after restart, 15 MIN selection worked, offline/restored history was recorded, and stopping the monitor persisted after restart. Chart smoke showed spot 14:48:30Z vs M5 close 14:42:59Z (+331 s), UNVERIFIED; Signals stayed WAIT. This confirms the safety gate, not feed acceptance.

Artifacts: [signed APK](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16762384771), [All-in-One ZIP snapshot](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16764376335), [source ZIP](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16763133892), [Word checklist snapshot](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16764031643).

PR #33 remains open/draft and unmerged. Stage 4.30 remains PARTIAL; actual-phone acceptance for Builds 54/55 and written XAUS timestamp/session semantics remain pending. Hold Stage 4.31, preserve raw timestamps and all existing guards, keep WAIT fail-closed.


## 2026-12-14 — Stage 4.30 SignalR transport feasibility and XAUS clarification preparation • DESIGN ONLY

Audited the active Gold AI code at `bf90a49603924b176e2a0a8c92cb835f4d7f4f11`. Android currently calls XAUS REST directly through `MarketDataRepository.kt` / `HttpURLConnection`; `MainActivity.kt` owns foreground spot and timeframe refresh loops. There is no backend project, SignalR Hub, or SignalR client dependency. The Android app has minSdk 26 and INTERNET permission.

Reviewed the published [XAUS API documentation](https://xaus.com/api/): spot is edge-cached 60 s, the first-party intraday endpoint samples every five minutes and is not OHLC, chart returns OHLCV with Unix-second timestamps and has a 20 requests/minute/IP limit. The public guide reviewed does not document a WebSocket/tick-stream endpoint. SignalR layered over this REST source would only rebroadcast the same cached cadence; it cannot create tick-level data or repair stale/off-grid candles.

Recorded the architecture decision in `docs/STAGE_4_30_SIGNALR_TRANSPORT_DECISION.md`: use ASP.NET Core SignalR only as downstream transport from a validated upstream provider through a hosted backend worker. Keep provider timestamps separate from server receipt timestamps, require monotonic sequence and explicit candle completion state, resynchronize from a snapshot after reconnect, and pass accepted events through the existing pipeline and integrity gates. The official Microsoft Java client supports Android API 16+, but its documented limitations include no SSE or transport fallback. Implement explicit reconnection and REST fallback.

Prepared `docs/XAUS_PROVIDER_CLARIFICATION_REQUEST.md` with questions about candle timestamp meaning, forming/final bars, `data_state` scope, `updated_at`, cache cadence, session calendar, upstream attribution and streaming availability. Draft only; not sent.

No SignalR dependency, backend, provider switch, paid service, APK change or trading execution was introduced. Keep current 30-second pre-close and 90-second spot freshness gates and WAIT fail-closed behaviour. Stage 4.30 remains PARTIAL; Stage 4.31 stays on hold.

Latest PR run [49316176702](https://github.com/kymmmylia/Gold-AI/actions/runs/49316176702) attempt 2: build, monitor and navigation passed; chart retry was still running after attempt 1 lost its emulator during the offline-network probe. Recheck the final chart attempt.


## 2026-12-14 — Stage 4.30-S1 XAUUSD upstream provider evaluation • RESEARCH COMPLETE / SELECTION PENDING

Completed a public-documentation review of XAUS, FXCM, Twelve Data, Markets4you MT5 and OANDA. Full findings and sources are in docs/STAGE_4_30_S1_PROVIDER_EVALUATION.md.

- XAUS: spot edge cache 60 s, first-party intraday sample every 5 min, indicative mid reference only, chart M5 tail contract still unverified. Retain as reference/fallback, not the sole real-time directional feed.
- FXCM Java/ForexConnect: promising no-subscription candidate; official market-data page lists live feeds, historical prices, demo/live credentials, Linux support and 2–3 updates/sec/symbol. Exact retail XAUUSD access and Malaysia/private-app relay terms still require written confirmation.
- Twelve Data: XAU/USD commodity, 1m+ candle history and WebSocket price stream; full WebSocket requires Pro individual plan (currently USD 99/month). Docs show an XAU/USD bid/ask example, but current FAQ says bid/ask/OHLC are not available via WebSocket. Clarification required before subscription.
- Markets4you: MT5 supports EAs and mobile real-time quotes, but no public retail REST/WebSocket API contract was found in reviewed official pages. A custom EA bridge would require an always-on desktop/VPS and broker permission.
- OANDA: v20 streaming exists but v20 account eligibility excludes OANDA Global Markets; Malaysia account division/API access remains uncertain.

Recommendation is to test FXCM Java/ForexConnect with a demo account first, subject to written XAUUSD/API eligibility confirmation, and compare against Markets4you MT5 without mixing provider prices. No provider was selected or switched. No credentials, subscription, backend, SignalR client or Android code was added. Stage 4.30 remains PARTIAL and Stage 4.31 remains on hold.


## 2026-12-14 — FXCM Java/ForexConnect demo test approved • S1.1 READ-ONLY BOUNDARY

User approved a separate FXCM demo source for testing only, with no paid subscription, no production provider switch and no order execution. Public FXCM docs list Java and ForexConnect as free APIs requiring demo/live credentials, with live feed/history and up to 2–3 updates per second per symbol. The official ForexConnect repository requires the API EULA and a TSII account; it documents Android support. XAU/USD is present in FXCM's public historical symbol list, but live quote availability on the specific demo account remains unverified.

Implemented `FxcmDemoFeedPolicy.kt` and unit tests. The SDK-independent boundary pins Demo connection, HTTPS Hosts.jsp and XAU/USD; validates bid/ask and separate provider/receipt timestamps; rejects future/missing/stale quotes; keeps the existing 90-second freshness limit; derives midpoint only from a valid bid/ask pair; and blocks all order-related operations. This is a safety/normalization layer only, not a live connector.

Added `docs/FXCM_DEMO_TEST_SETUP.md` with the user setup and live test sequence. Next blockers are the user's free FXCM demo account, applicable EULA completion, and official ForexConnect SDK archive. No credentials should be pasted into chat or committed. No SDK binaries, paid services, source-provider switch, production engine wiring or APK release changes were made.


## 15 December 2026 MYT • Build 55 verification

Stage 4.30 PARTIAL • v0.12.6 / versionCode 55 / Build 55. [Signed candidate](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/artifacts/16811027676) passed 360 Kotlin tests. [APK replay](https://github.com/kymmmylia/Gold-AI/actions/runs/49402886539) passed 49 Python tests and all three emulator suites. [Feed evidence](https://github.com/kymmmylia/Gold-AI/actions/runs/49402875581/artifacts/16815406744) still fails acceptance. Keep WAIT and hold Stage 4.31.

Android `479bf4f06f6c4637dc12fd1fa5e9a7e7fe5e6040` adds strict FXCM demo symbol checks and session isolation. Five new tests cover stale callbacks, disconnect/reconnect, duplicate or reversed ticks, clock rollback and 90-second expiry. No live SDK connection. The QA probe now includes M30, H1 and D1. H4 remains derived from complete H1 buckets.

[Build job](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/job/152034541247) passed debug and signed builds, package, version, certificate and zipalign checks with zero Kotlin skips, errors or failures and 43 Python passes. SHA-256 values for com.goldai.mobile follow.

- Release `8d21a9fa001f47b2bb60eb20f64d59df1aae9147957ebf0f405ccb89653e7f84`
- Debug `d09b038ec7576374d51e2cd2566983cc22ddb531deb910eaf5bf63e7cc1b3777`
- Certificate `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`

Runs [49396533564](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564) and [49396550513](https://github.com/kymmmylia/Gold-AI/actions/runs/49396550513) failed the chart assertion during a possible daily break. The app correctly showed NOT COMPARABLE and N/A. QA `abfcb479b8d317debaabbf60ced8f71f5c5208cc` permits that status only during a visible pause and still requires N/A. Replaying the verified APK passed 54 → 55 install-over, monitor persistence (ON • 30 MIN), navigation and Live Chart. Spot 22:06:01 UTC versus M5 close 22:00:04 UTC produced UNVERIFIED and WAIT.

### Reference break observations on 14 December UTC

XAUS marked all three responses fresh. The prior tails disappeared in later histories. Receipt times straddle the [ScoreCM reference break](https://www.scorecm.com/en/insights/news/forex/updated-trading-hours-due-to-us-daylight-saving-time), but all tail timestamps precede it. No XAUS calendar follows from this observation.

| Receipt UTC | Raw M5 tail UTC | Offset seconds | Age seconds |
|---|---|---:|---:|
|21:57:02|21:45:54|54|668.46|
|21:59:48|21:48:57|237|651.95|
|22:02:35|21:50:56|56|699.47|

Each M1, M15 and M30 response had one off-grid point, H1 had five. D1 ended at 05:00 UTC. Do not assume midnight alignment. Biquote reported open at 22:00:15 with a 136.45-second-old tick from 21:57:59. The latest completed close remained 21:55 and the forming bar did not advance between 21:57:05 and 22:00:16. Freshness and rollover failed despite 21 matching complete H4 buckets. No production calendar or feed changes.

Obtain XAUS candle-open, finality and session documentation and repeated fresh aligned samples. Capture post-break recovery, investigate the 4 December D1 gap with H4 evidence and compare synchronized Markets4you bid/ask if available. Verify Builds 54 and 55 separately on a physical phone. FXCM remains a free read-only demo experiment pending official ForexConnect SDK, private demo setup and EULA. Never commit credentials or switch providers without approval.


## 18 December 2026 MYT • Stage 4.30 PARTIAL • Build 55

[QA commit b027d1c4111fc629f8e198c7ce71d0f3581dfd2b](https://github.com/kymmmylia/Gold-AI/commit/b027d1c4111fc629f8e198c7ce71d0f3581dfd2b) adds response timing diagnostics and tests for old, future, malformed, missing, null and recovered timestamps. All 56 Python tests passed in [feed QA](https://github.com/kymmmylia/Gold-AI/actions/runs/50191819806/artifacts/17180417986). The [XAUS v1.8 changelog](https://xaus.com/api/) identifies updated_at as response creation time. Neither the Unix-second format nor response recency proves candle opening time or finality.

| 18 Dec receipt UTC | Raw M5 tail UTC | Response age at receipt (s) | Tail age at creation (s) | Grid offset (s) |
|---|---|---:|---:|---:|
| 00:23:20 | 00:12:04 | 27.36 | 649.053 | 124 |
| 00:26:06 | 00:15:47 | 13.17 | 606.763 | 47 |
| 00:28:53 | 00:16:46 | 59.51 | 667.856 | 106 |

All three reported fresh with age zero, and as_of equalled the tail. In all three pair comparisons the earlier final point was absent inside the later range. D1 exceeded the 300-second response age limit twice, then returned within it with a 00:17:33 UTC tail. Do not assume a daily boundary or repair timestamps.

[Earlier recovery probe](https://github.com/kymmmylia/Gold-AI/actions/runs/49418832166/artifacts/16824550362) at fe29109e8433b19f246366561a8c3a0d96a47906 passed 53 Python tests. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/49418840812) passed. The probe takes a second sample even after an initial failure. On both 14 and 17 December UTC, the adjacent Biquote M5 opens were 21:55 and 23:00. Twelve windows were absent. Consecutive closes grew from 4 to 5 on the first observation pair and 16 to 17 on the second. Both pairs failed 30-bar continuity despite tick and candle progression. A reference break overlap cannot authorize a gap waiver or establish XAUS hours.

Keep XAUS and WAIT. Hold Stage 4.31. Check continuity after 30 new closes and retain the historical gap. Obtain written XAUS finality, alignment and session rules and fresh aligned samples. Synchronized Markets4you comparison, 4 December D1 investigation, FXCM demo prerequisites and separate Build 54 and 55 phone tests remain pending. The clarification draft remains unsent. No Android source, provider, signing or signal changes.

[Build 55 emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50191826618) passed navigation and chart. The off-grid 00:28:37 UTC M5 close was UNVERIFIED with N/A. The first monitor emulator disconnected during a swipe and the isolated monitor rerun passed. The APK remains from signed Android run 49396533564.


## 18 December 2026 • 09:42 MYT • Stage 4.30 PARTIAL

Build 55 v0.12.6 (55), com.goldai.mobile. Android sources and signed APK from [49396533564](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/artifacts/16811027676) are unchanged. The checks below are QA-only. Times below are UTC.

### Recovery and closed history

[Run 50200945190](https://github.com/kymmmylia/Gold-AI/actions/runs/50200945190/artifacts/17183764738) at `7622b11b65db8031ff5ec71e4610b756983b36ea` passed 61 Python tests. The Biquote sample at the 01:25 close had 29 consecutive closed bars and failed recent continuity. The 01:30 close reached 30 and passed its sample checks. The pair remained rejected because the first sample failed. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50200952125) passed.

[Run 50202564640](https://github.com/kymmmylia/Gold-AI/actions/runs/50202564640/artifacts/17183688873) at `1800339abb3d4e43255e276ec01edd4c87461956` passed 62 Python tests. The 01:35 and 01:40 closes reached 31 and 32, passing the candidate pair. In each pair 99 shared Biquote closed bars showed no OHLC changes, omissions or backfills in the overlap. The comparison excludes forming bars and requires at least 30 shared closed rows. Rolling out of the recent window does not erase the 12 missing M5 slots from 22:00 to 23:00 on 17 December. The underlying reason remains unverified. XAUS and Biquote quote times differed by 68 and 37 seconds, so price differences of 0.048163% and 0.018764% are descriptive only.

### XAUS finality remains unverified

| Receipt | Last raw point | Offset from M5 grid (s) | Point age on receipt (s) |
|---|---|---:|---:|
|01:25:17|01:14:53|293|624.24|
|01:28:03|01:17:36|156|627.71|
|01:30:50|01:19:59|299|651.17|
|01:36:47|01:26:00|60|647.00|
|01:39:32|01:29:02|242|630.48|
|01:42:18|01:32:02|122|616.00|

All reported fresh. Within each series the previous tail disappeared inside the later response range. The 01:15 row changed in the first series. In the second series, 1,131 exact timestamps were shared per comparison. The 01:25 row changed high and close between receipts 01:36:47 and 01:39:32. The raw final points were respectively 60 and 242 seconds ahead of that row. No further change was observed between the last two receipts. This observation does not establish whether the provider regarded the row as closed. Never drop the newest point or use its predecessor as proof of finality.

Keep WAIT and hold 4.31. Obtain the provider's written finality, delay, open-time and session contract. The updated clarification draft is unsent. Verify repeated aligned samples, investigate the 4 December D1 gap with the 16:00 H4 witness, and compare synchronized Markets4you bid/ask if available. FXCM demo prerequisites and separate physical checks for Builds 54 and 55 remain pending. No provider, scoring, session or signing changes.

[Emulator replay 50202572030](https://github.com/kymmmylia/Gold-AI/actions/runs/50202572030) passed the Android input verification, monitor, navigation and chart jobs.


## 18 December 2026 • Daily gap investigation • Stage 4.30 PARTIAL

Gold AI v0.12.6 (55), com.goldai.mobile. The [signed Build 55](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/artifacts/16811027676) is unchanged. These checks only assess QA evidence. All timestamps below are UTC.

- [Rolling history](https://github.com/kymmmylia/Gold-AI/actions/runs/50231899293/artifacts/17197969596) at `0238beaf670319ec5cb33c34990540772f6f4b71` passed 65 Python tests. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50231904944) passed. The audit checks up to 30 days preceding the last closed D1 open. Requested history limits are upper bounds. Only 192 M30 and 168 H1 closed bars came back, with inadequate coverage of 4 December. H4 returned 180 closed bars, including five on 4 December and zero on 5 December.
- [Date-range check](https://github.com/kymmmylia/Gold-AI/actions/runs/50233440792/artifacts/17199110754) at `27f6fe0e10193971ac65e31bcbc26ab1ceba81da` passed 66 Python tests. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50233447756) passed. The probe used the [documented range parameters](https://biquote.io/docs/) from 3 December 00:00 to 7 December 00:00. Both H4 and D1 histories included rows before and after 4 December. Five closed H4 bars opened from 00:00 through 16:00 that day, yet there was no D1 bar. H1 and M30 were inconclusive in this run. No prices or raw bars are included in this diagnostic.

The reason for the inconsistent daily coverage is unknown. Do not treat every gap as a closure, fabricate a missing daily candle or transfer a candidate schedule to XAUS.

On 18 December, XAUS M5 had adjacent timestamps 04:20 and 05:00, leaving seven intervening grid positions absent in the 05:26:38 sample. The 05:10 close field changed and the 05:15 high and close fields changed. The second run observed further revisions to the 05:25 row. None of these timestamp labels establishes finality.

[Range diagnostics](https://github.com/kymmmylia/Gold-AI/actions/runs/50234868269/artifacts/17200070797) at `de4740a0090197973557a30865a719300fdc46bc` passed 67 Python tests. The bounded H1 and M30 queries returned empty arrays, which cannot prove absence of trading. The repeat independently found the same five H4 and zero D1 observations. Biquote passed the M5 candidate check with 99 shared closed bars. Daily coverage remains unresolved.

XAUS marked all three responses fresh. At 05:47:20, 05:50:06 and 05:52:53 the M5 tails were respectively 65, 272 and 123 seconds off-grid and 675.42, 634.67 and 650.07 seconds old. All retained the 04:20 to 05:00 timestamp gap. Keep WAIT and hold 4.31. Verify XAUS session rules, delay and finality in writing, check for historical backfill and require fresh aligned samples. Biquote needs a documented explanation of D1 sourcing and intraday retention. Synchronized Markets4you comparison, FXCM demo prerequisites and separate Build 54 and 55 phone acceptance remain pending.

[Verified APK replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50234873074) passed Android input, navigation, monitor and chart checks.
