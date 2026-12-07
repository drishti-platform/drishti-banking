# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The banking console tests run against an installed framework (DRISHTI_FRAMEWORK: a checkout or an install), not a copy of its conftest.

This file runs the framework's ``drishti-console/tests/conftest.py`` as its own (same fixtures, same hooks, same scrub of the caller's
DRISHTI_* settings), so ``CONSOLE`` is the framework's console and ``from conftest import ...`` in every test here finds the framework's
helpers. Two folders are named for the tests: ``FW`` (the framework) and ``APP`` (this repository). The format-1 bridge: the plugin root
``console-plugin/`` of this repository (or the install's folder, when ``DRISHTI_CONSOLE__PLUGINS__DIRS`` names one) is given to the
console as ``plugins.dirs``, so ``plugins.banking`` resolves and every console a test starts loads it (the setting is inherited)."""
from __future__ import annotations

import os
import sys
from pathlib import Path

APP = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(APP / "tools"))
import framework  # noqa: E402

FW = framework.root()
_FWT = FW / "drishti-console" / "tests"
if not (_FWT / "conftest.py").is_file():
    raise SystemExit(f"the framework's console tests are not at {_FWT}. Fix: set DRISHTI_FRAMEWORK to a framework checkout (or install) that holds drishti-console/tests")
sys.path.append(str(_FWT))
sys.path.append(str(FW / "drishti-console"))
framework.reach()

_ns = globals()
_ns["__file__"] = str(_FWT / "conftest.py")                  # the framework's own paths (CONSOLE, FIXTURES, the tools folder) follow from it
exec(compile((_FWT / "conftest.py").read_text(encoding="utf-8"), str(_FWT / "conftest.py"), "exec"), _ns)
_ns["__file__"] = str(APP / "tests" / "console" / "conftest.py")

# the bridge: after the framework's scrub (which drops the caller's DRISHTI_*), before any console starts (children inherit it)
# the install's folder (tools/app.py install places the console part there, with the domain Elements library under its static/elements) when it
# has the part, else this repository's source folder (which has no Elements library: its pages that load it do not draw)
# the install's folder: <application folder>/console-plugins (tools/app.py install; the run names it with APP_TEST_APP_HOME, a name the framework's
# scrub of DRISHTI_* leaves alone), else the framework's own console/plugins (an older install)
_APP_HOME = os.environ.get("APP_TEST_APP_HOME", "").strip()
_INSTALLED = Path(_APP_HOME).expanduser() / "console-plugins" if _APP_HOME else FW / "console" / "plugins"
PLUGIN_ROOT = os.environ.get("DRISHTI_CONSOLE__PLUGINS__DIRS") or str(_INSTALLED if (_INSTALLED / "banking" / "plugin.yaml").is_file() else APP / "console-plugin")
os.environ["DRISHTI_CONSOLE__PLUGINS__DIRS"] = PLUGIN_ROOT
from core import modules as _modules  # noqa: E402

_modules.configure(PLUGIN_ROOT)

# the banking data: the framework's shared lake holds its stock datasets only, so the tests that read trades, market risk or counterparty risk
# read the lake of the two data roots (tools/itlake.py: the framework's stock test data, then this application's testdata/), built once by the
# framework's own lake build and kept in its lake cache; the framework's ``var_stack.shared_cache_folder`` is pointed at it
import itlake  # noqa: E402
import var_stack  # noqa: E402

_modules_home = Path(os.environ.get("APP_TEST_MODULES") or FW / "modules")
os.environ["APP_TEST_MODULES"] = str(_modules_home)
_key, _td, _ini = itlake.prepare(FW, _modules_home)
var_stack.SHARED_EXTRA = (*var_stack.SHARED_EXTRA, "--testdata", str(_td), "--settings", str(_ini))

# the readiness of the derived trade pages: the server builds the trade-pages connector (derived, 60 s refresh) by itself after its start, and a page
# asked before it is built answers DRS-1001 "no source holds portfolio-trades/..". A stack is ready for these tests when a portfolio's trade page
# answers (a deadline, never a pause: polling the server's own answer), so no test meets the half-built connector under load
_framework_lake_ready = var_stack.lake_ready


def _lake_and_trade_pages_ready(server: str, mnemonic: str = "CRV", seconds: float = 180) -> None:
    import time
    import urllib.error
    import urllib.parse
    import urllib.request

    _framework_lake_ready(server, mnemonic, seconds)
    deadline = time.monotonic() + 600
    while True:
        try:
            with urllib.request.urlopen(server + "/api/v1/search?q=" + urllib.parse.quote("TRD BOOK-RATES-2"), timeout=120) as r:
                if r.status == 200:
                    return
        except urllib.error.HTTPError as e:
            if e.code in (401, 403):
                return                                   # sign-in on: the server answers, which is all an anonymous caller can see
        except (urllib.error.URLError, OSError):
            pass
        if time.monotonic() > deadline:
            __import__("pytest").fail("the server did not build the trade pages (trade-pages connector) within 600 s")
        time.sleep(1)   # wait-ok: polling the server's own answer (the derived connector's first build), a deadline not a pause


var_stack.lake_ready = _lake_and_trade_pages_ready

# the servers the tests start: this application's own settings file (the distribution named by path, its two modules switched on) goes to every
# JVM through the framework's launch helper (-Ddrishti.settings.file), so the framework's folders are written nowhere
import java_launch  # noqa: E402

_server_ini = itlake.server_ini(_ini.parent)
# the keys the file sets go with it: a launch root it names (drishti.modules.home) is then not added again as a -D that would beat it
java_launch._mod.set_settings(str(_server_ini), dict(line.split("=", 1) for line in _server_ini.read_text(encoding="utf-8").splitlines() if "=" in line))

# the application whose lane servers the framework's profiles start: banking (its system baskets seed, the VaR window of the var-all profile)
import lane_profile  # noqa: E402

lane_profile.LANE_MODULE = "banking"
lane_profile.WINDOW_ENV = "DRISHTI_MODULE_BANKING_VAR_WINDOW"
lane_profile.BASKETS_ENV = "DRISHTI_MODULE_BANKING_VAR_SYSTEM_BASKETS_SEED"
lane_profile.SAME_AS_PROFILE = {*lane_profile.SAME_AS_PROFILE, lane_profile.BASKETS_ENV}

# the stand-in server's answers (the framework's server_answers): this application's recorded installation answer first (tests/console/answers/
# bootstrap-<name>.json: the framework's stock modules with banking and trading-systems installed, the answer a server with this application gives
# for GET /api/v1/console/bootstrap), then the framework's own; and the console parts the stand-in lists as shipped include this application's two
# modules (their folders: module.yaml, console/, elements/, docs/), as the server's module list gives them
import functools  # noqa: E402

import server_answers  # noqa: E402

_APP_ANSWERS = APP / "tests" / "console" / "answers"
_framework_recorded = server_answers._recorded


@functools.lru_cache(maxsize=8)
def _recorded(name: str) -> str:
    own = _APP_ANSWERS / f"bootstrap-{name}.json"
    return own.read_text(encoding="utf-8") if own.is_file() else _framework_recorded(name)


server_answers._recorded = _recorded
_framework_shipped = server_answers._shipped


@functools.lru_cache(maxsize=1)
def _shipped() -> dict:
    import yaml

    out = dict(_framework_shipped())
    for mid in ("banking", "trading-systems"):
        folder = APP / "modules" / mid
        manifest = yaml.safe_load((folder / "module.yaml").read_text(encoding="utf-8")) or {}
        if (folder / "console" / "plugin.yaml").is_file():
            out[mid] = (folder, str(manifest.get("version") or "0"), str(manifest.get("title") or mid))
    return out


server_answers._shipped = _shipped

# where the packs, kinds and modules are, for the framework's Python tools (tools/resolved.py asks the Java resolver for a checkout: a folder with
# modules/<id>/ and config/). The framework's installed folder holds the application's modules as packages only, so the resolver is given a
# checkout made of both: the framework's own module folders and this application's, and the framework's config (the install placed the
# application's site files in it)
import resolved  # noqa: E402


def _resolve_root() -> Path:
    root = APP / "target" / "resolve-root"
    modules = root / "modules"
    modules.mkdir(parents=True, exist_ok=True)
    links = {p.name: p for p in (FW / "modules").iterdir() if p.is_dir()}
    links.update({mid: APP / "modules" / mid for mid in ("banking", "trading-systems")})
    for name, target in links.items():
        link = modules / name
        if not (link.is_symlink() and link.resolve() == target.resolve()):
            try:                                       # pytest-xdist workers make it together: one wins, the others find it made
                if link.is_symlink() or link.exists():
                    link.unlink()
                link.symlink_to(target, target_is_directory=True)
            except (FileExistsError, FileNotFoundError):
                pass
    for name in ("config", "data", "docs"):
        link = root / name
        if (FW / name).exists() and not link.is_symlink():
            try:
                link.symlink_to(FW / name, target_is_directory=True)
            except FileExistsError:
                pass
    return root


_repository = resolved.repository


def _repository_of_both(root=None, connectors=None):
    return _repository(root or _resolve_root(), connectors)


resolved.repository = _repository_of_both

# the pack Sutras the framework's render-parity test lists come from the checkout built above (modules linked from the framework and this
# application), so their paths are relative to it, not to the framework's own folder
import pack_views as _pack_views  # noqa: E402

_pack_views.ROOT = _resolve_root()



# ---- the Banking console: every console a test of this application starts hosts this application's two console parts (banking and
# trading-systems), as the console of a server with both modules installed does. ``create_app`` is wrapped here (the framework's own ``client``
# fixture, and the tests that make an app of their own, call it); a module that the server's answer does not list is still hidden by the console
# (core/menus.py hosted_shown), so a test of a distribution without banking sees none of it.
import core.app as _core_app  # noqa: E402
import pytest  # noqa: E402

_framework_create_app = _core_app.create_app


def _create_app_with_modules(*args, **kwargs):
    from banking_host import host_shipped
    app = _framework_create_app(*args, **kwargs)
    host_shipped(app)
    return app


_core_app.create_app = _create_app_with_modules
create_app = _create_app_with_modules                       # the name the framework's conftest (this namespace) calls


@pytest.fixture
def bclient(client):
    """The console with this application's parts hosted: every console here is that (the wrapper above); kept as the name tests of banking ask for."""
    return client
