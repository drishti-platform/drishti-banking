# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The banking drill runner (tools/drill.py), its pure parts: the test lists, the journal key and plan, the junit reader, the blocked check. No JVM."""
from __future__ import annotations

import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import drill as D  # noqa: E402

pytestmark = [pytest.mark.module_banking]


def test_the_parts_are_budgeted_inside_the_target():
    # the parts as measured (build 10 and browser 20 minutes, the goldens 29 on two forks); the timing part runs alone and last
    assert 45 <= sum(m for m, _ in D.PARTS.values()) <= 130
    assert list(D.PARTS)[:4] == ["preflight", "build", "pack", "install"]


def test_every_test_file_of_the_console_folder_runs_in_one_of_the_two_parts():
    t = D.banking_tests()
    on_disk = {p.relative_to(ROOT).as_posix() for p in (ROOT / "tests" / "console").rglob("test_*.py")}
    assert on_disk and sorted([*t["console"], *t["browser"], *D.NOT_IN_THE_DRILL]) == sorted(on_disk), "each file is in one part, or has a reason in NOT_IN_THE_DRILL"
    assert t["browser"] and all(x.endswith("_browser.py") for x in t["browser"]) and not any(x.endswith("_browser.py") for x in t["console"])
    assert all(reason.strip() for reason in D.NOT_IN_THE_DRILL.values())


def test_a_new_test_file_runs_without_being_listed(tmp_path):
    folder = tmp_path / "tests" / "console" / "sub"
    folder.mkdir(parents=True)
    for name in ("test_new.py", "test_new_browser.py", "helper.py"):
        (folder / name).write_text("", encoding="utf-8")
    assert D.banking_tests(tmp_path) == {"console": ["tests/console/sub/test_new.py"], "browser": ["tests/console/sub/test_new_browser.py"]}


def test_the_lake_part_builds_the_lake_the_console_tests_ask_for(tmp_path, monkeypatch):
    envs = {}

    class Done:
        def __init__(self, cmd, env, **k):
            envs[current] = env

        def wait(self, timeout=None):
            return 0

    for name in D.lane_values.LANE:
        monkeypatch.delenv(name, raising=False)
    monkeypatch.setattr(D.subprocess, "Popen", Done)
    monkeypatch.setattr(D, "command", lambda *a: ["true"])
    monkeypatch.setattr(D, "it_blocker", lambda *a: "")
    a = type("A", (), {"heavy": False, "dry": False})()
    for current in ("lake", "it"):
        D.run_part(a, tmp_path, current, tmp_path, [])
    assert {k: envs["lake"][k] for k in D.lane_values.LANE} == D.lane_values.LANE
    assert "APP_TEST_LANE_AS_OF" not in envs["it"]                 # the packaged-server tests keep the framework's day
    conftest = (Path(D.__file__).resolve().parents[1] / "tests" / "console" / "conftest.py").read_text(encoding="utf-8")
    assert "lane_values.LANE" in conftest and 'setdefault("APP_TEST_LANE' not in conftest


def test_the_goldens_stop_the_lane_servers_of_the_target_before_they_clean_it(tmp_path, monkeypatch):
    lane = tmp_path / "tests" / "it" / "target" / "g14" / "lane"
    lane.mkdir(parents=True)
    stopped = tmp_path / "stopped"
    (tmp_path / "tools").mkdir()
    (tmp_path / "tools" / "lane_servers.py").write_text(f"import sys\nopen({str(stopped)!r}, 'w').write(' '.join(sys.argv[1:]))\n", encoding="utf-8")
    monkeypatch.setattr(D, "ROOT", tmp_path)
    monkeypatch.setattr(D, "command", lambda *a: [sys.executable, "-c", f"import os, sys; sys.exit(not os.path.exists({str(stopped)!r}))"])   # the part's Maven run
    monkeypatch.setattr(D, "it_blocker", lambda *a: "")
    a = D.argparse.Namespace(heavy=False, dry=False)
    assert D.run_part(a, tmp_path, "goldens", tmp_path, [])[0] == "passed"
    assert stopped.read_text(encoding="utf-8") == f"stop {lane}"


def test_the_lake_is_built_before_the_workers_that_read_it():
    assert D.with_lake(["console", "browser"]) == ["lake", "console", "browser"]                      # the parts as the release drill names them
    assert D.with_lake(list(D.PARTS)) == list(D.PARTS) and list(D.PARTS).index("lake") < min(list(D.PARTS).index(p) for p in D.WORKERS)
    assert D.with_lake(["browser", "lake"]) == ["lake", "browser"] and D.with_lake(["build", "it"]) == ["build", "it"]


