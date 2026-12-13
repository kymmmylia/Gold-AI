# Gold AI — Build and Functional Status

## Application identity
- Display name: Gold AI
- Application ID: `com.goldai.mobile`
- Version: 0.10.7 (Stage 4.19.3 candidate)
- Version code: 36
- Previous candidate: 0.10.6 (versionCode 35, Stage 4.19.2)
- Minimum Android: API 26
- Kotlin + Jetpack Compose
- Analysis-only and paper-research mode; no broker execution.

## Stage 4.19.3 — BUY/SELL/WAIT decision consistency (v0.10.7, Build 36 candidate)

- Separates the raw weighted multi-timeframe bias from the actionable bias. Raw context remains available for research; actionable bias is NEUTRAL unless H4, H1, M30, M15 and M5 are all ready with RECENT completed candles and no confirmed conflict.
- Multi-timeframe conflict is authoritative only when the complete required core set is recent. Partial or delayed reference data cannot be presented as a confirmed directional conflict.
- The signal engine derives BUY/SELL candidates only from actionable bias. Conflicting, incomplete or delayed core context yields no directional candidate and retains WAIT.
- Adds shared `SignalDecisionConsistencyPolicy` used by the Outlook screen, Qualified Signal card and decision trace. Directional output must match the candidate and actionable MTF bias, have ready core data and satisfy the existing score threshold.
- Inconsistent directional snapshots are safely displayed as WAIT. WAIT snapshots with entry/SL/TP/R:R/target levels are flagged as inconsistent and the UI withholds those levels.
- The Outlook screen now reads the same final qualified signal as the Signals screen instead of hardcoding WAIT.
- A score above 75 while the final decision is WAIT is displayed as REVIEW, with an explanation that score alone does not qualify a setup.
- Regression tests cover conflict suppression, partial core data, delayed core data, opposite-side mismatch, WAIT with a passing score and WAIT carrying risk levels.
- Existing BUY/SELL/WAIT score weights, 65% agreement threshold, 75/100 qualification threshold, structure rules, risk planning, quote/news/execution-cost filters, six screens, journal, package/signing identity and analysis-only safeguards are preserved.
- Automated build, signing/package verification and Android device acceptance are pending.

## Previous candidate — Stage 4.19.2 — Completed-candle freshness and stale-signal protection (v0.10.6, Build 35 candidate)


- `CandleDataQuality` retains the latest raw candle timestamp and a separate latest completed-candle timestamp.
- Freshness/age calculations use the newest completed candle. If the newest raw provider candle is still forming, the prior completed candle remains the freshness reference until the new bar closes.
- A provider snapshot containing only a forming candle reports NO DATA for completed-bar analysis; it cannot create an artificial RECENT state.
- Multi-timeframe rows use completed-candle freshness when calculating readiness and directional confluence.
- M5 signal evidence uses completed-candle freshness. A recent forming M5 bar cannot hide stale completed M5 data or allow a qualified signal.
- Feed-health age/freshness and chart/data-quality status inherit the same completed-candle calculation through `CandleDataQuality.ageAt` and `freshnessAt`.
- Expired qualified signals are fully invalidated: side becomes WAIT; candidate direction, score and component points are cleared; old entry/SL/TP/R:R levels are removed; candidate-dependent guardrails are marked unavailable.
- Regression coverage includes dynamic completion without refetch, forming-only NO DATA, forming candle masking stale completed data, stale MTF core readiness, M5 signal suppression and full expired-signal invalidation.
- Existing freshness thresholds, BUY/SELL/WAIT score weights, qualification thresholds, market-structure rules, risk planning, execution-cost/news filters, six screens, journal, package identity, release signing identity and analysis-only safeguards remain unchanged.
- Main-branch GitHub Actions run #318 passed the complete unit-test suite, debug APK build, signed release APK build, APK signature/package identity verification and full source ZIP packaging.
- Physical Android device acceptance remains pending until the user installs and checks v0.10.6.

## Previous candidate — Stage 4.19.1 — Live/replay point-in-time evaluation consistency (v0.10.5, Build 34)

- Introduces `SignalQualificationEngine.evaluatePointInTime` as the canonical live decision entry point. It calculates confluence and final signal qualification from the same candle map and explicit epoch-second timestamp.
- Live chart refresh, coordinated multi-timeframe refresh, state-change reevaluation and periodic news-filter reevaluation now use the shared entry point.
- Periodic news-filter reevaluation recomputes confluence at the current evaluation timestamp instead of reusing an earlier confluence snapshot.
- Historical replay now uses `evaluateHistoricalDecision`, which delegates to the same point-in-time evaluator and disables only the current-news filter because no timestamped historical calendar archive is available.
- H1 source anomaly guard now evaluates completed H1 source bars and completed-source close-jump baseline counts. Incomplete H1 source anomalies inside a still-forming H4 bucket cannot block a live signal when replay correctly excludes those bars.
- Regression tests cover shared timestamp usage, timeframe freshness changing at the supplied evaluation time, historical/live core-path parity with the news filter disabled, and forming-H1 anomaly exclusion.
- Existing scoring, qualification thresholds, market structure, risk-plan calculation, execution-cost rules, live quote consistency, live news filtering, provider-quality evidence, six screens, journal, package identity, release signing identity and analysis-only safeguards remain in place.
- Candidate build and device acceptance are pending automated verification and Android installation.

## Previous candidate — Stage 4.18.4 — H1 source anomaly signal protection (v0.10.4, Build 33)

- Propagates H1 source anomaly evidence retained by the H4 provider snapshot into final signal qualification.
- Matches source evidence to the exact latest completed H4 candle using its H4 timestamp; stale/mismatched quality snapshots are not silently trusted.
- A suspected H1 source anomaly inside the latest completed H4 bucket forces WAIT and withholds entry, stop-loss and take-profit levels.
- Catches an H1 anomaly earlier within the current four-hour source bucket even when later H1 bars are clean and the aggregated H4 range does not cross the H4 anomaly threshold.
- Older source anomalies do not block a newer clean H4 bucket. Historical evaluations rebuild source evidence from time-truncated H1 candles.
- Signals diagnostics exposes PASS, BLOCKED, REVIEW and UNAVAILABLE states. Insufficient contiguous H1 close-jump samples are marked REVIEW while range checks remain active.
- Preserves existing anomaly thresholds, BUY/SELL/WAIT scoring weights and qualification thresholds, multi-timeframe rules, risk planning, six screens, paper journal, package/signing identity and analysis-only/no-broker-execution safeguards.

