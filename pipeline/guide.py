"""
The city guide: where to eat, sleep, drink, shop, and what to see.

Two sources, merged:
  * The Le Havre Étretat tourist office's own listings (monuments & museums,
    restaurants, bars, hotels, guest houses, campsites, cinemas, theatres):
    curated, with a photo, a description, hours text and GPS position.
  * OpenStreetMap, for everything else around: bakeries, cafés, pharmacies,
    supermarkets, ATMs… with machine-readable opening hours, which we turn into
    a weekly schedule so the app can say "open now, closes at 23:00".

When both describe the same place (same kind, similar name, < 120 m apart) they
become one entry: the tourist office's photo and text, OpenStreetMap's hours.
Places inside the official UNESCO perimeter get a badge.
"""
from __future__ import annotations

import io
import json
import re
import time
import unicodedata
import zipfile
from datetime import datetime, timedelta
from math import cos, radians, sqrt
from typing import Any

from bs4 import BeautifulSoup
from pyproj import Transformer

from . import events as ev
from .common import http, iso, log, now

TOURIST_OFFICE: list[tuple[str, str, str]] = [
    ("/a-voir-a-faire/visiter/patrimoine-musees/", "see", "heritage"),
    ("/ou-manger-ou-sortir/ou-manger/restaurants/", "eat", "restaurant"),
    ("/ou-manger-ou-sortir/sortir/bars/", "drink", "bar"),
    ("/dormir/hotels/", "sleep", "hotel"),
    ("/dormir/appart-hotels/", "sleep", "aparthotel"),
    ("/dormir/chambres-dhotes/", "sleep", "guesthouse"),
    ("/dormir/campings/", "sleep", "camping"),
    ("/ou-manger-ou-sortir/sortir/cinemas/", "culture", "cinema"),
    ("/ou-manger-ou-sortir/sortir/theatres-salles-de-spectacles/", "culture", "theatre"),
]

# OpenStreetMap tag value -> (group, kind)
OSM_KINDS: dict[str, tuple[str, str]] = {
    "restaurant": ("eat", "restaurant"), "fast_food": ("eat", "fast_food"),
    "cafe": ("eat", "cafe"), "ice_cream": ("eat", "ice_cream"),
    "bar": ("drink", "bar"), "pub": ("drink", "bar"),
    "bakery": ("shop", "bakery"), "pastry": ("shop", "bakery"), "chocolate": ("shop", "delicatessen"),
    "cheese": ("shop", "delicatessen"), "wine": ("shop", "delicatessen"), "seafood": ("shop", "delicatessen"),
    "supermarket": ("shop", "grocery"), "convenience": ("shop", "grocery"), "marketplace": ("shop", "market"),
    "pharmacy": ("health", "pharmacy"),
    "atm": ("service", "atm"), "post_office": ("service", "post"),
    "hotel": ("sleep", "hotel"), "guest_house": ("sleep", "guesthouse"), "hostel": ("sleep", "hostel"),
    "apartment": ("sleep", "aparthotel"), "camp_site": ("sleep", "camping"),
    "museum": ("see", "museum"), "gallery": ("see", "gallery"),
    "attraction": ("see", "attraction"), "viewpoint": ("see", "viewpoint"),
    "cinema": ("culture", "cinema"), "theatre": ("culture", "theatre"), "library": ("culture", "library"),
}

# Le Havre, Sainte-Adresse and the inner suburbs.
BBOX = (49.465, 0.055, 49.555, 0.235)

# Public Overpass mirrors. Shared CI runners get rate-limited by the main one,
# so try them all, a few rounds, before giving up.
OVERPASS = [
    "https://overpass-api.de/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
]
MIN_OSM_PLACES = 300

UNESCO_URL = "https://data.lehavreseinemetropole.fr/api/v1/file/data/50/PERIMETRE_UNESCO/json"


# --------------------------------------------------------------------------- #
# Opening hours (the common subset of the OSM syntax)
# --------------------------------------------------------------------------- #

