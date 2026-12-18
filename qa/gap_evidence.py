"""Find lower-timeframe evidence inside a larger missing interval.

Only use actual closed-bar endpoints recorded by the probe. Absence of a
witness here cannot prove the absence of trading or establish a session rule.
"""
import json
from datetime import datetime, timezone
from pathlib import Path

SECONDS = {"1m": 60, "5m": 300, "15m": 900, "30m": 1800,
           "1h": 3600, "4h": 14400, "1d": 86400}


def utc(epoch):
    return datetime.fromtimestamp(epoch, timezone.utc).isoformat()


def endpoints(row, step):
    if (not isinstance(row, dict) or row.get("duplicates") is not False
            or any(row.get(k) != 0 for k in ("malformed", "bad_ohlc", "off_grid"))):
        return None
    gaps = row.get("all_gap_observations")
    if not isinstance(gaps, list):
        return None
    result = []
    for gap in gaps:
        if not isinstance(gap, dict):
            return None
        a, b = gap.get("from_open_epoch"), gap.get("to_open_epoch")
        if (any(type(v) is not int or not 0 < v < 253402300800 or v % step for v in (a, b))
                or gap.get("expected_interval_seconds") != step or b - a <= step):
            return None
        result.append((a, b))
    return result


def audit(report):
    data = report["interval_observations"]
    pairs = {k: endpoints(data.get(k), step) for k, step in SECONDS.items()}
    findings = []
    for key, larger in pairs.items():
        for left, right in larger or []:
            start = left + SECONDS[key]
            for source, smaller in pairs.items():
                step = SECONDS[source]
                if step >= SECONDS[key]:
                    continue
                for epoch in sorted({x for pair in smaller or [] for x in pair}):
                    if start <= epoch and epoch + step <= right:
                        findings.append(dict(missing_interval=key, missing_start_utc=utc(start),
                                             missing_end_exclusive_utc=utc(right),
                                             observed_interval=source, observed_open_utc=utc(epoch)))
    return dict(source_tested_at=report.get("tested_at_utc"),
                excluded_intervals=[key for key, value in pairs.items() if value is None],
                witnesses=findings,
                scope="Gap endpoints only. No imputation, provider attribution or session inference.")


if __name__ == "__main__":
    folder = Path("results")
    result = audit(json.loads((folder / "biquote-provider-probe.json").read_text()))
    encoded = json.dumps(result, indent=2)
    print(encoded)
    (folder / "interval-witnesses.json").write_text(encoded + "\n", encoding="utf-8")