## Previous candidate — Stage 4.18.3 — Historical replay data integrity (v0.10.3, Build 32)

- Historical replay retains the M5 source-input audit: source bars received, invalid bars rejected, duplicate timestamps consolidated, and potential missing intervals detected.
- Forward outcome resolution checks each M5 bar for valid OHLC values and chronological timestamps. A duplicate/out-of-order bar or a short missing interval before a stop/target outcome is classified as DATA GAP.
- DATA GAP outcomes are excluded from wins, losses, resolved-trade counts and historical hit-rate calculations. The total is shown in the validation card and in the market-regime breakdown.
- A stop/target result already established before a later data gap remains resolved; later missing data cannot rewrite an earlier outcome.
- Short gaps use the existing candle-gap boundary: more than 1.5 and up to 6 M5 intervals. Larger gaps remain possible market-session closures under the existing OHLC policy rather than being automatically labelled missing data.
- The validation card now displays replay-input quality counters and has its own loading state, so a previous replay is not presented as the newly calculated result while replay is updating.
- Existing BUY/SELL/WAIT qualification, score weights, thresholds, market-structure rules, execution-cost model, news filter, paper-only mode, package ID and signing identity are preserved.

## Previous verified build — Stage 4.18.2 — Session-aware feed recovery (v0.10.2, Build 31)

- Spot polling cadence: 60 seconds during an estimated open session, 3 minutes during possible daily maintenance, and 10 minutes during estimated weekend closure.
- Multi-timeframe OHLC polling cadence: 60 seconds for stale/missing data, 90 seconds for delayed data, and 5 minutes for recent data during an estimated open session; 5 minutes during possible daily maintenance; 15 minutes during estimated weekend closure.
- Bounded transient retries scale by session: unchanged during a possible open session, 2x during possible daily maintenance, and 4x during estimated weekend closure.
- Spot and candle circuit cooldowns: standard 90/180/300 seconds, maintenance 180/360/600 seconds, weekend 900/1800/3600 seconds.
- Economic calendar polling and circuit cooldowns remain independent of gold-market session hours.
- Data Quality displays the estimated spot/OHLC recovery cadence.
- Live Feed Integrity labels stale data during possible daily maintenance/weekend closure as expected-session context, separately from stale candles during an estimated open session that warrant provider checking.
- Existing circuit isolation, half-open probe protection, OHLC validation/anomaly evidence, signal qualification thresholds, six screens, local journal, package/signing identity and analysis-only safeguards are preserved.
- Session windows are approximate UTC context, not provider/broker confirmation. Foreground refresh remains; no 24/7 background service is added.

## Previous candidate — Stage 4.18.1.1 — Anomaly evidence empty-state visibility (v0.10.1, Build 30)

- The Data Quality card always renders the ANOMALY EVIDENCE heading.
- When the current analysis window has no flagged records, the card explicitly states that no candle crossed the configured anomaly thresholds.
- The empty state shows analysis bars and validated source bars checked, and explains the 20-bar range baseline and minimum contiguous close-jump sample rule.
- It explicitly cautions that zero flags are not a guarantee of perfect provider data.
- When records exist, the latest five detailed anomaly records remain visible as before.
- The underlying Stage 4.18.1 detector, threshold constants, OHLC values, signal qualification, journal, package ID and analysis-only architecture are unchanged.

## Previous candidate — Stage 4.18.1 — OHLC anomaly investigation (v0.10.0, Build 29 candidate)

- Retains detailed anomaly records for the full analysis window, including timeframe, timestamp, original OHLC bar, observed range/move, baseline median, trigger threshold, sample count and severity.
- Displays the latest five anomaly records in the existing Data Quality card for direct review.
- Keeps H1 source anomalies separately visible when validated H1 bars are aggregated into H4 candles; H4 analysis anomaly counts remain distinct from H1 source anomaly counts.
- Uses contiguous candle pairs only for close-jump baselines and requires at least five valid contiguous samples. If fewer are available, the app explains that close-jump review is limited while range checks remain active.
- Does not change anomaly threshold constants, signal score weights, BUY/SELL/WAIT qualification thresholds, journal storage, package identity or broker-execution safeguards.
- Stage 4.18.4 subsequently propagates the retained H1 source-anomaly records into the final signal gate; this earlier substage exposed the evidence without changing signal qualification.

## Previous candidate — Stage 4.17 — Advanced signal diagnostics (v0.9.9, Build 28)

- Adds a deterministic explanation layer on top of the existing signal and confluence snapshots. BUY/SELL/WAIT rules, score weights, qualification thresholds, candle providers and risk-planning logic are not changed.
- Displays final decision, candidate direction, score, exact primary decision reason and timestamp of the completed M5 decision candle.
- Adds explicit checks for required core-timeframe readiness/freshness, multi-timeframe conflict, candidate direction, H4/H1 macro alignment, M30/M15 confirmation, 65% agreement threshold, M5 structure, BOS/CHoCH, displacement, market-regime gate, volatility expansion, entry extension, 75/100 score threshold, optional cost/news filters and structural risk-plan publication.
- Adds a timeframe-by-timeframe trace for H4, H1, M30, M15, M5 and optional M1 with direction, structure bias, freshness, confirmed-candle count, latest event, active-zone counts and sweep context.
- Adds a transparent score-contribution breakdown using the existing signal evidence components. Score is explicitly not a win probability.
- Adds deterministic unit tests for aligned and conflicting contexts, stale data, macro/mid-timeframe blockers, score gates, regime gates, optional filters and WAIT-without-levels behaviour.
- Preserves the existing six screens, public XAUS / Forex Factory data sources, freshness gates, WAIT-on-unverified safeguards, journal, package identity, persistent release signing and analysis-only/no-broker-execution architecture.

## Previous candidate — Stage 4.16 (v0.9.8, Build 27)

