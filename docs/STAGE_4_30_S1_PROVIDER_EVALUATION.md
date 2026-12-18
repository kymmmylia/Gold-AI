# Stage 4.30-S1 — XAUUSD upstream provider evaluation

**Review date:** 14 December 2026  
**Status:** Research pass complete; provider selection and live credential test are still pending.  
**Product:** Gold AI only — com.goldai.mobile. This is not Gold Quant AI.

## Executive decision

SignalR remains a suitable downstream push transport, but the upstream provider must be solved first. The current XAUS feed is not suitable as the sole real-time trading-analysis source because its documented spot cache and five-minute sampled intraday series do not meet a continuously streaming tick requirement, and the chart feed's M5 timestamp/completion contract remains unresolved.

**Best no-subscription candidate to test first:** FXCM's Java or ForexConnect API using a demo account, subject to written confirmation that XAUUSD streaming and historical candles are enabled for the user's jurisdiction/account and permitted for this private app. FXCM publishes free API options with demo/live credentials and quote rates up to 2–3 updates per second per symbol. This is a candidate, not an approved production provider.

**Best simple vendor-agnostic alternative:** Twelve Data XAU/USD commodity feed. It has a documented WebSocket price stream and intraday candles, but full WebSocket access requires Pro (currently shown at USD 99/month for an individual plan); its public WebSocket documentation and support FAQ conflict on whether bid/ask is available. Do not subscribe until Twelve Data confirms the actual XAU/USD payload and terms.

**Best broker-price parity option:** a read-only Markets4you MT5 Expert Advisor bridge, if Markets4you confirms that this is permitted. It would provide the closest match to the broker's own quotes, but needs an always-on desktop MT5 terminal or VPS; this conflicts with the phone-only / zero-additional-cost goal unless the user already has suitable infrastructure.

No provider switch, paid plan, account creation, backend, or Android code change is authorized by this research note.

## 1. Current XAUS source — retain only as reference/fallback

Official documentation: https://xaus.com/api/

Documented behaviour:

- XAU/USD spot is continuously refreshed but cached at the edge for 60 seconds.
- The first-party intraday series records one price point every five minutes; it is not OHLC.
- Chart endpoint returns OHLCV points with Unix-second t, but the public contract does not define the final point's open/close meaning or explicitly guarantee final-candle status.
- The chart endpoint is rate-limited to 20 requests per minute per IP.
- XAUS states that its prices are indicative mid-market reference rates, not tradable quotes.

The latest Gold AI evidence run https://github.com/kymmmylia/Gold-AI/actions/runs/49310468777 observed three M5 chart tails 615.78–683.06 seconds old and 110/177/235 seconds off the 300-second grid, even though the responses reported fresh / age zero. Keep the existing 30-second pre-close and 90-second spot freshness safeguards and WAIT fail-closed behaviour. Do not normalize timestamps or synthesize OHLC.

**Decision:** XAUS may remain a separately labelled historical/reference fallback, but it is not accepted as the sole primary real-time XAUUSD source for directional signals.

## 2. FXCM Java / ForexConnect — strongest no-subscription candidate

Official sources:
- https://www.fxcm.com/markets/algorithmic-trading/market-data/
- https://www.fxcm.com/au/algorithmic-trading/market-data/

Published details:

- FXCM says its FX/CFD feeds are aggregated in real time to provide the best available bid and offer per symbol.
- The market-data page describes live streaming through API and historical prices/candles for FX and CFD symbols.
- Its API comparison lists Java and ForexConnect as free, requiring demo or live credentials, with Windows/macOS/Linux support and up to 2–3 updates per second per symbol. FIX is listed as free only with a 5,000 account balance and supports up to 250 updates per second.
- XAUUSD appears in FXCM's published instrument coverage for its premium sentiment/volume datasets. The general feed covers CFDs, but this does not by itself prove that the exact XAUUSD symbol is enabled on the retail Java/ForexConnect API for every country/account.

**Advantages:** no separate API subscription is listed for Java/ForexConnect; live bid/offer data is described; a Linux server can host the collector; 2–3 updates/second is sufficient for Gold AI's M1/M5 analysis and smooth quote updates, subject to real-feed tests.

**Unresolved before selection:**

1. Is XAUUSD available through the Java or ForexConnect live quote stream for a Malaysia-registered demo account?
2. Does the stream provide bid, ask and provider timestamps for every update?
3. Are historical XAUUSD candles available through the same API, and which timeframes and history depth?
4. Are the API and feed free for a personal/private Android app, and can a server-side collector relay the data to that same user's device?
5. Are there any country, account, session, symbol, connection or redistribution restrictions?

