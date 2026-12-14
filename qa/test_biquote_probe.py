import unittest
from unittest.mock import patch
from biquote_probe import compare_quotes, coverage_snapshot, fetch_xaus_quote
from datetime import datetime, timezone

from biquote_probe import parse_utc, parse_bar, summarize_bars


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


if __name__ == "__main__":
    unittest.main()
