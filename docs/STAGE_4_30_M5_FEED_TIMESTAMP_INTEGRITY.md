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


## Alternative feed candidate — evidence and next gate

Two independent Biquote QA snapshots were recorded in runs [49264811206](https://github.com/kymmmylia/Gold-AI/actions/runs/49264811206) and [49265128744](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744). The first (10:27:36Z) returned a ScoreCM.com XAUUSD tick with 1-second reported age and 100 closed M5 bars; the second (10:29:29Z) returned a ScoreCM.com tick with 0-second reported age and 100 closed M5 bars. Both passed basic alignment, OHLC, duplicate and recent continuity checks. Both samples were within the same 10:25–10:30 UTC candle window, so they do not yet demonstrate a candle rollover.

The Biquote API reference documents UTC bar-open timestamps and an explicit isOpen flag for the forming candle. Its terms permit use inside an app but describe the feed as indicative, potentially different from a particular market, and without an SLA. Its XAUUSD tick source is ScoreCM.com, not the user's Market4You broker. No production switch is authorized or implemented.

Next QA adds strict validation for every openTime and isOpen value, a second sample just after the next M5 boundary, rollover/isOpen transition checks, and a same-window comparison of Biquote with XAUS spot. The cross-source percentage difference is descriptive only until a defensible acceptance threshold is agreed. Stage 4.30 remains PARTIAL; keep WAIT fail-closed and do not start Stage 4.31.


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

## 14 December 2026 • XAUS public API contract review and latest Build 55 verification • PARTIAL

### Published provider contract review

Reviewed the live [XAUS API documentation](https://xaus.com/api/) and the linked [machine-readable OpenAPI source](https://github.com/misix-git/xaus-api/blob/main/openapi.yaml).

- The live `/api/v1/chart` documentation describes OHLCV points `{t,o,h,l,c,v}`, with `t` in Unix seconds, and identifies the chart endpoint as outside-source chart data. It does **not** define whether `t` is candle-open time, candle-close time or another observation time; it does not promise that every point is aligned to the requested interval or that the final point is complete.
- The chart example includes `data_state` but does not show `updated_at`. The general documentation says `updated_at` is response-generation time and instructs automated clients to compare it with current time when a caching layer may return an old response. Recent live chart probes recorded `updated_at` absent/null.
- The documentation says `data_state` describes the core gold price and its freshness at response-generation time. It is not a documented per-candle age guarantee. A recent HTTP response and `data_state.status=fresh` therefore cannot by themselves prove that the last OHLC point is current.
- The live API changelog lists v1.7, while the checked-in OpenAPI YAML identifies itself as v1.5. The live API page documents `/intraday` as a five-minute first-party sample (`interval_seconds=300`, points contain only `t,p`); the older OpenAPI summary describes a two-minute cadence. Treat these as documentation inconsistencies requiring provider clarification.
- The first-party intraday endpoint is a sampled price series, not OHLC. It cannot replace the OHLC chart feed without inventing candle highs/lows. Keep it as independent freshness evidence only.

### Latest live evidence

- Cross-endpoint evidence run [49293935091](https://github.com/kymmmylia/Gold-AI/actions/runs/49293935091) passed 42 Python QA tests. One observed sample recorded spot quote age 44 s, first-party intraday tail age 327 s and Yahoo-proxy chart M5 tail age 639 s; the chart tail was 312 s older than the intraday tail. This is an observation, not a root-cause determination or provider SLA.
- Independent raw M5 probe in [Build 55 run 49302146499](https://github.com/kymmmylia/Gold-AI/actions/runs/49302146499): 934 rows; zero malformed, duplicate or out-of-order timestamps; one off-grid final point at `2026-12-14T13:51:52Z`, 112 s off the 300-second grid; four non-300-second adjacent steps. It was received at `14:03:04.610Z`, so the tail was 672.61 s old. The response reported `data_state.status=fresh`, `age_seconds=0`, `as_of=13:51:52Z` (672.61 s old), and no usable `updated_at`. HTTP Date was 0.61 s from receipt and HTTP Age was 27 s; neither made the OHLC tail current.
- Full PR verification [49302158216](https://github.com/kymmmylia/Gold-AI/actions/runs/49302158216) passed 345 Kotlin tests and 42 Python tests, signed Build 55 package/certificate/zipalign checks, Build 54 → 55 emulator install-over, and all three emulator suites. Live Chart showed the M5 comparison as UNVERIFIED; the Signals screen remained WAIT. The emulator observed a non-aligned M5 close timestamp (`14:03:32Z`) against a spot observation at `14:08:31Z`. This is correct fail-closed behaviour, not live-feed acceptance.

### Required next evidence

1. Obtain written XAUS confirmation of the chart `points[].t` meaning for each interval, whether the final point is forming or completed, boundary-alignment guarantees, chart-specific `updated_at` semantics, the scope of `data_state`, and the applicable session/gap calendar.
2. Repeat raw M1/M5/M15 and higher-timeframe samples across a provider-documented session transition. Preserve every raw timestamp; do not round, floor, shift, discard or synthesize bars.
3. Obtain synchronized Market4You bid/ask midpoint observations if available. Biquote's ScoreCM.com tick source does not establish Market4You parity.
4. Keep the 30-second pre-close and 90-second spot freshness safeguards unchanged. No provider switch, scoring change, session-policy change, PR merge or Stage 4.31 until the live-feed acceptance gate is resolved and the user explicitly approves any provider change.
5. Physical-device acceptance for Builds 54 and 55 remains separate and pending.

Stage 4.30 remains **PARTIAL**. The automated implementation/build/emulator checks pass; the production XAUS candle contract and live-feed acceptance do not.

## 14 December 2026 • Repeated XAUS cross-endpoint evidence and final Build 55 emulator verification • PARTIAL

### Latest evidence-only run 49306797342

[Run 49306797342](https://github.com/kymmmylia/Gold-AI/actions/runs/49306797342) passed 42 Python QA tests and recorded a new cross-endpoint comparison at 14:16:37 UTC:

| Endpoint | Observed data age | Reported age | HTTP Age | Tail/grid evidence |
| --- | ---: | ---: | ---: | --- |
| Spot | 67.50 s | 19 s | 49 s | updated_at age 48.96 s |
| First-party intraday | 379.62 s | 106 s | 274 s | 12 points; 10 nonstandard steps; 18 s tail offset |
| Chart M5 | 659.78 s | 0 s | 56 s | 937 rows; one off-grid tail; four non-300-second steps; 38 s offset |

The spot-to-intraday tail difference was 312 s; the intraday-to-chart M5 tail difference was 280 s. Both intraday and chart responses lacked a usable `updated_at`. The chart payload reported `data_state.status=fresh` and age zero while its final point was 659.78 s old. The intraday payload also reported a smaller age than the wall-clock age of its `as_of`/tail. These are observed response values, not a conclusion about the provider's internal cause.

Three sequential M5 samples remained unaligned and old:

| Sample | Final M5 point UTC | Receipt UTC | Tail age | Offset from 300 s grid |
| --- | --- | --- | ---: | ---: |
| 0 | 14:05:38 | 14:16:37.540 | 659.54 s | 38 s |
| 1 | 14:08:42 | 14:19:23.117 | 641.12 s | 222 s |
| 2 | 14:11:14 | 14:22:08.608 | 654.61 s | 74 s |

All three reported `data_state.status=fresh`, `age_seconds=0`, no usable `updated_at`, one off-grid final point and four non-300-second adjacent steps. The tail advanced 184 s and then 152 s between samples spaced approximately 165 s apart; do not infer candle-open, candle-close or forming-bar semantics from this pattern. The response transport Date was close to receipt, while HTTP Age was 55/33/16 seconds across the three M5 samples. A recent transport response still did not establish a current, aligned OHLC point.

The same run's Biquote probe returned `PASS_CANDIDATE` for its limited rollover checks. Its documented tick source is ScoreCM.com, and it does not establish Market4You parity or production-feed acceptance. No provider change.

### Latest signed Android and emulator verification

[PR CI run 49306810427](https://github.com/kymmmylia/Gold-AI/actions/runs/49306810427) passed 345 Kotlin tests and 42 Python tests, debug and signed release builds, package/version/certificate/zipalign checks, Build 54 → 55 install-over, and all three emulator suites (monitor, navigation and Live Chart). The Live Chart emulator displayed UNVERIFIED for the off-grid M5 point; the Signals screen retained WAIT. It observed spot UTC `14:30:30Z`, M5 close UTC `14:24:56Z` and a +334 s spot-minus-close difference. This is correct fail-closed behaviour, not feed acceptance.

Artifacts from the latest verified run:
- [Signed Build 55 APK](https://github.com/kymmmylia/Gold-AI/actions/runs/49306810427/artifacts/16762122152)
- [All-in-One ZIP](https://github.com/kymmmylia/Gold-AI/actions/runs/49306810427/artifacts/16762401998)
- [Full source ZIP](https://github.com/kymmmylia/Gold-AI/actions/runs/49306810427/artifacts/16762548008)
- [Word master checklist](https://github.com/kymmmylia/Gold-AI/actions/runs/49306810427/artifacts/16761823349)

Build 55 remains a QA candidate, not a production-approved release. Actual-phone acceptance for Build 55 and the separate Build 54 closeout remain pending.

### Acceptance decision

Stage 4.30 remains **PARTIAL**. Do not mark complete, start Stage 4.31, switch the production provider, normalize timestamps, discard the final point, synthesize OHLC, or change session/score/risk thresholds. Preserve the 30-second pre-close and 90-second spot freshness gates and keep WAIT fail-closed.

Next evidence required: written XAUS definitions for chart timestamp semantics, final-point completion state, chart-specific `updated_at`, `data_state` scope and session/gap calendar; repeated aligned samples across a documented transition; synchronized Market4You bid/ask midpoint evidence if available; and actual-phone acceptance of Builds 54 and 55.


## 14 December 2026 • Latest XAUS cross-endpoint evidence and Build 55 verification • Stage 4.30 PARTIAL

### Evidence-only run 49310468777

[Run 49310468777](https://github.com/kymmmylia/Gold-AI/actions/runs/49310468777) passed 42 Python QA tests and uploaded the complete independent evidence bundle.

At 14:34:20 UTC, the cross-endpoint probe recorded:

| Endpoint | Observed data age | Provider-reported age | HTTP Age | Key evidence |
| --- | ---: | ---: | ---: | --- |
| Spot | 80.00 s | 37 s | 43 s | `updated_at` age 43.34 s |
| First-party intraday | 244.24 s | 244 s | 0 s | 12 samples, 9 nonstandard steps, 16 s tail offset |
| Chart M5 | 683.48 s | 0 s | 20 s | 940 rows, one off-grid tail (177 s), four non-300-second steps |

The intraday series reported `interval_seconds=300`, but it is a sampled price series, not OHLC. The chart M5 tail was 439 seconds older than the intraday tail; the spot quote was 164 seconds newer than the intraday tail. Chart `data_state.status` was `fresh` with age zero, `as_of` was 683.48 seconds old, and `updated_at` was absent. A recent HTTP Date and low HTTP Age do not establish that the underlying candle is current.

Three sequential raw M5 samples remained invalid for live acceptance:

| Sample | Final M5 point UTC | Receipt UTC | Tail age | Offset from 300-second grid |
| --- | --- | --- | ---: | ---: |
| 0 | 14:22:57 | 14:34:20 | 683.06 s | 177 s |
| 1 | 14:26:50 | 14:37:05 | 615.78 s | 110 s |
| 2 | 14:28:55 | 14:39:51 | 656.53 s | 235 s |

Each response had one off-grid final point, four non-300-second adjacent steps, zero malformed/duplicate/out-of-order timestamps, `data_state.status=fresh`, reported age zero and no usable `updated_at`. Earlier tail timestamps disappeared from later overlapping responses while their preceding aligned bar remained. Do not infer candle-open, candle-close or forming-bar semantics from this behaviour.

### Biquote remains a QA candidate only

The same run observed a Biquote M5 rollover: the latest closed bar was 261.16 seconds old before rollover and 19.65 seconds old after rollover. Both snapshots contained 100 closed bars, one forming bar, no off-grid open times, malformed OHLC, duplicate open times or gaps in the latest 30 closed bars. The prior forming bar became the latest closed bar after the five-minute transition.

The two XAUS comparisons had quote-time gaps of 80 and 77 seconds and absolute price differences of 0.10014% and 0.046383%. They are descriptive only, not synchronized Market4You bid/ask comparisons. Biquote identifies ScoreCM.com as its tick source, has mixed OHLC provenance and no SLA. It does not establish Market4You parity. No production provider switch is authorized or made.

The interval-gap witness still records a D1 gap from 4 December 00:00 UTC to 6 December 00:00 UTC containing an H4 open at 4 December 16:00 UTC. The cause remains unresolved; do not infer that all such gaps are normal session breaks.

### Latest signed Android verification — run 49310485840

[PR CI run 49310485840](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840) completed successfully on attempt 2. Attempt 1's monitor smoke lost its disposable emulator during the airplane-mode network probe; the isolated monitor rerun on attempt 2 passed. This was an emulator transport failure, not an application crash.

- 345 Kotlin tests; zero skipped, errors or failures.
- Debug and signed release APK builds passed.
- Package identity `com.goldai.mobile`, version `0.12.6`, versionCode `55`.
- Existing release certificate SHA-256 `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f` and zipalign checks passed.
- Build 54 → Build 55 emulator install-over passed.
- Navigation and Live Chart emulator suites passed, including fullscreen, line/candle switch, zoom, pan, reset, OHLC cursor and timeframe selection.
- Background monitor passed opt-in at 30 minutes, persistence after restart, switch to 15 minutes, offline and restored-internet event history, stop action and OFF persistence after restart.
- Live Chart observed spot UTC `14:48:30Z` against M5 close UTC `14:42:59Z` (+331 s). It displayed `UNVERIFIED`; the Signals screen remained `WAIT`. This is correct fail-closed behaviour, not live-feed acceptance.
- All-in-One ZIP CRC and extracted SHA256SUMS verification passed.

Artifacts from run 49310485840:
- [Signed Build 55 APK](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16762384771)
- [All-in-One ZIP (pre-refresh documentation snapshot)](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16764376335)
- [Full source ZIP](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16763133892)
- [Word master checklist (pre-refresh documentation snapshot)](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16764031643)
- [Monitor smoke evidence](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16764454473)
- [Chart smoke evidence](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840/artifacts/16766845309)

PR #33 remains open and draft; its latest CI state is clean. It has not been merged.

### Acceptance decision and next gates

Stage 4.30 remains **PARTIAL**. Do not start Stage 4.31, merge PR #33, switch production providers, normalize or discard raw timestamps, synthesize OHLC, or change the existing 30-second pre-close, 90-second spot freshness, scoring, session or risk thresholds.

Required before Stage 4.30 can close:
1. Written XAUS clarification of chart `points[].t` semantics, final-point completion state, chart-specific `updated_at`, `data_state` scope and applicable session/gap calendar.
2. Repeated aligned, fresh OHLC samples across a provider-documented session transition.
3. Synchronized Market4You bid/ask midpoint observations if available; ScoreCM.com/Biquote comparisons are not a substitute.
4. Separate actual-phone acceptance of Build 54 and Build 55. Emulator results do not close the physical-device gate.

Keep the live directional signal fail-closed to `WAIT` whenever quote/candle alignment or required timeframe integrity cannot be verified.


## 14 December 2026 • SignalR feasibility audit • DESIGN ONLY

### Current Android data path

Reviewed source at `bf90a49603924b176e2a0a8c92cb835f4d7f4f11`:

- `MarketDataRepository.kt` calls `https://xaus.com` directly using `HttpURLConnection`.
- `MainActivity.kt` refreshes spot and candle snapshots on IO coroutines under existing foreground polling policies.
- No SignalR dependency, Hub client, backend/server project or Hub URL exists in the repository.
- App minSdk is 26 and INTERNET / ACCESS_NETWORK_STATE permissions already exist.

### Provider contract implications

The live [XAUS API guide](https://xaus.com/api/) documents spot as edge-cached for 60 seconds, first-party intraday as one sampled price point every five minutes (not OHLC), chart points as OHLCV with Unix-second `t`, and chart rate limit 20 requests/minute/IP. It describes published prices as indicative mid-market reference rates, not tradable quotes. The public guide reviewed does not document a WebSocket/tick-stream endpoint.

Therefore, SignalR over the current XAUS REST API would only push cached REST results to the phone. It cannot fix the measured M5 stale/off-grid issue, supply broker bid/ask, prove candle finality, or turn a five-minute sample into tick data. Provider confirmation is still required.

### Decision

SignalR is approved for architecture investigation as a downstream transport only. The intended topology is a permitted provider/broker read-only feed → ASP.NET Core hosted collector and validator → SignalR Hub → Android SignalR client → existing Gold AI market-data and analysis pipeline.

Microsoft's [Java client documentation](https://learn.microsoft.com/en-us/aspnet/core/signalr/java-client) confirms Android support from API 16, but documents no Server-Sent Events or transport fallback. The client must therefore include explicit connection recovery, snapshot resynchronization, sequence-gap detection and a REST fallback. Microsoft documents publishing from hosted background services using `IHubContext` in its [SignalR background services guide](https://learn.microsoft.com/en-us/aspnet/core/signalr/background-services).

Do not add a SignalR Android dependency or deploy a backend until the upstream streaming contract, redistribution rights, authentication, hosting and ongoing cost are established. A persistent backend collector is distinct from a 24/7 Android socket; background alerts when the app is closed require a separate server-side monitoring and push-notification design.

### Living design/request documents

- `docs/STAGE_4_30_SIGNALR_TRANSPORT_DECISION.md`
- `docs/XAUS_PROVIDER_CLARIFICATION_REQUEST.md` (draft only; not sent)

No provider switch, production endpoint, paid hosting, APK dependency, signal threshold change or broker execution was introduced. Preserve all current gates and WAIT fail-closed behaviour. Stage 4.30 remains PARTIAL; Stage 4.31 remains on hold.


## 14 December 2026 • Stage 4.30-S1 upstream provider research • SELECTION PENDING

Completed desk research on upstream data choices. See docs/STAGE_4_30_S1_PROVIDER_EVALUATION.md for the full source-linked comparison.

Recommended first candidate: FXCM Java/ForexConnect, because its official market-data pages list free API access with demo/live credentials, Linux support, live feed, historical prices and 2–3 updates per second per symbol. This is not yet approved: FXCM must confirm retail XAUUSD stream access for a Malaysia account, the exact bid/ask/timestamp payload, candle-history availability and permission to relay to the user's private app.

Paid alternative: Twelve Data has XAU/USD commodity data and a WebSocket price stream, but full WebSocket access requires the individual Pro plan currently listed at USD 99/month. Its WebSocket docs show an XAU/USD bid/ask example while its support FAQ says bid/ask/OHLC are not currently available via WebSocket. Obtain written clarification before subscribing.

Broker parity alternative: Markets4you MT5 supports EAs and mobile real-time quotes, but no public retail REST/WebSocket API contract was found in the reviewed official pages. A custom EA bridge would require a continuously running desktop MT5 terminal/VPS and broker permission.

No provider switch, paid subscription, backend deployment, SignalR Android dependency or source-code change was made. XAUS remains reference/fallback only. Keep the 30-second pre-close and 90-second spot freshness gates, all MTF/risk protections and WAIT fail-closed. Stage 4.30 remains PARTIAL; Stage 4.31 stays on hold.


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
