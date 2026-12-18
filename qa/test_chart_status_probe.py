import unittest
from chart_status import require_blocked_comparison, verify_live_card


class ChartStatusTests(unittest.TestCase):
    def card(self, status, session="SESSION POSSIBLY OPEN", difference="N/A"):
        return [session, "SPOT / M5 CLOSE CHECK", status, "SPOT", "M5 CLOSE",
                "DIFFERENCE", difference, "Spot UTC", "M5 close UTC"]

    def test_open_session_requires_unverified(self):
        self.assertEqual(require_blocked_comparison(self.card("UNVERIFIED")), "UNVERIFIED")
        for status in ("NOT COMPARABLE", "DIVERGENCE", "ALIGNED", ""):
            with self.assertRaises(AssertionError):
                require_blocked_comparison(["UNVERIFIED"] + self.card(status))

    def test_break_and_weekend_allow_only_blocked_states(self):
        for session in ("POSSIBLE DAILY BREAK", "WEEKEND CLOSED"):
            self.assertEqual(require_blocked_comparison(self.card("NOT COMPARABLE", session)), "NOT COMPARABLE")
            with self.assertRaises(AssertionError):
                require_blocked_comparison(self.card("ALIGNED", session))

    def test_missing_or_conflicting_session_cannot_excuse_paused_status(self):
        for labels in [self.card("NOT COMPARABLE", ""),
                       ["POSSIBLE DAILY BREAK"] + self.card("NOT COMPARABLE")]:
            with self.assertRaises(AssertionError):
                require_blocked_comparison(labels)

    def test_no_numeric_difference_or_unrelated_status(self):
        for labels in [self.card("UNVERIFIED", difference="0.00"),
                       self.card("NOT COMPARABLE", "WEEKEND CLOSED", "0.01%"),
                       self.card("UNVERIFIED") + ["ALIGNED"], ["UNVERIFIED"]]:
            with self.assertRaises(AssertionError):
                require_blocked_comparison(labels)

    def live(self, close="2026-12-18T05:51:33Z", spot="2026-12-18T05:55:38Z", status="UNVERIFIED"):
        return self.card(status)[:-2] + ["Spot UTC  " + spot, "M5 close UTC  " + close]

    def test_missing_feed_requires_safe_card_and_fails_live_acceptance(self):
        for labels in [self.live("—"), self.live(spot="—"), self.live("—", "—")]:
            with self.assertRaisesRegex(AssertionError, "INCONCLUSIVE live feed"):
                verify_live_card(labels, False)
        with self.assertRaisesRegex(AssertionError, "must be blocked"):
            verify_live_card(self.live("—", status="ALIGNED"), False)

    def test_live_recovery_requires_controls_and_real_times(self):
        with self.assertRaisesRegex(AssertionError, "controls unavailable"):
            verify_live_card(self.live(), False)
        self.assertEqual(verify_live_card(self.live(), True), "UNVERIFIED")
        self.assertIsNone(verify_live_card(self.live("2026-12-18T05:50:00Z", status="ALIGNED"), True))
        with self.assertRaises(AssertionError):
            verify_live_card(self.live("2026-12-18T05:50:01Z", status="ALIGNED"), True)

    def test_no_ambiguous_or_fractional_close(self):
        for text in ["", "2026-12-18T05:50:00.001Z", "2026-12-18T05:50:00", "2026-12-32T00:00:00Z"]:
            with self.assertRaises(AssertionError):
                verify_live_card(self.live(text), True)
        with self.assertRaises(AssertionError):
            verify_live_card(self.live() + ["Spot UTC  —"], True)
