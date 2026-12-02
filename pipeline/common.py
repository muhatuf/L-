"""Shared helpers for the LH GO data pipeline."""
from __future__ import annotations

import json
import logging
import os
from datetime import datetime
from typing import Any
from zoneinfo import ZoneInfo

import requests
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry

PARIS = ZoneInfo("Europe/Paris")

# Hôtel de Ville du Havre — the reference point for "the city".
LAT, LON = 49.4944, 0.1079

USER_AGENT = "LHGO-data/1.0 (+https://github.com/muhatuf/L-)"

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("lhgo")


class _GitHubAnnotations(logging.Handler):
    """In GitHub Actions, warnings become public annotations: raw logs need a
    login to read, annotations don't, so failures are diagnosable from anywhere."""

    def emit(self, record: logging.LogRecord) -> None:
        level = "error" if record.levelno >= logging.ERROR else "warning"
        msg = self.format(record).replace("%", "%25").replace(chr(13), "%0D").replace(chr(10), "%0A")
        print(f"::{level} title=pipeline::{msg[:900]}", flush=True)


if os.environ.get("GITHUB_ACTIONS") == "true":
    _h = _GitHubAnnotations(level=logging.WARNING)
    _h.setFormatter(logging.Formatter("%(name)s: %(message)s"))
    log.addHandler(_h)   # our own warnings only, not urllib3 retry noise


def http() -> requests.Session:
    s = requests.Session()
    s.headers["User-Agent"] = USER_AGENT
    retry = Retry(total=3, backoff_factor=1.5, status_forcelist=(429, 500, 502, 503, 504),
                  allowed_methods=frozenset(["GET"]))
    s.mount("https://", HTTPAdapter(max_retries=retry))
    s.mount("http://", HTTPAdapter(max_retries=retry))
    return s


def now() -> datetime:
    return datetime.now(PARIS)


def iso(dt: datetime) -> str:
    return dt.astimezone(PARIS).isoformat(timespec="minutes")


def read_json(path: str, default: Any = None) -> Any:
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return default


def write_json(path: str, obj: Any, compact: bool = True) -> None:
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        if compact:
            json.dump(obj, f, ensure_ascii=False, separators=(",", ":"))
        else:
            json.dump(obj, f, ensure_ascii=False, indent=2)
    os.replace(tmp, path)
