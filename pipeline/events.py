#!/usr/bin/env python3
"""
LH GO! — Le Havre events scraper.

Scrapes the Le Havre / Etretat tourism agenda and writes a clean JSON feed
that the Android app consumes directly from GitHub raw.

Why this is a rewrite (v3.0):
  The v2.1 scraper drove a headless Chrome through Selenium and looked for
  dates in `DD/MM/YYYY` form inside `.date`-ish CSS classes. The site never
  renders dates that way, so `date`, `time`, `description`, `ticket_url`,
  `organizer` and `audience` came out empty on all 459 collected events.
  Because `date` was always empty, the expiry filter and the date sort never
  fired either, so the feed just accumulated dead events for 15 months.

  The site turns out to be fully server-rendered: pagination is a plain
  `?id1[currentPage]=N` query parameter and every detail page carries both a
  `div.cat-ouverture` block with exact French dates/times and a JSON-LD
  `PostalAddress`. So there is no need for a browser at all — plain HTTP is
  faster, has no ChromeDriver version coupling, and runs anywhere.

robots.txt compliance: /agenda/ and /fr/fiche/ are both allowed. The only
disallowed agenda parameter is `?id1[geo]=`, which this scraper never uses.
"""

from __future__ import annotations

import argparse
import json
import logging
import os
import re
import sys
import time
import unicodedata
from datetime import date, datetime
from typing import Any, Iterable
from urllib.parse import urljoin

import requests
from bs4 import BeautifulSoup
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry

logging.basicConfig(level=logging.INFO, format="%(asctime)s - %(levelname)s - %(message)s")
logger = logging.getLogger("lhgo.scraper")

BASE_URL = "https://www.lehavre-etretat-tourisme.com"

# Every agenda category the site publishes. Add a slug here to widen coverage —
# nothing else needs to change.
CATEGORIES: dict[str, str] = {
    "concerts": "/agenda/a-ne-pas-manquer/concerts/",
    "expositions": "/agenda/a-ne-pas-manquer/expositions/",
    "festivals": "/agenda/a-ne-pas-manquer/festivals/",
    "spectacles": "/agenda/a-ne-pas-manquer/spectacles/",
    "vide-greniers": "/agenda/a-ne-pas-manquer/vide-greniers/",
    "evenements-nautiques": "/agenda/a-ne-pas-manquer/evenements-nautiques/",
    "tout": "/agenda/tout-lagenda/",
}
DEFAULT_CATEGORIES = ["concerts", "expositions", "festivals", "spectacles",
                      "vide-greniers", "evenements-nautiques"]

USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)

# The listing uses abbreviations ("nov", "déc", "janv"), the detail pages use
# full names ("novembre", "décembre"). Keys here are accent-stripped and
# lowercased, so both forms resolve through the same table.
MONTHS_FR: dict[str, int] = {
    "janvier": 1, "janv": 1, "jan": 1,
    "fevrier": 2, "fevr": 2, "fev": 2,
    "mars": 3,
    "avril": 4, "avr": 4,
    "mai": 5,
    "juin": 6,
    "juillet": 7, "juil": 7, "jui": 7,
    "aout": 8,
    "septembre": 9, "sept": 9, "sep": 9,
    "octobre": 10, "oct": 10,
    "novembre": 11, "nov": 11,
    "decembre": 12, "dec": 12,
}

STREET_WORDS = (
    "rue", "avenue", "boulevard", "place", "route", "quai", "impasse",
    "chemin", "allee", "square", "esplanade", "cours", "passage", "promenade",
    "sente", "venelle", "parvis", "rond-point", "voie",
)

MONTH_RE = "|".join(sorted(MONTHS_FR, key=len, reverse=True))
TIME_RE = r"(?:\s*(?:a|à)\s*(\d{1,2})\s*h\s*(\d{2})?)?"


def _strip_accents(text: str) -> str:
    return "".join(c for c in unicodedata.normalize("NFD", text) if unicodedata.category(c) != "Mn")


