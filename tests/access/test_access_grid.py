# Project Drishti · Any data. Any domain. One grammar.
#
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
# All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL.
#
# This file is the confidential and proprietary property of Ashutosh Sinha.
# Unauthorised copying, use, modification, distribution or disclosure of this
# file, via any medium, is strictly prohibited except with the express prior
# written permission of the copyright holder.
#
# See the LICENSE file in the root of this repository for the full terms.

"""The access grid (tests/access/access_grid.tsv): every module that has its own limits, against every way out and every role class, with the
result each cell must give. The grid does not repeat the access tests: a COVERED cell names the test that already proves it, and this file
holds every named test to exist. A GAP is a finding; it stays listed until a test covers it (change its row to COVERED with the test's name).
The sample modules' cells are in access_grid_samples.tsv and carry the mark ``sample`` (Banking works without them)."""
from __future__ import annotations

import csv
import re
from collections import Counter
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
GRID = Path(__file__).with_name("access_grid.tsv")
MODULES = ["var", "exposure", "frtb", "rupaka-reports", "console-pages"]
SAMPLE_GRID = Path(__file__).with_name("access_grid_samples.tsv")
SAMPLE_MODULES = ["sa-ccr", "sa-cva", "large-exposures"]
GRIDS = [pytest.param(GRID, MODULES, id="release"), pytest.param(SAMPLE_GRID, SAMPLE_MODULES, id="samples", marks=pytest.mark.sample)]
WAYS = ["page", "json-api", "file-export", "print-pdf", "live-stream", "flight", "ask-ai", "official", "admin"]
ROLES = ["limited", "none"]
STATUS = {"COVERED", "GAP", "NA", "OUT"}


def cells(grid: Path = GRID) -> list[dict]:
    with open(grid, encoding="utf-8", newline="") as f:
        return list(csv.DictReader((l for l in f if not l.startswith("#")), delimiter="\t"))


@pytest.mark.parametrize("grid,modules", GRIDS)
def test_every_module_way_and_role_has_exactly_one_cell(grid, modules):
    got = Counter((c["module"], c["way_out"], c["role"]) for c in cells(grid))
    want = {(m, w, r) for m in modules for w in WAYS for r in ROLES}
    assert set(got) == want, f"missing {sorted(want - set(got))[:5]}, unknown {sorted(set(got) - want)[:5]}"
    assert max(got.values()) == 1, [k for k, n in got.items() if n > 1]


@pytest.mark.parametrize("grid,modules", GRIDS)
def test_every_cell_states_its_expected_result_and_a_known_status(grid, modules):
    for c in cells(grid):
        assert c["status"] in STATUS, c
        assert c["expected"].strip() and c["evidence"].strip(), c
        assert c["id"] == f"{c['module']}.{c['way_out']}.{c['role']}", c


def evidence(c) -> list[tuple[Path, str]]:
    out = []
    for e in c["evidence"].split(";"):
        path, _, name = e.partition("#")
        out.append((ROOT / path, name))
    return out


@pytest.mark.parametrize("cell", [pytest.param(c, id=c["id"], marks=marks) for grid, marks in ((GRID, ()), (SAMPLE_GRID, pytest.mark.sample))
                                  for c in cells(grid) if c["status"] == "COVERED"])
def test_a_covered_cell_names_a_test_that_exists(cell):
    for path, name in evidence(cell):
        if not path.resolve().is_relative_to(ROOT) and not path.exists():
            pytest.skip("the framework's tests are not beside this repository")
        assert path.is_file(), f"{cell['id']}: no file {path}"
        text = path.read_text(encoding="utf-8")
        assert re.search(rf"\b(void|def) {re.escape(name)}\b", text), f"{cell['id']}: no test {name} in {path.name}"


def test_the_grid_reports_its_gaps():
    n = Counter(c["status"] for c in cells())
    gaps = sorted(c["id"] for c in cells() if c["status"] == "GAP")
    print(f"access grid: {dict(n)}; gaps: {len(gaps)}")
    assert n["COVERED"] > 0 and gaps == sorted(set(gaps))


@pytest.mark.parametrize("grid,modules", GRIDS)
def test_a_gap_or_an_out_cell_says_why_in_words(grid, modules):
    """A GAP is a finding and an OUT cell a module outside these repositories: each says what is missing, never a test's name or a stock line."""
    for c in cells(grid):
        if c["status"] in ("GAP", "OUT", "NA"):
            why = c["evidence"]
            assert "#" not in why and len(why) >= 40 and why != "no test names this cell", c["id"]


@pytest.mark.sample
def test_sa_ccr_and_sa_cva_have_no_route_here_while_their_cells_are_out():
    """The OUT cells of SA-CCR and SA-CVA hold while neither has a route in these repositories: one that appears makes its cells tests to write."""
    out = {c["module"] for c in cells(SAMPLE_GRID) if c["status"] == "OUT"}
    mapping = re.compile(r'@(Get|Post|Put|Delete|Request)Mapping\("[^"]*(sa-?ccr|sa-?cva)', re.I)
    found = [str(p.relative_to(ROOT)) for p in (ROOT / "modules").rglob("*.java") if "/src/main/" in str(p) and mapping.search(p.read_text(encoding="utf-8"))]
    if out & {"sa-ccr", "sa-cva"}:
        assert found == [], f"a route of SA-CCR or SA-CVA exists ({found}): its grid cells are tests to write, not OUT"
