"""
LH GO data pipeline entry point.

    python -m pipeline.build --out site --pulse            # hourly
    python -m pipeline.build --out site --events           # every 6 h
    python -m pipeline.build --out site --places --transit # daily
    python -m pipeline.build --out site --all

Everything lands in --out, which the GitHub workflow publishes to the `data`
branch. The app reads it through raw.githubusercontent.com.
"""
from __future__ import annotations

import argparse
import os
import sys

from . import events as ev
from . import guide, places, pulse, transit
from .common import iso, log, now, read_json, write_json


def run_events(out: str) -> None:
    path = os.path.join(out, "events.json")
    existing = ev.load_events(path)
    scraper = ev.LeHavreEventsScraper(delay=0.6)
    scraped = scraper.scrape(ev.DEFAULT_CATEGORIES,
                             known={e["id"]: e for e in existing if e.get("id")})
    if not scraped:
        log.error("events: scraped nothing, keeping the previous file")
        return
    merged = [e for e in ev.merge(existing, scraped) if not ev.is_expired(e)]
    merged.sort(key=ev.sort_key)
    dated = sum(1 for e in merged if e.get("date_start"))
    if merged and dated / len(merged) < 0.9:
        raise SystemExit(f"events: only {dated}/{len(merged)} dated — site markup probably changed")
    write_json(path, merged)
    log.info("events: %d upcoming (%d dated)", len(merged), dated)


def run_places(out: str) -> None:
    data = places.build()
    if len(data["places"]) < 100:
        raise SystemExit(f"places: only {len(data['places'])} places — refusing to publish")
    write_json(os.path.join(out, "places.json"), data)


def run_transit(out: str) -> None:
    write_json(os.path.join(out, "transit", "network.json"), transit.lia(out))
    try:
        write_json(os.path.join(out, "ferries.json"), transit.ferries())
    except Exception as exc:
        log.warning("ferries failed, keeping previous: %s", exc)


def run_guide(out: str) -> None:
    path = os.path.join(out, "guide.json")
    try:
        data = guide.build(read_json(path))
    except RuntimeError as exc:
        log.warning("guide not rebuilt, keeping the previous file: %s", exc)
        return
    if len(data["places"]) < 200:
        raise SystemExit(f"guide: only {len(data['places'])} places — refusing to publish")
    write_json(path, data)


def run_pulse(out: str) -> None:
    path = os.path.join(out, "pulse.json")
    data = pulse.build(read_json(path), read_json(os.path.join(out, "events.json"), []),
                       read_json(os.path.join(out, "ferries.json")))
    write_json(path, data)
    log.info("pulse written (stale: %s)", data["stale"] or "none")


def write_manifest(out: str) -> None:
    files = {}
    for name in ("pulse.json", "events.json", "places.json", "guide.json", "ferries.json", "transit/network.json"):
        p = os.path.join(out, name)
        if os.path.exists(p):
            files[name] = {"bytes": os.path.getsize(p),
                           "generated_at": (read_json(p) or {}).get("generated_at")
                           if not name.startswith("events") else None}
    write_json(os.path.join(out, "manifest.json"),
               {"generated_at": iso(now()), "schema": 1, "files": files}, compact=False)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="site")
    for flag in ("pulse", "events", "places", "transit", "guide", "all"):
        ap.add_argument(f"--{flag}", action="store_true")
    a = ap.parse_args(argv)
    os.makedirs(a.out, exist_ok=True)

    # Order matters: pulse summarises events and ferries, so it runs last.
    if a.all or a.places:
        run_places(a.out)
    if a.all or a.transit:
        run_transit(a.out)
    if a.all or a.guide:
        run_guide(a.out)
    if a.all or a.events:
        run_events(a.out)
    if a.all or a.pulse:
        run_pulse(a.out)
    write_manifest(a.out)
    return 0


if __name__ == "__main__":
    sys.exit(main())