def _norm(text: str) -> str:
    """Lowercase, accent-free, whitespace-collapsed — for pattern matching only."""
    out = re.sub(r"\s+", " ", _strip_accents(text or "").lower()).strip()
    # French writes the first of the month as "1er"; drop the ordinal so the
    # day regexes below see a bare number.
    return re.sub(r"\b(\d{1,2})\s*(?:er|ere|eme)\b", r"\1", out)


def _clean(text: str | None) -> str:
    return re.sub(r"\s+", " ", (text or "").replace("\xa0", " ")).strip()


def _month_number(token: str) -> int | None:
    return MONTHS_FR.get(_norm(token).rstrip("."))


# --------------------------------------------------------------------------- #
# Date parsing
# --------------------------------------------------------------------------- #

def parse_fr_date(text: str) -> date | None:
    """Parse a single French date such as '10 nov 2026' or '3 décembre 2026'."""
    if not text:
        return None
    m = re.search(rf"(\d{{1,2}})\s*({MONTH_RE})\.?\s*(\d{{4}})", _norm(text))
    if not m:
        return None
    month = _month_number(m.group(2))
    if not month:
        return None
    try:
        return date(int(m.group(3)), month, int(m.group(1)))
    except ValueError:
        return None


def parse_opening_line(line: str) -> dict[str, Any] | None:
    """
    Parse one line of the 'Ouvertures et horaires' block.

    Handles the four shapes the site actually emits:
        Le 03 décembre 2026 à 20h00
        Le 06 décembre 2026
        Du 10 novembre 2026 au 10 décembre 2026 à 20h00
        Du 04 décembre 2026 au 06 décembre 2026
    plus the compact range 'Du 4 au 6 décembre 2026'.
    """
    norm = _norm(line)
    if not norm:
        return None

    def _time(h: str | None, mi: str | None) -> str:
        if not h:
            return ""
        return f"{int(h):02d}:{int(mi or 0):02d}"

    # Full range: Du <d> <month> <year> au <d> <month> <year> [à HHhMM]
    m = re.search(
        rf"du\s+(\d{{1,2}})\s*({MONTH_RE})\.?\s*(\d{{4}})\s+au\s+"
        rf"(\d{{1,2}})\s*({MONTH_RE})\.?\s*(\d{{4}}){TIME_RE}",
        norm,
    )
    if m:
        start = _safe_date(m.group(3), m.group(2), m.group(1))
        end = _safe_date(m.group(6), m.group(5), m.group(4))
        if start:
            return {"start": start, "end": end or start,
                    "time": _time(m.group(7), m.group(8)), "label": _clean(line)}

    # Compact range: Du <d> au <d> <month> <year> [à HHhMM]
    m = re.search(
        rf"du\s+(\d{{1,2}})\s+au\s+(\d{{1,2}})\s*({MONTH_RE})\.?\s*(\d{{4}}){TIME_RE}",
        norm,
    )
    if m:
        start = _safe_date(m.group(4), m.group(3), m.group(1))
        end = _safe_date(m.group(4), m.group(3), m.group(2))
        if start:
            return {"start": start, "end": end or start,
                    "time": _time(m.group(5), m.group(6)), "label": _clean(line)}

    # Single date: [Le] <d> <month> <year> [à HHhMM]
    m = re.search(rf"(\d{{1,2}})\s*({MONTH_RE})\.?\s*(\d{{4}}){TIME_RE}", norm)
    if m:
        start = _safe_date(m.group(3), m.group(2), m.group(1))
        if start:
            return {"start": start, "end": start,
                    "time": _time(m.group(4), m.group(5)), "label": _clean(line)}

    return None


def _safe_date(year: str, month_token: str, day: str) -> date | None:
    month = _month_number(month_token)
    if not month:
        return None
    try:
        return date(int(year), month, int(day))
    except ValueError:
        return None


# --------------------------------------------------------------------------- #
# Address parsing
# --------------------------------------------------------------------------- #

