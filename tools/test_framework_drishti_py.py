# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""Banking's tools run the framework's drishti.py (lake build); this repository has no tools/drishti.py, so the command line comes from tools/framework.py's one
helper, drishti_py(), never from this checkout's own folder. Pure Python: no framework install needed (a stand-in folder)."""
import re
import subprocess
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import framework  # noqa: E402


def test_drishti_py_is_the_frameworks_own_script(tmp_path, monkeypatch):
    (tmp_path / "tools").mkdir()
    (tmp_path / "tools" / "drishti.py").write_text("print(1)\n", encoding="utf-8")
    monkeypatch.setenv("DRISHTI_FRAMEWORK", str(tmp_path))
    assert framework.drishti_py() == tmp_path.resolve() / "tools" / "drishti.py"


def test_drishti_py_stops_in_words_when_the_framework_is_not_named(monkeypatch):
    for v in ("DRISHTI_FRAMEWORK", "DRISHTI_HOME", "APP_TEST_FRAMEWORK"):
        monkeypatch.delenv(v, raising=False)
    with pytest.raises(SystemExit, match="DRISHTI_FRAMEWORK is not set"):
        framework.drishti_py()


def test_drishti_py_stops_in_words_when_the_framework_has_no_script(tmp_path, monkeypatch):
    monkeypatch.setenv("DRISHTI_FRAMEWORK", str(tmp_path))
    with pytest.raises(SystemExit, match="no tools/drishti.py"):
        framework.drishti_py()


def test_lake_build_runs_the_frameworks_script_not_a_path_in_this_checkout(tmp_path, monkeypatch):
    """pvgen's lake_build (the VaR page's data, the 7 skipped VaR tests) built ROOT/tools/drishti.py, which this repository does not have.
    Needs the real framework to import pvgen (its generators); the command it builds is then pointed at a stand-in folder."""
    if framework.named() is None:
        pytest.skip("DRISHTI_FRAMEWORK is not set: pvgen imports the framework's generators")
    monkeypatch.setenv("DRISHTI_DATA_DIR", str(tmp_path / "data"))
    framework.reach()
    sys.path.insert(0, str(ROOT / "tools" / "pvgen"))
    import common  # noqa: E402
    fw = tmp_path / "fw"
    (fw / "tools").mkdir(parents=True)
    (fw / "tools" / "drishti.py").write_text("print(1)\n", encoding="utf-8")
    monkeypatch.setenv("DRISHTI_FRAMEWORK", str(fw))
    seen = []
    monkeypatch.setattr(subprocess, "run", lambda cmd, **kw: seen.append(cmd) or subprocess.CompletedProcess(cmd, 0, "", ""))
    common.lake_build(tmp_path / "x.jsonl", "scenario-pv", str(tmp_path / "lake"), "append", None, None, print)
    assert seen and seen[0][1] == str(fw.resolve() / "tools" / "drishti.py")


def test_no_tool_builds_a_drishti_py_path_from_this_checkout():
    """One way to name the framework's script: the guard over every tool of this repository."""
    bad = []
    for f in (ROOT / "tools").rglob("*.py"):
        if f.name == Path(__file__).name or "docs" in f.parts and "shots" in f.parts:   # the shots run under the framework's shotlib, whose ROOT is the framework
            continue
        for n, line in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
            if re.search(r'ROOT\s*/\s*"tools"\s*/\s*"drishti\.py"', line):
                bad.append(f"{f.relative_to(ROOT)}:{n}")
    assert not bad, f"use framework.drishti_py(): {bad}"