DAYS = ["Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"]


def _days(spec: str) -> list[int] | None:
    out: list[int] = []
    for part in spec.split(","):
        part = part.strip()
        if "-" in part:
            a, b = part.split("-", 1)
            if a not in DAYS or b not in DAYS:
                return None
            i, j = DAYS.index(a), DAYS.index(b)
            out += list(range(i, j + 1)) if i <= j else list(range(i, 7)) + list(range(0, j + 1))
        elif part in DAYS:
            out.append(DAYS.index(part))
        else:
            return None
    return out


def _minutes(t: str) -> int | None:
    m = re.fullmatch(r"(\d{1,2}):(\d{2})", t.strip())
    if not m:
        return None
    return int(m.group(1)) * 60 + int(m.group(2))


def parse_opening_hours(raw: str | None) -> list[list[list[int]]] | None:
    """
    "Mo-Fr 12:00-14:30,19:00-23:00; Sa 19:00-02:00; Su off" ->
    7 lists (Mon..Sun) of [start, end] minutes; end may pass 1440 (after midnight).
    Returns None for anything outside the common subset (seasons, dates, "PH"
    only rules…), so the app shows the raw text instead of guessing.
    """
    if not raw:
        return None
    raw = raw.strip()
    if raw == "24/7":
        return [[[0, 1440]] for _ in range(7)]
    week: list[list[list[int]] | None] = [None] * 7
    for rule in [r.strip() for r in raw.split(";") if r.strip()]:
        if rule.startswith("PH"):
            continue                                     # public holidays: not modelled
        rule = re.sub(r",\s*PH\b", "", rule)
        m = re.fullmatch(r"(?:([A-Za-z,\- ]+?)\s+)?(off|closed|[\d:,\- ]+)", rule)
        if not m:
            return None
        days = _days(m.group(1).replace(" ", "")) if m.group(1) else list(range(7))
        if days is None:
            return None
        if m.group(2) in ("off", "closed"):
            for d in days:
                week[d] = []
            continue
        spans = []
        for span in m.group(2).split(","):
            if "-" not in span:
                return None
            a, b = (_minutes(x) for x in span.split("-", 1))
            if a is None or b is None:
                return None
            spans.append([a, b if b > a else b + 1440])
        for d in days:
            week[d] = spans                              # later rules override earlier ones
    if all(w is None for w in week):
        return None
    return [w or [] for w in week]


# --------------------------------------------------------------------------- #
# Helpers
# --------------------------------------------------------------------------- #

def _norm(s: str) -> str:
    s = unicodedata.normalize("NFD", s or "").encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9 ]+", " ", s)


STOP = {"le", "la", "les", "l", "de", "du", "des", "d", "et", "restaurant", "hotel", "bar", "cafe", "the", "a", "au", "havre"}


def _tokens(s: str) -> set[str]:
    return {t for t in _norm(s).split() if t and t not in STOP}


def _similar(a: str, b: str) -> bool:
    ta, tb = _tokens(a), _tokens(b)
    if not ta or not tb:
        return False
    return len(ta & tb) / min(len(ta), len(tb)) >= 0.6


def _dist_m(a: dict, b: dict) -> float:
    dy = (a["lat"] - b["lat"]) * 111_320
    dx = (a["lon"] - b["lon"]) * 111_320 * cos(radians(a["lat"]))
    return sqrt(dx * dx + dy * dy)


def _clean(s: Any) -> str:
    return re.sub(r"\s+", " ", str(s or "")).strip()


# --------------------------------------------------------------------------- #
# Tourist office
# --------------------------------------------------------------------------- #

COORDS = re.compile(r'(4[89]\.\d{4,})\s*,\s*(-?[01]\.\d{4,})')


