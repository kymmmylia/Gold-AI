import unittest
from datetime import datetime, timezone
from unittest.mock import patch
from m5_probe import gap_followup, compare, summarize, observe, transport_evidence, adjacent_intervals, fetch, metadata_age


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
        with patch("m5_probe.fetch", side_effect=[(data(300, 427), 700, {}), TimeoutError(), (data(300, 600), 1100, {})]), \
                patch("m5_probe.time.sleep") as wait, patch("builtins.print"):
            result = observe()
        self.assertEqual(wait.call_count, 2)
        self.assertTrue(all(call.args[0] >= 60 for call in wait.call_args_list))
        self.assertEqual(result["samples"][1]["error"], "TimeoutError")
        self.assertEqual([(x["before"], x["after"]) for x in result["comparisons"]], [(0, 2)])

    def test_recent_http_date_does_not_hide_older_tail(self):
        result = transport_evidence({"Date": "Thu, 01 Jan 1970 00:20:00 GMT",
                                     "Age": "0"}, 1200.5, 600)
        self.assertEqual(result["http_date_age_s"], 0.5)
        self.assertEqual(result["http_age_s"], 0)
        self.assertEqual(result["date_minus_tail_s"], 600)

    def test_unknown_age_is_not_zero(self):
        for headers in [{}, {"Date": "not a time", "Age": "-2"},
                        {"Date": "01 Jan 1970 00:20:00", "Age": "1.2"}]:
            result = transport_evidence(headers, 1200, 600)
            self.assertIsNone(result["http_date_age_s"])
            self.assertIsNone(result["date_minus_tail_s"])
            self.assertIsNone(result["http_age_s"])
            self.assertEqual(result["invalid_age"], "Age" in headers)

    def test_clock_skew_and_fractional_seconds_remain_visible(self):
        self.assertEqual(metadata_age("1970-01-01T00:20:00.500Z", 1200), -0.5)
        result = transport_evidence({"Date": "Thu, 01 Jan 1970 00:20:00 GMT"}, 1199, 1201)
        self.assertEqual(result["http_date_age_s"], -1)
        self.assertEqual(result["date_minus_tail_s"], -1)

    def test_fetch_preserves_timestamp_and_only_selected_headers(self):
        with patch("m5_probe.urlopen") as op, patch("m5_probe.time.time", return_value=1200):
            res = op.return_value.__enter__.return_value
            res.read.return_value = b'{"points":[{"t":605}]}'
            res.headers = {"Age": "60", "Set-Cookie": "ignored"}
            payload, received, info = fetch()
        self.assertEqual(payload["points"][0]["t"], 605)
        self.assertEqual(info["http_age_s"], 60)
        self.assertNotIn("Set-Cookie", info)

    def test_independent_timeframes_use_their_own_grid(self):
        with patch("m5_probe.fetch", return_value=(data(900, 960), 1200, {})):
            obs = adjacent_intervals()
        self.assertEqual(obs["1m"]["offset_s"], 0)
        self.assertEqual(obs["15m"]["offset_s"], 60)
        self.assertEqual(obs["15m"]["off_grid"], 1)

    def test_interval_failure_does_not_mask_following_valid_response(self):
        with patch("m5_probe.fetch", side_effect=[TimeoutError()] + [(data(900, 1800), 1900, {})] * 4):
            obs = adjacent_intervals()
        self.assertEqual(obs["1m"]["error"], "TimeoutError")
        self.assertEqual(obs["15m"]["tail_age_s"], 100)

    def test_higher_intervals_preserve_raw_steps_and_do_not_request_synthetic_h4(self):
        with patch("m5_probe.fetch", return_value=(data(3600, 7200, 10800, 10801), 10900, {})) as get:
            obs = adjacent_intervals()
        self.assertEqual(set(obs), {"1m", "15m", "30m", "1h", "1d"})
        self.assertEqual(len(get.call_args_list), 5)
        self.assertEqual(obs["1h"]["last_raw_seconds"], [3600, 7200, 10800, 10801])
        self.assertEqual(obs["1h"]["offset_s"], 1)
        self.assertEqual(obs["1h"]["recent_irregular_steps"][-1]["delta"], 1)
        self.assertEqual(obs["1d"]["offset_s"], 10801)
        self.assertEqual(obs["30m"]["rows"], 4)

    def test_response_clock_limits_and_recovery(self):
        payload = data(300, 601)
        for age, expected in [(301, "OLD"), (300, "WITHIN_RESPONSE_LIMITS"),
                              (-120, "WITHIN_RESPONSE_LIMITS"), (-121, "FUTURE"),
                              (0, "WITHIN_RESPONSE_LIMITS")]:
            payload["updated_at"] = datetime.fromtimestamp(1500-age, timezone.utc).isoformat()
            result = summarize(payload, 1500)
            self.assertEqual(result["timing"]["response_clock"], expected)
            self.assertEqual(result["timing"]["created_minus_tail_s"], 899-age)
            self.assertEqual(result["tail_offsets"], [0, 1])

    def test_response_clock_missing_null_or_invalid(self):
        payload = data(300)
        self.assertEqual(summarize(payload, 900)["timing"]["response_clock"], "MISSING")
        for value, status in [(None, "NULL"), (False, "INVALID"), ("bad", "INVALID"),
                              ("2026-12-18T00:00:00", "TIMEZONE_MISSING")]:
            timing = summarize(dict(payload, updated_at=value), 900)["timing"]
            self.assertEqual(timing["response_clock"], status)
            self.assertIsNone(timing["created_minus_tail_s"])

    def test_response_clock_preserves_stale_and_as_of(self):
        payload = data(300, 601)
        payload.update(stale=True, updated_at="1970-01-01T00:20:00.500Z")
        payload["data_state"]["as_of"] = "1970-01-01T00:10:01Z"
        timing = summarize(payload, 1201)["timing"]
        self.assertTrue(timing["stale_flag"])
        self.assertEqual(timing["as_of_minus_tail_s"], 0)
        self.assertEqual(timing["created_minus_tail_s"], 599.5)
        self.assertEqual(summarize(payload)["timing"]["response_clock"], "NO_RECEIPT")

    def test_shared_raw_ohlc_checks_tail_without_normalizing(self):
        before = data(300, 600, 721)
        after = data(600, 721, 900)
        for row in before["points"] + after["points"]:
            row.update(o=2, h=3, l=1, c=2)
        self.assertEqual(compare(before, after)["raw_ohlc"]["revised"], 0)
        after["points"][1]["c"] = 2.5
        evidence = compare(before, after)["raw_ohlc"]
        self.assertEqual(evidence["shared"], 2)
        self.assertEqual(evidence["revisions_before_both_tails"], 0)
        self.assertEqual(evidence["latest_revision_details"][0]["earlier_tail_distance_s"], 0)
        self.assertEqual(evidence["latest_revisions_utc"], ["1970-01-01T00:12:01+00:00"])
        for bad in (False, None, float("nan"), float("inf"), 4):
            after["points"][1]["c"] = bad
            self.assertEqual(compare(before, after)["raw_ohlc"]["status"], "INCONCLUSIVE")

    def test_changed_neighbor_is_distinct_from_disappearing_tail(self):
        before, after = data(300, 600, 777), data(300, 600, 899)
        for row in before["points"] + after["points"]:
            row.update(o=2, h=3, l=1, c=2)
        after["points"][1].update(h=4, c=3)
        result = compare(before, after)
        self.assertEqual(result["observation"], "ABSENT_INSIDE_LATER_RANGE")
        evidence = result["raw_ohlc"]
        self.assertEqual(evidence["revisions_before_both_tails"], 1)
        self.assertEqual(evidence["latest_revision_details"], [
            dict(raw_utc="1970-01-01T00:10:00+00:00", fields=["h", "c"],
                 earlier_tail_distance_s=177, later_tail_distance_s=299)])

    def test_exact_gap_recheck_preserves_off_grid_tail(self):
        for raw, expected in [([300, 1200], "ALL_ABSENT"), ([300, 900, 1200], "PARTIAL"),
                              ([300, 600, 900, 1200, 1201], "ALL_PRESENT")]:
            self.assertEqual(gap_followup(raw, 300, 1200)["status"], expected)
        self.assertEqual(gap_followup([300, 900, 1200], 300, 1200)["missing_utc"],
                         ["1970-01-01T00:10:00+00:00"])

    def test_gap_requires_both_anchors_and_unambiguous_order(self):
        for raw in ([], [600, 1200], [300, 900], [300, 601, 1200],
                    [300, 600, 600, 1200], [300, 900, 600, 1200]):
            self.assertEqual(gap_followup(raw, 300, 1200)["status"], "INCONCLUSIVE")
        for pair in [(300, 601), (300, 600), (1200, 300), (300, 90000)]:
            with self.assertRaises(ValueError):
                gap_followup([], *pair)
