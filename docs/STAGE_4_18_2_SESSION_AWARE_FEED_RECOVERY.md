# Gold AI Stage 4.18.2 — Session-Aware Feed Recovery

## Scope
- App: standalone Gold AI only
- Package: `com.goldai.mobile`
- Candidate: v0.10.2, versionCode 31
- Release stage: Stage 4.18.2
- Base: Stage 4.18.1.1, v0.10.1 Build 30
- Gold Quant AI and NEXUS Quant AI remain separate and untouched.

## Objective
Reduce unnecessary polling and make automatic recovery cadence reflect the estimated XAUUSD market session, while retaining strict feed validation and all existing signal safeguards.

## Changes
- Spot polling: 60 seconds when the estimated session may be open, 3 minutes during the estimated daily maintenance window, and 10 minutes during the estimated weekend closure.
- Multi-timeframe OHLC polling: 60 seconds for stale/missing data, 90 seconds for delayed data, and 5 minutes for recent data while the session may be open; 5 minutes during estimated daily maintenance; 15 minutes during estimated weekend closure.
- Transient request retry delays are multiplied by 2 during possible daily maintenance and by 4 during estimated weekend closure. The bounded three-attempt limit and retryable-error classification remain unchanged.
- Spot and candle circuit cooldowns become session-aware: standard 90/180/300 seconds, daily-maintenance 180/360/600 seconds, and weekend 900/1800/3600 seconds.
- Economic-calendar refresh and circuit behavior remain independent of gold-market session hours and retain the existing 15-minute refresh and 90/180/300-second circuit cooldowns.
- The Data Quality card displays the estimated spot/OHLC polling cadence so the slower recovery schedule is visible.
- Live Feed Integrity distinguishes stale candles during possible daily maintenance or weekend closure from stale candles during a session that may be open; expected-session context is not treated as proof that the provider is offline.

## Preserved safeguards
- Existing Stage 4.16 per-feed isolation, three-failure threshold and one-at-a-time half-open probe.
- Existing Stage 4.18.1 anomaly detector and original OHLC values.
- Existing BUY/SELL/WAIT scoring, thresholds, stale-data gates and risk planning.
- Six primary screens, local paper journal and backup/restore compatibility.
- Application ID, persistent release signing identity and in-place update compatibility.
- Analysis/paper-research only; no broker order execution.

## Explicit limitations
- The session schedule is an approximate UTC estimate, not provider/broker confirmation; daylight-saving and provider hours may differ.
- Calendar polling is not slowed because it is not a gold-market price feed.
- Circuit state remains process-local and resets after app restart, as in Stage 4.16.
- The app remains foreground-refresh oriented. This stage does not add a 24/7 background service or guarantee continuous operation when closed.
- This stage changes request cadence and recovery timing only; it does not improve or independently verify the underlying public provider's data accuracy.

## Regression coverage
- Spot and candle refresh intervals for all three session states.
- Fresh, delayed, stale and missing OHLC freshness handling.
- Calendar polling independence.
- Session-scaled retry delays with the existing attempt limit preserved.
- Progressive circuit cooldowns for normal, maintenance and weekend conditions.
- Existing session classification, feed circuit, anomaly, market-data and signal regression tests.

## Acceptance
- GitHub Actions must pass all unit/regression tests, debug APK build, signed release APK build, package/version/signature verification and full source ZIP packaging.
- Physical-device audit and runtime observation are intentionally deferred to the later comprehensive device audit.
