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
os.environ.setdefault("APP_TEST_LANE_AS_OF", "2026-09-30")    # the lane's business date: the last test trade date (the VaR golden test's day), before the framework's lane profile is read
os.environ.setdefault("APP_TEST_SERVED_MODULES", "banking,trading_systems,market_data,reference_data")   # the modules of this application's distribution: the framework's pack views bind only their packs
# the lane's cast (rita, hana, ...) is seeded with the packs of the modules the models read: the trade, trade-valuation, market-risk and counterparty-risk kinds, the source systems' packs and GLEIF
os.environ.setdefault("APP_TEST_LANE_PACKS", "trading,market-risk,counterparty-risk,gleif,calypso,endur,ici,murex,swapone,wss")
os.environ.setdefault("APP_TEST_LANE_OWN_TRADES", "1")        # the lane serves the lake's banking trades (kind trade), not the framework fixture's neutral ones

_ns = globals()
_ns["__file__"] = str(_FWT / "conftest.py")                  # the framework's own paths (CONSOLE, FIXTURES, the tools folder) follow from it
exec(compile((_FWT / "conftest.py").read_text(encoding="utf-8"), str(_FWT / "conftest.py"), "exec"), _ns)
_ns["__file__"] = str(APP / "tests" / "console" / "conftest.py")
# two framework folders hold a module named engines_home: tools/engines_home.py (home(): the engines checkout's folders) and drishti-console/tests/engines_home.py
# (put_on_path(), which test_transform_editor, test_help_developer and test_rupaka_notebook call). Pytest and the framework's conftest put several folders first,
# so which one `import engines_home` finds depends on the order of the run; the console tests need their own, so it is the one loaded here, by path, under that name
import importlib.util as _ilu  # noqa: E402

_eh_spec = _ilu.spec_from_file_location("engines_home", _FWT / "engines_home.py")
if _eh_spec is not None and (_FWT / "engines_home.py").is_file():
    _eh = _ilu.module_from_spec(_eh_spec)
    sys.modules["engines_home"] = _eh
    _eh_spec.loader.exec_module(_eh)
#: the version of the Elements library the framework console serves (vendor/drishti-elements/<version>/ of the framework, served at /static/vendor/drishti-elements/<version>/): the tests that name its files follow it
ELEMENTS = sorted(p.name for p in (FW / "vendor" / "drishti-elements").iterdir() if p.is_dir())[-1]

# the bridge: after the framework's scrub (which drops the caller's DRISHTI_*), before any console starts (children inherit it)
# the install's folder (tools/app.py install places the console part there, with the domain Elements library under its static/elements) when it
# has the part, else this repository's source folder (which has no Elements library: its pages that load it do not draw)
# the install's folder: <application folder>/console-plugins (tools/app.py install; the run names it with APP_TEST_APP_HOME, a name the framework's
# scrub of DRISHTI_* leaves alone), else the framework's own console/plugins (an older install)
_APP_HOME = os.environ.get("APP_TEST_APP_HOME", "").strip()
_INSTALLED = Path(_APP_HOME).expanduser() / "console-plugins" if _APP_HOME else FW / "console" / "plugins"
_BANKING_PLUGINS = _INSTALLED if (_INSTALLED / "banking" / "plugin.yaml").is_file() else APP / "console-plugin"
PLUGIN_ROOT = os.environ.get("DRISHTI_CONSOLE__PLUGINS__DIRS") or str(_BANKING_PLUGINS)
_RUPAKA_PLUGINS = Path(PLUGIN_ROOT)
if os.environ.get("APP_TEST_RUPAKA") and (_RUPAKA_PLUGINS / "rupaka" / "plugin.yaml").is_file() and not (_RUPAKA_PLUGINS / "banking").exists():
    # the framework's conftest named a folder holding only the rupaka console part (APP_TEST_RUPAKA: BI is rupaka's, banking's BI pages need it): banking's part joins it, in one folder of links
    _BOTH = _RUPAKA_PLUGINS.parent / "plugins-banking-rupaka"
    _BOTH.mkdir(exist_ok=True)
    for _name, _target in (("banking", _BANKING_PLUGINS / "banking"), ("rupaka", (_RUPAKA_PLUGINS / "rupaka").resolve())):
        if not (_BOTH / _name).exists():
            (_BOTH / _name).symlink_to(_target, target_is_directory=True)
    PLUGIN_ROOT = str(_BOTH)
os.environ["DRISHTI_CONSOLE__PLUGINS__DIRS"] = PLUGIN_ROOT
from core import modules as _modules  # noqa: E402

_modules.configure(PLUGIN_ROOT)

# the banking data: the framework's shared lake holds its stock datasets only, so the tests that read trades, market risk or counterparty risk
# read the lake of the two data roots (tools/itlake.py: the framework's stock test data, then this application's testdata/), built once by the
# framework's own lake build and kept in its lake cache; the framework's ``var_stack.shared_cache_folder`` is pointed at it
import itlake  # noqa: E402
import var_stack  # noqa: E402

