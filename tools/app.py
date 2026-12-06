# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""Drishti Banking: build, pack, install and test the application against ONE exact revision of the Drishti framework.

    python3 tools/app.py check                          the pin: .mvn/maven.config, the framework's SDK, its server jar
    python3 tools/app.py build  [--tests]               mvn package of the two modules against the framework's SDK repository (<framework>/sdk)
    python3 tools/app.py pack                           the two .dmod files in target/dmod, each packed against THE EXEC JAR it will run on
                                                        (<framework>/lib/drishti-server-<revision>-exec.jar), then the conformance checks
    python3 tools/app.py install                        the .dmod files into <framework>/modules, the Risk engine JARs into <framework>/lib/engines, and
                                                        the console part (install-console)
    python3 tools/app.py install-console                only the console part: console-plugin/banking (with its Elements library) into the plugin folder
                                                        (--console-plugins <folder>, else <this repo>/target/console-plugins); prints the one setting that names it
    python3 tools/app.py install-risk-engines           only the Risk engine JARs (the pin: drishti.risk.version of pom.xml, built at DRISHTI_RISK_HOME)
    python3 tools/app.py test                           tests/ (the start test: the framework install plus the banking .dmod files)

The framework is a folder, a checkout built with `python tools/drishti.py build jar` and `build sdk --framework`, or an install: --framework,
else DRISHTI_FRAMEWORK, else DRISHTI_HOME (one of them is required). The framework never names this application; this one is built on the revision in
.mvn/maven.config and refuses any other. A .dmod is stamped with the build of the exec jar it was packed against: a different jar refuses it,
so pack runs against the jar the module will run on and never another.
Maven's local repository: --maven-repo or DRISHTI_LOCAL_MAVEN_REPO (never Maven's default repository by this tool); the SDK is read through <framework>/sdk/settings.xml."""
from __future__ import annotations

import argparse
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import framework  # noqa: E402

MODULES = {  # module id -> (folder, the jars its .dmod carries, built by `build`)
    "banking": ("modules/banking", ["modules/banking/java/banking-service/target/drishti-banking-{v}.jar",
                                    "modules/banking/java/banking-compute/target/drishti-compute-banking-{v}.jar"]),
    "trading-systems": ("modules/trading-systems", ["modules/trading-systems/java/trading-service/target/drishti-trading-{v}.jar"]),
}
#: what the modules require from the framework's stock modules (packed beside the framework install: <framework>/modules)
STOCK = ("market-data", "reference-data")
DMODS = ROOT / "target" / "dmod"
JARS = ROOT / "target" / "module-jars"      # the module jars by the plain names module.yaml gives them (java.jars: drishti-banking.jar), not the versioned ones Maven writes
STAGE = ROOT / "target" / "dmod-verify"
RISK_ENGINES = (("risk-engine-market", "drishti-risk-market"), ("risk-engine-ccr", "drishti-risk-ccr"))


def say(msg: str) -> None:
    print(f"[app] {msg}", flush=True)


def die(msg: str):
    sys.exit(f"[app] {msg}")


def revision() -> str:
    m = re.search(r"-Drevision=(\S+)", (ROOT / ".mvn" / "maven.config").read_text(encoding="utf-8"))
    return m.group(1) if m else die(".mvn/maven.config names no -Drevision")


def risk_pin() -> str:
    m = re.search(r"<drishti\.risk\.version>([^<]+)</drishti\.risk\.version>", (ROOT / "pom.xml").read_text(encoding="utf-8"))
    return m.group(1).strip() if m else die("pom.xml names no drishti.risk.version")


def fw_home(a) -> Path:
    if getattr(a, "framework", None):
        os.environ["DRISHTI_FRAMEWORK"] = str(Path(a.framework).expanduser())
    return framework.root()


def exec_jar(home: Path) -> Path:
    jar = home / "lib" / f"drishti-server-{revision()}-exec.jar"
    if not jar.is_file():
        die(f"no {jar.name} in {home / 'lib'}: build the framework jar of revision {revision()} (python tools/drishti.py build jar) or name another --framework")
    return jar


def java() -> str:
    return os.environ.get("DRISHTI_JAVA") or shutil.which("java") or die("no java on the PATH (or DRISHTI_JAVA)")


def module_cli(home: Path, *args: str) -> int:
    """`java -jar <exec jar> module ...`: the one packer and verifier."""
    cmd = [java(), "-jar", str(exec_jar(home)), "module", *args]
    say(" ".join(cmd[3:]))
    return subprocess.run(cmd, cwd=ROOT, env={**os.environ, "DRISHTI_HOME": str(home)}).returncode      # the verifier names no default install folder


def check(a) -> int:
    """The pin, in three facts: the revision, the SDK of that revision, the exec jar of it."""
    home, rev, bad = fw_home(a), revision(), []
    sdk = home / "sdk"
    readme = sdk / "README.md"
    if not (sdk / "settings.xml").is_file():
        bad.append(f"no {sdk}/settings.xml: python tools/drishti.py build sdk --framework (in the framework)")
    elif f"revision {rev}" not in (readme.read_text(encoding="utf-8") if readme.is_file() else ""):
        bad.append(f"{readme} is not the framework tier of revision {rev} (build sdk --framework)")
    if not (home / "lib" / f"drishti-server-{rev}-exec.jar").is_file():
        bad.append(f"no drishti-server-{rev}-exec.jar in {home / 'lib'}")
    say(f"framework {home}; revision {rev}; Risk engines {risk_pin()}")
    for b in bad:
        say("FAIL " + b)
    return 1 if bad else 0


def maven_args(a, home: Path) -> list[str]:
    repo = a.maven_repo or os.environ.get("DRISHTI_LOCAL_MAVEN_REPO") or die("name the Maven local repository: --maven-repo or DRISHTI_LOCAL_MAVEN_REPO (this tool never uses Maven's default repository)")
    args = ["-B", f"-Drevision={revision()}", "-s", str(home / "sdk" / "settings.xml"), f"-Dmaven.repo.local={repo}", f"-Ddrishti.framework={home}"]
    if a.tail:
        args.append(f"-Dmaven.repo.local.tail={a.tail}")
    if a.offline:
        args.append("-o")
    return args


def build(a) -> int:
    home = fw_home(a)
    if check(a):
        return 1
    # mvn of the PATH first (it reads THIS repository's .mvn/maven.config); the framework's wrapper takes its project folder from the framework
    mvn = [shutil.which("mvn")] if shutil.which("mvn") else ["sh", str(home / "mvnw")] if (home / "mvnw").is_file() else die("no mvn on the PATH and no mvnw in the framework")
    cmd = [*mvn, *maven_args(a, home), "clean", "package", *([] if a.tests else ["-DskipTests"])]
    say(" ".join(cmd))
    return subprocess.run(cmd, cwd=ROOT).returncode


def stock_dmods(home: Path) -> list[Path]:
    found = [p for s in STOCK for p in sorted((home / "modules").glob(f"{s}-*.dmod"))]
    missing = [s for s in STOCK if not any(p.name.startswith(s + "-") for p in found)]
    if missing:
        die(f"the framework's stock modules {', '.join(missing)} are not packed in {home / 'modules'} (the framework install's packaging step)")
    return found


def pack(a) -> int:
    home, rev = fw_home(a), revision()
    jar = exec_jar(home)
    if DMODS.exists():
        shutil.rmtree(DMODS)
    DMODS.mkdir(parents=True)
    shutil.rmtree(JARS, ignore_errors=True)
    JARS.mkdir(parents=True)
    for mid, (folder, jars) in MODULES.items():
        built = [ROOT / j.format(v=rev) for j in jars]
        for j in built:
            if not j.is_file():
                die(f"{j} is not built: python3 tools/app.py build")
        built = [shutil.copy2(j, JARS / j.name.replace(f"-{rev}", "")) for j in built]
        args = ["pack", str(ROOT / folder), "--out", str(DMODS), "--kernel-jar", str(jar)]
        for j in built:
            args += ["--jar", str(j)]
        if module_cli(home, *args):
            return 1
    # the checks run against the packages beside each other: ours plus the stock ones they require, and a first-party list made of all of them
    if STAGE.exists():
        shutil.rmtree(STAGE)
    STAGE.mkdir(parents=True)
    for p in [*DMODS.glob("*.dmod"), *stock_dmods(home)]:
        shutil.copy2(p, STAGE / p.name)
    if module_cli(home, "first-party", str(STAGE), "--out", str(STAGE / "first-party.yaml")):
        return 1
    failed = []
    for d in sorted(DMODS.glob("*.dmod")):
        folder = next(f for m, (f, _) in MODULES.items() if d.name.startswith(m + "-"))
        if module_cli(home, "verify", str(STAGE / d.name), "--conformance", "--first-party", str(STAGE / "first-party.yaml"), "--project", str(ROOT / folder)):
            failed.append(d.name)
    say(f"packed: {', '.join(p.name for p in sorted(DMODS.glob('*.dmod')))}")
    if failed:
        say(f"CONFORMANCE FAILED: {', '.join(failed)}" + (" (allowed by --allow-failed-conformance: the packages are made and may be installed)" if a.allow_failed_conformance else ""))
        return 0 if a.allow_failed_conformance else 1
    say("verified: the conformance checks passed")
    return 0


def install_risk_engines(a) -> int:
    """The pin: the two Drishti Risk engine JARs of drishti.risk.version into <home>/lib/engines (an older drishti-risk JAR there is replaced; a missing
    JAR stops it). Ported from the framework's packaging/dist (install-risk-engines)."""
    home, ver = fw_home(a), risk_pin()
    given = a.risk_home or os.environ.get("DRISHTI_RISK_HOME")
    if not given:
        die("name the built drishti-risk checkout: --risk-home or DRISHTI_RISK_HOME")
    risk = Path(given).expanduser()
    jars = [risk / "java" / folder / "target" / f"{name}-{ver}.jar" for folder, name in RISK_ENGINES]
    missing = [str(j) for j in jars if not j.is_file()]
    if missing:
        die(f"Drishti Risk {ver} is not built at {risk} (missing {', '.join(missing)}): build it (cd java; ./mvnw package -DskipTests) or pass --risk-home / DRISHTI_RISK_HOME")
    out = home / "lib" / "engines"
    out.mkdir(parents=True, exist_ok=True)
    for old in out.glob("drishti-risk-*.jar"):
        old.unlink()
    for j in jars:
        part = out / (j.name + ".part")
        shutil.copy2(j, part)
        part.replace(out / j.name)
    say(f"Drishti Risk {ver}: {', '.join(j.name for j in jars)} in {out}")
    return 0