- Adds a per-feed circuit breaker around complete refresh cycles for the public spot quote, each candle timeframe and the economic calendar.
- Existing bounded transient HTTP/transport retries run first; the circuit breaker opens only after three consecutive failed refresh cycles. Circuit state is in-memory for the current app process and resets after process restart.
- Progressive cooldown: 90 seconds after the first open, 180 seconds after a failed half-open probe, and 300 seconds maximum.
- After cooldown, only one half-open recovery probe is admitted for that feed key. A successful probe resets the circuit; a failed probe increases the cooldown.
- Circuit keys are isolated, so a calendar failure does not block spot or candle requests.
- Existing error messages surface a human-readable retry/cooldown explanation in the Live Feed Integrity card.
- Adds deterministic regression tests for threshold behavior, cooldown progression, half-open concurrency, key isolation and successful recovery.
- Preserves public XAUS / Forex Factory data sources, stale-data and signal qualification gates, six screens, package ID, signing identity, paper journal and analysis-only/no-broker-execution safeguards.

## UI redesign — v0.7.0
- Premium charcoal, gold and teal palette with gradient card surfaces and refined borders.
- Branded Gold AI header, larger typography, clearer status pill and more spacious tab navigation.
- Outlook: XAUUSD hero card, actual quote freshness, OHLC market context and paper-only WAIT state.
- Signals: WAIT-first qualified M5 price-action status, transparent evidence scoring, structural entry/SL/TP planning, separate historical replay diagnostics, market-structure and data-quality checks; no fabricated BUY/SELL examples.
- Live Chart: improved quote header, timeframe pills, candlestick/volume plot, FVG/OB legend and existing zone overlays.
- Stats: donut and metrics calculated only from local journal records.
- News: actual Forex Factory event list and impact-mix bar; no inferred directional sentiment.
- Tools: six interactive tool tiles and existing calculators / journal preserved.
- Feature strip reinforces analysis-only / paper-research mode.

Six reference-inspired top-level sections:
- Outlook
- Signals
- Live Chart
- Tools
- Stats
- News

Theme: dark charcoal/emerald background, gold branding and teal highlights. App launcher label is Gold AI.

## Functional modules in this build
- **Outlook:** public XAUUSD reference spot quote, data timestamp/freshness, 24-hour high/low derived from available M5 candles, raw OHLC trend/momentum/range context, and validated candle-quality diagnostics.
- **Signals:** Completed-M5 price-action qualification with transparent evidence scoring, H4/H1 macro alignment, M30/M15 confirmation, volatility-expansion and late-entry guardrails, optional manual spread/slippage net-R:R filtering, optional high-impact USD news blackout, approximate UTC session context, structural risk planning and separate rolling historical replay. Historical replay is diagnostic and does not gate or predict an individual live setup.
- **Live Chart:** selectable M1, M5, M15, M30, H1, H4 and D1 candles. H4 candles are aggregated from validated hourly candles. The chart draws OHLC candles and available volume, with source-data quality diagnostics.
- **Tools:** position-size calculator, risk calculator, XAUUSD pip-value calculator, reward/risk calculator, paper journal and navigation to economic calendar.
- **Journal:** records are saved locally with SharedPreferences. BUY/SELL entry, stop-loss and take-profit are validated. A user can mark an open paper record WIN or LOSS.
- **Stats:** period filters and actual win rate, net pips, average win/loss and profit factor calculated from journal records only.
- **News:** fetches public Forex Factory weekly JSON, filters upcoming USD high/medium impact events within the current weekly window, and discards stale past events. Times are shown in the phone's local timezone.

## Stage 3.1 — Quantitative data foundation

Implemented:
- Canonical timeframe definitions for M1, M5, M15, M30, H1, H4 and D1.
- Pure Kotlin OHLC validation and chronological normalization.
- Rejects non-positive/non-finite OHLC prices, malformed high/low relationships, negative/non-finite volume, invalid timestamps and timestamps more than 120 seconds ahead of the device clock.
- Consolidates duplicate timestamps deterministically by keeping the last valid record.
- Reports source candle counts, rejected and duplicate records, potential short missing intervals, latest-candle age, freshness class and minimum history readiness.
- Potential gaps are limited to short intervals; larger gaps are not automatically classified as missing bars because they may represent closed-market/session gaps.
- H4 candles are aggregated only when all four expected consecutive H1 bars are present and the H4 interval has closed. Incomplete, misaligned and still-forming H4 buckets are excluded.
- Unit tests cover OHLC validation, ordering, duplicate handling, future timestamps, gap diagnostics, stale data, H4 aggregation and timeframe lookup.
- Data-quality diagnostics are visible on Outlook, Signals and Live Chart. The mobile metric rows use equal-width responsive columns with text ellipsis to avoid horizontal clipping.
- The displayed candle age is explicitly labelled as timestamp age; the RECENT category is not treated as a trading-signal freshness guarantee.
- Existing UI, paper journal, calculators, statistics and news modules are preserved.
- This stage is a data foundation only. It does not generate BUY/SELL signals, use machine learning, or establish predictive accuracy.

## Stage 3.2 — Market structure and liquidity

Implemented:
- Two-left/two-right confirmed swing highs and lows; pivots are not exposed until both right-hand candles are complete.
- Completed-candle-only processing. A still-forming latest candle is excluded from structure, break and sweep analysis.
- BOS and CHoCH are emitted only on a close crossing a previously confirmed swing level. The first directional break from neutral is labelled INITIAL BREAK rather than being misrepresented as BOS.
- Initial structure bias uses confirmed HH/HL or LH/LL sequences. After a bias is established, a change requires an opposing confirmed close-break.
- External swing extremes and repeated internal swing-level clusters are mapped as BSL/SSL proxies. Cluster tolerance adapts to the median range of recent candles.
- Candidate sweeps require a wick beyond a confirmed swing level and a close back through that level. A level is not repeatedly counted for the same pivot.
- Signals and Live Chart display structure bias, latest event, recent swing levels, liquidity pools and latest sweep candidate.
- Regression tests cover confirmed pivots, forming-candle exclusion, bullish BOS followed by bearish CHoCH, wick sweep detection, internal/external liquidity pools and insufficient history.
- No BUY/SELL trade signal is generated by this module. OHLC-based liquidity is not broker order-book or exchange liquidity.

Scope note: the currently inspected repository contains a deterministic OHLC data foundation and price-action context module; it does not expose a separate 28-feature signal-vector implementation. That feature model must be located and integrated before later signal-scoring stages are enabled. Stage 3.2 does not claim to replace or validate it.

