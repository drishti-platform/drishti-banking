# Project Drishti · Any data. Any domain. One grammar.
#
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
# All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL.
#
# This file is the confidential and proprietary property of Ashutosh Sinha.
# Unauthorised copying, use, modification, distribution or disclosure of this
# file, via any medium, is strictly prohibited except with the express prior
# written permission of the copyright holder.
#
# See the LICENSE file in the root of this repository for the full terms.

"""The banking module's tool tests: they run with the framework's own tool test set-up (its tools/conftest.py: the resolver's cache folder) and the
framework's tool folders on the path (clitable, lake/, and the like), as the tests of the framework's tools/ do. The framework is the one named by
DRISHTI_FRAMEWORK (tools/framework.py)."""
import importlib.util
import sys
from pathlib import Path

APP = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(APP / "tools"))
import framework  # noqa: E402

framework.reach()
_conftest = framework.root() / "tools" / "conftest.py"
if _conftest.is_file():
    _spec = importlib.util.spec_from_file_location("drishti_tools_conftest", _conftest)
    _tools = importlib.util.module_from_spec(_spec)
    _spec.loader.exec_module(_tools)
    globals().update({k: v for k, v in vars(_tools).items() if not k.startswith("__")})   # its fixtures and hooks
