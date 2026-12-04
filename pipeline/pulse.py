"""
The hourly city pulse: everything the "Maintenant" tab shows, in one file.

Every source is fetched independently. If one fails, the previous value is
carried over from the last pulse and flagged `stale`, so a flaky upstream
never blanks a card in the app.
"""
from __future__ import annotations

import math
import re
from datetime import datetime, timedelta, timezone
from typing import Any, Callable

from google.transit import gtfs_realtime_pb2

from .common import LAT, LON, http, iso, log, now

OPEN_METEO = "https://api.open-meteo.com/v1/forecast"
MARINE = "https://marine-api.open-meteo.com/v1/marine"
AIR = "https://air-quality-api.open-meteo.com/v1/air-quality"
FUEL = ("https://data.economie.gouv.fr/api/explore/v2.1/catalog/datasets/"
        "prix-des-carburants-en-france-flux-instantane-v2/records")
LIA_ALERTS = "https://opendata.transports-lia.fr/gtfs-rt/Alert.pb"
VOI_GBFS = "https://api.voiapp.io/gbfs/fr/6bb6b5dc-1cda-4da7-9216-d3023a0bc54a/v2/336/gbfs.json"

# The beach and the harbour mouth, just off the digue Nord.
SEA_LAT, SEA_LON = 49.49, 0.09


# --------------------------------------------------------------------------- #
# Weather
# --------------------------------------------------------------------------- #

def weather(s) -> dict[str, Any]:
    r = s.get(OPEN_METEO, timeout=30, params={
        "latitude": LAT, "longitude": LON, "timezone": "Europe/Paris",
        "current": "temperature_2m,apparent_temperature,weather_code,is_day,"
                   "wind_speed_10m,wind_gusts_10m,wind_direction_10m,"
                   "precipitation,relative_humidity_2m,cloud_cover",
        "hourly": "temperature_2m,apparent_temperature,precipitation_probability,"
                  "weather_code,wind_speed_10m,uv_index,is_day",
        "daily": "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,"
                 "uv_index_max,precipitation_probability_max,wind_speed_10m_max",
        "forecast_days": 4,
    })
    r.raise_for_status()
    j = r.json()
    c = j["current"]
    h = j["hourly"]

    # Keep the next 24 hours starting from the current hour.
    start = c["time"][:13]
    idx = next((i for i, t in enumerate(h["time"]) if t[:13] >= start), 0)
    hours = [{
        "time": h["time"][i],
        "temp": h["temperature_2m"][i],
        "feels": h["apparent_temperature"][i],
        "rain": h["precipitation_probability"][i],
        "code": h["weather_code"][i],
        "wind": h["wind_speed_10m"][i],
        "uv": h["uv_index"][i],
        "day": bool(h["is_day"][i]),
    } for i in range(idx, min(idx + 24, len(h["time"])))]

    d = j["daily"]
    days = [{
        "date": d["time"][i],
        "code": d["weather_code"][i],
        "max": d["temperature_2m_max"][i],
        "min": d["temperature_2m_min"][i],
        "sunrise": d["sunrise"][i],
        "sunset": d["sunset"][i],
        "uv": d["uv_index_max"][i],
        "rain": d["precipitation_probability_max"][i],
        "wind": d["wind_speed_10m_max"][i],
    } for i in range(len(d["time"]))]

    return {
        "now": {
            "temp": c["temperature_2m"], "feels": c["apparent_temperature"],
            "code": c["weather_code"], "day": bool(c["is_day"]),
            "wind": c["wind_speed_10m"], "gusts": c["wind_gusts_10m"],
            "wind_dir": c["wind_direction_10m"], "rain_mm": c["precipitation"],
            "humidity": c["relative_humidity_2m"], "clouds": c["cloud_cover"],
        },
        "hours": hours,
        "days": days,
    }


# --------------------------------------------------------------------------- #
# Sea & tides
# --------------------------------------------------------------------------- #

# Less than this between two turns is a wiggle of the curve, not a tide (the
# smallest tides at Le Havre still range over 2.5 m).
MIN_SWING = 0.5


