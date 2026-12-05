# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""pytest at the repository root: the framework's shared tool folders are reachable (tools/framework.py: DRISHTI_FRAMEWORK)."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "tools"))
import framework  # noqa: E402

framework.reach()
