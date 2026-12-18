#!/usr/bin/env python3
"""Two-snapshot, M5-rollover QA probe for Biquote XAUUSD.

This is investigation only. It never changes the app's provider. The source is
reported explicitly; PASS_CANDIDATE is not production acceptance or broker parity.
"""
import json
import math
import re
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path
from urllib.request import Request, urlopen

BIQUOTE_BASE = "https://biquote.io"
XAUS_BASE = "https://xaus.com"
OUT = Path("results/biquote-provider-probe.json")
INTERVAL = 300


def parse_iso_utc(value, require_whole_seconds=False):
    if not isinstance(value, str) or not value.strip():
        raise ValueError("missing UTC timestamp")
    if require_whole_seconds and not re.fullmatch(
        r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.0+)?(?:Z|\+00:00)", value
    ):
        raise ValueError("expected exact whole UTC seconds")
    dt = datetime.fromisoformat(value.replace("Z", "+00:00"))
    if dt.tzinfo is None or dt.utcoffset() != timedelta(0):
        raise ValueError("timestamp must include UTC timezone")
    if require_whole_seconds and dt.microsecond != 0:
        raise ValueError("candle timestamp must use whole UTC seconds")
    return dt.timestamp()


def parse_utc(value):
    return int(parse_iso_utc(value, require_whole_seconds=True))


def get_json(base, path):
    request = Request(
        base + path,
        headers={"Accept": "application/json", "User-Agent": "GoldAI-FeedContractProbe/1.1"},
    )
    with urlopen(request, timeout=20) as response:
        return response.status, json.loads(response.read().decode("utf-8"))


def parse_bar(item):
    if not isinstance(item, dict):
        raise ValueError("bar row is not an object")
    if type(item.get("isOpen")) is not bool:
        raise ValueError("missing or malformed isOpen")
    stamp = parse_utc(item.get("openTime"))
    values = {}
    for key in ("open", "high", "low", "close"):
        raw = item.get(key)
        if isinstance(raw, bool):
            raise ValueError("boolean OHLC value")
        values[key] = float(raw)
    valid = all(math.isfinite(x) and x > 0 for x in values.values())
    valid = valid and values["high"] >= max(values["open"], values["close"], values["low"])
    valid = valid and values["low"] <= min(values["open"], values["close"], values["high"])
    return {
        "open_epoch": stamp,
        "is_open": item["isOpen"],
        **values,
        "valid_ohlc": valid,
    }


def overlaps_scorecm_daily_break(start_epoch, end_epoch):
    """Context-only overlap with ScoreCM's published daily XAUUSD break (22:00–23:00 UTC)."""
    if end_epoch <= start_epoch:
        return False
    start = datetime.fromtimestamp(start_epoch, timezone.utc)
    end = datetime.fromtimestamp(end_epoch, timezone.utc)
    day = start.date()
    while day <= end.date():
        break_start = datetime(day.year, day.month, day.day, 22, 0, tzinfo=timezone.utc)
        break_end = break_start + timedelta(hours=1)
        if start < break_end and end > break_start:
            return True
        day += timedelta(days=1)
    return False


