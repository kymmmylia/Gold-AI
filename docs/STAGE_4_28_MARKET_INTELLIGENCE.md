# Gold AI Stage 4.28 — Market Intelligence

## Objective

Provide one concise, explainable market-context summary on the Outlook screen by combining evidence already calculated by the standalone Gold AI app. Stage 4.28 is a presentation and decision-explainability layer; it does not introduce another trading strategy or change signal qualification.

## Implemented

- A pure Kotlin `MarketIntelligencePolicy` combines:
  - estimated UTC session state;
  - public spot quote freshness;
  - completed M5 candle freshness and spot/OHLC consistency;
  - H4/H1/M30/M15/M5 readiness, conflict and hierarchy alignment;
  - deterministic M5 regime classification;
  - existing BUY/SELL/WAIT decision consistency.
- Outlook now displays a Market Intelligence card with six evidence fields: SESSION, SPOT, M5 OHLC, MTF, REGIME and DECISION.
- The card shows a headline, concise explanation and primary reason for the highest-priority condition.
- A provisional trend or directional MTF context is never promoted to a qualified BUY/SELL. Only the existing signal engine's already-qualified and internally consistent decision can be shown as qualified.
- The card distinguishes missing/stale/unverified data from actual MTF conflict and from market-regime context.
- The public-data limitation is explicit: spot and OHLC are sourced from the XAUS public reference service. Their comparison is not independent provider consensus and is not a broker execution quote.
- The market-data User-Agent and app release metadata are updated to v0.12.4 / Build 53.

## Priority order

1. Estimated weekend/daily session break — show reference-only context.
2. Missing or stale spot quote — data review.
3. M5 freshness and spot/OHLC consistency — data review or divergence.
4. Required core MTF readiness and integrity — incomplete, unconfirmed or conflict.
5. M5 regime — high volatility, compression, trending, ranging or transition.
6. Existing signal consistency and qualification result.

This priority order affects only the summary card. Existing signal safeguards remain authoritative and unchanged.

## Regression tests

- Open-session trending context with a provisional BUY candidate remains WAIT when the existing signal is not qualified.
- Estimated weekend closure takes priority over otherwise recent reference data.
- Stale spot and stale M5 evidence produce DATA REVIEW.
- Spot/M5 divergence produces PRICE DIVERGENCE.
- MTF conflict and incomplete core timeframe evidence remain blocking.
- High volatility is shown as context, not as a trade instruction.
- An invalid directional risk plan cannot be described as qualified.
- A valid, internally consistent directional result is reported as qualified only when it comes from the existing signal snapshot.

## Preserved safeguards

- BUY/SELL/WAIT strategy and evidence scoring remain unchanged.
- Existing 65% weighted MTF agreement and 75/100 qualification threshold remain unchanged.
- Existing H4/H1 macro → M30/M15 confirmation → M5 setup hierarchy remains unchanged; M1 remains optional.
- Existing spot freshness, candle freshness, anomaly, recent gap, conflicting duplicate, replay parity and risk-plan checks remain authoritative.
- No new background polling, provider, synthetic candles, fabricated performance figures or broker execution is added.
- Existing local paper journal and update-compatible app identity/signing configuration are preserved.
- The existing Astra six-screen UI is retained; the new card is added to Outlook.

## Gold Quant AI separation

The standalone Gold AI repository does not contain the separate Gold Quant AI 28-feature engine/model. Stage 4.28 does not import, merge, rename or modify Gold Quant AI. No 28-feature functionality is claimed for this release.

## Release candidate

- App: Gold AI
- Version: 0.12.4
- Version code: 53
- Package: `com.goldai.mobile`
- Base: Stage 4.27, v0.12.3 Build 52
- Mode: analysis / paper research only
- Broker execution: disabled

Automated build, tests, signing continuity, emulator update smoke test, archive integrity and final physical-device acceptance are separate release gates. A successful CI run does not replace the user's phone-side acceptance.
