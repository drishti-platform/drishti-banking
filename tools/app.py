# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""Drishti Banking: build, pack, install and test the application against ONE exact revision of the Drishti framework.

    python3 tools/app.py check                          the pin: .mvn/maven.config, the framework's SDK, its server jar
    python3 tools/app.py build  [--tests]               mvn package of the two modules against the framework's SDK repository (<framework>/sdk)
    python3 tools/app.py pack                           the two .dmod files in target/dmod, each packed against THE EXEC JAR it will run on
                                                        (<framework>/lib/drishti-server-<revision>-exec.jar), then the conformance checks
    python3 tools/app.py install                        into the APPLICATION's folder (--app-home): the .dmod files in <app-home>/modules, the distribution,
                                                        the Risk engine JARs in <app-home>/engines and the console part; and <settings folder>/banking.ini
                                                        (the one file the application writes there; --envs or DRISHTI_ENVS). The framework folder is only read.
    python3 tools/app.py install-console                only the console part: console-plugin/banking (with its Elements library) into the plugin folder
                                                        (--console-plugins <folder>, else <this repo>/target/console-plugins); prints the one setting that names it
    python3 tools/app.py install-risk-engines           only the Risk engine JARs (the pin: drishti.risk.version of pom.xml, built at DRISHTI_RISK_HOME)
    python3 tools/app.py demo-lake                      the demo lake with banking's data (the framework's test data plus testdata/, one folder in <app-home>), after install
    python3 tools/app.py test                           tests/ (the start test: the framework install plus the banking .dmod files)

The application's folder (--app-home, else DRISHTI_APP_HOME; absolute; never this repository's own folder and never inside the framework) is where
`install` writes; start the application with `python tools/drishti.py --app banking start server` (the framework's tools read base.ini,
banking.ini and secrets.ini of the settings folder). Removing the application is deleting its folder and banking.ini.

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
    "trading_systems": ("modules/trading_systems", ["modules/trading_systems/java/trading-service/target/drishti-trading-{v}.jar"]),
}
#: what the modules require from the framework's stock modules (packed beside the framework install: <framework>/modules)
STOCK = ("market_data", "reference_data")
DMODS = ROOT / "target" / "dmod"
JARS = ROOT / "target" / "module-jars"      # the module jars by the plain names module.yaml gives them (java.jars: drishti-banking.jar), not the versioned ones Maven writes
STAGE = ROOT / "target" / "dmod-verify"
INSTALL_STAGE = ROOT / "target" / "dmod-install"          # what install hands the framework: our packages and rupaka's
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
        args += ["-o", "-Daether.offline.protocols=file"]      # the SDK's repository is a folder: without the second word Maven's -o refuses it too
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


def rupaka_dmod() -> Path:
    """The rupaka package both distributions require (BI is rupaka's): packed by the rupaka application (its tools/app.py pack), found in <DRISHTI_RUPAKA_HOME>/target/dmod."""
    given = os.environ.get("DRISHTI_RUPAKA_HOME")
    if not given:
        die("banking requires the rupaka module: name the rupaka checkout, packed (python3 tools/app.py build and pack there), with DRISHTI_RUPAKA_HOME")
    found = sorted((Path(given).expanduser() / "target" / "dmod").glob("rupaka-*.dmod"))
    return found[-1] if found else die(f"no rupaka-*.dmod in {given}/target/dmod: python3 tools/app.py build and pack in the rupaka checkout")


def risk_quant_jar(a) -> Path:
    """The risk-quant jar (Drishti Quant) of the pinned Drishti Risk (drishti.risk.version), from the Maven repository the build resolved it from: the VaR, exposure and FRTB-SA maths Banking compiles against."""
    repo = a.maven_repo or os.environ.get("DRISHTI_LOCAL_MAVEN_REPO") or die("name the Maven local repository: --maven-repo or DRISHTI_LOCAL_MAVEN_REPO")
    ver = risk_pin()
    return Path(repo).expanduser() / "com" / "ash" / "drishtiplatform" / "risk" / "risk-quant" / ver / f"risk-quant-{ver}.jar"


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
        if mid == "banking":      # the one finance maths: Drishti Risk's risk-quant jar (Drishti Quant) (the pin), carried as a module jar beside the banking jars
            built.append(risk_quant_jar(a))
        for j in built:
            if not j.is_file():
                die(f"{j} is not built: python3 tools/app.py build")
        built = [shutil.copy2(j, JARS / j.name.replace(f"-{rev}", "").replace(f"-{risk_pin()}", "")) for j in built]
        args = ["pack", str(ROOT / folder), "--out", str(DMODS), "--kernel-jar", str(jar)]
        for j in built:
            args += ["--jar", str(j)]
        if module_cli(home, *args):
            return 1
    # the checks run against the packages beside each other: ours plus the stock ones they require, and a first-party list made of all of them
    if STAGE.exists():
        shutil.rmtree(STAGE)
    STAGE.mkdir(parents=True)
    for p in [*DMODS.glob("*.dmod"), *stock_dmods(home), rupaka_dmod()]:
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
    """The pin: the two Drishti Risk engine JARs of drishti.risk.version into <app-home>/engines, the application's own folder (an older drishti-risk JAR there is replaced; a missing
    JAR stops it). Ported from the framework's packaging/dist (install-risk-engines)."""
    home, ver = fw_home(a), risk_pin()
    out = app_home(a, home) / "engines"
    given = a.risk_home or os.environ.get("DRISHTI_RISK_HOME")
    if not given:
        die("name the built drishti-risk checkout: --risk-home or DRISHTI_RISK_HOME")
    risk = Path(given).expanduser()
    jars = [risk / "java" / folder / "target" / f"{name}-{ver}.jar" for folder, name in RISK_ENGINES]
    missing = [str(j) for j in jars if not j.is_file()]
    if missing:
        die(f"Drishti Risk {ver} is not built at {risk} (missing {', '.join(missing)}): build it (cd java; ./mvnw package -DskipTests) or pass --risk-home / DRISHTI_RISK_HOME")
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