def describe_gap(previous, following, interval):
    delta = following["open_epoch"] - previous["open_epoch"]
    has_missing_window = delta > interval
    missing_start = previous["open_epoch"] + interval if has_missing_window else None
    missing_end = following["open_epoch"] if has_missing_window else None
    return {
        "from_open_epoch": previous["open_epoch"],
        "from_open_utc": datetime.fromtimestamp(previous["open_epoch"], timezone.utc).isoformat(),
        "to_open_epoch": following["open_epoch"],
        "to_open_utc": datetime.fromtimestamp(following["open_epoch"], timezone.utc).isoformat(),
        "delta_seconds": delta,
        "expected_interval_seconds": interval,
        "missing_intervals_estimate": max(0, delta // interval - 1) if has_missing_window else 0,
        "missing_window_start_utc": (
            datetime.fromtimestamp(missing_start, timezone.utc).isoformat()
            if missing_start is not None else None
        ),
        "missing_window_end_utc": (
            datetime.fromtimestamp(missing_end, timezone.utc).isoformat()
            if missing_end is not None else None
        ),
        "overlaps_scorecm_daily_break_utc_context_only": (
            interval <= 3_600
            and delta <= 3_600 + interval
            and overlaps_scorecm_daily_break(missing_start, missing_end)
            if missing_start is not None else False
        ),
    }


def summarize_bars(bars, now_epoch, interval=INTERVAL):
    parsed, malformed = [], []
    for index, item in enumerate(bars):
        try:
            parsed.append(parse_bar(item))
        except Exception as error:
            malformed.append({"index": index, "error": repr(error)})

    parsed.sort(key=lambda row: row["open_epoch"])
    closed = [row for row in parsed if not row["is_open"]]
    open_bars = [row for row in parsed if row["is_open"]]
    all_times = [row["open_epoch"] for row in parsed]
    duplicates = len(all_times) != len(set(all_times))
    off_grid = [row["open_epoch"] for row in parsed if row["open_epoch"] % interval != 0]
    bad_ohlc = [row for row in parsed if not row["valid_ohlc"]]
    all_gaps = [
        describe_gap(a, b, interval)
        for a, b in zip(closed, closed[1:])
        if b["open_epoch"] - a["open_epoch"] != interval
    ]
    recent = closed[-30:]
    recent_start = recent[0]["open_epoch"] if recent else None
    recent_gaps = [
        gap for gap in all_gaps
        if recent_start is not None and gap["from_open_epoch"] >= recent_start
    ]
    latest_closed = closed[-1] if closed else None
    close_epoch = latest_closed["open_epoch"] + interval if latest_closed else None
    close_age = now_epoch - close_epoch if close_epoch is not None else None
    latest_open = open_bars[-1] if open_bars else None
    open_is_latest = latest_open is None or latest_open["open_epoch"] == max(all_times, default=-1)

    return {
        "parsed": parsed,
        "closed": closed,
        "open_bars": open_bars,
        "malformed": malformed,
        "duplicates": duplicates,
        "off_grid": off_grid,
        "bad_ohlc": bad_ohlc,
        "recent_gaps": recent_gaps,
        "gap_observations": all_gaps,
        "latest_closed": latest_closed,
        "latest_closed_close_epoch": close_epoch,
        "latest_closed_age_seconds": close_age,
        "latest_open": latest_open,
        "open_bar_is_latest": open_is_latest,
        "current_forming_bar": (
            len(open_bars) == 1 and open_is_latest and close_epoch is not None
            and latest_open["open_epoch"] == close_epoch
            and close_epoch <= now_epoch < close_epoch + interval
        ),
    }

def add_check(report, name, passed, details, sample=None):
    row = {"name": name, "passed": bool(passed), "details": details}
    if sample:
        row["sample"] = sample
    report["checks"].append(row)


def fetch_xaus_quote():
    try:
        status, payload = get_json(XAUS_BASE, "/api/v1/spot?compact=1")
        data_state = payload.get("data_state") or {}
        as_of_text = payload.get("price_as_of") or data_state.get("as_of")
        as_of = parse_iso_utc(as_of_text)
        now = time.time()
        price = float(payload.get("spot_usd_oz"))
        reported_age = data_state.get("age_seconds")
        ages = [now - as_of]
        if reported_age is not None:
            if isinstance(reported_age, bool) or not math.isfinite(float(reported_age)) or float(reported_age) < 0:
                raise ValueError("invalid XAUS age")
            ages.append(float(reported_age))
        age = max(ages)
        updated_age = None
        updated_at = payload.get("updated_at")
        if updated_at:
            updated_epoch = parse_iso_utc(updated_at)
            if updated_epoch > now + 120:
                raise ValueError("XAUS updated_at is unexpectedly in the future")
            updated_age = max(0.0, now - updated_epoch)
        fresh = (
            status == 200
            and str(data_state.get("status", "")).lower() == "fresh"
            and math.isfinite(price) and price > 0
            and 0 <= now - as_of <= 90
            and 0 <= age <= 90
            and (updated_age is None or updated_age <= 180)
        )
        return {
            "available": True,
            "fresh": fresh,
            "http_status": status,
            "price": price,
            "as_of_utc": datetime.fromtimestamp(as_of, timezone.utc).isoformat(),
            "age_seconds": age,
            "status": data_state.get("status"),
            "source": payload.get("price_source") or data_state.get("source"),
            "updated_at_age_seconds": updated_age,
        }
    except Exception as error:
        return {"available": False, "fresh": False, "error": repr(error)}


def history_snapshot(summary, now):
    """Keep parsed OHLC only in memory. Compare exact timestamps across responses."""
    run = closed_run(summary, now)
    if run["status"] != "OBSERVED" or not run["current_forming_bar"]:
        return None
    return {row["open_epoch"]: tuple(row[k] for k in ("open", "high", "low", "close"))
            for row in summary["closed"]}


def compare_history(before, after):
    """Allow a rolling left edge. Keep all gaps and flag backfills separately."""
    if not before or not after or max(after) <= max(before):
        return {"status": "INCONCLUSIVE"}
    start = max(min(before), min(after))
    end = max(before)
    if start > end:
        return {"status": "INCONCLUSIVE"}
    prior = {t for t in before if start <= t <= end}
    later = {t for t in after if start <= t <= end}
    shared = prior & later
    changed = {t for t in shared if before[t] != after[t]}
    def times(keys):
        return [datetime.fromtimestamp(t, timezone.utc).isoformat() for t in sorted(keys)]
    return {
        "status": ("CHANGED" if changed or prior != later else
                   "STABLE_OVERLAP" if len(shared) >= 30 else "INSUFFICIENT_OVERLAP"),
        "shared_closed": len(shared),
        "revised_utc": times(changed),
        "missing_utc": times(prior - later),
        "backfilled_utc": times(later - prior),
    }


def fetch_sample(report, label, histories):
    sample = {
        "label": label,
        "sampled_at_utc": datetime.now(timezone.utc).isoformat(),
        "checks_passed": False,
    }
    before = len(report["checks"])
    tick_time = None
    mid = None
    source = None
    market_state = "unknown"
    try:
        status, tick = get_json(BIQUOTE_BASE, "/api/XAUUSD?allowStale=false")
        sample["tick_received_utc"] = datetime.now(timezone.utc).isoformat()
        tick_time = parse_utc(tick.get("timestamp") or tick.get("lastQuoteAt"))
        now = time.time()
        if isinstance(tick.get("mid"), bool) or isinstance(tick.get("quoteAgeSeconds"), bool):
            raise ValueError("boolean price or age")
        mid = float(tick.get("mid"))
        source = str(tick.get("source") or "").strip()
        market_state = str(tick.get("marketState", "")).lower()
        observed_age = now - tick_time
        reported_age = tick.get("quoteAgeSeconds")
        reported_age = float(reported_age) if reported_age is not None else observed_age
        tick_valid = math.isfinite(mid) and mid > 0
        add_check(report, "tick_http", status == 200, {"status": status}, label)
        add_check(report, "tick_symbol", str(tick.get("symbol", "")).upper() == "XAUUSD",
                  {"symbol": tick.get("symbol")}, label)
        add_check(report, "tick_price", tick_valid, {"mid": mid}, label)
        add_check(report, "tick_source_present", bool(source), {"source": source}, label)
        add_check(
            report, "tick_fresh",
            tick.get("stale") is False and 0 <= reported_age <= 90 and 0 <= observed_age <= 90,
            {"observed_age_seconds": observed_age, "quoteAgeSeconds": reported_age,
             "stale": tick.get("stale")},
            label,
        )
        add_check(report, "market_open", market_state == "open", {"marketState": market_state}, label)
        sample.update({
            "tick_mid": mid,
            "tick_source": source,
            "tick_time_epoch": tick_time,
            "tick_time_utc": datetime.fromtimestamp(tick_time, timezone.utc).isoformat(),
            "observed_quote_age_seconds": observed_age,
            "reported_quote_age_seconds": reported_age,
            "market_state": market_state,
            "spread": tick.get("spread"),
        })
    except Exception as error:
        sample["tick_error"] = repr(error)
        add_check(report, "tick_payload", False, {"error": repr(error)}, label)

    try:
        status, payload = get_json(BIQUOTE_BASE, "/api/XAUUSD/ohlc?interval=5m&limit=100")
        sample["ohlc_received_utc"] = datetime.now(timezone.utc).isoformat()
        bars = payload.get("bars") if isinstance(payload, dict) else None
        metadata = {
            "http_status": status,
            "symbol": payload.get("symbol") if isinstance(payload, dict) else None,
            "interval": payload.get("interval") if isinstance(payload, dict) else None,
            "bar_count": len(bars) if isinstance(bars, list) else 0,
        }
        add_check(report, "ohlc_http", status == 200, {"status": status}, label)
        add_check(
            report, "ohlc_symbol_interval",
            isinstance(payload, dict)
            and str(payload.get("symbol", "")).upper() == "XAUUSD"
            and str(payload.get("interval", "")).lower() == "5m",
            metadata, label,
        )
        if not isinstance(bars, list):
            raise ValueError("OHLC response does not contain a bars array")
        observed = time.time()
        summary = summarize_bars(bars, observed)
        sample["closed_run"] = closed_run(summary, observed)
        histories[label] = history_snapshot(summary, observed)
        closed = summary["closed"]
        latest = summary["latest_closed"]
        latest_open = summary["latest_open"]
        close_epoch = summary["latest_closed_close_epoch"]
        close_price = latest["close"] if latest else None
        add_check(report, "enough_closed_bars", len(closed) >= 30, {"count": len(closed)}, label)
        add_check(report, "all_bar_open_times_on_5m_grid", bool(summary["parsed"]) and not summary["off_grid"],
                  {"off_grid_count": len(summary["off_grid"])}, label)
        add_check(report, "unique_bar_open_times", bool(summary["parsed"]) and not summary["duplicates"],
                  {"duplicate_open_times": summary["duplicates"]}, label)
        add_check(report, "well_formed_ohlc", bool(summary["parsed"]) and not summary["malformed"]
                  and not summary["bad_ohlc"],
                  {"malformed": len(summary["malformed"]), "invalid": len(summary["bad_ohlc"])}, label)
        add_check(report, "at_most_one_forming_bar", len(summary["open_bars"]) <= 1,
                  {"forming_bars": len(summary["open_bars"])}, label)
        add_check(report, "forming_bar_is_latest", summary["open_bar_is_latest"],
                  {"latest_open_time": latest_open["open_epoch"] if latest_open else None}, label)
        add_check(report, "recent_30_bar_continuity", len(closed[-30:]) >= 30 and not summary["recent_gaps"],
                  {"recent_gaps": summary["recent_gaps"][:5]}, label)
        if market_state == "open":
            add_check(report, "current_forming_bar", summary["current_forming_bar"],
                      {"close_epoch": close_epoch, "forming_count": len(summary["open_bars"])}, label)
            age = summary["latest_closed_age_seconds"]
            add_check(report, "latest_closed_bar_fresh", age is not None and 0 <= age <= INTERVAL,
                      {"age_seconds": age}, label)
            if tick_time is not None and close_epoch is not None:
                add_check(report, "quote_not_before_latest_close",
                          tick_time >= close_epoch - 30,
                          {"quote_minus_close_seconds": tick_time - close_epoch}, label)
        sample.update({
            "ohlc_metadata": metadata,
            "closed_bar_count": len(closed),
            "malformed_bar_count": len(summary["malformed"]),
            "duplicate_open_times": summary["duplicates"],
            "off_grid_open_times_utc": [
                datetime.fromtimestamp(x, timezone.utc).isoformat() for x in summary["off_grid"][:10]
            ],
            "invalid_ohlc_count": len(summary["bad_ohlc"]),
            "recent_30_bar_gaps": summary["recent_gaps"],
            "latest_closed_open_epoch": latest["open_epoch"] if latest else None,
            "latest_closed_open_utc": datetime.fromtimestamp(latest["open_epoch"], timezone.utc).isoformat() if latest else None,
            "latest_closed_close_epoch": close_epoch,
            "latest_closed_close_utc": datetime.fromtimestamp(close_epoch, timezone.utc).isoformat() if close_epoch else None,
            "latest_closed_age_seconds": summary["latest_closed_age_seconds"],
            "latest_closed_close": close_price,
            "latest_open_bar_epoch": latest_open["open_epoch"] if latest_open else None,
            "quote_to_close_difference_percent": (
                round(abs(mid - close_price) / mid * 100, 5) if mid and close_price else None
            ),
        })
    except Exception as error:
        sample["ohlc_error"] = repr(error)
        add_check(report, "ohlc_payload", False, {"error": repr(error)}, label)

    sample["checks_passed"] = all(
        row["passed"] for row in report["checks"][before:]
        if row.get("sample") == label
    )
    xaus = fetch_xaus_quote()
    sample["xaus_quote"] = xaus
    sample["cross_source_comparison"] = compare_quotes(sample, xaus, time.time())
    return sample


def compare_quotes(sample, xaus, now):
    tick_time = sample.get("tick_time_epoch")
    mid = sample.get("tick_mid")
    source = sample.get("tick_source")
    if (not sample.get("checks_passed") or not xaus.get("fresh")
            or tick_time is None or not 0 <= now - tick_time <= 90):
        return {"status": "UNAVAILABLE_OR_STALE", "biquote_source": source}
    xaus_epoch = parse_iso_utc(xaus["as_of_utc"])
    if not 0 <= now - xaus_epoch <= 90:
        return {"status": "UNAVAILABLE_OR_STALE", "biquote_source": source}
    gap = abs(tick_time - xaus_epoch)
    return {
        "status": "COMPARABLE", "quote_time_gap_seconds": gap,
        "biquote_source": source, "xaus_source": xaus.get("source"),
        "biquote_mid": mid, "xaus_spot": xaus["price"],
        "absolute_price_difference": round(abs(mid - xaus["price"]), 5),
        "absolute_price_difference_percent": round(abs(mid - xaus["price"]) / xaus["price"] * 100, 6),
        "note": "Descriptive only. The prices can be from different seconds.",
    }


def verified_opens(summary, step, received):
    """Accept only unambiguous closed history, never fill or shift an open."""
    rows = summary["closed"]
    if (not rows or summary["malformed"] or summary["bad_ohlc"] or summary["duplicates"]
            or summary["off_grid"] or len(summary["open_bars"]) > 1
            or not summary["open_bar_is_latest"] or rows[-1]["open_epoch"] + step > received):
        raise ValueError("unusable closed history")
    return [row["open_epoch"] for row in rows]


def bounded_daily_check(start):
    """Independently request a missing day with surrounding UTC history."""
    def iso(epoch):
        return datetime.fromtimestamp(epoch, timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    left, right = start - 86400, start + 3 * 86400
    result = {"day_utc": iso(start), "from": iso(left), "to": iso(right), "intervals": {}}
    for key, step in (("30m", 1800), ("1h", 3600), ("4h", 14400), ("1d", 86400)):
        try:
            path = (f"/api/XAUUSD/ohlc?interval={key}&limit=250"
                    f"&from={iso(left)}&to={iso(right)}")
            status, payload = get_json(BIQUOTE_BASE, path)
            now = time.time()
            if (status != 200 or not isinstance(payload, dict) or payload.get("symbol") != "XAUUSD"
                    or payload.get("interval") != key or not isinstance(payload.get("bars"), list)):
                raise ValueError("unexpected response")
            summary = summarize_bars(payload["bars"], now, step)
            problems = {
                "empty_response": not payload["bars"],
                "no_closed_rows": not summary["closed"],
                "malformed": len(summary["malformed"]),
                "invalid_ohlc": len(summary["bad_ohlc"]),
                "duplicate_time": summary["duplicates"],
                "off_grid": len(summary["off_grid"]),
                "invalid_forming_order": len(summary["open_bars"]) > 1 or not summary["open_bar_is_latest"],
                "outside_request": sum(not left <= row["open_epoch"] <= right for row in summary["parsed"]),
                "premature_close": sum(row["open_epoch"] + step > now for row in summary["closed"]),
            }
            if any(problems.values()):
                result["intervals"][key] = dict(status="INCONCLUSIVE", returned=len(payload["bars"]),
                                                reasons={k: v for k, v in problems.items() if v})
                continue
            times = verified_opens(summary, step, now)
            inside = [t for t in times if start <= t < start + 86400]
            result["intervals"][key] = dict(
                observed_closed=len(inside), first_open_utc=iso(inside[0]) if inside else None,
                last_open_utc=iso(inside[-1]) if inside else None,
                fully_bracketed=times[0] < start and times[-1] >= start + 86400)
        except (OSError, ValueError, OverflowError, TypeError) as exc:
            result["intervals"][key] = {"status": "INCONCLUSIVE", "error": type(exc).__name__}
    return result


def daily_gap_audit(daily, received):
    """Count actual intraday bars in missing UTC days. No OHLC export or imputation."""
    day = 86400
    try:
        opens = verified_opens(daily, day, received)
    except ValueError as error:
        return {"status": "INCONCLUSIVE", "error": str(error)}
    # Limit this cross-check to the last 30 days of the D1 history.
    missing = [start for start in range(max(opens[0], opens[-1] - 30 * day), opens[-1], day)
               if start not in opens]
    result = {"status": "GAPS_OBSERVED" if missing else "NO_GAPS_IN_WINDOW",
              "window_end_utc": datetime.fromtimestamp(opens[-1], timezone.utc).isoformat(),
              "days": {datetime.fromtimestamp(start, timezone.utc).date().isoformat(): {}
                       for start in missing}, "sources": {}}
    if not missing:
        return result
    for key, seconds, limit in (("30m", 1800, 1000), ("1h", 3600, 1000), ("4h", 14400, 200)):
        try:
            status, body = get_json(BIQUOTE_BASE, f"/api/XAUUSD/ohlc?interval={key}&limit={limit}")
            now = time.time()
            if (status != 200 or not isinstance(body, dict) or body.get("symbol") != "XAUUSD"
                    or body.get("interval") != key or not isinstance(body.get("bars"), list)):
                raise ValueError("unexpected interval response")
            times = verified_opens(summarize_bars(body["bars"], now, seconds), seconds, now)
            result["sources"][key] = {"closed": len(times),
                                      "received_utc": datetime.fromtimestamp(now, timezone.utc).isoformat()}
            for start, row in zip(missing, result["days"].values()):
                end = start + day
                inside = [t for t in times if start <= t and t + seconds <= end]
                bracketed = times[0] < start and times[-1] >= end
                row[key] = dict(fully_bracketed=bracketed, observed_closed=len(inside),
                                first_open_utc=datetime.fromtimestamp(inside[0], timezone.utc).isoformat() if inside else None,
                                last_open_utc=datetime.fromtimestamp(inside[-1], timezone.utc).isoformat() if inside else None)
        except (OSError, ValueError, OverflowError, TypeError) as error:
            result["sources"][key] = {"error": type(error).__name__}
    if not any("closed" in source for source in result["sources"].values()):
        result["status"] = "INCONCLUSIVE"
    # Limit extra requests to one day with observed intraday activity.
    for start, row in zip(missing, result["days"].values()):
        if any(v["observed_closed"] for v in row.values()):
            result["bounded_check"] = bounded_daily_check(start)
            break
    return result


def coverage_snapshot():
    """Independent interval observations; preserve exact gaps and never fill them."""
    coverage = {}
    for key, seconds in (("1m", 60), ("5m", 300), ("15m", 900), ("30m", 1800),
                         ("1h", 3600), ("4h", 14400), ("1d", 86400)):
        try:
            status, payload = get_json(BIQUOTE_BASE, f"/api/XAUUSD/ohlc?interval={key}&limit=100")
            if (status != 200 or payload.get("symbol") != "XAUUSD"
                    or payload.get("interval") != key or not isinstance(payload.get("bars"), list)):
                raise ValueError("unexpected response identity or bars")
            received = time.time()
            data = summarize_bars(payload["bars"], received, seconds)
            coverage[key] = {
                "closed": len(data["closed"]), "forming": len(data["open_bars"]),
                "current_forming_bar": data["current_forming_bar"],
                "malformed": len(data["malformed"]), "bad_ohlc": len(data["bad_ohlc"]),
                "duplicates": data["duplicates"], "off_grid": len(data["off_grid"]),
                "recent_gaps": len(data["recent_gaps"]),
                "all_gap_observations": data["gap_observations"],
                "recent_gap_observations": data["recent_gaps"],
                "scorecm_daily_break_overlap_count_context_only": sum(
                    item["overlaps_scorecm_daily_break_utc_context_only"]
                    for item in data["gap_observations"]
                ),
                "last_close_epoch": data["latest_closed_close_epoch"],
            }
            if key == "1d":
                coverage[key]["daily_gap_audit"] = daily_gap_audit(data, received)
        except Exception as exc:
            coverage[key] = {"error": repr(exc)}
    return coverage


def aggregate_h1_to_h4(hourly_bars, now_epoch):
    """Mirror Gold AI's strict UTC H1→H4 bucket rule for QA comparison only."""
    parsed = []
    for item in hourly_bars:
        try:
            row = parse_bar(item)
            if not row["is_open"]:
                parsed.append(row)
        except Exception:
            continue

    groups = {}
    for row in parsed:
        bucket_start = (row["open_epoch"] // 14_400) * 14_400
        groups.setdefault(bucket_start, []).append(row)

    aggregated = []
    for bucket_start, group in sorted(groups.items()):
        bucket_end = bucket_start + 14_400
        ordered_by_time = {}
        for row in sorted(group, key=lambda item: item["open_epoch"]):
            ordered_by_time.setdefault(row["open_epoch"], row)
        ordered = list(ordered_by_time.values())
        expected = [bucket_start + index * 3_600 for index in range(4)]
        if now_epoch < bucket_end:
            continue
        if len(ordered) != 4 or [row["open_epoch"] for row in ordered] != expected:
            continue
        aggregated.append({
            "open_epoch": bucket_start,
            "open": ordered[0]["open"],
            "high": max(row["high"] for row in ordered),
            "low": min(row["low"] for row in ordered),
            "close": ordered[-1]["close"],
        })
    return aggregated


def compare_h4_buckets(app_style, direct_h4):
    """Compare only the timestamps covered by the H1-derived H4 sample."""
    app_by_time = {row["open_epoch"]: row for row in app_style}
    direct_by_time = {row["open_epoch"]: row for row in direct_h4}
    if not app_by_time:
        return {
            "status": "INCONCLUSIVE_NO_COMPLETE_H1_DERIVED_H4_BUCKETS",
            "app_style_h4_buckets": 0,
            "direct_h4_outside_h1_window_count": len(direct_by_time),
        }

    window_start = min(app_by_time)
    window_end = max(app_by_time)
    direct_in_window = {
        stamp: row for stamp, row in direct_by_time.items()
        if window_start <= stamp <= window_end
    }
    direct_outside_count = len(direct_by_time) - len(direct_in_window)
    shared = sorted(set(app_by_time) & set(direct_in_window))
    exact_matches, mismatches = [], []
    for stamp in shared:
        left, right = app_by_time[stamp], direct_in_window[stamp]
        exact = all(left[key] == right[key] for key in ("open", "high", "low", "close"))
        sample = {
            "open_utc": datetime.fromtimestamp(stamp, timezone.utc).isoformat(),
            "h1_aggregated": {key: left[key] for key in ("open", "high", "low", "close")},
            "direct_h4": {key: right[key] for key in ("open", "high", "low", "close")},
            "exact_ohlc_match": exact,
        }
        (exact_matches if exact else mismatches).append(sample)

    direct_only = sorted(set(direct_in_window) - set(app_by_time))
    app_only = sorted(set(app_by_time) - set(direct_in_window))
    return {
        "status": "OBSERVED",
        "h1_window_start_utc": datetime.fromtimestamp(window_start, timezone.utc).isoformat(),
        "h1_window_end_utc": datetime.fromtimestamp(window_end, timezone.utc).isoformat(),
        "app_style_h4_buckets": len(app_by_time),
        "direct_h4_buckets_in_h1_window": len(direct_in_window),
        "direct_h4_outside_h1_window_count": direct_outside_count,
        "shared_bucket_count": len(shared),
        "direct_h4_only_bucket_count": len(direct_only),
        "app_style_h4_only_bucket_count": len(app_only),
        "direct_h4_only_buckets_utc": [
            datetime.fromtimestamp(stamp, timezone.utc).isoformat() for stamp in direct_only[-20:]
        ],
        "app_style_h4_only_buckets_utc": [
            datetime.fromtimestamp(stamp, timezone.utc).isoformat() for stamp in app_only[-20:]
        ],
        "shared_bucket_exact_ohlc_matches": len(exact_matches),
        "shared_bucket_ohlc_mismatches": len(mismatches),
        "shared_bucket_mismatch_examples": mismatches[-10:],
    }


def compare_h1_h4_aggregation():
    """Compare Biquote's direct H4 sample with Gold AI's strict H1-bucket rule."""
    try:
        h1_status, h1_payload = get_json(BIQUOTE_BASE, "/api/XAUUSD/ohlc?interval=1h&limit=100")
        h4_status, h4_payload = get_json(BIQUOTE_BASE, "/api/XAUUSD/ohlc?interval=4h&limit=100")
        if (h1_status != 200 or h4_status != 200
                or h1_payload.get("symbol") != "XAUUSD" or h4_payload.get("symbol") != "XAUUSD"
                or h1_payload.get("interval") != "1h" or h4_payload.get("interval") != "4h"
                or not isinstance(h1_payload.get("bars"), list)
                or not isinstance(h4_payload.get("bars"), list)):
            raise ValueError("unexpected H1/H4 response identity or bars")

        now_epoch = time.time()
        h1_closed = []
        h4_closed = []
        for item in h4_payload["bars"]:
            try:
                row = parse_bar(item)
                if not row["is_open"]:
                    h4_closed.append(row)
            except Exception:
                continue
        for item in h1_payload["bars"]:
            try:
                row = parse_bar(item)
                if not row["is_open"]:
                    h1_closed.append(row)
            except Exception:
                continue

        app_style = aggregate_h1_to_h4(h1_payload["bars"], now_epoch)
        comparison = compare_h4_buckets(app_style, h4_closed)
        comparison.update({
            "h1_closed_bars": len(h1_closed),
            "direct_h4_closed_bars": len(h4_closed),
            "source_scope": "Biquote reference snapshots only; not the Gold AI runtime feed or Market4You broker data.",
            "note": "Comparison is restricted to the shared H1 history window. Direct H4 and H1-derived H4 may use different upstream construction; differences are diagnostic, not an automatic failure or price-parity threshold.",
        })
        return comparison
    except Exception as exc:
        return {"status": "UNAVAILABLE", "error": repr(exc)}

def closed_run(summary, now):
    """Describe consecutive observed closes. Never waive a gap or infer its cause."""
    rows = summary["closed"]
    if (not rows or summary["malformed"] or summary["bad_ohlc"] or
            summary["off_grid"] or summary["duplicates"] or
            rows[-1]["open_epoch"] + INTERVAL > now):
        return {"status": "INCONCLUSIVE"}
    start = len(rows) - 1
    while start and rows[start]["open_epoch"] - rows[start - 1]["open_epoch"] == INTERVAL:
        start -= 1
    return {
        "status": "OBSERVED",
        "consecutive_closed": len(rows) - start,
        "first_open_utc": datetime.fromtimestamp(rows[start]["open_epoch"], timezone.utc).isoformat(),
        "preceding_gap": describe_gap(rows[start - 1], rows[start], INTERVAL) if start else None,
        "current_forming_bar": summary["current_forming_bar"],
    }


def activity(first, second):
    """Record movement independently of historical continuity and acceptance."""
    if not second:
        return "INCONCLUSIVE"
    for item in (first, second):
        if (item.get("closed_run", {}).get("status") != "OBSERVED" or
                item.get("tick_time_epoch") is None or not item.get("tick_source")):
            return "INCONCLUSIVE"
    if first["tick_source"] != second["tick_source"]:
        return "SOURCE_CHANGED"
    if (second["tick_time_epoch"] > first["tick_time_epoch"] and
            second["latest_closed_open_epoch"] - first["latest_closed_open_epoch"] == INTERVAL and
            first["closed_run"]["current_forming_bar"] and second["closed_run"]["current_forming_bar"]):
        return "TICK_AND_M5_ADVANCED"
    return "ADVANCE_NOT_CONFIRMED"


def transition_context(first, second):
    """Classify only actual receipt coverage, never infer that a broker closed."""
    result = {"scope": "ScoreCM winter schedule context only. No XAUS session inference."}
    for key in ("tick_received_utc", "ohlc_received_utc"):
        try:
            start, end = (parse_iso_utc(s.get(key)) for s in (first, second or {}))
        except (TypeError, ValueError, OverflowError, OSError):
            result[key] = "MISSING"
            continue
        if end <= start or end - start > 2 * INTERVAL:
            result[key] = "INCONCLUSIVE"
            continue
        day = datetime.fromtimestamp(start, timezone.utc)
        if day.date().isoformat() < "2026-11-01" or day.weekday() >= 5:
            result[key] = "OUTSIDE_WEEKDAY_REFERENCE"
            continue
        result[key] = "NO_REFERENCE_BOUNDARY"
        for hour, label in ((22, "BREAK_START"), (23, "BREAK_END")):
            boundary = day.replace(hour=hour, minute=0, second=0, microsecond=0).timestamp()
            if start < boundary <= end:
                result[key] = label
    return result


def main():
    report = {
        "provider": "Biquote public XAUUSD reference feed",
        "tested_at_utc": datetime.now(timezone.utc).isoformat(),
        "purpose": "QA-only M5 rollover, exact multi-interval gap endpoints, H1-to-H4 aggregation and same-window XAUS comparison; not production acceptance.",
        "checks": [],
        "status": "INCONCLUSIVE",
        "session_context": {
            "reference": "ScoreCM published XAUUSD hours effective 2026-11-01",
            "timezone": "GMT/UTC",
            "trading_window": "23:00–21:59",
            "daily_break": "22:00–22:59",
            "source_url": "https://www.scorecm.com/en/insights/news/forex/updated-trading-hours-due-to-us-daylight-saving-time",
            "caveat": "Biquote identifies ScoreCM.com as the tick source but documents mixed OHLC bootstrap/tick/MT5 sourcing. Gap overlap is context only, not proof that a missing candle is an expected session break."
        }
    }
    try:
        status, health = get_json(BIQUOTE_BASE, "/health")
        report["health"] = {"http_status": status, "body": health}
        add_check(report, "health_endpoint", status == 200, {"status": status})
    except Exception as error:
        report["health_error"] = repr(error)
        add_check(report, "health_endpoint", False, {"error": repr(error)})

    histories = {}
    first = fetch_sample(report, "before_rollover", histories)
    report["samples"] = [first]
    # Even a stale tick or a recent gap needs a second observation.
    wait_seconds = INTERVAL - (time.time() % INTERVAL) + 15
    report["rollover_wait_seconds"] = round(wait_seconds, 2)
    time.sleep(wait_seconds)
    second = fetch_sample(report, "after_rollover", histories)
    history = compare_history(histories.get("before_rollover"), histories.get("after_rollover"))
    add_check(report, "closed_m5_history_stable", history["status"] == "STABLE_OVERLAP", history)
    report["samples"].append(second)
    first_closed = first.get("latest_closed_open_epoch")
    second_closed = second.get("latest_closed_open_epoch")
    if first_closed is not None and second_closed is not None:
        advance = second_closed - first_closed
        add_check(report, "closed_m5_bar_advanced_one_window", advance == INTERVAL,
                  {"first_latest_closed_open": first_closed,
                   "second_latest_closed_open": second_closed,
                   "advance_seconds": advance})
    else:
        add_check(report, "closed_m5_bar_advanced_one_window", False,
                  {"first_latest_closed_open": first_closed,
                   "second_latest_closed_open": second_closed})
    first_open = first.get("latest_open_bar_epoch")
    if first_open is not None:
        add_check(report, "forming_bar_transitioned_to_closed",
                  second_closed == first_open,
                  {"first_forming_bar_open": first_open,
                   "second_latest_closed_open": second_closed})
    if first.get("tick_source") and second.get("tick_source"):
        add_check(report, "tick_source_stable",
                  first["tick_source"] == second["tick_source"],
                  {"first": first["tick_source"], "second": second["tick_source"]})
    report["sample_interval_seconds"] = round(
        parse_iso_utc(second["sampled_at_utc"]) - parse_iso_utc(first["sampled_at_utc"]), 2
    )
    report["observed_activity_only"] = activity(first, second)
    failed = [row["name"] for row in report["checks"] if not row["passed"]]
    if first.get("market_state") != "open":
        report["status"] = "INCONCLUSIVE_MARKET_NOT_OPEN"
    elif failed:
        report["status"] = "REJECTED"
    else:
        report["status"] = "PASS_CANDIDATE"
    report["reference_transition"] = transition_context(first, second)
    report["failed_checks"] = failed
    report["comparable_pairs"] = sum(
        item["cross_source_comparison"]["status"] == "COMPARABLE" for item in report["samples"]
    )
    report["interval_observations"] = coverage_snapshot()
    report["h1_h4_aggregation_comparison"] = compare_h1_h4_aggregation()
    report["status_scope"] = "Biquote M5 rollover candidate; multi-interval gaps and H1-to-H4 comparisons are diagnostics only. No production feed acceptance or broker parity."
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2, sort_keys=True), flush=True)
    # Candidate-provider outages never block the Gold AI APK build.
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
