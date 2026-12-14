import unittest
from datetime import datetime, timezone
from unittest.mock import patch
from m5_probe import compare, summarize, observe


def data(*times, state="fresh"):
    return {"points": [{"t": t} for t in times], "data_state": {"status": state}}


class XausProbeTests(unittest.TestCase):
    def test_grid_and_irregular_steps(self):
        self.assertEqual(summarize(data(300, 600))["off_grid"], 0)
        s = summarize(data(300, 900, 1027), 1300)
        self.assertEqual(s["tail_offsets"], [0, 0, 127])
        self.assertEqual(s["tail_age_seconds"], 273)
        self.assertEqual([step["delta"] for step in s["irregular_steps"]], [600, 127])

    def test_documented_data_state_freshness_metadata_is_preserved(self):
        payload = data(300, 600)
        payload["data_state"].update({
            "as_of": "2026-12-14T12:00:00Z",
            "source": "upstream",
            "age_seconds": 5
        })
        payload["updated_at"] = "2026-12-14T12:04:00Z"
        observed = int(datetime(2026, 12, 14, 12, 5, tzinfo=timezone.utc).timestamp())

        result = summarize(payload, observed)

        self.assertEqual(result["data_state_as_of"], "2026-12-14T12:00:00Z")
        self.assertEqual(result["data_state_source"], "upstream")
        self.assertEqual(result["data_state_age_seconds"], 5)
        self.assertEqual(result["data_state_as_of_age_seconds"], 300)
        self.assertEqual(result["updated_at_age_seconds"], 60)

    def test_invalid_freshness_timestamps_are_reported_without_crashing(self):
        payload = data(300, 600)
        payload["data_state"]["as_of"] = "not-a-timestamp"
        payload["updated_at"] = " "
        result = summarize(payload, 1_800_000_000)
        self.assertEqual(result["data_state_as_of_age_seconds"], "INVALID")
        self.assertEqual(result["updated_at_age_seconds"], "INVALID")

    def test_missing_and_malformed_do_not_fall_back_to_prior_point(self):
        for payload in [data(), data(300, None), data(300, True), data(300, 600.1),
                        data(300, "600"), data(300, 0), {"points": [{"t": 300}, {}]}]:
            with self.assertRaises(ValueError):
                summarize(payload)

    def test_absence_requires_overlapping_history(self):
        before = data(300, 427)
        after = data(300, 600, 750)
        result = compare(before, after)
        self.assertEqual(result["observation"], "ABSENT_INSIDE_LATER_RANGE")
        self.assertTrue(result["earlier_neighbor_retained"])
        self.assertEqual(result["advance"], 323)
        for later in [data(600, 900), data(300)]:
            self.assertEqual(compare(before, later)["observation"], "OUTSIDE_LATER_RANGE")

    def test_retained_and_unchanged(self):
        before = data(300, 427)
        self.assertEqual(compare(before, before)["observation"], "SAME_TAIL")
        self.assertEqual(compare(before, data(300, 427, 600))["observation"], "RETAINED_IN_HISTORY")

    def test_duplicates_unordered_and_stale_do_not_prove_transition(self):
        for later in [data(300, 600, 600), data(600, 300), data(300, 600, state="stale"),
                      data(300, 600, state=None)]:
            self.assertEqual(compare(data(300, 427), later)["observation"], "INCONCLUSIVE")

    def test_recovery_keeps_failed_sample_index(self):
        with patch("m5_probe.fetch", side_effect=[data(300, 427), TimeoutError(), data(300, 600)]), \
                patch("m5_probe.time.sleep") as wait, patch("builtins.print"):
            result = observe()
        self.assertEqual(wait.call_count, 2)
        self.assertTrue(all(call.args[0] >= 60 for call in wait.call_args_list))
        self.assertEqual(result["samples"][1]["error"], "TimeoutError")
        self.assertEqual([(x["before"], x["after"]) for x in result["comparisons"]], [(0, 2)])
