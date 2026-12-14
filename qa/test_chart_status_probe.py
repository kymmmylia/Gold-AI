import unittest
from chart_status import require_blocked_comparison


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
