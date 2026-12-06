# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""This application holds no UI kit and no framework site folder: the kit is the framework's, and what the application's Sutras share travels in the
trading-systems module (packs/trading/sutras/common/), which the framework reads through its packs."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def test_the_application_has_no_ui_kit_and_no_framework_config():
    assert not (ROOT / "config" / "ui-kit").exists(), "a UI-kit fragment of this application belongs in a pack of its module"
    assert not (ROOT / "config" / "homes").exists() and not (ROOT / "config" / "connectors.examples").exists()


def test_risk_links_is_a_fragment_of_the_trading_pack():
    assert (ROOT / "modules" / "trading-systems" / "packs" / "trading" / "sutras" / "common" / "risk-links.v1.fragment.yaml").is_file()
