# Gold AI — Stage 4.21 Signal Engine Performance & Stability

Candidate: v0.11.4 / versionCode 43  
Base release: v0.11.3 / versionCode 42  
Package: com.goldai.mobile  
Branch: stage-4.21-signal-engine-performance-stability

## Objective

Reduce repeated OHLC normalization, sorting, anomaly scans and temporary allocations in the canonical six-timeframe signal-analysis path without changing signal rules, score weights, qualification thresholds or paper-only safeguards.

## Implemented changes

### 1. Reuse validated completed candles
- Added explicit internal validated-input entry points for market structure and price-zone analysis.
- Added a validated-input entry point for M5 regime classification.
- Existing raw-input entry points remain available and continue to validate, normalize, sort and exclude forming bars before delegating to the fast path.
- MultiTimeframeConfluenceEngine now prepares each timeframe once and reuses its validated completed candles for structure and zone calculations.
- SignalQualificationEngine reuses its prepared M5 series for structure, zone and regime calculations rather than revalidating the same bars.

### 2. Reuse timeframe anomaly evidence
- MTF rows now carry an explicit anomaly-review availability flag and the latest completed-candle anomaly record from the same preparation pass used for that timeframe.
- Canonical point-in-time signal qualification reuses these five core timeframe results rather than preparing and anomaly-scanning each core feed again.
- A manual/legacy confluence snapshot that does not declare complete anomaly-review evidence continues to use the original full-scan fallback.
- A forming candle does not replace the anomaly status of the latest completed candle.

### 3. Avoid redundant sorting
- Added ordered-input helpers for anomaly detection and close-jump baseline counts.
- QuantDataPipeline uses these helpers after it has already validated, deduplicated and sorted provider bars.
- Existing public helpers still accept unsorted input and retain their sorting behaviour.

### 4. Reduce pivot-scan allocations
- Confirmed pivot detection now compares the two left and two right neighbours directly without allocating temporary lists for each candidate.
- Strict greater-than / less-than comparisons are unchanged.
- The pivot scan is already in ascending candidate-index order, so its fixed confirmation offset means an additional result sort is unnecessary.

## Expected workload reduction

For a canonical point-in-time evaluation with all six timeframe rows, the previous path performed up to 19 redundant QuantDataPipeline preparation passes after the first required preparation:
- Two repeated preparations per timeframe in MTF structure and zone analysis (12 total).
- Two repeated M5 preparations in final qualification (2 total).
- Five additional core-timeframe preparations for the latest-anomaly gate (5 total).

The new path removes those repeated passes when the canonical MTF snapshot contains complete anomaly-review metadata. The independent H1 source-anomaly guard remains in place and retains its own validation/fallback logic.

This is a reduction in repeated processing work, not a claim of a measured percentage speed improvement. Actual device latency and memory behaviour must still be profiled on Android hardware.

## Strategy and safety invariants

The following remain unchanged:
- BUY / SELL / WAIT decision model.
- Existing signal component weights and scoring calculations.
- 65% minimum multi-timeframe agreement.
- 75/100 base qualification threshold and existing regime-specific gates.
- Completed-candle, freshness, anomaly, MTF-conflict and decision-integrity protections.
- Entry, stop-loss, take-profit and independent risk-plan validation rules.
- Six main navigation screens, paper journal, package identity and persistent release signing identity.
- Analysis/paper-research only. Broker order execution remains disabled.

## Regression tests added

- Raw-input and validated-completed MarketStructure snapshots match.
- Raw-input and validated-completed PriceZone snapshots match.
- Raw-input and validated-completed MarketRegime snapshots match.
- Ordered anomaly detection and baseline sample counts match the public sorting wrappers.
- MTF carries the anomaly from the latest completed candle when a still-forming bar follows it.
- Optimized anomaly reuse still blocks a directional signal and matches the safe legacy fallback.

The full existing unit-test suite must pass before the candidate is released.

## Device verification still required

CI cannot measure Android device frame time, memory pressure or thermal behaviour. After installing the signed Build 43, verify:
1. App starts and all six main screens open.
2. Signals screen loads without a long freeze.
3. Switching between Outlook, Signals, Live Chart and Tools remains responsive.
4. Refreshing all six timeframe feeds does not cause duplicate or flickering signals.
5. BUY/SELL/WAIT and entry/SL/TP remain stable for the same unchanged market snapshot.
6. A stale or anomalous completed candle still forces WAIT.
7. The app resumes foreground refresh correctly.
8. No broker order execution is possible.

## Release gate

Do not treat the candidate as a released APK until automated tests, debug/release builds, signing continuity, package identity, ZIP contents and SHA-256 verification all pass. Physical-device performance remains a separate user-side verification gate.
