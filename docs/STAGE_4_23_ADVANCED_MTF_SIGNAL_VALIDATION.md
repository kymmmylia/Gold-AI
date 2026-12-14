# Gold AI — Stage 4.23 Advanced Multi-Timeframe Signal Validation

Candidate: v0.11.8 / versionCode 47  
Base candidate: v0.11.7 / versionCode 46  
Package: com.goldai.mobile  
Branch: stage-ui-premium-redesign (existing open UI PR updated in place)

## Objective

Make the existing H4/H1/M30/M15/M5 context an explicit hierarchical confirmation system. A directional bias must not remain actionable when macro, confirmation or setup layers disagree. Preserve the current signal model, score thresholds, price-action logic, feed-integrity protections, replay point-in-time semantics and analysis-only operation.

## Existing thresholds retained

- Weighted multi-timeframe agreement: 65%.
- Final signal qualification score: 75/100.
- Existing signal component weights and direction rules.
- Existing completed-candle, freshness, anomaly, duplicate/gap and source-quality protections.
- Existing M5 structure, BOS/CHoCH, displacement, volatility, risk-plan, execution-cost and news gates.

The new hierarchy is an additional conservative gate. It does not reduce existing thresholds or manufacture confirmation.

## Hierarchy

1. Macro: H4 and H1 must both be ready, recent and directional in the same direction.
2. Confirmation: M30 and M15 must both be ready, recent and confirm the macro direction.
3. Setup: M5 must be ready, recent and agree with the macro/confirmation direction.
4. M1 remains optional entry refinement. It cannot resolve a conflict or substitute for any required core timeframe.

## Conflict detection

- H4/H1 macro split.
- M30/M15 confirmation split.
- Macro-versus-confirmation opposition.
- M5 countertrend setup.
- A timeframe's confirmed structure bias opposing its composite confluence direction.
- The existing weighted bullish/bearish divergence veto.

Conflict evidence is authoritative only when all five core timeframes are recent, completed and validated. Partial or delayed context is marked unavailable and remains non-actionable rather than being mislabelled as a confirmed conflict or alignment.

## Signal and replay integration

- The canonical point-in-time evaluator still calculates confluence and final qualification at one explicit timestamp.
- The historical evaluator uses the same path with only the current-news blackout disabled because no timestamped historical calendar archive is available.
- Replay truncates each timeframe at its decision timestamp. Future bars are used only to resolve the subsequent outcome.
- A hierarchy conflict returns WAIT, clears candidate direction and risk-plan outputs, and cannot be rescued by optional M1.
- The MTF dashboard reports macro, confirmation and setup layer biases, readiness and conflict labels.

## Regression coverage

- Fully aligned bullish and bearish five-timeframe context.
- H4/H1 split with an otherwise bullish weighted majority.
- M30/M15 split with an otherwise bullish weighted majority.
- M5 countertrend setup against bullish macro/confirmation.
- Optional M1 cannot repair a required M5 conflict.
- Partial and delayed core feeds cannot publish hierarchy confirmation.
- Live and historical replay both return WAIT for M30/M15 conflict and M5 countertrend conflict.
- Existing data-integrity, BUY/SELL/WAIT, risk-plan, journal, news and UI tests remain in the full regression suite.

## Product and safety invariants

- Standalone Gold AI only; not Gold Quant AI.
- Package ID remains com.goldai.mobile.
- Existing release signing identity must match the previous update-safe build.
- No broker order execution; analysis and paper-research only.
- Existing six sections, local journal, backup/restore, calculators and news feed remain.
- The separate Gold Quant AI 28-feature engine is not part of this Android repository and is not imported or merged here.

## Release gates

- Full Gradle unit-test suite passes.
- Debug and signed release APKs build.
- APK signature, zip alignment, package ID, version name and version code are verified.
- Release signing certificate matches Build 46.
- Full source and All-in-One ZIP are generated with SHA-256 checksums.
- Device installation over the prior Gold AI release without uninstalling is tested by the user.
- On-device review covers all six screens and MTF alignment/WAIT behaviour.


## Build verification — 14 December 2026

- GitHub Actions run 449 completed successfully.
- Full `testDebugUnitTest` regression suite passed.
- Debug APK build passed.
- Signed release APK build passed.
- `apksigner verify` and `zipalign -c -v 4` passed.
- APK identity verified as `com.goldai.mobile`, versionName `0.11.8`, versionCode `47`.
- Release certificate SHA-256: `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`.
- The release certificate digest matches the preceding Build 46 candidate, preserving the signing identity required for in-place updates.
- Release APK, full-source ZIP and All-in-One ZIP artifacts were generated. The All-in-One ZIP and full-source ZIP passed archive-integrity checks; the All-in-One internal SHA-256 manifest passed verification.
- The standalone APK was confirmed byte-identical to the APK inside the All-in-One package.
- Physical-device installation and review remain pending; CI verification does not substitute for on-device acceptance.