## Stage 3.3 — Displacement, FVG and order-block zones

Implemented in source:
- Displacement baseline uses the average true range of the preceding 14 completed candles. Qualification thresholds: candle range >= 1.5x baseline ATR, body >= 0.8x ATR, body/range >= 0.65, and a directional close in the outer 20% of the range.
- Bullish FVG: the third candle's low is above the first candle's high. Bearish FVG: the third candle's high is below the first candle's low. The middle candle must qualify as displacement and the gap must be >= max($0.05, 0.05x baseline ATR).
- FVG creation waits for the third candle close. A later completed candle updates the zone through Fresh, Mitigated, Filled or Invalidated states. A close beyond the distal edge invalidates the zone.
- Candidate OB uses the body of the last opposite-direction candle found within the preceding three candles before displacement. An OB is emitted only when the displacement also forms a qualifying FVG. A completed close beyond the source candle's far wick invalidates the candidate.
- Signals and Live Chart show recent displacement diagnostics, active-zone counts, latest FVG/OB candidates and lifecycle status.
- Chart overlays draw FVGs as low-opacity bands and candidate OBs as thin outlines behind candles; at most two active zones of each type are drawn to limit clutter.
- Tests cover bullish and bearish FVG/OB detection, small non-displacement rejection, incomplete third-candle exclusion, mitigation, fill, invalidation, missing OB origin and deterministic IDs.
- This is deterministic OHLC price-action analysis. It is not broker order-book data, proof of institutional orders or a qualified trade signal.

## Stage 3.4 — Multi-timeframe confluence

Implemented:
- Fetches H4, H1, M30, M15, M5 and optional M1 reference candles concurrently from the public XAUS chart API. H4 uses the existing validated H1 aggregation path.
- Requires recent or delayed, completed and validated candles on all five core timeframes: H4, H1, M30, M15 and M5. M1 is optional.
- Computes each timeframe's context from confirmed MarketStructureEngine bias, raw OHLC trend, latest confirmed BOS/CHoCH, active FVG/OB direction and latest liquidity sweep.
- Transparent weights: H4 4.0, H1 3.0, M30 2.0, M15 2.0, M5 1.5 and M1 0.5. The weighted score is normalized to a directional context. A minimum opposing share on both sides marks a timeframe conflict.
- Signals and Live Chart display the multi-timeframe bias, weighted directional agreement, ready timeframe count, per-timeframe role, structure/price-action state and active zone counts.
- Multi-timeframe computation runs on Dispatchers.Default; public data retrieval is parallel on Dispatchers.IO. Refresh occurs on startup, on demand and every 10 minutes.
- Automated tests cover all-bullish and all-bearish alignment, conflict detection, missing core data, optional M1, incomplete-candle exclusion and deterministic ordering.
- This is a confluence/context layer only. Agreement is not confidence, win probability or a trade trigger; no EMA, RSI or MACD is used, and no broker orders are sent.

## Data source notes
XAUS documentation: `https://xaus.com/api/`.
- `/api/v1/spot?compact=1` supplies an indicative spot mid-price and a data_state timestamp. It is not a broker-dealable quote and does not supply bid/ask or spread.
- `/api/v1/chart` supports documented intervals: 1m, 2m, 5m, 15m, 30m, 60m, 90m, 1h and 1d. H4 is aggregated locally from hourly candles.
- Public data may be delayed/cached. The app does not claim tick-by-tick broker data.
- Forex Factory calendar JSON is a public weekly schedule feed; verify important event times against official issuers.

## Update/signing policy
The application ID remains `com.goldai.mobile`; version code is incremented for future releases. Android requires the same signing certificate to update an installed app in place.

GitHub Actions reads these repository secrets when configured:
- `GOLD_AI_KEYSTORE_BASE64`
- `GOLD_AI_KEYSTORE_PASSWORD`

Never commit the private keystore or password. Install the signed release artifact for the persistent update channel. A previously installed debug APK with another signing key can require a one-time uninstall during migration; subsequent releases signed with the persistent key update in place.

## Build workflow
`.github/workflows/android-debug-apk.yml`:
- builds debug APK for test;
- builds signed release APK only when the persistent signing secrets are available;
- uploads complete source ZIP as a separate artifact.

## Stage 3.5 — Qualified signal scoring and historical validation

Implemented in source:
- Adds a transparent 0–100 M5 price-action score with seven evidence groups: multi-timeframe agreement (30), M5 structure (20), confirmed BOS/CHoCH (15), displacement (15), nearby active FVG/order block (10), recent supportive liquidity sweep (5), and raw OHLC direction (5).
- BUY/SELL qualification is gated by complete and recent core timeframes, no detected multi-timeframe conflict, at least 65% directional agreement, aligned M5 structure, a recent direction-aligned BOS/CHoCH, recent aligned displacement, a valid structural stop, at least 75/100 evidence points and a minimum 1:1.5 planned reward/risk.
- Signals use completed M5 candles only. Entry is the latest completed M5 close. Stop is placed beyond the nearest confirmed opposing swing with a range-based buffer and is rejected when its distance exceeds max($0.50, 8 × the average range of the preceding 20 completed M5 candles). Target uses a qualifying opposing liquidity pool when available; otherwise a 1.8R planning target is used.
- The Signals screen displays BUY/SELL/WAIT, score breakdown, reference entry, stop, target, reward/risk, decision-candle time and the reason for any WAIT decision.
- The score is a deterministic rule-evidence score, not a probability of winning, machine-learning confidence or a performance guarantee.
- Historical validation uses a rolling out-of-sample window comprising the final 30% of loaded M5 candles, at most 36 sampled decision points and a 12-candle forward outcome horizon. Every timeframe is truncated at each historical decision time to prevent future candles from entering the signal calculation.
- Historical outcomes distinguish wins, losses, expired setups and ambiguous same-candle stop/target touches. Gap-through-stop is treated as a loss. The hit rate is withheld until at least 30 resolved wins/losses exist.
- M5 refresh recomputes the current signal. Multi-timeframe refresh recomputes confluence, signal and historical replay. A failed reference-data refresh invalidates a previous directional signal back to WAIT.
- Unit tests cover timeframe-specific historical truncation, BUY target hits, SELL stop hits, ambiguous candles, gap-through-stop and insufficient history. GitHub Actions run #94 passed the initial Stage 3.5 candidate. Run #97 passed unit tests, debug APK, signed release APK and full source archive for Gold AI v0.8.1 (version code 10).

