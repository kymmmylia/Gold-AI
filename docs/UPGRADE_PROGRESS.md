# Gold AI Android upgrades
Work on gold-ai-upgrades only. Base df69c0f11bc62bdbdb7c26047eec69cdec467881 (signed premium Build 47).
## Stage 4.23 • 0.11.9 Build 48
Implemented separate scroll state on tab changes, immediate interval isolation, coalesced concurrent refreshes, grouped chart fetches, cached display calculations and frame-aware startup. Actions 49182574231 at 6ad8110 passed build, regression, signing/package verification and API 34 upgrade smoke from Build 47. Includes Stage 4.23 advanced MTF validation from e74fa4c, preserving the premium design from df69c0f. No additional change to trading rules. Real phone and extended performance checks remain open for Stage 5.
## Stage 4.24 • 0.12.0 Build 49
One bottom navigation bar with selected tab semantics, responsive header, Outlook quote, Signals card, scrolling chart intervals, tool version details, journal empty states and calendar loading/error counts. Retain premium artwork, gold and teal. No analysis, storage or key changes.
Actions 49184857429 at 30aa070 passed build, regression and 48 → 49 smoke. Standard and 1.3× captures reviewed, source and delivery hashes checked. Four original user references unavailable for exact comparison. Physical phone, extended monitoring and visual acceptance remain open.
## Stage 4.25 • 0.12.1 Build 50
Build 49 showed 0.79% vs 0.30% tolerance, correctly WAIT. No original paired timestamps, so cause remains unresolved. Both references are XAUS and can represent different moments. No price substitution or threshold widening.
Require a price timestamp, reject future and regressing quotes, mark failed refreshes untrusted. Restrict live snapshots to bars complete at request start so cached partial data cannot become a close. Block missing M5 closes, estimated break overlap and integrity faults. Display UTC pair, signed time gap, absolute difference and tolerance in Live Chart. Use existing foreground circuit-controlled recovery, with open-session comparison retries at up to once per minute under normal scheduling.
Actions 49191606103 at c73ff03 passed regression and 49 → 50 smoke after emulator disconnect and job retry. Delivery hashes checked. Paired captures showed 324s skew and a stale quote on retry. Physical device, sustained feed and session-transition monitoring remain for Stage 5.
## Stage 4.26 • 0.12.2 Build 51
See STAGE_4_26_SIGNAL_AUDIT.md. Correct OHLC trend scoring and M5 open/close comparison. Validate component totals, required rows, risk geometry, news, costs and regime before publishing. Preserve raw feed conflicts, combine hourly anomaly evidence, distinguish limited baselines and suppress untrusted zone overlays.
The original 28-feature model specification and source remain missing as documented in README. Do not claim model parity or import from another project. Check this commit's Actions regression, signed 50 → 51 smoke, source and hashes. Physical phone and long-duration verification remain open.
## Next
4.27 interactive chart, then 4.28–4.33, Stage 5 audit and Stage 6 release. Keep com.goldai.mobile analysis only.
