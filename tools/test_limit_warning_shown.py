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

"""A temporary limit that could not be read is said wherever the VaR screens show a limit use (VAR_GUIDE.md section 15.15)."""
import json
import pathlib
import shutil
import subprocess

import pytest

JS = pathlib.Path(__file__).resolve().parents[1] / "console-plugin/banking/static/js"

STUBS = """
function esc(s) { return String(s); }
function isNum(v) { return typeof v === "number" && isFinite(v); }
function money(v) { return String(v); }
function pct(v) { return String(v); }
function limitBar() { return ""; }
function tile(label, value, sub) { return sub; }
"""


def test_the_explorer_shows_the_warning():
    assert "d.limitWarning" in (JS / "drishti_var-explorer.js").read_text(encoding="utf-8")


@pytest.mark.skipif(shutil.which("node") is None, reason="node is not installed")
def test_the_mr_lens_tile_shows_the_warning_with_and_without_a_limit():
    lines = [x.strip() for x in (JS / "drishti_mr-lens.js").read_text(encoding="utf-8").splitlines() if x.strip().startswith('tile("Limit use"')]
    assert len(lines) == 1
    program = STUBS + "for (const h of %s) console.log(%s);" % (
        json.dumps([{"limit": 8, "limitUse": 0.5, "limitWarning": "not read"}, {"limitWarning": "not read"}]), lines[0].rstrip(","))
    out = subprocess.run(["node", "-e", program], capture_output=True, text=True, check=True).stdout.splitlines()
    assert len(out) == 2 and all(o.endswith(" · not read") for o in out), out
