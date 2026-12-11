# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""deploy/stack/banking-stack.yaml: every member reads the data folder's demo lake (``lake: demo``, built by tools/app.py demo-lake) or a lake the file builds, and the
two settings files it names sit beside it."""
from __future__ import annotations

from pathlib import Path

import yaml

STACK = Path(__file__).resolve().parents[1] / "deploy" / "stack"


def test_every_member_names_a_lake_it_can_read():
    d = yaml.safe_load((STACK / "banking-stack.yaml").read_text(encoding="utf-8"))
    for n in d["nodes"]:
        if n.get("home") != "repo":
            assert n["lake"] == "demo" or n["lake"] in (d.get("lakes") or {}), f"{n['name']} reads the lake {n.get('lake')!r}, which is neither demo nor built by the file"
    assert (STACK / d["settings-file"]).is_file() and all((STACK / n["settings"]).is_file() for n in d["nodes"] if n.get("settings"))
