# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The readers of the official results (var-results, exposure-results) on a fresh install: their tables exist only after the first official
capture, so each is a store that may be empty (healthy and empty, the kernel's ``may-be-empty``), never DOWN in the retry loop until then."""
from __future__ import annotations

from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[1]
#: the lakes the server writes its official results to (modules/banking/lakes)
OFFICIAL_LAKES = {"var-official", "ccr-official"}


def _readers() -> dict[str, dict]:
    out = {}
    for f in sorted((ROOT / "modules").glob("*/packs/*/pack.yaml")):
        for name, c in ((yaml.safe_load(f.read_text(encoding="utf-8")) or {}).get("connectors") or {}).items():
            if str(((c or {}).get("settings") or {}).get("lake") or "") in OFFICIAL_LAKES:
                out[name] = c
    return out


def test_every_reader_of_the_official_results_is_healthy_while_empty():
    readers = _readers()
    assert {"var-results", "exposure-results"} <= set(readers)
    for name, c in readers.items():
        assert c["settings"].get("may-be-empty") is True, f"{name}: DOWN on a fresh install until the first official capture"
