# Gold AI

Android-first XAUUSD market-analysis and paper-research app.

- App name: **Gold AI**
- Package: `com.goldai.mobile`
- Baseline v0.12.5 Build 54. Stage 4.30 PARTIAL • v0.12.6 / versionCode 55 / Build 55. [Signed candidate](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/artifacts/16811027676) passed 360 Kotlin tests. [QA replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50202572030) passed all three emulator suites. [Feed QA](https://github.com/kymmmylia/Gold-AI/actions/runs/50202564640/artifacts/17183688873) passed 62 Python tests. XAUS revised an earlier row's high and close and still returned off-grid M5 tails. Biquote recovered recent continuity in QA only. Keep WAIT and hold Stage 4.31. [Audit](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md)
- Android: API 26+
- Stack: Kotlin, Jetpack Compose, GitHub Actions

## Project continuity and GPT handover

The canonical living project records are maintained in this repository and must be read before every stage or when continuing from another GPT account:

- [Upgrade progress](docs/UPGRADE_PROGRESS.md) — chronological implementation and verification history.
- [Living stage checklist](docs/STAGE_CHECKLIST.md) — current stage status, roadmap, QA and deployment checklist.
- [Master GPT handover](docs/GPT_HANDOVER.md) — project boundaries, architecture decisions, known gaps and copy/paste continuation prompt.
- [SignalR transport decision](docs/STAGE_4_30_SIGNALR_TRANSPORT_DECISION.md) — feasibility and proposed downstream push architecture; no backend or provider switch is implemented.
- [XAUS provider clarification request](docs/XAUS_PROVIDER_CLARIFICATION_REQUEST.md) — draft questions about candle timestamps, freshness, session calendar and streaming availability.

At every stage, update all three documents plus this README and the relevant stage audit before marking work complete. For every new signed APK, regenerate the Word checklist, full-source ZIP and All-in-One ZIP with the latest handover documents, build information and verified SHA-256 checksums.

## Current candidate — Stage 4.30 M5 Feed Timestamp Integrity (v0.12.6, Build 55)

- Automatically records only fresh, qualified BUY/SELL decisions from Gold AI's existing M5 signal engine. WAIT, stale, conflicting or structurally invalid decisions are not captured.
- Each M5 decision candle can create at most one record, preventing repeated refreshes or a same-candle direction flip from inflating the history.
- Signal history is persisted locally in a dedicated store, separate from the user's manually created Trade Journal. Existing journal records, backup format and manual Mark Win / Mark Loss workflow remain unchanged.
- Outcomes are evaluated only from subsequent completed M5 public-reference candles, using the existing conservative historical outcome resolver and a 12-bar observation horizon.
- Outcomes are labelled WIN, LOSS, EXPIRED, AMBIGUOUS or DATA_GAP. Same-candle stop/target touches, conflicting duplicates, flagged anomalies and short missing intervals are excluded from win/loss counts.
- A descriptive hit rate is withheld until at least 30 resolved WIN/LOSS records exist. This is historical reference-candle analysis, not a win probability, broker fill, executed trade or forecast.
- The optional Stage 4.28 background monitor also updates pending outcomes when the user has opted in and fresh, consistent market evidence is available. Android may defer scheduled checks; continuous monitoring is not guaranteed.
- Retains analysis/paper-research only. No broker order execution, no changes to signal scoring thresholds, no Gold Quant AI imports, and no claim of equivalence to the missing separate 28-feature model.
- Stage 4.30 Build 55 remains v0.12.6 / versionCode 55. PR CI [49310485840](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840) passed 345 Kotlin tests, signed package/certificate/zipalign checks, Build 54-to-55 install-over and all three emulator suites (monitor, navigation and Live Chart) after an isolated monitor retry. The emulator showed an off-grid M5 timestamp, correctly displayed UNVERIFIED and retained WAIT. Build 55 remains a QA candidate, not a production-approved feed release; actual-phone acceptance remains pending.

## Historical baseline — Stage 4.23 Advanced Multi-Timeframe Signal Validation (v0.11.8, Build 47)

- Adds an explicit five-timeframe hierarchy: H4/H1 macro context, M30/M15 confirmation, and M5 setup; M1 remains optional and cannot repair or overrule a core conflict.
- Requires both H4 and H1 to share the same directional macro bias, both M30 and M15 to confirm that bias, and the M5 setup direction to agree before the hierarchy can publish an actionable BUY/SELL bias.
- Detects and blocks H4/H1 macro splits, M30/M15 confirmation splits, macro-versus-confirmation opposition, M5 countertrend setup, internal structure-versus-composite direction mismatch and the existing weighted divergence conflict.
- Conflicts are authoritative only when all five core timeframes contain recent, completed and validated candles. Partial, delayed or stale data remains unavailable/non-actionable and never becomes confirmed alignment.
- Preserves the existing 65% weighted MTF agreement threshold, 75/100 qualification threshold, component score weights, direction logic, price-action calculations, risk-plan validation and existing data-integrity protections. The new hierarchy adds a conservative confirmation gate; it does not lower existing thresholds.
- Live decisions and historical replay continue to use the same point-in-time MTF and signal evaluation path. Replay truncates each timeframe at the decision timestamp; future candles are used only to label outcomes.
- Adds regression tests for bullish/bearish full alignment, macro split, confirmation split, M5 countertrend, optional M1 non-override, partial/delayed context, and live/replay WAIT parity.
- Updates the Signals MTF dashboard with macro, confirmation and setup layer states, core readiness, conflict labels and a clear aligned/unconfirmed/conflicted status.
- Includes the approved six-screen premium charcoal, metallic-gold and electric-teal UI candidate.
- Preserves package identity `com.goldai.mobile`, persistent release signing identity, journal format, backup/restore, calculators, news and existing app sections. Analysis/paper-research only; broker order execution remains disabled.
- This Gold AI repository does not contain the separate Gold Quant AI 28-feature engine. No code or model from Gold Quant AI is imported or merged into this standalone app.
- Version 0.11.8 / versionCode 47. Full regression suite, debug/release APK builds, zipalign, package/version checks, persistent signing-certificate continuity and All-in-One/full-source ZIP generation passed in CI run 449. Physical-device acceptance remains pending.

## Included Premium UI Visual Rebuild (v0.11.7, Build 46)

- Rebuilds the complete standalone Gold AI visual experience across Outlook, Signals, Live Chart, Tools, Stats and News using a consistent premium charcoal, metallic-gold and electric-teal design system.
- Replaces the clipped horizontal pill navigation with six equal-width icon navigation items and a persistent bottom dock.
- Refreshes the full-width Gold AI brand/quote header, XAUUSD market hero, metric tiles, section hierarchy, cards, typography and gold primary actions.
- Outlook uses the actual public spot quote and validated completed M5 candles for its market range and sparkline; quote and OHLC freshness remain distinct.
- Signals presents the qualified BUY/SELL/WAIT decision, rule-evidence score, MTF context and validated entry/invalidation/target details while retaining the existing guardrails and scoring evidence. The score is not win probability.
- Live Chart continues to render provider OHLC candles and only displays FVG/order-block overlays when the existing freshness/anomaly trust rules allow them.
- Tools retains all calculators, local paper journal, backup/restore, execution-cost profile and feed diagnostics.
- Stats charts and KPIs are derived only from the user's actual locally saved journal entries. No sample trades, invented win rate, placeholder outcomes or promotional performance numbers are added.
- News retains the live public Forex Factory weekly calendar, event impact labels and freshness/error disclosures.
- Preserves package identity `com.goldai.mobile`, existing release signing identity, market-data providers, strategy thresholds, quant/price-action engines, MTF qualification, risk validation, journal storage format and analysis-only mode. Broker execution remains disabled.
- Version 0.11.7 / versionCode 46. Automated regression tests, debug/release APK builds, signing/package checks and All-in-One ZIP generation are required before delivery. Physical-device acceptance remains pending installation and review of all six screens.

## Previous candidate — Stage 4.22 (v0.11.5, Build 44)

- Adds a recent-window candle integrity check for each timeframe. The trailing six completed-candle intervals are reviewed for short missing-bar gaps; older historical gaps remain visible in diagnostics but do not block an otherwise clean current setup.
- Distinguishes identical duplicate timestamps from conflicting duplicate OHLC records. A duplicate is considered conflicting only when open, high, low or close differs; volume-only differences do not create a conflict.
- Carries feed-integrity evidence into every multi-timeframe row. A recent gap or conflicting duplicate in any required H4/H1/M30/M15/M5 feed prevents that row from becoming ready and keeps the actionable multi-timeframe bias neutral.
- Adds explicit feed-health statuses and messages for recent gaps, conflicting duplicate OHLC records and combined integrity faults.
- Carries recent gap and conflicting-duplicate integrity faults from hourly source candles into derived H4 quality, so a problem cannot be hidden by four-hour aggregation.
- Adds regression tests for recent versus historical gaps, identical versus conflicting duplicates, forming-candle duplicate handling, MTF fail-closed behaviour and final signal WAIT behaviour.
- Does not fabricate, interpolate or backfill synthetic candles. The existing bounded HTTP retries, single-flight request coordination, latest-request gate and session-aware circuit-breaker recovery remain in place; a clean provider snapshot is required to clear a recent integrity fault.
- Preserves the existing spot/OHLC consistency check, BUY/SELL/WAIT logic, score weights, 65% MTF agreement, 75/100 qualification threshold, structural risk validation, six screens, journal, package identity, persistent signing identity and analysis-only mode. Broker execution remains disabled.
- Device-side network interruption, feed-gap recovery and screen responsiveness checks remain pending installation testing.

## Current candidate — Stage 4.21 (v0.11.4, Build 43)

- Reuses each timeframe's already validated, chronological, completed OHLC series when calculating market structure and FVG/order-block zones. Raw-input public entry points still perform full validation; only explicitly named internal validated-input paths skip it.
- Reuses the M5 completed series for market structure, zones and regime classification during final signal qualification, avoiding repeat OHLC validation and sorting.
- Carries each timeframe's latest completed-candle anomaly review alongside the MTF row. Canonical point-in-time qualification reuses this evidence rather than preparing and anomaly-scanning all five core feeds again. Manually constructed or legacy snapshots retain the previous full-scan fallback.
- Adds ordered-input anomaly helpers so QuantDataPipeline does not re-sort the same already ordered candle list for range and close-jump anomaly checks. Public unsorted-input methods retain their sorting behaviour.
- Removes temporary left/right list allocations from confirmed-pivot scanning. Strict pivot comparison rules, confirmation delay and event ordering remain unchanged.
- Adds deterministic parity tests comparing raw-input engine results with the new validated-input fast paths, ordered anomaly results, forming-bar anomaly propagation and the safe legacy fallback.
- Preserves BUY/SELL/WAIT strategy, component weights, 65% MTF agreement and 75/100 qualification thresholds, freshness/anomaly gates, structural risk validation, six main screens, journal, package ID, persistent signing identity and analysis-only/no-broker-execution safeguards.
- No signal thresholds, direction rules, entry/stop/target calculations or paper-only restrictions are changed. Physical-device performance and responsiveness checks remain pending installation testing.

## Current candidate — Stage 4.20.4 (v0.11.3, Build 42)

- Completes the source/configuration audit of the Android application and the Stage 4.20.3 feed-recovery dashboard.
- Corrects the recovery-history label so an ordinary successful refresh is shown as SUCCESS rather than incorrectly implying a previous failure was recovered.
- Clarifies the per-feed success counter as successful refreshes.
- Retains the bounded current-session event history and the separation between provider failures, circuit-open rejections and lifecycle cancellations.
- Verifies the app identity, version increment, release signing continuity, HTTPS market-data transport, bounded response handling, request timeouts and retry limits.
- Rechecks signal fail-closed controls for spot freshness, completed-candle freshness, required H4/H1/M30/M15/M5 evidence, MTF conflict, decision consistency and risk-plan validation.
- Preserves existing BUY/SELL/WAIT strategy, scoring weights, 65% MTF agreement and 75/100 qualification thresholds, six main screens, journal, package ID, persistent release signing identity and analysis-only/no-broker-execution safeguards.
- Automated CI tests and signed build are required before release. Physical Android installation, screen responsiveness, foreground resume and network-recovery checks remain pending user-side testing.
- Important lifecycle scope: market polling intentionally runs only while the Activity is STARTED/foregrounded. It pauses when the app is backgrounded or closed; this release does not promise 24/7 background monitoring.

## Previous candidate — Stage 4.20.2 (v0.11.1, Build 40)

- Corrects multi-timeframe polling cadence to use the most urgent freshness state across all six coordinated feeds (H4/H1/M30/M15/M5/M1). A recent M5 candle can no longer mask stale or missing H4/H1/M30/M15/M1 data; missing/stale feeds use the urgent cadence, delayed feeds use the delayed cadence, and estimated maintenance/weekend backoff remains intact.
- Makes automatic recovery scheduling aware of each feed's circuit-breaker cooldown. The next polling wake is aligned to the earliest eligible recovery probe, bounded by the normal freshness cadence, instead of waiting for a long fixed interval after a circuit opens.
- Exposes read-only per-feed circuit snapshots for the scheduler, including whether a half-open probe is already in flight. This adds no network request.
- Makes circuit-breaker cancellation safe. A lifecycle/coroutine cancellation releases a half-open probe without incrementing provider failure counts or extending the cooldown; a later foreground refresh can retry.
- Preserves successful cached candles as historical context during partial feed failures. Existing freshness, anomaly, MTF-confluence and live-signal integrity gates remain responsible for preventing stale or unreliable evidence from producing a directional signal.
- Adds regression tests for all-six-feed cadence, missing/stale/delayed higher-timeframe priority, weekend cadence, earliest-circuit wake scheduling, concurrent half-open probes, and cancellation during closed/half-open circuit operations.
- Updates the public-feed User-Agent to GoldAI-Android/0.11.1.
- Preserves existing BUY/SELL/WAIT strategy, scoring weights, 65% MTF agreement and 75/100 qualification thresholds, six screens, journal, package ID, persistent release signing identity and analysis-only/no-broker-execution safeguards.
- Physical Android device audit remains postponed until requested.

## Previous candidate — Stage 4.20.1 (v0.11.0, Build 39)

- Adds lifecycle-aware foreground polling. Public spot, OHLC, calendar and periodic signal-revalidation loops pause when the app Activity enters STOPPED/background state and resume only while the app is STARTED/visible.
- On foreground resume, refreshes the spot quote and all six coordinated timeframe feeds immediately in parallel; the existing single-flight request coordination and latest-generation guards remain active.
- Runs an immediate signal-age and live-integrity check on foreground entry before waiting for the next five-second check. A stale or inconsistent directional snapshot is invalidated through the existing fail-closed path.
- Cancels lifecycle-bound polling jobs when the Activity stops; manual UI actions retain their existing behavior, while request-generation checks prevent older responses from overwriting newer data.
- Keeps historical replay and periodic news-filter reevaluation off the background polling path to reduce unnecessary CPU and network use.
- Does not add a foreground service, background worker, 24/7 operation guarantee or broker execution. Gold AI remains a foreground analysis/paper-research app.
- Preserves existing BUY/SELL/WAIT strategy, scoring weights, 65% MTF agreement and 75/100 qualification thresholds, six screens, journal, package ID, persistent release signing identity and user data.
- Adds lifecycle policy regression coverage and a complete all-in-one release ZIP containing signed APK, debug APK, full source ZIP, build information and SHA-256 checksums.
- Physical Android device audit remains postponed until requested.

## Previous candidate — Stage 4.19.5 (v0.10.9, Build 38)

- Adds a runtime live-signal integrity policy that revalidates an already-qualified BUY/SELL decision between provider refreshes; it does not create signals, change scoring or alter strategy thresholds.
- The five-second monitor now checks the public spot quote age/status, H4/H1/M30/M15/M5 feed-quality snapshots, completed-candle freshness, latest-candle anomaly flags, multi-timeframe readiness/conflict, candidate/bias consistency and independent risk-plan validity.
- Requires the latest validated completed M5 timestamp to match the M5 candle used by the currently displayed signal. A mismatch, missing feed evidence, stale quote, delayed/stale core timeframe or anomaly immediately withdraws directional status and clears entry/SL/TP/R:R through the existing fail-closed invalidation path.
- WAIT remains WAIT and is not treated as an integrity failure. A later successful provider refresh can be evaluated through the existing canonical point-in-time signal path.
- Adds regression tests for valid live evidence, missing/stale/unverified spot quote, invalid spot price, missing core timeframe, delayed higher timeframe, latest candle anomaly, M5 timestamp mismatch, MTF conflict/bias mismatch, invalid risk plan and WAIT behaviour.
- Updates the public-feed User-Agent to GoldAI-Android/0.10.9.
- Preserves the existing BUY/SELL/WAIT strategy, score weights, 65% MTF agreement and 75/100 qualification thresholds, structure/regime rules, execution/news filters, six screens, journal, package ID, release signing identity and analysis-only/no-broker-execution safeguards.

## Previous candidate — Stage 4.19.4 (v0.10.8, Build 37)

- Adds an independent structural risk-plan validator for BUY, SELL and WAIT snapshots.
- Verifies finite positive entry, stop-loss, take-profit and reported R:R values; enforces side-correct price ordering and a minimum 0.05 USD/oz stop distance.
- Recalculates reward/risk from the actual prices, requires at least 1.5:1 and rejects a reported R:R that differs from the independently calculated ratio beyond a small rounding tolerance.
- Gates signal qualification, execution-cost analysis and publication of directional risk levels on the validated plan. Invalid or incomplete plans remain WAIT.
- Reuses the same validation policy in decision consistency and Signals diagnostics, with explicit reasons for missing, malformed, misordered or mismatched risk plans.
- Adds regression tests for valid BUY/SELL geometry, wrong-side stops/targets, insufficient R:R, reported-ratio mismatch, incomplete data, non-finite/non-positive values, too-small stops and WAIT risk-level leakage.
- Preserves the existing score weights, 65% MTF agreement and 75/100 qualification thresholds, structure and regime rules, execution/news filters, six screens, journal, package identity, release signing identity and analysis-only/no-broker-execution safeguards.

## Previous candidate — Stage 4.19.3 (v0.10.7, Build 36)

- Separates raw weighted multi-timeframe context from actionable bias. A directional bias becomes actionable only when all five required core timeframes are ready, have RECENT completed candles and show no authoritative bullish/bearish conflict.
- Makes conflict authoritative only when the full H4/H1/M30/M15/M5 core set is recent. Partial or delayed data is reported as incomplete/delayed context rather than a confirmed conflict.
- Uses actionable MTF bias, not raw weighted context, when creating a BUY/SELL candidate. Incomplete, delayed or conflicting core context produces no directional candidate and retains WAIT.
- Adds one shared decision-consistency policy for the dashboard, Signals card and decision trace. A mismatched final side, candidate, actionable MTF bias or WAIT-with-risk-levels is safely displayed as WAIT and reported as BLOCKED.
- Replaces the Outlook screen's hardcoded WAIT with the actual validated final decision from the same signal snapshot used by the Signals screen.
- Shows a passing score with a final WAIT as REVIEW, explaining that a rule score alone does not qualify a trade. WAIT cannot display entry, stop-loss, take-profit or R:R levels.
- Adds regression coverage for conflict-free actionable bias, partial/delayed core data, conflict suppression, opposite-side mismatch, WAIT score interpretation and stale risk-level publication.
- Preserves raw weighted context for research, existing score weights, 65% agreement and 75/100 qualification thresholds, market-structure and risk-planning rules, six screens, journal, package ID, release signing identity and analysis-only/no-broker-execution safeguards.

## Previous candidate — Stage 4.19.2 (v0.10.6, Build 35)


- Changes candle freshness to use the latest completed candle rather than allowing a recent still-forming provider bar to mask stale completed market data.
- Retains the provider's latest raw candle timestamp separately from the latest completed-candle timestamp, so a forming bar can become the latest completed bar as time advances without requiring an incorrect freshness reset.
- Updates freshness and candle-age diagnostics to advance from the latest completed bar; snapshots containing only a forming bar report NO DATA for completed-bar analysis.
- Routes multi-timeframe readiness, M5 signal scoring, feed-health diagnostics and chart/data-quality freshness through the completed-candle age calculation.
- A recent forming candle cannot make a stale H4/H1/M30/M15/M5 core timeframe ready or permit a directional signal from stale completed M5 candles.
- When a previously qualified signal expires, the app now clears its candidate direction, score contributions and entry/SL/TP levels; the decision trace no longer presents old directional evidence as current.
- Adds regression tests for forming-only snapshots, forming-bar masking of stale completed bars, MTF readiness, M5 signal suppression and expired-signal evidence clearing.
- Preserves the existing freshness thresholds, BUY/SELL/WAIT scoring weights, qualification thresholds, structure rules, risk planning, execution-cost/news filters, six screens, paper journal, package identity, release signing identity and analysis-only/no-broker-execution safeguards.
- This stage changes how completed-bar freshness is measured and displayed; it does not change trading strategy thresholds or claim that the public feed is executable broker pricing.

## Previous candidate — Stage 4.19.1 (v0.10.5, Build 34)

- Adds one canonical point-in-time signal evaluator that calculates multi-timeframe confluence and final qualification from the same candle map and the same explicit decision timestamp.
- Routes live chart refresh, coordinated multi-timeframe refresh, state-change reevaluation and periodic news-filter reevaluation through that shared evaluator. Periodic reevaluation no longer reuses an older confluence snapshot.
- Routes every historical replay decision through the same evaluator at its historical decision timestamp. Historical news blackout remains disabled because a timestamped historical economic-calendar archive is not available.
- Rebuilds H1 source-anomaly evidence and close-jump baseline counts from completed H1 source candles. A still-forming H1 bar cannot create a live-only source anomaly block that historical replay would exclude.
- Adds regression coverage for single-timestamp evaluation, changing timeframe freshness, live/replay calculation parity with live-only news filtering disabled, and exclusion of incomplete H1 source anomalies.
- Preserves existing BUY/SELL/WAIT score weights, qualification thresholds, market-structure and risk-planning rules, execution-cost model, news-filter behaviour, six screens, paper journal, package identity, release signing identity and analysis-only/no-broker-execution safeguards.
- This substage standardizes the decision path; live-only quote consistency and provider quality evidence remain additional live safety inputs and are not represented as historical data.

## Previous candidate — Stage 4.18.4 (v0.10.4, Build 33)

- Adds a final signal-protection gate for suspected H1 source-candle anomalies inside the latest completed H4 candle.
- Uses the exact H1 source anomaly evidence retained by the H4 provider snapshot when it matches the current H4 candle; historical evaluation rebuilds the evidence from time-truncated H1 candles.
- Forces the final decision to WAIT and withholds entry/SL/TP when an H1 source anomaly is contained in the latest completed H4 bucket, even when later H1 candles are clean and the aggregated H4 range does not cross the H4 anomaly threshold.
- Ignores older H1 source anomalies outside the latest completed H4 bucket, avoiding indefinite blocking from historical review records.
- Adds an explicit H1 source-anomaly PASS/BLOCKED/REVIEW/UNAVAILABLE check to the Signals qualification diagnostics; limited close-jump samples are shown as REVIEW while range checks remain active.
- Preserves anomaly thresholds, existing score weights and qualification thresholds, multi-timeframe logic, six screens, paper journal, package/signing identity and analysis-only/no-broker-execution safeguards.
- Anomaly flags remain conservative review triggers, not proof of provider error or a guaranteed trading outcome.

## Previous candidate — Stage 4.18.3 (v0.10.3, Build 32)

- Adds M5 historical replay input-quality counters for received, rejected, duplicate and potential missing intervals.
- Excludes replay outcomes as DATA GAP when invalid OHLC, duplicate/out-of-order timestamps or short missing M5 intervals interrupt the forward outcome window.
- Excludes DATA GAP cases from wins, losses, resolved-trade counts and historical hit-rate calculations; displays the counts overall and by market regime.
- Preserves outcomes already resolved before a later gap and preserves existing BUY/SELL/WAIT rules, package/signing identity and analysis-only safeguards.

## Previous candidate — Stage 4.18.2 (v0.10.2, Build 31)

- Adds session-aware polling for the public spot and OHLC feeds: slower during estimated daily maintenance and weekend closure, faster when a session may be open and OHLC data is stale or missing.
- Scales bounded transient retry delays and per-feed circuit cooldowns by the estimated gold-market session.
- Keeps the economic calendar independent of gold-market session hours and retains its existing refresh/circuit policy.
- Shows the current estimated spot/OHLC recovery cadence in Data Quality.
- Live Feed Integrity distinguishes stale data during expected maintenance/weekend windows from possible provider delays during a session that may be open.
- Preserves Stage 4.16 circuit isolation, Stage 4.18.1 anomaly evidence, existing BUY/SELL/WAIT rules, the six screens, paper journal, package/signing identity and analysis-only/no-broker-execution safeguards.
- Session hours remain approximate UTC context, not provider/broker confirmation. Foreground refresh only; no 24/7 background guarantee is added.

## Previous candidate — Stage 4.18.1.1 (v0.10.1, Build 30)

- Always displays an ANOMALY EVIDENCE status in Data Quality, even when no bars are flagged.
- When no anomalies are detected, explicitly reports that no candles crossed the configured thresholds, the number of analysis/source bars checked, the 20-bar range baseline and contiguous close-jump sample requirement.
- When anomalies exist, continues to display the latest five records with original OHLC values, timestamp, baseline, trigger threshold and severity.
- Clarifies that zero flags do not certify every provider value; they mean only that no checked bar crossed the configured review thresholds.
- Preserves Stage 4.18.1 anomaly detection, original OHLC bars, signal thresholds, paper journal, package identity and analysis-only safeguards.

## Previous candidate — Stage 4.18.1 (v0.10.0, Build 29)

- Adds an inspectable anomaly evidence list to Data Quality: timeframe, local timestamp, original OHLC values, observed move/range, baseline median, trigger threshold, sample count and severity.
- Retains all detected analysis-window anomaly records instead of exposing only a total count and latest flag.
- Keeps H1 source-candle anomaly evidence separate when H1 candles are aggregated into H4 analysis bars.
- Calculates close-jump baselines from contiguous candle pairs only, so session/data gaps do not inflate the reference movement; requires at least five contiguous samples and reports when the baseline is insufficient.
- Preserves original OHLC records, existing anomaly thresholds, BUY/SELL/WAIT qualification thresholds, the six screens, local journal, persistent release signing and analysis-only/no-broker-execution safeguards.
- This substage improves anomaly evidence and review. Stage 4.18.4 subsequently consumes the retained H1 source-anomaly records in the final signal gate.

## Previous candidate — Stage 4.17 (v0.9.9, Build 28)

- Adds a deterministic signal-decision trace for the Signals screen using the existing qualified-signal and multi-timeframe snapshots; it does not change BUY/SELL/WAIT qualification logic or scoring thresholds.
- Shows the final decision, directional candidate, existing rule-based score, primary decision reason, structured qualification checks, per-timeframe direction/structure/freshness/candle-count/event/zone/sweep evidence, scoring component contributions and decision-candle timestamp.
- Explicitly identifies blocked, review, informational and unavailable checks; disabled optional cost/news filters are labelled informational rather than passed or failed.
- Reuses the existing 65% multi-timeframe agreement and 75/100 score thresholds from the signal engine; thresholds are exposed internally for diagnostics without changing their values.
- Preserves the existing six screens, public XAUS / Forex Factory providers, freshness gates, WAIT-on-unverified safeguards, local journal, package identity, persistent release signing and analysis-only/no-broker-execution architecture.

## Previous candidate — Stage 4.16 (v0.9.8, Build 27)

- Adds a per-feed circuit breaker for public spot, each candle timeframe and the economic calendar.
- Opens a feed circuit after three consecutive failed refresh cycles, after each cycle has already exhausted the existing bounded transient retry policy. Empty or fully invalid candle snapshots count as failed cycles. Circuit state is in-memory for the current app process and resets after process restart.
- Applies progressive 90-second, 180-second and maximum 300-second cooldowns; only one half-open recovery probe is permitted at a time.
- Successful recovery resets the affected feed circuit; spot, candle and calendar failures are isolated from each other.
- Surfaces a clear recovery/cooldown explanation in the existing Live Feed Integrity card when the selected chart or multi-timeframe feed is paused.
- Adds deterministic tests for thresholds, cooldown progression, half-open single-probe behavior, key isolation and successful reset.
- Preserves public XAUS / Forex Factory providers, freshness gates, WAIT-on-unverified safeguards, all six screens, local journal, package identity, persistent release signing and paper-only/no-broker-execution architecture.

## Previous candidate — Stage 4.15 (v0.9.7, Build 26)

- Adds Android system Save As and file-picker workflows for portable JSON paper-journal backups without broad storage permission.
- Exports a versioned Gold AI journal backup containing app/package identity, schema version, export timestamp, record count, validated paper-trade records and a SHA-256 integrity checksum.
- Imports both the versioned backup format and the earlier raw journal JSON-array format.
- Rejects unsupported app/package or schema versions, oversized files, invalid rows, duplicate IDs, mismatched counts and changed/corrupted backup contents using a SHA-256 checksum.
- Merges imported records into the existing journal; existing records are never deleted. Exact duplicate records are skipped and conflicting IDs are reassigned safely.
- Adds regression tests for versioned export/import, legacy-array import, invalid metadata, malformed records, duplicate detection and ID-collision handling.
- Preserves Gold AI package identity, persistent release signing, local journal storage, all six screens and analysis-only / no-broker-execution safeguards. Physical-device acceptance remains deferred to the later comprehensive audit.

## Previous candidate — Stage 4.14 (v0.9.6, Build 25)

- Hardens the existing local paper journal without changing its SharedPreferences file/key or JSON-array storage format.
- Serializes journal read/modify/write operations to prevent overlapping add/outcome actions from overwriting each other.
- Validates BUY/SELL direction, supported timeframe, positive finite prices, stop/target geometry, timestamps and outcome values before accepting records.
- Repairs individually invalid or duplicate records while retaining the original serialized payload in a recovery key; a malformed whole document is preserved rather than silently replaced on load.
- Assigns a new unique ID if a newly added paper record collides with an existing journal ID.
- Shows a warning in the Trade Journal when an original recovery copy is retained.
- Preserves the six primary screens, package ID, persistent signing identity, in-place update compatibility, analysis-only mode and disabled broker execution.
- Automated regression tests cover legacy-format round trips, malformed payloads, invalid rows, duplicate IDs and trade validation. Physical-device acceptance remains scheduled for the later comprehensive audit.

## Previous baseline — Stage 4.13 (v0.9.5, Build 24)

- Runs rolling historical replay only when the validated multi-timeframe candle snapshot, relevant manual cost inputs or completed-M5 time bucket changes. Spot-quote refreshes, calendar refreshes and news-filter-only changes no longer trigger replay.
- Removes duplicate replay work from the multi-timeframe refresh and general signal-analysis effect.
- Memoizes Outlook's completed-M5 window, recent-day aggregation, raw price-action summary and range metrics until the candle snapshot or completed-M5 bucket changes.
- Memoizes Live Chart price-action context and candle high/low values for each selected candle snapshot.
- Adds deterministic tests for replay invalidation: candle updates, cost-profile changes and M5 completion boundaries; news-only profile changes do not invalidate replay.
- Preserves the standalone package, local paper journal, persistent release-signing identity, analysis-only mode and no-broker-execution safeguard.
- GitHub Actions run #171 passed the regression suite, debug APK, signed release APK, persistent signing-key preparation, APK signature verification, ZIP alignment, package/version metadata verification and complete source ZIP packaging. Physical-device acceptance remains pending.

## Previous baseline — Stage 4.12 (v0.9.4, Build 23)

- Serializes News calendar refreshes so overlapping manual and scheduled refreshes cannot race to overwrite a newer result or incorrectly clear the loading state.
- Bounds public market-data and economic-calendar response bodies before decoding/parsing, preventing unexpectedly large feed payloads from consuming unbounded memory.
- Updates public-feed client identification to Gold AI v0.9.4.
- Adds deterministic tests for response-size boundaries and preserves existing retry, freshness, market-integrity and signal-qualification safeguards.
- Retains the standalone package, local paper journal, persistent release-signing identity, analysis-only mode and no-broker-execution safeguard.

## Previous baseline — Stage 4.11 (v0.9.3, Build 22)

- Fixes News-screen refresh diagnostics: the last successful calendar timestamp remains visible after a failed refresh, while the separate signal-gate timestamp is still invalidated so an enabled news filter continues to fail closed.
- Retains Gold AI as a standalone app (`com.goldai.mobile`), preserving the existing local journal and analysis-only / no-broker-execution design.
- Automated CI and physical-device acceptance are required before this candidate is considered a final release.

## Stage 4.9 — Intelligent market validation (v0.9.1)

- Compare the fresh XAUS public spot endpoint with the latest completed M5 OHLC close using an adaptive tolerance based on recent candle ranges.
- Hold live directional signals at WAIT when the spot/M5 comparison is divergent, stale, anomalous, or not comparable during the estimated weekend/daily maintenance window.
- Explicitly distinguish a public quote being recent from the market session being estimated open. The schedule is approximate context, not broker/provider confirmation.
- Classify candle anomaly flags as REVIEW or HIGH PRIORITY while retaining original OHLC bars. Severity is a review priority, not proof of bad data.
- Use adaptive multi-timeframe refresh: faster retry during a stale possible-open session, slower polling during delayed data, and reduced polling during estimated market closure.
- Show the installed version, version code, build type, package ID and release stage in the header/footer and Tools > App Version.
- The spot and OHLC values are separate endpoints from the same XAUS public reference service; this is not independent multi-vendor consensus or a Market4You broker quote.
- Preserve the existing package ID, release signing configuration, analysis-only architecture, paper journal and no-broker-execution safeguard.

## Premium UI refresh — v0.7.0

- Reworked the six primary screens with a consistent premium charcoal, gold and teal visual system.
- Refined the Gold AI brand header, active navigation pills, gradient glass-style cards, spacing and typography.
- Outlook now has a larger XAUUSD price hero and clearer public-feed disclosure.
- Signals uses a WAIT-first qualified M5 price-action status card, transparent evidence scoring, structural risk planning and a separate historical replay diagnostic. It does not fabricate signals.
- Live Chart has a clearer chart header and FVG / order-block legend while retaining the live reference OHLC chart.
- Stats remains based only on actual local paper-journal outcomes.
- News adds an event-impact mix summary based on the actual calendar; it is explicitly not market sentiment.
- Tools keeps the six working calculators / journal / calendar entry points with improved tool tiles.
- Added a compact feature strip and preserved the existing application ID and signing configuration for in-place updates.

## Stage 3.4 — Multi-timeframe confluence

- Retrieves validated public OHLC candles for H4, H1, M30, M15, M5 and optional M1 in parallel. H4 is aggregated from H1 by the existing data pipeline.
- Requires completed, validated and recent/delayed data on H4, H1, M30, M15 and M5. M1 is optional entry refinement.
- Each timeframe contributes transparent weighted context from confirmed structure bias, raw OHLC trend, latest BOS/CHoCH event, active FVG/OB direction and latest liquidity-sweep context.
- Weights: H4 4.0, H1 3.0, M30 2.0, M15 2.0, M5 1.5 and M1 0.5. Missing/stale core timeframes are excluded from readiness; mixed directional evidence is flagged as conflict.
- Signals and Live Chart show per-timeframe role, structure/price-action context, active-zone counts, directional agreement and data readiness. Confluence is calculated off the UI thread and refreshed every 10 minutes or manually.
- Unit tests cover bullish/bearish alignment, mixed-timeframe conflicts, missing core data, optional M1, completed-candle filtering and deterministic timeframe order.
- Agreement is a weighted directional-context share, not confidence, win probability or a BUY/SELL signal. No lagging indicators or broker execution are introduced.

## Six main sections

1. **Outlook** — reference spot quote, 24-hour range derived from M5 candles, raw price-action context and market status.
2. **Signals** — completed-M5 price-action qualification with BUY/SELL/WAIT, transparent scoring, structural entry/SL/TP planning, historical replay diagnostics, candle-quality checks and actual journal records.
3. **Live Chart** — M1, M5, M15, M30, H1, H4 and D1 reference chart selectors; H4 is aggregated from hourly candles.
4. **Tools** — position sizing, risk, pip value, reward/risk and local paper-trade journal.
5. **Stats** — win rate, wins/losses, net pips and profit factor calculated only from user-recorded and manually closed journal entries.
6. **News** — USD high/medium-impact events from the public Forex Factory weekly JSON feed.

## Stage 3.1 — Quantitative data foundation

- Canonical M1, M5, M15, M30, H1, H4 and D1 timeframe definitions.
- Pure Kotlin OHLC validation, chronological sorting and duplicate-timestamp consolidation.
- Rejects invalid OHLC values, negative/non-finite volume and candle timestamps too far in the future.
- Reports recent/delayed/stale candle age, potential short data gaps, rejected records and minimum analysis history.
- H4 candles are aggregated only from four consecutive, completed H1 bars; partial and still-forming H4 buckets are excluded.
- Automated JUnit tests run in GitHub Actions before APK compilation.
- Responsive metric rows are constrained for narrow phone screens. Freshness labels describe candle timestamp age and are not a signal-freshness guarantee.
- This foundation does not generate trading signals and does not claim broker-grade tick data.

## Stage 3.2 — Market structure and liquidity

- Confirms swing highs and lows only after two completed candles to the right of each pivot; still-forming candles are excluded.
- Detects BOS, CHoCH and initial structure breaks only when a completed candle close crosses a previously confirmed swing level.
- Establishes an initial bullish/bearish bias from higher-high/higher-low or lower-high/lower-low sequences; subsequent bias changes require a confirmed opposing close-break.
- Maps external swing extremes and internal repeated swing-level clusters as buy-side (BSL) and sell-side (SSL) liquidity proxies. Cluster tolerance adapts to recent median candle range.
- Flags candidate liquidity sweeps when a wick trades beyond a confirmed level and the candle closes back through it.
- Shows the structure bias, latest confirmed event, swing levels, liquidity pools and latest sweep candidate in Signals and Live Chart.
- Unit tests cover pivot confirmation, incomplete-candle exclusion, BOS/CHoCH sequencing, wick sweeps, internal/external pools and insufficient history.
- This is deterministic OHLC price-action analysis, not order-book liquidity, a qualified BUY/SELL engine, or proof of predictive performance. Signal qualification remains disabled.

## Stage 3.3 — Displacement, fair value gaps and order blocks

- Detects completed-candle displacement using a 14-bar average true-range baseline. A candidate must have range >= 1.5x baseline ATR, body >= 0.8x ATR, body/range >= 0.65, and a directional close in the outer 20% of the candle range.
- Bullish and bearish FVG candidates use a three-candle non-overlap rule. The middle candle must pass the displacement test; the gap must be at least max($0.05, 0.05x baseline ATR).
- FVG zones are created only after the third candle has completed. Zone status is replayed using later completed candles: Fresh, Mitigated, Filled or Invalidated.
- Candidate order blocks are the body range of the last opposite-direction candle within the three candles before the displacement candle. An OB candidate is created only alongside a displacement-confirmed FVG. A completed close beyond the source candle's far wick invalidates the candidate.
- Signals and Live Chart show the latest FVG and OB candidates, recent displacement diagnostics and active-zone counts. The chart draws low-opacity FVG bands and thin OB outlines behind candles; it limits overlays to two active zones per type.
- Regression tests cover bullish/bearish FVGs, bullish/bearish order blocks, non-displacement rejection, third-candle completion, mitigation/fill/invalidation and deterministic identifiers.
- These are OHLC-derived price-action proxies. They do not reveal broker order-book liquidity, prove institutional orders, or create BUY/SELL signals.

## Stage 3.5 — Qualified price-action signals and historical validation

- Uses seven transparent evidence groups: multi-timeframe agreement (30 points), M5 structure (20), confirmed BOS/CHoCH (15), displacement (15), nearby active FVG/order block (10), recent supportive liquidity sweep (5), and raw OHLC direction (5).
- BUY/SELL requires recent validated core timeframes, no detected MTF conflict, at least 65% directional agreement, aligned M5 structure, a recent aligned BOS/CHoCH, recent aligned displacement, a valid structural stop, a score of at least 75/100 and planned reward/risk of at least 1:1.5.
- Entry is the latest completed M5 close. The stop is beyond the nearest confirmed opposing swing with a range-based buffer, and is rejected if its distance exceeds max($0.50, 8 × the average range of the preceding 20 completed M5 candles). The target uses a qualifying opposing liquidity pool or a 1.8R planning target.
- Historical replay uses a rolling out-of-sample segment, truncates every timeframe at each decision time, evaluates up to 36 sampled points and labels outcomes over the next 12 M5 candles. Same-candle stop/target touches are ambiguous; gap-through-stop is a loss. A win rate is withheld until at least 30 resolved outcomes exist.
- The score is rule-based evidence, not a probability of winning or machine-learning confidence. Historical replay is a separate descriptive diagnostic, not a forecast or a gate that guarantees the next setup.

## Stage 3.6 — Integrated audit and freshness safeguards

- Public quote age advances locally between network requests. The LIVE status changes to delayed/reference when the quote exceeds 90 seconds, including after a failed refresh.
- A qualified signal expires to WAIT and clears its entry/SL/TP when its M5 decision close is older than 10 minutes, missing, or ahead of the device clock. This matches the M5 candle-start freshness limit.
- Structural stop distance is capped relative to recent M5 range; excessively wide plans are rejected rather than displayed.
- Regression tests cover quote-age progression, stale/future signal expiry, incomplete MTF context and stop-distance boundaries.
- The app remains foreground-refresh only, public-feed analysis and paper research. It does not execute broker orders or claim tick-by-tick Market4You data.

## Data sources and limitations

- XAUS public API: `https://xaus.com/api/` — no API key required. Spot is indicative XAU/USD mid-market data, not broker bid/ask or a Market4You execution quote. Chart intervals can be proxy-based/delayed. Respect source caching and rate limits.
- Economic calendar: `https://nfs.faireconomy.media/ff_calendar_thisweek.json` — public weekly feed. Event times are converted to the device timezone. Confirm critical releases against official issuers; calendar schedules can change.
- The app refreshes in the foreground. Continuous background operation is not claimed.
- No fake prices, fabricated signals, sample win-rate figures or guaranteed profitability claims.

## Update-safe installation

The package name remains `com.goldai.mobile` and versionCode increases with each update. To allow Android to install future releases over the previous version, every release must use the same persistent signing key.

The GitHub Actions workflow builds a debug APK for testing and a signed release APK when these two repository Actions secrets are configured:

- `GOLD_AI_KEYSTORE_BASE64`
- `GOLD_AI_KEYSTORE_PASSWORD`

Add them under **Settings → Secrets and variables → Actions → New repository secret**. Do not commit the keystore or passwords to this public repository. Install the signed `Gold-AI-release-apk` artifact as the ongoing update channel. A previously installed debug build signed with a different key may require a one-time uninstall before the first signed release; future signed releases with this same key can update in place.

## Free build

Open **Actions → Gold AI Android APK**. A push to `main` starts a build automatically. Download:
- `Gold-AI-release-apk` (after signing secrets are configured)
- `Gold-AI-debug-apk` (testing only)
- `Gold-AI-full-source` (complete source ZIP)

All standard Android compilation is done with GitHub Actions; no laptop or paid build service is required.


## Development status

- Stage 3.1: quantitative candle-data foundation and diagnostics.
- Stage 3.2: confirmed swing structure, BOS/CHoCH, internal/external liquidity proxies and wick-sweep candidates.
- Stage 3.3: displacement-confirmed FVGs, body-based candidate order blocks, zone lifecycle and chart overlays.
- Stage 3.4: weighted H4/H1/M30/M15/M5 confluence with optional M1 refinement and conflict detection.
- Stage 3.5: completed-M5 qualified signals, transparent scoring, structural SL/TP planning and out-of-sample OHLC replay.
- Stage 3.6: quote/signal freshness safeguards, stop-distance rejection and regression tests. GitHub Actions run #107 passed the unit tests, debug APK, signed release APK and full source archive. Final on-device retest remains.
- The current repository does not expose the originally specified separate 28-feature quant-vector/model artifact. The current seven-group signal layer is not a replacement for that missing model; it must be supplied or located before claiming 28-feature functionality.

## Release verification

For each update, verify the latest GitHub Actions run. Install the `Gold-AI-release-apk` artifact only when the workflow confirms that the signed release build succeeded; the debug artifact is for testing and is not the update-safe release channel.


## Stage 4.4 — Execution-aware market validation

- Adds an optional, locally saved manual execution-cost profile. Spread and per-side slippage are entered in USD per troy ounce; estimated round-trip friction is spread + 2 × slippage.
- When enabled, a new directional signal must retain at least 1.50:1 estimated net reward/risk after the entered costs. Missing or invalid cost inputs hold the signal at WAIT.
- The public XAUS source supplies an indicative mid-price, not Market4You bid/ask or live spread. Gold AI does not invent or automatically claim broker costs; commission and lot-based charges are not included.
- Adds an optional high-impact USD calendar blackout 15 minutes before/after scheduled events. If enabled, a missing or older-than-30-minute calendar snapshot holds new directional signals at WAIT. The feed is refreshed every 15 minutes while the app is active.
- Signals shows an approximate UTC session label (Asia, London, London/New York overlap, New York or late/rollover). It is informational only and does not assert broker trading hours.
- Historical OHLC replay applies the configured manual spread/slippage gate when enabled. It does not replay news blackouts because a timestamped historical calendar archive is not available.
- Existing six screens, local journal, app ID, persistent signing configuration and analysis-only/no-order-execution mode are preserved.


## Stage 4.5 — Quantitative market-regime analysis

- Adds a deterministic M5 regime classifier using completed OHLC only: trending, ranging, compression, transition and high-volatility.
- Measures directional efficiency, directional persistence, recent-to-baseline range ratio and candle-body dominance.
- Applies regime-conditioned signal gates: high volatility and compression hold new directional setups; trending setups must align with regime bias; range/transition setups require stronger evidence and a recent aligned liquidity sweep or nearby directional zone.
- Extends rolling out-of-sample replay with regime-by-regime evaluation and outcome counts. Each historical decision uses only candles completed at that decision time.
- This is transparent statistical OHLC analysis, not machine learning and not the missing 28-feature model. No EMA, RSI or MACD is introduced.


## Stage 4.6 — Final integration and stress audit

- Adds large-series OHLC stress coverage for out-of-order data, duplicate timestamps, invalid future bars, chronological normalization and regime feature stability.
- Adds rolling replay scale coverage and verifies that regime counters reconcile exactly with all replay decision points.
- Adds fail-closed integration coverage for missing M5 history, missing manual execution-cost inputs and unavailable USD calendar data.
- Documents the complete signal/data flow, release compatibility, automated coverage and remaining real-device acceptance checks.
- No new trading strategy or broker execution is added. Existing six sections, analysis-only mode and local data stores are preserved.


## Stage 4.7 — Economic-calendar feed reliability

- Disables client-side HTTP caching for the Forex Factory weekly calendar request and sends explicit no-cache/no-store headers.
- Coalesces concurrent identical calendar requests and retries only transient HTTP/transport failures with bounded backoff.
- Rejects responses whose HTTP Age/Date headers indicate a cached response older than 30 minutes.
- Extracts calendar parsing into a deterministic function, normalizes USD/impact labels, filters the supported event window and removes duplicate events.
- Refreshes the calendar every 15 minutes while the News screen is open or the optional news filter is enabled. Re-entering News refreshes an overdue snapshot.
- Displays the last successful refresh age, FRESH/STALE state and a visible warning when a refresh fails while older events are retained.
- Re-evaluates the signal every 30 seconds while the news filter is enabled, so a calendar snapshot that ages beyond 30 minutes returns the setup to WAIT even if a refresh fails.
- Adds parser and freshness-boundary regression tests. Preserves the six screens, paper journal, execution profile, application ID, persistent signing configuration and analysis-only/no-order-execution mode.


## Stage 4.8 — Live market integrity

- Adds an approximate UTC spot-gold weekly session context to explain when stale candles may be expected during the weekend or a possible daily rollover. This is not an exchange, XAUS-provider or Market4You broker status feed; provider schedules and daylight-saving changes can differ.
- Adds conservative candle-anomaly diagnostics using a trailing 20-candle median baseline. A candle is flagged when its range or contiguous close-to-close jump exceeds eight times the recent median and a timeframe-specific absolute percentage floor. Flagged candles are retained for chart inspection rather than silently deleted.
- Adds a fail-closed signal gate: a suspected anomaly on the latest completed H4/H1/M30/M15/M5 core candle prevents a directional BUY/SELL qualification until clean completed data is available. The analysis-only architecture remains unchanged.
- Adds independent feed-health reporting for spot quotes and OHLC candles, including the last candle timestamp, advancing age, estimated session context and distinct stale/delayed states.
- Hides FVG/order-block chart overlays whenever the selected OHLC feed is not recent or its latest candle is flagged for review. The underlying historical zone analysis remains available with its stale/unverified label.
- Applies Android navigation-bar insets to prevent the bottom content from being covered by system navigation controls.
- Adds regression coverage for weekend/session estimates, anomaly detection, separate spot/OHLC health states and the signal fail-closed guard.
- Version 0.9.0 (versionCode 19) retains package `com.goldai.mobile`, existing analysis-only mode, existing paper journal and persistent release-signing configuration.

### Latest Stage 4.29 verification note

The tracker visibility smoke-test false negative was fixed by expanding the QA scroll search from 12 to 18 swipes (test-only change; no signal logic or thresholds changed). Full CI run [49228303397](https://github.com/kymmmylia/Gold-AI/actions/runs/49228303397) passed 324 unit tests and all three emulator suites (navigation, background monitor and Live Chart). The follow-up documentation/package run [49229673054](https://github.com/kymmmylia/Gold-AI/actions/runs/49229673054) also passed all four jobs. The latest candidate remains v0.12.5 Build 54. Actual-phone acceptance is still pending; emulator success is not phone acceptance.

## Stage 4.30 — M5 feed timestamp integrity

- Adds a strict 30-second maximum pre-close skew between the public spot quote timestamp and the latest completed M5 close. The existing 90-second quote freshness gate remains unchanged.
- Rejects a latest M5 candle timestamp that is not aligned to its expected five-minute boundary.
- Revalidates completed-candle timestamp alignment for H4/H1/M30/M15/M5 before a directional live signal can remain visible.
- Misaligned or temporally stale evidence fails closed to WAIT. BUY/SELL scoring weights, thresholds, risk rules and broker-execution restrictions are unchanged.
- Stage 4.30 implementation and automated verification passed in CI run [49241728231](https://github.com/kymmmylia/Gold-AI/actions/runs/49241728231): 330 tests, signed Build 55, Build 54-to-55 install-over and all three emulator suites. The live emulator feed still returned an unaligned M5 close timestamp and a 379-second spot-to-close gap, so the app correctly showed UNVERIFIED/WAIT. Stage 4.30 remains PARTIAL pending confirmation of the XAUS chart timestamp semantics and response freshness metadata; do not weaken the integrity gates.

### Stage 4.30 — latest verification and live-feed acceptance

- CI [49241728231](https://github.com/kymmmylia/Gold-AI/actions/runs/49241728231) passed all four jobs. The regression suite passed 330 tests with zero skipped, errors or failures; debug and signed release builds, certificate continuity, package/version and zipalign checks passed.
- The emulator smoke tests installed Build 54 then updated to Build 55 without uninstalling, and passed navigation, background-monitor and Live Chart interaction checks.
- Live Chart smoke evidence showed spot quote time `08:18:00 UTC` and M5 close time `08:11:41 UTC` (379 seconds apart). The M5 timestamp was not aligned to a five-minute boundary. Gold AI correctly displayed `UNVERIFIED` and maintained `WAIT`; this is a safe block, not a failed BUY/SELL signal.
- XAUS documents `/api/v1/chart` as a Yahoo Finance-proxy OHLCV endpoint whose `t` values are Unix seconds, but the public contract does not explicitly define the bar timestamp as an aligned candle-open time. The current Android parser reads `points[].t` and does not inspect the chart response `data_state`. Confirm these semantics/freshness fields before trusting the live feed; never floor or rewrite provider timestamps to force alignment.
- Stage 4.30 status: **PARTIAL**. Keep the directional gate fail-closed until provider timestamp semantics and chart response freshness are verified. Physical-phone acceptance for Build 55 remains pending, and Stage 4.29's phone acceptance remains a separate open item.

### Stage 4.30 — chart response metadata correction

- Live emulator diagnostics confirmed all six chart intervals were rejected only because the live `/api/v1/chart` payload omitted `updated_at`. The endpoint's documented chart example shows `data_state` but does not show `updated_at`; requiring that optional field was too strict.
- Corrected validation: require `data_state.status=fresh`; if `updated_at` is present, validate its format, future skew and 300-second maximum age; if omitted, rely on provider data_state plus independent OHLC candle timestamp/freshness policies.
- Added a 60-second per-path in-memory chart response cache, as XAUS requests clients cache chart responses for at least 60 seconds. This reduces unnecessary API calls while preserving completed-candle validation.
- The 30-second pre-close skew, 90-second spot freshness, M5 boundary check, all five core timeframe boundary checks, scoring thresholds and WAIT fail-closed behavior remain unchanged.
- Stage 4.30 remains PARTIAL until the next CI run confirms chart data returns and live M5 timestamps are aligned/accepted. Do not start Stage 4.31 yet.


## Stage 4.30 follow-up • PARTIAL

Build 55 now rejects fractional chart timestamps before conversion. Run 49262096832 observed an off-grid M5 close and UNVERIFIED. Keep WAIT pending a verified provider contract and live acceptance. See the audit for test and device status.


[Verified Build 55 CI](https://github.com/kymmmylia/Gold-AI/actions/runs/49265128744) passed automated checks. XAUS still returned a final timestamp 127 seconds off-grid. Biquote remains a QA candidate only. Stage 4.30 stays PARTIAL. See the [post-run evidence](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md).


## Stage 4.30 live-feed investigation

- XAUS M5 timestamps remain untrusted: the raw 892-row sample included one off-grid tail timestamp (127 seconds off the five-minute boundary) and four non-300-second adjacent steps. The app preserves the raw timestamp and blocks directional output.
- Biquote is a candidate only. Two independent snapshots passed basic tick/OHLC checks, but both were taken before the next M5 rollover. Its documented XAUUSD tick source is ScoreCM.com, not Market4You. A two-snapshot rollover and same-window XAUS price comparison is now part of QA; no production provider switch is made without evidence and explicit user approval.


## Latest Stage 4.30 evidence • PARTIAL • 14 December 2026

[Signed Build 55](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466/artifacts/16741817290) passed all four CI jobs. XAUS still returned an off-grid M5 tail, so UNVERIFIED / WAIT remains required. [Biquote QA](https://github.com/kymmmylia/Gold-AI/actions/runs/49275158979) confirmed a second M5 rollover. Session gaps, Market4You comparison and phone acceptance remain open. No production provider change. See the [audit](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md), [checklist](docs/STAGE_CHECKLIST.md), [progress](docs/UPGRADE_PROGRESS.md) and [handover](docs/GPT_HANDOVER.md).


## Latest Stage 4.30 evidence • PARTIAL • 14 December 2026

[Android Build 55 CI](https://github.com/kymmmylia/Gold-AI/actions/runs/49269483466) remains the latest signed build verification. [Evidence-only feed run 49278281583](https://github.com/kymmmylia/Gold-AI/actions/runs/49278281583) passed 18 Python QA tests and uploaded [Biquote evidence](https://github.com/kymmmylia/Gold-AI/actions/runs/49278281583/artifacts/16747471784). Biquote passed another M5 rollover; its H1-derived H4 diagnostic matched all 21 shared buckets. The XAUS production chart still returned one off-grid M5 tail (141-second offset) and four non-300-second adjacent steps. Biquote comparisons were not synchronized closely enough to establish Market4You parity. No production provider switch. Build 54 and 55 phone acceptance remain pending. Keep WAIT fail-closed and hold Stage 4.31. See the latest [Stage 4.30 audit](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md).


## Stage 4.30 PARTIAL • 14 December 2026

[Build 55](https://github.com/kymmmylia/Gold-AI/actions/runs/49285889107/artifacts/16751068151) passed 345 Kotlin tests and all three emulator suites after a monitor rerun. [Feed QA](https://github.com/kymmmylia/Gold-AI/actions/runs/49289331748) passed 29 tests. XAUS reported zero age while its last timestamps were 611–670 seconds old. Keep WAIT. No provider change. See the [audit](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md), [checklist](docs/STAGE_CHECKLIST.md), [progress](docs/UPGRADE_PROGRESS.md) and [handover](docs/GPT_HANDOVER.md).


### Stage 4.30 • HTTP timing evidence • 14 December 2026

[QA run 49291159679](https://github.com/kymmmylia/Gold-AI/actions/runs/49291159679) passed 35 tests. All nine XAUS M1/M5/M15 chart responses ended off-grid, with final points 613–710 seconds old despite HTTP Age of 7–59 seconds. [Stage 4.30 remains PARTIAL](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md). Build 55 remains a signed QA candidate. No Android provider change.


## Latest Stage 4.30 provider-contract finding • 14 December 2026

The live [XAUS API documentation](https://xaus.com/api/) defines chart `t` only as Unix seconds and does not specify candle-open/close semantics, interval-boundary guarantees or whether the final point is complete. Its `data_state` describes the core gold price at response generation, not a documented per-candle age. The first-party `/intraday` endpoint contains five-minute `t,p` samples, not OHLC, so it cannot replace the chart feed. Latest raw probe [49302146499](https://github.com/kymmmylia/Gold-AI/actions/runs/49302146499) observed a 672.6-second-old M5 tail, 112 seconds off-grid, despite a recent HTTP response and `data_state.status=fresh`. Keep WAIT fail-closed and do not switch providers without explicit approval. Stage 4.30 remains PARTIAL; see the [full audit](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md).


## Latest repeated XAUS evidence • 14 December 2026

Evidence-only run [49306797342](https://github.com/kymmmylia/Gold-AI/actions/runs/49306797342) passed 42 Python QA tests. Three sequential chart M5 tails remained 641.12–659.54 seconds old and 38/222/74 seconds off the five-minute grid, with one off-grid tail and four non-300-second steps in each response. All three responses still said `fresh` and age zero, with no usable `updated_at`. The independent cross-endpoint sample observed spot age 67.5 seconds, first-party intraday tail age 379.6 seconds and chart M5 tail age 659.8 seconds. Keep WAIT; no provider change. See the [Stage 4.30 audit](docs/STAGE_4_30_M5_FEED_TIMESTAMP_INTEGRITY.md).


## Latest Stage 4.30 checkpoint • 14 December 2026 • PARTIAL

[Feed QA 49310468777](https://github.com/kymmmylia/Gold-AI/actions/runs/49310468777) passed 42 Python tests, but three XAUS M5 tails were 615.78–683.06 seconds old and 110/177/235 seconds off-grid. The chart response said fresh/age zero while its final point was old and `updated_at` was absent. The chart tail was 439 seconds older than the first-party intraday tail. Biquote passed limited M5 rollover checks but uses ScoreCM.com pricing and does not establish Market4You parity. No provider switch.

[Build 55 CI 49310485840](https://github.com/kymmmylia/Gold-AI/actions/runs/49310485840) passed 345 Kotlin tests, signed package/certificate/zipalign checks, Build 54 → 55 emulator install-over, monitor/navigation/chart smoke and archive checksum verification after an isolated monitor retry. Live Chart displayed UNVERIFIED at +331 s spot/M5 time skew and Signals remained WAIT. This is correct fail-closed behaviour, not feed acceptance. Physical Build 54/55 acceptance remains pending. Keep Stage 4.30 PARTIAL and hold Stage 4.31.


## Stage 4.30 — SignalR transport feasibility

SignalR is approved for architecture investigation as a downstream push transport, not as a market-data source. The current Android app calls XAUS REST directly; the repository has no backend Hub or SignalR client dependency. XAUS's public documentation states spot is edge-cached for 60 seconds and the first-party intraday series is sampled every five minutes. SignalR over that REST feed would only rebroadcast the same cadence and would not create tick-level data.

Read the [SignalR transport decision](docs/STAGE_4_30_SIGNALR_TRANSPORT_DECISION.md) and [XAUS provider clarification request](docs/XAUS_PROVIDER_CLARIFICATION_REQUEST.md). No server, paid hosting, SignalR Android dependency, provider change or production endpoint is enabled until the upstream feed contract and hosting decision are approved. Keep all current signal-integrity gates and WAIT fail-closed behaviour.


## Stage 4.30-S1 — upstream provider evaluation

The provider research pass is recorded in [docs/STAGE_4_30_S1_PROVIDER_EVALUATION.md](docs/STAGE_4_30_S1_PROVIDER_EVALUATION.md). FXCM Java/ForexConnect is the first no-subscription candidate to test with a demo account, subject to written confirmation of Malaysia XAUUSD access, bid/ask timestamps and private-app relay terms. Twelve Data is the paid alternative (full WebSocket currently requires individual Pro from USD 99/month, with a documented bid/ask payload conflict). Markets4you MT5 bridge offers broker parity but requires an always-on desktop/VPS. No provider has been selected or switched; keep XAUS as a reference/fallback only and preserve WAIT fail-closed behaviour.


## FXCM demo feed evaluation (approved, isolated)

The user approved FXCM Java/ForexConnect as a separate **read-only demo test source only**. No paid subscription, production-provider switch or order execution is permitted. See [FXCM demo setup and live-test gates](docs/FXCM_DEMO_TEST_SETUP.md). The SDK-independent quote policy is implemented in `FxcmDemoFeedPolicy.kt`; it pins the Demo environment, validates XAU/USD bid/ask and provider timestamps, and blocks all order operations. This is not a live SDK connection: the official ForexConnect SDK archive and a user-created demo account/EULA are still required.
