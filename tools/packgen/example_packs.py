# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""How the retired example packs' generators (climate, liquidity, oprisk, retail: tools/packgen/<name>/make.py) reach the framework's pack builder.

`setup()` puts this repository's generator folders first on sys.path, appends the framework's shared folders (tools/framework.py: packgen/common holds
packbuild.py, walks.py, packsamples.py; the framework is DRISHTI_FRAMEWORK, else DRISHTI_HOME) and names this repository as the one the builder writes to
(DRISHTI_GENERATORS_ROOT: examples/packs, and the about.yaml beside each generator)."""
from __future__ import annotations

import os
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]


def setup() -> None:
    """Called by each make.py before it imports packbuild."""
    for p in (HERE / "banking", ROOT / "tools"):
        if str(p) not in sys.path:
            sys.path.insert(0, str(p))
    import framework
    framework.root()                                  # unset: a clear stop, never a guess at a sibling checkout
    framework.reach()
    os.environ.setdefault("DRISHTI_GENERATORS_ROOT", str(ROOT))
