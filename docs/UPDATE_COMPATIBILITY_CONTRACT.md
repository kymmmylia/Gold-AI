# Gold AI — Forward Update Compatibility Contract

Current release candidate: v0.12.1 / Build 50  
Previous installed release: v0.12.0 / Build 49  
Package: `com.goldai.mobile`

## Non-negotiable Android update identity

1. Keep both Gradle `namespace` and `applicationId` equal to `com.goldai.mobile`.
2. Never create an `applicationIdSuffix` for the release build.
3. Every release must have a strictly greater `versionCode` than the highest previously delivered release. Build 50 uses versionCode 50; later releases must be greater than 50.
4. Keep the persistent `goldai-release` signing key. Its expected SHA-256 certificate fingerprint is:

   `66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`

5. If the keystore is missing, the certificate changes, the package changes, or versionCode does not increase, CI must fail. Do not publish a debug APK as an installable update.

## User data preservation

- Do not clear app data, uninstall/reinstall as a release procedure, or rename the package.
- Preserve the private SharedPreferences file `gold_ai_paper_journal`.
- Preserve the journal keys `entries` and `entries_recovery_backup`.
- Preserve the current local JSON-array journal format unless a tested, forward/backward-compatible migration is introduced.
- Keep the versioned JSON backup format, validation and non-destructive merge semantics. Imports must not delete existing records.
- Any future schema change must include migration tests with representative Build 49 data and must retain a recovery copy until validation succeeds.

## GPT Astra UI baseline

- The user's previously approved GPT Astra appearance is the design baseline.
- Preserve Outlook, Signals, Live Chart, Tools, Stats and News.
- Use one persistent six-section bottom navigation dock.
- Restore the mountain hero header, shield identity, quote-freshness pill, gold typography, charcoal cards and electric-teal highlights.
- Keep the premium bullion hero and original four-across diagnostics summary.
- Keep chart interval labels on one line with horizontal scrolling where needed.
- Keep the Tools version badge concise as `STAGE 4.23`.
- Routine engine, feed, risk and compatibility updates must not redesign the UI unless explicitly requested.

## Stage 4.23 signal invariants

- Preserve H4/H1 macro → M30/M15 confirmation → M5 setup hierarchy.
- M1 remains optional and cannot override a core timeframe conflict.
- Preserve the 65% weighted MTF agreement and 75/100 signal qualification thresholds.
- Preserve conflict vetoes, feed-quality, completed-candle, replay-parity and risk-plan validation gates.
- Keep the Stage 4.23 MTF confluence card and signal diagnostics.
- Analysis and paper research only. Broker order execution remains disabled.
- Do not import or merge the separate Gold Quant AI 28-feature engine.

## Release CI gates

Every signed release must:
- Run the full Gradle regression suite.
- Build the signed release APK using the persistent release keystore.
- Verify the APK signature and exact signing-certificate fingerprint.
- Verify package ID, versionName and strictly increasing versionCode.
- Verify ZIP alignment.
- Generate the full-source and All-in-One ZIPs.
- Run `unzip -t` and verify the All-in-One SHA-256 manifest.
- Verify that the standalone APK is byte-identical to the APK inside the All-in-One ZIP.

## Device acceptance

CI cannot prove Android package installation on the user's phone. After the signed APK is delivered:
1. Export a paper-journal backup as a precaution.
2. Install the new APK directly over the installed Build 49 app; do not uninstall first.
3. Confirm Android offers an update rather than a conflicting-app/signature error.
4. Open Gold AI and verify the Astra header, single bottom navigation, six screens, market feed, MTF hierarchy and paper-journal history.
5. Confirm the previous journal entries and recovery backup remain present.

Analysis-only/paper-research operation remains in force. Broker order execution must remain disabled.
