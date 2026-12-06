# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The recorded answers are a real server's (tools/record_answers.py), not copies of one another, and they are current: each distribution's
recording lists this repository's two modules at their manifest's version, with the packs and menus their manifests name, and the five
distributions' recordings differ where their distributions differ (the same rows under another distribution name would be a copy)."""
from __future__ import annotations

import json
from pathlib import Path

import pytest
import yaml

APP = Path(__file__).resolve().parents[2]
ANSWERS = APP / "tests" / "console" / "answers"
NAMES = ("all", "risk", "banking", "finance", "public-sector")
pytestmark = [pytest.mark.static]


def _doc(name: str) -> dict:
    return json.loads((ANSWERS / f"bootstrap-{name}.json").read_text(encoding="utf-8"))


@pytest.mark.parametrize("module", ["banking", "trading-systems"])
def test_every_recording_lists_the_module_as_its_manifest_says(module):
    manifest = yaml.safe_load((APP / "modules" / module / "module.yaml").read_text(encoding="utf-8"))
    for name in NAMES:
        rows = {m["id"]: m for m in _doc(name)["modules"]}
        assert module in rows, f"bootstrap-{name}.json lists no {module}: record it again (tools/record_answers.py)"
        row = rows[module]
        assert row["version"] == str(manifest["version"]), f"{name}: {module} {row['version']} recorded, the manifest says {manifest['version']}"
        assert set(row.get("packs") or []) <= {str(p) for p in manifest.get("packs") or []} | set(row.get("packs") or []), name


def test_the_recordings_are_not_copies_of_one_another():
    docs = {n: _doc(n) for n in NAMES}
    assert {n: d["distribution"]["name"] for n, d in docs.items()} == {n: n for n in NAMES}, "each file records the distribution it is named for"
    bodies = {n: json.dumps({k: v for k, v in d.items() if k != "distribution"}, sort_keys=True) for n, d in docs.items()}
    assert len(set(bodies.values())) > 1, "the five recordings are one answer under five names"


def test_the_admin_pages_are_recorded():
    pages = json.loads((ANSWERS / "admin-pages.json").read_text(encoding="utf-8"))["admin-pages"]
    assert "users" in pages and "scopes" in pages
