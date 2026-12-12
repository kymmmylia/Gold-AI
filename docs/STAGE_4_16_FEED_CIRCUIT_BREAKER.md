# Stage 4.16 — Market Feed Recovery Protection

## Candidate identity
- App: Gold AI (standalone; not Gold Quant AI)
- Version: 0.9.8
- Version code: 27
- Release stage: Stage 4.16
- Package: `com.goldai.mobile`

## Scope
Protect public-feed refreshes from repeated request cycles when a provider is unavailable or returns malformed data. Keep the existing public XAUS spot/chart and Forex Factory calendar sources, freshness validation and WAIT-first signal safeguards.

## Implemented design
1. **Per-feed isolation**
   - One circuit key for the spot quote.
   - A separate circuit key for each candle timeframe.
   - A separate circuit key for the economic calendar.
   - A failure in one feed cannot block the other feeds.

2. **Failure threshold**
   - Existing bounded transient HTTP/transport retries run inside one fetch cycle.
   - The circuit breaker counts failed fetch cycles, not individual retry attempts.
   - Three consecutive failed cycles open the affected circuit. State is in-memory for the current app process and resets after process restart; cooldown state is not persisted across app restarts.

3. **Progressive recovery**
   - First open: 90-second cooldown.
   - Failed half-open probe: 180-second cooldown.
   - Subsequent failures increase cooldown to a 300-second maximum.
   - After cooldown, one recovery probe is allowed at a time.
   - Success closes and resets the circuit.

4. **User diagnostics**
   - Circuit-open errors include a human-readable retry delay. Spot, selected candle/multi-timeframe and quote recovery details are passed to the existing Live Feed Integrity card; calendar failures remain visible in the News screen.
   - Existing Live Feed Integrity card displays the recovery message for selected chart or multi-timeframe feed failures.
   - Existing stale-data labels and WAIT/fail-closed signal qualification remain authoritative.

5. **Regression coverage**
   - Circuit opens only after the configured number of failed fetch cycles.
   - Cooldown blocks requests until expiry.
   - Only one half-open probe can run concurrently.
   - Failed probes increase the cooldown; successful probes reset it.
   - Independent feed keys maintain independent circuit state.

## Compatibility and safeguards
- Package ID remains `com.goldai.mobile`.
- Existing persistent release-signing identity is retained; the release APK is intended to update the prior signed app in place.
- No endpoint, feed source, signal threshold, chart timeframe, journal schema or paper-trading behavior is changed.
- All six screens and existing functionality are retained.
- Analysis and paper research only; broker order execution remains disabled.
- No Gold Quant AI repository, package ID or source is changed.
- This is a process-local network recovery safeguard, not a guarantee that public feeds are available 24/7 or that quotes are broker-executable.

## Verification
- CI must pass the full unit/regression suite, debug APK build, signed release APK build, APK signature verification, ZIP alignment, package/version metadata check and full source ZIP packaging.
- Physical-device acceptance remains pending: simulate provider outages, wait through cooldown, verify single recovery probe, confirm recovery resets the circuit and confirm no stale directional signal survives a failed refresh.
