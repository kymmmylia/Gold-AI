# Gold AI — Forward Update Compatibility Contract

Baseline: v0.11.8 / Build 47  
Update candidate: v0.11.9 / Build 48  
Package: \`com.goldai.mobile\`

## Non-negotiable Android update identity

1. Keep both Gradle \`namespace\` and \`applicationId\` equal to \`com.goldai.mobile\`.
2. Never create an \`applicationIdSuffix\` for the release build.
3. Every release must have a strictly greater \`versionCode\` than the highest previously delivered release. Build 48 uses versionCode 48; later releases must be greater than 48.
4. Keep the persistent \`goldai-release\` signing key. Its expected SHA-256 certificate fingerprint is:

   \`66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f\`

5. If the keystore is missing, the certificate changes, the package changes, or versionCode does not increase, CI must fail. Do not publish a debug APK as an installable update.

## User data preservation

- Do not clear app data, uninstall/reinstall as a release procedure, or rename the package.
- Preserve the private SharedPreferences file \`gold_ai_paper_journal\`.
- Preserve the journal keys \`entries\` and \`entries_recovery_backup\`.
- Preserve the current local JSON-array journal format unless a tested, forward/backward-compatible migration is introduced.
- Keep the versioned JSON backup format, validation and non-destructive merge semantics. Imports must not delete existing records.
- Any future schema change must include migration tests with representative Build 47 data and must retain a recovery copy until validation succeeds.

## UI baseline

- The GPT Astra-approved six-screen premium UI is the official baseline.
- Preserve the existing Outlook, Signals, Live Chart, Tools, Stats and News navigation, visual hierarchy, theme, charts and working interactions.
- Do not perform a UI redesign as part of routine engine, feed, risk or compatibility updates unless the user explicitly requests it.
- Keep the in-app version label accurate for every release.

## Release CI gates

Every signed release must:
- Run the full Gradle regression suite.
- Build the signed release APK using the persistent release keystore.
- Verify the APK signature and exact signing-certificate fingerprint.
- Verify package ID, versionName and strictly increasing versionCode.
- Verify ZIP alignment.
- Generate the full-source and All-in-One ZIPs.
- Run \`unzip -t\` and verify the All-in-One SHA-256 manifest.
- Verify that the standalone APK is byte-identical to the APK inside the All-in-One ZIP.

## Device acceptance

CI cannot prove Android package installation on the user's phone. After the signed APK is delivered:
1. Export a paper-journal backup as a precaution.
2. Install the new APK directly over the installed Build 47 app; do not uninstall first.
3. Confirm Android offers an update rather than a conflicting-app/signature error.
4. Open Gold AI and verify the version label, six-screen UI, market feed and paper-journal history.
5. Confirm the previous journal entries and recovery backup remain present.

Analysis-only/paper-research operation remains in force. Broker order execution must remain disabled.
