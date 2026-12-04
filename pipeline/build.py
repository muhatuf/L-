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


# Each run_* returns the files it actually rewrote, for the manifest.

def run_events(out: str) -> list[str]:
    path = os.path.join(out, "events.json")
    existing = ev.load_events(path)
    scraper = ev.LeHavreEventsScraper(delay=0.6)
    scraped = scraper.scrape(ev.DEFAULT_CATEGORIES,
                             known={e["id"]: e for e in existing if e.get("id")})
    if not scraped:
        log.error("events: scraped nothing, keeping the previous file")
        return []
    merged = [e for e in ev.merge(existing, scraped) if not ev.is_expired(e)]
    merged.sort(key=ev.sort_key)
    dated = sum(1 for e in merged if e.get("date_start"))
    if merged and dated / len(merged) < 0.9:
        raise SystemExit(f"events: only {dated}/{len(merged)} dated — site markup probably changed")
    write_json(path, merged)
    log.info("events: %d upcoming (%d dated)", len(merged), dated)
    return ["events.json"]


def run_places(out: str) -> list[str]:
    data = places.build()
    if len(data["places"]) < 100:
        raise SystemExit(f"places: only {len(data['places'])} places — refusing to publish")
    write_json(os.path.join(out, "places.json"), data)
    return ["places.json"]


def run_transit(out: str) -> list[str]:
    write_json(os.path.join(out, "transit", "network.json"), transit.lia(out))
    try:
        write_json(os.path.join(out, "ferries.json"), transit.ferries())
    except Exception as exc:
        log.warning("ferries failed, keeping previous: %s", exc)
        return ["transit/network.json"]
    return ["transit/network.json", "ferries.json"]


def run_guide(out: str) -> list[str]:
    path = os.path.join(out, "guide.json")
    try:
        data = guide.build(read_json(path))
    except RuntimeError as exc:
        log.warning("guide not rebuilt, keeping the previous file: %s", exc)
        return []
    if len(data["places"]) < 200:
        raise SystemExit(f"guide: only {len(data['places'])} places — refusing to publish")
    write_json(path, data)
    return ["guide.json"]


def run_pulse(out: str) -> list[str]:
    path = os.path.join(out, "pulse.json")
    data = pulse.build(read_json(path), read_json(os.path.join(out, "events.json"), []),
                       read_json(os.path.join(out, "ferries.json")))
    write_json(path, data)
    log.info("pulse written (stale: %s)", data["stale"] or "none")
    return ["pulse.json"]


# Switches the app reads from app.json, so they can change without an app
# update. The map style: OpenFreeMap today (free, no key); if it ever stops,
# put any other MapLibre style URL here and the app follows on its next start.
APP_SETTINGS = {
    "map_style": {
        "light": "https://tiles.openfreemap.org/styles/positron",
        "dark": "https://tiles.openfreemap.org/styles/dark",
    },
}


def write_app_settings(out: str) -> None:
    write_json(os.path.join(out, "app.json"), {"generated_at": iso(now()), **APP_SETTINGS}, compact=False)


def write_manifest(out: str, rebuilt: set[str]) -> None:
    """
    Sizes and times of every published file. `built_at` is when the file was
    last rewritten: now for the files this run rebuilt, carried over from the
    previous manifest for the others. The workflow rebuilds by that age, since
    GitHub can skip scheduled runs for hours.
    """
    path = os.path.join(out, "manifest.json")
    before = (read_json(path) or {}).get("files", {})
    stamp = iso(now())
    files = {}
    for name in ("pulse.json", "events.json", "places.json", "guide.json", "ferries.json", "transit/network.json"):
        p = os.path.join(out, name)
        if os.path.exists(p):
            files[name] = {"bytes": os.path.getsize(p),
                           "generated_at": (read_json(p) or {}).get("generated_at")
                           if not name.startswith("events") else None,
                           "built_at": stamp if name in rebuilt else (before.get(name) or {}).get("built_at")}
    write_json(path, {"generated_at": stamp, "schema": 1, "files": files}, compact=False)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="site")
    for flag in ("pulse", "events", "places", "transit", "guide", "all"):
        ap.add_argument(f"--{flag}", action="store_true")
    a = ap.parse_args(argv)
    os.makedirs(a.out, exist_ok=True)

    # Order matters: pulse summarises events and ferries, so it runs last.
    rebuilt: set[str] = set()
    if a.all or a.places:
        rebuilt.update(run_places(a.out))
    if a.all or a.transit:
        rebuilt.update(run_transit(a.out))
    if a.all or a.guide:
        rebuilt.update(run_guide(a.out))
    if a.all or a.events:
        rebuilt.update(run_events(a.out))
    if a.all or a.pulse:
        rebuilt.update(run_pulse(a.out))
    write_app_settings(a.out)
    write_manifest(a.out, rebuilt)
    return 0


if __name__ == "__main__":
    sys.exit(main())
