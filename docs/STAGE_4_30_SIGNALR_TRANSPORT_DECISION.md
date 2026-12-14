# Stage 4.30 — SignalR transport feasibility and architecture decision

**Status:** Design approved for investigation. No SignalR package, backend, provider switch, deployment, or production connection has been implemented by this document.

**Product boundary:** Gold AI only — `kymmmylia/Gold-AI`, Android package `com.goldai.mobile`. Keep Gold AI separate from Gold Quant AI. Analysis/paper-research only; broker order execution remains disabled.

## Decision summary

**Yes: ASP.NET Core SignalR is a suitable downstream push transport for Gold AI, provided a trustworthy upstream market-data stream and a hosted backend exist.** It is not a market-data provider, does not create ticks, and cannot make stale or cached upstream data realtime.

The recommended design is:

`licensed/provider or broker-authorized stream → backend collector/validator → ASP.NET Core SignalR Hub → Android SignalR client → existing Gold AI validation and analysis pipeline`

Keep the current REST adapter as a separately identified fallback/reference path until a new provider is explicitly approved and passes the same integrity gates. Do not label a SignalR connection itself as proof of market-data freshness.

## Repository audit at commit `bf90a49603924b176e2a0a8c92cb835f4d7f4f11`

The reviewed implementation shows:

- `MarketDataRepository.kt` connects directly from Android to `https://xaus.com` using `HttpURLConnection`.
- Spot and OHLC are fetched over REST; the repository validates timestamps, provider state, chart rows, completed candles, retries, single-flight requests and circuit-breaker state.
- `MainActivity.kt` calls `fetchSpotQuote()` and `fetchCandleSnapshot()` on `Dispatchers.IO`; its foreground refresh loops are controlled by the existing market polling policies.
- `app/build.gradle.kts` has no SignalR dependency. The repository tree has no backend/server project or SignalR Hub.
- The app already declares Android INTERNET and ACCESS_NETWORK_STATE permissions and has minSdk 26.

Therefore, this is not a matter of adding a SignalR dependency alone. A compatible backend and upstream feed adapter are required before the Android client has a real endpoint to connect to.

## Upstream data limitation found