Scope and limitations:
- The inspected main branch contains no separate 28-feature quant-vector implementation or model artifact. This Stage 3.5 layer therefore uses the seven explicitly listed, existing OHLC/structure/confluence evidence groups; it does not claim to preserve or replace an unavailable 28-feature model. That model must be supplied or located before it can be integrated and audited.
- Historical validation is constrained by the public provider's loaded M5 history and OHLC bars. It is a preliminary descriptive replay, not a tick-accurate broker backtest; it does not model spread, slippage, commissions, execution latency or intrabar price path.
- The public XAUS reference feed is not a broker bid/ask feed and does not provide tick-by-tick Market4You data. The app remains analysis-only and sends no orders.

## Stage 3.6 — Integrated audit and freshness safeguards

- Added a quote-age clock so the spot-feed badge and displayed quote age continue to advance between network refreshes. A previously fresh public quote automatically changes to delayed/reference after its 90-second freshness window, including when a refresh fails.
- The phone audit found that the generic LIVE badge could be confused with the separate stale OHLC candle feed. v0.8.3 labels spot-feed freshness explicitly and derives the chart freshness badge from the selected candle series.
- Added an independent signal-expiry guard. A qualified setup returns to WAIT and clears its entry/SL/TP when its completed M5 decision close is older than 10 minutes (matching the 15-minute M5 candle-start freshness limit), has no timestamp, or is ahead of the device clock.
- Added a structural stop-distance cap: the stop must be within max($0.50, 8 × the average range of the preceding 20 completed M5 candles), otherwise the engine maintains WAIT.
- Corrected the Signals screen explanation: historical replay is a separate diagnostic and is not presented as a forecast or as a live signal gate.
- Stale/delayed OHLC data now suppresses all seven signal evidence scores. A stale M5 setup cannot retain points from old sweeps, structure, displacement or zones.
- Market-structure and zone cards identify stale/delayed analysis as historical context. An old order-block candidate is no longer labelled FRESH while its source candles are stale.
- Updated the market-data User-Agent and application metadata for v0.8.3.
- Automated tests cover quote-age progression, stale/future signal expiry, incomplete MTF context and structural stop-distance boundaries.
- GitHub Actions run #111 passed the v0.8.2 unit-test task, debug APK build, signed release APK build and complete source archive. The persistent release-signing key preparation step also passed.
- Release identity for the phone-audit patch is Gold AI v0.8.3, version code 12, application ID com.goldai.mobile. The existing application ID and persistent release signing configuration are retained.
- GitHub Actions run #119 and run #120 passed the v0.8.3 baseline unit-test task, debug APK build, signed release APK build and complete source archive. The persistent release-signing key preparation step also passed.

Remaining Stage 3.6 checks:
- Device-side verification of signal refresh, stale-data WAIT behaviour and all six screens using v0.8.3.
- Confirm the v0.8.3 signed release updates the user's installed v0.8.2 app in place without removing local journal data.


## Stage 4.2 — Coordinated market-data refresh and recovery

Implemented in the Stage 4.2 candidate branch:
- Added a single-flight request coordinator. Concurrent requests for the same spot endpoint, candle timeframe or identical chart endpoint share one in-flight network operation; completed results are not cached, so later scheduled refreshes still fetch new data.
- H1 and H4 use the same public hourly chart endpoint. The endpoint-level coordinator coalesces their overlapping request, while H4 continues to be aggregated locally from validated hourly candles.
- Removed the separate M5 refresh path. Startup, manual refresh and the five-minute scheduler now use one coordinated six-timeframe refresh, which also updates the M5 outlook/chart state. The duplicate ten-minute multi-timeframe loop was removed.
- Spot quotes remain refreshed every 60 seconds. Core timeframe data is refreshed together every five minutes and on demand.
- Added bounded retries: up to three total attempts for transient connection/timeout/DNS failures and HTTP 408, 425, 429 or 5xx responses. Backoff is bounded at 350 ms and 900 ms before the second and third attempts. Permanent 4xx responses and invalid provider payloads are not retried.
- Disabled HTTP response caching and send Cache-Control: no-cache so a successful HTTP response is not automatically treated as a fresh market snapshot.
- Added monotonically increasing request generations for spot, chart and each candle timeframe. A response is applied only while its generation is current; a slower earlier response cannot overwrite a result from a newer refresh. The generation is checked again after background quantitative analysis before signal/confluence state is updated.
- On a failed timeframe request, the app retains any prior candles only as historical context. Existing freshness and signal qualification gates remain responsible for suppressing stale data; a failed refresh never turns old candles into fresh data.
- Candle age now advances from the time the snapshot was measured. DATA QUALITY, Live Chart, market-structure and FVG/order-block status labels transition dynamically from RECENT to DELAYED to STALE without requiring another network response.
- Added regression tests for concurrent request coalescing, retry cleanup after failures, latest-request generation handling, retryable/permanent HTTP classes, bounded backoff, and live candle-age/freshness transitions.
- Preserved the six existing screens, local paper journal, calculators, statistics, Forex Factory news section, app identity com.goldai.mobile, persistent signing configuration and analysis-only / no-broker-execution architecture.
- Release: Gold AI v0.8.4, version code 13. GitHub Actions run #123 and follow-up run #125 passed unit tests, debug APK build, signed release APK build and complete source archive. The follow-up build includes the dynamic freshness badge correction.

Verification status:
- Stage 4.2 was merged into main after successful unit/reliability tests, debug and signed release APK builds, and source ZIP packaging. The Stage 4.2 signed release and source artifacts are available from GitHub Actions run #125.
- This stage improves public-feed request reliability; it does not add broker tick data, 24/7 Android background execution, live trading, or the missing 28-feature model. The connected repository still needs that separate model source/artifact before any claim of 28-feature model integration can be made.



## Stage 4.3 — Signal intelligence and qualification guardrails

