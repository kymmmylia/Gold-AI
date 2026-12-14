# GOLD AI — LIVING STAGE CHECKLIST

Last updated: 14 December 2026
Current candidate: v0.12.5 / versionCode 54 / Build 54
Current stage: 4.29 — Persistent Signal & Outcome Tracking
Package: `com.goldai.mobile`
Repository: https://github.com/kymmmylia/Gold-AI

> This file is the canonical living checklist. Update it at the start and end of every stage. The current Word checklist and All-in-One ZIP must be regenerated from the latest version of this file and `GPT_HANDOVER.md` after every signed build.

## Current release / CI status

- [x] Stage 4.29 implementation exists on the current candidate branch.
- [x] CI run 49220148047 passed 324 unit tests, debug and signed release builds, package/version/certificate/zipalign checks, source and All-in-One checksum checks, Build 53 → Build 54 in-place emulator update, and all three emulator suites.
- [x] Fresh chart smoke rerun after QA harness correction. Run 49228303397 passed build, 324 unit tests, signing/package checks and all three emulator suites. The 18-scroll tracker discovery passed and Live Chart controls completed.
- [ ] Physical-device acceptance on the user's Android phone.
- [ ] PR #32 final review and merge decision; it was open/draft at last check. Do not merge without user approval.
- [ ] Stage 4.29 closeout after remaining evidence is reviewed.

Latest fully green CI: https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397
Previous fully green CI: https://github.com/kymmmylia/Gold-AI/actions/runs/49220148047
Previous post-sync CI: https://github.com/kymmmylia/Gold-AI/actions/runs/49221538920
Tracker visibility harness correction commit: 3dc04f4ecd7b975f888f47a89387b84a55458aac
Successful full rerun after correction: https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397
Current PR at last check: https://github.com/kymmmylia/Gold-AI/pull/32
Current branch at last check: `stage-4.29-persistent-signal-outcome-tracking` (verify live branch tip before work)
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

- [ ] 4.30 — Signal accuracy and live-feed quality follow-up: spot/OHLC timestamp alignment, quote freshness, completed M5, MTF readiness, duplicate/gap/anomaly handling and WAIT fail-closed behaviour. Do not loosen thresholds to force signals.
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
- [x] Latest documentation/package CI run 49229673054 passed all four jobs.
- [x] Current Word handover generated from 22 Markdown files and included in the All-in-One ZIP.
- [x] Source ZIP, All-in-One ZIP and SHA256SUMS created; ZIP integrity and every checksum verified.
- [ ] Actual physical-device acceptance remains pending; Stage 4.29 is not closed until this is completed.
- [ ] PR #32 review/merge decision remains pending user approval.
