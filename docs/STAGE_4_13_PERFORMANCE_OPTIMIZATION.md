# Stage 4.13 — Performance Optimization

## Candidate identity

- App: Gold AI (standalone; not Gold Quant AI)
- Version: 0.9.5
- Version code: 24
- Release stage: Stage 4.13
- Package: `com.goldai.mobile`

## Implemented changes

1. **Historical replay invalidation**
   - Rolling replay is now isolated in a dedicated Compose effect.
   - Its key includes the multi-timeframe candle snapshot, only the manual cost inputs that historical replay actually uses, and the completed-M5 time bucket.
   - The key intentionally excludes the live news-filter toggle. Historical replay already disables the news filter because there is no timestamped historical calendar archive.
   - Spot quote refreshes and News calendar refreshes no longer trigger historical replay.
   - Duplicate replay calls were removed from the multi-timeframe refresh coroutine and the general signal-analysis effect.
   - The replay engine, 36-point cap, outcome resolution and qualification thresholds are unchanged.

2. **Outlook recomposition**
   - Completed M5 candle filtering is memoized per candle snapshot and M5 completion bucket.
   - Recent-day candle selection, raw price-action summary, high/low and percentage change are memoized from that completed-candle window.
   - Freshness and session labels continue to use the current clock/session state.

3. **Live Chart recomposition**
   - Raw price-action context and candle high/low extrema are memoized per selected candle snapshot.
   - Existing chart drawing, zones, market structure, timeframe selectors and freshness gates are unchanged.

4. **Release metadata**
   - Market-data and economic-calendar User-Agent identifiers updated to v0.9.5.
   - Persistent signing configuration, application ID and storage keys are unchanged.

## Regression tests

- Same candle/cost inputs within one M5 bucket produce the same replay key.
- New candle data invalidates the key.
- Relevant spread/slippage changes invalidate the key when the cost filter is enabled.
- News-filter-only changes do not invalidate the key.
- Changes to unused cost inputs do not invalidate the key while the cost filter is disabled.
- A new M5 completion bucket invalidates the key.

## Preserved safeguards

- Analysis and paper-research only.
- No broker order execution.
- Public XAUUSD spot/OHLC remains indicative reference data, not Market4You bid/ask or tick data.
- Existing signal qualification, market-data freshness, anomaly and multi-timeframe gates remain unchanged.
- Existing local paper journal, app identity, release signing and in-place update compatibility remain unchanged.

## Verification

- GitHub Actions run #164 (`48984999340`) passed the complete unit-test, debug APK, signed release APK, persistent signing-key preparation and full source ZIP packaging pipeline.
- The signed release APK and complete source archive were uploaded as workflow artifacts.
- An explicit APK signature, ZIP alignment and package/version metadata verification step has been added to the final Stage 4.13 build workflow; its run result is pending.
- Physical-device checks remain required before final release acceptance, including in-place update from v0.9.4 Build 23 and confirmation that the local paper journal and settings remain intact.
