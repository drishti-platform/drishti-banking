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
"""Repository guard: no form of the banking modules binds TEMP_LIMIT_APPROVED_BY.

Who approved a temporary VaR limit is for the server to say from the approval record (VAR_GUIDE.md section 15.15); a form that bound the
field as a field, or took it as an input, would let the requester write their own approver. Pages may show it. Static: reads the files of the
checkout, starts nothing.
"""
from __future__ import annotations

from pathlib import Path

import pytest
import yaml

pytestmark = pytest.mark.static

REPO = Path(__file__).resolve().parents[1]
FIELD = "TEMP_LIMIT_APPROVED_BY"


def _strings(node):
    if isinstance(node, dict):
        for key, value in node.items():
            yield str(key)
            yield from _strings(value)
    elif isinstance(node, list):
        for value in node:
            yield from _strings(value)
    elif node is not None:
        yield str(node)


def _without_stamp(node):
    """A form without its save.stamp: that names the field the server writes from the approval record."""
    if isinstance(node, dict) and isinstance(node.get("save"), dict):
        return {**node, "save": {k: v for k, v in node["save"].items() if k != "stamp"}}
    return node


def _writers(node):
    """Every subtree that writes: a form:, a flow: or edit: of a panel, and the input: of an action."""
    if isinstance(node, dict):
        for key, value in node.items():
            if key in ("form", "flow", "edit", "input"):
                yield _without_stamp(value)
            else:
                yield from _writers(value)
    elif isinstance(node, list):
        for value in node:
            yield from _writers(value)


def test_no_form_binds_the_approver_of_a_temporary_limit():
    files = sorted([*REPO.glob("modules/**/*.sutra.yaml"), *REPO.glob("modules/*/module.yaml")])
    files = [f for f in files if "target" not in f.parts]
    assert any(f.name == "var-limit.v1.sutra.yaml" for f in files)
    bound = [str(f.relative_to(REPO)) for f in files for doc in yaml.safe_load_all(f.read_text(encoding="utf-8"))
             for subtree in _writers(doc) if any(FIELD in s for s in _strings(subtree))]
    assert bound == []


def test_the_approver_is_stamped_by_the_server_and_the_app_ships_only_with_the_overlay():
    """The golden app reads banking.var_limits whole: it is right only where approved corrections are laid over that table, which is the
    write-back overlay item. The form's save.stamp is a key only that item knows, so a server without it refuses the Sutra."""
    sutra = next(f for f in REPO.glob("modules/**/var-limit.v1.sutra.yaml") if "target" not in f.parts)
    forms = {p["id"]: p["form"] for p in yaml.safe_load(sutra.read_text(encoding="utf-8"))["panels"] if "form" in p}
    save = forms["increase"]["save"]
    assert (save["target"], save["stamp"]) == ("overlay", {"by": FIELD, "status": {"field": "TEMP_LIMIT_STATUS", "value": "approved"}})
    assert all(f["bind"] != "TEMP_LIMIT_STATUS" for f in forms["increase"]["fields"]), "the status an approval gives is never the requester's"
    assert any("temp_limit > standing" == r["rule"] for r in forms["increase"]["rules"])


def test_every_permission_a_banking_app_asks_for_is_one_a_role_can_hold():
    for f in REPO.glob("modules/*/examples/apps/**/*.yaml"):
        assert "var.propose" not in f.read_text(encoding="utf-8"), f.name