def parse_street_address(raw: str) -> dict[str, str]:
    """
    Split a JSON-LD streetAddress into venue / street / postcode / city.

    The site packs all of it into one field separated by <br>, e.g.
        'Le Volcan<br>8 place Oscar Niemeyer<br>76600 LE HAVRE'
        'Centre historique<br>76700 HARFLEUR'
    """
    out = {"venue": "", "street": "", "postal_code": "", "city": "", "full_address": ""}
    if not raw:
        return out

    parts = [_clean(p) for p in re.split(r"<br\s*/?>|\n", raw)]
    parts = [p for p in parts if p]
    if not parts:
        return out

    # The postcode+city line is usually last, but scan from the end to be safe.
    tail_idx = None
    for i in range(len(parts) - 1, -1, -1):
        if re.match(r"^\d{5}\b", parts[i]):
            tail_idx = i
            break
    if tail_idx is not None:
        m = re.match(r"^(\d{5})\s*(.*)$", parts[tail_idx])
        out["postal_code"] = m.group(1)
        out["city"] = _clean(m.group(2))
        rest = parts[:tail_idx] + parts[tail_idx + 1:]
    else:
        rest = parts

    street_lines, venue_lines = [], []
    for p in rest:
        n = _norm(p)
        if re.match(r"^\d", n) or any(re.search(rf"\b{w}\b", n) for w in STREET_WORDS):
            street_lines.append(p)
        else:
            venue_lines.append(p)

    out["venue"] = " ".join(venue_lines)
    out["street"] = " ".join(street_lines)
    # A venue-less address still needs something in `street` for geocoding.
    if not out["street"] and out["venue"]:
        out["street"] = ""

    pieces = [out["venue"], out["street"], _clean(f"{out['postal_code']} {out['city']}")]
    out["full_address"] = ", ".join(p for p in pieces if p)
    return out


# --------------------------------------------------------------------------- #
# Price parsing
# --------------------------------------------------------------------------- #

def parse_prices(lines: list[str]) -> dict[str, Any]:
    """Turn the 'Tarifs' list into display text plus a sortable minimum."""
    out: dict[str, Any] = {"price": "", "price_min": None, "is_free": False}
    lines = [_clean(l) for l in lines if _clean(l)]
    if not lines:
        return out

    out["price"] = " | ".join(lines)
    if any("gratuit" in _norm(l) for l in lines):
        out["is_free"] = True
        out["price_min"] = 0.0

    amounts = []
    for l in lines:
        for m in re.finditer(r"(\d+(?:[.,]\d{1,2})?)\s*(?:€|euros?)", l, re.IGNORECASE):
            try:
                amounts.append(float(m.group(1).replace(",", ".")))
            except ValueError:
                pass
    if amounts:
        low = min(amounts)
        out["price_min"] = 0.0 if out["is_free"] else low
    return out


# --------------------------------------------------------------------------- #
# Scraper
# --------------------------------------------------------------------------- #

def image_src(img) -> str:
    """The picture's real address, or "". Lazy-loading pages put a blank
    data: SVG in src and the real address in data-src or a srcset; a data:
    URI is never kept (the app would show an empty grey box)."""
    if img is None:
        return ""
    candidates = [img.get(a) for a in ("src", "data-src", "data-lazy-src", "data-original")]
    sets = [img.get("data-srcset"), img.get("srcset")]
    picture = img.find_parent("picture")
    if picture is not None:
        sets += [s.get("data-srcset") or s.get("srcset") for s in picture.find_all("source")]
    candidates += [v.split(",")[0].strip().split(" ")[0] for v in sets if v]
    for v in candidates:
        v = (v or "").strip()
        if v and not v.startswith("data:"):
            return urljoin(BASE_URL, v)
    return ""


