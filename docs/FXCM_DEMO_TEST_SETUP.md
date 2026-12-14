# FXCM Demo Feed — Gold AI read-only test setup

**Scope:** Gold AI only. FXCM is a separate demo test source. XAUS remains the current/reference source. No paid subscription, no production switch, no order execution.

## Current implementation status

The repository now contains an SDK-independent, unit-tested FXCM demo quote validation boundary:

- Demo environment pinned to `Demo`.
- XAU/USD symbol allow-list only.
- Bid/ask must be finite, positive and not crossed.
- Provider timestamp and local receipt timestamp are kept separately.
- Future, missing and stale provider timestamps are rejected.
- Existing 90-second spot freshness ceiling is preserved.
- Midpoint is derived from the validated bid/ask pair for the app's spot-price interface.
- Explicit operation allow-list blocks order placement, modification, cancellation and position closing.

This is not yet a live FXCM connector. The proprietary ForexConnect SDK binaries and an FXCM demo login are not present in the repository or CI. The adapter will not be enabled until the official SDK is available and the user's demo account is ready.

## What FXCM confirms publicly

- FXCM lists Java and ForexConnect APIs as free, with live feeds and historical prices; demo or live credentials are required. The comparison page lists up to 2–3 updates per second per symbol for Java and ForexConnect.
- FXCM's ForexConnect repository says the EULA must be signed before use, a Trading Station II account is required, and the SDK supports Android and other platforms.
- FXCM's published demo page advertises virtual funds and live data under demo conditions.
- FXCM's public ForexConnect `AvailableSymbols.md` lists XAU/USD historical data. This does not by itself prove that XAU/USD is enabled for live quotes on the specific demo account; that must be checked after login.

## User setup required before live test

1. Open an FXCM demo/practice account using your true country of residence and your own email. The official demo page is https://www.fxcm.com/markets/open-demo/. If Malaysia is not available in the form, contact FXCM support for the correct demo branch rather than entering a false residence.
2. Complete the FXCM software/API EULA required for ForexConnect. The official ForexConnect README links the EULA form at https://www.fxcm.com/uk/forms/eula/; use the EULA instructions applicable to the demo branch FXCM assigns to you.
3. Download the official ForexConnect SDK from FXCodeBase: https://fxcodebase.com/wiki/index.php/Download. The official SDK README says the Android samples and libraries are supplied with the SDK package.
4. Provide the downloaded SDK archive in this conversation if you want it integrated into Gold AI. Do not upload your username/password, account number, session ID, PIN, API secret or any other credential into GitHub or this chat.
5. After the secure in-app demo login screen is implemented, enter credentials locally on your device. Do not send the password to me.

## Live test sequence after SDK is supplied

1. Compile the SDK adapter against the official Android SDK and native libraries for the app's supported ABI(s).
2. Connect with `connectionName=Demo` and HTTPS host `https://www.fxcorporate.com/Hosts.jsp`.
3. Read the FXCM Offers table and confirm that the exact instrument returned by the demo server is XAU/USD (symbol aliases may be normalized only after the raw symbol is retained).
4. Subscribe to offer/table updates and capture bid, ask, `O2GOfferRow.getTime()`, `isTimeValid()`, local receipt time and connection state.
5. Reject invalid/stale/future quotes using `FxcmDemoReadOnlyPolicy`.
6. Compare updates and timestamp age against the user's Markets4you MT5 XAUUSD quote without merging the feeds.
7. Fetch historical candles separately. Preserve the SDK's candle timestamps and bid/ask OHLC. Do not classify the final candle as completed or feed it to the signal engine until timeframe/timezone/finality semantics are verified.
8. Run a session soak test including network loss, reconnect and market reopen.

## Hard boundaries

- Do not call FXCM order, trade, position, stop, limit, deposit or withdrawal APIs.
- Do not persist credentials in source code, GitHub, logs or unencrypted preferences.
- Do not route FXCM quotes into the production signal engine yet.
- Do not change XAUS as the current source.
- Do not add paid data, hosting, VPS or subscription.
- Do not claim the FXCM feed is live, connected or accepted until a real demo session produces captured evidence.


### Callback lifetime

The SDK-independent FxcmDemoQuoteSession must only receive a confirmed Demo connection. Capture its token in that session’s listener and use the same token for quote and disconnect callbacks. Clear the connection on loss. A later connection starts empty. Read current with the local epoch time in milliseconds to enforce expiry. A repeated provider time and identical bid/ask cannot extend freshness. This helper has no SDK calls, subscriptions, persistence or production routing.
