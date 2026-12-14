#!/usr/bin/env python3
"""Non-blocking live contract probe for the documented Biquote XAUUSD feed.

This does not change the app's provider. PASS_CANDIDATE is only a snapshot-level
screen; adoption still requires repeated observations and full app regression.
"""
import json
import math
import time
from datetime import datetime, timezone
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

BASE = "https://biquote.io"
OUT = Path("results/biquote-provider-probe.json")
INTERVAL = 300


def parse_utc(value):
    if not isinstance(value, str) or not value.strip():
        raise ValueError("missing UTC timestamp")
    dt = datetime.fromisoformat(value.replace("Z", "+00:00"))
    if dt.tzinfo is None:
        raise ValueError("timestamp has no timezone")
    return dt.timestamp()


def get_json(path):
    request = Request(
        BASE + path,
        headers={"Accept": "application/json", "User-Agent": "GoldAI-FeedContractProbe/1.0"},
    )
    with urlopen(request, timeout=20) as response:
        body = response.read().decode("utf-8")
        return response.status, json.loads(body)


def check(report, name, passed, details):
    report["checks"].append({"name": name, "passed": bool(passed), "details": details})


def main():
    now = int(time.time())
    report = {
        "provider": "Biquote public XAUUSD reference feed",
        "tested_at_utc": datetime.now(timezone.utc).isoformat(),
        "purpose": "Candidate source contract probe only; not production acceptance.",
        "checks": [],
        "status": "INCONCLUSIVE",
    }
    try:
        health_status, health = get_json("/health")
        report["health"] = {"http_status": health_status, "body": health}
        check(report, "health_endpoint", health_status == 200, {"status": health_status})
    except Exception as error:
        report["health_error"] = repr(error)
        check(report, "health_endpoint", False, {"error": repr(error)})

    market_state = "unknown"
    tick_time = None
    mid = None
    tick_age = None
    try:
        tick_status, tick = get_json("/api/XAUUSD?allowStale=false")
        report["tick"] = tick
        tick_time = parse_utc(tick.get("timestamp") or tick.get("lastQuoteAt"))
        now = time.time()
        tick_age = tick.get("quoteAgeSeconds")
        if tick_age is None:
            tick_age = now - tick_time
        tick_age = float(tick_age)
        mid = float(tick.get("mid"))
        market_state = str(tick.get("marketState", "")).lower()
        check(report, "tick_http", tick_status == 200, {"status": tick_status})
        check(report, "tick_symbol", str(tick.get("symbol", "")).upper() == "XAUUSD",
              {"symbol": tick.get("symbol")})
        check(report, "tick_price", math.isfinite(mid) and mid > 0, {"mid": mid})
        check(report, "tick_fresh", tick.get("stale") is False and 0 <= tick_age <= 90
              and 0 <= now - tick_time <= 90,
              {"observed_age": now - tick_time, "stale": tick.get("stale"), "quoteAgeSeconds": tick_age})
        check(report, "market_open", market_state == "open", {"marketState": market_state})
    except (HTTPError, URLError, TimeoutError, ValueError, TypeError, KeyError) as error:
        report["tick_error"] = repr(error)
        check(report, "tick_payload", False, {"error": repr(error)})

    try:
        bars_status, payload = get_json("/api/XAUUSD/ohlc?interval=5m&limit=100")
        bars = payload.get("bars") if isinstance(payload, dict) else None
        report["ohlc_metadata"] = {
            "http_status": bars_status,
            "symbol": payload.get("symbol") if isinstance(payload, dict) else None,
            "interval": payload.get("interval") if isinstance(payload, dict) else None,
            "response_keys": sorted(payload.keys()) if isinstance(payload, dict) else [],
            "bar_count": len(bars) if isinstance(bars, list) else 0,
        }
        check(report, "ohlc_http", bars_status == 200, {"status": bars_status})
        check(report, "ohlc_symbol_interval",
              isinstance(payload, dict) and str(payload.get("symbol", "")).upper() == "XAUUSD"
              and str(payload.get("interval", "")).lower() == "5m",
              report["ohlc_metadata"])
        if not isinstance(bars, list):
            raise ValueError("OHLC response does not contain a bars array")

        parsed = []
        malformed = []
        for item in bars:
            try:
                if type(item.get("isOpen")) is not bool:
                    raise ValueError("missing or malformed isOpen")
                stamp = parse_utc(item.get("openTime"))
                o, h, low, close = (float(item[k]) for k in ("open", "high", "low", "close"))
                valid = all(math.isfinite(x) and x > 0 for x in (o, h, low, close))
                valid = valid and h >= max(o, close, low) and low <= min(o, close, h)
                parsed.append({
                    "open_epoch": stamp, "is_open": bool(item.get("isOpen")),
                    "open": o, "high": h, "low": low, "close": close, "valid_ohlc": valid,
                })
            except Exception as error:
                malformed.append(repr(error))

        closed = sorted((x for x in parsed if not x["is_open"]), key=lambda x: x["open_epoch"])
        duplicates = len({x["open_epoch"] for x in closed}) != len(closed)
        off_grid = [x["open_epoch"] for x in closed if x["open_epoch"] % INTERVAL != 0]
        bad_ohlc = [x for x in parsed if not x["valid_ohlc"]]
        recent = closed[-30:]
        gaps = [
            {"from": a["open_epoch"], "to": b["open_epoch"], "seconds": b["open_epoch"] - a["open_epoch"]}
            for a, b in zip(recent, recent[1:])
            if b["open_epoch"] - a["open_epoch"] != INTERVAL
        ]
        last = closed[-1] if closed else None
        close_epoch = last["open_epoch"] + INTERVAL if last else None
        close_age = time.time() - close_epoch if close_epoch else None

        report["ohlc"] = {
            "closed_bar_count": len(closed),
            "malformed_rows": malformed,
            "duplicate_open_times": duplicates,
            "off_boundary_open_times_utc": [
                datetime.fromtimestamp(x, timezone.utc).isoformat() for x in off_grid[:10]
            ],
            "invalid_ohlc_rows": len(bad_ohlc),
            "recent_30_bar_gaps": gaps,
            "latest_closed_open_utc": datetime.fromtimestamp(last["open_epoch"], timezone.utc).isoformat() if last else None,
            "latest_closed_close_utc": datetime.fromtimestamp(close_epoch, timezone.utc).isoformat() if close_epoch else None,
            "latest_closed_age_seconds": close_age,
            "latest_closed_close": last["close"] if last else None,
            "quote_to_close_difference_percent": (
                round(abs(mid - last["close"]) / mid * 100, 5) if mid and last else None
            ),
        }
        check(report, "enough_closed_bars", len(closed) >= 30, {"count": len(closed)})
        check(report, "open_times_on_5m_grid", bool(closed) and not off_grid,
              {"off_grid_count": len(off_grid)})
        check(report, "unique_closed_bars", bool(closed) and not duplicates,
              {"duplicate_open_times": duplicates})
        check(report, "valid_ohlc_values", bool(parsed) and not malformed and not bad_ohlc,
              {"malformed": len(malformed), "invalid": len(bad_ohlc)})
        check(report, "recent_continuity", len(recent) >= 30 and not gaps,
              {"recent_30_bar_gaps": gaps[:5]})
        if market_state == "open":
            check(report, "latest_closed_bar_fresh", close_age is not None and 0 <= close_age <= INTERVAL,
                  {"age_seconds": close_age})
            if tick_time is not None and close_epoch is not None:
                check(report, "quote_not_before_close", tick_time >= close_epoch - 30,
                      {"quote_minus_close_seconds": tick_time - close_epoch})
    except (HTTPError, URLError, TimeoutError, ValueError, TypeError, KeyError) as error:
        report["ohlc_error"] = repr(error)
        check(report, "ohlc_payload", False, {"error": repr(error)})

    failed = [x["name"] for x in report["checks"] if not x["passed"]]
    if market_state != "open":
        report["status"] = "INCONCLUSIVE_MARKET_NOT_OPEN"
    elif failed:
        report["status"] = "REJECTED"
    else:
        report["status"] = "PASS_CANDIDATE"
    report["failed_checks"] = failed
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2, sort_keys=True), flush=True)
    # An external-provider outage never blocks the APK build.
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