**Recommendation:** request written confirmation and then test a demo account. Do not treat the API's published general CFD coverage or the premium XAUUSD list as proof that the retail stream is enabled for this user.

## 3. Twelve Data — technically promising, paid full-stream candidate

Official sources:
- https://twelvedata.com/markets/300755/commodity/xau-usd
- https://twelvedata.com/commodities
- https://twelvedata.com/docs/websocket/websocket-getting-started
- https://support.twelvedata.com/en/articles/5194610-websocket-faq
- https://twelvedata.com/pricing
- https://support.twelvedata.com/en/articles/12520817-forex-api-v2

Published details:

- XAU/USD is listed as a Gold Spot / US Dollar commodity aggregate. Commodity data is shown as real-time, with intraday history from 1 minute to 8 hours and 24/7 availability on the commodity page.
- The commodity page advertises minutely REST updates and 170 ms average WebSocket streaming latency.
- WebSocket documentation provides a real-time price event with a Unix timestamp and includes an XAU/USD sample containing price, bid and ask.
- However, the WebSocket FAQ currently says bid/ask and OHLC are not offered through WebSocket. This is a material documentation conflict; obtain written confirmation of the actual XAU/USD payload before designing the feed adapter.
- Pricing currently shows Basic at USD 0, Grow starting USD 29/month, and Pro starting USD 99/month. Commodity market data is not included in Basic; it is available from Grow. Full WebSocket access requires at least the individual Pro plan (or business Venture plan); Basic/Grow only have 8 trial WebSocket credits. The Pro 610 tier includes 500 WebSocket credits.
- Individual plans are for personal/internal use: data must stay with the user or their own company/institution and not be shown outside. A publicly distributed product or data displayed to other users requires a business plan.

**Advantages:** clear XAU/USD commodity listing, 1-minute+ historical candles, a WebSocket price stream, and a single provider for tick-style price events plus candle history.

**Risks:** full WebSocket subscription cost, bid/ask documentation conflict, and the need to confirm whether the commodity WebSocket stream uses the same symbol contract and timestamp semantics as the XAU/USD example. Do not assume the advertised average latency is a guaranteed SLA.

**Recommendation:** keep as the paid fallback candidate only. Do not buy a plan until the user explicitly approves the recurring cost and Twelve Data confirms the XAU/USD bid/ask/timestamp payload.

## 4. Markets4you MT5 bridge — best broker parity, but not phone-only

Official source: https://www.markets4you.com/en/metatrader5-platforms/

The official platform page confirms MT5 real-time mobile quotes and support for Expert Advisors, but the reviewed public pages do not provide a documented retail REST or WebSocket market-data API.

A custom, read-only MT5 Expert Advisor could forward the broker's XAUUSD bid/ask ticks and completed bars to a secure collector. This would likely give the closest match to the broker's own quotes, but it requires an always-on MT5 terminal on a Windows desktop or VPS, a secure authenticated outbound bridge, and written confirmation that this data forwarding is allowed. The mobile MT5 app alone is not a documented API bridge.

**Recommendation:** do not build this path unless the user confirms an always-on PC/VPS is available and Markets4you confirms permission. It is not the default for the phone-only, free-build requirement.

## 5. OANDA — not selected

OANDA documents a streaming price endpoint that sends at most four price updates per second per instrument. However, the v20 API requires a v20 account and its own documentation explicitly excludes OANDA Global Markets accounts. OANDA's Malaysia-facing site markets XAU/USD, but that does not prove that the account available to a Malaysian resident is eligible for the v20 API. Do not build around OANDA without written confirmation of the user's account division and API eligibility.

Sources:
- https://developer.oanda.com/rest-live-v20/introduction/
- https://developer.oanda.com/rest-live-v20/pricing-ep/
- https://www.oanda.com/bvi-my/cfds/instruments/xau-usd/

## 6. Comparison and recommendation

| Candidate | Live XAUUSD stream | Bid/ask certainty | Cost indication | Fit |
| --- | --- | --- | --- | --- |
| XAUS | No tick stream documented; spot cached 60 s | Indicative mid only | Free | Reference/fallback only |
| FXCM Java / ForexConnect | Published live feed; exact retail XAUUSD access must be confirmed | FXCM says best bid/offer; exact XAUUSD retail payload must be tested | API listed free with demo/live credentials | First no-subscription candidate |
| Twelve Data | WebSocket price stream documented | Conflicting docs; support FAQ says no bid/ask | Full WS Pro from USD 99/month | Paid fallback |
| Markets4you MT5 EA bridge | Broker MT5 quotes; needs desktop terminal/VPS | Broker quote, if confirmed | No API price established; VPS may cost | Best broker parity, not phone-only |
| OANDA v20 | Streaming API documented | Account/instrument-specific | API account required | Eligibility uncertain for Malaysia |

