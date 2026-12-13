# Gold AI — Stage 4.22 Market Data Reliability Audit

Candidate: v0.11.5 / versionCode 44  
Base release: v0.11.4 / versionCode 43  
Package: com.goldai.mobile  
Branch: stage-4.22-market-data-reliability

## Objective

Make the canonical six-timeframe market-data path fail closed when the recent completed-candle sequence contains missing intervals or conflicting duplicate OHLC records. Preserve historical diagnostics and existing recovery behaviour without fabricating market prices.

## Existing protections retained

- HTTPS public XAUUSD reference feed.
- Bounded response size and connection/read timeouts.
- Single-flight request coalescing and latest-request generation gate.
- Bounded transient retry policy and session-aware circuit breaker.
- Candle validation, chronological ordering, duplicate timestamp consolidation and completed-candle freshness.
- H4 aggregation only from complete, contiguous H1 buckets.
- Public spot versus completed M5 close consistency check.
- Existing stale-feed, anomaly, MTF-conflict, decision-consistency and structural risk-plan gates.

## Implemented changes

### 1. Recent completed-candle gap detection
- CandleDataQuality now records recentMissingCandles.
- The recent window is the trailing six intervals ending at the latest completed candle for that timeframe.
- Only gaps that the existing bounded gap detector classifies as short potential missing-bar gaps are counted.
- Gaps outside this recent window remain visible in potentialMissingCandles and warnings, but do not block a current setup indefinitely.
- Still-forming bars are excluded from the recent completed-candle integrity window.

### 2. Conflicting duplicate OHLC detection
- Duplicate timestamps continue to be consolidated deterministically using the last valid record.
- The pipeline now compares duplicate open, high, low and close values before replacement.
- A timestamp is counted as conflicting when any OHLC field differs. Volume-only changes do not create a conflict.
- conflictingDuplicateCandles records total conflicting timestamp count; recentConflictingDuplicateCandles records only conflicts in the trailing completed-candle window.
- A conflict on a still-forming candle is not considered part of the completed-candle window until that candle has completed.

### 3. Explicit feed-integrity policy
- Adds CandleFeedIntegrityPolicy and statuses for clean data, recent gaps, conflicting duplicates, combined faults, missing evidence and timeframe mismatch.
- The policy is pure Kotlin and does not fetch, interpolate, backfill or invent candles.

### 4. Multi-timeframe fail-closed integration
- Each MTF row carries its feed-integrity result.
- A recent gap or conflicting duplicate in any required H4/H1/M30/M15/M5 feed prevents that timeframe row from being ready.
- The MTF snapshot becomes non-actionable and returns a specific integrity message until a clean provider snapshot is received.
- H4 aggregation also carries recent integrity faults from its H1 source series into the derived H4 quality snapshot, so source conflicts are not hidden by aggregation.
- Historical gaps outside the recent window remain diagnostic and do not block otherwise clean recent data.
- The existing optional M1 refinement remains optional.

### 5. Feed-health diagnostics
- Feed health now distinguishes recent candle gaps, conflicting duplicate OHLC records and combined integrity faults.
- Messages explicitly state that directional analysis remains at WAIT until a clean provider snapshot is received.

## Regression coverage added

- Recent gap is counted in the trailing completed-candle window.
- Historical gap remains diagnostic but does not block a clean recent window.
- Conflicting duplicate completed OHLC timestamp is detected.
- Identical duplicate OHLC timestamp is consolidated without a false conflict.
- A conflicting duplicate on a still-forming candle does not enter the completed-candle integrity window.
- Feed-integrity policy covers clean, gap, conflict, combined, missing-data and timeframe-mismatch states.
- MTF readiness and actionable bias are blocked by a recent required-timeframe gap.
- A historical gap outside the recent window does not block MTF readiness.
- A recent conflicting duplicate blocks MTF readiness.
- Final point-in-time signal qualification returns WAIT for a recent required-timeframe gap.
- Feed-health diagnostics report recent gaps and conflicting duplicates separately.

## Signal and product invariants

The following remain unchanged:
- BUY / SELL / WAIT decision model, score weights and direction rules.
- 65% minimum MTF agreement.
- 75/100 qualification threshold and existing regime-specific gates.
- Entry, stop-loss, take-profit and independent risk-plan validation logic.
- Six main screens, paper journal, app package identity and persistent release signing identity.
- Analysis / paper-research only. Broker order execution remains disabled.

## Recovery behaviour

No synthetic candle repair is performed. Existing bounded retries, request coalescing, request-generation checks, session-aware refresh cadence and circuit-breaker recovery remain active. When a recent integrity fault is found, directional analysis stays at WAIT until the provider returns a complete, consistent snapshot.

## Release gate

The candidate must pass the complete Gradle unit-test suite, debug/release builds, APK signature and package-identity verification, signing continuity, ZIP packaging and SHA-256 checks before release. Physical-device verification of feed-gap detection, network interruption recovery and screen responsiveness remains a separate user-side test.
