# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""Where the Drishti framework is, and how this repository's Python reaches the framework code its moved tools import
(tools/packgen/common, tools/loaders/common, module_layout.py, testenv.py, resolved.py, the launch helpers).

The framework is one folder, a checkout or an install, named by DRISHTI_FRAMEWORK (else DRISHTI_HOME, else ../drishti). This repository holds
no copy of that code: `reach()` appends the framework's folders to sys.path (after this repository's own, so nothing of ours is shadowed).
tools/app.py, the root conftest.py and the moved tools' tests call it."""
from __future__ import annotations

import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
#: the framework folders that hold what the moved tools import, relative to the framework root
SHARED = ("tools", "tools/launch", "tools/packgen/common", "tools/loaders/common", "tools/lake")


def root() -> Path:
    """The framework folder: DRISHTI_FRAMEWORK, else DRISHTI_HOME, else the folder an earlier call held (the framework's console conftest drops every
    DRISHTI_* setting of the caller, so a pytest-xdist worker would lose it), else the sibling checkout ../drishti."""
    fw = Path(os.environ.get("DRISHTI_FRAMEWORK") or os.environ.get("DRISHTI_HOME") or os.environ.get("APP_TEST_FRAMEWORK") or ROOT.parent / "drishti").expanduser().resolve()
    os.environ["APP_TEST_FRAMEWORK"] = str(fw)
    return fw


def reach() -> list[str]:
    """Appends the framework's shared folders (those that exist) to sys.path; returns what was added."""
    fw, added = root(), []
    for rel in SHARED:
        p = str(fw / rel)
        if (fw / rel).is_dir() and p not in sys.path:
            sys.path.append(p)
            added.append(p)
    return added
