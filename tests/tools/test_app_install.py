# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.

"""`tools/app.py install` writes the application's own folder and <settings folder>/banking.ini, and nothing of the framework (module model MM04).

The framework is a stand-in folder made read-only: its tools folder holds the framework's settings reader and layering (linked from the real
framework named by DRISHTI_FRAMEWORK), its modules/ and lib/engines/ exist and may not change. The Java packer is replaced by a function that
writes the package files into the folder it is given, so no JVM starts."""
import os
import re
import shutil
import stat
import sys
from pathlib import Path
from types import SimpleNamespace

import pytest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
import app  # noqa: E402
import framework  # noqa: E402

REAL = framework.root()
EXTRA = "tools/distmerge.py"

def _needs(real) -> tuple[str, ...]:
    """The framework files the install reads: the pinned Drishti API wheel (tools/sdkwheel.py, its pin and the wheel the pin names), and tools/distmerge.py."""
    pin = real / "lib" / "api-wheel.pin" if real else None
    version = re.search(r"^version=(\S+)", pin.read_text(encoding="utf-8"), re.M) if pin and pin.is_file() else None
    wheel = f"lib/wheels/drishti_client-{version.group(1)}-py3-none-any.whl" if version else "lib/wheels/drishti_client-(no pin)"
    return ("tools/sdkwheel.py", "tools/wheelpin.py", "lib/api-wheel.pin", wheel, EXTRA)

NEEDS = _needs(REAL)
pytestmark = pytest.mark.skipif(not all((REAL / n).is_file() for n in NEEDS), reason="needs a framework revision with tools/sdkwheel.py and its pinned wheel in lib/wheels")


def snapshot(folder: Path):
    return sorted((str(p.relative_to(folder)), p.stat().st_mtime_ns, p.stat().st_size) for p in folder.rglob("*"))


@pytest.fixture
def setup(tmp_path, monkeypatch):
    fw = tmp_path / "framework"
    for n in NEEDS:
        (fw / n).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(REAL / n, fw / n)
    (fw / "modules").mkdir()
    (fw / "lib" / "engines").mkdir(parents=True)
    (fw / "modules" / "market_data-1.dmod").write_bytes(b"x")
    envs = tmp_path / "envs"
    envs.mkdir()
    (envs / "base.ini").write_text("drishti.data.dir=/d\n", encoding="utf-8")
    (envs / "secrets.ini").write_text("[db.store]\npassword=s\n", encoding="utf-8")
    risk = tmp_path / "risk"
    for folder, name in app.RISK_ENGINES:
        jar = risk / "java" / folder / "target" / f"{name}-{app.risk_pin()}.jar"
        jar.parent.mkdir(parents=True)
        jar.write_bytes(b"jar")
    dmods = tmp_path / "dmod"
    dmods.mkdir()
    (dmods / "banking-1.dmod").write_bytes(b"d")
    monkeypatch.setattr(app, "DMODS", dmods)
    monkeypatch.setattr(app, "module_cli", lambda home, *args: (_install_into(Path(args[args.index("--into") + 1]), dmods), 0)[1])
    monkeypatch.setattr(app, "ROOT", ROOT)
    monkeypatch.setenv("DRISHTI_FRAMEWORK", str(fw))
    monkeypatch.delenv("DRISHTI_ENVS", raising=False)
    for p in [fw, *fw.rglob("*")]:                       # the framework is read only: any write into it fails
        p.chmod(p.stat().st_mode & ~(stat.S_IWUSR | stat.S_IWGRP | stat.S_IWOTH))
    yield SimpleNamespace(fw=fw, envs=envs, risk=risk, tmp=tmp_path)
    for p in [fw, *fw.rglob("*")]:
        p.chmod(p.stat().st_mode | stat.S_IWUSR)


def _install_into(modules: Path, dmods: Path):
    modules.mkdir(parents=True, exist_ok=True)
    for f in dmods.glob("*.dmod"):
        shutil.copy2(f, modules / f.name)
    (modules / "first-party.yaml").write_text("first-party: []\n", encoding="utf-8")


def args(s, home, **more):
    return SimpleNamespace(framework=str(s.fw), app_home=str(home), envs=str(s.envs), risk_home=str(s.risk), console_plugins=None, **more)


@pytest.mark.skipif(os.geteuid() == 0 if hasattr(os, "geteuid") else False, reason="root ignores read-only folders")
def test_install_writes_only_the_application_folder_and_its_ini(setup):
    home = setup.tmp / "banking-app"
    before_fw, before_envs = snapshot(setup.fw), {f.name: f.read_bytes() for f in setup.envs.iterdir()}
    assert app.install(args(setup, home)) == 0
    assert snapshot(setup.fw) == before_fw                                             # nothing of the framework changed
    assert {f.name: f.read_bytes() for f in setup.envs.iterdir() if f.name != "banking.ini"} == before_envs   # base.ini and secrets.ini untouched
    assert (home / "modules" / "banking-1.dmod").is_file() and (home / "modules" / "first-party.yaml").is_file()
    assert sorted(p.name for p in (home / "engines").glob("*.jar")) == sorted(f"{n}-{app.risk_pin()}.jar" for _, n in app.RISK_ENGINES)
    assert (home / "distribution" / "drishti.banking.yaml").is_file() and (home / "console-plugins" / "banking").is_dir()
    import yaml
    merged = yaml.safe_load((home / "distribution" / "drishti.banking.yaml").read_text(encoding="utf-8"))     # merged, not copied: the application's modules and lenses all stay
    shipped = yaml.safe_load((ROOT / "distribution" / "drishti.banking.yaml").read_text(encoding="utf-8"))
    assert [m["id"] for m in merged["modules"]] == [m["id"] for m in shipped["modules"]] and merged["lenses"] == shipped["lenses"]
    keys = app.layers(setup.fw).read(setup.envs / "banking.ini")
    assert keys == {"drishti.distribution": str(home / "distribution" / "drishti.banking.yaml"),
                    "drishti.modules.home": f"{setup.fw / 'modules'},{home / 'modules'}",
                    "drishti.engine-lib.path": f"{setup.fw / 'lib' / 'engines'},{home / 'engines'}"}
    # the framework's own tools read base.ini + banking.ini + secrets.ini, banking's keys last of the first two
    assert [f.name for f in app.layers(setup.fw).layered("banking", envs=setup.envs)] == ["base.ini", "banking.ini", "secrets.ini"]


def test_install_refuses_the_wrong_folders_in_words(setup, capsys):
    for bad, words in ((setup.fw / "banking", "framework folder"), (ROOT / "modules" / "x", "inside this repository"), (Path("rel/dir"), "absolute")):
        with pytest.raises(SystemExit) as e:
            app.install(args(setup, bad))
        assert words in str(e.value)
    with pytest.raises(SystemExit) as e:
        app.install(SimpleNamespace(framework=str(setup.fw), app_home=None, envs=str(setup.envs), risk_home=None, console_plugins=None))
    assert "--app-home" in str(e.value)
    assert not (setup.envs / "banking.ini").exists()                                   # a refused install wrote no settings


def test_an_offline_build_may_still_read_the_sdk_folder(tmp_path):
    """The SDK's Maven repository is a folder of this machine: ``-o`` alone refuses it when the named Maven folder has not seen it yet."""
    a = SimpleNamespace(maven_repo=str(tmp_path / "m2"), tail=None, offline=True)
    assert app.maven_args(a, tmp_path)[-2:] == ["-o", "-Daether.offline.protocols=file"]
    a.offline = False
    assert not [x for x in app.maven_args(a, tmp_path) if x == "-o" or x.startswith("-Daether")]
