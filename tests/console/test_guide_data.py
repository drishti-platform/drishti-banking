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

"""The guides' data sections (tools/docs/guide_data.py, tools/docs/guide_data.yaml): every section is current and links each dataset's
data contract and its example, never a copied record."""
from __future__ import annotations

from conftest import FW  # the framework's and this repository's folders (tests/console/conftest.py)
import importlib.util
import os
from pathlib import Path

import pytest

from conftest import CONSOLE

ROOT = FW


def _guide_root() -> Path:
    """The one folder the framework's guide-data tool reads (it takes a single root): the merged test data of the two data roots, and the contract pages of both (``docs/contracts/packs``), made of links under target/; returns (the resolver's root, this folder)."""
    from conftest import APP, _resolve_root, itlake

    root = APP / "target" / "guide-root"
    for sub in ("docs/contracts/packs", "data"):
        (root / sub).mkdir(parents=True, exist_ok=True)

    def link(at: Path, target: Path) -> None:
        if not at.is_symlink() or at.resolve() != target.resolve():
            try:
                if at.is_symlink() or at.exists():
                    at.unlink()
                at.symlink_to(target)
            except (FileExistsError, FileNotFoundError):         # pytest-xdist workers make it together
                pass

    base = _resolve_root()
    for page in [*(FW / "docs" / "contracts" / "packs").glob("*.md"), *(APP / "modules").glob("*/docs/contracts/packs/*.md")]:
        link(root / "docs" / "contracts" / "packs" / page.name, page)
    link(root / "data" / "testdata", itlake.merge(FW, APP / "target" / "guide-root" / "testdata-merged"))   # the two data roots as one folder of links: no lake, no packaged module (a static test)
    return base, root


def _tool():
    spec = importlib.util.spec_from_file_location("drishti_guide_data", ROOT / "tools" / "docs" / "guide_data.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    base, root = _guide_root()
    mod.ROOT = base                                           # the resolver's root: where the contracts and guides of both repositories are
    mod.TESTDATA, mod.CONTRACTS, mod.PACK_PAGES = root / "data" / "testdata", base / "config" / "packs", root / "docs" / "contracts" / "packs"
    return mod


@pytest.mark.static
def test_every_guide_data_section_is_current_and_in_its_contract():
    tool = _tool()
    assert tool.run(check=True) == 0, "stale or invalid: run python3 tools/docs/guide_data.py (the errors are on stderr)"
    ids = {g["id"] for g in tool.load()}
    # the framework's spec lists the framework guides only; the banking guides' data sections (var, exposure, frtb-sa, simm) have no spec since the split
    assert {"funds", "groupings", "pivot"} <= ids


@pytest.mark.static
def test_a_missing_sample_and_a_kind_without_a_contract_are_reported():
    tool = _tool()
    cons = tool.contracts()
    guide = {"id": "t", "number": 9, "file": "modules/banking/guides/VAR_GUIDE.md", "datasets": [
        {"kind": "var-limit", "title": "u", "required": "yes", "for": "t", "about": "t", "sample": "market-risk/none/*.jsonl.gz"},
        {"kind": "no-such-kind", "title": "v", "required": "yes", "for": "t", "about": "t"}]}
    _, problems = tool.build(guide, cons)
    text = "\n".join(problems)
    assert "no file matches" in text and "no data contract for kind 'no-such-kind'" in text


@pytest.mark.static
def test_a_dataset_links_its_contract_and_its_example_and_copies_neither():
    tool = _tool()
    guide = {"id": "t", "number": 9, "file": "modules/banking/guides/VAR_GUIDE.md", "datasets": [
        {"kind": "scenario-pv", "title": "t", "required": "yes", "for": "t", "about": "t",
         "sample": "market-risk/scenario-pv/scenario-pv-*.tar"}]}
    block, problems = tool.build(guide, tool.contracts())
    assert not problems
    # the pack pages are merged from both repositories under the resolver root: the path up to docs/ depends on that layout
    assert "docs/contracts/packs/market-risk.md#example-market-risk-scenario-pv)" in block
    assert "(../packs/market-risk/contracts/scenario-pv.contract.yaml)" in block
    assert "```" not in block and "SCENARIO_PV_ID\":" not in block


# --- test tags (tools/test_tags.py) ---
import pytest as _tag_pytest  # noqa: E402
_TAGGED = ['module', 'module_banking']
_mine = globals().get('pytestmark', [])
pytestmark = [*(_mine if isinstance(_mine, (list, tuple)) else [_mine]), *(getattr(_tag_pytest.mark, _t) for _t in _TAGGED)]
