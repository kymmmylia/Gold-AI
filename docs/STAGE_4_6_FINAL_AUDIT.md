# Gold AI Stage 4.6 — Final Integration and Stress Audit

## Scope

Final integration audit for Gold AI v0.8.8 (version code 17). This stage validates the existing analysis-only pipeline and release contract; it does not add broker execution or claim missing ML components.

## Data and feed pipeline

1. Public XAUS spot and OHLC requests are handled through the existing request coordinator.
2. The single-flight coordinator shares concurrent identical requests and removes failed in-flight operations so later refreshes can retry.
3. Latest-request generations prevent an older response from overwriting a newer request for the same timeframe.
4. The retry policy retries transient transport/HTTP failures with bounded delays and avoids retrying permanent client errors.
5. QuantDataPipeline rejects malformed OHLC, invalid prices/volume and future timestamps beyond the configured clock-skew tolerance; it consolidates duplicate timestamps deterministically and sorts the surviving candles.
6. Candle freshness is measured against the device clock as time advances, not frozen at the moment a snapshot was fetched.
7. H4 aggregation requires four contiguous completed H1 bars and never promotes a partial/current H4 bucket.

## Signal and research pipeline

- Signal analysis uses completed M5 candles.
- H4 and H1 macro alignment is mandatory; at least one ready M30 or M15 confirmation is mandatory.
- Existing structure, displacement, volatility-expansion, entry-extension and structural stop checks remain in place.
- Stage 4.4 manual spread/slippage and high-impact USD news filters remain optional and fail closed when enabled but required inputs/data are missing or stale.
- Stage 4.5 deterministic OHLC regime classification remains active: trending, ranging, compression, transition and high volatility.
- Historical replay uses only candles completed at each historical decision time and reports regime-segmented counts.
- Historical replay applies the manual cost filter when enabled. Historical news blackout replay is not available because no timestamped historical calendar archive exists.

## Automated integration/stress coverage

- 6,000-candle OHLC normalization stress test with duplicate timestamps, out-of-order records and a future-dated bar.
- Regime metric sanity checks after large-series normalization.
- 420-candle rolling replay stress test with an 80-decision cap.
- Replay decision-count reconciliation against regime breakdown counters.
- Fail-closed integration test for missing M5 history, missing cost inputs and unavailable news calendar.
- Existing tests cover invalid candles, duplicates, data gaps, freshness, H4 aggregation, request ordering, single-flight behaviour, retries, signal expiry, macro alignment, mid-timeframe confirmation, cost calculations, news blackout boundaries and regime classification.

## Release contract

- Application ID: com.goldai.mobile.
- Version: 0.8.8; version code: 17.
- Existing persistent release signing key configuration is retained.
- Existing local journal and execution profile storage are preserved for in-place updates.
- Existing six primary sections remain: Outlook, Signals, Live Chart, Tools, Stats and News.
- App remains analysis-only and paper-research only. No live broker order execution is present.

## Known limitations / device acceptance

- The connected repository does not contain the original 28-feature ML model source or a trained model artifact.
- Public XAUS data is a reference mid-price feed, not a verified broker bid/ask or tick-level Market4You feed.
- No broker order execution is implemented.
- Android may suspend network work in the background; 24/7 background refresh is not guaranteed.
- CI builds and tests code but cannot replace physical-device acceptance. After installation, manually verify navigation, chart rendering/refresh, Tools settings persistence, News calendar behaviour, journal retention and in-place update from v0.8.7.
- Do not uninstall the previous app during an update if local journal data must be retained.