def _detail(scraper: ev.LeHavreEventsScraper, url: str) -> dict[str, Any]:
    soup = scraper._get_soup(url)
    if soup is None:
        return {}
    out: dict[str, Any] = {}

    for heading in soup.find_all(["h2", "h3", "h4"]):
        if _norm(heading.get_text()).strip() == "descriptif":
            chunks = []
            for sib in heading.find_next_siblings():
                if sib.name in ("h2", "h3", "h4") or sib.find(["h2", "h3", "h4"]):
                    break
                t = _clean(sib.get_text(" "))
                if t:
                    chunks.append(t)
            out["description"] = " ".join(chunks)[:1500]
            break

    hours = [_clean(li.get_text(" ")) for li in soup.select("div.cat-ouverture li")]
    if not hours:
        block = soup.select_one("div.cat-ouverture")
        if block:
            hours = [_clean(block.get_text(" ")).replace("Ouvertures et horaires individuel", "").strip()]
    out["hours_text"] = " · ".join(h for h in hours if h)[:400]

    prices = [_clean(li.get_text(" ")) for li in soup.select("ul.tarifs-list li")]
    if prices:
        out["price"] = " | ".join(prices)[:300]
    features = [_clean(li.get_text(" ")) for li in soup.select("div.cat-equipement-service li")]
    if features:
        out["features"] = features[:12]
    cap = soup.select_one("div.cat-capacite")
    if cap:
        out["capacity"] = _clean(cap.get_text(" ")).replace("Capacité", "").strip()[:120]

    for script in soup.select('script[type="application/ld+json"]'):
        try:
            data = json.loads(script.string or "")
        except (ValueError, TypeError):
            continue
        if isinstance(data, dict) and data.get("address"):
            if data.get("telephone"):
                out["phone"] = _clean(data["telephone"])
            if data.get("email"):
                out["email"] = _clean(data["email"])
            addr = (data.get("address") or {}).get("streetAddress") or ""
            out["address"] = ", ".join(_clean(p) for p in re.split(r"<br\s*/?>", addr) if _clean(p))
            break

    m = COORDS.search(str(soup))
    if m:
        out["lat"], out["lon"] = round(float(m.group(1)), 6), round(float(m.group(2)), 6)
    return out


def tourist_office(previous: dict[str, dict]) -> list[dict[str, Any]]:
    scraper = ev.LeHavreEventsScraper(delay=0.5)
    fresh_after = now().replace(tzinfo=None) - timedelta(days=7)
    out: list[dict[str, Any]] = []
    seen: set[str] = set()
    for path, group, kind in TOURIST_OFFICE:
        ev.CATEGORIES["_guide"] = path                    # reuse the listing walker
        cards = scraper.scrape_category("_guide", max_pages=12)
        log.info("guide: %-12s %3d cards", kind, len(cards))
        for c in cards:
            pid = "ot-" + c["id"]
            if pid in seen:
                continue
            seen.add(pid)
            place = {
                "id": pid, "group": group, "kind": kind, "source": "ot",
                "name": c["title"], "city": c.get("city", ""), "image": c.get("image_url", ""),
                "url": c["url"],
            }
            prev = previous.get(pid)
            reuse = False
            if prev and prev.get("lat") and prev.get("scraped_at"):
                try:
                    reuse = datetime.fromisoformat(prev["scraped_at"][:19]) >= fresh_after
                except ValueError:
                    pass
            if reuse:
                place.update({k: v for k, v in prev.items() if k not in place or not place[k]})
            else:
                place.update(_detail(scraper, c["url"]))
                place["scraped_at"] = now().isoformat(timespec="seconds")
            if place.get("lat"):
                out.append(place)
    ev.CATEGORIES.pop("_guide", None)
    return out


# --------------------------------------------------------------------------- #
# OpenStreetMap
# --------------------------------------------------------------------------- #