The published [XAUS API documentation](https://xaus.com/api/) currently states:

- Spot is continuously refreshed but cached at the edge for 60 seconds.
- The first-party intraday series records one price point every five minutes; it is not OHLC.
- The chart endpoint returns OHLCV points with `t` expressed in Unix seconds and has a limit of 20 requests per minute per IP.
- XAUS describes its prices as indicative mid-market reference rates, not tradable quotes.
- The public API documentation reviewed here does not document a WebSocket/tick-stream endpoint. This needs direct provider confirmation; do not assume that no private/partner stream exists.

This matches the current evidence problem: wrapping XAUS REST responses in SignalR would only rebroadcast the same cached/delayed data. It would not fix the observed stale/off-grid M5 tails, establish candle-open/close semantics, or provide broker bid/ask parity.

## Proposed architecture

### 1. Upstream adapter (server only)

Create a provider-neutral interface such as `IMarketFeedProvider`. The first production adapter must use a documented, permitted upstream source:

1. Preferred: an authorized XAUUSD streaming quote source that supplies bid/ask and source timestamps.
2. Alternative: a broker-authorized, read-only quote bridge if the broker explicitly permits it. It must not expose order placement.
3. REST-only sources remain fallback/reference sources at their documented cache and rate-limit cadence; they must not be described as tick streams.

Keep provider credentials and tokens in server-side secret storage/environment variables. Never embed provider secrets or broker credentials in the APK.

### 2. ASP.NET Core backend

A single-instance ASP.NET Core LTS service is sufficient for the first pilot; do not add a paid managed SignalR service or multi-node backplane without explicit approval.

Suggested responsibilities:

- A hosted `BackgroundService` maintains the upstream provider connection or performs provider-compliant REST refreshes.
- Validate symbol, source identity, provider timestamp, server receipt timestamp, price range, sequence/order, duplicate handling and provider status before broadcast.
- Publish through `IHubContext<MarketDataHub, IMarketDataClient>` from outside the Hub.
- Expose an authenticated snapshot/resynchronization endpoint or Hub method.
- Provide a health endpoint showing upstream state separately from downstream SignalR connection state.

Microsoft documents the supported server pattern: register SignalR, map the Hub, and publish from a hosted background worker through `IHubContext`. See [SignalR background services](https://learn.microsoft.com/en-us/aspnet/core/signalr/background-services).

### 3. SignalR event contract

Every event must retain provider time and server receipt time as separate values. Never replace the source timestamp with the time the backend sent the message.

**QuoteUpdate**

- `symbol` (must identify XAUUSD)
- `bid`, `ask`, and `mid` only when supplied/calculated from the same validated bid/ask snapshot
- `provider` and `sourceId`
- `providerTimestampUtc`
- `serverReceivedUtc`
- monotonic `sequence`
- `status` / `isStale`

Do not manufacture bid/ask from an indicative mid price.

**CandleUpdate**

- `symbol`, `timeframe`
- raw provider timestamp and its documented meaning (open time or close time)
- OHLCV
- `provider`, `sourceId`
- `providerTimestampUtc`, `serverReceivedUtc`
- monotonic `sequence`
- explicit completion state: `FORMING`, `FINAL`, or `UNKNOWN`

Only a provider-confirmed `FINAL` candle may enter the existing completed-candle analysis path. `UNKNOWN` remains non-actionable. Do not floor/round timestamps, infer completion from transport arrival, discard irregular rows silently, or synthesize OHLC.

**FeedHealth**

- upstream provider state, connection state, last provider timestamp, last receipt time, current data age and reason
- distinguish upstream outage/staleness from a healthy SignalR socket carrying stale data

**Snapshot / resynchronization**

- latest validated quote and candles, each with the same source/time metadata
- current sequence watermark per symbol/timeframe
- server snapshot timestamp

### 4. Android integration

Add a dedicated `SignalRMarketDataTransport` behind a provider-neutral interface; do not place SignalR logic inside `SignalQualificationEngine`.

- Connect only to the authenticated HTTPS SignalR Hub.
- Use the official Microsoft Java client compatible with the selected ASP.NET Core server. Microsoft documents Android support from API 16; Gold AI's minSdk 26 is compatible.
- The documented Java client limitations include no Server-Sent Events or transport fallback. Design for WebSockets availability and retain an explicit REST fallback path.
- Implement bounded exponential backoff with jitter, connection-state reporting, ping/timeout handling and manual restart handling. Do not assume a dropped mobile connection will restore itself.
- After every reconnect, obtain a fresh snapshot and sequence watermark before accepting incremental messages. Detect sequence gaps, duplicates and out-of-order events.
- Reject old/future provider timestamps and stale data using the existing policies.
- Feed accepted data into the existing `QuantDataPipeline`, `SpotOhlcConsistencyPolicy`, `LiveSignalIntegrityPolicy` and canonical signal evaluation. Do not bypass them.
- Keep current 30-second pre-close and 90-second spot freshness gates, scoring weights, MTF rules, session rules and risk thresholds unchanged.

Microsoft's [SignalR Java client documentation](https://learn.microsoft.com/en-us/aspnet/core/signalr/java-client) confirms Android support and documents the transport limitations.

## 24/7 requirement — important distinction

A server-side collector can remain online independently of the phone, subject to its host, provider connection and service availability. That is different from keeping an Android SignalR socket alive 24/7.

Android may suspend or kill background processes and network activity. Gold AI's current foreground polling pauses when the Activity is backgrounded; its optional scheduled monitor is not a continuous streaming connection. For alerts while the app is closed, a later design should use server-side monitoring plus Firebase Cloud Messaging (FCM), not rely on a permanent phone socket. Any change to that product scope requires its own tests and approval.

## Rollout plan

| Substage | Work | Exit evidence |
| --- | --- | --- |
| 4.30-S1 | Obtain provider answers and choose a permitted upstream source | Written timestamp, completion, cadence, rate-limit and streaming contract |
| 4.30-S2 | Build isolated backend collector and typed SignalR Hub | Unit/integration tests with deterministic fake feed; health and snapshot endpoints |
| 4.30-S3 | Connect Android client behind a disabled-by-default feature flag | Connect/disconnect/reconnect, auth, sequence-gap, duplicate and snapshot-resync tests |
| 4.30-S4 | Integrate accepted events with existing repository and integrity gates | No regression in existing signal logic; stale/malformed/out-of-order data remains WAIT |
| 4.30-S5 | Provider and real-device soak test | Repeated fresh bid/ask and completed candles across documented session transition; phone network-loss/recovery evidence |

Do not add the SignalR client to the production build or enable it by default until a real Hub URL, upstream provider contract, authentication and hosting decision exist.

## Explicit non-changes

- No provider switch.
- No production SignalR endpoint or backend deployment.
- No paid hosting, paid API or managed SignalR service.
- No APK dependency or Android source change in this feasibility substage.
- No changes to Gold AI signal scoring, thresholds, MTF engine, risk rules, journal or premium UI.
- No broker order execution.
- No claim of tick-level or 24/7 mobile streaming until proven.

## Acceptance checklist

- [ ] Provider confirms a real streaming feed or a documented REST cadence and candle contract.
- [ ] Data license/terms permit server-side collection and redistribution to the user's app.
- [ ] Hosting and ongoing cost are approved before deployment.
- [ ] Hub authentication, TLS, authorization and rate limits are tested.
- [ ] Quote and candle event schemas preserve provider and server timestamps separately.
- [ ] Sequence gap, duplicate, out-of-order, stale, future timestamp and reconnect recovery tests pass.
- [ ] Android WebSocket-only limitation and REST fallback are tested on real networks.
- [ ] Existing 30-second and 90-second safeguards and all signal regressions pass.
- [ ] Physical-phone acceptance passes before production enablement.


## Upstream provider evaluation

The Stage 4.30-S1 source-linked comparison is maintained in docs/STAGE_4_30_S1_PROVIDER_EVALUATION.md. Current first no-subscription candidate is FXCM Java/ForexConnect, subject to written confirmation of retail XAUUSD access and Malaysia/private-app terms. Twelve Data is the paid alternative (individual Pro from USD 99/month for full WebSocket; bid/ask WebSocket documentation conflict unresolved). Markets4you MT5 EA bridge is the broker-parity alternative but requires an always-on desktop/VPS. No provider is selected or switched.
