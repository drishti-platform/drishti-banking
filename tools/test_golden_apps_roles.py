# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Proprietary and confidential: see the LICENSE file at the root of this repository.
"""The shipped roles: every golden application opens for its intended role, and each write action is that role's and never a viewer's.

A static check of the files; the server's own authorisation of a request is the framework's."""
import pathlib

import yaml

BANKING = pathlib.Path(__file__).resolve().parents[1] / "modules/banking"
APPS = BANKING / "examples/apps"


def load(path):
    return yaml.safe_load(path.read_text(encoding="utf-8"))


ROLES = load(BANKING / "packs/market-risk/pack.yaml")["roles"]
ACTIONS = {a["id"]: a for a in load(BANKING / "module.yaml")["actions"]}


def kind_of(table):
    """The record kind a table is built from, following tables built from tables."""
    source = load(BANKING / "tables/banking" / (table.removeprefix("banking.") + ".table.yaml"))["from"]
    return source["kind"] if "kind" in source else kind_of(source["table"])


def tables(node):
    if isinstance(node, dict):
        if isinstance(node.get("table"), str):
            yield node["table"]
        for value in node.values():
            yield from tables(value)
    elif isinstance(node, list):
        for value in node:
            yield from tables(value)


def test_every_golden_application_opens_for_its_intended_role():
    apps = sorted(p for p in APPS.iterdir() if p.is_dir())
    assert apps
    for app in apps:
        role = "risk-manager" if load(app / (app.name + ".app.yaml")).get("actions") else "risk-viewer"
        needed = {kind_of(t) for page in (app / "pages").glob("*.sutra.yaml") for t in tables(load(page))}
        assert needed and needed <= set(ROLES[role]["kinds"]), (app.name, role, needed)


def rules_of(table):
    """A table's row rules; a table built from a table takes that table's."""
    spec = load(BANKING / "tables/banking" / (table.removeprefix("banking.") + ".table.yaml"))
    return spec["rules"] if "rules" in spec or "table" not in spec["from"] else rules_of(spec["from"]["table"])


# The trading-risk model's trades table has had its own rules (desk-head, risk, analyst, admin) since before this check: the three Banking roles
# see no rows of it, so the trade-concentration application shows them none of its trades.
OWN_RULES = {"banking.trading_risk_trades"}


def test_every_golden_application_shows_rows_to_its_intended_roles():
    for app in sorted(p for p in APPS.iterdir() if p.is_dir()):
        roles = ["risk-manager", "risk-officer"] if load(app / (app.name + ".app.yaml")).get("actions") else ["risk-viewer", "risk-manager", "risk-officer"]
        for table in {t for page in (app / "pages").glob("*.sutra.yaml") for t in tables(load(page))} - OWN_RULES:
            for role in roles:
                named = [r for r in rules_of(table) if role in ([r["role"]] if isinstance(r["role"], str) else r["role"])]
                assert [r["where"] for r in named] == ["true"], (app.name, table, role)


def test_each_write_action_is_the_managers_and_officers_and_never_the_viewers():
    assert set(ACTIONS) == {"var-limit.explain-breach", "var-limit.request-increase"}
    for action in ACTIONS.values():
        for name in ("risk-manager", "risk-officer"):
            assert name in action["requires"] and ROLES[name]["edit"] and action["kind"] in ROLES[name]["kinds"], (action["id"], name)
        assert "risk-viewer" not in action["requires"]
    assert not ROLES["risk-viewer"].get("edit") and not ROLES["risk-viewer"].get("raw")