#: the quick file checks (-m static: tools/gates.yaml static-tests) start no server and need no lake or packaged module: APP_TEST_STATIC_ONLY=1 skips the lake preparation (and
#: collection refuses any test that is not static), so a bare checkout runs them (test-kit review 2026-12-15: its conftest demanded a banking package at import)
STATIC_ONLY = os.environ.get("APP_TEST_STATIC_ONLY") == "1"
if not STATIC_ONLY:
    _modules_home = Path(os.environ.get("APP_TEST_MODULES") or FW / "modules")
    os.environ["APP_TEST_MODULES"] = str(_modules_home)
    _key, _td, _ini = itlake.prepare(FW, _modules_home)
    var_stack.SHARED_EXTRA = (*var_stack.SHARED_EXTRA, "--testdata", str(_td), "--settings", str(_ini))

    # the servers the tests start: this application's own settings file (the distribution named by path, its two modules switched on) goes to every
    # JVM through the framework's launch helper (-Ddrishti.settings.file), so the framework's folders are written nowhere
    import java_launch  # noqa: E402

    _server_ini = itlake.server_ini(_ini.parent)
    # the keys the file sets go with it: a launch root it names (drishti.modules.home) is then not added again as a -D that would beat it
    java_launch._mod.set_settings(str(_server_ini), dict(line.split("=", 1) for line in _server_ini.read_text(encoding="utf-8").splitlines() if "=" in line))



import pytest as _pt  # noqa: E402


@_pt.hookimpl(trylast=True)         # after -m has deselected: what is left must all be static
def pytest_collection_modifyitems(config, items):
    if STATIC_ONLY:
        bad = [i.nodeid for i in items if i.get_closest_marker("static") is None]
        if bad:
            raise _pt.UsageError(f"APP_TEST_STATIC_ONLY=1 runs only tests marked static; {len(bad)} are not, e.g. {bad[0]}: select them with -m static")


# the application whose lane servers the framework's profiles start: banking (its system baskets seed, the VaR window of the var-all profile)
import lane_profile  # noqa: E402

lane_profile.LANE_MODULE = "banking"

# the lane's masked reader (role risk-reader, user ana): the banking trading-risk tables' row rules name risk, analyst and admin; the analyst
# has the raw power and cannot be redefined, so the lane's server reads a copy of those rules that names risk-reader too, from the override
# folder at the module's own path (the framework's lane profile no longer carries banking rules; it prepares the server's folder, this adds to it)
_MASKED_READER_RULES = ("role: [risk, analyst, admin", "role: [risk, analyst, risk-reader, admin")
_prepare_lane = lane_profile.prepare


def _prepare_lane_with_masked_reader(work, lake=None):
    _prepare_lane(work, lake)
    over = Path(work) / "overrides" / "banking" / "tables" / "banking"
    over.mkdir(parents=True, exist_ok=True)
    for f in sorted((APP / "modules" / "banking" / "tables" / "banking").glob("trading_risk_*.table.yaml")):
        text = f.read_text(encoding="utf-8")
        assert _MASKED_READER_RULES[0] in text, f"the shipped row rules of {f.name} changed: update tests/console/conftest.py"
        (over / f.name).write_text(text.replace(*_MASKED_READER_RULES), encoding="utf-8")


lane_profile.prepare = _prepare_lane_with_masked_reader

# VaR is closed by default from Banking 1.6.0: with sign-in on, a role that has no drishti.var.access entry sees no node. The test servers (the lane's
# and a file's own) are a demo start, so their roles see every node, as VAR_GUIDE.md gives it for a demo (drishti.module.banking.var.access-default =
# all, read from this variable); a file that names the variable itself keeps its own value
import wb_live  # noqa: E402

_launch_server = wb_live._launch_server


def _launch_server_var_open(work, port, extra_env, heap, own_session=False, args=()):
    return _launch_server(work, port, {"DRISHTI_VAR_UNLISTED_ROLES": "all", **extra_env}, heap, own_session=own_session, args=args)


wb_live._launch_server = _launch_server_var_open
lane_profile.WINDOW_ENV = "DRISHTI_MODULE_BANKING_VAR_WINDOW"
lane_profile.BASKETS_ENV = "DRISHTI_MODULE_BANKING_VAR_SYSTEM_BASKETS_SEED"
lane_profile.SAME_AS_PROFILE = {*lane_profile.SAME_AS_PROFILE, lane_profile.BASKETS_ENV}

# the stand-in server's answers (the framework's server_answers): this application's recorded installation answer first (tests/console/answers/
# bootstrap-<name>.json: the framework's stock modules with banking and trading_systems installed, the answer a server with this application gives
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


