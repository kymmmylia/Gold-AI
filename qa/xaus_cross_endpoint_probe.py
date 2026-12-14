"""Compare XAUS spot, first-party intraday and Yahoo-proxy chart timestamps.

This is evidence-only. It does not infer chart open/close semantics or select a provider.
"""
import json
import time
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from pathlib import Path
from urllib.request import Request, urlopen

ENDPOINTS = {
    "spot": "https://xaus.com/api/v1/spot?compact=1",
    "intraday": "https://xaus.com/api/v1/intraday?symbol=xau&hours=1",
    "chart_m5": "https://xaus.com/api/v1/chart?symbol=xau&range=5d&interval=5m",
}


def utc(epoch):
    return datetime.fromtimestamp(epoch, timezone.utc).isoformat()


def iso_age(value, observed):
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


def transport_evidence(headers, received):
    date = headers.get("Date")
    age = headers.get("Age")
    date_epoch = None
    if date is not None:
        try:
            parsed = parsedate_to_datetime(date)
            if parsed.tzinfo is not None:
                date_epoch = parsed.timestamp()
        except (TypeError, ValueError, OverflowError, OSError):
            pass
    valid_age = (isinstance(age, str) and age.isascii() and age.isdigit()
                 and len(age) <= 18)
    return {
        "http_date": date,
        "http_date_age_s": received - date_epoch if date_epoch is not None else None,
        "http_age_s": int(age) if valid_age else None,
        "invalid_age": age is not None and not valid_age,
    }


def fetch(url):
    request = Request(url, headers={"Accept": "application/json", "Cache-Control": "no-cache"})
    with urlopen(request, timeout=15) as response:
        payload = json.load(response)
        received = time.time()
        return payload, received, transport_evidence(response.headers, received)


def state_summary(payload, observed):
    state = payload.get("data_state")
    if not isinstance(state, dict):
        state = {}
    as_of = state.get("as_of")
    updated_at = payload.get("updated_at")
    return {
        "status": state.get("status"),
        "source": state.get("source"),
        "reported_age_seconds": state.get("age_seconds"),
        "as_of": as_of,
        "as_of_age_seconds": iso_age(as_of, observed),
        "updated_at": updated_at,
        "updated_at_age_seconds": iso_age(updated_at, observed),
    }


def strict_times(points):
    if not isinstance(points, list) or not points:
        raise ValueError("Missing or empty points")
    values = [point.get("t") if isinstance(point, dict) else None for point in points]
    if any(type(value) is not int or value <= 0 for value in values):
        raise ValueError("Malformed timestamp; no substitute point")
    return values


def summarize_spot(payload, observed, transport):
    state = state_summary(payload, observed)
    price_as_of = payload.get("price_as_of")
    state.update({
        "spot_usd_oz": payload.get("spot_usd_oz"),
        "price_as_of": price_as_of,
        "price_as_of_age_seconds": iso_age(price_as_of, observed),
        "received_utc": utc(observed),
        "transport": transport,
    })
    return state


def summarize_series(payload, observed, transport, interval_seconds, kind):
    points = payload.get("points")
    times = strict_times(points)
    deltas = [right - left for left, right in zip(times, times[1:])]
    state = state_summary(payload, observed)
    result = {
        **state,
        "received_utc": utc(observed),
        "rows": len(times),
        "tail_utc": utc(times[-1]),
        "tail_age_seconds": observed - times[-1],
        "tail_offset_seconds": times[-1] % interval_seconds,
        "off_grid_count": sum(value % interval_seconds != 0 for value in times),
        "duplicate_count": len(times) - len(set(times)),
        "out_of_order_count": sum(delta <= 0 for delta in deltas),
        "nonstandard_step_count": sum(delta != interval_seconds for delta in deltas),
        "transport": transport,
    }
    if kind == "intraday":
        result["interval_seconds"] = payload.get("interval_seconds")
        result["coverage_seconds"] = payload.get("coverage_seconds")
        result["count"] = payload.get("count")
    return result


def run():
    payloads = {}
    errors = {}
    for name, url in ENDPOINTS.items():
        try:
            payload, observed, transport = fetch(url)
            if name == "spot":
                summary = summarize_spot(payload, observed, transport)
            else:
                summary = summarize_series(
                    payload, observed, transport,
                    300 if name == "intraday" else 300,
                    name
                )
            payloads[name] = summary
        except (OSError, ValueError, KeyError, TypeError, AttributeError,
                OverflowError) as exc:
            errors[name] = type(exc).__name__

    spot_time = iso_age(payloads.get("spot", {}).get("price_as_of"), 0)
    # Keep comparisons as signed timestamp differences, not quality judgements.
    spot_epoch = None
    if payloads.get("spot", {}).get("price_as_of"):
        try:
            spot_epoch = datetime.fromisoformat(
                payloads["spot"]["price_as_of"].replace("Z", "+00:00")
            ).timestamp()
        except (ValueError, TypeError):
            pass
    intraday_epoch = None
    chart_epoch = None
    for key, dest in (("intraday", "intraday"), ("chart_m5", "chart")):
        if payloads.get(key, {}).get("tail_utc"):
            try:
                epoch = datetime.fromisoformat(
                    payloads[key]["tail_utc"].replace("Z", "+00:00")
                ).timestamp()
                if dest == "intraday":
                    intraday_epoch = epoch
                else:
                    chart_epoch = epoch
            except (ValueError, TypeError):
                pass

    report = {
        "observed_utc": utc(time.time()),
        "endpoints": payloads,
        "errors": errors,
        "timestamp_differences_seconds": {
            "spot_quote_minus_intraday_tail": (
                spot_epoch - intraday_epoch
                if spot_epoch is not None and intraday_epoch is not None else None
            ),
            "intraday_tail_minus_chart_m5_tail": (
                intraday_epoch - chart_epoch
                if intraday_epoch is not None and chart_epoch is not None else None
            ),
        },
        "scope": (
            "Observational only. data_state describes the gold-price group; "
            "chart points are Yahoo-proxy OHLCV. No candle-open/close assumption, "
            "session inference, price threshold or provider-switch recommendation."
        ),
    }
    return report


if __name__ == "__main__":
    report = run()
    path = Path("results/xaus-cross-endpoint.json")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print("XAUS cross-endpoint evidence", json.dumps(report), flush=True)
