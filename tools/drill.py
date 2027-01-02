# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The banking drill (i9e P14): this application's own proof set, run in parts on one pinned framework install, with a journal so a killed or failed
run resumes instead of starting over. Small by design: parts run one after the other, each in a process group of its own, and each part is a
command this repository already has (tools/app.py, pytest, Maven). Modelled on the framework's tools/drill.sh and tools/drillkit.

    python3 tools/drill.py [--framework DIR] [--maven-repo DIR] [--out DIR] [--heavy] [--parts a,b] [--resume] [--allow-blocked] [--list] [--dry]

The framework is one folder (a checkout or an install: --framework, else DRISHTI_FRAMEWORK, else DRISHTI_HOME), pinned by .mvn/maven.config. The parts,
in order, with the minutes each is budgeted (about 125 minutes in all; the goldens and it parts are most of it; the two sample parts run only when named):

  preflight   1  the pin (app.py check), java, the machine's load
  build      10  app.py build --tests: the modules and their unit tests
  pack        3  app.py pack: the .dmod files and the conformance checks (a failed check fails the part)
  install     1  app.py install: the .dmod files, the two Risk engine jars and the console part into the application's own folder (--app-home, else DRISHTI_APP_HOME), never into the framework
  start       4  tests/test_start.py (the start test and the catalogue leak test) and tests/test_pin.py: one JVM
  goldens    30  tests/it: PackagedVarGoldenTest and RiskSideBySideTest, run in the app against the pinned framework (measured 29 min, 2 forks)
  it         32  the rest of tests/it, but the timing group
  lake        8  tools/itlake.py --shared: the one lake the console and browser tests read, built before their workers start (found, not built, when it is there)
  console     8  every test file of tests/console that needs no browser, on four workers
  browser    20  every file of tests/console named *_browser, on two workers: the VaR explorer, regulatory, exposure, cube, play, FRTB ...
  timing      8  tests/it's timing group (the classes tagged timing, found, not listed): they assert time, so they run alone, last; the release drill runs
                 it after its other parts, which may run beside each other (its reports in tests/it/target/timing-reports, its log timing.log)