def _follow(app, about: dict) -> bool:
    """The framework's ``server_answers.follow``, asking THIS repository's recordings too: the framework keeps no recording of the risk or banking
    distribution (they are this application's), so its own is_file() check on the framework's folder fell back to the full product."""
    eds = app.state.editions
    name = str(((about or {}).get("edition") or {}).get("name") or "")
    short = name[len("drishti."):] if name.startswith("drishti.") else "all"
    changed = eds.learn(about)
    have = (_APP_ANSWERS / f"bootstrap-{short}.json").is_file() or (server_answers.ANSWERS / f"bootstrap-{short}.json").is_file()
    doc = server_answers.bootstrap(short if have else "all", (about or {}).get("lenses") or [])
    return eds.follow(doc) or changed


server_answers.follow = _follow
_framework_shipped = server_answers._shipped


@functools.lru_cache(maxsize=1)
def _shipped() -> dict:
    import yaml

    out = dict(_framework_shipped())
    for mid in ("banking", "trading_systems"):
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
    links.update({mid: APP / "modules" / mid for mid in ("banking", "trading_systems")})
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

# The server these tests start runs this application's distribution (APP_TEST_SERVED_MODULES above), so only the packs of those modules are bound
# by its preview (the packs of external_data and news_and_events need blocks of modules that server does not load), and a source-system pack
# (calypso, murex, endur, ...) draws on the trade samples of the trading pack of its module, the row of its own system and product.
_framework_sample = _pack_views.sample


def _sample_with_trading_rows(pack, sutra, kind, text):
    import json
    import re
    got = _framework_sample(pack, sutra, kind, text)
    if got is not None or pack == "examples":
        return got
    rows = _pack_views.pack_dir("trading") / "samples" / f"{kind}.jsonl"
    if not rows.is_file():
        return None
    system = re.search(r"SOURCE_SYSTEM == '([^']+)'", text)
    product = re.search(r"PRODUCT_TYPE == '([^']+)'", text)
    if not system:
        return None
    for line in rows.read_text(encoding="utf-8").splitlines():
        if line.strip():
            row = json.loads(line)
            if row.get("SOURCE_SYSTEM") == system.group(1) and (not product or row.get("PRODUCT_TYPE") == product.group(1)):
                return str(row.get("TRADE_ID") or "SAMPLE"), row
    return None


@functools.lru_cache(maxsize=1)
def _drawable():
    out = []
    for pack, f in _pack_views.pack_sutras():
        text = f.read_text(encoding="utf-8")
        if pack == "examples":
            ok = f.with_name(f.name.replace(".sutra.yaml", ".json")).exists()
        else:
            ok = _sample_with_trading_rows(pack, f, _pack_views._kind(text), text) is not None
        if ok:
            out.append(str(f.relative_to(_pack_views.ROOT)))
    return tuple(out)


_pack_views.sample = _sample_with_trading_rows
_pack_views.drawable = _drawable



# ---- the Banking console: every console a test of this application starts hosts this application's two console parts (banking and
# trading_systems), as the console of a server with both modules installed does. ``create_app`` is wrapped here (the framework's own ``client``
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


# The stand-in server lists the packs of the framework's examples as the ones switched on; a real server lists every pack that is on, and a Help page
# that names its pack (module help file ``pack:``) follows that switch. This application's packs are on in the server of these tests.
import core.packs as _core_packs  # noqa: E402

_framework_decisions = _core_packs.Packs.decisions
APP_PACKS = ("trading", "market-risk", "counterparty-risk", "calypso", "endur", "ici", "murex", "swapone", "wss")


async def _decisions_with_app_packs(self, backend, ident=None):
    out = await _framework_decisions(self, backend, ident)
    if isinstance(out.get("enabled-packs"), list):
        out["enabled-packs"] = out["enabled-packs"] + [p for p in APP_PACKS if p not in out["enabled-packs"]]
    return out


_core_packs.Packs.decisions = _decisions_with_app_packs


# The stand-in server answers GET /distributions (Admin -> White label) with the framework's three distributions; the server lists the distribution files beside the one
# its start names too (an application's own: drishti.risk, drishti.banking), so the answer here is the five recordings' distributions.
_framework_admin = FakeBackend.admin  # noqa: F821 - defined by the framework's conftest, executed into this namespace above


async def _admin_with_app_distributions(self, method, path, ident, body=None, **params):
    if path == "/distributions" and method == "GET":
        rows = []
        for name in ("all", "risk", "banking", "finance", "public-sector"):
            d = dict(server_answers.bootstrap(name)["distribution"])
            rows.append({**d, "start": name, "running": d["id"] == "drishti.all"})
        return {"distributions": rows, "problems": []}
    return await _framework_admin(self, method, path, ident, body, **params)


FakeBackend.admin = _admin_with_app_distributions  # noqa: F821


@pytest.fixture
def bclient(client):
    """The console with this application's parts hosted: every console here is that (the wrapper above); kept as the name tests of banking ask for."""
    return client
