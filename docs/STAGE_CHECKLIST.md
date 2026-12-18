# GOLD AI — LIVING STAGE CHECKLIST

Last updated: 18 December 2026 MYT • Stage 4.30 PARTIAL
Current candidate: v0.12.6 / versionCode 55 / Build 55. Live XAUS and separate physical Build 54 and 55 checks pending.
Current stage: 4.30 — M5 Feed Timestamp Integrity (PARTIAL)
Package: `com.goldai.mobile`
Repository: https://github.com/kymmmylia/Gold-AI

> This file is the canonical living checklist. Update it at the start and end of every stage. The current Word checklist and All-in-One ZIP must be regenerated from the latest version of this file and `GPT_HANDOVER.md` after every signed build.

## Current release / CI status

- [x] Stage 4.29 implementation exists on the current candidate branch.
- [x] CI run 49220148047 passed 324 unit tests, debug and signed release builds, package/version/certificate/zipalign checks, source and All-in-One checksum checks, Build 53 → Build 54 in-place emulator update, and all three emulator suites.
- [x] Fresh chart smoke rerun after QA harness correction. Run 49228303397 passed build, 324 unit tests, signing/package checks and all three emulator suites. The 18-scroll tracker discovery passed and Live Chart controls completed.
- [ ] Physical-device acceptance on the user's Android phone for Build 54 and Build 55; keep this separate from emulator results.
- [ ] PR #32 final review and merge decision; it was open/draft at last check. Do not merge without user approval.
- [ ] Stage 4.29 closeout after remaining evidence is reviewed.

