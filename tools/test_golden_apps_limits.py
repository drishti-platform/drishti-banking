# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Proprietary and confidential: see the LICENSE file at the root of this repository.
"""A golden application makes no limit figure of its own: a breach is the server's published status and nothing is subtracted from a limit."""
import pathlib
import re

APPS = pathlib.Path(__file__).resolve().parents[1] / "modules/banking/examples/apps"


def test_no_page_judges_or_works_out_a_limit():
    pages = sorted(APPS.glob("*/pages/*.sutra.yaml"))
    assert pages
    for page in pages:
        text = page.read_text(encoding="utf-8")
        assert not re.search(r"LIMIT_USE\s*[<>=!]", text), page.name
        assert not re.search(r"(state\.limit|@\.LIMIT)\s*[-/*+]|[-/*+]\s*(state\.limit|@\.LIMIT)\b", text), page.name
