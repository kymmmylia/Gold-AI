"""Observe XAUS timestamps without changing candles or asserting provider semantics."""
import json
import math
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from email.utils import parsedate_to_datetime
from urllib.request import Request, urlopen

URL = "https://xaus.com/api/v1/chart?symbol=xau&range=5d&interval=5m"


def utc(epoch):
    return datetime.fromtimestamp(epoch, timezone.utc).isoformat()


def timestamps(payload):
    points = payload["points"]
    if not isinstance(points, list) or not points:
        raise ValueError("Missing chart rows")
    raw = [p.get("t") if isinstance(p, dict) else None for p in points]
    if any(type(t) is not int or t <= 0 for t in raw):
        raise ValueError("Malformed timestamp; no substitute tail")
    return raw


def metadata_age(value, observed):
    if value is None or observed is None:
        return None
    if not isinstance(value, str) or not value.strip():
        return "INVALID"
    try:
        parsed = datetime.fromisoformat(value.strip().replace("Z", "+00:00"))
        if parsed.tzinfo is None:
            return "TIMEZONE_MISSING"
        return observed - parsed.timestamp()
    except (ValueError, OverflowError, OSError):
        return "INVALID"


def response_timing(payload, observed, tail):
    """XAUS v1.8 response creation and raw point time are separate clocks."""
    value = payload.get("updated_at")
    age = metadata_age(value, observed)
    if "updated_at" not in payload:
        status = "MISSING"
    elif value is None:
        status = "NULL"
    elif observed is None:
        status = "NO_RECEIPT"
    elif isinstance(age, str):
        status = age
    elif age < -120:
        status = "FUTURE"
    elif age > 300:
        status = "OLD"
    else:
        status = "WITHIN_RESPONSE_LIMITS"
    state = payload.get("data_state")
    as_of_age = metadata_age(state.get("as_of"), observed) if isinstance(state, dict) else None
    return dict(response_clock=status,
                created_minus_tail_s=observed - tail - age if isinstance(age, (float, int)) else None,
                as_of_minus_tail_s=observed - tail - as_of_age if isinstance(as_of_age, (float, int)) else None,
                stale_flag=payload.get("stale"))


def gap_followup(raw, left, right):
    """Compare only declared grid positions between two observed anchors."""
    if left % 300 or right % 300 or not 300 < right - left <= 86400:
        raise ValueError("Expected two aligned M5 anchors at most one day apart")
    result = dict(left=utc(left), right=utc(right), status="INCONCLUSIVE")
    if left not in raw or right not in raw or any(b <= a for a, b in zip(raw, raw[1:])):
        return result
    actual = {t for t in raw if left < t < right}
    expected = set(range(left + 300, right, 300))
    missing = expected - actual
    extra = actual - expected
    result.update(missing_utc=[utc(t) for t in sorted(missing)],
                  off_grid_count=len(extra), present_count=len(actual & expected))
    if not extra:
        result["status"] = ("ALL_PRESENT" if not missing else
                            "ALL_ABSENT" if missing == expected else "PARTIAL")
    return result


# Previously adjacent raw XAUS timestamps from feed run 50234868269.
GAP_ANCHORS = [(int(datetime.fromisoformat(a).timestamp()), int(datetime.fromisoformat(b).timestamp()))
               for a, b in (("2026-12-17T01:30:00+00:00", "2026-12-17T01:40:00+00:00"),
                            ("2026-12-18T04:20:00+00:00", "2026-12-18T05:00:00+00:00"))]


def summarize(payload, observed=None):
    raw = timestamps(payload)
    steps = [(a, b) for a, b in zip(raw, raw[1:]) if b-a != 300]
    state = payload.get("data_state")
    if not isinstance(state, dict):
        state = {}
    as_of = state.get("as_of")
    updated_at = payload.get("updated_at")
    return dict(gap_followup=[gap_followup(raw, a, b) for a, b in GAP_ANCHORS],
                timing=response_timing(payload, observed, raw[-1]), status=state.get("status"),
                data_state_as_of=as_of,
                data_state_source=state.get("source"),
                data_state_age_seconds=state.get("age_seconds"),
                data_state_as_of_age_seconds=metadata_age(as_of, observed),
                updated_at=updated_at,
                updated_at_age_seconds=metadata_age(updated_at, observed),
                rows=len(raw), malformed=0, duplicates=len(raw)-len(set(raw)),
                out_of_order=sum(b < a for a, b in steps),
                off_grid=sum(t % 300 != 0 for t in raw),
                non_300_steps=len(steps),
                irregular_steps=[dict(left=utc(a), right=utc(b), delta=b-a)
                                 for a, b in steps[-12:]],
                tail_seconds=raw[-8:], tail_offsets=[t % 300 for t in raw[-8:]],
                tail_utc=utc(raw[-1]), observed_utc=utc(observed) if observed else None,
                tail_age_seconds=observed-raw[-1] if observed else None)


def raw_revisions(first, second):
    """Compare shared raw points including the tail. No assumption about finality."""
    def index(payload):
        result = {}
        for row in payload["points"]:
            values = tuple(row.get(k) for k in "ohlc")
            if (any(type(x) not in (float, int) or not 0 < x < math.inf for x in values)
                    or values[1] != max(values) or values[2] != min(values)):
                return None
            result[row["t"]] = values
        return result
    a, b = index(first), index(second)
    if not a or not b or not a.keys() & b.keys():
        return {"status": "INCONCLUSIVE"}
    shared = a.keys() & b.keys()
    max_a, max_b = max(a), max(b)
    changed = sorted(t for t in shared if a[t] != b[t])
    return dict(status="OBSERVED", shared=len(shared), revised=len(changed),
                latest_revisions_utc=[utc(t) for t in changed[-8:]],
                revisions_before_both_tails=sum(t < min(max_a, max_b) for t in changed),
                latest_revision_details=[
                    dict(raw_utc=utc(t),
                         fields=[key for key, old, new in zip("ohlc", a[t], b[t]) if old != new],
                         earlier_tail_distance_s=max_a - t,
                         later_tail_distance_s=max_b - t)
                    for t in changed[-8:]])