class LeHavreEventsScraper:
    def __init__(self, delay: float = 0.6, timeout: int = 30):
        self.timeout = timeout
        self.delay = delay
        self.session = requests.Session()
        self.session.headers.update({
            "User-Agent": USER_AGENT,
            "Accept-Language": "fr-FR,fr;q=0.9,en;q=0.8",
            "Accept": "text/html,application/xhtml+xml",
        })
        retry = Retry(
            total=4, backoff_factor=1.5,
            status_forcelist=(429, 500, 502, 503, 504),
            allowed_methods=frozenset(["GET"]),
        )
        self.session.mount("https://", HTTPAdapter(max_retries=retry))
        self.session.mount("http://", HTTPAdapter(max_retries=retry))

    # -- HTTP ------------------------------------------------------------- #

    def _get_soup(self, url: str, params: dict | None = None) -> BeautifulSoup | None:
        try:
            r = self.session.get(url, params=params, timeout=self.timeout)
            r.raise_for_status()
        except requests.RequestException as exc:
            logger.warning("GET failed for %s: %s", url, exc)
            return None
        time.sleep(self.delay)
        return BeautifulSoup(r.text, "lxml")

    # -- Listing ---------------------------------------------------------- #

    def scrape_category(self, slug: str, max_pages: int = 25) -> list[dict[str, Any]]:
        path = CATEGORIES.get(slug)
        if not path:
            logger.error("Unknown category %r (known: %s)", slug, ", ".join(CATEGORIES))
            return []

        url = urljoin(BASE_URL, path)
        events: list[dict[str, Any]] = []

        for page in range(1, max_pages + 1):
            params = None if page == 1 else {"id1[currentPage]": str(page)}
            soup = self._get_soup(url, params)
            if soup is None:
                break

            items = soup.select("div.list-item")
            if not items:
                logger.info("[%s] page %d empty — stopping", slug, page)
                break

            for item in items:
                parsed = self._parse_list_item(item, slug)
                if parsed:
                    events.append(parsed)
            logger.info("[%s] page %d: %d cards (running total %d)", slug, page, len(items), len(events))

            if not soup.select_one("a[href*='currentPage']"):
                break

        return events

    def _parse_list_item(self, item, category: str) -> dict[str, Any] | None:
        link = item.select_one("a.dsio-detail-button") or item.select_one("a[href*='/fiche/']")
        if not link or not link.get("href"):
            return None

        detail_url = urljoin(BASE_URL, link["href"])
        title = _clean(link.get_text())
        if not title:
            img = item.select_one("div.iG img")
            title = _clean(img.get("alt")) if img else ""
        if not title:
            return None

        # The stable Tourinsoft id lives in the wrapper class and the URL slug.
        event_id = ""
        wrapper = item.select_one("[class*='list-item-id1']") or item
        for cls in (wrapper.get("class") or []) + (item.get("class") or []):
            m = re.match(r"^list-item-([A-Z0-9]{8,})$", cls)
            if m:
                event_id = m.group(1)
                break
        if not event_id:
            m = re.search(r"_([A-Z0-9]{8,})/?$", detail_url)
            event_id = m.group(1) if m else detail_url

        img = item.select_one("div.iG img") or item.select_one("img")
        image_url = image_src(img)

        place = item.select_one("p.place")
        city = _clean(place.get_text(" ")) if place else ""

        deb = item.select_one("p.dateDeb")
        fin = item.select_one("p.dateFin")
        start = parse_fr_date(deb.get_text(" ") if deb else "")
        end = parse_fr_date(fin.get_text(" ") if fin else "")

        return {
            "id": event_id,
            "title": title,
            "category": category,
            "url": detail_url,
            "image_url": image_url,
            "city": city,
            "date_start": start.isoformat() if start else "",
            "date_end": (end or start).isoformat() if (end or start) else "",
            "time_start": "",
            "date_label": "",
            "occurrences": [],
            "venue": "",
            "street": "",
            "postal_code": "",
            "full_address": "",
            "phone": "",
            "price": "",
            "price_min": None,
            "is_free": False,
            "description": "",
            "ticket_url": "",
            "scraped_at": datetime.now().isoformat(timespec="seconds"),
        }

    # -- Detail ----------------------------------------------------------- #

    def enrich(self, event: dict[str, Any]) -> dict[str, Any]:
        soup = self._get_soup(event["url"])
        if soup is None:
            return event

        # --- dates & times, from the 'Ouvertures et horaires' block ------- #
        lines = [_clean(li.get_text(" ")) for li in soup.select("div.cat-ouverture li")]
        occurrences = [o for o in (parse_opening_line(l) for l in lines) if o]
        if occurrences:
            occurrences.sort(key=lambda o: o["start"])
            event["date_start"] = occurrences[0]["start"].isoformat()
            event["date_end"] = max(o["end"] for o in occurrences).isoformat()
            event["time_start"] = occurrences[0]["time"]
            event["date_label"] = " ; ".join(o["label"] for o in occurrences)
            event["occurrences"] = [
                {"date_start": o["start"].isoformat(),
                 "date_end": o["end"].isoformat(),
                 "time_start": o["time"]}
                for o in occurrences
            ]
        elif lines:
            event["date_label"] = " ; ".join(lines)

        # --- description --------------------------------------------------- #
        for heading in soup.find_all(["h2", "h3", "h4"]):
            if _norm(heading.get_text()) != "descriptif":
                continue
            chunks = []
            for sib in heading.find_next_siblings():
                # The sections after the description are not sibling headings —
                # they sit inside a `div.infos-pratiques` wrapper that holds its
                # own <h3>s. Stopping only on sibling headings let the whole
                # dates/prices/location block leak into the description, so stop
                # on any sibling that *contains* a heading too.
                if sib.name in ("h2", "h3", "h4"):
                    break
                if sib.find(["h2", "h3", "h4"]):
                    break
                text = _clean(sib.get_text(" "))
                if text:
                    chunks.append(text)
            if chunks:
                event["description"] = " ".join(chunks)[:2000]
            break

        # --- prices -------------------------------------------------------- #
        tarif_lines = [_clean(li.get_text(" ")) for li in soup.select("ul.tarifs-list li")]
        event.update(parse_prices(tarif_lines))

        # --- ticket link ---------------------------------------------------- #
        resa = soup.select_one("a.resa[href]")
        if resa:
            event["ticket_url"] = urljoin(BASE_URL, resa["href"])

        # --- address & phone, from JSON-LD --------------------------------- #
        ld = self._find_place_jsonld(soup)
        if ld:
            addr = ld.get("address") or {}
            if isinstance(addr, dict):
                parsed = parse_street_address(addr.get("streetAddress") or "")
                locality = _clean(addr.get("addressLocality") or "")
                if locality:
                    parsed["city"] = locality
                    pieces = [parsed["venue"], parsed["street"],
                              _clean(f"{parsed['postal_code']} {locality}")]
                    parsed["full_address"] = ", ".join(p for p in pieces if p)
                for key in ("venue", "street", "postal_code", "full_address"):
                    if parsed.get(key):
                        event[key] = parsed[key]
                if parsed.get("city"):
                    event["city"] = parsed["city"]
            phone = ld.get("telephone")
            if phone:
                event["phone"] = _clean(str(phone))

        if not event["full_address"] and event["city"]:
            event["full_address"] = event["city"]

        event["scraped_at"] = datetime.now().isoformat(timespec="seconds")
        return event

    @staticmethod
    def _find_place_jsonld(soup: BeautifulSoup) -> dict[str, Any] | None:
        """The per-event block is the one carrying an `address`, not the site-wide graph."""
        for script in soup.select('script[type="application/ld+json"]'):
            raw = script.string or script.get_text() or ""
            try:
                data = json.loads(raw)
            except (ValueError, TypeError):
                continue
            for node in data if isinstance(data, list) else [data]:
                if isinstance(node, dict) and node.get("address"):
                    return node
        return None

    # -- Orchestration ---------------------------------------------------- #

    def scrape(self, categories: Iterable[str], max_events: int | None = None,
               details: bool = True,
               known: dict[str, dict[str, Any]] | None = None,
               reuse_hours: int = 24) -> list[dict[str, Any]]:
        collected: dict[str, dict[str, Any]] = {}
        for slug in categories:
            for ev in self.scrape_category(slug):
                existing = collected.get(ev["id"])
                if existing:
                    # Same offer listed under two categories — keep both labels.
                    cats = {c for c in existing["category"].split(",") if c}
                    cats.add(ev["category"])
                    existing["category"] = ",".join(sorted(cats))
                else:
                    collected[ev["id"]] = ev

        events = list(collected.values())
        logger.info("Collected %d unique events from listings", len(events))

        if max_events:
            events = events[:max_events]

        if details:
            # Detail pages rarely change. Reuse what we fetched recently instead
            # of hitting the tourism site for every event on every run.
            known = known or {}
            fresh_cutoff = datetime.now().timestamp() - reuse_hours * 3600
            reused = 0
            for ev in events:
                prev = known.get(ev["id"])
                try:
                    seen = datetime.fromisoformat(prev["scraped_at"]).timestamp() if prev else 0
                except (KeyError, ValueError):
                    seen = 0
                if prev and seen >= fresh_cutoff and prev.get("date_start"):
                    keep_cat = ev["category"]
                    ev.update({k: v for k, v in prev.items() if k != "category"})
                    ev["category"] = keep_cat
                    ev["_reused"] = True
                    reused += 1
            logger.info("Reusing details for %d/%d events seen in the last %dh",
                        reused, len(events), reuse_hours)
            for i, ev in enumerate(events, 1):
                if ev.pop("_reused", False):
                    continue
                logger.info("Detail %d/%d — %s", i, len(events), ev["title"][:60])
                try:
                    self.enrich(ev)
                except Exception as exc:  # one bad page must not kill the run
                    logger.warning("Enrich failed for %s: %s", ev["url"], exc)

        return events


