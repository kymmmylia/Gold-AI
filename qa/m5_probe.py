"""One independent QA sample. Never used as app input or proof of candle semantics."""
import json
import time
from urllib.request import urlopen


def summarize(payload):
    points = payload["points"]
    if not isinstance(points, list) or not points:
        raise ValueError("Missing M5 rows")
    raw = [p.get("t") if isinstance(p, dict) else None for p in points]
    valid = [t for t in raw if type(t) is int and t > 0]
    if not valid:
        raise ValueError("No integer timestamps")
    return dict(status=(payload.get("data_state") or {}).get("status"),
                updated_at=payload.get("updated_at"), rows=len(raw),
                malformed=len(raw)-len(valid), duplicates=len(valid)-len(set(valid)),
                off_grid=sum(t % 300 != 0 for t in valid),
                non_300_steps=sum(b-a != 300 for a, b in zip(valid, valid[1:])),
                tail_seconds=valid[-8:], tail_offsets=[t % 300 for t in valid[-8:]])


if __name__ == "__main__":
    url = "https://xaus.com/api/v1/chart?symbol=xau&range=5d&interval=5m"
    try:
        with urlopen(url, timeout=15) as response:
            sample = summarize(json.load(response))
        print("Independent XAUS M5 sample", int(time.time()), json.dumps(sample))
    except (OSError, ValueError, KeyError, TypeError, AttributeError) as error:
        print("::warning::Independent M5 sample unavailable: " + type(error).__name__)
