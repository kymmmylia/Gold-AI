import unittest
from unittest.mock import patch
from biquote_probe import bounded_daily_check, daily_gap_audit, history_snapshot, compare_history, closed_run, activity, transition_context, compare_quotes, coverage_snapshot, fetch_xaus_quote
from datetime import datetime, timezone

from biquote_probe import parse_utc, parse_bar, summarize_bars, aggregate_h1_to_h4, compare_h4_buckets


def stamp(epoch):
    return datetime.fromtimestamp(epoch, timezone.utc).isoformat().replace("+00:00", "Z")


def bar(epoch, is_open=False, **overrides):
    row = {
        "openTime": stamp(epoch),
        "open": 100.0,
        "high": 102.0,
        "low": 99.0,
        "close": 101.0,
        "isOpen": is_open,
    }
    row.update(overrides)
    return row


class BiquoteProbeTests(unittest.TestCase):
    def test_parse_utc_accepts_utc_zulu_timestamp(self):
        self.assertEqual(parse_utc("2026-12-14T10:00:00Z"), 1797242400)

    def test_parse_utc_rejects_timestamp_without_timezone(self):
        with self.assertRaises(ValueError):
            parse_utc("2026-12-14T10:00:00")

    def test_parse_utc_rejects_fractional_candle_seconds(self):
        with self.assertRaises(ValueError):
            parse_utc("2026-12-14T10:00:00.500Z")

    def test_parse_bar_requires_boolean_is_open(self):
        with self.assertRaises(ValueError):
            parse_bar(bar(1797242400, is_open="false"))

    def test_parse_bar_rejects_off_grid_timestamp_by_preserving_it(self):
        parsed = parse_bar(bar(1797242527, is_open=True))
        self.assertEqual(parsed["open_epoch"] % 300, 127)

    def test_summarize_bars_checks_forming_bar_is_latest(self):
        start = 1797241500
        rows = [bar(start + i * 300) for i in range(30)]
        rows.append(bar(start + 30 * 300, is_open=True))
        result = summarize_bars(rows, start + 30 * 300 + 20)
        self.assertEqual(len(result["closed"]), 30)
        self.assertEqual(len(result["open_bars"]), 1)
        self.assertTrue(result["open_bar_is_latest"])
        self.assertFalse(result["off_grid"])
        self.assertFalse(result["duplicates"])
        self.assertFalse(result["recent_gaps"])

    def test_summarize_bars_detects_duplicate_timestamps(self):
        start = 1797241500
        rows = [bar(start + i * 300) for i in range(30)]
        rows.append(bar(start + 29 * 300))
        result = summarize_bars(rows, start + 30 * 300)
        self.assertTrue(result["duplicates"])

    def test_summarize_bars_detects_off_grid_forming_bar(self):
        start = 1797241500
        rows = [bar(start + i * 300) for i in range(30)]
        rows.append(bar(start + 30 * 300 + 127, is_open=True))
        result = summarize_bars(rows, start + 30 * 300 + 140)
        self.assertEqual(len(result["off_grid"]), 1)
        self.assertEqual(result["off_grid"][0] % 300, 127)


    def test_submicrosecond_fraction_must_not_be_truncated(self):
        with self.assertRaises(ValueError):
            parse_utc("2026-12-14T10:00:00.0000001Z")

    def test_forming_bar_required_adjacent_and_current(self):
        now = 1797242400
        closed = bar(now - 300)
        for offset in (None, -300, 300, 600):
            rows = [closed] if offset is None else [closed, bar(now + offset, True)]
            self.assertFalse(summarize_bars(rows, now)["current_forming_bar"])
        rows = [closed, bar(now, True)]
        for age, expected in ((-1, False), (0, True), (299, True), (300, False)):
            self.assertEqual(summarize_bars(rows, now + age)["current_forming_bar"], expected)

    def test_comparison_rechecks_both_ages_and_recovers(self):
        now = 1797242400
        for valid, left, right, expected in ((False, 1, 1, False), (True, 91, 1, False),
                (True, 1, 91, False), (True, -1, 1, False), (True, 90, 0, True)):
            sample = dict(checks_passed=valid, tick_time_epoch=now-left, tick_mid=100)
            quote = dict(fresh=True, price=100, as_of_utc=stamp(now-right))
            result = compare_quotes(sample, quote, now)
            self.assertEqual("absolute_price_difference_percent" in result, expected)

    def test_negative_or_non_finite_reported_age_is_not_fresh(self):
        now = 1797242400
        for age in (-1, True, "NaN", "inf", 0):
            data = dict(price_as_of=stamp(now), spot_usd_oz=100,
                        data_state=dict(status="fresh", age_seconds=age))
            with patch("biquote_probe.get_json", return_value=(200, data)), patch("time.time", return_value=now):
                self.assertEqual(fetch_xaus_quote()["fresh"], age == 0)

    def test_interval_failure_does_not_hide_next_interval(self):
        now = 1797242400
        def get(base, path):
            key = path.split("interval=")[1].split("&")[0]
            if key == "1m":
                raise TimeoutError()
            if key == "15m":
                key = "1h"
            return 200, dict(symbol="XAUUSD", interval=key, bars=[bar(now-1800), bar(now, True)])
        with patch("biquote_probe.get_json", side_effect=get), patch("time.time", return_value=now):
            result = coverage_snapshot()
        self.assertEqual(len(result), 7)
        self.assertIn("error", result["1m"])
        self.assertIn("error", result["15m"])
        self.assertTrue(result["30m"]["current_forming_bar"])
        self.assertEqual(result["1h"]["off_grid"], 1)


    def test_gap_observations_preserve_exact_endpoints_and_scorecm_context(self):
        start = int(datetime(2026, 12, 14, 21, 0, tzinfo=timezone.utc).timestamp())
        result = summarize_bars([bar(start), bar(start + 7200)], start + 10800, 3600)
        gap = result["gap_observations"][0]
        self.assertEqual(gap["from_open_utc"], "2026-12-14T21:00:00+00:00")
        self.assertEqual(gap["to_open_utc"], "2026-12-14T23:00:00+00:00")
        self.assertEqual(gap["missing_window_start_utc"], "2026-12-14T22:00:00+00:00")
        self.assertEqual(gap["missing_window_end_utc"], "2026-12-14T23:00:00+00:00")
        self.assertEqual(gap["missing_intervals_estimate"], 1)
        self.assertTrue(gap["overlaps_scorecm_daily_break_utc_context_only"])

    def test_gap_before_scorecm_daily_break_is_not_classified_as_overlap(self):
        start = int(datetime(2026, 12, 14, 20, 0, tzinfo=timezone.utc).timestamp())
        result = summarize_bars([bar(start), bar(start + 7200)], start + 10800, 3600)
        self.assertFalse(result["gap_observations"][0]["overlaps_scorecm_daily_break_utc_context_only"])

    def test_h1_to_h4_aggregation_requires_four_contiguous_completed_hours(self):
        start = int(datetime(2026, 12, 14, 0, 0, tzinfo=timezone.utc).timestamp())
        rows = [
            bar(start, open=100, high=103, low=99, close=102),
            bar(start + 3600, open=102, high=105, low=101, close=104),
            bar(start + 7200, open=104, high=106, low=100, close=101),
            bar(start + 10800, open=101, high=104, low=98, close=103),
            bar(start + 14400, open=103, high=105, low=102, close=104),
            bar(start + 18000, open=104, high=107, low=103, close=106),
            bar(start + 25200, open=106, high=108, low=104, close=107),
        ]
        result = aggregate_h1_to_h4(rows, start + 28800)
        self.assertEqual(len(result), 1)
        self.assertEqual(result[0]["open_epoch"], start)
        self.assertEqual(result[0]["open"], 100)
        self.assertEqual(result[0]["high"], 106)
        self.assertEqual(result[0]["low"], 98)
        self.assertEqual(result[0]["close"], 103)


    def test_multiday_weekend_gap_is_not_misclassified_as_daily_scorecm_break(self):
        start = int(datetime(2026, 12, 11, 21, 45, tzinfo=timezone.utc).timestamp())
        end = int(datetime(2026, 12, 13, 23, 0, tzinfo=timezone.utc).timestamp())
        result = summarize_bars([bar(start), bar(end)], end + 900, 900)
        self.assertFalse(result["gap_observations"][0]["overlaps_scorecm_daily_break_utc_context_only"])

    def test_h1_h4_comparison_uses_only_common_history_window(self):
        app = [
            dict(open_epoch=14_400, open=1, high=2, low=0.5, close=1.5),
            dict(open_epoch=28_800, open=1.5, high=2.5, low=1, close=2),
        ]
        direct = [
            dict(open_epoch=0, open=9, high=10, low=8, close=9),
            dict(open_epoch=14_400, open=1, high=2, low=0.5, close=1.5),
            dict(open_epoch=21_600, open=3, high=4, low=2, close=3.5),
            dict(open_epoch=28_800, open=1.5, high=2.5, low=1, close=2),
            dict(open_epoch=43_200, open=7, high=8, low=6, close=7.5),
        ]
        result = compare_h4_buckets(app, direct)
        self.assertEqual(result["shared_bucket_count"], 2)
        self.assertEqual(result["direct_h4_only_bucket_count"], 1)
        self.assertEqual(result["direct_h4_outside_h1_window_count"], 2)
        self.assertEqual(result["shared_bucket_exact_ohlc_matches"], 2)


    def test_transition_uses_independent_receipt_times_and_exact_boundary(self):
        first = dict(tick_received_utc="2026-12-14T21:59:59Z", ohlc_received_utc="2026-12-14T22:00:00Z")
        second = dict(tick_received_utc="2026-12-14T22:00:00Z", ohlc_received_utc="2026-12-14T22:00:01Z")
        result = transition_context(first, second)
        self.assertEqual(result["tick_received_utc"], "BREAK_START")
        self.assertEqual(result["ohlc_received_utc"], "NO_REFERENCE_BOUNDARY")

    def test_transition_missing_and_backwards_receipt_times_are_inconclusive(self):
        first = dict(tick_received_utc="2026-12-14T22:58:00Z")
        self.assertEqual(transition_context(first, None)["tick_received_utc"], "MISSING")
        for time, expected in [("22:57:00", "INCONCLUSIVE"), ("23:20:00", "INCONCLUSIVE"),
                               ("23:00:15", "BREAK_END")]:
            result = transition_context(first, dict(tick_received_utc="2026-12-14T"+time+"Z"))
            self.assertEqual(result["tick_received_utc"], expected)
            self.assertEqual(result["ohlc_received_utc"], "MISSING")


    def test_closed_run_after_break_preserves_recent_gap(self):
        rows = [bar(0), bar(3900), bar(4200), bar(4500, True)]
        summary = summarize_bars(rows, 4500)
        run = closed_run(summary, 4500)
        self.assertEqual(run["consecutive_closed"], 2)
        self.assertEqual(run["preceding_gap"], summary["recent_gaps"][0])
        self.assertEqual(run["preceding_gap"]["missing_intervals_estimate"], 12)

    def test_closed_run_rejects_unusable_history(self):
        for rows in ([], [bar(0), bar(0)], [bar(1)], [bar(0), {}], [bar(600)]):
            with self.subTest(rows=rows):
                self.assertEqual(closed_run(summarize_bars(rows, 600), 600)["status"], "INCONCLUSIVE")

    def test_activity_is_independent_of_acceptance(self):
        run = closed_run(summarize_bars([bar(0), bar(300, True)], 300), 300)
        self.assertIsNone(run["preceding_gap"])
        first = dict(closed_run=run, tick_time_epoch=300, latest_closed_open_epoch=0,
                     tick_source="test", checks_passed=False)
        second = dict(first, tick_time_epoch=600, latest_closed_open_epoch=300)
        self.assertEqual(activity(first, second), "TICK_AND_M5_ADVANCED")
        self.assertFalse(first["checks_passed"])
        self.assertEqual(activity(first, None), "INCONCLUSIVE")
        self.assertEqual(activity(first, dict(second, tick_source="other")), "SOURCE_CHANGED")
        for change in (dict(tick_time_epoch=300), dict(latest_closed_open_epoch=600),
                       dict(closed_run=dict(run, current_forming_bar=False))):
            self.assertEqual(activity(first, dict(second, **change)), "ADVANCE_NOT_CONFIRMED")


    def test_failed_first_sample_still_gets_second_observation(self):
        import biquote_probe as probe
        def sample(report, label, histories):
            passed = label == "after_rollover"
            probe.add_check(report, "recent_30_bar_continuity", passed, {}, label)
            return dict(checks_passed=passed, market_state="open", sampled_at_utc=stamp(300 if passed else 0),
                        cross_source_comparison={"status": "INCONCLUSIVE"})
        with (patch.object(probe, "get_json", return_value=(200, {})),
              patch.object(probe, "fetch_sample", side_effect=sample) as fetch,
              patch.object(probe.time, "sleep"), patch.object(probe, "coverage_snapshot", return_value={}),
              patch.object(probe, "compare_h1_h4_aggregation", return_value={}),
              patch.object(probe, "OUT") as out, patch("builtins.print")):
            probe.main()
            self.assertEqual(fetch.call_count, 2)
            self.assertIn('"status": "REJECTED"', out.write_text.call_args.args[0])


    def test_closed_history_rolls_forward_without_comparing_forming_prices(self):
        def snapshot(start, count):
            end = start + count * 300
            rows = [bar(t) for t in range(start, end, 300)] + [bar(end, True, close=101.5)]
            return history_snapshot(summarize_bars(rows, end), end)
        prior, later = snapshot(300, 31), snapshot(600, 31)
        self.assertEqual(compare_history(prior, later)["status"], "STABLE_OVERLAP")
        self.assertEqual(compare_history(prior, snapshot(900, 31))["status"], "INSUFFICIENT_OVERLAP")
        for bad in (None, prior, snapshot(12000, 31)):
            self.assertEqual(compare_history(prior, bad)["status"], "INCONCLUSIVE")

    def test_revisions_omissions_and_backfills_are_separate(self):
        prior = {t: (1, 3, 1, 2) for t in range(300, 10500, 300)}
        later = dict(prior)
        del prior[600]
        del later[900]
        later[1200] = (1, 4, 1, 2)
        later[10500] = later[300]
        result = compare_history(prior, later)
        self.assertEqual(result["status"], "CHANGED")
        for field, epoch in (("revised_utc", 1200), ("missing_utc", 900), ("backfilled_utc", 600)):
            self.assertEqual(result[field], [stamp(epoch).replace("Z", "+00:00")])

    def test_unusable_history_does_not_prove_stability(self):
        for extra in (bar(300), bar(1), {}, bar(0, high=0)):
            rows = [extra, bar(300), bar(600, True)]
            self.assertIsNone(history_snapshot(summarize_bars(rows, 600), 600))

    def test_thirtieth_close_restores_window_but_keeps_gap(self):
        for n in (29, 30, 31):
            now = 4200 + n * 300
            rows = [bar(300)] + [bar(t) for t in range(4200, now, 300)] + [bar(now, True)]
            summary = summarize_bars(rows, now)
            run = closed_run(summary, now)
            self.assertEqual(run["consecutive_closed"], n)
            self.assertEqual(run["preceding_gap"]["missing_intervals_estimate"], 12)
            self.assertEqual(bool(summary["recent_gaps"]), n < 30)


    def daily_result(self, rows, lower):
        now = 6 * 86400
        def get(base, path):
            key = path.split("interval=")[1].split("&")[0]
            return 200, dict(symbol="XAUUSD", interval=key, bars=lower(key))
        with patch("biquote_probe.get_json", side_effect=get), patch("time.time", return_value=now):
            return daily_gap_audit(summarize_bars(rows, now, 86400), now)

    def test_daily_gap_splits_days_and_keeps_exact_endpoints(self):
        result = self.daily_result([bar(86400), bar(345600)],
                                   lambda k: [bar(t) for t in (158400, 172800, 244800, 345600)])
        first, second = result["days"].values()
        self.assertEqual(first["4h"]["observed_closed"], 2)
        self.assertTrue(first["4h"]["fully_bracketed"])
        self.assertEqual(second["1h"]["observed_closed"], 0)
        self.assertTrue(second["1h"]["fully_bracketed"])

    def test_daily_gap_does_not_convert_short_history_or_failure_to_absence(self):
        def lower(key):
            if key == "30m":
                raise TimeoutError()
            if key == "1h":
                return [bar(172800), bar(172800)]
            return [bar(345600)]
        result = self.daily_result([bar(86400), bar(259200)], lower)
        row = next(iter(result["days"].values()))
        self.assertEqual(list(row), ["4h"])
        self.assertFalse(row["4h"]["fully_bracketed"])
        self.assertIn("error", result["sources"]["1h"])
        self.assertIn("error", result["sources"]["30m"])

    def test_daily_gap_rejects_unusable_source_and_recovers(self):
        for bad in ([], [bar(1)], [bar(86400), bar(86400)], [{}], [bar(518400)]):
            self.assertEqual(self.daily_result(bad, None)["status"], "INCONCLUSIVE")
        self.assertEqual(self.daily_result([bar(86400), bar(172800)], None)["status"],
                         "NO_GAPS_IN_WINDOW")
        result = self.daily_result([bar(86400), bar(259200)], lambda k: [bar(172801)])
        self.assertEqual(result["status"], "INCONCLUSIVE")


    def test_range_check_rejects_unbounded_and_wrong_interval_responses(self):
        def get(base, path):
            self.assertIn("&from=1970-01-02T00:00:00Z&to=1970-01-06T00:00:00Z", path)
            key = path.split("interval=")[1].split("&")[0]
            rows = [bar(86400), bar(259200)]
            if key == "30m":
                rows.append(bar(518400))
            if key == "1h":
                key = "4h"
            elif key == "4h":
                rows.insert(1, bar(172800))
            return 200, dict(symbol="XAUUSD", interval=key, bars=rows)
        with patch("biquote_probe.get_json", side_effect=get):
            check = bounded_daily_check(172800)["intervals"]
        self.assertEqual(check["30m"]["status"], "INCONCLUSIVE")
        self.assertEqual(check["30m"]["reasons"], {"outside_request": 1})
        self.assertEqual(check["1h"]["status"], "INCONCLUSIVE")
        self.assertEqual(check["4h"]["observed_closed"], 1)
        self.assertEqual(check["1d"]["observed_closed"], 0)
        self.assertTrue(check["1d"]["fully_bracketed"])


    def test_range_failure_reasons_exclude_prices_and_never_become_zero_counts(self):
        def get(base, path):
            key = path.split("interval=")[1].split("&")[0]
            rows = {"1d": [], "1h": [bar(86400, True)], "30m": [bar(86401), {}],
                    "4h": [bar(86400), bar(86400)]}
            return 200, dict(symbol="XAUUSD", interval=key, bars=rows[key])
        with patch("biquote_probe.get_json", side_effect=get):
            check = bounded_daily_check(172800)["intervals"]
        self.assertTrue(check["1d"]["reasons"]["empty_response"])
        self.assertEqual(check["1h"]["reasons"], {"no_closed_rows": True})
        self.assertEqual(check["30m"]["reasons"], {"off_grid": 1, "malformed": 1})
        self.assertEqual(check["4h"]["reasons"], {"duplicate_time": True})
        for row in check.values():
            self.assertEqual(set(row), {"status", "returned", "reasons"})


if __name__ == "__main__":
    unittest.main()
