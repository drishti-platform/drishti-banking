# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The distributions list every lens of every module they install. A site's or a distribution's lens list wins over a module's own lens:
a lens the list leaves out is not offered, so each lens of Banking's modules and of the catalogue modules installed beside them must be named."""
from __future__ import annotations

import os
from pathlib import Path

import pytest
import yaml

ROOT = Path(__file__).resolve().parents[1]
DISTRIBUTIONS = sorted((ROOT / "distribution").glob("*.yaml"))

#: the catalogue modules (drishti-modules) installed beside Banking, each with its lens files (lenses/<lens>.yaml)
CATALOGUE = {"sa_cva_py": ["sa_cva_py"], "sa_ccr_py": ["sa_ccr_py"], "large_exposures_py": ["large_exposures_py"]}
#: the role and cube lenses the banking registry declares that both distributions leave out on purpose (a site names them in drishti.lenses)
LEFT_OUT = {"cro", "mr-cube", "ccr-cube"}


def declared() -> set[str]:
    """The lenses this repository's module registries declare (META-INF/drishti/lenses.yaml)."""
    out: set[str] = set()
    for p in (ROOT / "modules").glob("*/java/*/src/main/resources/META-INF/drishti/lenses.yaml"):
        out |= {str(x["id"]) for x in (yaml.safe_load(p.read_text(encoding="utf-8")) or {}).get("lenses") or []}
    return out


def own_lenses() -> set[str]:
    """Every lens of this repository's modules: their lens files and the lenses their registry declares, but those left out on purpose."""
    return {p.stem for p in (ROOT / "modules").glob("*/lenses/*.yaml")} | (declared() - LEFT_OUT)


def offered(path: Path) -> list[str]:
    return [str(x) for x in ((yaml.safe_load(path.read_text(encoding="utf-8")) or {}).get("lenses") or {}).get("offered") or []]


def test_there_are_distributions_and_banking_modules_have_lenses():
    assert DISTRIBUTIONS and {"risk", "trading", "market"} <= own_lenses()
    assert LEFT_OUT <= declared(), "a lens left out on purpose that no registry declares any more: take it out of LEFT_OUT"


@pytest.mark.parametrize("path", DISTRIBUTIONS, ids=lambda p: p.name)
def test_a_distribution_lists_every_lens_of_every_module_it_installs(path):
    want = own_lenses() | {lens for lenses in CATALOGUE.values() for lens in lenses}
    missing = sorted(want - set(offered(path)))
    assert not missing, f"{path.name} leaves out the lenses {missing}: a lens the list does not name is not offered"


def test_the_catalogue_lenses_are_the_modules_own_when_a_checkout_is_here():
    home = os.environ.get("DRISHTI_MODULES_HOME", "")
    if not home or not (Path(home) / "modules").is_dir():
        pytest.skip("DRISHTI_MODULES_HOME names no drishti-modules checkout")
    for module, lenses in CATALOGUE.items():
        files = sorted(p.stem for p in (Path(home) / "modules" / module / "lenses").glob("*.yaml"))
        assert files == sorted(lenses), f"{module}'s lens files are {files}; CATALOGUE says {lenses}"
