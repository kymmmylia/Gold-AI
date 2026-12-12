# Gold AI Stage 4.7 — Economic Calendar Feed Reliability

## Scope

Stage 4.7 hardens the public Forex Factory weekly calendar feed used by Gold AI's News screen and optional high-impact USD news gate. It does not change price-action signal thresholds or broker execution.

## Request reliability

- The calendar endpoint uses explicit no-cache/no-store request headers and disables HttpURLConnection response caching.
- Concurrent identical calendar refreshes are coalesced through the existing single-flight coordinator; completed responses are not retained as a cache.
- Transient HTTP 408, 425, 429 and 5xx responses, plus supported transport failures, receive bounded retries. Permanent client errors and invalid payloads are not retried.
- A response whose HTTP Age or Date headers indicate an age greater than 30 minutes is rejected.
- The timestamp saved with a calendar snapshot is adjusted by the upstream response age when that age is available. A cached response therefore does not become artificially fresh merely because the phone just downloaded it.

## Parsing and event selection

- Parsing is a deterministic function that accepts a JSON body and an explicit current timestamp.
- Currency and impact labels are normalized.
- Only USD High/Medium events within the supported window (three hours in the past through eight days ahead) are retained.
- Malformed dates, empty titles, other currencies and unsupported impact levels are excluded.
- Duplicate events with the same timestamp, currency and normalized title are removed; remaining events are sorted chronologically.

## Freshness and user feedback

- A calendar snapshot becomes due for refresh after 15 minutes.
- A snapshot is fresh only when its last-successful-fetch timestamp is present, not future-dated and no older than 30 minutes.
- Calendar refresh runs while the News screen is open or the optional news filter is enabled. Re-entering News refreshes an overdue snapshot.
- The News screen shows NO DATA, FRESH or STALE, the age of the last successful snapshot, a refresh-in-progress hint, and a visible warning when refresh fails while the last successful events remain displayed.
- While the optional news filter is enabled, signal qualification is re-evaluated every 30 seconds against the current clock and saved calendar timestamp. Once the snapshot exceeds 30 minutes, the signal returns to WAIT even if a network refresh fails.
- The 15-minute loop is foreground-only. Android background refresh and 24/7 operation are not guaranteed.

## Tests added

- USD versus non-USD selection and High/Medium versus other impact levels.
- Event date window, malformed dates, empty feeds, chronological ordering and duplicate removal.
- Missing and future-dated freshness timestamps.
- Exact 15-minute refresh and 30-minute freshness boundaries.

## Release identity and preservation

- Candidate version: Gold AI v0.8.9; version code 18.
- Application ID remains com.goldai.mobile.
- Existing six primary screens, local paper journal, execution profile, persistent signing configuration and analysis-only/no-order-execution mode are preserved.
- No new strategy thresholds or signal evidence weights are introduced.

## Known limitations / device acceptance

- The public calendar is still an external weekly schedule feed; it is not a guarantee that every event time or revision is complete. Important releases should be verified with the issuing institution.
- HTTP Age/Date metadata may be absent. In that case the app sends no-cache/no-store requests and records the response receipt time; the provider's own upstream freshness cannot be independently proven.
- CI cannot validate actual network cache behaviour on every carrier/device. After a successful build, verify News refresh, stale/error presentation, the optional news filter and all six screens on a physical Android device.
- Confirm in-place update from v0.8.8 and retention of the local journal/execution profile before release.
