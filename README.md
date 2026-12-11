# Gold AI

Android-first XAUUSD market-analysis and paper-research app.

- App name: **Gold AI**
- Package: `com.goldai.mobile`
- Version: `0.4.1` (versionCode 5)
- Android: API 26+
- Stack: Kotlin, Jetpack Compose, GitHub Actions

## Six main sections

1. **Outlook** — reference spot quote, 24-hour range derived from M5 candles, raw price-action context and market status.
2. **Signals** — WAIT-first signal monitor, validated candle-quality diagnostics and actual journal records. Qualified BUY/SELL engine remains reserved for later validation stages.
3. **Live Chart** — M1, M5, M15, M30, H1, H4 and D1 reference chart selectors; H4 is aggregated from hourly candles.
4. **Tools** — position sizing, risk, pip value, reward/risk and local paper-trade journal.
5. **Stats** — win rate, wins/losses, net pips and profit factor calculated only from user-recorded and manually closed journal entries.
6. **News** — USD high/medium-impact events from the public Forex Factory weekly JSON feed.

## Stage 3.1 — Quantitative data foundation

- Canonical M1, M5, M15, M30, H1, H4 and D1 timeframe definitions.
- Pure Kotlin OHLC validation, chronological sorting and duplicate-timestamp consolidation.
- Rejects invalid OHLC values, negative/non-finite volume and candle timestamps too far in the future.
- Reports recent/delayed/stale candle age, potential short data gaps, rejected records and minimum analysis history.
- H4 candles are aggregated only from four consecutive, completed H1 bars; partial and still-forming H4 buckets are excluded.
- Automated JUnit tests run in GitHub Actions before APK compilation.
- Responsive metric rows are constrained for narrow phone screens. Freshness labels describe candle timestamp age and are not a signal-freshness guarantee.
- This foundation does not generate trading signals and does not claim broker-grade tick data.

## Data sources and limitations

- XAUS public API: `https://xaus.com/api/` — no API key required. Spot is indicative XAU/USD mid-market data, not broker bid/ask or a Market4You execution quote. Chart intervals can be proxy-based/delayed. Respect source caching and rate limits.
- Economic calendar: `https://nfs.faireconomy.media/ff_calendar_thisweek.json` — public weekly feed. Event times are converted to the device timezone. Confirm critical releases against official issuers; calendar schedules can change.
- The app refreshes in the foreground. Continuous background operation is not claimed.
- No fake prices, fabricated signals, sample win-rate figures or guaranteed profitability claims.

## Update-safe installation

The package name remains `com.goldai.mobile` and versionCode increases with each update. To allow Android to install future releases over the previous version, every release must use the same persistent signing key.

The GitHub Actions workflow builds a debug APK for testing and a signed release APK when these two repository Actions secrets are configured:

- `GOLD_AI_KEYSTORE_BASE64`
- `GOLD_AI_KEYSTORE_PASSWORD`

Add them under **Settings → Secrets and variables → Actions → New repository secret**. Do not commit the keystore or passwords to this public repository. Install the signed `Gold-AI-release-apk` artifact as the ongoing update channel. A previously installed debug build signed with a different key may require a one-time uninstall before the first signed release; future signed releases with this same key can update in place.

## Free build

Open **Actions → Gold AI Android APK**. A push to `main` starts a build automatically. Download:
- `Gold-AI-release-apk` (after signing secrets are configured)
- `Gold-AI-debug-apk` (testing only)
- `Gold-AI-full-source` (complete source ZIP)

All standard Android compilation is done with GitHub Actions; no laptop or paid build service is required.


## Development status

- Stage 3.1: quantitative candle-data foundation and diagnostics.
- Stage 3.2 onward: market structure, liquidity, price zones, multi-timeframe confluence, signal scoring and validation are not yet implemented.

## Release verification

For each update, verify the latest GitHub Actions run. Install the `Gold-AI-release-apk` artifact only when the workflow confirms that the signed release build succeeded; the debug artifact is for testing and is not the update-safe release channel.