PLUGIN_ID = "banking"
PLUGIN_SRC = ROOT / "console-plugin" / PLUGIN_ID
ELEMENTS_SRC = ROOT / "modules" / "banking" / "elements" / "drishti-risk"   # the domain Elements library: one source, placed under the plugin's static/


def console_plugins_dir(a, home: Path) -> Path:
    """The plugin folder the console's setting ``plugins.dirs`` names: --console-plugins, else this application's own folder target/console-plugins (explicit, shown)."""
    named = getattr(a, "console_plugins", None)
    return Path(named).expanduser().resolve() if named else ROOT / "target" / "console-plugins"


def install_console(a) -> int:
    """Places the format-1 console part (console-plugin/banking, unchanged, package name plugins.banking) and its Elements library in the folder
    the console reads as ``plugins.dirs``. The console's setting is not written here: the line to give it is printed (and tests/console/conftest.py
    sets it for the tests). The framework's loader (drishti-console/core/modules.py) ends in i9f with the second cut."""
    home = fw_home(a)
    if not (PLUGIN_SRC / "plugin.yaml").is_file():
        die(f"{PLUGIN_SRC}/plugin.yaml is missing")
    root = console_plugins_dir(a, home)
    target = root / PLUGIN_ID
    if target.exists():
        shutil.rmtree(target)                                   # a clean copy: a file the new version no longer has does not stay
    root.mkdir(parents=True, exist_ok=True)
    shutil.copytree(PLUGIN_SRC, target, ignore=shutil.ignore_patterns("__pycache__", "*.pyc"))
    if ELEMENTS_SRC.is_dir():
        shutil.copytree(ELEMENTS_SRC, target / "static" / "elements" / "drishti-risk", ignore=shutil.ignore_patterns("__pycache__"))
    say(f"console part placed in {target}")
    say(f"the console reads it through its setting plugins.dirs = {root}   (console config, or DRISHTI_CONSOLE__PLUGINS__DIRS={root}; "
        "an absolute folder or one starting with ${drishti.home})")
    return 0


