# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The banking command groups on a PACKAGED install (the owner's stack after the upgrade): the .dmod carries the files module.yaml's `cli:`
declares, `module install` places the package in <home>/modules, and the framework's drishti.py loads them from there
(`var`, `exposure`, `sens`, `frtb`, `simm`, `play`), with no banking source folder anywhere.

Needs DRISHTI_HOME: a framework with lib/drishti-server-<revision>-exec.jar and tools/drishti.py, and Java (no Maven build: the packer is given
stand-in jars, the commands read none). Light: one short JVM for the pack and one for the install."""
from __future__ import annotations

import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

import pytest
import yaml

ROOT = Path(__file__).resolve().parents[1]
MODULE = ROOT / "modules" / "banking"
HOME = Path(os.environ["DRISHTI_HOME"]) if os.environ.get("DRISHTI_HOME") else None
REVISION = next(iter(__import__("re").findall(r"-Drevision=(\S+)", (ROOT / ".mvn" / "maven.config").read_text(encoding="utf-8"))), "")
EXEC = HOME / "lib" / f"drishti-server-{REVISION}-exec.jar" if HOME else None
GROUPS = {"var": "show", "exposure": "show", "sens": "show", "frtb": "show", "simm": "show", "play": "frtb"}

pytestmark = [pytest.mark.module_banking,
              pytest.mark.skipif(EXEC is None or not EXEC.is_file() or not (HOME / "tools" / "drishti.py").is_file() or not shutil.which("java"),
                                 reason="needs DRISHTI_HOME: a framework with its exec jar and tools, and java")]


def declared() -> list[str]:
    return yaml.safe_load((MODULE / "module.yaml").read_text(encoding="utf-8"))["cli"]


def java(*args: str) -> None:
    r = subprocess.run(["java", "-jar", str(EXEC), "module", *args], capture_output=True, text=True, timeout=300, env={**os.environ, "DRISHTI_HOME": str(HOME)})
    assert r.returncode == 0, r.stdout + r.stderr


@pytest.fixture(scope="module")
def install(tmp_path_factory) -> Path:
    """The banking package built from the module folder with stand-in jars, installed into a scratch home's modules folder."""
    work = tmp_path_factory.mktemp("packaged-cli")
    manifest = yaml.safe_load((MODULE / "module.yaml").read_text(encoding="utf-8"))
    args = []
    for name in manifest["java"]["jars"]:
        jar = work / "jars" / name
        jar.parent.mkdir(exist_ok=True)
        with zipfile.ZipFile(jar, "w") as z:
            z.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n")
        args += ["--jar", str(jar)]
    out = work / "dmod"
    out.mkdir()
    java("pack", str(MODULE), "--out", str(out), "--kernel-jar", str(EXEC), *args)
    modules = work / "home" / "modules"
    java("install", str(out), "--into", str(modules), "--only", "banking")
    return modules


def test_the_package_carries_every_declared_command_file_and_no_tools(install):
    with zipfile.ZipFile(next(install.glob("banking-*.dmod"))) as z:
        names = set(z.namelist())
    assert declared() and set(declared()) <= names, sorted(set(declared()) - names)
    assert not any(n.startswith("tools/") for n in names), "tools/ (generators and tests) is never packed"


@pytest.mark.parametrize("group", sorted(GROUPS))
def test_drishti_py_has_the_group_on_a_packaged_install(install, group):
    env = {**os.environ, "DRISHTI_MODULES_HOME": str(install), "DRISHTI_HOME": str(HOME)}
    r = subprocess.run([sys.executable, str(HOME / "tools" / "drishti.py"), group, "--help"], capture_output=True, text=True, timeout=120, env=env)
    assert r.returncode == 0, r.stdout + r.stderr
    assert group in r.stdout


def test_without_the_install_the_groups_are_not_there(tmp_path):
    """The check bites: an empty modules folder has no `var` (the framework names no module)."""
    env = {**os.environ, "DRISHTI_MODULES_HOME": str(tmp_path), "DRISHTI_HOME": str(HOME)}
    r = subprocess.run([sys.executable, str(HOME / "tools" / "drishti.py"), "var", "--help"], capture_output=True, text=True, timeout=120, env=env)
    assert r.returncode != 0
