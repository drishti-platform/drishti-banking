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
PLUGIN_ROOT = os.environ.get("DRISHTI_CONSOLE__PLUGINS__DIRS") or str(APP / "console-plugin")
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

# the application whose lane servers the framework's profiles start: banking (its system baskets seed, the VaR window of the var-all profile)
import lane_profile  # noqa: E402

lane_profile.LANE_MODULE = "banking"
lane_profile.WINDOW_ENV = "DRISHTI_MODULE_BANKING_VAR_WINDOW"
lane_profile.BASKETS_ENV = "DRISHTI_MODULE_BANKING_VAR_SYSTEM_BASKETS_SEED"
lane_profile.SAME_AS_PROFILE = {*lane_profile.SAME_AS_PROFILE, lane_profile.BASKETS_ENV}
