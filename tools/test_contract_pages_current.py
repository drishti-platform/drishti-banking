# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Proprietary and confidential: see the LICENSE file at the root of this repository.
"""The contract pages are what the framework's generator writes from the module's contracts: a page edited by hand cannot drift.

The generator reads where things are from the framework's built server jar, so the test needs a built framework (DRISHTI_FRAMEWORK,
else DRISHTI_HOME); without one named it is skipped."""
import pathlib
import subprocess
import sys

import pytest

import framework

REPO = pathlib.Path(__file__).resolve().parents[1]
MODULE = REPO / "modules/banking"


@pytest.mark.skipif(framework.named() is None, reason="no framework named (DRISHTI_FRAMEWORK)")
def test_the_contract_pages_are_the_generators():
    run = subprocess.run([sys.executable, str(framework.root() / "tools" / "contracts.py"), "docs", "--check",
                          "--packs", str(MODULE / "packs"), "--testdata", str(REPO / "testdata"),
                          "--out", str(MODULE / "docs" / "contracts" / "packs"), "--repo", str(REPO)], capture_output=True, text=True)
    assert run.returncode == 0, run.stdout + run.stderr
