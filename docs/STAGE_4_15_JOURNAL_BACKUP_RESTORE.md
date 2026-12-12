# Stage 4.15 — Paper Journal Backup & Restore

## Candidate identity
- App: Gold AI (standalone; not Gold Quant AI)
- Version: 0.9.7
- Version code: 26
- Release stage: Stage 4.15
- Package: `com.goldai.mobile`

## Scope
Add safe portable backup and restore for the local paper journal. Keep the existing local SharedPreferences namespace, active `entries` key and JSON-array storage unchanged.

## Implemented changes
1. **Portable versioned export**
   - Adds Android's native Save As document picker.
   - Exports JSON with a format identifier, schema version, app/package identity, app version, export timestamp, declared record count, SHA-256 checksum and validated paper-trade rows.
   - Uses the current full local journal, not only the rows visible in the screen preview.

2. **Validated restore**
   - Adds Android's native Open Document picker with no broad storage permission.
   - Accepts the new versioned envelope and the legacy raw JSON-array format.
   - Enforces a 2 MB input limit, a 5,000-record limit, required metadata, record-count consistency, a SHA-256 entry checksum and the existing journal validation rules.
   - Rejects malformed JSON, wrong package, unsupported schema, invalid rows and duplicate IDs within a backup.

3. **Non-destructive merge**
   - Imports are merged into the existing local journal, never used to replace it.
   - Exact duplicate trade records are skipped.
   - If an imported record ID collides with a different existing record, a fresh unused ID is assigned.
   - The merged journal is committed before the UI reports success.

4. **Regression coverage**
   - Versioned JSON export/import round trip.
   - Legacy JSON-array import.
   - Wrong package, unsupported schema, count mismatch, oversized payload, invalid record and modified-content checksum rejection.
   - Duplicate IDs inside a backup.
   - Exact duplicate skipping, ID collision remapping and record-count limit enforcement.

## Compatibility and safeguards
- Package ID remains `com.goldai.mobile`.
- Existing SharedPreferences journal namespace and `entries` key remain unchanged.
- Existing persistent release-signing identity is retained; the release APK is intended to update the prior signed app in place.
- Existing six screens, calculators, market-data validation, signal qualification, Stats and News are retained.
- Analysis and paper research only; broker order execution remains disabled.
- No Gold Quant AI repository, package ID or source is changed.
- Physical-device acceptance remains deferred until the comprehensive audit after the planned development stages.

## Verification
- CI must pass all unit tests, debug APK build, signed release APK build, APK signature verification, ZIP alignment, package/version metadata checks and full source ZIP packaging.
- Device audit later: export to local Documents, export to cloud provider, import a valid backup, import legacy-array backup, reject corrupted/wrong-package files, merge with existing rows, confirm Stats, close/reopen and confirm persistence.