Implemented on main:
- Added an explicit H4/H1 macro-alignment gate. Both ready higher-timeframe rows must point in the candidate BUY/SELL direction; a missing/unready macro row or an opposing H4/H1 direction keeps the signal at WAIT.
- Added a middle-timeframe confirmation gate. At least one ready M30 or M15 row must support the candidate direction. M1 remains optional and cannot substitute for M30/M15 confirmation.
- Added a completed-M5 volatility-expansion diagnostic. It compares the average range of the latest five completed M5 candles with the preceding 20 completed M5 candles. A ratio strictly above 2.5x blocks a new directional signal until the expansion normalizes.
- Added a late-entry / displacement-extension guard. When the latest aligned displacement candle is available, directional travel from that candle close to the current completed M5 close is measured. A move beyond max($0.50, 2.5x the recent 20-candle average range) holds the setup at WAIT until a pullback or a new setup appears.
- The Signals screen now displays H4/H1 macro status, M30/M15 confirmation count, volatility expansion ratio and entry-extension status alongside the existing score and evidence breakdown.
- Added regression tests for aligned/conflicting/unavailable H4/H1 states, middle-timeframe confirmation counting, volatility ratio calculation and threshold handling, directional entry-extension measurement and range-based extension limits.
- Existing seven evidence groups and their 0–100 rule-evidence score are retained. The score remains explicitly not a probability of winning, machine-learning confidence or performance guarantee.
- Historical replay uses the same qualification engine at each historical decision time, with all timeframe inputs truncated to candles completed at that time. The new guardrails therefore also apply to the historical replay without exposing future candles to the decision.
- Preserved the six existing screens, paper journal, calculators, statistics, Forex Factory news, package ID com.goldai.mobile, persistent signing configuration and analysis-only/no-broker-execution architecture.
- Release: Gold AI v0.8.5, version code 14. GitHub Actions pull-request run #129 and main-branch run #130 both passed unit tests, debug APK build, signed release APK build and full source ZIP packaging. The persistent release-signing key preparation and all artifact uploads succeeded.

Verification status:
- Stage 4.3 was merged to main as commit `4678bbb437a2c9b86d342b23f46f3abfad6e760e`. Pull-request run #129 and main-branch run #130 both passed the complete test/build/package pipeline; signed release APK and full source ZIP artifacts are available from run #130.
- This stage adds deterministic OHLC guardrails only. It does not add a 28-feature model, machine-learning training, broker tick feed, 24/7 background execution or live order execution.



## Stage 4.4 — Execution-aware market validation

Implemented on main:
- Added an optional execution-cost profile stored separately in local SharedPreferences; existing journal records and app identity are untouched.
- Cost inputs are explicitly denominated in USD per troy ounce: manual spread and per-side slippage. Estimated round-trip friction is spread + (2 × per-side slippage).
- When the cost filter is enabled, the qualification engine calculates net reward/risk as (gross reward − round-trip friction) / (gross risk + round-trip friction). New BUY/SELL setups require at least 1.50:1 net R:R. Missing, negative, non-finite or out-of-range manual inputs block directional qualification rather than being silently treated as zero.
- The XAUS public spot endpoint provides an indicative mid-price and does not provide Market4You bid/ask or a verified broker spread. No broker costs are hardcoded or inferred. Commission, swap, contract size and lot-based fees are not included in this price-distance model.
- Added an optional high-impact USD news blackout. When enabled, a scheduled High-impact USD event blocks a new directional setup from 15 minutes before through 15 minutes after its scheduled time. Medium-impact and non-USD events do not trigger the gate.
- The news filter requires a successfully fetched calendar snapshot no older than 30 minutes. If the feed is unavailable, future-dated or stale, the engine maintains WAIT. When enabled, the calendar is refreshed every 15 minutes while the app is active; this is not a background-service guarantee.
- Added approximate UTC session context: Asia (00:00–06:59 UTC), London (07:00–11:59 UTC), London/New York overlap (12:00–15:59 UTC), New York (16:00–20:59 UTC), and late/rollover (21:00–23:59 UTC). These windows are informational, do not adjust for local DST and do not claim broker-specific open/close times.
- The Signals card displays execution-cost status, estimated round-trip friction, net R:R, news-risk status, event context and current UTC session.
- Historical OHLC replay applies the manual cost gate when enabled. It deliberately does not apply a current calendar snapshot to past decisions; no timestamped historical calendar archive is available for reliable event replay.
- Added unit tests for cost arithmetic, net R:R boundaries, invalid/missing cost inputs, missing structural plans, calendar freshness, USD/high-impact event selection, blackout boundaries and UTC session labels.
- Updated the app version to Gold AI v0.8.6, version code 15. Preserved application ID com.goldai.mobile, local journal, six primary sections and analysis-only / no broker order execution.

Verification status:
- Stage 4.4 was merged to main as commit 0932fd37a49e7f3ca1a722d48f70cfed1c3fc374. Pull-request run #132 and main-branch run #133 passed unit tests, debug APK build, signed release APK build, persistent signing-key preparation and complete source ZIP packaging. Main-branch release artifacts are available from run #133.
- Release identity: Gold AI v0.8.6, version code 15, application ID com.goldai.mobile. The release uses the existing persistent signing configuration.
- Manual spread/slippage estimates are only as accurate as the user's broker inputs. The public feed remains a mid-price reference, not an executable Market4You quote.


## Stage 4.5 — Quantitative market-regime analysis

Implemented on main:
- Added a deterministic M5 regime classifier using valid completed OHLC candles only. Regimes: INSUFFICIENT_DATA, HIGH_VOLATILITY, COMPRESSION, TRENDING, RANGING and TRANSITION.
- Measures directional efficiency (net movement / total close-to-close path), directional persistence, recent five-candle range relative to the prior 20-candle baseline, and body dominance.
- Requires at least 60 valid completed M5 candles for regime classification. Invalid OHLC candles are excluded.
- Adds conservative regime-conditioned qualification: high-volatility and compression regimes hold new directional setups; trending regimes require candidate direction to match regime bias; ranging setups require score >=82 and a recent aligned liquidity sweep or nearby directional zone; transition setups require score >=80 and the same contextual confirmation.
- Extends rolling out-of-sample replay with per-regime evaluation, qualification, win, loss, expired and ambiguous counts. Replay calls the same regime engine using only candles completed at each historical decision time.
- Adds regime diagnostics to the Signals card and regime breakdown counts to Historical Validation.
- Added tests for insufficient history, bullish/bearish trends, ranging conditions, compression, high-volatility expansion and invalid candle exclusion.
- Preserves the execution-cost/news filters from Stage 4.4, the six primary sections, local paper journal, application ID and analysis-only/no-broker-execution mode.
- Updated app version to Gold AI v0.8.7, version code 16.