def openstreetmap() -> list[dict[str, Any]]:
    s, e, n, w = BBOX[0], BBOX[1], BBOX[2], BBOX[3]
    bbox = f"{s},{e},{n},{w}"
    q = f"""[out:json][timeout:120];
(
 nwr["amenity"~"^(restaurant|cafe|fast_food|bar|pub|ice_cream|pharmacy|atm|post_office|cinema|theatre|library|marketplace)$"]["name"]({bbox});
 nwr["tourism"~"^(hotel|guest_house|hostel|apartment|camp_site|museum|gallery|viewpoint|attraction)$"]({bbox});
 nwr["shop"~"^(bakery|pastry|supermarket|convenience|seafood|cheese|wine|chocolate)$"]["name"]({bbox});
);
out center tags;"""
    session = http()
    data = None
    for attempt in range(3):
        for url in OVERPASS:
            try:
                r = session.post(url, data={"data": q}, timeout=90)
                r.raise_for_status()
                candidate = r.json()
                if len(candidate.get("elements", [])) >= MIN_OSM_PLACES:
                    data = candidate
                    break
                log.warning("overpass %s returned only %d elements", url, len(candidate.get("elements", [])))
            except Exception as exc:
                log.warning("overpass %s failed (round %d): %s", url, attempt + 1, str(exc)[:200])
        if data is not None:
            break
        time.sleep(20 * (attempt + 1))
    if data is None:
        raise RuntimeError("all Overpass endpoints failed")

    out = []
    for el in data.get("elements", []):
        t = el.get("tags", {})
        key = t.get("amenity") or t.get("tourism") or t.get("shop")
        if key not in OSM_KINDS:
            continue
        group, kind = OSM_KINDS[key]
        lat = el.get("lat") or (el.get("center") or {}).get("lat")
        lon = el.get("lon") or (el.get("center") or {}).get("lon")
        name = t.get("name") or ""
        if not lat or not name and kind not in ("viewpoint", "atm"):
            continue
        hours_raw = t.get("opening_hours")
        p = {
            "id": f"osm-{el['type'][0]}{el['id']}", "group": group, "kind": kind, "source": "osm",
            "name": name or ("Point de vue" if kind == "viewpoint" else "Distributeur"),
            "lat": round(lat, 6), "lon": round(lon, 6),
            "address": " ".join(x for x in (t.get("addr:housenumber"), t.get("addr:street")) if x),
            "city": t.get("addr:city", ""),
            "phone": t.get("phone") or t.get("contact:phone") or "",
            "website": t.get("website") or t.get("contact:website") or "",
        }
        if t.get("cuisine"):
            p["cuisine"] = [c.strip() for c in t["cuisine"].split(";") if c.strip()][:3]
        if hours_raw:
            p["hours_raw"] = hours_raw[:200]
            week = parse_opening_hours(hours_raw)
            if week is not None:
                p["hours"] = week
        tags = []
        if t.get("wheelchair") == "yes":
            tags.append("wheelchair")
        if t.get("outdoor_seating") == "yes":
            tags.append("terrace")
        if t.get("diet:vegetarian") in ("yes", "only"):
            tags.append("vegetarian")
        if t.get("diet:vegan") in ("yes", "only"):
            tags.append("vegan")
        if t.get("takeaway") in ("yes", "only"):
            tags.append("takeaway")
        if tags:
            p["tags"] = tags
        if t.get("stars"):
            p["stars"] = t["stars"][:1]
        if key == "atm" and t.get("operator"):
            p["name"] = f"Distributeur {t['operator']}"
        out.append(p)
    return out


# --------------------------------------------------------------------------- #
# UNESCO perimeter
# --------------------------------------------------------------------------- #

def unesco_polygons() -> list[list[tuple[float, float]]]:
    raw = http().get(UNESCO_URL, timeout=60).content
    z = zipfile.ZipFile(io.BytesIO(raw))
    data = json.loads(z.read(z.namelist()[0]).decode("utf-8-sig"))
    tf = Transformer.from_crs("EPSG:3950", "EPSG:4326", always_xy=True)
    polys = []
    for f in data.get("features", []):
        g = f.get("geometry") or {}
        rings = [g["coordinates"][0]] if g.get("type") == "Polygon" else \
            [p[0] for p in g.get("coordinates", [])] if g.get("type") == "MultiPolygon" else []
        for ring in rings:
            polys.append([tuple(reversed(tf.transform(x, y))) for x, y, *_ in ring])   # (lat, lon)
    return polys