def find_tides(pts: list[tuple[datetime, float]]) -> list[dict[str, Any]]:
    """
    Turning points of the sea-level curve (evenly spaced samples), refined to
    the minute with a parabola through each sampled extremum and its two
    neighbours. The app does the same in data/Tides.kt when this file is late.

    Le Havre has a long high-water stand (the "tenue du plein"), so the curve
    is flat at the top for 2+ hours. That plateau can produce two shallow
    maxima close together, with a dip between them; we drop the dip and keep
    the higher of any pair under 4 h apart.
    """
    out: list[dict[str, Any]] = []
    for i in range(1, len(pts) - 1):
        (t0, y0), (t1, y1), (t2, y2) = pts[i - 1], pts[i], pts[i + 1]
        is_high = y1 >= y0 and y1 > y2
        is_low = y1 <= y0 and y1 < y2
        if not (is_high or is_low):
            continue
        denom = y0 - 2 * y1 + y2
        offset = 0.5 * (y0 - y2) / denom if denom else 0.0   # in steps, within ±0.5
        offset = max(-0.5, min(0.5, offset))
        peak = y1 - 0.25 * (y0 - y2) * offset
        step = (t2 - t1) if offset >= 0 else (t1 - t0)
        out.append({
            "time": iso(t1 + step * offset),
            "type": "high" if is_high else "low",
            "height": round(peak, 2),
        })

    merged: list[dict[str, Any]] = []
    for t in out:
        if merged and merged[-1]["type"] == t["type"]:
            gap = (datetime.fromisoformat(t["time"]) - datetime.fromisoformat(merged[-1]["time"]))
            if gap < timedelta(hours=4):
                better = t if (t["height"] > merged[-1]["height"]) == (t["type"] == "high") else merged[-1]
                merged[-1] = better
                continue
        elif merged and abs(t["height"] - merged[-1]["height"]) < MIN_SWING:
            continue   # a dip on the stand, not a turn: the next high joins the last one
        merged.append(t)
    return merged


TIDE_STEP = timedelta(minutes=15)


def sea(s) -> dict[str, Any]:
    r = s.get(MARINE, timeout=30, params={
        "latitude": SEA_LAT, "longitude": SEA_LON, "timezone": "GMT",
        "current": "wave_height,wave_period,sea_surface_temperature",
        "minutely_15": "sea_level_height_msl",
        "past_days": 1, "forecast_days": 3,
    })
    r.raise_for_status()
    j = r.json()
    c = j["current"]
    m = j["minutely_15"]
    # Every time is written with the one offset the answer gives, even across a change of clocks.
    start = (datetime.fromisoformat(m["time"][0]).replace(tzinfo=timezone.utc)
             - timedelta(seconds=j.get("utc_offset_seconds", 0)))
    levels = m["sea_level_height_msl"]
    tides = find_tides([(start + i * TIDE_STEP, v) for i, v in enumerate(levels) if v is not None])
    t_now = now()
    # The curve from half a day ago on, for the app to draw the tide and its high-water stand.
    first = max(0, int((t_now - timedelta(hours=12) - start) / TIDE_STEP))
    upcoming = [t for t in tides if datetime.fromisoformat(t["time"]) >= t_now - timedelta(minutes=30)]
    prev = [t for t in tides if datetime.fromisoformat(t["time"]) < t_now]
    rising = bool(prev and prev[-1]["type"] == "low")
    return {
        "waves": c["wave_height"],
        "wave_period": c["wave_period"],
        "water_temp": c["sea_surface_temperature"],
        "tide": {
            "rising": rising,
            # About three days of turns: the app drops past ones itself, so a
            # late run still leaves it the next tides to show.
            "next": upcoming[:12],
            "approx": True,   # model-derived, not SHOM official tables
            "curve": {"start": iso(start + first * TIDE_STEP), "step": 15, "levels": levels[first:]},
        },
    }


# --------------------------------------------------------------------------- #
# Air
# --------------------------------------------------------------------------- #

POLLENS = ("alder_pollen", "birch_pollen", "grass_pollen", "mugwort_pollen", "olive_pollen", "ragweed_pollen")


def air(s) -> dict[str, Any]:
    r = s.get(AIR, timeout=30, params={
        "latitude": LAT, "longitude": LON, "timezone": "Europe/Paris",
        "current": "european_aqi,pm2_5,pm10,nitrogen_dioxide,ozone," + ",".join(POLLENS),
    })
    r.raise_for_status()
    c = r.json()["current"]
    pollen = {k.replace("_pollen", ""): c.get(k) for k in POLLENS if c.get(k) is not None}
    top = max(pollen.items(), key=lambda kv: kv[1] or 0) if pollen else (None, 0)
    return {
        "aqi": c.get("european_aqi"),
        "pm25": c.get("pm2_5"), "pm10": c.get("pm10"),
        "no2": c.get("nitrogen_dioxide"), "o3": c.get("ozone"),
        "pollen": pollen,
        "pollen_top": top[0] if (top[1] or 0) > 0 else None,
    }


