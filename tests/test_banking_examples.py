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

"""The banking module's Rachana examples (modules/banking/examples/rachana): each has its Sutra and its JSON, parses, and
only linked-sources reads other entities."""
import json
from pathlib import Path

import yaml

EXAMPLES = Path(__file__).resolve().parents[1] / "modules" / "banking" / "examples" / "rachana"
NAMES = {"pnl-explain", "linked-sources", "exposure-profile", "risk-distribution"}


def _panels(node):
    for p in node.get("panels", []):
        yield p
        if isinstance(p.get("body"), dict):
            yield p["body"]


def _sutras():
    return {p.name[: -len(".sutra.yaml")]: yaml.safe_load(p.read_text(encoding="utf-8")) for p in sorted(EXAMPLES.glob("*.sutra.yaml"))}


def test_every_banking_example_has_its_sutra_and_json_and_parses():
    sutras = _sutras()
    assert set(sutras) == NAMES
    for name, sutra in sutras.items():
        # the examples are written at the newest language level (1.6, owner rule 2026-12-10); raised from 1.2 and proven by compiling the 1.2 and the 1.6 file over the example's JSON with the
        # Rachana 1.7.0 tools bundle (profiles core,drishti): the four ViewModels are byte for byte identical
        assert sutra["rachana"] == 1.6 and sutra["sutra"] == name, name
        assert isinstance(json.loads((EXAMPLES / f"{name}.json").read_text(encoding="utf-8")), dict), name
        assert (EXAMPLES / f"{name}.json").stat().st_size < 60_000, name


def test_only_the_linked_sources_example_reads_other_entities():
    for name, sutra in _sutras().items():
        assert any("source" in p for p in _panels(sutra)) == (name == "linked-sources"), name


def test_the_examples_draw_the_kinds_of_their_data():
    kinds = {n: {p["kind"] for p in _panels(s)} for n, s in _sutras().items()}
    assert "waterfall" in kinds["pnl-explain"] and "area" in kinds["exposure-profile"] and "histogram" in kinds["risk-distribution"]
