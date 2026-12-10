"""
City places from Le Havre Seine Métropole open data, normalised into one file.

The city publishes each dataset as a zipped GeoJSON in EPSG:3950 (RGF93 / CC50).
We reproject to WGS84, reduce polygons to a centroid, and map each dataset's
own column names onto a common {cat, name, sub, lat, lon, extra} shape.
"""
from __future__ import annotations

import io
import json
import re
import zipfile
from typing import Any, Callable

from pyproj import Transformer

from .common import http, iso, log, now

BASE = "https://data.lehavreseinemetropole.fr/api/v1/file/data/"

_to_wgs84: dict[str, Transformer] = {}


def _transformer(crs: str) -> Transformer:
    if crs not in _to_wgs84:
        _to_wgs84[crs] = Transformer.from_crs(crs, "EPSG:4326", always_xy=True)
    return _to_wgs84[crs]


def _clean(v: Any) -> str:
    return re.sub(r"\s+", " ", str(v or "")).strip()


def _title(v: Any) -> str:
    s = _clean(v)
    # Many city datasets are SHOUTED; soften them but keep short acronyms.
    if s.isupper() and len(s) > 4:
        s = s.title().replace("D'", "d'").replace("L'", "l'").replace(" De ", " de ") \
             .replace(" Du ", " du ").replace(" Des ", " des ").replace(" La ", " la ") \
             .replace(" Le ", " le ").replace(" Et ", " et ")
    return s


def _points(geom: dict[str, Any]) -> list[list[float]]:
    t, c = geom.get("type"), geom.get("coordinates")
    if t == "Point":
        return [c]
    if t in ("MultiPoint", "LineString"):
        return c
    if t in ("Polygon", "MultiLineString"):
        return c[0] if t == "Polygon" else [p for line in c for p in line]
    if t == "MultiPolygon":
        return [p for poly in c for p in poly[0]]
    return []


def _load(path: str, s) -> tuple[list[dict[str, Any]], str]:
    r = s.get(BASE + path + "/json", timeout=90)
    r.raise_for_status()
    z = zipfile.ZipFile(io.BytesIO(r.content))
    data = json.loads(z.read(z.namelist()[0]).decode("utf-8-sig"))
    crs = (data.get("crs") or {}).get("properties", {}).get("name", "EPSG:3950")
    crs = "EPSG:" + re.sub(r"\D", "", crs.split("::")[-1]) if "EPSG" in crs.upper() else "EPSG:3950"
    return data.get("features", []), crs


def _centroid(feat: dict[str, Any], crs: str) -> tuple[float, float] | None:
    pts = _points(feat.get("geometry") or {})
    if not pts:
        return None
    x = sum(p[0] for p in pts) / len(pts)
    y = sum(p[1] for p in pts) / len(pts)
    if crs != "EPSG:4326" and abs(x) > 180:
        x, y = _transformer(crs).transform(x, y)
    return round(y, 6), round(x, 6)


# (dataset path, category, mapper(props) -> (name, sub, extra) | None)
Mapper = Callable[[dict[str, Any]], "tuple[str, str, dict[str, Any]] | None"]

DATASETS: list[tuple[str, str, Mapper]] = [
    ("159/SANITAIRE", "toilets",
     lambda p: (_clean(p.get("TYPE")) or "Toilettes", _clean(p.get("LOCALISATION")),
                {"auto": _clean(p.get("AUTOMATIQUE")) == "oui"})),
    ("84214/DEFIBRILLATEUR", "aed",
     lambda p: (_title(p.get("NOM")) or "Défibrillateur",
                _title(f"{_clean(p.get('ADR_NUM'))} {_clean(p.get('ADR_VOIE'))}"),
                {"free_access": _clean(p.get("ACC_LIB")).lower() == "oui"})),
    ("102/CIRCUIT_PATRIMOINE_SITE", "heritage",
     lambda p: (_clean(p.get("NOM_SITE")), _clean(p.get("NOM_ITINERAIRE")),
                {"trail": p.get("NUM_ITINERAIRE"), "step": _clean(p.get("NUM_SITE"))})),
    ("172/GEV_PARC_ET_JARDIN", "parks",
     lambda p: (_clean(p.get("NOM")), f"{p.get('SURFACE')} ha" if p.get("SURFACE") else "",
                {"play_3_6": bool(p.get("AJ_3_6")), "play_6_12": bool(p.get("AJ_6_12")),
                 "hectares": p.get("SURFACE")})),
    ("170/GEV_ESPACES_LUDIQUES", "play",
     lambda p: (_clean(p.get("NOM_PI")) or _clean(p.get("TYPE")), _clean(p.get("TYPE")), {})),
    ("138/EQUIPEMENT", "sport",
     lambda p: (_clean(p.get("ETIQUETTE") or p.get("TOPONYME")), _clean(p.get("TYPE_S")),
                {"municipal": _clean(p.get("MUNICIPAL")) == "oui"})),
    ("65/STATIONNEMENT_BORNE_ELECTRIQUE", "ev",
     lambda p: ("Borne de recharge", _clean(p.get("LOCALISATION")),
                {"capacity": p.get("CAPACITE")})),
    ("16/STATIONNEMENT_PARC", "parking",
     lambda p: (_clean(p.get("NOM_PARC")) or _clean(p.get("ETIQUETTE")),
                "Gratuit" if _clean(p.get("TYPE")).lower() == "libre" else "Payant",
                {"capacity": p.get("NB_PLACE_TOTAL"), "pmr": p.get("NB_PLACE_GIGGIC"),
                 "free": _clean(p.get("TYPE")).lower() == "libre"})),
    ("156/CANISITE", "dogs",
     lambda p: ("Canisite", " — ".join(x for x in (_clean(p.get("LOCALISATION")),
                                                   _clean(p.get("LOCALISATION_DETAIL"))) if x), {})),
    ("84205/DECHETS_CTRECYCLAGE", "recycling",
     lambda p: (_clean(p.get("NOM")), _clean(p.get("ADRESSE")), {})),
    ("179/ACCESS_STATIONNEMENT_PMR", "pmr",
     lambda p: ("Place PMR" if (p.get("NOMBRE") or 1) == 1 else f"{p.get('NOMBRE')} places PMR",
                _clean(f"{_clean(p.get('NUM_VOIE'))} {_clean(p.get('VOIE'))}"),
                {"count": p.get("NOMBRE"), "width": _clean(p.get("LARGEUR")),
                 "kerb": _clean(p.get("ACCESS_TROTTOIR")), "access": _clean(p.get("ACCESSIBILITE"))})),
    ("178/ACCESS_TRAVERSEE_PIETONNE", "crossing",
     lambda p: ("Traversée sonorisée", " — ".join(x for x in (_clean(p.get("VOIE")), _clean(p.get("PRECISION_LOCALISATION"))) if x), {})),
    ("84210/RANDO_POI", "nature",
     lambda p: (_clean(p.get("ETIQUETTE") or p.get("TOPONYME") or p.get("NATURE")).capitalize(),
                _clean(p.get("NATURE")).capitalize(), {"route": p.get("NUM_ITINERAIRE")})),
]