# --------------------------------------------------------------------------- #
# Feed assembly
# --------------------------------------------------------------------------- #

def is_expired(event: dict[str, Any], today: date | None = None, stale_days: int = 30) -> bool:
    """
    An event is dead once its last day is in the past.

    Events the site publishes with no date at all are kept only while they keep
    turning up in the scrape. Without that cut-off a dateless row lives forever,
    which is exactly how the old feed grew to 459 entries of mostly dead events.
    """
    today = today or date.today()
    for key in ("date_end", "date_start"):
        value = event.get(key)
        if value:
            try:
                return datetime.strptime(value, "%Y-%m-%d").date() < today
            except ValueError:
                continue

    seen = event.get("scraped_at") or ""
    if seen:
        try:
            return (today - datetime.fromisoformat(seen).date()).days > stale_days
        except ValueError:
            pass
    return True  # no date and never successfully scraped — nothing to show


def load_events(path: str) -> list[dict[str, Any]]:
    if not os.path.exists(path):
        logger.info("No existing feed at %s", path)
        return []
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
    except (OSError, ValueError) as exc:
        logger.warning("Could not read %s: %s", path, exc)
        return []
    if isinstance(data, dict):           # tolerate the old metadata-wrapped shape
        data = data.get("events", [])
    return [e for e in data if isinstance(e, dict)]