# --------------------------------------------------------------------------- #
# Indice Plage
# --------------------------------------------------------------------------- #

def beach_index(w: dict[str, Any] | None, sea_: dict[str, Any] | None) -> dict[str, Any] | None:
    """
    A 0–10 "should I go to the beach?" score for the next few hours.

    Deliberately simple and explainable: start at 10, subtract for each thing
    that would ruin the outing, and report the biggest culprit as the reason.

    The app works the same score out itself from the hours it shows
    (composeApp/.../data/BeachIndex.kt): change both together.
    """
    if not w:
        return None
    hours = w["hours"][:4] or []
    if not hours:
        return None
    feels = sum(h["feels"] for h in hours) / len(hours)
    wind = max(h["wind"] for h in hours)
    rain = max((h["rain"] or 0) for h in hours)
    uv = max((h["uv"] or 0) for h in hours)
    daylight = sum(1 for h in hours if h["day"])
    water = (sea_ or {}).get("water_temp")
    waves = (sea_ or {}).get("waves")

    penalties: list[tuple[float, str]] = []
    if feels < 8:
        penalties.append((5, "cold"))
    elif feels < 12:
        penalties.append((3.5, "cold"))
    elif feels < 16:
        penalties.append((2, "cool"))
    elif feels < 19:
        penalties.append((0.75, "cool"))
    elif feels > 30:
        penalties.append((1, "hot"))

    if wind >= 45:
        penalties.append((3.5, "storm"))
    elif wind >= 32:
        penalties.append((2.5, "wind"))
    elif wind >= 22:
        penalties.append((1.25, "breeze"))

    if rain >= 70:
        penalties.append((3.5, "rain"))
    elif rain >= 40:
        penalties.append((1.75, "showers"))

    if waves is not None and waves >= 2:
        penalties.append((1.5, "waves"))
    if water is not None and water < 13 and feels >= 19:
        penalties.append((0.5, "cold_water"))

    score = 10 - sum(p for p, _ in penalties)
    if daylight == 0:
        score = min(score, 3)
        penalties.append((99, "night"))
    score = int(round(max(0, min(10, score))))
    reason = max(penalties, key=lambda p: p[0])[1] if penalties else "perfect"
    return {
        "score": score,
        "reason": reason,
        "feels": round(feels, 1), "wind": round(wind), "rain": rain,
        "uv": round(uv, 1), "water": water,
    }


# --------------------------------------------------------------------------- #
# Fuel
# --------------------------------------------------------------------------- #

FUELS = ("gazole", "sp95", "e10", "sp98", "e85", "gplc")


def fuel(s) -> dict[str, Any]:
    r = s.get(FUEL, timeout=30, params={
        "where": f"within_distance(geom, geom'POINT({LON} {LAT})', 12km)",
        "limit": 100,
    })
    r.raise_for_status()
    stations = []
    for x in r.json().get("results", []):
        prices = {f: x.get(f"{f}_prix") for f in FUELS if x.get(f"{f}_prix") is not None}
        if not prices:
            continue
        updated = max((x.get(f"{f}_maj") or "") for f in prices)
        stations.append({
            "id": str(x.get("id")),
            "address": (x.get("adresse") or "").title(),
            "city": (x.get("ville") or "").title(),
            "lat": x.get("latitude") and float(x["latitude"]) / (100000 if abs(float(x["latitude"])) > 90 else 1),
            "lon": x.get("longitude") and float(x["longitude"]) / (100000 if abs(float(x["longitude"])) > 180 else 1),
            "prices": prices,
            "updated": updated[:16],
            "h24": "Automate CB 24/24" in (x.get("services") or ""),
        })
    cheapest = {}
    for f in FUELS:
        cand = [st for st in stations if f in st["prices"]]
        if cand:
            best = min(cand, key=lambda st: st["prices"][f])
            cheapest[f] = {"id": best["id"], "price": best["prices"][f]}
    return {"stations": stations, "cheapest": cheapest}


# --------------------------------------------------------------------------- #
# LiA alerts & Voi
# --------------------------------------------------------------------------- #

def _tr(ts) -> str:
    if not ts.translation:
        return ""
    for t in ts.translation:
        if t.language in ("fr", "fr-FR", ""):
            return t.text.strip()
    return ts.translation[0].text.strip()