SITE_CONFIG_SRC = ROOT / "config"


def install_site_config(a) -> int:
    """Places this application's site files (config/: the module switch, the Risk controller home, the UI kit fragment ``risk-links``, the connector
    examples) in the framework's <home>/config, beside the framework's own. The framework has one UI kit folder (``drishti.ui-kit.dir``, default
    <config>/ui-kit) and no module key that adds a fragment to it, so a fragment the Sutras of this application use (``use: risk-links@1``) is
    placed here, or the Sutras fail with DRS-2048 (no block). Files are copied over, none of the framework's is removed."""
    home = fw_home(a)
    n = 0
    for src in sorted(p for p in SITE_CONFIG_SRC.rglob("*") if p.is_file() and "__pycache__" not in p.parts):
        dest = home / "config" / src.relative_to(SITE_CONFIG_SRC)
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dest)
        n += 1
    say(f"site configuration: {n} file(s) of config/ placed in {home / 'config'}")
    return 0


def install(a) -> int:
    home = fw_home(a)
    if not sorted(DMODS.glob("*.dmod")):
        die("no packages in target/dmod: python3 tools/app.py pack")
    if module_cli(home, "install", str(DMODS), "--into", str(home / "modules"), "--only", ",".join(MODULES)):
        return 1
    if install_risk_engines(a) or install_site_config(a):
        return 1
    return install_console(a)


