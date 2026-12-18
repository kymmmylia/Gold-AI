# XAUS provider clarification request — Gold AI Stage 4.30

**Purpose:** Obtain a written API contract clarification before Gold AI relies on XAUS chart data for live directional analysis or builds a push transport around it.

**Current status:** Draft only. Not sent. Do not treat the questions below as provider-confirmed facts.

## Email draft

**Subject:** Clarification request: XAU/USD chart candle timestamps, freshness and streaming API

Hello XAUS Support Team,

We are integrating the public XAUS XAU/USD API into a mobile market-analysis application. We have reviewed your published API documentation and would appreciate clarification on the chart and intraday data contract so that we can handle freshness and completed candles correctly.

Could you please clarify the following?

1. For `GET /api/v1/chart`, what exactly does `points[].t` represent for each intraday interval: candle open time, candle close time, or another observation timestamp? Please confirm whether it is always Unix seconds in UTC.
2. Is the final point in a chart response a forming candle or a completed candle? Is there a field or query option that explicitly identifies completion state, or requests completed candles only? On 18 December 2026 the 01:25 UTC M5 high and close changed between receipts at 01:36:47 and 01:39:32 UTC while the final raw timestamps were 01:26:00 and 01:29:02. Can the row preceding the last point still be forming, and how do clients identify when revisions end?
3. Are all intraday OHLC timestamps guaranteed to align to the requested interval boundaries? If not, what timestamp alignment and session rules should clients apply?
4. What is the precise scope of the chart response's `data_state` object? Does it describe the underlying OHLC candles themselves, the upstream chart source, or only the current core gold spot price?
5. The v1.8 changelog defines `updated_at` as response creation time. On 18 December 2026 UTC we saw three fresh M5 responses with `age_seconds` zero and `as_of` equal to the final point, 607–668 seconds before response creation. Which clock does the reported age measure, and what delay should clients expect for the underlying OHLC series?
6. What are the cache TTL and expected update cadence for each chart interval, especially 1m, 5m and 15m? Does the 20-requests-per-minute limit apply across all chart intervals and symbols per client IP?
7. Could you provide the official XAU/USD market session calendar, including weekend close/reopen, daily maintenance, holidays, daylight-saving changes and any expected gaps in each timeframe?
8. Which upstream source(s) provide the chart OHLC and intraday sample series? Are any intervals proxy-derived or mixed-provenance?
9. Do you offer an authenticated WebSocket or other streaming/tick endpoint for XAU/USD bid/ask updates? The public REST documentation we reviewed does not describe one. If a streaming interface exists, could you share its documentation, authentication requirements, message schema, timestamps, sequence/replay behaviour, rate limits and any service-level expectations?
10. Are the published prices indicative mid-market reference rates only, or is there a separate broker-specific bid/ask feed available for applications that need to compare prices with a broker?

In our independent integration checks, we observed repeated chart responses where the HTTP response was recent and `data_state` reported `fresh`, while the final M5 point was several minutes older and not aligned to a 300-second boundary. We are not assuming the cause; we want to confirm the intended semantics before changing any client behaviour.

We will preserve the raw timestamps and will not infer candle completion, shift timestamps or synthesize OHLC values without a documented contract.

Thank you for your help.

Best regards,
Gold AI Integration Team

## Evidence context to attach if useful

Latest independent cross-endpoint QA: [GitHub Actions run 49310468777](https://github.com/kymmmylia/Gold-AI/actions/runs/49310468777).

The observed sample at 14:34:20 UTC recorded:
- Spot age: 80.00 seconds.
- First-party intraday tail age: 244.24 seconds.
- Chart M5 tail age: 683.48 seconds.
- Chart `data_state.status=fresh`, reported age 0, chart `as_of` 683.48 seconds old, and no usable `updated_at`.
- Three sequential M5 final-point grid offsets: 177, 110 and 235 seconds.

These are our observed responses at that time, not an assertion about the provider's internal system or SLA.

## Integration decision until answers arrive

- Keep XAUS REST as the current reference/fallback only.
- Do not describe XAUS as a tick stream.
- Do not use SignalR to disguise or rebroadcast stale XAUS data as live.
- Keep the existing Gold AI stale-data and WAIT safeguards unchanged.
- Do not switch to Biquote/ScoreCM or another provider without separate validation and explicit user approval.
