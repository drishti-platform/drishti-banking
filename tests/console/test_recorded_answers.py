# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The recorded answers are a real server's (tools/record_answers.py), not copies of one another, and they are current: each distribution's
recording lists this repository's two modules at their manifest's version, with the packs and menus their manifests name, and the five
distributions' recordings differ where their distributions differ (the same rows under another distribution name would be a copy). A server lists the modules, commands and engines of the distribution it runs: Finance and Public sector hold none of this application's."""
from __future__ import annotations

import json
from pathlib import Path

import pytest
import yaml

APP = Path(__file__).resolve().parents[2]
ANSWERS = APP / "tests" / "console" / "answers"
NAMES = ("all", "risk", "banking", "finance", "public-sector")
#: the distributions that hold none of this application's modules: their servers list neither its modules, its commands nor its engines
NO_BANKING = ("finance", "public-sector")
pytestmark = [pytest.mark.static]


def _doc(name: str) -> dict:
    return json.loads((ANSWERS / f"bootstrap-{name}.json").read_text(encoding="utf-8"))


@pytest.mark.parametrize("module", ["banking", "trading_systems"])
def test_every_recording_lists_the_module_as_its_manifest_says(module):
    manifest = yaml.safe_load((APP / "modules" / module / "module.yaml").read_text(encoding="utf-8"))
    for name in NAMES:
        rows = {m["id"]: m for m in _doc(name)["modules"]}
        if name in NO_BANKING:                 # the server lists the modules of the distribution it runs
            assert module not in rows, f"bootstrap-{name}.json lists {module}, which the distribution does not hold"
            continue
        assert module in rows, f"bootstrap-{name}.json lists no {module}: record it again (tools/record_answers.py)"
        row = rows[module]
        if row.get("version") is not None:       # the server's answer for the "all" distribution carries no version
            assert row["version"] == str(manifest["version"]), f"{name}: {module} {row['version']} recorded, the manifest says {manifest['version']}"


def test_the_recordings_are_not_copies_of_one_another():
    docs = {n: _doc(n) for n in NAMES}
    assert {n: d["distribution"]["name"] for n, d in docs.items()} == {n: n for n in NAMES}, "each file records the distribution it is named for"
    bodies = {n: json.dumps({k: v for k, v in d.items() if k != "distribution"}, sort_keys=True) for n, d in docs.items()}
    assert len(set(bodies.values())) > 1, "the five recordings are one answer under five names"


def test_the_admin_pages_are_recorded():
    pages = json.loads((ANSWERS / "admin-pages.json").read_text(encoding="utf-8"))["admin-pages"]
    assert "users" in pages and "scopes" in pages


def _pack_words(pack: str) -> set[str]:
    """The command words a pack's manifest declares: its code and its mnemonics (what the server lists as the pack's commands)."""
    doc = yaml.safe_load((APP / "modules" / "banking" / "packs" / pack / "pack.yaml").read_text(encoding="utf-8")) or {}
    return {str(doc["code"]).upper()} | {str(k).upper() for k in (doc.get("mnemonics") or {})}


@pytest.mark.parametrize("name", NAMES)
def test_every_recording_carries_the_banking_packs_commands_and_engines_as_the_manifests_say(name):
    """Stale answers (copies of a framework-only server's) carry none of the application's words: each recording lists every command word of banking's
    two packs as loaded, and the engines the module declares."""
    doc = _doc(name)
    commands = doc["commands"]
    if name in NO_BANKING:
        banking = yaml.safe_load((APP / "modules" / "banking" / "module.yaml").read_text(encoding="utf-8"))
        assert not any(c.get("pack") in ("market-risk", "counterparty-risk") for c in commands.values()), name
        assert not {e["id"] for e in banking["compute"]["engines"]} & {e["id"] for e in doc["engines"]}, name
        return
    for pack in ("market-risk", "counterparty-risk"):
        missing = sorted(w for w in _pack_words(pack) if w not in commands or commands[w].get("pack") != pack)
        assert not missing, f"bootstrap-{name}.json lacks the {pack} words {missing}: record it again from a server with banking installed (tools/record_answers.py)"
    manifest = yaml.safe_load((APP / "modules" / "banking" / "module.yaml").read_text(encoding="utf-8"))
    declared = {e["id"] for e in manifest["compute"]["engines"]}
    assert declared <= {e["id"] for e in doc["engines"]}, f"bootstrap-{name}.json lists no engine {sorted(declared - {e['id'] for e in doc['engines']})}"