def merge(old: list[dict[str, Any]], new: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Fresh scrape wins per id; previously seen events are kept until they expire."""
    by_id: dict[str, dict[str, Any]] = {}
    for ev in old:
        key = ev.get("id") or ev.get("url") or ev.get("detail_url") or ev.get("title", "")
        if key:
            by_id[key] = ev
    added = 0
    for ev in new:
        key = ev["id"]
        if key not in by_id:
            added += 1
        by_id[key] = ev
    logger.info("Merge: %d new, %d carried over", added, len(by_id) - added)
    return list(by_id.values())


def sort_key(event: dict[str, Any]) -> tuple[int, str, str]:
    start = event.get("date_start") or ""
    # Dateless events sort last rather than polluting the head of the feed.
    return (0, start, event.get("time_start") or "") if start else (1, "", event.get("title", ""))


def save_feed(events: list[dict[str, Any]], path: str, categories: list[str]) -> dict[str, Any]:
    dated = sum(1 for e in events if e.get("date_start"))
    stats = {
        "last_updated": datetime.now().isoformat(timespec="seconds"),
        "total_events": len(events),
        "scraper_version": "3.0",
        "source": BASE_URL,
        "categories": categories,
        "coverage": {
            "date_start": dated,
            "time_start": sum(1 for e in events if e.get("time_start")),
            "description": sum(1 for e in events if e.get("description")),
            "full_address": sum(1 for e in events if e.get("full_address")),
            "price": sum(1 for e in events if e.get("price")),
            "ticket_url": sum(1 for e in events if e.get("ticket_url")),
            "image_url": sum(1 for e in events if e.get("image_url")),
        },
    }

    with open(path, "w", encoding="utf-8") as f:
        json.dump(events, f, ensure_ascii=False, indent=2)
    logger.info("Wrote %d events to %s", len(events), path)

    meta_path = path.replace(".json", "_with_metadata.json")
    with open(meta_path, "w", encoding="utf-8") as f:
        json.dump({"metadata": stats, "events": events}, f, ensure_ascii=False, indent=2)
    logger.info("Wrote metadata feed to %s", meta_path)
    return stats


# --------------------------------------------------------------------------- #
# CLI
# --------------------------------------------------------------------------- #

def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Scrape the Le Havre / Etretat events agenda.")
    ap.add_argument("--categories", default=",".join(DEFAULT_CATEGORIES),
                    help=f"comma-separated; known: {', '.join(CATEGORIES)}")
    ap.add_argument("--out", default="lehavre_events.json", help="output JSON path")
    ap.add_argument("--max-events", type=int, default=None, help="cap events (for testing)")
    ap.add_argument("--no-details", action="store_true",
                    help="listing pages only — skips dates/times/descriptions")
    ap.add_argument("--keep-expired", action="store_true", help="do not drop past events")
    ap.add_argument("--stale-days", type=int, default=30,
                    help="drop dateless events not seen in this many days")
    ap.add_argument("--purge-only", action="store_true",
                    help="drop expired events from the existing feed and exit")
    ap.add_argument("--delay", type=float, default=0.6, help="seconds between requests")
    args = ap.parse_args(argv)

    categories = [c.strip() for c in args.categories.split(",") if c.strip()]
    unknown = [c for c in categories if c not in CATEGORIES]
    if unknown:
        logger.error("Unknown categories: %s", ", ".join(unknown))
        return 2

    existing = load_events(args.out)

    if args.purge_only:
        kept = [e for e in existing if not is_expired(e, stale_days=args.stale_days)]
        logger.info("Purge: dropped %d expired of %d", len(existing) - len(kept), len(existing))
        kept.sort(key=sort_key)
        save_feed(kept, args.out, categories)
        return 0

    scraper = LeHavreEventsScraper(delay=args.delay)
    scraped = scraper.scrape(categories, max_events=args.max_events, details=not args.no_details)

    if not scraped:
        logger.error("Scraped 0 events — leaving the existing feed untouched")
        return 1

    events = merge(existing, scraped)

    if not args.keep_expired:
        before = len(events)
        events = [e for e in events if not is_expired(e, stale_days=args.stale_days)]
        logger.info("Dropped %d expired events", before - len(events))

    events.sort(key=sort_key)
    stats = save_feed(events, args.out, categories)

    print("\n=== SUMMARY ===")
    print(f"Total events : {stats['total_events']}")
    print(f"Last updated : {stats['last_updated']}")
    for field, count in stats["coverage"].items():
        pct = (count / stats["total_events"] * 100) if stats["total_events"] else 0
        print(f"  {field:<14} {count:>4}/{stats['total_events']}  ({pct:.0f}%)")

    print("\n=== NEXT 5 ===")
    for ev in [e for e in events if e.get("date_start")][:5]:
        when = ev["date_start"] + (f" {ev['time_start']}" if ev.get("time_start") else "")
        print(f"  {when}  {ev['title'][:50]}")
        print(f"      {ev.get('full_address') or ev.get('city') or 'n/a'}  |  {ev.get('price') or 'n/a'}")

    # A run that collects events but resolves no dates means the site's markup
    # moved — fail loudly instead of silently shipping a dateless feed again.
    if stats["coverage"]["date_start"] == 0:
        logger.error("No event resolved a date — the site markup has probably changed")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
