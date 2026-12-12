# Gold AI — Stage 4.11 Device Audit & Release Verification

## Candidate identity
- App: Gold AI (standalone Android app)
- Package: `com.goldai.mobile`
- Candidate: v0.9.3, versionCode 22
- Release stage shown in app: Stage 4.11
- Previous candidate: v0.9.2, versionCode 21
- Architecture: analysis-only and paper-research; no broker order execution

## Static audit correction
The News screen previously used one timestamp for both the last successful calendar download and the signal safety gate. When a refresh failed, that timestamp was cleared to force the optional news filter to fail closed. The previously downloaded events remained visible, but the UI then displayed NO DATA / Not refreshed yet.

Stage 4.11 separates these responsibilities:
- `newsFetchedAtEpochMillis` remains the operational timestamp. It is cleared on refresh failure, preserving fail-closed signal qualification when the news filter is enabled.
- `newsLastSuccessfulFetchedAtEpochMillis` retains the last successful snapshot time for News-screen age and FRESH/STALE diagnostics.
- Previously downloaded events remain visible with the refresh-failure warning.
- A successful refresh updates both timestamps and clears the error.

## Preservation checks
- Application ID remains `com.goldai.mobile`.
- Local journal storage remains in SharedPreferences file `gold_ai_paper_journal`, key `entries`.
- Execution profile storage is unchanged.
- Persistent release signing configuration is unchanged.
- Six primary sections remain: Outlook, Signals, Live Chart, Tools, Stats and News.
- No changes to broker execution; paper-only / analysis-only mode remains.

## CI checks
The candidate must pass:
1. Unit and market-data reliability regression tests.
2. Debug APK build.
3. Signed release APK build using the persistent release key.
4. Complete source ZIP packaging.

Build 21 (v0.9.2) passed all four workflow steps. Build 22 results must be recorded after the Stage 4.11 workflow completes.

## Physical-device acceptance — pending
Install the signed v0.9.3 release APK over v0.9.2 without uninstalling first. Confirm:
- Android accepts the in-place update.
- Tools > App Version displays v0.9.3, Build 22, Stage 4.11 and package `com.goldai.mobile`.
- Outlook, Signals, Live Chart, Tools, Stats and News open without crash or clipped controls.
- Timeframe switching works for M1, M5, M15, M30, H1, H4 and D1; refresh updates the selected chart.
- Spot and OHLC feed ages/statuses remain distinct and signal qualification returns WAIT when required data is stale, anomalous or unavailable.
- News displays the last successful refresh age correctly after a failed refresh; stale data is labelled STALE and the optional news filter remains fail-closed.
- Save a paper setup, close/reopen the app, and verify the record remains in the journal and Stats.
- Verify calculator inputs and outputs remain usable.

If Android reports a signature or package conflict, do not uninstall the previous app or clear storage. Capture the exact error for diagnosis.

## Known limitations
- Public XAUS reference data is not a Market4You bid/ask or broker tick feed.
- Calendar schedule data can change and should be checked against official issuers for critical releases.
- Foreground refresh does not guarantee 24/7 operation while the app is closed or the phone is locked.
- No live order execution is enabled.
- This Gold AI app is independent of Gold Quant AI.