def test_the_key_changes_with_the_commit_the_diff_and_the_jar(tmp_path):
    jar = tmp_path / "x-exec.jar"
    jar.write_bytes(b"a")
    k = D.key("c1", "", jar)
    assert k != D.key("c2", "", jar) and k != D.key("c1", "d", jar) and k == D.key("c1", "", jar)
    jar.write_bytes(b"ab")
    assert k != D.key("c1", "", jar) and D.key("c1", "", tmp_path / "none") != k


def test_the_journal_survives_a_torn_last_line(tmp_path):
    j = tmp_path / "d" / "journal.jsonl"
    D.journal_append(j, {"part": "build", "outcome": "passed", "key": "k"})
    with j.open("a") as f:
        f.write('{"part": "pa')
    assert [r["part"] for r in D.journal_read(j)] == ["build"]


def test_a_resume_skips_what_passed_reruns_only_the_failed_tests_and_reruns_downstream_of_a_rebuild():
    lines = [{"part": "build", "outcome": "passed", "key": "k"}, {"part": "pack", "outcome": "passed", "key": "k"},
             {"part": "start", "outcome": "failed", "key": "k", "failed": ["tests/test_start.py::test_a"]},
             {"part": "console", "outcome": "passed", "key": "old"}]
    p = D.plan(["build", "pack", "start", "console"], lines, "k", resume=True)
    assert p == [("build", "skip", []), ("pack", "skip", []), ("start", "rerun", ["tests/test_start.py::test_a"]), ("console", "run", [])]
    assert all(a == "run" for _, a, _ in D.plan(["build", "pack"], lines, "k", resume=False))
    lines2 = [r for r in lines if r["part"] != "build"]
    assert D.plan(["build", "pack", "start"], lines2, "k", True)[1:] == [("pack", "run", []), ("start", "run", [])]


def test_junit_failures_become_node_ids(tmp_path):
    x = tmp_path / "r.xml"
    x.write_text('<testsuites><testsuite><testcase classname="tests.test_pin" name="test_a" file="tests/test_pin.py"/>'
                 '<testcase classname="tests.test_pin" name="test_b"><failure>x</failure></testcase></testsuite></testsuites>')
    assert D.junit_failed(x) == ["tests/test_pin.py::test_b"]
    assert D.junit_failed(tmp_path / "none.xml") == []


def test_the_goldens_are_blocked_until_the_harness_is_repointed(tmp_path):
    root = tmp_path
    (root / "pom.xml").write_text("<modules><module>modules/banking</module></modules>")
    assert "not re-pointed" in D.it_blocker(root)
    (root / "pom.xml").write_text("<modules><module>tests/it</module></modules>")
    assert D.it_blocker(root) == ""
    assert "drishti-testkit" in D.it_blocker(root, tmp_path / "repo")


def test_a_high_load_is_waited_for_and_one_that_stays_is_reported_with_its_figure():
    now = [0.0]
    sleep = lambda s: now.__setitem__(0, now[0] + s)   # noqa: E731
    loads = iter([40.0, 30.0, 3.0])
    assert D.load_wait(24, 600, read=lambda: next(loads), sleep=sleep, clock=lambda: now[0]) is None and now[0] == 20
    now[0] = 0.0
    assert D.load_wait(24, 60, read=lambda: 40.5, sleep=sleep, clock=lambda: now[0]) == 40.5 and now[0] == 60
    assert D.load_wait(24, 0, read=lambda: 1.0) is None


def test_the_drill_waits_for_the_load_before_it_refuses(tmp_path, monkeypatch):
    seen = []
    monkeypatch.setattr(D, "load_wait", lambda limit, seconds, **k: seen.append((limit, seconds)) or 99.0)
    monkeypatch.setattr(D.framework, "root", lambda: tmp_path)
    with pytest.raises(SystemExit) as stop:
        D.main(["--out", str(tmp_path / "out"), "--parts", "console", "--load-wait", "2"])
    assert seen == [(D.os.cpu_count() or 4, 120)] and "99.0" in str(stop.value) and "2 minutes" in str(stop.value)
    assert not (tmp_path / "out" / "drill.lock").exists()
