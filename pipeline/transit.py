"""
Static transit data: LiA stops/lines, per-stop daily departures, ferries.

The app gets live delays straight from LiA's GTFS-Realtime TripUpdate feed,
but most of those updates carry only a *delay* relative to the schedule, not
a clock time. So the app needs the scheduled departures of the stops around
the user. Shipping the whole timetable to a phone would be several MB; instead
we publish one small file per stop: `transit/stops/<stop_id>.json`, holding
today's and tomorrow's departures. The app fetches only the 3–6 stops nearby.
"""
from __future__ import annotations

import colorsys
import csv
import hashlib
import io
import os
import zipfile
from collections import Counter, defaultdict
from datetime import date, datetime, timedelta
from typing import Any
from zoneinfo import ZoneInfo

from .common import PARIS, http, iso, log, now, write_json

LIA_GTFS = "https://opendata.transports-lia.fr/gtfs/GTFS.zip"
FERRY_DATASET = "https://transport.data.gouv.fr/api/datasets/68d266d252e129fe5f600b5d"
FERRY_FALLBACK = ("https://static.data.gouv.fr/resources/horaires-des-traversees-brittany-ferries/"
                  "20261125-223126/gtfs-brittanyferries.zip")

# LiA's GTFS ships no route colours, so each line gets a stable colour derived
# from its id: it never changes between runs, and nothing is invented.


def _rows(z: zipfile.ZipFile, name: str) -> list[dict[str, str]]:
    return list(csv.DictReader(io.TextIOWrapper(z.open(name), encoding="utf-8-sig")))


def _hash_colour(key: str) -> tuple[str, str]:
    h = int(hashlib.md5(key.encode()).hexdigest()[:6], 16) / 0xFFFFFF
    r, g, b = colorsys.hls_to_rgb(h, 0.42, 0.62)
    return f"{int(r*255):02X}{int(g*255):02X}{int(b*255):02X}", "FFFFFF"


def _services_on(cal_dates: list[dict[str, str]], calendar: list[dict[str, str]], d: date) -> set[str]:
    ds = d.strftime("%Y%m%d")
    active: set[str] = set()
    wd = ("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")[d.weekday()]
    for c in calendar:
        if c["start_date"] <= ds <= c["end_date"] and c.get(wd) == "1":
            active.add(c["service_id"])
    for c in cal_dates:
        if c["date"] == ds:
            (active.add if c["exception_type"] == "1" else active.discard)(c["service_id"])
    return active


def _secs(t: str) -> int:
    h, m, s = (int(x) for x in t.split(":"))
    return h * 3600 + m * 60 + s