The release runs without the three Python risk samples: its caller leaves out the tests marked ``sample`` (PYTEST_ADDOPTS ``-m "not sample"``) and packs no sample
for tests/it (MAVEN_ARGS ``-Ddrishti.samples=false``). The nightly run names these two parts, which no default run holds:

  sample      2  the tests marked sample (the samples' access-grid cells and lenses), with the drishti-modules checkout beside this repository
  sample-it  20  the exposure classes of tests/it with the SA-CCR sample packed (DRISHTI_MODULES_HOME): the proxy answers as figures

``goldens`` and ``it`` run tests/it (a module of the root pom, its test dependencies from the framework's SDK repository) on the framework install's exec
jar and stock packages (read only), this application's packages (pack) and the Risk engine JARs (installed into --app-home, or --risk-jars), over a lake of the framework's stock test
data plus testdata/ (tools/itlake.py). DRILL_REQUIRE_ENGINES is set, so a missing engine JAR fails a test instead of skipping it. A part is BLOCKED
(reported by name, failing the drill unless --allow-blocked) when tests/it is not a module of the root pom or the SDK lacks the test kit.

The journal, ``<out>/journal.jsonl`` (default target/drill): one line per finished part: part, outcome (passed | failed | blocked), seconds, key, failed
test ids (pytest parts). The key is the application's commit and uncommitted changes plus the framework's exec jar: a part passed under the same key is
not run again (--resume); a failed pytest part runs only its failed tests again. ``--heavy`` runs every part through the machine's heavy.sh slots
(DRISHTI_HEAVY: the heavy-job slot script; --heavy stops without it). One drill at a time: it takes the lock <out>/drill.lock."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shlex
import signal
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import framework  # noqa: E402
import lane_values  # noqa: E402

#: part -> (minutes budgeted, kind); a part runs for at most twice its budget
PARTS = {"preflight": (1, "check"), "build": (10, "app"), "pack": (3, "app"), "install": (1, "app"), "start": (4, "pytest"),
         "goldens": (30, "maven"), "it": (32, "maven"), "lake": (8, "lake"), "console": (8, "pytest"), "browser": (20, "pytest"), "sample": (2, "pytest"), "sample-it": (20, "maven"), "timing": (8, "maven")}
#: the parts of the nightly sample run: never in a default run
NIGHTLY = ("sample", "sample-it")
SAMPLE_TESTS = ("tests/access", "tests/test_distribution_lenses.py")
SAMPLE_IT = ("ExposureRouteShapeTest", "ExposureSideBySideTest")
#: the pytest workers of the two console parts (the lane servers are shared: one file, or one xdist group, stays on one worker)
WORKERS = {"console": ("-n", "4", "--dist", "loadfile"), "browser": ("-n", "2", "--dist", "loadgroup")}
GOLDENS = ("PackagedVarGoldenTest", "RiskSideBySideTest")
START_TESTS = ("tests/test_start.py", "tests/test_pin.py")
TIMING_TAG = re.compile(r"""@(?:org\.junit\.jupiter\.api\.)?Tag\(\s*"timing"\s*\)""")


def timing_classes(root: Path = ROOT) -> list[str]:
    """The test classes of tests/it tagged timing (class or method), found, not listed: the timing part runs them, the it part leaves them out."""
    src = root / "tests" / "it" / "src" / "test" / "java"
    return sorted(p.stem for p in src.rglob("*Test.java") if TIMING_TAG.search(p.read_text(encoding="utf-8", errors="replace"))) if src.is_dir() else []


def default_parts() -> list[str]:
    return [p for p in PARTS if p not in NIGHTLY]


def say(msg: str) -> None:
    print(f"[drill {time.strftime('%H:%M:%S')}] {msg}", flush=True)


# ---------------------------------------------------------------- pure parts (tests/test_drill.py)

#: files of tests/console that must not run in the drill: path -> the reason. Every other test file there runs.
NOT_IN_THE_DRILL: dict[str, str] = {}


def banking_tests(root: Path = ROOT) -> dict[str, list[str]]:
    """Every test file of tests/console, found, not listed, split into ``console`` (no browser) and ``browser`` (named *_browser)."""
    out: dict[str, list[str]] = {"console": [], "browser": []}
    for f in sorted((root / "tests" / "console").rglob("test_*.py")):
        rel = f.relative_to(root).as_posix()
        if rel not in NOT_IN_THE_DRILL:
            out["browser" if rel.endswith("_browser.py") else "console"].append(rel)
    return out


def key(app_commit: str, app_diff: str, exec_jar: Path | None) -> str:
    """What a journal line is valid for: this commit, these uncommitted changes, this exec jar (its size and time)."""
    jar = f"{exec_jar.name}:{exec_jar.stat().st_size}:{int(exec_jar.stat().st_mtime)}" if exec_jar and exec_jar.is_file() else "no-jar"
    return hashlib.sha1(f"{app_commit}\n{app_diff}\n{jar}".encode()).hexdigest()[:16]


def journal_read(path: Path) -> list[dict]:
    out = []
    try:
        for line in path.read_text(encoding="utf-8").splitlines():
            try:
                out.append(json.loads(line))
            except ValueError:
                pass                                       # a torn last line of a killed run
    except OSError:
        pass
    return out


def journal_append(path: Path, rec: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd = os.open(path, os.O_WRONLY | os.O_APPEND | os.O_CREAT, 0o644)
    try:
        os.write(fd, (json.dumps(rec, separators=(",", ":")) + "\n").encode("utf-8"))
    finally:
        os.close(fd)


def with_lake(wanted: list[str]) -> list[str]:
    """The wanted parts with ``lake`` before the first one that reads it: a worker that had to build the lake would do it inside a test's time limit, be stopped and begin again."""
    first = next((i for i, part in enumerate(wanted) if part in WORKERS), None)
    return wanted if first is None or "lake" in wanted[:first] else [*wanted[:first], "lake", *(p for p in wanted[first:] if p != "lake")]


def last_outcome(lines: list[dict], part: str, k: str) -> dict | None:
    """The newest line of this part under this key (a line of another key is another run's)."""
    mine = [r for r in lines if r.get("part") == part and r.get("key") == k]
    return mine[-1] if mine else None


def plan(wanted: list[str], lines: list[dict], k: str, resume: bool) -> list[tuple[str, str, list[str]]]:
    """(part, action, only) for each wanted part: ``run`` (all of it), ``skip`` (passed under this key, with --resume) or ``rerun`` (only the failed
    test ids of a failed pytest part, with --resume). Parts a part needs (build -> pack -> install -> start) are run again when an earlier one is."""
    out, upstream_ran = [], False
    for part in wanted:
        prev = last_outcome(lines, part, k) if resume else None
        if prev and prev["outcome"] == "passed" and not upstream_ran:
            out.append((part, "skip", []))
        elif prev and prev["outcome"] == "failed" and prev.get("failed") and PARTS[part][1] == "pytest" and not upstream_ran:
            out.append((part, "rerun", prev["failed"]))
        else:
            out.append((part, "run", []))
            if part in ("build", "pack", "install"):
                upstream_ran = True
    return out


def junit_failed(xml_path: Path) -> list[str]:
    """The node ids of the failed and errored tests of a JUnit XML file (pytest --junitxml)."""
    try:
        root = ET.parse(xml_path).getroot()
    except (OSError, ET.ParseError):
        return []
    bad = []
    for case in root.iter("testcase"):
        if case.find("failure") is not None or case.find("error") is not None:
            name = case.get("file") or case.get("classname", "").replace(".", "/") + ".py"
            bad.append(f"{name}::{case.get('name', '')}")
    return bad


def it_blocker(root: Path = ROOT, sdk_repo: Path | None = None) -> str:
    """Why tests/it cannot run yet (empty = it can): the harness is a project of the root pom and its framework test artifacts are in the SDK."""
    pom = (root / "pom.xml").read_text(encoding="utf-8")
    if "<module>tests/it</module>" not in pom:
        return "tests/it is not a module of the root pom: the goldens' harness is not re-pointed at the pinned framework yet"
    if sdk_repo is not None and not all(list(sdk_repo.glob(f"com/ash/drishtiplatform/framework/{a}/*/*.jar")) for a in ("drishti-testkit", "drishti-testroots")):
        return f"the framework's SDK has no drishti-testkit jar in {sdk_repo} (build sdk --framework must ship the test kit and test roots the goldens use)"
    return ""


# ---------------------------------------------------------------- commands

def revision() -> str:
    import re
    return re.search(r"-Drevision=(\S+)", (ROOT / ".mvn" / "maven.config").read_text(encoding="utf-8")).group(1)


def git(*args: str) -> str:
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True).stdout


def load_wait(limit: float, seconds: float, read=None, sleep=time.sleep, clock=time.monotonic) -> float | None:
    """Waits while the 1-minute load is above ``limit``: None once it is not, else the load still there after ``seconds``."""
    read = read or (lambda: os.getloadavg()[0])
    until = clock() + seconds
    load = read()
    if load > limit and seconds > 0:
        say(f"the machine's load {load:.1f} is above {limit:g}: waiting up to {seconds / 60:g} minutes")
    while load > limit:
        if clock() >= until:
            return load
        sleep(10)
        load = read()
    return None


def python() -> str:
    return os.environ.get("DRISHTI_PYTHON") or sys.executable


def app(a, home: Path, *cmd: str) -> list[str]:
    args = [python(), str(ROOT / "tools" / "app.py"), "--framework", str(home)]
    if a.maven_repo:
        args += ["--maven-repo", a.maven_repo]
    if a.tail:
        args += ["--tail", a.tail]
    if a.offline:
        args.append("--offline")
    return [*args, *cmd]


def pytest_cmd(out: Path, part: str, targets: list[str]) -> list[str]:
    return [python(), "-m", "pytest", "-q", "-rfEs", "-p", "no:cacheprovider", *WORKERS.get(part, ()), f"--junitxml={out / (part + '.xml')}", *targets]


def maven_cmd(a, home: Path, part: str) -> list[str]:
    repo = a.maven_repo or os.environ.get("DRISHTI_LOCAL_MAVEN_REPO") or sys.exit("[drill] name the Maven local repository: --maven-repo or DRISHTI_LOCAL_MAVEN_REPO")
    base = ["mvn", "-B", f"-Drevision={revision()}", "-s", str(home / "sdk" / "settings.xml"), f"-Dmaven.repo.local={repo}", f"-Ddrishti.framework={home}",
            "-f", str(ROOT / "tests" / "it" / "pom.xml"), *(["clean"] if part == "goldens" else []), "verify"]   # it after goldens: the lane server of goldens may still hold its folder under target/ (reaped by its watchdog), and it is reused
    if a.tail:
        base.insert(6, f"-Dmaven.repo.local.tail={a.tail}")
    if a.risk_jars:
        base.insert(6, f"-Ddrishti.risk.jars={a.risk_jars}")
    recorded = a.risk_recorded or os.environ.get("DRISHTI_RISK_RECORDED")
    if recorded:
        base.insert(6, f"-Ddrishti.risk.recorded={recorded}")   # ExposureSideBySideTest's raw-bit reference (drishti-risk tck/recorded/ccr/recorder-<date>.yaml)
    if part == "goldens":
        return [*base, f"-Dtest={','.join(GOLDENS)}", "-Dsurefire.failIfNoSpecifiedTests=false"]
    if part == "sample-it":
        return [*base, "-Ddrishti.timing.skip=true", f"-Dtest={','.join(SAMPLE_IT)}", "-Dsurefire.failIfNoSpecifiedTests=false"]
    # the timing group fails rather than skips in a drill without its sizes
    speed = [f"-Dspeed.positions={os.environ.get('DRILL_SPEED_POSITIONS', '10000')}", "-Dspeed.exposure=true"]
    if part == "timing":                # alone: only the timing execution has tests to run (the default one leaves the group out); its own reports folder
        return [*base, *speed, "-Ddrishti.timing.skip=false", f"-Dtest={','.join(timing_classes()) or 'NoTimingClass'}", "-Dsurefire.failIfNoSpecifiedTests=false",
                f"-Dsurefire.reportsDirectory={ROOT / 'tests' / 'it' / 'target' / 'timing-reports'}"]
    return [*base, *speed, "-Ddrishti.timing.skip=true", f"-Dtest=!{',!'.join(GOLDENS)}"]


def command(a, home: Path, part: str, out: Path, only: list[str]) -> list[str]:
    tests = banking_tests()
    if part == "preflight":
        return app(a, home, "check")
    if part == "build":
        return app(a, home, "build", "--tests")
    if part == "pack":
        return app(a, home, "pack")
    if part == "install":
        return app(a, home, "install")
    if part == "sample":
        return pytest_cmd(out, part, only or ["-m", "sample", *SAMPLE_TESTS])
    if part == "start":
        return pytest_cmd(out, part, only or list(START_TESTS))
    if part == "lake":
        return [python(), str(ROOT / "tools" / "itlake.py"), "--framework", str(home), "--shared"]
    if part in ("console", "browser"):
        return pytest_cmd(out, part, only or tests[part])
    return maven_cmd(a, home, part)


def heavy(a, cmd: list[str]) -> list[str]:
    if not a.heavy:
        return cmd
    h = os.environ.get("DRISHTI_HEAVY")
    if not h:
        raise SystemExit("--heavy needs DRISHTI_HEAVY: the heavy-job slot script (an absolute path)")
    return ["bash", h, *cmd]


def run_part(a, home: Path, part: str, out: Path, only: list[str]) -> tuple[str, list[str], float]:
    """One part: its command in a process group of its own, stopped by that group when it runs past twice its budget. (outcome, failed ids, seconds)"""
    t0 = time.monotonic()
    if part in ("goldens", "it", "sample-it", "timing"):
        why = it_blocker(ROOT, home / "sdk" / "repo" if (home / "sdk" / "repo").is_dir() else None)
        if why:
            say(f"{part}: BLOCKED: {why}")
            return "blocked", [], 0.0
    cmd = heavy(a, command(a, home, part, out, only))
    say(f"{part}: {' '.join(shlex.quote(c) for c in cmd)}")
    if a.dry:
        return "passed", [], 0.0
    env = {**os.environ, "DRISHTI_FRAMEWORK": str(home), "DRISHTI_HOME": str(home), "TMPDIR": os.environ.get("TMPDIR", "/tmp")}
    if part == "lake":
        env = {**lane_values.LANE, **env}             # the lake the console and browser tests ask for (their conftest takes the same values)
    if part in ("goldens", "it", "sample-it", "timing"):
        env["DRILL_REQUIRE_ENGINES"] = "1"            # a test without the Risk engine JARs fails, never skips: a green part ran them
    log = (out / f"{part}.log").open("ab")
    proc = subprocess.Popen(cmd, cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        rc = proc.wait(timeout=PARTS[part][0] * 120)
    except subprocess.TimeoutExpired:
        say(f"{part}: over twice its budget ({PARTS[part][0]} min): stopped by its process group {proc.pid}")
        os.killpg(proc.pid, signal.SIGTERM)
        try:
            proc.wait(timeout=30)
        except subprocess.TimeoutExpired:
            os.killpg(proc.pid, signal.SIGKILL)
            proc.wait(timeout=10)
        rc = 124
    finally:
        log.close()
    failed = junit_failed(out / f"{part}.xml") if PARTS[part][1] == "pytest" and rc else []
    return ("passed" if rc == 0 else "failed"), failed, time.monotonic() - t0


def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--framework")
    p.add_argument("--maven-repo")
    p.add_argument("--tail")
    p.add_argument("--risk-recorded", help="Drishti Risk's CCR recorder file (tck/recorded/ccr/recorder-<date>.yaml) for ExposureSideBySideTest; else DRISHTI_RISK_RECORDED")
    p.add_argument("--risk-jars", help="the folder of Drishti Risk's engine JARs for tests/it (default: <app-home>/engines, where install put them)")
    p.add_argument("--offline", action="store_true")
    p.add_argument("--out", default=str(ROOT / "target" / "drill"))
    p.add_argument("--parts", help="comma list (default: all, in order)")
    p.add_argument("--resume", action="store_true")
    p.add_argument("--heavy", action="store_true", help="run each part through heavy.sh")
    p.add_argument("--allow-blocked", action="store_true")
    p.add_argument("--ignore-load", action="store_true")
    p.add_argument("--load-wait", type=float, default=30, metavar="MINUTES", help="how long to wait for a load above the core count to fall before failing (default 30)")
    p.add_argument("--list", action="store_true")
    p.add_argument("--dry", action="store_true", help="print each part's command, run nothing")
    a = p.parse_args(argv)
    if a.list:
        for part, (m, kind) in PARTS.items():
            print(f"{part:10} {m:3} min  {kind}")
        print(f"total {sum(PARTS[p][0] for p in default_parts())} min budgeted (without the nightly {', '.join(NIGHTLY)})")
        return 0
    if a.framework:
        os.environ["DRISHTI_FRAMEWORK"] = str(Path(a.framework).expanduser())
    home = framework.root()
    wanted = [x for x in (a.parts.split(",") if a.parts else default_parts())]
    bad = [x for x in wanted if x not in PARTS]
    if bad:
        sys.exit(f"[drill] unknown part {', '.join(bad)} (parts: {', '.join(PARTS)})")
    wanted = with_lake(wanted)
    out = Path(a.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    lock = out / "drill.lock"
    try:
        fd = os.open(lock, os.O_WRONLY | os.O_CREAT | os.O_EXCL)
        os.write(fd, str(os.getpid()).encode())
        os.close(fd)
    except FileExistsError:
        sys.exit(f"[drill] another drill holds {lock} (pid {lock.read_text().strip()}): one at a time; remove the file only when that process is gone")
    try:
        cores = os.cpu_count() or 4
        if not a.ignore_load and not a.dry and (load := load_wait(cores, a.load_wait * 60)) is not None:
            sys.exit(f"[drill] the machine's load stayed at {load:.1f}, above its {cores} cores, for {a.load_wait:g} minutes: nothing started (--ignore-load starts anyway)")
        jar = home / "lib" / f"drishti-server-{revision()}-exec.jar"
        k = key(git("rev-parse", "HEAD").strip(), git("diff", "HEAD"), jar)
        journal = out / "journal.jsonl"
        steps = plan(wanted, journal_read(journal), k, a.resume)
        say(f"framework {home}; revision {revision()}; key {k}; parts: " + ", ".join(f"{p_}={act}" for p_, act, _ in steps))
        results, t_all = {}, time.monotonic()
        for part, action, only in steps:
            if action == "skip":
                results[part] = ("passed (earlier)", 0.0)
                continue
            outcome, failed, secs = run_part(a, home, part, out, only)
            if not a.dry:
                journal_append(journal, {"part": part, "outcome": outcome, "seconds": round(secs), "key": k, "failed": failed, "at": time.strftime("%FT%T")})
            results[part] = (outcome, secs)
            if outcome == "failed":
                say(f"{part}: FAILED" + (f" ({len(failed)} tests; log {out / (part + '.log')})" if failed else f" (log {out / (part + '.log')})"))
                if part in ("preflight", "build", "pack", "install", "lake"):
                    break                                       # nothing after these can mean anything
        say("summary: " + ", ".join(f"{n} {o} {s / 60:.1f} min" for n, (o, s) in results.items()) + f"; total {(time.monotonic() - t_all) / 60:.1f} min of {sum(PARTS[p][0] for p in wanted)} budgeted")
        bad = [n for n, (o, _) in results.items() if o == "failed" or (o == "blocked" and not a.allow_blocked)]
        return 1 if bad else 0
    finally:
        lock.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
