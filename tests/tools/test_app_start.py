# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.

"""Banking starts from its own folder (module model MM03, gate G-A): `tools/app.py install` into a temporary application folder, then
`python tools/drishti.py --app banking start server` with DRISHTI_ENVS naming a temporary settings folder. The server loads Banking's modules from
the application folder and lists Banking's Risk engines from the engine folder list, and nothing under the framework folder or the application folder
is created, changed or touched by the running server (a listing with sizes and times before and after).

Heavy (one JVM; run through the machine's heavy-job slots, one at a time). It needs a built framework at this repository's revision
(DRISHTI_FRAMEWORK), the built packages (target/dmod) and the built Drishti Risk engines (DRISHTI_RISK_HOME); otherwise it skips, saying which."""
import json
import os
import re
import socket
import subprocess
import sys
import time
import urllib.request
from pathlib import Path
from types import SimpleNamespace

import pytest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
import app  # noqa: E402
import framework  # noqa: E402


def _why_not() -> str | None:
    fw = framework.named()
    if fw is None:
        return "DRISHTI_FRAMEWORK is not set: a built framework install"
    if not (fw / "tools" / "drishti.py").is_file() or not (fw / "tools" / "sdkwheel.py").is_file():
        return f"{fw} has no tools/drishti.py and tools/sdkwheel.py (a framework revision with the pinned Drishti API wheel)"
    if not list((fw / "lib").glob("drishti-server-*-exec.jar")):
        return f"{fw / 'lib'} holds no drishti-server jar: build the framework first"
    if not sorted(app.DMODS.glob("*.dmod")):
        return f"no packages in {app.DMODS}: python3 tools/app.py pack"
    if not (os.environ.get("DRISHTI_RISK_HOME") or "").strip():
        return "DRISHTI_RISK_HOME is not set: the built drishti-risk checkout"
    return None


pytestmark = [pytest.mark.module_banking, pytest.mark.skipif(_why_not() is not None, reason=_why_not() or "")]


def listing(*folders: Path):
    """Every file and folder under the folders with size and modification time: what 'nothing was written' compares."""
    out = []
    for f in folders:
        for p in sorted(f.rglob("*")):
            try:
                st = p.stat()
            except OSError:
                continue
            out.append((str(p), st.st_size, st.st_mtime_ns))
    return out


def free_port() -> int:
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def get(url: str, timeout: float = 10.0) -> str:
    with urllib.request.urlopen(url, timeout=timeout) as r:
        return r.read().decode("utf-8", "replace")


def tool_env(envs: Path, fw: Path) -> dict:
    """The caller's environment without any DRISHTI_* of another install; the settings folder is ours."""
    env = {k: v for k, v in os.environ.items() if not k.startswith(("DRISHTI_", "LAKE_"))}
    env.update({"PYTHONDONTWRITEBYTECODE": "1", "DRISHTI_ENVS": str(envs), "DRISHTI_FRAMEWORK": str(fw), "DRISHTI_OFFLINE": "true", "DRISHTI_DEMO_ENABLED": "false"})
    return env


def test_banking_starts_from_its_own_folder_and_loads_its_modules_and_engines(tmp_path):
    fw = framework.root()
    home, envs, data, port = tmp_path / "banking-app", tmp_path / "envs", tmp_path / "data", free_port()
    for d in ("run", "logs", "tmp"):
        (data / d).mkdir(parents=True)
    envs.mkdir()
    (envs / "base.ini").write_text(f"drishti.home={fw}\ndrishti.data.dir={data}\nserver.port={port}\n", encoding="utf-8")
    ns = SimpleNamespace(framework=str(fw), app_home=str(home), envs=str(envs), risk_home=os.environ["DRISHTI_RISK_HOME"], console_plugins=None)
    assert app.install(ns) == 0
    ini = (envs / "banking.ini").read_text(encoding="utf-8")
    assert "drishti.engine-lib.path=" in ini and "drishti.engines.home" not in ini
    assert sorted((home / "modules").glob("*.dmod")) and sorted((home / "engines").glob("*.jar"))
    before = listing(fw, home)                                  # the framework and the application folder, as the server finds them
    env, tool = tool_env(envs, fw), [sys.executable, str(fw / "tools" / "drishti.py"), "--app", "banking"]
    try:
        r = subprocess.run([*tool, "start", "server", "--background", "--port", str(port), "--wait", "420"], env=env, cwd=fw,
                           capture_output=True, text=True, timeout=600)
        assert r.returncode == 0, r.stdout + r.stderr
        deadline = time.monotonic() + 120
        manifests = {}
        while time.monotonic() < deadline and not manifests:
            try:
                manifests = json.loads(get(f"http://127.0.0.1:{port}/public/modules/manifests"))
            except OSError:
                time.sleep(2)
        loaded = {m.get("id") for m in manifests.get("modules", [])}
        assert "banking" in loaded, f"banking is not among the loaded modules: {sorted(loaded)}"
        log = (data / "logs" / "server.log").read_text(encoding="utf-8", errors="replace")
        line = next((ln for ln in log.splitlines() if "engines:" in ln and " in " in ln and str(home / "engines") in ln), "")
        assert line, "the engines line of the server log does not name the application's engine folder: " + log[-2000:]
        assert re.search(r"(\d+) JARs? in " + re.escape(str(fw / "lib" / "engines")) + ", " + re.escape(str(home / "engines")), line)
        assert not re.search(r"engine JAR \S+ is in two engine folders", log)
    finally:
        subprocess.run([*tool, "stop", "server", "--timeout", "60"], env=env, cwd=fw, capture_output=True, text=True, timeout=120)
    after = listing(fw, home)
    assert after == before, "the running server created or changed files under the framework or the application folder: " + \
        str(sorted(set(after) ^ set(before))[:10])