def app_home(a, home: Path | None = None) -> Path:
    """The application's folder (``--app-home``, else DRISHTI_APP_HOME): absolute, not this repository's own folder (its modules/ holds sources) and not
    inside the framework folder (the framework is read only to the application's installer)."""
    given = (getattr(a, "app_home", None) or os.environ.get("DRISHTI_APP_HOME") or "").strip()
    if not given:
        die("name the application's folder: --app-home <folder> or DRISHTI_APP_HOME (an absolute folder the install writes: modules, engines, distribution, console part)")
    folder = Path(given).expanduser()
    if not folder.is_absolute():
        die(f"--app-home {given} is not an absolute path: name the folder in full")
    folder = folder.resolve()
    fw = home or framework.root()
    if folder == ROOT or ROOT in folder.parents and not folder.is_relative_to(ROOT / "target"):
        die(f"--app-home {folder} is inside this repository ({ROOT}), whose modules/ holds the sources: name another folder (or one under target/)")
    if folder == fw or fw in folder.parents:
        die(f"--app-home {folder} is the framework folder or inside it: the framework is read only to an application's install; name the application's own folder")
    return folder


def console_plugins_dir(a, home: Path) -> Path:
    """The plugin folder the console's setting ``plugins.dirs`` names: --console-plugins, else <app-home>/console-plugins (explicit, shown)."""
    named = getattr(a, "console_plugins", None)
    return Path(named).expanduser().resolve() if named else app_home(a, home) / "console-plugins"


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


def install_rupaka_console(a, home: Path) -> int:
    """Rupaka's console part (its BI pages, ``/bi/...``) beside ours in the plugin folder: banking requires the module, and the module's pages are drawn by that part, which lives
    in the rupaka checkout (``DRISHTI_RUPAKA_HOME``/console-plugin/rupaka). Without it the console answers 404 on /bi/catalogue and /bi/designer."""
    given = os.environ.get("DRISHTI_RUPAKA_HOME")
    src = Path(given).expanduser() / "console-plugin" / "rupaka" if given else None
    if src is None or not (src / "plugin.yaml").is_file():
        die(f"no console part in {src}: name the rupaka checkout with DRISHTI_RUPAKA_HOME")
    target = console_plugins_dir(a, home) / "rupaka"
    if target.exists():
        shutil.rmtree(target)
    shutil.copytree(src, target, ignore=shutil.ignore_patterns("__pycache__", "*.pyc", "tests"))
    say(f"rupaka console part placed in {target}")
    return 0


def layers(home: Path):
    """The settings layering (``--app`` and the layered files): ``drishti_sdk.settings`` of the Drishti API, the wheel the framework pins
    (its ``tools/sdkwheel.py`` puts it on the path; ``DRISHTI_API_HOME`` for development)."""
    framework.reach()
    try:
        import sdkwheel  # noqa: F401  (the framework's pinned Drishti API wheel on the path)
        from drishti_sdk import settings
    except ImportError as e:
        die(f"the framework {home} gives no drishti_sdk ({e}): build this application on a framework revision with tools/sdkwheel.py and its pinned wheel")
    return settings


def app_settings(a, home: Path, folder: Path) -> dict[str, str]:
    """What the application's own settings file holds: its distribution and the whole list of module and engine folders (the framework's first), all absolute."""
    return {"drishti.distribution": str(folder / "distribution" / "drishti.banking.yaml"),
            "drishti.modules.home": f"{home / 'modules'},{folder / 'modules'}",
            "drishti.engine-lib.path": f"{home / 'lib' / 'engines'},{folder / 'engines'}"}


