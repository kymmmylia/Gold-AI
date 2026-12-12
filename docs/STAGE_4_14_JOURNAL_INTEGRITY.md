# Stage 4.14 — Paper Journal Integrity & Recovery

## Candidate identity
- App: Gold AI (standalone; not Gold Quant AI)
- Version: 0.9.6
- Version code: 25
- Release stage: Stage 4.14
- Package: `com.goldai.mobile`

## Scope
Harden the existing local paper journal without changing the storage namespace, the existing JSON-array representation, the six primary screens, or the app's analysis-only / paper-research architecture.

## Implemented changes
1. **Serialized local mutations**
   - Synchronizes journal load, add and outcome updates behind a repository lock.
   - Prevents overlapping read/modify/write operations from replacing one another with stale snapshots.
   - Writes only when a requested outcome actually changes an OPEN record.

2. **Record validation**
   - Requires a positive unique ID and positive creation timestamp.
   - Accepts only BUY or SELL, a supported app timeframe, and OPEN/WIN/LOSS outcomes.
   - Requires finite positive prices and valid directional geometry: BUY stop below entry and target above; SELL stop above entry and target below.
   - Assigns a non-colliding ID when a new record reuses an existing ID.

3. **Recovery-preserving decode**
   - Retains the original SharedPreferences file name and `entries` key, and continues to read/write the legacy JSON array.
   - Skips invalid individual rows and deterministically keeps the newest row when IDs collide.
   - Before repairing a partially invalid journal, preserves the original raw JSON in a separate recovery key.
   - If the whole JSON document is malformed, preserves it and does not silently replace it during load.
   - Shows a visible warning in the Trade Journal when a recovery copy exists.

4. **Regression coverage**
   - Legacy JSON round-trip and sort order.
   - Invalid individual rows and malformed whole documents.
   - Duplicate-ID resolution and unique-ID assignment.
   - Invalid side, timeframe, outcome and directional price geometry.

## Compatibility and safeguards
- Package ID remains `com.goldai.mobile`.
- Existing SharedPreferences journal namespace and active entries key remain unchanged.
- Existing persistent release-signing identity must be used; the release APK is intended to update the prior signed app in place.
- All existing app screens, signal qualification, market-data safeguards, calculators, statistics and News are retained.
- Analysis and paper research only; broker order execution remains disabled.
- No Gold Quant AI repository, package ID or source is changed.

## Verification
- CI must pass `gradle testDebugUnitTest`, debug APK build, signed release APK build, APK signature verification, ZIP alignment, package/version metadata checks and full source ZIP packaging.
- Physical-device acceptance is intentionally deferred to the later comprehensive audit: in-place update, journal preservation, duplicate/outcome actions, app restart, Stats reconciliation and all-screen regression.
