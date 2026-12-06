# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""modules/banking/tests/banking.acceptance.yaml names the tests that prove the golden figures: every one is a test class of this repository's tests/it."""
from __future__ import annotations

from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[1]
IT = ROOT / "tests" / "it" / "src" / "test" / "java"


def test_every_acceptance_test_is_in_tests_it():
    names = yaml.safe_load((ROOT / "modules" / "banking" / "tests" / "banking.acceptance.yaml").read_text(encoding="utf-8"))["acceptance"]["tests"]
    have = {p.stem for p in IT.rglob("*Test.java")}
    assert names and not [n for n in names if n not in have], f"not in tests/it: {[n for n in names if n not in have]}"