def install(a) -> int:
    """Installs into the application's folder and writes ``<settings folder>/banking.ini``; never writes the framework folder, ``base.ini`` or ``secrets.ini``."""
    home = fw_home(a)
    folder = app_home(a, home)
    lay = layers(home)
    envs = Path(a.envs).expanduser() if getattr(a, "envs", None) else lay.envs_dir()
    if not sorted(DMODS.glob("*.dmod")):
        die("no packages in target/dmod: python3 tools/app.py pack")
    # banking requires rupaka (distribution/drishti.banking.yaml), which the framework no longer carries: its package (the rupaka checkout's, DRISHTI_RUPAKA_HOME) is installed beside ours
    if INSTALL_STAGE.exists():
        shutil.rmtree(INSTALL_STAGE)
    INSTALL_STAGE.mkdir(parents=True)
    for p in [*DMODS.glob("*.dmod"), rupaka_dmod()]:
        shutil.copy2(p, INSTALL_STAGE / p.name)
    if module_cli(home, "install", str(INSTALL_STAGE), "--into", str(folder / "modules"), "--only", ",".join([*MODULES, "rupaka"])):
        return 1
    framework.reach()
    try:
        import distmerge                      # the framework's one merge: the installed modules and lenses join the site's distribution, never replace it
    except ImportError:
        die(f"the framework {home} has no tools/distmerge.py: build this application on a framework revision that merges distributions")
    for f in distmerge.install(ROOT / "distribution", folder / "distribution", home):
        say(f"distribution merged: {f}")
    if install_risk_engines(a):
        return 1
    if install_console(a) or install_rupaka_console(a, home):
        return 1
    ini = lay.write_app(PLUGIN_ID, app_settings(a, home, folder), envs=envs, modules=[PLUGIN_ID, *MODULES])
    say(f"settings written: {ini}   (start with: python tools/drishti.py --app {PLUGIN_ID} start server; DRISHTI_ENVS={envs})")
    return 0


def demo_lake(a) -> int:
    """The demo lake with Banking's data. The framework's own test data no longer holds the banking datasets (trades, market-risk, counterparty-risk): this
    repository's ``testdata/`` and the framework's ``data/testdata`` are made ONE folder, ``<app-home>/testdata`` (links, or junctions on Windows), and the
    framework's ``lake demo`` runs over it through ``--app banking`` (the framework's folders and the installed modules, as ``banking.ini`` names them). Run it after
    ``install`` and with the framework stopped; it takes a few minutes. The figures of ``doctor --acceptance`` are those of this lake."""
    home = fw_home(a)
    folder = app_home(a, home)
    if not sorted((folder / "modules").glob("banking-*.dmod")):
        die(f"no banking package in {folder / 'modules'}: python3 tools/app.py install first")
    framework.reach()
    import itlake
    td = itlake.merge(home, folder / "testdata")
    envs = Path(a.envs).expanduser() if getattr(a, "envs", None) else layers(home).envs_dir()
    cmd = [sys.executable, str(home / "tools" / "drishti.py"), "--app", PLUGIN_ID, "lake", "demo", "--engine", "java", "--testdata", str(td), "--exposure", "committed"]
    say(" ".join(cmd[1:]))
    return subprocess.run(cmd, cwd=home, env={**os.environ, "DRISHTI_ENVS": str(envs), "DRISHTI_HOME": str(home)}).returncode


def test(a) -> int:
    home = fw_home(a)
    env = {**os.environ, "DRISHTI_HOME": str(home), "DRISHTI_FRAMEWORK": str(home)}
    cmd = [sys.executable, "-m", "pytest", "-q", "-rs", *(a.pytest_args or ["tests/test_start.py", "tests/test_pin.py"])]
    say(" ".join(cmd))
    return subprocess.run(cmd, cwd=ROOT, env=env).returncode


def parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--framework", help="the framework folder (a checkout or an install); else DRISHTI_FRAMEWORK or DRISHTI_HOME (one of them is required)")
    p.add_argument("--app-home", help="the application's folder, where install writes (else DRISHTI_APP_HOME; one of them is required by install)")
    p.add_argument("--envs", help="the settings folder install writes banking.ini into (else DRISHTI_ENVS)")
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
    for n in ("install", "install-console", "install-risk-engines", "demo-lake"):
        sp = sub.add_parser(n)
        if n in ("install", "install-console"):
            sp.add_argument("--console-plugins", help="the console plugin folder (its setting plugins.dirs); else this application's target/console-plugins")
    t = sub.add_parser("test")
    t.add_argument("pytest_args", nargs="*")
    return p


def main(argv: list[str] | None = None) -> int:
    a = parser().parse_args(argv)
    return {"check": check, "build": build, "pack": pack, "install": install, "install-console": install_console, "install-risk-engines": install_risk_engines, "demo-lake": demo_lake, "test": test}[a.cmd](a)


if __name__ == "__main__":
    sys.exit(main())
