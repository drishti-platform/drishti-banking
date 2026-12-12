# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The pin, without a JVM: one exact framework revision in .mvn/maven.config, one exact Drishti Risk version in pom.xml, the poms re-parented, and
no relative path to a framework checkout left in any pom."""
from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
# tests/it/pom.xml is package P5's (the goldens' harness, re-pointed there)
POMS = [p for p in ROOT.rglob("pom.xml") if "target" not in p.parts and "it" not in p.relative_to(ROOT).parts[:2][1:]]


def test_every_pom_parses():
    import xml.etree.ElementTree as ET
    for p in POMS:
        ET.parse(p)


def test_the_framework_revision_is_one_exact_value():
    assert re.fullmatch(r"-Drevision=\d+(\.\d+)+\.\w+", (ROOT / ".mvn" / "maven.config").read_text(encoding="utf-8").strip())


def test_the_parent_version_is_the_revision_of_maven_config():
    rev = (ROOT / ".mvn" / "maven.config").read_text(encoding="utf-8").strip().split("=", 1)[1]
    parent = re.search(r"<parent>.*?</parent>", (ROOT / "pom.xml").read_text(encoding="utf-8"), re.S).group(0)
    assert f"<version>{rev}</version>" in parent


RISK_PIN = re.compile(r"\d+\.\d+\.\d+(-dev\.[0-9a-f]{7})?")


def risk_pin() -> str:
    m = re.search(r"<drishti\.risk\.version>([^<]+)</drishti\.risk\.version>", (ROOT / "pom.xml").read_text(encoding="utf-8"))
    assert m, "pom.xml names no drishti.risk.version"
    return m.group(1).strip()


def release_refuses(pin: str) -> bool:
    """A release never ships a development pin of Drishti Risk (x.y.z-dev.<sha7>): Drishti Risk releases first, then Banking pins its release."""
    return "-dev" in pin


def test_the_risk_engine_pin_is_exact():
    assert RISK_PIN.fullmatch(risk_pin()), f"drishti.risk.version {risk_pin()} is one exact version (x.y.z, or x.y.z-dev.<sha7> on develop)"


def test_the_release_guard_refuses_a_development_pin():
    assert release_refuses("0.2.6-dev.1a2b3c4") and not release_refuses("0.2.6")


def test_a_release_does_not_pin_a_development_risk(monkeypatch=None):
    import os
    if os.environ.get("DRISHTI_RELEASE") != "1":
        return          # develop may pin a dev build; the release gate sets DRISHTI_RELEASE=1
    assert not release_refuses(risk_pin()), f"drishti.risk.version {risk_pin()} is a development build: release Drishti Risk first and pin its release"


def test_no_pom_reaches_into_a_framework_checkout():
    for p in POMS:
        text = p.read_text(encoding="utf-8")
        parent = re.search(r"<parent>.*?</parent>", text, re.S).group(0)
        if "drishti-parent" in parent:
            assert "<relativePath/>" in parent, f"{p}: the framework parent comes from the SDK repository, not by path"
        else:
            assert "drishti-banking-app" in parent, p


def test_the_application_owns_a_primary_distribution():
    assert "distribution: drishti.banking" in (ROOT / "distribution" / "drishti.banking.yaml").read_text(encoding="utf-8")