def lia(out_dir: str) -> dict[str, Any]:
    s = http()
    z = zipfile.ZipFile(io.BytesIO(s.get(LIA_GTFS, timeout=180).content))
    routes = _rows(z, "routes.txt")
    stops = _rows(z, "stops.txt")
    trips = _rows(z, "trips.txt")
    cal_dates = _rows(z, "calendar_dates.txt") if "calendar_dates.txt" in z.namelist() else []
    calendar = _rows(z, "calendar.txt") if "calendar.txt" in z.namelist() else []

    route_out = []
    for r in routes:
        short = r["route_short_name"] or r["route_id"]
        is_tram = r["route_type"] == "0"
        colour, text = (r["route_color"], r["route_text_color"]) if r["route_color"] else \
            _hash_colour(r["route_id"])
        route_out.append({"id": r["route_id"], "short": short, "long": r["route_long_name"],
                          "type": "tram" if is_tram else "bus", "color": colour, "text": text or "FFFFFF"})

    trip_info = {t["trip_id"]: (t["route_id"], t["trip_headsign"], t["service_id"]) for t in trips}

    today = now().date()
    days = [today, today + timedelta(days=1)]
    active = {d: _services_on(cal_dates, calendar, d) for d in days}

    per_stop: dict[str, dict[str, list]] = defaultdict(lambda: {d.isoformat(): [] for d in days})
    stop_routes: dict[str, set[str]] = defaultdict(set)
    headsigns: dict[tuple[str, str], Counter] = defaultdict(Counter)

    # First pass: each trip's last stop. A bus *arriving* at its terminus is not a
    # departure anyone can board, so those rows are left out of the boards.
    last_seq: dict[str, int] = {}
    with z.open("stop_times.txt") as fh:
        for row in csv.DictReader(io.TextIOWrapper(fh, encoding="utf-8-sig")):
            seq = int(row["stop_sequence"])
            if seq > last_seq.get(row["trip_id"], -1):
                last_seq[row["trip_id"]] = seq

    with z.open("stop_times.txt") as fh:
        for row in csv.DictReader(io.TextIOWrapper(fh, encoding="utf-8-sig")):
            info = trip_info.get(row["trip_id"])
            if not info:
                continue
            if int(row["stop_sequence"]) == last_seq.get(row["trip_id"]):
                stop_routes[row["stop_id"]].add(info[0])
                continue
            route_id, headsign, service = info
            stop_routes[row["stop_id"]].add(route_id)
            dep = row["departure_time"] or row["arrival_time"]
            if not dep:
                continue
            for d in days:
                if service in active[d]:
                    # stop_sequence lets the app propagate a GTFS-RT delay from
                    # the last updated upstream stop down to this one.
                    per_stop[row["stop_id"]][d.isoformat()].append(
                        [_secs(dep), route_id, headsign, row["trip_id"], int(row["stop_sequence"])])

    stop_dir = os.path.join(out_dir, "transit", "stops")
    os.makedirs(stop_dir, exist_ok=True)
    for old in os.listdir(stop_dir):          # drop stops that left the network
        os.remove(os.path.join(stop_dir, old))

    stop_out = []
    written = 0
    for st in stops:
        sid = st["stop_id"]
        if st.get("location_type") not in ("", "0", None) or sid not in stop_routes:
            continue
        stop_out.append({"id": sid, "name": st["stop_name"], "lat": float(st["stop_lat"]),
                         "lon": float(st["stop_lon"]), "routes": sorted(stop_routes[sid]),
                         "access": st.get("wheelchair_boarding") == "1"})
        deps = per_stop.get(sid)
        if deps:
            for k in deps:
                deps[k].sort()
            write_json(os.path.join(stop_dir, f"{sid}.json"),
                       {"stop": sid, "tz": "Europe/Paris", "days": deps})
            written += 1

    log.info("LiA: %d routes, %d stops, %d departure files", len(route_out), len(stop_out), written)
    return {"generated_at": iso(now()), "routes": route_out, "stops": stop_out}


def ferries() -> dict[str, Any]:
    s = http()
    url = FERRY_FALLBACK
    try:
        meta = s.get(FERRY_DATASET, timeout=30).json()
        gtfs = [r for r in meta.get("resources", []) if (r.get("format") or "").upper() == "GTFS"]
        if gtfs:
            url = gtfs[0].get("original_url") or gtfs[0].get("url") or url
    except Exception as exc:
        log.warning("ferry dataset lookup failed, using pinned URL: %s", exc)

    z = zipfile.ZipFile(io.BytesIO(s.get(url, timeout=120).content))
    agency = _rows(z, "agency.txt")
    tz = ZoneInfo(agency[0].get("agency_timezone") or "Europe/Paris") if agency else PARIS
    stops = {r["stop_id"]: r["stop_name"] for r in _rows(z, "stops.txt")}
    trips = {t["trip_id"]: t for t in _rows(z, "trips.txt")}
    dates: dict[str, list[str]] = defaultdict(list)
    for c in _rows(z, "calendar_dates.txt"):
        if c["exception_type"] == "1":
            dates[c["service_id"]].append(c["date"])
    times: dict[str, list[dict[str, str]]] = defaultdict(list)
    for st in _rows(z, "stop_times.txt"):
        times[st["trip_id"]].append(st)

    horizon = now() + timedelta(days=21)
    out = []
    for tid, seq in times.items():
        seq.sort(key=lambda r: int(r["stop_sequence"]))
        if len(seq) < 2 or "FR LEH" not in (seq[0]["stop_id"], seq[-1]["stop_id"]):
            continue
        trip = trips.get(tid)
        if not trip:
            continue
        for d in dates.get(trip["service_id"], []):
            base = datetime.strptime(d, "%Y%m%d").replace(tzinfo=tz)
            dep = base + timedelta(seconds=_secs(seq[0]["departure_time"]))
            arr = base + timedelta(seconds=_secs(seq[-1]["arrival_time"]))
            if now() <= dep <= horizon:
                out.append({
                    "depart": iso(dep), "arrive": iso(arr),
                    "from": stops.get(seq[0]["stop_id"], seq[0]["stop_id"]),
                    "to": stops.get(seq[-1]["stop_id"], seq[-1]["stop_id"]),
                    "outbound": seq[0]["stop_id"] == "FR LEH",
                })
    out.sort(key=lambda f: f["depart"])
    log.info("ferries: %d Le Havre sailings in the next 3 weeks", len(out))
    return {"generated_at": iso(now()), "operator": "Brittany Ferries", "sailings": out}
