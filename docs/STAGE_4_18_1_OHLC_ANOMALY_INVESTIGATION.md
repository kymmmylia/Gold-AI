# Gold AI Stage 4.18.1 — OHLC Anomaly Investigation

## Scope and identity
- Standalone Android application: Gold AI
- Package: `com.goldai.mobile`
- Candidate: v0.10.0, versionCode 29
- Release stage: Stage 4.18.1
- Baseline: v0.9.9, versionCode 28, Stage 4.17
- Analysis and paper-research only; broker order execution remains disabled.
- Gold Quant AI is a separate project and is not modified.

## Findings from the existing implementation
- The prior anomaly detector retained only the suspected-anomaly count and latest anomaly in `CandleDataQuality`; it did not expose the complete list of flagged historical bars to the UI.
- The close-jump baseline used every adjacent close difference in the previous 20 records, including pairs separated by long session/data gaps. Those gap moves could inflate the median and make a later contiguous jump harder to identify.
- H4 quality diagnostics retained H1 source counts and warnings but did not retain individual H1 source-anomaly records separately from H4 analysis anomalies.
- The market-data User-Agent still identified the previous 0.9.8 version.

## Changes
1. Each anomaly now retains its timeframe, original OHLC candle, observed range/move, baseline median, trigger threshold, sample count, observed multiple, previous close when relevant, description and severity.
2. `CandleDataQuality` retains the complete analysis-anomaly list. H4 snapshots additionally retain the H1 source-anomaly list separately.
3. Close-jump baselines now use contiguous candle pairs only. At least five contiguous samples are required; otherwise the UI warns that close-jump review is limited while range review remains active.
4. The existing Data Quality card displays the latest five anomaly records with local timestamp, timeframe, OHLC values and exact comparison evidence.
5. The public-feed User-Agent identifies Gold AI v0.10.0.

## Preserved behaviour
- Existing anomaly range/jump threshold constants are unchanged.
- Original OHLC bars are not deleted or rewritten.
- BUY/SELL/WAIT scoring weights and qualification thresholds are unchanged.
- Six primary screens, paper journal storage, package ID and persistent release signing remain unchanged.
- No broker execution is introduced.
- H1 source anomalies are exposed for review in H4 diagnostics; wiring those source anomalies into the final signal gate is intentionally reserved for Stage 4.18.4.

## Regression coverage
- Detailed range-anomaly evidence is retained and matches the original candle.
- Close-jump baselines ignore non-contiguous session/data gaps.
- Close-jump review reports insufficient contiguous samples instead of using a gap-distorted baseline.
- H4 snapshots retain H1 source anomalies separately from H4 analysis anomalies.
- Existing candle normalization, duplicate, future timestamp, gap, freshness, H4 aggregation, signal WAIT and market-integrity tests remain in the suite.

## Acceptance status
- Source changes are committed to the Stage 4.18.1 development branch.
- GitHub Actions unit tests, debug APK, signed release APK, signature/package verification and source ZIP packaging must pass before this candidate is considered build-verified.
- Physical-device acceptance remains pending. The device must show the exact anomaly records before the previously observed flags can be confirmed as genuine provider errors or legitimate market moves.
