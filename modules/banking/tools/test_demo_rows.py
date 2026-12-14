# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""Banking's demo-rows hook (modules/banking/data/demo/rows.py): a Banking-only install asks the framework's demo_rows for ``--trades`` and
gets a tar of trade rows that pass the trading pack's trade contract (TRD), the same bytes for the same seed, at most 10,000 trades by default.
The install is the real module folder and the real hook, run through the framework's ``demo_rows.build`` (the code behind ``data load``)."""
from __future__ import annotations

import importlib.util
import json
import os
import re
import subprocess
import sys
import tarfile
from datetime import date
from pathlib import Path
from types import SimpleNamespace as NS

import pytest
import yaml

ROOT = Path(__file__).resolve().parents[3]
MODULE = ROOT / "modules" / "banking"
HOOK = MODULE / "data" / "demo" / "rows.py"
CONTRACT = ROOT / "modules" / "trading_systems" / "packs" / "trading" / "contracts" / "trade.contract.yaml"
GUIDE = MODULE / "guides" / "BANK_DATA_GUIDE.md"
END = date(2026, 9, 30)
FRAMEWORK = os.environ.get("DRISHTI_FRAMEWORK") or os.environ.get("DRISHTI_HOME") or os.environ.get("APP_TEST_FRAMEWORK")   # tools/framework.py keeps it in APP_TEST_FRAMEWORK
needs_framework = pytest.mark.skipif(not FRAMEWORK, reason="DRISHTI_FRAMEWORK is not set: the hook runs in the framework's demo_rows")


def demo_rows():
    """The framework's own samplegen/demo_rows.py, loaded from its file (this repository has a samplegen of its own)."""
    path = Path(FRAMEWORK).expanduser() / "tools" / "samplegen" / "demo_rows.py"
    spec = importlib.util.spec_from_file_location("fw_demo_rows", path)
    mod = importlib.util.module_from_spec(spec)
    sys.modules["fw_demo_rows"] = mod
    spec.loader.exec_module(mod)
    return mod


def banking_only():
    return [NS(id="banking", on=True, folder=MODULE)]


def build(tmp_path, name, trades, days=3):
    DR = demo_rows()
    out = tmp_path / f"{name}.tar"
    DR.build(out, [], banking_only(), days=days, trades=trades, end=END, say=lambda *a: None)
    return out


def rows_of(tar_path):
    with tarfile.open(tar_path) as t:
        return {m.name: [json.loads(x) for x in t.extractfile(m).read().decode().splitlines()] for m in t.getmembers()}


# --- the trade contract, read from the pack's own file -------------------------------------------------------------------------------

