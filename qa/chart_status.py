"""Assertions for the Spot / M5 comparison card in the signed app."""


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
