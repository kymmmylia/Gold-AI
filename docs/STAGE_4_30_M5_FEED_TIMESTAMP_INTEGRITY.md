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

- [x] Full unit regression passes with zero skips, errors or failures (330 tests in run 49241728231).
- [x] Debug and signed release builds pass.
- [x] Package ID remains com.goldai.mobile; version is 0.12.6 / versionCode 55.
- [x] Existing release certificate and zipalign verification pass.
- [x] Build 54 to Build 55 in-place emulator update passes.
- [x] Navigation, background-monitor and Live Chart emulator suites pass.
- [x] Word handover, source ZIP and All-in-One ZIP were generated and uploaded.
- [x] Initial Build 55 All-in-One ZIP CRC and all 28 SHA256SUMS entries verified.
- [ ] Verify XAUS chart timestamp semantics and response `data_state` freshness before accepting the live M5 feed.
- [ ] Regenerate Word/All-in-One package after this documentation refresh.
- [ ] Physical-device acceptance is recorded separately from emulator results and remains pending.

## Status

PARTIAL. The first push/PR CI runs (49232011856 and 49231986619) found one failed post-close test out of 330. Root cause was an invalid test fixture using an M5 candle open at `now - 360`, which is off the 300-second boundary. Production code correctly rejected it. Test fixture corrected in commit `6eadc7e98a310de1458d548c3dca16dd5ad75da5` to use an aligned M5 open (`now - 300`) and a fresh quote five seconds after the close. Full CI rerun is required. No production safeguards, 30-second skew or 90-second freshness threshold were weakened. Stage 4.29 remains the parent candidate; CI [49229673054](https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054) passed. Physical-device acceptance for Build 54 remains pending.

## Latest automated verification — 14 December 2026

- CI [49241728231](https://github.com/kymmmylia/Gold-AI/actions/runs/49241728231) passed all four jobs on commit `bf2039e799dff414a945d0d90e5b7c7e003c5b90`.
- Regression: 330 tests, zero skipped/errors/failures. Debug and signed release builds passed.
- Release identity: `com.goldai.mobile`, v0.12.6, versionCode 55. Existing signing certificate SHA-256 `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`; zipalign passed.
- Build 54 → Build 55 in-place emulator update passed. Navigation, background-monitor and Live Chart suites passed.
- The workflow generated and uploaded signed APK, debug APK, full-source ZIP, Word handover and All-in-One ZIP. The downloaded All-in-One ZIP passed CRC validation and all 28 SHA256SUMS entries.

## Live-feed acceptance issue — keep fail-closed

- Live Chart smoke showed spot quote `2026-12-14T08:18:00Z` and M5 close `2026-12-14T08:11:41Z`, a +379-second gap. The M5 timestamp was not aligned to the 300-second epoch boundary.
- The app correctly displayed `UNVERIFIED`; the directional signal remained `WAIT`. No invalid BUY/SELL was emitted.
- XAUS public docs describe `/api/v1/chart` as a Yahoo Finance-proxy OHLCV endpoint with `points[].t` in Unix seconds, but do not explicitly specify that `t` is an aligned candle-open timestamp. The current `MarketDataRepository` parser reads `points[].t` and does not inspect chart response `data_state`.
- Next: verify the provider's exact timestamp convention and response freshness metadata. If the contract cannot be verified, use an OHLC provider with documented candle-open timestamps. Do not round/floor/shift provider timestamps and do not weaken the 30-second pre-close or 90-second spot freshness rules.
- Stage 4.30 remains **PARTIAL** until this live-feed contract is verified. Do not start Stage 4.31 yet. Physical-device acceptance for Build 55 and separate Stage 4.29 Build 54 acceptance remain pending.

## Latest live chart response correction

- Emulator feed diagnostics in run 49249001088 showed `The chart provider response has no updated_at timestamp.` on H4/H1/M30/M15/M5/M1. Spot feed succeeded.
- The live XAUS chart response omits `updated_at`; the provider's chart example includes `data_state` without showing `updated_at`. The validator now requires `data_state.status=fresh` and treats `updated_at` as optional, validating it only when supplied.
- Added 60-second per-path in-memory chart response cache to follow provider fair-use guidance. Cache tests verify expiry at 60 seconds and request-path isolation.
- QA monitor test scrolls within the Android ScrollView and requires both interval controls visible before tapping, preventing the earlier scroll-position IndexError.
- New CI must confirm chart bars are accepted and M5 close UTC is visible. The 300-second M5 boundary and 30-second pre-close skew remain fail-closed. If M5 is off-boundary, keep WAIT and investigate timestamp semantics.
- Stage 4.30 remains PARTIAL until live chart and M5 timestamp acceptance pass; do not start Stage 4.31.


## Stage 4.30 • 14 December 2026 • Build 55 PARTIAL

[Run 49259470798](https://github.com/kymmmylia/Gold-AI/actions/runs/49259470798) passed monitor enable and restart persistence (ON • 30 MIN). Chart capture lost ADB. [Run 49262096832](https://github.com/kymmmylia/Gold-AI/actions/runs/49262096832) on `87decdd81dfac46d2d6bff72013eb617598c8740` passed 342 tests with zero failures, errors or skips, debug and signed builds, package/version, certificate, zipalign, emulator install-over, navigation and chart. The monitor return swipe lost ADB (exit 255). The isolated rerun was cancelled. [Run 49264811206](https://github.com/kymmmylia/Gold-AI/actions/runs/49264811206) at 03e776b129bd4f4dd15b1635e100d8323b85788d introduced serial emulator suites, swipe retry and a Biquote probe. The follow-up keeps swipes within the monitor scroll area and checks reported and observed quote age, explicit isOpen and unrounded bar times. Biquote remains QA only. The chart showed spot 10:18:00Z vs M5 close 10:12:46Z (+314 s) on 14 December. UNVERIFIED was correct. This is a failed feed acceptance check despite passing UI assertions.

The follow-up replaces truncating optLong with positive integer timestamp validation, preserves off-grid seconds, retries the return swipe and records an independent raw M5 sample in build logs. The sample is diagnostic only. Compare its tail offsets, gaps, duplicate and malformed counts with the emulator. A clean sample alone cannot establish candle-open semantics. The [XAUS schema](https://github.com/misix-git/xaus-api/blob/main/openapi.yaml) does not guarantee aligned opens. Require fresh data_state, validate supplied updated_at, keep the 60 s cache, 30 s pre-close and 90 s quote gates. Never normalize timestamps. Keep WAIT for unverified evidence.

The updated workflow uses a tracked-source ZIP and versioned Word file, includes the audit as release notes, tests ZIPs, verifies extracted SHA256SUMS entries and prints final hashes. Local QA covered retry exhaustion/recovery, malformed and duplicate sample rows, workflow syntax and a temporary packaging fixture including corruption detection. New Android CI, actual package verification and separate Build 54 and 55 phone acceptance are pending. No Stage 4.31.