Build 55 signed Android build job https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/job/152034541247
[QA replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50234873074) passed all three emulator suites. [Feed QA](https://github.com/kymmmylia/Gold-AI/actions/runs/50234868269/artifacts/17200070797) passed 67 Python tests. XAUS M5 remained off-grid. On 4 December Biquote returned five H4 bars and no D1 bar.
Latest Stage 4.30 cross-endpoint feed QA: https://github.com/kymmmylia/Gold-AI/actions/runs/50234868269
Latest raw XAUS M5 probe series: https://github.com/kymmmylia/Gold-AI/actions/runs/50234868269
Latest Stage 4.29 fully green CI: https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054
Previous fully green CI: https://github.com/kymmmylia/Gold-AI/actions/runs/49220148047
Previous post-sync CI: https://github.com/kymmmylia/Gold-AI/actions/runs/49221538920
Tracker visibility harness correction commit: 3dc04f4ecd7b975f888f47a89387b84a55458aac
Successful full rerun after correction: https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397
Current Stage 4.30 PR: https://github.com/kymmmylia/Gold-AI/pull/33 (open/draft; no merge approval)
Stage 4.29 PR: https://github.com/kymmmylia/Gold-AI/pull/32 (open/draft; no merge approval)
Current branch: `stage-4.30-m5-feed-timestamp-integrity` (verify live branch tip before work)
Stage 4.29 code candidate before continuity-doc commits: `2261fdd72434b3858f3c36ee99e885ad7089188c`; subsequent commits added living docs. Always query the live branch tip and PR head.

## Completed stage register

- [x] 4.2 — historically recorded complete; detailed scope needs Git-history confirmation if required.
- [x] 4.3 — historically recorded complete; detailed scope needs Git-history confirmation if required.
- [x] 4.4 — execution-aware market validation and optional local execution-cost profile.
- [x] 4.5 — quantitative M5 market-regime analysis and regime-conditioned gates.
- [x] 4.6 — integration, stress and fail-closed audit.
- [x] 4.7 — Forex Factory calendar reliability, bounded retry and freshness.
- [x] 4.8 — live market integrity, anomaly diagnostics and fail-closed signal protection.
- [x] 4.9 — spot-vs-completed-M5 validation and version/build identity.
- [ ] 4.10 — no separate entry found; verify Git history before marking complete.
- [x] 4.11 — news refresh diagnostics.
- [x] 4.12 — calendar serialization and bounded response parsing.
- [x] 4.13 — replay and dashboard performance optimization.
- [x] 4.14 — manual paper-journal integrity.
- [x] 4.15 — portable journal backup and restore.
- [x] 4.16 — per-feed circuit breakers and recovery.
- [x] 4.17 — deterministic signal decision trace.
- [x] 4.18.1 — inspectable candle anomaly evidence.
- [x] 4.18.1.1 — explicit anomaly empty state.
- [x] 4.18.2 — session-aware feed recovery.
- [x] 4.18.3 — replay input-quality and DATA_GAP exclusion.
- [x] 4.18.4 — H1 source-anomaly protection for H4.
- [x] 4.19.1 — canonical point-in-time live/replay evaluator.
- [x] 4.19.2 — completed-candle freshness.
- [x] 4.19.3 — actionable MTF bias and fail-closed WAIT.
- [x] 4.19.4 — independent risk-plan validation.
- [x] 4.19.5 — runtime live-signal integrity monitor.
- [x] 4.20.1 — lifecycle-aware foreground polling.
- [x] 4.20.2 — urgent six-feed polling and circuit-aware recovery.
- [x] 4.20.3 — feed-recovery dashboard, referenced by 4.20.4.
- [x] 4.20.4 — source/configuration and recovery-label audit.
- [x] 4.21 — validated OHLC reuse and performance stability.
- [x] 4.22 — recent gaps and conflicting duplicate-OHLC integrity.
- [x] 4.23 — five-timeframe MTF validation; Build 48 performance follow-up recorded separately in progress history.
- [x] 4.24 — premium six-screen UI refinement.
- [x] 4.25 — live spot/OHLC timestamp and consistency safeguards.
- [x] 4.26 — signal audit; separate original 28-feature source/specification remains missing.
- [x] 4.27 — interactive professional Live Chart.
- [x] 4.28 — opt-in Android background monitor; real-device scheduling acceptance remains open.
- [ ] 4.29 — persistent qualified M5 signal/outcome tracking implementation and CI/emulator verification passed; actual-phone acceptance remains pending, so the stage is not yet closed.

## Upcoming stages — planned, not completed

- [ ] 4.30 — PARTIAL. [QA replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50234873074) passed all three emulator suites. [Feed QA](https://github.com/kymmmylia/Gold-AI/actions/runs/50234868269/artifacts/17200070797) passed 67 Python tests. XAUS M5 remained off-grid. On 4 December Biquote returned five H4 bars and no D1 bar. Keep WAIT and hold 4.31.

Historical check

4.30 — PARTIAL: timestamp/skew gates and signed Build 55 CI/emulator verification passed in run 49302158216. Live XAUS acceptance remains blocked: latest M5 tail was 672.61 s old and 112 s off-grid, with four non-300-second steps; published chart timestamp semantics are undefined. Keep WAIT; no provider switch; hold Stage 4.31.
- [ ] 4.31 — Outcome tracker and historical replay cross-validation: 12-bar outcome horizon, pending/resolved states, DATA_GAP/AMBIGUOUS exclusions, retention, deduplication and truthful hit-rate disclosure.
- [ ] 4.32 — Background monitor and notification device acceptance: permissions, scheduled execution, notification channels, offline/online recovery, reopen, reboot, Doze/OEM restrictions and duplicate prevention on the actual phone. Explain Android scheduling limits.
- [ ] 4.33 — Android performance, lifecycle and storage audit: CPU, memory, battery, network, chart responsiveness, six-screen navigation, lifecycle, tracker retention and journal/backup stability.
- [ ] Stage 5 — comprehensive regression, stress, extended monitoring and physical-device audit. Resolve critical/high defects and rerun tests.
- [ ] Stage 6 — final integration and deployment: increment versionCode (next candidate at least 55), preserve package/signing identity, full CI, signed APK, install-over verification, source ZIP, All-in-One ZIP, checksums and complete handover. Final merge/release only with user approval.

## Per-stage workflow — mandatory

### Before starting
- [ ] Read README, UPGRADE_PROGRESS, this checklist, GPT_HANDOVER and relevant stage audit.
- [ ] Verify latest branch, PR state, commit SHA, working tree and CI.
- [ ] Confirm stage is not already implemented or in progress elsewhere.
- [ ] Confirm user-approved scope and non-negotiable constraints.
- [ ] Mark this stage IN PROGRESS here before changing code.

### Implementation and tests
- [ ] Make the smallest safe change; preserve existing functionality and data.
- [ ] Add deterministic tests for normal, boundary, missing, stale, malformed, duplicate, failure and recovery cases as relevant.
- [ ] Run `gradle --no-daemon testDebugUnitTest`.
- [ ] Run `gradle --no-daemon assembleDebug`.
- [ ] Run `gradle --no-daemon assembleRelease` when signing secrets are available in CI.
- [ ] Verify regression report has no test errors/failures.
- [ ] Verify package ID, version/versionCode, release certificate continuity and zipalign.
- [ ] Verify install-over update from prior signed APK without uninstalling.
- [ ] Run relevant emulator suites; isolate and rerun emulator infrastructure failures.
- [ ] Perform physical-device acceptance where the feature requires it.
- [ ] Capture actual logs/screenshots and record exact evidence.

### Documentation and handover — never skip
- [ ] Update `docs/UPGRADE_PROGRESS.md` with scope, decisions, commit, version, CI, test totals, artifact hashes and unresolved items.
- [ ] Update this file with status, evidence, completed checks, open issues and next stage.
- [ ] Update `docs/GPT_HANDOVER.md` with current branch/commit/version, current stage, decisions, risks, artifacts and exact next steps.
- [ ] Update README current-candidate section and links.
- [ ] Update relevant stage audit/QA documents.
- [ ] Keep the copy/paste new-GPT prompt accurate and complete.
- [ ] Generate a fresh Word (.docx) checklist from the latest Markdown docs.
- [ ] Generate full-source ZIP.
- [ ] Generate All-in-One ZIP containing signed APK, debug APK if available, full-source ZIP, BUILD-INFO, SHA256SUMS, current Word checklist, current Markdown checklist, GPT handover and audit/release notes.
- [ ] Verify ZIP integrity and every SHA-256 entry after packaging.
- [ ] Commit all canonical Markdown documentation in the same feature branch/PR.
- [ ] Provide actual APK, All-in-One ZIP and Word download links.
- [ ] Mark stage COMPLETE only when the required evidence and documentation are complete. Otherwise mark PARTIAL/BLOCKED and state the exact blocker.

## Final deployment acceptance

- [ ] All approved stages complete or explicitly deferred with user approval.
- [ ] No critical/high defects remain; complete regression passes.
- [ ] All six screens and features accepted on the actual phone.
- [ ] XAUUSD feed integrity, BUY/SELL/WAIT gates and risk checks accepted.
- [ ] Manual journal, tracker and backup/restore accepted; user data preserved.
- [ ] Live Chart interactions and overlays accepted.
- [ ] Background monitor/notifications accepted within Android OS limitations.
- [ ] Package ID and signing identity unchanged; versionCode incremented.
- [ ] Signed release APK installs over prior release without uninstall.
- [ ] CI, signature, zipalign, metadata and checksums pass.
- [ ] Current Word checklist and handover included in All-in-One ZIP.
- [ ] PR/merge/deployment state accurately documented.
- [ ] Final source ZIP, All-in-One ZIP, APK, Word checklist, release notes and GPT prompt delivered.

## Status vocabulary

- **PENDING** — not started.
- **IN PROGRESS** — implementation/testing underway.
- **PARTIAL** — some work passed, but required checks/evidence remain.
- **BLOCKED** — cannot proceed due to a concrete dependency or failure.
- **COMPLETE** — implementation, tests, build/release checks, docs and required acceptance evidence passed.

Never mark a stage complete based only on code being committed or an APK being built. Do not treat emulator results as actual-phone acceptance.

## Latest Stage 4.29 QA and device-acceptance status

The earlier chart smoke failure was a QA scroll-limit false negative, not an app crash or ADB screenshot timeout. The smoke harness was corrected from 12 to 18 scrolls in commit `3dc04f4`. Full run [49228303397](https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397) passed 324 unit tests, signed build checks and all three emulator suites. Follow-up run [49229673054](https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054), which verifies the latest documentation and packaging commit, also passed all four jobs.

**Still required before Stage 4.29 can be marked COMPLETE:** install the signed v0.12.5 Build 54 APK over the existing Gold AI installation on the actual Android phone; verify app opens and all six screens navigate; inspect the Signals screen and outcome tracker; check Live Chart interactions; test tracker persistence after closing/reopening; and verify the opt-in background monitor and notifications with Android permission/scheduling limitations recorded. Capture actual phone screenshots/results. Do not treat emulator success as physical-device acceptance.

After physical-device acceptance, update this checklist and the handover with evidence, close Stage 4.29, then proceed to Stage 4.30.

## Automatic portable handover packaging

The Android CI workflow now generates a fresh Word handover from README, UPGRADE_PROGRESS, STAGE_CHECKLIST, GPT_HANDOVER and all stage audit Markdown files. Every signed All-in-One ZIP includes the Word file, latest continuity Markdown, README, source ZIP, APKs, build metadata and SHA-256 checksums for all included files.

## Stage 4.29 closeout — CI and emulator evidence

- [x] 324 unit tests passed with zero skips/errors/failures.
- [x] Debug and signed release builds passed.
- [x] Package/version/signing certificate/zipalign checks passed.
- [x] Navigation, background-monitor and Live Chart emulator suites passed in run 49228303397.
- [x] Current Word handover generated from 22 Markdown files and included in the All-in-One ZIP.
- [x] Source ZIP, All-in-One ZIP and SHA256SUMS created; ZIP integrity and every checksum verified.
- [ ] Actual physical-device acceptance remains pending.
- [ ] PR #32 review/merge decision remains pending user approval.

## Stage 4.30 — implementation checklist

- [x] Add a 30-second maximum pre-close skew check without changing the existing 90-second spot freshness rule.
- [x] Reject an off-boundary latest M5 candle timestamp from spot/OHLC comparison.
- [x] Block directional live signals when any required H4/H1/M30/M15/M5 completed-candle timestamp is off its timeframe boundary.
- [x] Add deterministic tests for 30-second boundary, greater-than-30-second skew, post-close quote, off-boundary M5 and off-boundary higher timeframe.
- [x] Verify fail-closed WAIT behavior; no signal score weights or thresholds changed.
- [x] Run full regression, debug/release builds, package/signature/zipalign, Build 54-to-55 in-place upgrade and all three emulator suites in run 49241728231.
- [x] Generate and upload Build 55 Word handover, full-source ZIP and All-in-One ZIP in run 49241728231; ZIP CRC and all 28 manifest checksums verified locally.
- [ ] Confirm XAUS chart `points[].t` semantics (aligned candle-open timestamp vs another timestamp convention) and inspect response `data_state` freshness before accepting live M5 evidence.
- [ ] Refresh the Word/ZIP package after this canonical documentation update and verify the new CI artifacts.
- [ ] Complete Build 55 physical-phone acceptance; keep Build 54 Stage 4.29 phone acceptance separately open.

## Stage 4.30 — post-close test correction

- [x] Identified the single initial CI failure: post-close test used M5 candle open `now - 360`, off the 300-second boundary.
- [x] Corrected test fixture in commit `6eadc7e98a310de1458d548c3dca16dd5ad75da5` to use aligned `now - 300` and a fresh post-close quote at `now + 5`.
- [x] Verify full 330-test regression passes with zero skips/errors/failures in run 49241728231.
- [x] Complete signed Build 55, package/signature/zipalign, Build 54-to-55 install-over and all three emulator suites.
- [x] Generate Word handover, source ZIP and All-in-One ZIP in run 49241728231; all 28 checksums and ZIP CRC passed.
- [ ] Keep Stage 4.29 actual-phone acceptance as a separate pending release task.

## Stage 4.30 — Build 55 release metadata correction

- [x] 330 regression tests passed with zero skips, errors or failures in run 49240177738.
- [x] Debug APK build passed.
- [x] Signed release APK build passed.
- [x] Existing signing certificate SHA-256 matched the known Gold AI certificate.
- [x] zipalign verification passed.
- [x] Corrected stale package/version assertion from Build 54 / v0.12.5 to Build 55 / v0.12.6.
- [x] Updated BuildConfig.RELEASE_STAGE to Stage 4.30, emulator smoke assertion to BUILD 55, and the verified Build 54 baseline SHA-256.
- [x] Rerun full CI and verify package metadata, Build 54-to-55 install-over and all three emulator suites in run 49241728231.
- [x] Generate Word handover, full-source ZIP and All-in-One ZIP in run 49241728231; all 28 manifest checksums and ZIP CRC passed.

## Stage 4.30 — latest live-feed acceptance finding (PARTIAL)

- [x] Automated CI run [49241728231](https://github.com/kymmmylia/Gold-AI/actions/runs/49241728231) passed all four jobs.
- [x] 330 regression tests passed; zero skipped, errors or failures.
- [x] Debug and signed release builds passed; package `com.goldai.mobile`, version `0.12.6`, versionCode `55`, existing signing certificate SHA-256 and zipalign passed.
- [x] Build 54 → Build 55 in-place emulator update passed without uninstalling.
- [x] Navigation, background-monitor and Live Chart emulator suites passed.
- [x] Initial Build 55 portable package passed ZIP CRC and all 28 SHA256SUMS checks.
- [ ] Live-feed acceptance: emulator Live Chart observed spot `08:18:00 UTC` and M5 close `08:11:41 UTC` (+379 seconds); the M5 timestamp was off the 300-second boundary. App correctly showed UNVERIFIED and WAIT.
- [ ] Confirm XAUS `/api/v1/chart` timestamp semantics and response `data_state`; current parser reads `points[].t` directly and does not inspect `data_state`. Do not normalize timestamps without provider evidence.
- [ ] Rebuild Word/All-in-One package after this documentation update; latest docs must be included.
- [ ] Physical-device acceptance for Build 55 and the separate Stage 4.29 Build 54 closeout remain pending.

**Stage 4.30 remains PARTIAL. Do not start Stage 4.31 until the live-feed timestamp/freshness contract is verified and documented. Keep BUY/SELL blocked to WAIT whenever evidence is unverified.**

## Stage 4.30 — chart response metadata correction (latest)

- [x] Emulator diagnostics identified the exact failure: XAUS chart payload omits top-level `updated_at`; the app had incorrectly required it for all chart responses.
- [x] Validator now requires `data_state.status=fresh`; validates `updated_at` only if supplied. Completed-candle timestamp/freshness and M5 boundary policies remain independent.
- [x] Add 60-second per-path chart response cache, per XAUS fair-use guidance.
- [x] Add unit tests for optional updated_at and chart-cache 60-second expiry/path isolation.
- [x] Correct QA scroll-back assertion to require both monitor interval controls before tapping.
- [ ] Verify the new CI run shows valid chart bars on all six intervals and exposes the latest M5 close timestamp.
- [ ] Confirm the live M5 timestamp is aligned to the 300-second boundary and the spot/M5 comparison is CONSISTENT. If not, maintain WAIT and resolve provider timestamp semantics.
- [ ] Complete Build 55 physical-device acceptance and regenerate/verify the final Word/All-in-One package after the latest canonical documentation update.

**Stage 4.30 remains PARTIAL. Do not start Stage 4.31 until live chart feed and M5 timestamp acceptance pass.**


## Stage 4.30 • raw timestamps and packaging • PARTIAL

- [x] Run 49259470798 monitor persistence after restart. Chart ADB failure recorded separately.
- [x] Run 49262096832 build and 342 tests, navigation and chart. Off-grid close 10:12:46Z correctly displayed UNVERIFIED.
- [ ] Isolated monitor rerun cancelled. Verify monitor persistence and full regression after parser and swipe changes.
- [ ] Inspect independent M5 sample and all six chart feeds. Establish documented open semantics and fresh aligned live comparison before 4.31.
- [ ] Verify updated signed Build 55, install-over, extracted checksums and versioned deliverables. Complete Build 54 and Build 55 phone checks separately.


## Verified 14 December 2026 • 4.30 PARTIAL • supersedes earlier pending CI entries

- [x] [49265128744](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744) • 23bb888243dd3068a65f7eaa29ae764f86c88d85 • 344 tests, debug and signed builds, package, certificate and zipalign.
- [x] Emulator install-over, navigation, monitor persistence and Live Chart. All 29 manifest entries and ZIP integrity passed.
- [x] Raw XAUS off-grid tail confirmed (127 s). UNVERIFIED and WAIT confirmed.
- [ ] Live acceptance failed. Verify aligned candle-open semantics and fresh spot comparison. One passing Biquote probe is insufficient.
- [ ] Separate Build 54 and 55 phone checks. Refresh portable files upon next signed build. Stage 4.31 remains pending.


## Stage 4.30 — Biquote candidate / rollover QA (PARTIAL)

- [x] Two independent Biquote snapshots returned fresh XAUUSD ticks from ScoreCM.com and 100 closed M5 bars each.
- [x] Both snapshots passed closed-bar UTC alignment, uniqueness, OHLC validity and recent-30-bar continuity checks.
- [x] XAUS raw M5 sample and emulator comparison still fail the timestamp-integrity acceptance gate; Gold AI correctly remains UNVERIFIED / WAIT.
- [x] Verify Biquote forming-bar timestamps and strict isOpen semantics across an actual M5 rollover.
- [ ] Compare Biquote and XAUS spot quotes at aligned timestamps; record source, age and percentage difference. Do not invent a price-deviation threshold.
- [ ] Assess ScoreCM.com versus Market4You price differences and provider terms; do not silently switch production sources.
- [ ] Obtain explicit user approval before any production data-provider change.
- [ ] Physical-device acceptance for Build 55 and separate Build 54 closeout remain pending. Stage 4.31 remains blocked.


## Stage 4.30 • 14 December 2026 • PARTIAL

- [x] [49269483466](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466) 344 Android tests and 8 QA tests, signed Build 55, package, signing, zipalign, archives and emulator upgrade, monitor persistence, navigation and chart.
- [x] [49275158979](https://github.com/kymmmylia/Gold-AI/actions/runs/49275158979) 13 QA tests. Biquote 10:55 and 11:25 UTC rollover observations passed. Three fresh comparison pairs had 14–73 s skew. One stale XAUS quote excluded.
- [x] Review provider terms and inspect all seven native intervals.
- [ ] Establish exact-time broker comparison and classify M30/H1/H4/D1 gaps. Validate H1-derived H4 separately.
- [ ] XAUS live acceptance still fails. Keep WAIT and retain existing provider pending explicit approval.
- [ ] Build 54 and 55 phone tests. No 4.31 yet.


## Stage 4.30 • 14 December 2026 • Evidence-only run 49278281583 • PARTIAL

- [x] 18 Python feed-QA unit tests passed; independent M5 probe and Biquote rollover probe completed; evidence artifact 16747471784 uploaded.
- [x] Biquote M5 rollover: latest closed bar advanced exactly 300 seconds; prior forming bar became latest closed; both samples had 100 closed bars, one forming bar and no off-grid/duplicate/malformed/invalid OHLC or recent-30 gaps.
- [x] Biquote H1-to-H4 diagnostic: 21 shared complete buckets matched direct H4 OHLC exactly; five direct-H4-only 20:00 UTC buckets remain excluded by the strict complete-H1 rule.
- [x] Exact interval gap endpoints and ScoreCM daily-break overlap context captured. Do not infer that every gap is an expected session closure.
- [ ] XAUS production M5 acceptance: 906 rows, one off-grid final timestamp at 11:32:21 UTC (141-second offset), four non-300-second adjacent steps; updated_at absent. Keep WAIT.
- [ ] Confirm XAUS timestamp semantics and obtain repeated aligned live M5 samples.
- [ ] Review the one-hour difference between the app's approximate session window and ScoreCM's published winter XAUUSD schedule; do not change session policy without the production provider's schedule.
- [ ] Repeat at a documented session transition and obtain synchronized Market4You bid/ask evidence if available.
- [ ] Physical Build 54 and Build 55 phone acceptance remain separate pending checks. No Stage 4.31.


## 14 December 2026 • Stage 4.30 PARTIAL • latest evidence

- [x] [Android 49285889107](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107) 345 Kotlin tests, 24 Python checks, signing, package, zipalign, emulator upgrade, navigation and chart. Monitor passed isolated rerun after ADB loss.
- [x] [Feed QA 49289331748](https://github.com/kymmmylia/Gold-AI/actions/runs/49289331748) 29 tests. Two three-sample series show transient final timestamps. Reported zero age disagreed with observed 611–670 s in the latest series.
- [x] Identify the 4 December H4 endpoint within a missing D1 window. No synthetic repair.
- [ ] Establish production timestamp semantics and fresh aligned M5 samples. Verify session-transition behavior and D1 provenance. Obtain synchronized broker evidence if available.
- [ ] Separate phone acceptance for Builds 54 and 55. No Stage 4.31 or provider change.


## Stage 4.30 • 14 December 2026 • HTTP timing • PARTIAL

- [x] [Run 49291159679](https://github.com/kymmmylia/Gold-AI/actions/runs/49291159679) passed 35 QA tests. Recorded HTTP Date/Age and independent chart receipt timestamps for nine responses.
- [x] Reproduced the age discrepancy on M1, M5 and M15 and another Biquote rollover.
- [ ] All nine XAUS final points failed grid alignment. Confirm documented semantics and repeat across a relevant transition.
- [ ] Verify D1 provenance, synchronized broker evidence and separate phone checks. Keep WAIT and hold Stage 4.31.


## Latest Stage 4.30 verification and remaining acceptance gates • 14 December 2026

- [x] [PR CI run 49302158216](https://github.com/kymmmylia/Gold-AI/actions/runs/49302158216): 345 Kotlin tests and 42 Python tests passed; signed Build 55, package/version/certificate/zipalign checks passed; Build 54 → 55 emulator install-over passed; monitor, navigation and Live Chart emulator suites passed.
- [x] The Live Chart emulator displayed UNVERIFIED and the Signals screen retained WAIT when the M5 timestamp was off-grid.
- [x] [Raw XAUS probe 49302146499](https://github.com/kymmmylia/Gold-AI/actions/runs/49302146499) captured 934 rows, one off-grid final point (112-second offset), four non-300-second steps and a 672.61-second-old tail despite a recent HTTP response.
- [ ] Obtain written XAUS documentation/confirmation for chart `t` semantics, final-point completion state, interval alignment, chart-specific `updated_at`, `data_state` scope and session/gap calendar.
- [ ] Repeat M1/M5/M15 and higher-timeframe observations across a documented provider session transition. Do not normalize, drop or synthesize candles.
- [ ] Obtain synchronized Market4You bid/ask midpoint evidence if available. Biquote's ScoreCM.com feed is not proof of Market4You parity.
- [ ] Complete actual-phone acceptance separately for Build 54 and Build 55. Emulator success is not physical-device acceptance.
- [ ] Keep the 30-second pre-close and 90-second spot freshness gates unchanged. No provider switch without explicit user approval. Do not start Stage 4.31 until Stage 4.30 live-feed acceptance is resolved.


## Latest Stage 4.30 evidence • 14 December 2026

- [x] [Feed QA 49306797342](https://github.com/kymmmylia/Gold-AI/actions/runs/49306797342) passed 42 Python tests and captured three sequential XAUS M5 samples. All tails were 641.12–659.54 seconds old, off-grid by 38/222/74 seconds, with one off-grid tail and four non-300-second adjacent steps per response.
- [x] The cross-endpoint sample in the same run recorded spot age 67.50 s, first-party intraday tail age 379.62 s and chart M5 tail age 659.78 s. The chart tail was 280 s older than the intraday tail.
- [x] [PR CI 49306810427](https://github.com/kymmmylia/Gold-AI/actions/runs/49306810427) passed 345 Kotlin tests, 42 Python tests, signed Build 55 checks and all three emulator suites. Chart smoke retained WAIT/UNVERIFIED.
- [ ] Obtain written XAUS chart timestamp/final-bar/metadata/session semantics. Keep provider unchanged and preserve raw timestamps.
- [ ] Obtain synchronized Market4You bid/ask evidence if available; Biquote ScoreCM.com data is not broker parity.
- [ ] Complete separate physical-phone acceptance for Builds 54 and 55. Hold Stage 4.31 until Stage 4.30 live-feed acceptance is resolved.


## Latest Stage 4.30 checkpoint — 14 December 2026

- [x] PR CI [49310485840](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840) passed 345 Kotlin tests, signed Build 55 checks, Build 54 → 55 emulator install-over, navigation, Live Chart and background monitor after isolated monitor retry.
- [x] Background monitor: ON • 30 MIN persisted after restart; 15 MIN selection worked; offline and restored events recorded; stop and OFF-after-restart passed.
- [x] Live Chart smoke: fullscreen, line/candle mode, zoom, pan, reset, OHLC cursor and timeframe controls passed. Off-grid M5 close remained UNVERIFIED and Signals remained WAIT.
- [x] Feed QA [49310468777](https://github.com/kymmmylia/Gold-AI/actions/runs/49310468777) passed 42 Python tests and uploaded raw M5, cross-endpoint, Biquote and interval-witness evidence.
- [ ] XAUS written contract confirmation: candle timestamp meaning, final-point completion state, chart-specific updated_at, data_state scope and session/gap calendar.
- [ ] Repeated aligned and fresh XAUS OHLC samples across a provider-documented session transition.
- [ ] Synchronized Market4You bid/ask midpoint comparison if available; Biquote/ScoreCM comparisons are not broker parity.
- [ ] Actual-phone acceptance for Build 54 and Build 55. Emulator results do not close this gate.
- [ ] Refresh the Word master checklist, full-source ZIP and All-in-One ZIP with the latest handover and evidence bundle.
- [ ] Do not start Stage 4.31 or merge PR #33 until Stage 4.30 feed acceptance and physical-device gates are resolved and the user approves the merge.


## Stage 4.30 — SignalR transport feasibility substage

- [x] Audit current Android market-data path: direct XAUS REST via `HttpURLConnection`; foreground refresh in `MainActivity.kt`; no server project or SignalR dependency in current repository.
- [x] Review published XAUS API contract: spot edge cache 60 s; first-party intraday point every 5 min and not OHLC; chart points use Unix-second `t`; chart limit 20 requests/min/IP; public docs reviewed do not document a WebSocket stream.
- [x] Record decision: SignalR is suitable as a downstream push transport only after a validated upstream stream and backend exist; it cannot make stale REST data realtime.
- [x] Add architecture and rollout design: `docs/STAGE_4_30_SIGNALR_TRANSPORT_DECISION.md`.
- [x] Prepare provider clarification questions: `docs/XAUS_PROVIDER_CLARIFICATION_REQUEST.md`.
- [ ] Obtain written XAUS answer for timestamp semantics, final-point completion, chart freshness metadata, cache cadence, session calendar and streaming endpoint availability.
- [ ] Select a permitted upstream XAUUSD stream (prefer validated broker-authorized bid/ask or provider streaming feed); do not switch provider without explicit approval.
- [ ] Confirm data redistribution terms, backend host, ongoing cost and authentication model before implementation/deployment.
- [ ] Build isolated ASP.NET Core backend collector + typed SignalR Hub with deterministic fake-feed integration tests.
- [ ] Add Android SignalR client behind disabled-by-default feature flag only after a real Hub endpoint exists; implement manual reconnect, sequence-gap detection, snapshot resync and REST fallback.
- [ ] Keep existing 30-second pre-close and 90-second spot freshness thresholds, score/MTF/risk logic and WAIT fail-closed rules unchanged.
- [ ] Real-device network loss/reconnect and live provider acceptance before enabling SignalR for production.
- [ ] SignalR is not a 24/7 Android background guarantee. Closed-app alerts require a separate server-side evaluation and push-notification scope.

Latest PR run [49316176702](https://github.com/kymmmylia/Gold-AI/actions/runs/49316176702): attempt 2 build, monitor and navigation jobs passed; chart smoke retry was in progress at this documentation update. Attempt 1 chart smoke failed only after the emulator became unavailable during the offline-network probe; earlier chart UI assertions had passed. Recheck the final attempt before closing the QA item.

**Do not start Stage 4.31 or merge PR #33.** Stage 4.30 remains PARTIAL until the XAUS/provider data contract, feed acceptance and physical-device gates are resolved.


## Stage 4.30-S1 — XAUUSD upstream provider evaluation

- [x] Recheck XAUS public contract: spot cached at edge for 60 seconds; first-party intraday sampled every five minutes; chart OHLCV timestamps/final-point semantics remain unresolved; chart limit 20 requests/min/IP.
- [x] Review FXCM Java / ForexConnect API: published free options with demo/live credentials, live feed, historical prices, Linux support and 2–3 updates/sec/symbol. Exact retail XAUUSD eligibility for Malaysia remains unconfirmed.
- [x] Review Twelve Data XAU/USD: commodity data and 1m+ history available; full WebSocket requires Pro; current individual Pro starts at USD 99/month; docs and support FAQ conflict on bid/ask WebSocket payload.
- [x] Review Markets4you MT5: EAs and mobile real-time quotes are supported; no public retail REST/WebSocket API contract found in reviewed official pages. EA bridge would require always-on terminal/VPS and broker permission.
- [x] Review OANDA v20 eligibility: v20 account excludes OANDA Global Markets; Malaysia division/API eligibility not established.
- [x] Record provider comparison and selection gates in docs/STAGE_4_30_S1_PROVIDER_EVALUATION.md.
- [ ] Obtain written FXCM confirmation of XAUUSD access, timestamps, historical bars, Malaysia account eligibility and private-app server relay terms.
- [ ] If FXCM cannot meet the contract, obtain Twelve Data clarification of XAU/USD WebSocket bid/ask payload and confirm the plan/cost.
- [ ] Compare a read-only demo stream against Markets4you MT5 for one active trading session.
- [ ] User explicitly approves provider choice and any subscription/hosting cost.

S1 status: desk research complete; provider selection and live test pending. No provider switch, backend, Android dependency or APK change. Keep XAUS reference/fallback only, preserve all current integrity gates and WAIT fail-closed. Do not start Stage 4.31.


## Stage 4.30-S1.1 — FXCM read-only demo test boundary (user approved)

- [x] User explicitly approved FXCM Java/ForexConnect as a separate read-only demo source.
- [x] Record hard restrictions: no paid subscription, no production-provider switch, no broker order execution.
- [x] Verify official FXCM API comparison: Java/ForexConnect free, demo/live credentials, live feed + historical prices, up to 2–3 updates/sec/symbol.
- [x] Verify official ForexConnect setup requirements: sign EULA, obtain FXCM TSII demo account, download SDK; Android sample path exists.
- [x] Verify XAU/USD appears in FXCM's published historical symbol list (live demo availability still unconfirmed).
- [x] Implement SDK-independent FXCM demo quote validation and read-only operation allow-list.
- [x] Add unit tests for symbol, bid/ask, timestamp, freshness, midpoint and blocked order operations.
- [ ] User opens free FXCM demo account and completes the applicable EULA.
- [ ] User supplies official ForexConnect SDK archive (SDK only; no account credentials) for integration.
- [ ] Compile official Android SDK/native libraries and implement a local secure demo login; do not store credentials in GitHub or send them through chat.
- [ ] Confirm live XAU/USD symbol availability on the actual demo account.
- [ ] Capture live bid/ask + provider time + receipt time + connection state; compare against Markets4you MT5 without blending feeds.
- [ ] Verify history timeframe and candle timestamp/finality semantics before any engine use.
- [ ] Real-device reconnect/session test passes; keep FXCM test-only and XAUS unchanged until explicit provider migration approval.

**S1.1 status:** policy and unit-test boundary implemented; live FXCM connection not yet possible without the SDK archive, EULA and demo login. No APK release is declared from this substage.


### Stage 4.30-S1.1 demo callback handling • PARTIAL

- [x] Verify exact symbol aliases, session isolation, old callbacks, duplicate receipt protection, clock rollback and expiry in CI.
- [ ] SDK integration, account/EULA, actual quotes and reconnect on a phone remain pending. The isolated policy cannot establish a live connection.


### 15 December 2026 MYT • Regression and release checks

Stage 4.30 PARTIAL • v0.12.6 / versionCode 55 / Build 55. [Signed candidate](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/artifacts/16811027676) passed 360 Kotlin tests. [APK replay](https://github.com/kymmmylia/Gold-AI/actions/runs/49402886539) passed 49 Python tests and all three emulator suites. [Feed evidence](https://github.com/kymmmylia/Gold-AI/actions/runs/49402875581/artifacts/16815406744) still fails acceptance. Keep WAIT and hold Stage 4.31.

- [x] Build 54 → 55 emulator update, monitor persistence, navigation and chart replay
- [ ] Obtain XAUS candle-open, finality and session documentation and repeated fresh aligned samples. Capture post-break recovery, investigate the 4 December D1 gap with H4 evidence and compare synchronized Markets4you bid/ask if available. Verify Builds 54 and 55 separately on a physical phone. FXCM remains a free read-only demo experiment pending official ForexConnect SDK, private demo setup and EULA. Never commit credentials or switch providers without approval.


### 18 December 2026 MYT • Stage 4.30 PARTIAL

- [x] Measure response creation separately from raw M5 timestamps and observe two post-break recovery pairs.
- [x] Verify emulator replay after isolated monitor retry.
- [ ] Require documented candle semantics and fresh aligned live observations.
- [ ] Separate physical acceptance on Builds 54 and 55 remains pending.


### 18 December 2026 • 09:42 MYT • Stage 4.30 PARTIAL

- [x] Observe 29 → 30 and 31 → 32 consecutive closes with the original gap retained. The first pair failed continuity and the second passed in QA only.
- [x] Compare shared M5 history and identify the XAUS 01:25 UTC high and close revision.
- [ ] Obtain documented finality and repeated fresh aligned XAUS samples. Keep WAIT and defer 4.31. Phone acceptance remains separate.


### 18 December 2026 • Daily gap verification • PARTIAL

- [x] Repeat the 4 December cross-check with date bounds. H4 and D1 span the day. M30 and H1 requests returned empty arrays.
- [ ] Explain inconsistent D1 coverage and check XAUS M5 backfill for 18 December 04:25–04:55 UTC. No automatic gap exemptions. Keep WAIT and hold 4.31.
