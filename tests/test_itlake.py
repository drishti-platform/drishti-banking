# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""tools/itlake.py: the merged testdata.yaml of the packaged-server tests' lake (the framework's stock datasets, then this application's)."""
from __future__ import annotations

import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import itlake as L  # noqa: E402

pytestmark = [pytest.mark.module_banking]


def test_the_framework_rows_of_this_applications_folders_give_way_to_this_applications_rows():
    fw = {"business-dates": ["2026-09-30"], "as-of": "2026-09-30",
          "datasets": [{"folder": "trades/endur", "v": "fw"}, {"folder": "core/desk"}, {"samples": "examples/packs/x/samples"}, {"folder": "market-risk/scenario-pv", "v": "fw"}]}
    app = {"business-dates": ["2026-09-30"], "as-of": "2026-09-30", "datasets": [{"folder": "trades/endur", "v": "app"}, {"folder": "market-risk/scenario-pv", "v": "app"}]}
    out = L.merged_doc(fw, app, ["market-risk", "trades"])
    assert out["datasets"] == [{"folder": "core/desk"}, {"samples": "examples/packs/x/samples"}, {"folder": "trades/endur", "v": "app"},
                               {"folder": "market-risk/scenario-pv", "v": "app"}]
    assert out["business-dates"] == ["2026-09-30"]


def test_two_data_roots_on_other_dates_are_refused():
    with pytest.raises(SystemExit, match="business-dates"):
        L.merged_doc({"business-dates": ["a"], "as-of": "x", "datasets": []}, {"business-dates": ["b"], "as-of": "x", "datasets": []}, [])
