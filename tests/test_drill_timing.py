# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The banking drill's timing part (release process R7): the classes tagged timing are found, run alone in their own part and left out of the it part. No JVM."""
from __future__ import annotations

import sys
import types
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import drill as D  # noqa: E402


def test_the_timing_classes_are_found_by_their_tag(tmp_path):
    src = tmp_path / "tests" / "it" / "src" / "test" / "java" / "x"
    src.mkdir(parents=True)
    (src / "ASpeedTest.java").write_text('@org.junit.jupiter.api.Tag("timing")\nclass ASpeedTest {}\n')
    (src / "BTest.java").write_text('class BTest { @Tag("timing") void t() {} }\n')
    (src / "CTest.java").write_text('class CTest { @Tag("fast") void t() {} }\n')
    assert D.timing_classes(tmp_path) == ["ASpeedTest", "BTest"]
    assert {"PreparedDateTest", "RiskSpeedCheckTest", "ExposureSpeedCheckTest"} <= set(D.timing_classes())


def test_it_leaves_the_timing_group_out_and_the_timing_part_runs_it_alone_and_last():
    a = types.SimpleNamespace(maven_repo="/m2", tail=None, risk_jars=None, risk_recorded=None)
    it, timing = D.maven_cmd(a, Path("/fw"), "it"), D.maven_cmd(a, Path("/fw"), "timing")
    assert "-Ddrishti.timing.skip=true" in it and "-Ddrishti.timing.skip=false" not in it
    assert "-Ddrishti.timing.skip=false" in timing and any(x.startswith("-Dtest=") and "PreparedDateTest" in x for x in timing)
    assert any(x.startswith("-Dsurefire.reportsDirectory=") and x.endswith("timing-reports") for x in timing)    # never the it part's reports
    assert D.default_parts()[-1] == "timing" and D.PARTS["timing"][1] == "maven"