Verification status:
- Stage 4.5 was merged to main as commit c8d712edf93ba8374d559ce399356dbab3311a27. Pull-request run #135 and main-branch run #136 passed unit tests, debug APK build, signed release APK build, persistent signing-key preparation and full source ZIP packaging. Main-branch artifacts are available from run #136.
- Release identity: Gold AI v0.8.7, version code 16, application ID com.goldai.mobile, signed with the existing persistent release key.
- The regime classifier is deterministic statistical OHLC analysis. It does not claim to implement machine learning or the missing 28-feature model.


## Stage 4.6 — Final integration and stress audit

Implemented on main:
- Added a large-series integration stress test using 6,000 M5 candles plus duplicate records and a future-dated bar. It verifies deterministic de-duplication, invalid-bar rejection, chronological ordering and stable quantitative regime metrics.
- Added a 420-candle rolling replay stress test with an 80-decision cap and exact reconciliation between replay decision count and regime breakdown counters.
- Added a fail-closed integration test proving that absent M5 data, missing manual cost inputs and missing calendar data do not produce a directional signal when the optional execution filters are enabled.
- Re-audited existing QuantDataPipeline coverage for invalid OHLC, future timestamps, duplicate consolidation, data gaps, stale freshness, completed H4 aggregation and incomplete H4 buckets.
- Re-audited request reliability coverage for latest-request ordering, single-flight de-duplication, retryable/permanent failures and bounded backoff.
- Re-audited signal safety coverage for stale M5 suppression, H4/H1 macro alignment, M30/M15 confirmation, volatility expansion, entry extension, structural risk plans, regime filters, execution costs, news freshness and historical look-ahead protection.
- Added a final audit document describing architecture, checks, release compatibility and known limitations.
- Updated app version to Gold AI v0.8.8, version code 17. Application ID remains com.goldai.mobile; persistent signing configuration and existing local journal/execution profile storage are preserved.

Verification status:
- Stage 4.6 was merged to main as commit 372bcfd3f0f594214539399122309b94253be8f3. Pull-request run #140 and main-branch run #141 passed the complete unit-test, debug APK, signed release APK, persistent signing-key and full source ZIP packaging pipeline.
- Release identity: Gold AI v0.8.8, version code 17, application ID com.goldai.mobile, signed with the existing persistent release key. The main-branch artifacts are available from run #141.
- CI does not perform interactive testing on a physical Android device. Final on-device acceptance remains required for chart rendering, navigation, update installation and local data retention.
- Known limitations remain explicit: no 28-feature ML model artifact, no broker tick/bid-ask feed, no broker order execution and no guaranteed 24/7 Android background operation.


## Stage 4.7 — Economic-calendar feed reliability

Implemented in the Stage 4.7 candidate branch:
- Disabled HTTP response caching for the Forex Factory weekly calendar and added Cache-Control: no-cache, no-store, max-age=0 plus Pragma: no-cache request headers.
- Added in-flight request coalescing for concurrent calendar refreshes. Concurrent calls share one request; successful results are not cached for future refresh cycles.
- Added bounded retry handling for transient HTTP 408/425/429/5xx and transport failures. Permanent client errors and stale-cache responses are not retried.
- Rejects a response when its HTTP Age or Date header reports a cached response older than 30 minutes, and carries the upstream age into the saved freshness timestamp.
- Extracted deterministic USD event parsing for unit testing. Currency and impact labels are normalized, only High/Medium USD events in the supported time window are retained, duplicate event records are removed and events are chronologically sorted.
- Added a shared freshness policy: calendar snapshots are refreshed after 15 minutes, and snapshots older than 30 minutes (or future-dated/missing snapshots) are not considered fresh by the signal safety gate.
- Calendar refresh runs while the News screen is open or while the optional news filter is enabled. Re-entering News refreshes an overdue snapshot; the 15-minute refresh remains foreground-only and is not a background-service guarantee.
- News now shows the last successful refresh age, a FRESH/STALE state, an in-progress indicator and an explicit warning when a refresh fails while the previous successful snapshot is still displayed.
- While the optional news filter is enabled, the signal qualification engine is re-evaluated every 30 seconds using the current clock and last-successful calendar timestamp. If the snapshot ages past 30 minutes, the setup returns to WAIT even when a refresh attempt fails.
- Added parser tests for USD filtering, impact filtering, date-window boundaries, malformed dates, duplicate events, ordering and empty feeds. Added freshness tests for missing/future snapshots and 15/30-minute boundaries.
- Updated app version to Gold AI v0.8.9, version code 18. Application ID remains com.goldai.mobile; existing local journal and execution-profile stores and persistent release-signing configuration are preserved.

Verification status:
- Stage 4.7 remains a candidate until unit tests, debug APK, signed release APK and complete source ZIP packaging pass. Merge and release are not performed automatically.
- Physical-device checks remain necessary for News refresh status, stale warning visibility, calendar behaviour with the filter enabled/disabled, all six sections, local data retention and in-place update from v0.8.8.
- The app remains analysis-only and paper-research only. No broker execution, broker bid/ask feed, missing 28-feature ML model or guaranteed 24/7 background operation is added.

## Not yet implemented
- The original 28-feature quant-vector/model layer referenced in earlier project requirements; no corresponding source module or model artifact is present in the connected repository's main branch.
- Persistent cloud sync.
- Reliable 24/7 background updates; Android background execution is subject to OS battery/network restrictions.
- Broker integration or order execution.


## Stage 4.11 — Device audit and release verification (v0.9.3 candidate)

Implemented in the Stage 4.11 candidate branch:
- Separated the last successful Forex Factory calendar timestamp used by the News screen from the operational timestamp passed to signal qualification.
- On a calendar refresh failure, the operational timestamp is cleared so an enabled news filter continues to hold directional setups at WAIT. The last successful timestamp and previously fetched events remain available for truthful FRESH/STALE age display and a refresh-failure warning.
- Updated app version to Gold AI v0.9.3, versionCode 22, release stage Stage 4.11. Application ID remains com.goldai.mobile.
- Updated workflow and repository version metadata to match the candidate.

