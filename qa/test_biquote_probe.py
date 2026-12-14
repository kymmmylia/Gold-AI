import unittest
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


if __name__ == "__main__":
    unittest.main()