def _inside(lat: float, lon: float, poly: list[tuple[float, float]]) -> bool:
    inside = False
    j = len(poly) - 1
    for i in range(len(poly)):
        yi, xi = poly[i]
        yj, xj = poly[j]
        if (yi > lat) != (yj > lat) and lon < (xj - xi) * (lat - yi) / (yj - yi) + xi:
            inside = not inside
        j = i
    return inside


# --------------------------------------------------------------------------- #
# Assembly
# --------------------------------------------------------------------------- #

def merge(ot: list[dict], osm: list[dict]) -> list[dict]:
    """Fold each OSM duplicate of a tourist-office place into it."""
    used: set[str] = set()
    by_group: dict[str, list[dict]] = {}
    for p in osm:
        by_group.setdefault(p["group"], []).append(p)
    for p in ot:
        for o in by_group.get(p["group"], []):
            if o["id"] in used or _dist_m(p, o) > 120 or not _similar(p["name"], o["name"]):
                continue
            used.add(o["id"])
            for k in ("hours", "hours_raw", "website", "cuisine", "tags", "stars"):
                if o.get(k) and not p.get(k):
                    p[k] = o[k]
            if o.get("phone") and not p.get("phone"):
                p["phone"] = o["phone"]
            break
    return ot + [o for o in osm if o["id"] not in used]


def build(previous: dict[str, Any] | None) -> dict[str, Any]:
    prev_by_id = {p["id"]: p for p in (previous or {}).get("places", [])}

    try:
        ot = tourist_office(prev_by_id)
    except Exception as exc:
        log.warning("tourist office guide failed, keeping previous: %s", exc)
        ot = [p for p in prev_by_id.values() if p.get("source") == "ot"]
    try:
        osm = openstreetmap()
    except Exception as exc:
        log.warning("OpenStreetMap failed, keeping previous: %s", exc)
        osm = [p for p in prev_by_id.values() if p.get("source") == "osm"]
    if len(osm) < MIN_OSM_PLACES:
        # Publishing a guide without OSM silently drops ~900 places and every
        # "open now" schedule. Better to keep yesterday's complete file.
        raise RuntimeError(f"only {len(osm)} OpenStreetMap places — not publishing a partial guide")

    places = merge(ot, osm)

    # Permanently closed listings, and anything beyond a day trip (Étretat is
    # ~28 km out; 35 km keeps it while dropping the far end of the region).
    centre = {"lat": 49.4944, "lon": 0.1079}
    places = [p for p in places
              if not re.search(r"\[?\bferm[ée]\b\]?", p["name"], re.I) or not p["name"].lstrip().startswith("[")]
    places = [p for p in places if _dist_m(centre, p) <= 35_000]

    for p in places:
        p.pop("unesco", None)        # recomputed every run, never carried over
    try:
        polys = unesco_polygons()
        for p in places:
            # Only monuments get the badge: a pizzeria inside the perimeter is
            # technically in the World Heritage zone, but that's noise.
            # Monuments and museums only: private galleries and bare viewpoints
            # inside the perimeter aren't what the badge promises.
            monument = p["kind"] in ("heritage", "museum") or (p["source"] == "ot" and p["group"] == "see")
            if monument and any(_inside(p["lat"], p["lon"], poly) for poly in polys):
                p["unesco"] = True
    except Exception as exc:
        log.warning("UNESCO perimeter failed: %s", exc)

    counts: dict[str, int] = {}
    for p in places:
        counts[p["kind"]] = counts.get(p["kind"], 0) + 1
    log.info("guide: %d places (%d tourist office, %d OSM) — %s",
             len(places), len(ot), len(places) - len(ot),
             ", ".join(f"{k} {v}" for k, v in sorted(counts.items(), key=lambda kv: -kv[1])[:10]))
    return {"generated_at": iso(now()), "places": places}
