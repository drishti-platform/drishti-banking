# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The banking start: the framework install plus the banking .dmod files and the stock modules they require, through the framework's SDK start
harness (<framework>/sdk/harness/sdk_harness.py). Banking is loaded and NOT refused (a .dmod stamped for another exec jar is refused with one log
line and the module simply missing: the server log is read for it), and exactly the expected modules are listed.

Build first:  python3 tools/app.py build && python3 tools/app.py pack
Run:          DRISHTI_HOME=<framework install> python3 -m pytest -q tests/test_start.py      (or: python3 tools/app.py test)
One JVM, heavy: one at a time."""
from __future__ import annotations

import os
import subprocess
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
HOME = Path(os.environ["DRISHTI_HOME"]) if os.environ.get("DRISHTI_HOME") else None
HARNESS = HOME / "sdk" / "harness" / "sdk_harness.py" if HOME else None
DMODS = sorted((ROOT / "target" / "dmod").glob("*.dmod"))
DISTRIBUTION = ROOT / "distribution" / "drishti.banking.yaml"
FIRST_PARTY = ROOT / "target" / "dmod-verify" / "first-party.yaml"      # what `module install` writes: banking claims the kernel-internals allowance, which only a listed module may
EXPECTED = ("banking", "trading_systems", "market_data", "reference_data", "rupaka")      # the distribution's modules: what must be listed, and all that may be

pytestmark = [pytest.mark.module_banking,
              pytest.mark.skipif(HARNESS is None or not HARNESS.is_file(), reason="needs DRISHTI_HOME: a framework install whose `build sdk` shipped sdk/harness"),
              pytest.mark.skipif(len(DMODS) < 2, reason="needs the packed modules: python3 tools/app.py build && python3 tools/app.py pack")]


def stock() -> list[Path]:
    """The modules banking requires that are not its own: the framework's stock two, and rupaka (packed in the rupaka checkout, DRISHTI_RUPAKA_HOME)."""
    rupaka = Path(os.environ.get("DRISHTI_RUPAKA_HOME", "/nonexistent")) / "target" / "dmod"
    return [p for s, folder in (("market_data", HOME / "modules"), ("reference_data", HOME / "modules"), ("rupaka", rupaka)) for p in sorted(folder.glob(f"{s}-*.dmod"))]


def start(work: Path, *args: str) -> subprocess.CompletedProcess:
    return subprocess.run([sys.executable, str(HARNESS), "start-check", "--home", str(HOME), "--work", str(work), "--keep", *args],
                          capture_output=True, text=True, timeout=900)


def test_banking_is_loaded_and_not_refused_with_exactly_the_expected_modules(tmp_path):
    assert len(stock()) == 3, f"the framework install has no packed market_data and reference_data in {HOME / 'modules'}, or rupaka is not packed (DRISHTI_RUPAKA_HOME)"
    mods = [a for p in [*DMODS, *stock()] for a in ("--module", str(p))]
    r = start(tmp_path, *mods, "--distribution", str(DISTRIBUTION), "--first-party", str(FIRST_PARTY), "--only-modules", *[a for m in EXPECTED for a in ("--expect-module", m)])
    log = (tmp_path / "server.log").read_text(errors="replace") if (tmp_path / "server.log").is_file() else ""
    assert r.returncode == 0, r.stdout + r.stderr + log[-2000:]
    refused = [line for line in log.splitlines() if "module refused:" in line]       # the harness fails on it too; the test names it
    assert not refused, "a module was refused (a stamp of another exec jar?):\n" + "\n".join(refused[:5])
    for m in EXPECTED:
        assert m in r.stdout, r.stdout


def test_without_banking_the_distribution_is_refused_by_name_not_half_started(tmp_path):
    """The distribution requires banking: with only the stock modules dropped in, the start stops with the module named (exit 2)."""
    mods = [a for p in stock() for a in ("--module", str(p))]
    r = start(tmp_path, *mods, "--distribution", str(DISTRIBUTION), "--first-party", str(FIRST_PARTY), "--timeout", "90")
    assert r.returncode == 2
    assert "banking" in (r.stdout + r.stderr)


def test_the_catalogue_shows_nothing_of_another_application(tmp_path):
    """Catalogue leak test (i9e): with the kernel, the stock modules and banking alone, the BI catalogue, Homes, commands (mnemonics), UI kit, lake
    tables, GenUI fragments and the console's facts name no word of the other applications (the framework's one reviewed word list, shipped in the
    SDK harness as leak-words.json; class `foreign`). Menus and lenses are read through /api/v1/me/console; the console's own Help index is the console lane's."""
    mods = [a for p in [*DMODS, *stock()] for a in ("--module", str(p))]
    r = start(tmp_path, *mods, "--distribution", str(DISTRIBUTION), "--first-party", str(FIRST_PARTY),
              "--only-modules", *[a for m in EXPECTED for a in ("--expect-module", m)], "--probe-defaults", "--leak-class", "foreign")
    assert r.returncode == 0, r.stdout + r.stderr
    assert "probed" in r.stdout