def _kind_ok(t, v):
    if v is None or v == "":
        return True
    if t in ("amount", "rate"):
        return isinstance(v, (int, float)) and not isinstance(v, bool) or (isinstance(v, str) and re.fullmatch(r"-?\d+(\.\d+)?", v) is not None)
    if t == "integer":
        return isinstance(v, int) and not isinstance(v, bool)
    if t == "date":
        return isinstance(v, str) and re.fullmatch(r"\d{4}-\d{2}-\d{2}", v) is not None
    if t == "timestamp":
        return isinstance(v, str) and re.fullmatch(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z", v) is not None
    if t in ("text", "id"):
        return isinstance(v, str)
    return True


def contract_problems(doc, fields, nested, label="", key=""):
    """What in ``doc`` the contract's ``fields`` (and the ``nested`` tables) does not allow. ``key`` names the table in ``nested``:
    ``LEGS[]`` for the list LEGS, ``LEGS[].INDEX`` for the record INDEX of a leg, ``LEGS[].CASH_FLOWS[]`` for a list inside it."""
    out, names = [], {f["name"] for f in fields}
    out += [f"{label}{k} is in the data but not in the contract" for k in doc if k not in names]
    for f in fields:
        n, v, t = f["name"], doc.get(f["name"]), f["type"]
        here = f"{label}{n}"
        if f["presence"] == "required" and (n not in doc or v in (None, "")):
            out.append(f"{here} is required but empty")
        if f.get("enum") and v not in (None, "") and v not in f["enum"]:
            out.append(f"{here}={v!r} is outside its enum")
        child = f"{key}.{n}" if key else n
        if t == "record":
            if isinstance(v, dict):
                out += contract_problems(v, nested[child], nested, f"{here}.", child)
        elif t == "record list":
            if not isinstance(v, list):
                out.append(f"{here} is not a list")
            else:
                for item in v:
                    out += contract_problems(item, nested[child + "[]"], nested, f"{here}[].", child + "[]")
        elif not _kind_ok(t, v):
            out.append(f"{here}={v!r} is not a {t}")
    return out


def contract():
    c = yaml.safe_load(CONTRACT.read_text(encoding="utf-8"))
    return c["fields"], c["nested"]


# --- the tests ---------------------------------------------------------------------------------------------------------------------

@needs_framework
def test_a_banking_only_install_serves_trades_and_the_rows_pass_the_trade_contract(tmp_path):
    out = build(tmp_path, "a", trades=300)
    members = rows_of(out)
    assert sorted(members) == ["trade/2026-09-28/rows.jsonl", "trade/2026-09-29/rows.jsonl", "trade/2026-09-30/rows.jsonl"]
    fields, nested = contract()
    last = members["trade/2026-09-30/rows.jsonl"]
    assert len(last) == 300
    assert len(members["trade/2026-09-28/rows.jsonl"]) <= len(last)
    ids = [r["id"] for r in last]
    assert len(set(ids)) == 300
    for day, rows in members.items():
        for r in rows:
            assert (r["domain"], r["kind"], r["table"], r["date"]) == ("trading", "trade", "trade", day.split("/")[1])
            doc = json.loads(r["doc"])
            assert doc["TRADE_ID"] == r["id"] and doc["SOURCE_SYSTEM"] == "ENDUR" and doc["TRADE_DATE"] <= r["date"]
            assert contract_problems(doc, fields, nested) == [], doc["TRADE_ID"]
    bad = json.loads(last[0]["doc"])           # the check itself sees a missing required field, a value outside an enum and a name the contract lacks
    del bad["TRADE_ID"]
    bad["BUY_SELL_CODE"], bad["EXTRA_FIELD"], bad["LEGS"][0]["LEG_TYPE"] = "X", 1, "NOPE"
    assert len(contract_problems(bad, fields, nested)) == 4
    assert not [k for k in json.loads(last[0]["doc"]) if not re.fullmatch(r"[A-Z][A-Z0-9]*(_[A-Z0-9]+)*", k)], "Endur UPPER_SNAKE names"


@needs_framework
def test_the_same_seed_gives_the_same_bytes_and_another_seed_other_rows(tmp_path):
    a, b = build(tmp_path, "a", 120, days=2), build(tmp_path, "b", 120, days=2)
    assert a.read_bytes() == b.read_bytes()
    env = {**os.environ, "DRISHTI_FRAMEWORK": FRAMEWORK}
    outs = []
    for seed in ("1", "2"):
        d = tmp_path / f"s{seed}"
        subprocess.run([sys.executable, str(HOOK), "--out", str(d), "--days", "2", "--as-of", END.isoformat(), "--trades", "40", "--seed", seed],
                       check=True, env=env, capture_output=True)
        outs.append((d / "banking-trades.tar").read_bytes())
    assert outs[0] != outs[1]


@needs_framework
def test_at_most_ten_thousand_trades_unless_the_limit_is_raised_in_words(tmp_path):
    env = {**os.environ, "DRISHTI_FRAMEWORK": FRAMEWORK}
    env.pop("DRISHTI_DEMO_MAX_TRADES", None)
    base = [sys.executable, str(HOOK), "--out", str(tmp_path / "x"), "--days", "1", "--as-of", END.isoformat()]
    run = subprocess.run(base + ["--trades", "10001"], env=env, capture_output=True, text=True)
    assert run.returncode == 2 and "10,000" in run.stderr and "DRISHTI_DEMO_MAX_TRADES" in run.stderr
    assert not (tmp_path / "x" / "banking-trades.tar").exists()
    ok = subprocess.run(base + ["--trades", "10001", "--max-trades", "10001"], env={**env, "DRISHTI_DEMO_MAX_TRADES": "20000"}, capture_output=True, text=True)
    assert ok.returncode == 0, ok.stderr
    ok = subprocess.run(base[:3] + [str(tmp_path / "y")] + base[4:] + ["--trades", "10001"], env={**env, "DRISHTI_DEMO_MAX_TRADES": "20000"}, capture_output=True, text=True)
    assert ok.returncode == 0, ok.stderr


@needs_framework
def test_without_trades_the_hook_writes_nothing_and_without_the_framework_it_says_so(tmp_path):
    env = {k: v for k, v in os.environ.items() if k not in ("DRISHTI_FRAMEWORK", "DRISHTI_HOME", "APP_TEST_FRAMEWORK")}
    run = subprocess.run([sys.executable, str(HOOK), "--out", str(tmp_path / "n"), "--days", "2", "--as-of", END.isoformat()], env=env, capture_output=True, text=True)
    assert run.returncode == 0 and not (tmp_path / "n").exists()
    run = subprocess.run([sys.executable, str(HOOK), "--out", str(tmp_path / "n"), "--days", "2", "--trades", "5"], env=env, capture_output=True, text=True)
    assert run.returncode == 2 and "DRISHTI_FRAMEWORK is not set" in run.stderr


def test_the_hook_and_its_schema_are_part_of_the_module_and_the_guide_says_what_they_do():
    assert HOOK.is_file() and (HOOK.parent / "trade.schema.json").is_file()
    text = HOOK.read_text(encoding="utf-8")
    assert "tools/samplegen" not in text.replace("tools/samplegen/bulk_trades.py", "") and "pvgen" not in text, "the hook reaches nothing outside the module and the framework"
    guide = GUIDE.read_text(encoding="utf-8")
    assert "modules/banking/data/demo/rows.py" in guide and "10,000" in guide and "DRISHTI_DEMO_MAX_TRADES" in guide


# --- test tags (tools/test_tags.py) ---
import pytest as _tag_pytest  # noqa: E402
_TAGGED = ['module', 'module_banking']
_mine = globals().get('pytestmark', [])
pytestmark = [*(_mine if isinstance(_mine, (list, tuple)) else [_mine]), *(getattr(_tag_pytest.mark, _t) for _t in _TAGGED)]