**Recommended next action:** request FXCM confirmation first, then run a read-only demo-feed test. Compare its XAUUSD timestamps and prices against the user's Markets4you MT5 quote for at least one full active trading session. Keep both feeds labelled separately; never blend their OHLC or silently switch signal inputs.

If FXCM cannot provide the exact XAUUSD retail stream or terms, ask Twelve Data to resolve its bid/ask WebSocket documentation conflict and obtain the exact personal plan cost before considering it.

## 7. S1 exit criteria

- [ ] Provider confirms Malaysia account eligibility and XAUUSD symbol access.
- [ ] Written confirmation of bid/ask or mid-only payload, provider timestamp meaning, update cadence and connection/session behaviour.
- [ ] Written confirmation of API terms for private app use and server-side relay to the user's own device.
- [ ] Historical OHLC availability, timeframe support, bar timestamp meaning and forming/final candle semantics verified.
- [ ] API rate limits, connection limits, outage/reconnect rules and any recurring fees recorded.
- [ ] Live demo test compares provider ticks against Markets4you MT5 without merging prices.
- [ ] Provider selection and any subscription/hosting cost explicitly approved by the user.

**No production provider switch until all relevant checks pass and the user explicitly approves.** Stage 4.30 remains PARTIAL. Stage 4.31 remains on hold.

## 8. Implementation guardrails

After S1 is approved, S2 may implement an isolated ASP.NET Core collector and typed SignalR Hub using deterministic fake-provider tests first. Do not enable a real upstream adapter until credentials and permission exist. The collector must preserve provider timestamp, server receipt timestamp, sequence, source identity, quote type and candle completion state.

The Android client must remain analysis-only, use the existing canonical market-data and signal-integrity pipeline, and keep the 30-second pre-close / 90-second spot freshness safeguards. A healthy SignalR socket carrying stale upstream data must still display UNVERIFIED and keep BUY/SELL withdrawn to WAIT.

No broker order endpoints, order execution, invented ticks, synthetic OHLC, timestamp rounding or provider mixing are permitted.


## 9. User approval and FXCM demo-only test boundary — 14 December 2026

The user explicitly approved testing FXCM Java/ForexConnect as a separate read-only demo source, with no production-provider switch and no paid subscription. This does not approve a live account, paid API, paid hosting, VPS, or broker order execution.

The FXCM demo test setup and gates are in [`docs/FXCM_DEMO_TEST_SETUP.md`](FXCM_DEMO_TEST_SETUP.md). An SDK-independent policy and unit tests were added in `FxcmDemoFeedPolicy.kt`. It pins the Demo environment and XAU/USD, preserves provider and local receipt timestamps separately, rejects invalid/crossed/future/missing/stale quotes, and blocks order operations. It is not a live SDK connection.

The next required user-side inputs are: a free FXCM demo account, the EULA applicable to the assigned branch, and the official ForexConnect SDK archive. Do not request credentials in chat or commit them. Only after the SDK archive is supplied can the Android native/JAR integration be compiled and the actual demo XAU/USD symbol/feed be tested. XAUS remains unchanged and FXCM stays test-only.


### Reference break observations on 14 December UTC

