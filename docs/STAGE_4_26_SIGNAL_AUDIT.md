# Stage 4.26 • Signal evidence audit

Build 51 keeps the existing deterministic Gold AI score. The checked branch and its Build 47 history do not supply the original 28-feature vector, parameter definitions or model artifact described as missing in README.md. The inventory below identifies actual decision inputs and controls in Gold AI. Equivalence with that model is unverified. No outside project was used.

## Scored evidence

| Component | Maximum | Audit finding |
|---|---:|---|
| Directional agreement | 30 | Recalculate rounded contribution from the current confluence percentage. |
| M5 structure | 20 | Require confirmed direction for a qualified result. |
| BOS or CHoCH | 15 | Keep the 12-bar event age limit. |
| Displacement | 15 | Keep the eight-bar displacement limit. |
| Active FVG or order block | 10 | Require aligned direction and proximity. Hide overlays on untrusted feeds. |
| Liquidity sweep | 5 | Check side and recency within 12 bars. |
| Raw OHLC trend | 5 | Match Bullish to BUY and Bearish to SELL. The previous label comparison could never award these points. |

SignalEvidencePolicy checks the unique names, maxima, permitted points and total before publication. The resulting 0–100 score is rule evidence. It gives no probability estimate. Qualifying thresholds remain 75 generally, 80 for transition and 82 for ranging. Ranging and transition also require a nearby aligned zone or supportive sweep. A WAIT may carry evidence points but no published risk levels.

## Other decision inputs and controls

| Area | Checks in the existing Android pipeline |
|---|---|
| Core evidence | H4 and H1 macro direction, M30 and M15 confirmations, M5 setup direction. M1 is optional. Require exactly one recent matching row for each core interval. |
| Price and time | Spot timestamp, spot versus M5 price agreement, completed M5 decision time. Feed timestamps are opens. The decision is stamped at the close, 300 seconds later. |
| Feed integrity | Recent gaps, conflicting duplicate records, latest completed anomaly, H1 anomalies inside H4. Retain source conflicts after deduplication and combine both anomaly sources. Distinguish limited history from a complete review. |
| Context | Range expansion, entry extension, regime and regime direction. No relaxation of conflict or volatility restrictions. |
| Risk | Stop placement, target placement, independently recomputed reward/risk, configured execution cost and news blackout. Suppress net reward/risk as well as entry, stop and target on WAIT. |

## Verification scope

SignalDiagnosticsEngineTest covers both directions, corrupted scores, risk geometry, duplicate and missing core evidence, blocked costs and news. LiveSignalIntegrityPolicyTest distinguishes opens from closes and checks raw conflicts on every core interval. H1SourceAnomalySignalProtectionTest checks that an empty aggregate cannot mask an hourly flag. Historical evaluation uses the same qualification path. Recorded synthetic fixtures are test-only. No profitability, long-duration live-feed or physical-device claim follows from these tests.
