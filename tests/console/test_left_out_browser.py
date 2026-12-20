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

"""The one line of what a figure leaves out (drishti_left-out.js), on the VaR, exposure and FRTB-SA pages: the server's counts in words beside
the headline, a count of zero or one that was not read says nothing, and the line opens the figure's Explain at its inputs. The engines are stood
in for (the browser's routes over the stand-in consoles); skipped when Playwright or its Chromium is missing."""
import json
import os
from pathlib import Path
from urllib.parse import urlparse

import pytest

pytest.importorskip("playwright.sync_api", reason="needs Playwright (pip install playwright)")

from test_live_tabs_browser import browser  # noqa: E402,F401 - the shared browser fixture
from test_var_layout_keeps_everything import served  # noqa: E402,F401 - the console with banking's part over a stand-in engine
from test_workbench_browser import wait  # noqa: E402

SHOTS = os.environ.get("APP_TEST_LEFT_OUT_SHOTS", "")
NOTHING = [0, None, "absent"]                                    # none left out, not read, a server that does not send the count

EXPOSURE = {"scope": "BANK", "canonical": "BANK", "kind": "bank", "label": "Bank", "businessDate": "2026-09-30", "runId": "XR-1", "paths": 200, "peakPfe": 41200000.0,
            "peakPfeTenor": "1Y", "peakPfeDate": "2027-09-30", "epe": 18300000.0, "eepe": 19900000.0, "eadImm": 27860000.0, "alpha": 1.4, "horizonYears": 1, "ancestors": [],
            "profile": [{"tenor": "1M", "date": "2026-10-30", "t": 0.083, "ee": 15000000.0, "pfe": 30000000.0, "eeUncoll": 20000000.0},
                        {"tenor": "1Y", "date": "2027-09-30", "t": 1.0, "ee": 19900000.0, "pfe": 41200000.0, "eeUncoll": 33000000.0}]}
FRTB = {"scope": "BANK", "canonical": "BANK", "date": "2026-09-30", "currency": "USD", "binding": "medium", "reported": "medium", "regulatory": True, "total": 167892.0,
        "SBM": 150000.0, "sbm": {"low": 140000.0, "medium": 150000.0, "high": 149000.0},
        "stack": [{"label": "Delta", "value": 150000.0}, {"label": "DRC", "value": 17892.0}, {"label": "Total", "value": 167892.0}],
        "classes": [{"class": "GIRR", "measure": "DELTA", "low": 140000.0, "medium": 150000.0, "high": 149000.0}], "classTotals": [{"class": "GIRR", "reported": 150000.0}],
        "choices": [], "grid": [], "factors": 0, "rows": []}


def _counts(**named):
    return {k: v for k, v in named.items() if v != "absent"}


def _open(browser, url, pattern, answer, path):
    """The page with its headline request answered by ``answer`` (a dict, or a change made to the stand-in's own answer)."""
    page = browser.new_page(viewport={"width": 1600, "height": 900})
    page.errors = []
    page.on("pageerror", lambda e: page.errors.append(str(e)))

    def handle(route):
        if not urlparse(route.request.url).path.endswith(pattern):
            return route.fallback()
        body = answer
        if callable(answer):
            got = route.fetch()
            body = answer(got.json())
        return route.fulfill(content_type="application/json", body=json.dumps(body))
    page.route("**/m/banking/api/**", handle)
    page.goto(url + path)
    return page


def _done(page, name):
    assert page.errors == [], page.errors
    if SHOTS and name:
        page.screenshot(path=str(Path(SHOTS) / f"{name}.png"))
    page.close()


def _var(browser, served, failed, rejected=None):
    def change(d):
        d["provenance"].update(_counts(failed=failed, rejected=rejected))
        return d
    page = _open(browser, served[0], "/var/scope", change, "/var?scope=BANK")
    wait(page, "document.querySelector('[data-var]').dataset.painted === 'BANK'", 30)
    return page


def _exposure(browser, served, failed, rejected=None):
    d = dict(EXPOSURE, provenance=dict({"computeMs": 3, "cache": "miss"}, **_counts(failedTrades=failed), intake=_counts(failed=failed, rejected=rejected)))
    page = _open(browser, served[0], "/exposure/scope", d, "/exposure?scope=BANK")
    wait(page, "document.querySelector('[data-exposure]').dataset.painted === 'BANK'", 30)
    wait(page, "document.querySelectorAll('[data-xx-tiles] .xx-tile').length > 0", 30)
    return page