def test(a) -> int:
    home = fw_home(a)
    env = {**os.environ, "DRISHTI_HOME": str(home), "DRISHTI_FRAMEWORK": str(home)}
    cmd = [sys.executable, "-m", "pytest", "-q", *(a.pytest_args or ["tests/test_start.py", "tests/test_pin.py"])]
    say(" ".join(cmd))
    return subprocess.run(cmd, cwd=ROOT, env=env).returncode


def parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--framework", help="the framework folder (a checkout or an install); else DRISHTI_FRAMEWORK or DRISHTI_HOME (one of them is required)")
    p.add_argument("--maven-repo", help="Maven's local repository (else DRISHTI_LOCAL_MAVEN_REPO)")
    p.add_argument("--tail", help="a read-only second repository the build falls back to (-Dmaven.repo.local.tail)")
    p.add_argument("--offline", action="store_true")
    p.add_argument("--risk-home", help="the built drishti-risk checkout (else DRISHTI_RISK_HOME; one of them is required)")
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("check")
    b = sub.add_parser("build")
    b.add_argument("--tests", action="store_true", help="run the modules' tests too (some need a framework checkout's config/: package P5)")
    pk = sub.add_parser("pack")
    pk.add_argument("--allow-failed-conformance", action="store_true", help="exit 0 although a conformance check failed (the packages are made either way)")
    for n in ("install", "install-console", "install-risk-engines"):
        sp = sub.add_parser(n)
        if n != "install-risk-engines":
            sp.add_argument("--console-plugins", help="the console plugin folder (its setting plugins.dirs); else this application's target/console-plugins")
    t = sub.add_parser("test")
    t.add_argument("pytest_args", nargs="*")
    return p


def main(argv: list[str] | None = None) -> int:
    a = parser().parse_args(argv)
    return {"check": check, "build": build, "pack": pack, "install": install, "install-console": install_console, "install-risk-engines": install_risk_engines, "test": test}[a.cmd](a)


if __name__ == "__main__":
    sys.exit(main())
