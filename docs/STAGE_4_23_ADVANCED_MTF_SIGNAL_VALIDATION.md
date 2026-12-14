# Gold AI — Stage 4.23 Advanced Multi-Timeframe Signal Validation

Stage 4.23 baseline: v0.11.8 / versionCode 47
Update-compatible candidate: v0.11.9 / versionCode 48  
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


## Build 47 verification — 14 December 2026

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


## Forward-update compatibility baseline — Build 48

- Installed baseline: Gold AI Build 47, versionName 0.11.8.
- Update candidate: Gold AI Build 48, versionName 0.11.9.
- Application ID and namespace remain \`com.goldai.mobile\`.
- Release signing certificate remains SHA-256 \`66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f\`, matching Build 47.
- \`versionCode\` is increased to 48. CI rejects any release candidate whose versionCode is not greater than 47.
- CI requires the persistent release keystore/password. It cannot silently publish a debug-only build as an update.
- CI verifies package ID, version name/code, APK signature, signing-certificate SHA-256 and ZIP alignment before publishing.
- The GPT Astra-approved six-screen UI remains the design baseline. No MainActivity/UI layout rewrite is part of this compatibility update.
- Existing local paper-journal storage remains unchanged: SharedPreferences file \`gold_ai_paper_journal\`, keys \`entries\` and \`entries_recovery_backup\`, with the existing JSON record format.
- Existing backup/restore format and merge behaviour remain unchanged. No data wipe or destructive migration is introduced.
- All-in-One ZIP is checked with \`unzip -t\`; the embedded SHA-256 manifest is verified; the standalone APK must be byte-identical to the APK packaged inside the ZIP.
- Android in-place update compatibility is supported by preserving package ID and signing certificate and increasing versionCode. Actual installation over the user's Build 47 phone app remains the final device-side acceptance test.
