"""Assertions for the Spot / M5 comparison card in the signed app."""


from datetime import datetime
import re


def require_blocked_comparison(labels):
    titles = [i for i, label in enumerate(labels) if label == "SPOT / M5 CLOSE CHECK"]
    if len(titles) != 1:
        raise AssertionError("Expected one visible spot / M5 comparison card")
    card = labels[titles[0] + 1:]
    status = [x for x in card if x in {"ALIGNED", "DIVERGENCE", "NOT COMPARABLE", "UNVERIFIED"}]
    if status == ["NOT COMPARABLE"]:
        sessions = [x for x in labels if x in {
            "WEEKEND CLOSED", "POSSIBLE DAILY BREAK", "SESSION POSSIBLY OPEN"}]
        if sessions not in (["WEEKEND CLOSED"], ["POSSIBLE DAILY BREAK"]):
            raise AssertionError("NOT COMPARABLE requires visible paused-session evidence")
    elif status != ["UNVERIFIED"]:
        raise AssertionError("Off-grid close must be blocked on the comparison card")
    if "DIFFERENCE" not in card or card[card.index("DIFFERENCE")+1:][:1] != ["N/A"]:
        raise AssertionError("Off-grid quote must not show a calculated price difference")
    return status[0]


def verify_live_card(labels, interacted):
    """A safe offline card cannot demonstrate live chart acceptance."""
    values = {}
    for prefix in ("Spot UTC", "M5 close UTC"):
        matches = [x[len(prefix):].strip() for x in labels if x.startswith(prefix)]
        if len(matches) != 1:
            raise AssertionError(f"Expected exactly one {prefix} label")
        values[prefix] = matches[0]
    missing = [key for key, text in values.items() if text == "—"]
    if missing:
        status = require_blocked_comparison(labels)
        raise AssertionError(f"INCONCLUSIVE live feed ({status}, N/A), missing {', '.join(missing)}")
    for text in values.values():
        if not re.fullmatch(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:Z|\+00:00)", text):
            raise AssertionError(f"Invalid whole-second UTC timestamp {text!r}")
        try:
            datetime.fromisoformat(text.replace("Z", "+00:00"))
        except ValueError as exc:
            raise AssertionError("Invalid UTC date or time") from exc
    close = datetime.fromisoformat(values["M5 close UTC"].replace("Z", "+00:00"))
    status = require_blocked_comparison(labels) if close.minute % 5 or close.second else None
    if not interacted:
        raise AssertionError("INCONCLUSIVE live chart controls unavailable during interaction window")
    return status
