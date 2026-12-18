import unittest
from gap_evidence import audit


def interval(step, left, right):
    return dict(duplicates=False, malformed=0, bad_ohlc=0, off_grid=0,
                all_gap_observations=[dict(from_open_epoch=left, to_open_epoch=right,
                                           expected_interval_seconds=step)])


class GapEvidenceTests(unittest.TestCase):
    def evaluate(self, hourly):
        return audit({"interval_observations": {
            "1d": interval(86400, 86400, 259200), "1h": hourly}})

    def test_half_open_window(self):
        self.assertEqual(len(self.evaluate(interval(3600, 172800, 259200))["witnesses"]), 1)
        self.assertFalse(self.evaluate(interval(3600, 169200, 259200))["witnesses"])
        self.assertEqual(len(self.evaluate(interval(3600, 169200, 255600))["witnesses"]), 1)

    def test_unusable_or_missing_evidence_is_explicit(self):
        for row in [None, {}, interval(3600, 172801, 259200),
                    interval(3600, 259200, 172800), interval(3600, True, 259200),
                    dict(interval(3600, 172800, 259200), duplicates=True)]:
            result = self.evaluate(row)
            self.assertIn("1h", result["excluded_intervals"])
            self.assertFalse(result["witnesses"])

    def test_shared_endpoint_is_not_counted_twice(self):
        hourly = interval(3600, 162000, 180000)
        hourly["all_gap_observations"] += interval(3600, 180000, 259200)["all_gap_observations"]
        self.assertEqual(len(self.evaluate(hourly)["witnesses"]), 1)