def compare(first, second):
    """Only report a missing point if its exact time is inside the second range."""
    a, b = timestamps(first), timestamps(second)
    for data, rows in ((first, a), (second, b)):
        if ((data.get("data_state") or {}).get("status") != "fresh"
                or any(y <= x for x, y in zip(rows, rows[1:]))):
            return {"observation": "INCONCLUSIVE"}
    last = a[-1]
    if last < b[0] or last > b[-1]:
        result = "OUTSIDE_LATER_RANGE"
    elif last == b[-1]:
        result = "SAME_TAIL"
    elif last in b:
        result = "RETAINED_IN_HISTORY"
    else:
        result = "ABSENT_INSIDE_LATER_RANGE"
    return dict(observation=result, raw_ohlc=raw_revisions(first, second), first_tail_utc=utc(last), advance=b[-1]-last,
                earlier_neighbor_retained=len(a) > 1 and a[-2] in b,
                earlier_neighbor_next_utc=(utc(b[b.index(a[-2])+1])
                    if len(a) > 1 and a[-2] in b[:-1] else None))


def transport_evidence(headers, received, last):
    """HTTP Date and Age describe the response, not the age of the quote."""
    date = headers.get("Date")
    age = headers.get("Age")
    date_epoch = None
    if date is not None:
        try:
            dt = parsedate_to_datetime(date)
            if dt.tzinfo is not None:
                date_epoch = dt.timestamp()
        except (TypeError, ValueError, OverflowError, OSError):
            pass
    valid_age = (isinstance(age, str) and age.isascii() and age.isdigit()
                 and len(age) <= 18)
    return dict(http_date=date, http_date_age_s=received-date_epoch if date_epoch is not None else None,
                http_age_s=int(age) if valid_age else None,
                invalid_age=age is not None and not valid_age,
                date_minus_tail_s=date_epoch-last if date_epoch is not None else None)


def fetch(url=URL):
    request = Request(url, headers={"Accept": "application/json", "Cache-Control": "no-cache"})
    with urlopen(request, timeout=15) as response:
        payload = json.load(response)
        received = time.time()
        raw = timestamps(payload)
        return payload, received, transport_evidence(response.headers, received, raw[-1])


def adjacent_intervals():
    """Observe each endpoint separately, with its own actual receive time."""
    observations = {}
    for interval, span, seconds in (("1m", "1d", 60), ("15m", "5d", 900),
                                    ("30m", "1mo", 1800), ("1h", "3mo", 3600),
                                    ("1d", "1y", 86400)):
        try:
            url = f"https://xaus.com/api/v1/chart?symbol=xau&range={span}&interval={interval}"
            payload, observed, transport = fetch(url)
            raw = timestamps(payload)
            state = payload.get("data_state")
            state = state if isinstance(state, dict) else {}
            observations[interval] = dict(
                timing=response_timing(payload, observed, raw[-1]),
                observed_utc=utc(observed), status=state.get("status"),
                as_of_age_s=metadata_age(state.get("as_of"), observed),
                reported_age_s=state.get("age_seconds"), tail_utc=utc(raw[-1]),
                tail_age_s=observed-raw[-1], offset_s=raw[-1] % seconds,
                off_grid=sum(t % seconds != 0 for t in raw),
                duplicates=len(raw)-len(set(raw)), transport=transport,
                rows=len(raw), last_raw_seconds=raw[-8:],
                non_increasing=sum(b <= a for a, b in zip(raw, raw[1:])),
                recent_irregular_steps=[dict(left=utc(a), right=utc(b), delta=b-a)
                    for a, b in zip(raw, raw[1:]) if b-a != seconds][-6:])
        except (OSError, ValueError, KeyError, TypeError, AttributeError, OverflowError) as exc:
            observations[interval] = {"error": type(exc).__name__}
    return observations


def observe(count=3, include_adjacent=False):
    samples, comparisons, history = [], [], []
    for index in range(count):
        if index:
            time.sleep(165)
        try:
            payload, received, transport = fetch()
            sample = summarize(payload, received)
            sample["transport"] = transport
            for earlier_index, earlier in history:
                comparisons.append(dict(before=earlier_index, after=index,
                                        **compare(earlier, payload)))
            history.append((index, payload))
        except (OSError, ValueError, KeyError, TypeError, AttributeError, OverflowError) as error:
            sample = dict(error=type(error).__name__, observed_utc=utc(time.time()))
        if include_adjacent:
            sample["adjacent"] = adjacent_intervals()
        samples.append(sample)
        print("Independent XAUS M5 sample", index, json.dumps(sample), flush=True)
    return dict(samples=samples, comparisons=comparisons,
                scope="Raw timestamp observations only. No candle-open or session guarantee.")


if __name__ == "__main__":
    if "--series" in sys.argv:
        report = observe(include_adjacent=True)
        path = Path("results/xaus-m5-series.json")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print("XAUS comparisons", json.dumps(report["comparisons"]))
    else:
        observe(1)
