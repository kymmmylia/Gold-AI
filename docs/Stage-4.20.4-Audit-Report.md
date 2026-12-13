# Gold AI — Stage 4.20.4 Android Device & Stability Audit

Candidate: v0.11.3 / versionCode 42  
Base release audited: v0.11.2 / versionCode 41  
Package: com.goldai.mobile  
Audit type: source/configuration review plus automated CI; physical-device checks remain pending.

## Automated evidence from Build 41

The production workflow for commit b127a0ebf6744846b889ca724980517193732136 completed successfully.

Verified workflow steps:
- Gradle `testDebugUnitTest`: success.
- Debug APK build: success.
- Signed release APK build: success.
- `apksigner verify`: success.
- `zipalign -c -v 4`: success.
- AAPT package identity check: com.goldai.mobile, versionCode 41, versionName 0.11.2.
- Full source ZIP and all-in-one delivery ZIP packaging: success.

Build 40 and Build 41 were signed with the same certificate SHA-256 fingerprint:

`66405300e8ec94efef82718087d2f2534affb79e8bccbb2521710ee49863099f`

This confirms signing-key continuity between those two releases. Build 42 must pass the same signature check before release.

The delivered Build 41 external APK SHA-256 matched the APK embedded in the all-in-one ZIP:

`fbe6db329c53bd42cc046c674c8fe9b6fc45c650533585bcfd6f35fd75ae8f44`

## Source and configuration review

### Android identity and permissions
- Application ID remains `com.goldai.mobile`.
- Minimum Android API: 26.
- Target Android API: 35.
- Manifest requests INTERNET only.
- MainActivity is the exported launcher activity.
- No background service, WorkManager worker, boot receiver or 24/7 execution component is declared.

### Market-data transport and recovery
- Public market-data base URL is HTTPS (`https://xaus.com`).
- Connect and read timeouts are 12 seconds.
- Market-data responses are read through a bounded response reader.
- Transient transport/server failures have a maximum of three attempts.
- Permanent client errors and invalid payloads are not blindly retried.
- Spot and candle feeds have separate circuit-breaker state.
- Circuit-open rejections and lifecycle cancellations are not counted as provider failures.
- The coordinated candle feeds are H4, H1, M30, M15, M5 and M1.

### Signal safety and data integrity
- The signal engine uses completed OHLC candle data and explicit point-in-time evaluation.
- The runtime live-integrity guard rechecks spot freshness, core timeframe freshness, completed-candle timestamps, MTF conflict, directional consistency and risk-plan validity.
- Missing, stale, delayed or conflicting required evidence blocks an active directional signal.
- Risk-plan validation checks side-correct price ordering, finite positive values and independently calculated reward/risk.
- Existing strategy weights, 65% MTF agreement threshold and 75/100 qualification threshold are preserved.
- The app remains analysis/paper-research only; broker order execution is disabled.

### Lifecycle scope
- Market polling runs only while the Activity is STARTED/foregrounded.
- Polling pauses when the app is backgrounded or closed and resumes on foreground entry.
- This is intentional resource-saving behaviour; the app does not promise 24/7 background monitoring or notifications.

### Stage 4.20.4 correction
- A successful refresh was previously labelled RECOVERED even when it was not following a failure.
- The candidate changes the event label to SUCCESS and the counter caption to successful.
- A regression test checks the exact event label.

## Physical-device checklist — not yet verified

The following checks require installation and interaction on a real Android device. CI cannot prove these results.

1. Install Build 42 directly over the existing Gold AI installation; do not uninstall first.
2. Confirm the in-app version is v0.11.3 / Build 42.
3. Open each existing tab: Outlook, Signals, Live Chart, Tools, Stats and News.
4. Open Tools and verify the Feed Diagnostics dashboard renders without clipping or freezing.
5. Tap REFRESH ALL FEEDS and inspect GOLD SPOT, H4, H1, M30, M15, M5 and M1.
6. Confirm last-success timestamps and freshness labels update after valid responses.
7. Briefly disable network connectivity, refresh, and confirm a clear failure/circuit status rather than a false fresh state.
8. Restore connectivity, return to the foreground and confirm recovery is shown after a successful refresh.
9. Press Home, wait briefly, reopen Gold AI and confirm foreground refresh resumes. Do not expect background polling while the app is closed.
10. Confirm WAIT is displayed when required feed evidence is stale, unavailable or conflicting.
11. Confirm no broker order is sent; this app is analysis/paper-only.

## Release gate

Stage 4.20.4 must not be described as a completed physical-device audit until the user reports the on-device results or supplies screenshots. Automated source/build checks and real-device verification are separate gates.
