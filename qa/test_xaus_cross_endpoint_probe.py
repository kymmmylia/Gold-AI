import unittest
from unittest.mock import patch

from xaus_cross_endpoint_probe import (
    iso_age, state_summary, summarize_spot, summarize_series, transport_evidence
)


class HeaderMap(dict):
    def get(self, key, default=None):
        return super().get(key, default)


class XausCrossEndpointProbeTests(unittest.TestCase):
    def test_spot_separates_quote_age_from_response_age(self):
        payload = {
            "spot_usd_oz": 4200.0,
            "price_as_of": "2026-12-14T12:00:00Z",
            "updated_at": "2026-12-14T12:04:00Z",
            "data_state": {
                "status": "fresh", "as_of": "2026-12-14T12:00:00Z",
                "source": "upstream", "age_seconds": 0
            }
        }
        observed = 1_797_249_900.0
        result = summarize_spot(payload, observed, {"http_age_s": 0})
        self.assertEqual(result["status"], "fresh")
        self.assertEqual(result["reported_age_seconds"], 0)
        self.assertEqual(result["price_as_of_age_seconds"], observed - 1_797_249_600.0)
        self.assertEqual(result["updated_at_age_seconds"], observed - 1_797_249_840.0)

    def test_intraday_reports_five_minute_tail_grid_and_coverage(self):
        payload = {
            "points": [{"t": 900, "p": 4200.0}, {"t": 1200, "p": 4201.0}],
            "interval_seconds": 300,
            "coverage_seconds": 300,
            "count": 2,
            "data_state": {"status": "fresh", "as_of": None, "source": "sampler", "age_seconds": 0}
        }
        result = summarize_series(payload, 1500.0, {}, 300, "intraday")
        self.assertEqual(result["tail_age_seconds"], 300.0)
        self.assertEqual(result["tail_offset_seconds"], 0)
        self.assertEqual(result["nonstandard_step_count"], 0)
        self.assertEqual(result["coverage_seconds"], 300)

    def test_chart_reports_raw_timestamp_without_claiming_open_or_close(self):
        payload = {
            "points": [
                {"t": 900, "o": 1.0, "h": 2.0, "l": 0.5, "c": 1.5, "v": 1},
                {"t": 1201, "o": 1.5, "h": 2.1, "l": 1.4, "c": 2.0, "v": 1}
            ],
            "data_state": {"status": "fresh", "as_of": None, "source": "upstream", "age_seconds": 0}
        }
        result = summarize_series(payload, 1500.0, {}, 300, "chart_m5")
        self.assertEqual(result["tail_age_seconds"], 299.0)
        self.assertEqual(result["tail_offset_seconds"], 1)
        self.assertEqual(result["off_grid_count"], 1)
        self.assertEqual(result["nonstandard_step_count"], 1)

    def test_missing_state_and_optional_timestamps_are_diagnostic(self):
        result = state_summary({}, 1000.0)
        self.assertIsNone(result["status"])
        self.assertIsNone(result["as_of_age_seconds"])
        self.assertIsNone(result["updated_at_age_seconds"])

    def test_invalid_iso_timestamp_is_reported(self):
        self.assertEqual(iso_age("bad", 1000.0), "INVALID")
        self.assertEqual(iso_age("2026-12-14T12:00:00", 1000.0), "TIMEZONE_MISSING")

    def test_http_date_and_age_are_separate_transport_fields(self):
        headers = HeaderMap({
            "Date": "Mon, 14 Dec 2026 13:01:25 GMT",
            "Age": "52"
        })
        result = transport_evidence(headers, 1_797_249_685.4)
        self.assertEqual(result["http_age_s"], 52)
        self.assertIsNotNone(result["http_date_age_s"])
        self.assertFalse(result["invalid_age"])

    def test_malformed_intraday_timestamps_fail_without_substitution(self):
        payload = {
            "points": [{"t": 900, "p": 1.0}, {"t": 1200.5, "p": 2.0}],
            "data_state": {"status": "fresh"}
        }
        with self.assertRaises(ValueError):
            summarize_series(payload, 1500.0, {}, 300, "intraday")


if __name__ == "__main__":
    unittest.main()