XAUS marked all three responses fresh. The prior tails disappeared in later histories. Receipt times straddle the [ScoreCM reference break](https://www.scorecm.com/en/insights/news/forex/updated-trading-hours-due-to-us-daylight-saving-time), but all tail timestamps precede it. No XAUS calendar follows from this observation.

| Receipt UTC | Raw M5 tail UTC | Offset seconds | Age seconds |
|---|---|---:|---:|
|21:57:02|21:45:54|54|668.46|
|21:59:48|21:48:57|237|651.95|
|22:02:35|21:50:56|56|699.47|

Each M1, M15 and M30 response had one off-grid point, H1 had five. D1 ended at 05:00 UTC. Do not assume midnight alignment. Biquote reported open at 22:00:15 with a 136.45-second-old tick from 21:57:59. The latest completed close remained 21:55 and the forming bar did not advance between 21:57:05 and 22:00:16. Freshness and rollover failed despite 21 matching complete H4 buckets. No production calendar or feed changes.

Obtain XAUS candle-open, finality and session documentation and repeated fresh aligned samples. Capture post-break recovery, investigate the 4 December D1 gap with H4 evidence and compare synchronized Markets4you bid/ask if available. Verify Builds 54 and 55 separately on a physical phone. FXCM remains a free read-only demo experiment pending official ForexConnect SDK, private demo setup and EULA. Never commit credentials or switch providers without approval.


## 18 December 2026 MYT • Stage 4.30 PARTIAL • Build 55

[QA commit b027d1c4111fc629f8e198c7ce71d0f3581dfd2b](https://github.com/kymmmylia/Gold-AI/commit/b027d1c4111fc629f8e198c7ce71d0f3581dfd2b) adds response timing diagnostics and tests for old, future, malformed, missing, null and recovered timestamps. All 56 Python tests passed in [feed QA](https://github.com/kymmmylia/Gold-AI/actions/runs/50191819806/artifacts/17180417986). The [XAUS v1.8 changelog](https://xaus.com/api/) identifies updated_at as response creation time. Neither the Unix-second format nor response recency proves candle opening time or finality.

| 18 Dec receipt UTC | Raw M5 tail UTC | Response age at receipt (s) | Tail age at creation (s) | Grid offset (s) |
|---|---|---:|---:|---:|
| 00:23:20 | 00:12:04 | 27.36 | 649.053 | 124 |
| 00:26:06 | 00:15:47 | 13.17 | 606.763 | 47 |
| 00:28:53 | 00:16:46 | 59.51 | 667.856 | 106 |

All three reported fresh with age zero, and as_of equalled the tail. In all three pair comparisons the earlier final point was absent inside the later range. D1 exceeded the 300-second response age limit twice, then returned within it with a 00:17:33 UTC tail. Do not assume a daily boundary or repair timestamps.

[Earlier recovery probe](https://github.com/kymmmylia/Gold-AI/actions/runs/49418832166/artifacts/16824550362) at fe29109e8433b19f246366561a8c3a0d96a47906 passed 53 Python tests. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/49418840812) passed. The probe takes a second sample even after an initial failure. On both 14 and 17 December UTC, the adjacent Biquote M5 opens were 21:55 and 23:00. Twelve windows were absent. Consecutive closes grew from 4 to 5 on the first observation pair and 16 to 17 on the second. Both pairs failed 30-bar continuity despite tick and candle progression. A reference break overlap cannot authorize a gap waiver or establish XAUS hours.

Keep XAUS and WAIT. Hold Stage 4.31. Check continuity after 30 new closes and retain the historical gap. Obtain written XAUS finality, alignment and session rules and fresh aligned samples. Synchronized Markets4you comparison, 4 December D1 investigation, FXCM demo prerequisites and separate Build 54 and 55 phone tests remain pending. The clarification draft remains unsent. No Android source, provider, signing or signal changes.

[Build 55 emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50191826618) passed navigation and chart. The off-grid 00:28:37 UTC M5 close was UNVERIFIED with N/A. The first monitor emulator disconnected during a swipe and the isolated monitor rerun passed. The APK remains from signed Android run 49396533564.


## 18 December 2026 • 09:42 MYT • Stage 4.30 PARTIAL

Build 55 v0.12.6 (55), com.goldai.mobile. Android sources and signed APK from [49396533564](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/artifacts/16811027676) are unchanged. The checks below are QA-only. Times below are UTC.

### Recovery and closed history

[Run 50200945190](https://github.com/kymmmylia/Gold-AI/actions/runs/50200945190/artifacts/17183764738) at `7622b11b65db8031ff5ec71e4610b756983b36ea` passed 61 Python tests. The Biquote sample at the 01:25 close had 29 consecutive closed bars and failed recent continuity. The 01:30 close reached 30 and passed its sample checks. The pair remained rejected because the first sample failed. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50200952125) passed.

[Run 50202564640](https://github.com/kymmmylia/Gold-AI/actions/runs/50202564640/artifacts/17183688873) at `1800339abb3d4e43255e276ec01edd4c87461956` passed 62 Python tests. The 01:35 and 01:40 closes reached 31 and 32, passing the candidate pair. In each pair 99 shared Biquote closed bars showed no OHLC changes, omissions or backfills in the overlap. The comparison excludes forming bars and requires at least 30 shared closed rows. Rolling out of the recent window does not erase the 12 missing M5 slots from 22:00 to 23:00 on 17 December. The underlying reason remains unverified. XAUS and Biquote quote times differed by 68 and 37 seconds, so price differences of 0.048163% and 0.018764% are descriptive only.

### XAUS finality remains unverified

| Receipt | Last raw point | Offset from M5 grid (s) | Point age on receipt (s) |
|---|---|---:|---:|
|01:25:17|01:14:53|293|624.24|
|01:28:03|01:17:36|156|627.71|
|01:30:50|01:19:59|299|651.17|
|01:36:47|01:26:00|60|647.00|
|01:39:32|01:29:02|242|630.48|
|01:42:18|01:32:02|122|616.00|

All reported fresh. Within each series the previous tail disappeared inside the later response range. The 01:15 row changed in the first series. In the second series, 1,131 exact timestamps were shared per comparison. The 01:25 row changed high and close between receipts 01:36:47 and 01:39:32. The raw final points were respectively 60 and 242 seconds ahead of that row. No further change was observed between the last two receipts. This observation does not establish whether the provider regarded the row as closed. Never drop the newest point or use its predecessor as proof of finality.

Keep WAIT and hold 4.31. Obtain the provider's written finality, delay, open-time and session contract. The updated clarification draft is unsent. Verify repeated aligned samples, investigate the 4 December D1 gap with the 16:00 H4 witness, and compare synchronized Markets4you bid/ask if available. FXCM demo prerequisites and separate physical checks for Builds 54 and 55 remain pending. No provider, scoring, session or signing changes.

[Emulator replay 50202572030](https://github.com/kymmmylia/Gold-AI/actions/runs/50202572030) passed the Android input verification, monitor, navigation and chart jobs.


## 18 December 2026 • Daily gap investigation • Stage 4.30 PARTIAL

Gold AI v0.12.6 (55), com.goldai.mobile. The [signed Build 55](https://github.com/kymmmylia/Gold-AI/actions/runs/49396533564/artifacts/16811027676) is unchanged. These checks only assess QA evidence. All timestamps below are UTC.

- [Rolling history](https://github.com/kymmmylia/Gold-AI/actions/runs/50231899293/artifacts/17197969596) at `0238beaf670319ec5cb33c34990540772f6f4b71` passed 65 Python tests. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50231904944) passed. The audit checks up to 30 days preceding the last closed D1 open. Requested history limits are upper bounds. Only 192 M30 and 168 H1 closed bars came back, with inadequate coverage of 4 December. H4 returned 180 closed bars, including five on 4 December and zero on 5 December.
- [Date-range check](https://github.com/kymmmylia/Gold-AI/actions/runs/50233440792/artifacts/17199110754) at `27f6fe0e10193971ac65e31bcbc26ab1ceba81da` passed 66 Python tests. [Emulator replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50233447756) passed. The probe used the [documented range parameters](https://biquote.io/docs/) from 3 December 00:00 to 7 December 00:00. Both H4 and D1 histories included rows before and after 4 December. Five closed H4 bars opened from 00:00 through 16:00 that day, yet there was no D1 bar. H1 and M30 were inconclusive in this run. No prices or raw bars are included in this diagnostic.

The reason for the inconsistent daily coverage is unknown. Do not treat every gap as a closure, fabricate a missing daily candle or transfer a candidate schedule to XAUS.

On 18 December, XAUS M5 had adjacent timestamps 04:20 and 05:00, leaving seven intervening grid positions absent in the 05:26:38 sample. The 05:10 close field changed and the 05:15 high and close fields changed. The second run observed further revisions to the 05:25 row. None of these timestamp labels establishes finality.

[Range diagnostics](https://github.com/kymmmylia/Gold-AI/actions/runs/50234868269/artifacts/17200070797) at `de4740a0090197973557a30865a719300fdc46bc` passed 67 Python tests. The bounded H1 and M30 queries returned empty arrays, which cannot prove absence of trading. The repeat independently found the same five H4 and zero D1 observations. Biquote passed the M5 candidate check with 99 shared closed bars. Daily coverage remains unresolved.

XAUS marked all three responses fresh. At 05:47:20, 05:50:06 and 05:52:53 the M5 tails were respectively 65, 272 and 123 seconds off-grid and 675.42, 634.67 and 650.07 seconds old. All retained the 04:20 to 05:00 timestamp gap. Keep WAIT and hold 4.31. Verify XAUS session rules, delay and finality in writing, check for historical backfill and require fresh aligned samples. Biquote needs a documented explanation of D1 sourcing and intraday retention. Synchronized Markets4you comparison, FXCM demo prerequisites and separate Build 54 and 55 phone acceptance remain pending.

[Verified APK replay](https://github.com/kymmmylia/Gold-AI/actions/runs/50234873074) passed Android input, navigation, monitor and chart checks.
