# Gold AI Stage 4.19.3 — BUY/SELL/WAIT Decision Consistency

## Scope and release identity
- Application: standalone Gold AI Android app.
- Package: `com.goldai.mobile`.
- Candidate: v0.10.7, versionCode 36.
- Release stage: Stage 4.19.3 only.
- Base: Stage 4.19.2 on main, v0.10.6, versionCode 35.
- Mode: XAUUSD analysis and paper research only; broker execution remains disabled.
- Gold Quant AI and NEXUS Quant AI are separate projects and are not modified.

## Audit findings
1. The MTF engine could calculate a directional weighted bias while simultaneously flagging opposing bullish/bearish timeframe evidence as a conflict. The MTF card showed the weighted direction even though the signal engine correctly held the final decision at WAIT.
2. Partial core timeframe data could still produce a provisional weighted direction. The signal engine blocked qualification later, but the dashboard/trace could show a directional candidate before the required H4/H1/M30/M15/M5 set was complete.
3. Delayed-but-structurally-ready candles were allowed in MTF context and could leave a directional candidate visible even though final signal qualification requires recent core data.
4. The Outlook screen contained a hardcoded WAIT card rather than displaying the same final signal snapshot shown on the Signals screen.
5. The decision trace could show a passing score while the final decision was WAIT, without a dedicated consistency check explaining that the score is only one gate. Its risk-plan check also treated WAIT as informational even if risk levels were accidentally retained.

## Implementation
1. Adds `MultiTimeframeConfluenceSnapshot.hasRecentCoreData`, requiring all five required timeframes to be ready with RECENT completed candles.
2. Adds `actionableBias`. The existing weighted `bias` remains available as raw research context, but actionable bias is NEUTRAL unless all five core timeframes are recent and no authoritative conflict is active.
3. Makes MTF conflict authoritative only when the complete required core set is recent. Partial or delayed context is reported as incomplete/delayed rather than a confirmed conflict.
4. Changes `SignalQualificationEngine` to derive BUY/SELL candidates from `actionableBias`, not raw weighted bias. Conflict, partial and delayed core data therefore produce no directional candidate and retain WAIT.
5. Adds shared `SignalDecisionConsistencyPolicy`. It validates that a directional final side matches its candidate, actionable MTF bias, complete core readiness and the existing qualification score threshold. It also rejects WAIT snapshots that still carry entry/SL/TP/R:R/target levels.
6. The policy returns a safe display side. A contradictory directional snapshot is displayed as WAIT in the dashboard, Qualified Signal card and decision trace; the underlying mismatch is shown as BLOCKED in diagnostics.
7. Updates the Outlook screen to display the actual validated final signal from the same app state as the Signals screen instead of a hardcoded WAIT. It also shows actionable MTF bias and the candidate separately.
8. Updates the MTF card to display actionable bias, while retaining raw weighted context with an explicit non-actionable explanation during conflict, incomplete or delayed conditions.
9. Changes the score diagnostic: a score at/above 75 with final WAIT is REVIEW, not PASS, and explains that score alone does not qualify a trade. WAIT risk-level leakage is BLOCKED.

## Regression coverage
- Complete, recent and conflict-free core timeframes expose the raw weighted bias as actionable.
- Confirmed MTF conflict produces NEUTRAL actionable bias while retaining the raw weighted context.
- Partial core data cannot produce an authoritative conflict or actionable bias.
- Delayed core data cannot produce actionable bias even when the structural rows are otherwise ready.
- A conflicting MTF snapshot cannot create a BUY/SELL candidate.
- Incomplete core context cannot create a directional candidate.
- A WAIT with a score above the existing threshold is explained as provisional/review, not a qualified signal.
- A directional side that conflicts with the candidate or actionable MTF bias is displayed as WAIT and blocked.
- A WAIT snapshot carrying entry, stop, target or risk/reward levels is blocked.

## Preserved behaviour
- Raw weighted MTF bias remains available for analytical context.
- Existing score component weights and calculations remain unchanged.
- Existing 65% MTF agreement threshold and 75/100 qualification threshold remain unchanged.
- Existing structure, BOS/CHoCH, displacement, zone, sweep, regime, risk-planning, cost and news rules remain unchanged.
- Existing six screens, UI theme, paper journal, package ID `com.goldai.mobile`, persistent release signing identity and analysis-only/no-broker-execution safeguards remain unchanged.
- Public-feed spot and OHLC data remain research references, not Market4You executable bid/ask prices.

## Candidate and acceptance
- Candidate: v0.10.7, versionCode 36, Stage 4.19.3.
- Unit tests, debug APK build, signed release APK build, APK signature/package verification and complete source ZIP packaging must pass.
- Physical Android installation and acceptance remain pending; do not mark the build device-verified until the user installs and checks it.