def lia_alerts(s) -> list[dict[str, Any]]:
    r = s.get(LIA_ALERTS, timeout=30)
    r.raise_for_status()
    feed = gtfs_realtime_pb2.FeedMessage()
    feed.ParseFromString(r.content)
    ts_now = int(now().timestamp())
    out = []
    for e in feed.entity:
        a = e.alert
        periods = [(p.start or 0, p.end or 0) for p in a.active_period]
        if periods and not any(st <= ts_now and (en == 0 or en >= ts_now) for st, en in periods):
            continue
        routes = sorted({ie.route_id or ie.trip.route_id for ie in a.informed_entity if ie.route_id or ie.trip.route_id})
        stops = sorted({ie.stop_id for ie in a.informed_entity if ie.stop_id})
        title, text = _tr(a.header_text), _tr(a.description_text)
        # The operator occasionally publishes test messages to the live feed.
        if re.match(r"\s*test\b", text, re.I) or re.match(r"\s*test\b", title, re.I):
            continue
        out.append({
            "id": e.id,
            "title": title,
            "text": text[:600],
            "routes": routes,
            "stops": stops,
            "effect": gtfs_realtime_pb2.Alert.Effect.Name(a.effect) if a.effect else "UNKNOWN_EFFECT",
        })
    return out


def voi(s) -> dict[str, Any]:
    root = s.get(VOI_GBFS, timeout=30).json()["data"]
    feeds = {f["name"]: f["url"] for f in root[next(iter(root))]["feeds"]}
    types = {t["vehicle_type_id"]: t.get("form_factor", "other")
             for t in s.get(feeds["vehicle_types"], timeout=30).json()["data"]["vehicle_types"]}
    bikes = s.get(feeds["free_bike_status"], timeout=30).json()["data"]["bikes"]
    counts: dict[str, int] = {}
    for b in bikes:
        if b.get("is_disabled") or b.get("is_reserved"):
            continue
        ff = types.get(b.get("vehicle_type_id"), "other")
        counts[ff] = counts.get(ff, 0) + 1
    return {"available": sum(counts.values()), "by_type": counts, "feed": feeds["free_bike_status"]}


# --------------------------------------------------------------------------- #
# Assembly
# --------------------------------------------------------------------------- #

def _events_slice(events: list[dict[str, Any]]) -> dict[str, Any]:
    today = now().date()
    # This weekend; on a Sunday, still the current one (as the app's agenda counts it).
    sat = today - timedelta(days=1) if today.weekday() == 6 else today + timedelta(days=(5 - today.weekday()) % 7)
    sun = sat + timedelta(days=1)

    def spans(e, d):
        try:
            a = datetime.strptime(e["date_start"], "%Y-%m-%d").date()
            b = datetime.strptime(e.get("date_end") or e["date_start"], "%Y-%m-%d").date()
        except (KeyError, ValueError):
            return False
        return a <= d <= b

    def slim(e):
        return {k: e.get(k) for k in ("id", "title", "category", "image_url", "city", "venue",
                                      "date_start", "date_end", "time_start", "is_free", "price_min")}

    today_ev = sorted([e for e in events if spans(e, today)],
                      key=lambda e: (not e.get("is_free"), e.get("time_start") or "99"))
    weekend = [e for e in events if spans(e, sat) or spans(e, sun)]
    return {
        "today": [slim(e) for e in today_ev[:12]],
        "today_count": len(today_ev),
        "weekend_count": len(weekend),
    }


def build(previous: dict[str, Any] | None, events: list[dict[str, Any]],
          ferries: dict[str, Any] | None) -> dict[str, Any]:
    s = http()
    prev = previous or {}
    out: dict[str, Any] = {"generated_at": iso(now()), "stale": []}

    def run(key: str, fn: Callable[[], Any]) -> Any:
        try:
            value = fn()
            out[key] = value
            return value
        except Exception as exc:  # carry the last good value forward
            log.warning("pulse source %s failed: %s", key, exc)
            out[key] = prev.get(key)
            out["stale"].append(key)
            return out[key]

    w = run("weather", lambda: weather(s))
    sea_ = run("sea", lambda: sea(s))
    run("air", lambda: air(s))
    run("fuel", lambda: fuel(s))
    run("lia_alerts", lambda: lia_alerts(s))
    run("voi", lambda: voi(s))
    out["beach"] = beach_index(w, sea_)
    out["events"] = _events_slice(events)

    if ferries:
        t = now()
        # Two days or so of sailings, so a late run still has the next ones.
        out["ferries"] = [f for f in ferries.get("sailings", [])
                          if datetime.fromisoformat(f["depart"]) >= t][:8]
    else:
        out["ferries"] = prev.get("ferries", [])
    return out