Static audit findings:
- The Stage 4.10 source and regression-test workflow completed successfully for v0.9.2 Build 21.
- Confirmed the package ID, local SharedPreferences journal key, and existing persistent release-signing configuration are unchanged in the inspected candidate source.
- Confirmed the workflow's regression-test, debug build, signed release build, and source ZIP packaging steps completed successfully for Build 21.
- Identified and corrected the News-screen mismatch where retained events could be labelled NO DATA / Not refreshed yet after a failed refresh.

Pending verification:
- Stage 4.11 candidate CI must pass before delivery.
- Physical Android acceptance is still required: install v0.9.3 over v0.9.2 without uninstalling; verify version/build display; open all six sections; test chart timeframe switching and refresh; verify News success/failure/stale states; save a paper journal record, close/reopen the app, and confirm journal and Stats persistence.
- If Android reports a signature or package conflict, do not uninstall or clear app data; capture the exact error for diagnosis.

Limitations retained:
- Public XAUS reference spot/OHLC feed is not Market4You broker bid/ask or tick-by-tick data.
- News and market refresh are foreground/app-active workflows; guaranteed 24/7 background operation is not claimed.
- Gold AI remains analysis-only and paper-research only; no broker order execution is enabled.
- This standalone Gold AI app is separate from Gold Quant AI.


## Stage 4.12 — Stability hardening (v0.9.4, Build 23)

- Serializes manual and scheduled News calendar refreshes with a coroutine mutex.
- Applies strict byte limits to public XAUUSD market-data and economic-calendar responses before UTF-8 decoding and JSON parsing; oversized error bodies are safely ignored while the HTTP status remains the reported failure.
- Adds deterministic response-size boundary and UTF-8 tests.
- Preserves `com.goldai.mobile`, the existing release-signing identity, local paper journal, analysis-only mode and no-broker-execution safeguards.
- Candidate CI on commit `3d4fab57aab90bd102ce618a9f9a87f1dc591b17` passed unit tests, debug APK, signed release APK and full source ZIP packaging. Stage 4.12 remains an open draft PR pending final integration/merge and device acceptance.

## Stage 4.13 — Performance optimization (v0.9.5, Build 24 candidate)

- Moves rolling historical replay into a dedicated Compose effect keyed only by the multi-timeframe candle snapshot, replay-relevant execution-cost settings and completed-M5 time bucket. The replay key deliberately excludes the news-filter toggle because historical replay disables historical news filtering when no timestamped archive exists.
- Removes replay execution from the multi-timeframe refresh coroutine and the general signal-analysis effect, preventing repeated replay work on spot quote updates and calendar refreshes.
- Memoizes Outlook's completed-candle window and derived recent-day context/range metrics until candles or the completed-M5 bucket change.
- Memoizes Live Chart price-action context and candle high/low extrema per candle snapshot.
- Adds deterministic tests for replay-key equality, candle changes, cost-profile changes, news-only profile changes and M5 completion boundaries.
- Preserves existing signal qualification rules, historical replay logic, all six screens, paper journal, package ID `com.goldai.mobile`, persistent release signing, in-place update compatibility, analysis-only mode and no broker order execution.

Verification status:
- GitHub Actions run #171 (`48985787472`) completed successfully on commit `37a7cb1166a0866331a90dd629974146e0165678`.
- Passed the complete regression test suite, debug APK build, signed release APK build, persistent signing-key preparation, APK signature verification, ZIP alignment, package/version metadata verification, debug/release artifact uploads and full source ZIP packaging.
- Physical-device acceptance is still required for chart responsiveness, navigation, News refresh, Stats and journal persistence, and in-place update from v0.9.4 Build 23.
- This stage does not add broker execution, broker tick/bid-ask data or guaranteed 24/7 background operation.


## Stage 4.14 — Paper journal integrity and recovery (v0.9.6, Build 25 candidate)

- Preserves the existing SharedPreferences name, `entries` key and JSON-array serialization for backward compatibility.
- Serializes local journal reads and read/modify/write mutations behind one repository lock.
- Validates IDs, timestamps, BUY/SELL side, supported timeframe, finite positive entry/stop/target values, directional stop/target geometry and OPEN/WIN/LOSS outcomes.
- Skips malformed individual rows, deterministically keeps the newest record for duplicate IDs and stores the original raw journal payload under a separate recovery key before repairing the readable journal.
- Leaves an entirely malformed JSON document untouched on load and retains a recovery copy; a later valid journal write can create a clean active journal without deleting that copy.
- Generates a non-colliding ID when a new paper record reuses an existing ID.
- Displays an in-app warning when a recovery copy is available.
- Adds deterministic codec and validation tests for legacy JSON compatibility, malformed documents, invalid rows, duplicate IDs and invalid trade geometry.
- Candidate identity: Gold AI v0.9.6, versionCode 25, Stage 4.14, package `com.goldai.mobile`.
- The stage remains a candidate until CI and the later comprehensive physical-device audit pass. No broker execution, live orders or changes to Gold Quant AI are included.


## Stage 4.15 — Paper journal backup and restore (v0.9.7, Build 26 candidate)

- Adds Android Storage Access Framework Save As and Open Document flows; no broad storage permission is requested.
- Exports a versioned JSON envelope with Gold AI format ID, schema version, app/package identity, export timestamp, record count and paper-journal entries.
- Imports the versioned envelope and the earlier raw JSON-array journal format.
- Enforces a 2 MB file limit, a 5,000-record limit, required backup metadata, record-count consistency and the existing JournalIntegrity validation rules.
- Rejects unsupported package/schema versions, malformed documents, invalid rows, duplicate IDs and changed/corrupted entry contents using a SHA-256 checksum.
- Merges rather than replaces: exact duplicate records are skipped, conflicting IDs are reassigned, existing journal rows remain untouched, and the merged result is persisted synchronously before success is reported.
- Adds tests for versioned backup round-trip, legacy JSON-array compatibility, unsupported metadata, malformed rows, duplicate records, conflicting IDs and maximum record count.
- Candidate identity: Gold AI v0.9.7, versionCode 26, Stage 4.15, package `com.goldai.mobile`.
- Analysis/paper-only safeguards and the later comprehensive physical-device audit requirement remain unchanged.