CATEGORIES = {
    "toilets":   {"fr": "Toilettes publiques",      "en": "Public toilets"},
    "aed":       {"fr": "Défibrillateurs",          "en": "Defibrillators"},
    "heritage":  {"fr": "Patrimoine",               "en": "Heritage"},
    "parks":     {"fr": "Parcs et jardins",         "en": "Parks & gardens"},
    "play":      {"fr": "Jeux et loisirs",          "en": "Play & leisure"},
    "sport":     {"fr": "Sport",                    "en": "Sports"},
    "ev":        {"fr": "Bornes électriques",       "en": "EV chargers"},
    "parking":   {"fr": "Parkings",                 "en": "Car parks"},
    "dogs":      {"fr": "Canisites",                "en": "Dog areas"},
    "recycling": {"fr": "Centres de recyclage",     "en": "Recycling centres"},
    "nature":    {"fr": "Balades nature",           "en": "Nature walks"},
    "pmr":       {"fr": "Stationnement PMR",        "en": "Disabled parking"},
    "crossing":  {"fr": "Traversées sonorisées",    "en": "Audible crossings"},
}


def _line_parts(geom: dict[str, Any]) -> list[list[list[float]]]:
    """A route's separate stretches: one for a LineString, one per line of a MultiLineString."""
    t, c = geom.get("type"), geom.get("coordinates")
    if t == "LineString":
        return [c]
    if t == "MultiLineString":
        return list(c)
    return []


def _thin(parts: list[list[list[float]]], budget: int = 220) -> list[list[list[float]]]:
    """Fewer points for phones: each stretch keeps both its ends, the points between are thinned."""
    step = max(1, sum(len(p) for p in parts) // budget)
    out = []
    for p in parts:
        if len(p) < 2:
            continue
        kept = p[::step]
        if (len(p) - 1) % step:
            kept.append(p[-1])
        out.append(kept)
    return out


def _trails(s) -> list[dict[str, Any]]:
    feats, crs = _load("101/CIRCUIT_PATRIMOINE_ITINERAIRE", s)
    tf = _transformer(crs)
    trails: dict[int, dict[str, Any]] = {}
    for f in feats:
        p = f.get("properties") or {}
        num = p.get("NUM_ITINERAIRE")
        geom = f.get("geometry") or {}
        pts = _points(geom)
        line = [[round(y, 5), round(x, 5)] for x, y in (tf.transform(*pt[:2]) for pt in pts)]
        parts = [[[round(y, 5), round(x, 5)] for x, y in (tf.transform(*pt[:2]) for pt in part)]
                 for part in _line_parts(geom)]
        t = trails.setdefault(num, {"num": num, "name": _clean(p.get("NOM_ITINERAIRE")),
                                    "detail": _clean(p.get("COMPLEMENT")), "length_m": 0, "line": [], "parts": []})
        t["length_m"] += int(p.get("SHAPE.LEN") or 0)
        t["line"].extend(line)
        t["parts"].extend(parts)
    for t in trails.values():
        step = max(1, len(t["line"]) // 150)     # keep payloads phone-sized
        t["line"] = t["line"][::step]
        # "line" runs the stretches together (a straight jump between two of them);
        # "parts" keeps them apart, for drawing the route on a map.
        t["parts"] = _thin(t["parts"])
    return sorted(trails.values(), key=lambda t: t["num"] or 0)


def build() -> dict[str, Any]:
    s = http()
    places: list[dict[str, Any]] = []
    for path, cat, mapper in DATASETS:
        try:
            feats, crs = _load(path, s)
        except Exception as exc:
            log.warning("places dataset %s failed: %s", path, exc)
            continue
        kept = 0
        for i, f in enumerate(feats):
            mapped = mapper(f.get("properties") or {})
            pos = _centroid(f, crs)
            if not mapped or not pos or not mapped[0]:
                continue
            name, sub, extra = mapped
            places.append({"id": f"{cat}-{i}", "cat": cat, "name": name, "sub": sub,
                           "lat": pos[0], "lon": pos[1],
                           **({"extra": extra} if extra else {})})
            kept += 1
        log.info("places %-12s %4d", cat, kept)

    try:
        trails = _trails(s)
    except Exception as exc:
        log.warning("heritage trails failed: %s", exc)
        trails = []

    return {"generated_at": iso(now()), "categories": CATEGORIES, "places": places, "trails": trails}