def _frtb(browser, served, left, path="/frtb", pattern="/frtb/sa"):
    page = _open(browser, served[0], pattern, FRTB if left is None else dict(FRTB, leftOut=left), path + "?scope=BANK")
    wait(page, "(document.querySelector('[data-fr-meta]').textContent || '').indexOf('binding') >= 0", 30)
    return page


def test_var_says_the_trades_left_out_and_opens_the_inputs(browser, served):
    page = _var(browser, served, 12)
    line = page.locator("[data-vx-notices] [data-vx-left-out]")
    assert line.is_visible()
    assert line.inner_text() == "12 trades of the date left out: failed in pricing How this number was built ›"
    page.screenshot(path=str(Path(SHOTS) / "var.png")) if SHOTS else None
    line.locator("[data-explain-link]").click()
    wait(page, "!!document.querySelector('.dx-drawer[data-tab=\"inputs\"], [data-tab=\"inputs\"][data-state]')", 15)                  # the drawer, drawn at its inputs
    assert any(a["scope"] == "BANK" and a.get("part") == "inputs" for a in served[1].explained), served[1].explained
    _done(page, "var-inputs")


def test_var_one_trade_and_the_rows_that_could_not_be_used(browser, served):
    page = _var(browser, served, 1, 1234)
    assert page.locator("[data-vx-left-out]").inner_text().startswith(
        "1 trade of the date left out: failed in pricing · 1,234 rows of the date left out: could not be used")
    _done(page, "")


@pytest.mark.parametrize("count", NOTHING)
def test_var_says_nothing_without_a_count(browser, served, count):
    page = _var(browser, served, count, count)
    assert page.locator("[data-vx-left-out]").count() == 0 and not page.locator("[data-vx-notices]").is_visible()
    _done(page, "")


def test_exposure_says_the_trades_left_out(browser, served):
    page = _exposure(browser, served, 12)
    line = page.locator("[data-xx-left-out]")
    assert line.is_visible()
    assert line.inner_text() == "12 trades of the date left out: failed in pricing How this number was built ›"
    request = json.loads(line.locator("[data-explain-link]").get_attribute("data-explain"))
    assert request["kind"] == "exposure" and request["measure"] == "peak-pfe" and request["scope"] == "BANK"
    assert line.locator("[data-explain-link]").get_attribute("data-explain-tab") == "inputs"
    _done(page, "exposure")


@pytest.mark.parametrize("count", NOTHING)
def test_exposure_says_nothing_without_a_count(browser, served, count):
    page = _exposure(browser, served, count, count)
    assert not page.locator("[data-xx-left-out]").is_visible()
    _done(page, "")


@pytest.mark.parametrize("path,pattern", [("/frtb", "/frtb/sa"), ("/play/frtb", "/frtb/playground")])
def test_frtb_says_each_count_of_the_scope(browser, served, path, pattern):
    page = _frtb(browser, served, {"sensitivitiesNoFx": 3, "defaultRiskNoFx": 1, "residualRiskNoFx": 2, "positionsNoNotional": 4}, path, pattern)
    line = page.locator("[data-fr-left-out]")
    assert line.is_visible()
    assert line.inner_text() == ("3 sensitivities left out: no exchange rate · 1 default risk row left out: no exchange rate · "
                                 "2 residual risk rows left out: no exchange rate · 4 positions left out: no notional")
    _done(page, "frtb" if path == "/frtb" else "frtb-playground")


@pytest.mark.parametrize("left", [None, {"sensitivitiesNoFx": 0, "defaultRiskNoFx": 0, "residualRiskNoFx": 0, "positionsNoNotional": None}])
def test_frtb_says_nothing_without_a_count(browser, served, left):
    page = _frtb(browser, served, left)
    assert not page.locator("[data-fr-left-out]").is_visible()
    _done(page, "")


# --- test tags (tools/test_tags.py) ---
import pytest as _tag_pytest  # noqa: E402
_TAGGED = ['module', 'module_banking']
_mine = globals().get('pytestmark', [])
pytestmark = [*(_mine if isinstance(_mine, (list, tuple)) else [_mine]), *(getattr(_tag_pytest.mark, _t) for _t in _TAGGED)]
