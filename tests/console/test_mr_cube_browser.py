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

"""The MR cube in a real browser (docs/guides/rupaka/README.md section 29; docs/architecture/LENSES.md section 6.4), over the market-risk pack's committed VaR data
from the cached demo lake (built once per run), served by its Delta connector, the demo connector off:

- ``MCUBE <GO>`` opens the Pivot's preset mr, the pivot screen on source var with the MR lens: the landing view (desks by risk class), the headline strip, the
  slider and the tabs; no second grid, no script error;
- every cell's VaR shown is the VaR engine's for the cell's scope (``/m/banking/api/var/scope``) to the cent, and a total is never a sum: the desks'
  VaRs add up to more than the bank's, and the grand total's diversification is the difference;
- a cell clicked fills the rail with its tail (the histogram, V and E) and its provenance names its scope; its trades are listed
  (drill-through) and a desk opens by its books, each the engine's VaR;
- tab B's components add up to the bank's VaR; the lens's 10-day button asks again and the bank's VaR becomes the 10-day figure;
- at 390 px the page has no sideways scroll and the headline is on screen; the lens draws in the dark and the light theme.

Skipped when Playwright, Chromium, the built server jar or a JDK is missing."""
import json
import re
import urllib.parse

import pytest

from test_var_explorer_browser import painted, shot
from test_var_lens_browser import TILE, money
from risk_elements import chart, chart_ready, grid_ready, grid_rows
from test_workbench_browser import browser, wait  # noqa: F401 - fixtures and helpers
from var_stack import shared_lake, var_data, var_server

#: the market-risk pack's VaR tables and the Murex trades: the cached lake (tools/drillkit/lake_cache.py), built once per run and source hash
VAR_DATA = var_data("trades/murex")


@pytest.fixture(scope="module")
def stack(tmp_path_factory):
    """The lane's common server over the shared lake, which it only reads (the MR cube is on by default: config/engines/mr-cube.yaml)."""
    lake = shared_lake(tmp_path_factory)
    yield from var_server(tmp_path_factory, lake, shared=True)


def fetch(pg, method, path, body=None):
    """The console's own same-origin API, from the page, as the signed-in person."""
    return pg.evaluate("""async ([m, p, b]) => { const o = {method: m, credentials: 'same-origin', headers: {'Accept': 'application/json'}};
        if (b !== null) { o.headers['Content-Type'] = 'application/json'; o.body = JSON.stringify(b); }
        const r = await fetch(p, o); const t = await r.text(); return {status: r.status, body: t ? JSON.parse(t) : null}; }""",
                       [method, path, body])


def scope_var(pg, scope):
    """The VaR explorer's figure for a scope: money in whole units (the cube's cells are to the cent, so they agree within half a unit)."""
    r = fetch(pg, "GET", "/m/banking/api/var/scope?scope=" + urllib.parse.quote(scope))
    assert r["status"] == 200, (scope, r)
    return r["body"]["var"]


def opened(pg):
    """Waits for the MR cube's landing: the grid's cells and the headline's VaR drawn."""
    wait(pg, "document.querySelectorAll('[data-pv-grid] .dg-cell[data-cell]').length > 0", 120)
    wait(pg, "!!document.querySelector('[data-mr-tiles] .mr-tile .mr-tv')", 120)


def view(pg):
    return pg.evaluate("window.Drishti.PivotScreen.view()")


def grand(answer):
    row = [r for r in answer["rows"] if r["kind"] == "grand"][0]
    col = answer["columns"][-1]
    return row, answer["cells"][row["key"] + "|" + col["key"]], col


def open_cube(browser, base, size=None):
    pg = browser.new_page(viewport=size or {"width": 1600, "height": 1000})
    pg.errors = []
    pg.on("pageerror", lambda e: pg.errors.append(str(e)))
    pg.goto(base + "/go?q=" + urllib.parse.quote("MCUBE <GO>"))
    assert "/pivot?preset=mr" in pg.url                                          # the MR cube is the Pivot's preset mr
    opened(pg)
    return pg


def test_mcube_opens_the_pivot_screen_with_the_mr_lens_and_every_cell_is_the_engines_var(stack, browser):
    pg = open_cube(browser, str(stack))
    assert pg.locator('[data-pivot-screen][data-lens="mr"][data-source="var"]').count() == 1
    assert pg.locator("[data-mr-tab]").count() == 3 and pg.locator("[data-mr-slider]").count() == 1
    v = view(pg)
    assert v["source"] == "var" and v["columns"] == ["RISK_CLASS"] and v["rows"][0].endswith(".DESK")
    a = fetch(pg, "POST", "/api/pivot/query", {"view": v})["body"]
    checked = 0
    for c in a["cells"].values():
        val = c["values"].get("VaR")
        if c.get("scope") and val is not None and checked < 10:
            assert abs(val - scope_var(pg, c["scope"])) <= 0.5, c["scope"]
            checked += 1
    assert checked >= 4
    row, total, col = grand(a)
    assert abs(total["values"]["VaR"] - scope_var(pg, "BANK")) <= 0.5
    desks = sum(a["cells"][r["key"] + "|" + col["key"]]["values"]["VaR"] for r in a["rows"] if r["kind"] == "node")
    assert desks > total["values"]["VaR"], "a total is the union's VaR, never the sum of its rows"
    assert abs(row["diversification"]["VaR"] - (desks - total["values"]["VaR"])) < 0.05
    headline = pg.locator("[data-mr-tiles] .mr-tile").first.locator(".mr-tv").text_content()
    assert headline.replace(",", "").strip() == f"{total['values']['VaR']:.0f}"
    shot(pg, "mr-cube-landing")
    assert not pg.errors, pg.errors
    pg.close()


def test_the_fields_the_view_picker_a_hierarchy_as_one_chip_var_per_cell_and_the_panes(stack, browser):
    """rupaka/README.md section 2 on the real cube: it opens as the View picker in front of the compact line; MGMT is one chip; the Rows picker
    lists each hierarchy once with its level columns under More fields; VaR's ▾ says it is computed per cell and offers the VaR options,
    never a function; a ready-made view opens; \\ opens the panes."""
    pg = open_cube(browser, str(stack))
    assert pg.evaluate("window.Drishti.PivotScreen.mode()") == "views"
    assert pg.locator("[data-pv-grid] .dg-viewbtn").count() == 1 and pg.locator("[data-pv-grid] .dg-fields").count() == 0
    assert pg.locator(".dg-zone[data-well='rows'] .dg-hchip[data-hier='MGMT']").count() == 1
    assert pg.locator("[data-pv-headline] [data-mr-tiles]").count() == 1                         # the headline figures on the title's line
    shot(pg, "mr-cube-fields-landing")
    pg.locator("[data-pv-title]").click()
    pg.keyboard.press("r")
    pick = pg.locator(".di-fp-pop")
    pick.wait_for()
    assert pick.locator(".di-fp-item[data-key='h:MGMT']").count() == 1
    assert pick.locator(".di-fp-item[data-key='MGMT.DESK']").count() == 0                       # a level only under its hierarchy
    assert any(g.startswith("▸More fields") for g in pick.locator(".di-fp-group").all_text_contents())
    shot(pg, "mr-cube-rows-picker")
    pg.keyboard.press("Escape")
    pg.click(".dg-zone[data-well='values'] .dg-vchip[data-field='m:var'] .dg-chip-menu")
    assert "computed per cell by the var engine" in pg.locator(".dg-menu .dg-menu-note").text_content().lower()
    assert pg.locator(".dg-menu [data-action^='agg:']").count() == 0                             # VaR is never summed: no function
    assert pg.locator(".dg-menu [data-action='opt:horizon:10d']").count() == 1
    shot(pg, "mr-cube-var-menu")
    pg.keyboard.press("Escape")
    pg.locator("[data-pv-title]").click()
    pg.keyboard.press("Shift+V")
    pg.wait_for_selector(".dg-views-pop .di-option")
    assert pg.locator(".dg-views-pop .di-option", has_text="By book").count() == 1
    shot(pg, "mr-cube-view-picker")
    pg.locator(".dg-views-pop .di-option", has_text="By book").click()
    wait(pg, "window.Drishti.PivotScreen.view().rows.join() === 'MGMT.DESK,MGMT.BOOK'", 60)
    opened(pg)
    assert pg.locator(".dg-hchip[data-hier='MGMT'] .dg-chip-label").text_content() == "Desk › Book"
    pg.locator("[data-pv-title]").click()
    pg.keyboard.press("\\")
    pg.wait_for_selector("[data-pv-grid] .dg-fieldpane")
    shot(pg, "mr-cube-panes")
    assert not pg.errors, pg.errors
    pg.close()


def test_the_doors_open_the_same_preset_the_var_explorer_link_and_the_older_address(stack, browser):
    """One grid, several doors: the VaR explorer's MR cube link opens its scope in the preset, and /mcube (the older address) lands on it too."""
    base = str(stack)
    pg = browser.new_page(viewport={"width": 1600, "height": 1000})
    pg.errors = []
    pg.on("pageerror", lambda e: pg.errors.append(str(e)))
    pg.goto(base + "/var?scope=BANK")
    pg.locator("[data-vx-cube]").click()
    pg.wait_for_url("**/pivot?preset=mr**")
    opened(pg)
    v = view(pg)
    assert v["source"] == "var" and (v.get("options") or {}).get("scope") == "BANK"
    assert pg.locator("[data-pv-title]").text_content().strip().endswith("MR cube")             # the source's title, "VaR · MR cube"
    pg.goto(base + "/mcube")
    pg.wait_for_url("**/pivot?preset=mr**")
    opened(pg)
    assert not pg.errors, pg.errors
    pg.close()


def test_a_cell_fills_the_rail_lists_its_trades_and_a_desk_opens_by_its_books(stack, browser):
    pg = open_cube(browser, str(stack))
    first = pg.locator("[data-pv-grid] .dg-cell[data-cell]").first
    key = first.get_attribute("data-cell")
    first.click()
    wait(pg, chart_ready("[data-mr-tail]"), 60)
    tail = chart(pg, "[data-mr-tail]")
    assert tail["kind"] == "risk.pnl-distribution" and tail["figures"]["computedHere"] is False    # the server's bins, VaR and ES
    wait(pg, "!!document.querySelector('[data-pv-grid] [data-pv-pop]')", 30)
    a = fetch(pg, "POST", "/api/pivot/query", {"view": view(pg)})["body"]
    cell = a["cells"][key]
    if cell.get("scope"):
        assert cell["scope"] in pg.locator("[data-pv-pop]").text_content()
    rows = fetch(pg, "POST", "/api/pivot/rows", {"view": view(pg), "coords": cell["coords"], "limit": 20})
    assert rows["status"] == 200 and rows["body"]["columns"][0] == "TRADE_ID" and rows["body"]["total"] == cell["members"]
    v = view(pg)
    desk_dim = v["rows"][0]
    desk = [r for r in a["rows"] if r["kind"] == "node"][0]
    opened_desk = fetch(pg, "POST", "/api/pivot/expand", {"view": v, "axis": "rows", "path": [[desk_dim, desk["value"]]], "by": v["rows"][1]})
    assert opened_desk["status"] == 200
    b = opened_desk["body"]
    books = [r for r in b["rows"] if r["depth"] == 2]
    assert books
    gcol = b["columns"][-1]["key"]
    for r in books[:4]:
        c = b["cells"][r["key"] + "|" + gcol]
        assert abs(c["values"]["VaR"] - scope_var(pg, c["scope"])) <= 0.5, c["scope"]
    shot(pg, "mr-cube-cell")
    assert not pg.errors, pg.errors
    pg.close()


def test_tab_b_components_add_up_and_the_10_day_lens_asks_again(stack, browser):
    pg = open_cube(browser, str(stack))
    pg.click('[data-mr-tab="tail"]')
    wait(pg, grid_ready("[data-mr-comp]") + " && " + chart_ready("[data-mr-waterfall]"), 120)
    assert pg.locator(".pv-main").is_hidden()
    v = view(pg)
    comp = dict(v, columns=[], rows=v["rows"][:1], values=[{"measure": "comp_var()", "as": "Comp"}, {"measure": "var()", "as": "VaR"}], expanded=[])
    a = fetch(pg, "POST", "/api/pivot/query", {"view": comp})["body"]
    row, total, col = grand(a)
    parts = sum(a["cells"][r["key"] + "|" + col["key"]]["values"]["Comp"] for r in a["rows"] if r["kind"] == "node")
    assert abs(parts - total["values"]["VaR"]) < 0.05, "component VaR adds up to the total"
    shown = grid_rows(pg, "[data-mr-comp]")                               # the grid shows the server's figures: its total row is the grand total
    assert shown[-1]["data"]["total"] and abs(shown[-1]["data"]["standalone"] - total["values"]["VaR"]) < 0.005
    assert len(shown) - 1 == sum(1 for r in a["rows"] if r["kind"] in ("node", "others"))
    shot(pg, "mr-cube-tab-b")
    pg.click('[data-mr-tab="pivot"]')
    one_day = fetch(pg, "POST", "/m/banking/api/mr/headline", {"view": view(pg)})["body"]["var"]      # the lens's own 1-day figure, to the cent
    pg.click('[data-mr-seg="horizon"] button[data-v="10d"]')
    wait(pg, "(window.Drishti.PivotScreen.view().options || {}).horizon === '10d'", 60)
    wait(pg, "!!document.querySelector('[data-mr-tiles] .mr-tile .mr-tv')", 60)
    ten = fetch(pg, "POST", "/m/banking/api/mr/headline", {"view": view(pg)})["body"]
    assert abs(ten["var"] - one_day * 10 ** 0.5) <= 1e-9 * abs(ten["var"]), (ten["var"], one_day)          # √10 of the same 1-day figure
    assert not pg.errors, pg.errors
    pg.close()


def test_on_a_phone_and_in_the_dark_and_light_themes(stack, browser):
    pg = open_cube(browser, str(stack), {"width": 390, "height": 844})
    assert pg.evaluate("document.documentElement.scrollWidth <= window.innerWidth + 1")
    box = pg.locator("[data-mr-tiles] .mr-tile").first.bounding_box()
    assert box and box["x"] >= 0 and box["x"] + box["width"] <= 391
    shot(pg, "mr-cube-phone")
    seen = []
    for theme in ("terminal", "light"):
        pg.evaluate(f"document.documentElement.setAttribute('data-theme', '{theme}')")
        colours = pg.evaluate("""() => { const t = getComputedStyle(document.querySelector('[data-mr-tiles] .mr-tile'));
            const v = getComputedStyle(document.querySelector('[data-mr-tiles] .mr-tv'));
            return [t.backgroundColor, v.color, t.borderTopColor]; }""")
        assert all(c and c != "rgba(0, 0, 0, 0)" for c in colours), (theme, colours)
        assert colours[0] != colours[1], (theme, colours)
        seen.append(json.dumps(colours))
        assert pg.evaluate("document.documentElement.scrollWidth <= window.innerWidth + 1"), theme
    assert seen[0] != seen[1], "the lens follows the theme"
    assert not pg.errors, pg.errors
    pg.close()



# ---------------------------------------------------------------------------------------------------- the VaR page's Tail point (VAR_GUIDE.md 18.1a)
VAR_API = re.compile(r"/m/banking/api/var/(scope|scope/path|scope/history|tree)\?")


def tile_tolerance(text):
    """What a tile's text can differ from the exact figure by: whole units as printed, else the compact money's last digit (12.34m: 5,000)."""
    t = text.strip().replace(",", "").replace("\u2212", "-").lstrip("-")
    return 0.5 if t.isdigit() else 0.0051 * {"k": 1e3, "m": 1e6, "bn": 1e9}[re.sub(r"[\d.]", "", t)]


def tail_page(browser, base, path):
    """The VaR page at a link, with its VaR API requests listed (pg.var_requests) and page errors (pg.errors)."""
    pg = browser.new_page(viewport={"width": 1600, "height": 1000})
    pg.errors, pg.var_requests, pg.var_responses = [], [], []
    pg.on("pageerror", lambda e: pg.errors.append(str(e)))
    pg.on("request", lambda r: pg.var_requests.append(r.url) if VAR_API.search(r.url) else None)
    pg.on("response", lambda r: pg.var_responses.append(r) if VAR_API.search(r.url) else None)
    pg.goto(base + path)
    return pg


def lens_is(pg, lens_text, scope="BANK"):
    wait(pg, "document.querySelector('[data-var]').dataset.painted === %r && (document.querySelector('[data-var]').dataset.lens || '') === %r" % (scope, lens_text), 90)


def test_the_var_pages_standard_tail_point_is_the_official_figure_unchanged(stack, browser):
    base = str(stack)
    pg = browser.new_page(viewport={"width": 1600, "height": 1000})
    pg.errors, pg.var_requests = [], []
    pg.on("pageerror", lambda e: pg.errors.append(str(e)))
    pg.on("request", lambda r: pg.var_requests.append(r.url) if VAR_API.search(r.url) else None)
    with pg.expect_response(lambda r: "/m/banking/api/var/scope?" in r.url) as got:
        pg.goto(base + "/var?scope=BANK")
    head = got.value.json()
    painted(pg, "BANK")
    assert round(head["var"]) == 167372692 and round(head["es"]) == 210131972, (head["var"], head["es"])
    assert pg.var_requests and not [u for u in pg.var_requests if "rankRule" in u or "tailDecay" in u], pg.var_requests
    standard_lens = pg.evaluate("document.querySelector('[data-var]').dataset.lens")
    assert "|SM:" not in standard_lens
    tile = pg.evaluate(TILE % (0, ".v"))
    assert abs(money(tile) - head["var"]) <= tile_tolerance(tile)
    assert pg.locator("[data-vt-badge]").is_hidden() and pg.get_attribute('[data-vt="standard"]', "aria-pressed") == "true"
    assert "tp=" not in pg.url and "td=" not in pg.url
    pg.click('[data-vt="smoothed"]')
    wait(pg, "(document.querySelector('[data-var]').dataset.lens || '').indexOf('|SM:') > 0", 90)
    mark = len(pg.var_requests)
    pg.click('[data-vt="standard"]')
    lens_is(pg, standard_lens)
    again = pg.var_requests[mark:]
    assert not [u for u in again if "rankRule" in u or "tailDecay" in u], again               # (the page may answer Standard from its cache: no request at all)
    assert pg.evaluate(TILE % (0, ".v")) == tile and pg.locator("[data-vt-badge]").is_hidden()
    assert "tp=" not in pg.url and "td=" not in pg.url
    assert not pg.errors, pg.errors
    pg.close()


def test_a_smoothed_var_on_the_var_page_is_the_cubes_cell_for_the_same_scope_date_and_decay(stack, browser):
    base = str(stack)
    cube = open_cube(browser, base)
    v = view(cube)
    v["options"].update(rankRule="smoothed", tailDecay="0.35")
    a = fetch(cube, "POST", "/api/pivot/query", {"view": v})["body"]
    row, total, col = grand(a)
    cells = [("BANK", total["values"]["VaR"])]
    for r in a["rows"]:
        c = a["cells"].get(r["key"] + "|" + col["key"])
        if r["kind"] == "node" and c and c.get("scope") and c["values"].get("VaR") is not None and len(cells) < 3:
            cells.append((c["scope"], c["values"]["VaR"]))
    assert len(cells) == 3, cells
    standard = {sc: scope_var(cube, sc) for sc, _ in cells}
    cube.close()
    for sc, cell in cells:
        pg = tail_page(browser, base, "/var?scope=%s&tp=smoothed&td=0.35" % urllib.parse.quote(sc, safe=":~"))
        painted(pg, sc)
        resp = [r for r in pg.var_responses if "/m/banking/api/var/scope?" in r.url and "rankRule=smoothed" in r.url and "tailDecay=0.35" in r.url][-1].json()
        assert abs(resp["var"] - cell) <= 0.5, (sc, resp["var"], cell)
        assert resp["var"] >= standard[sc] - 0.5
        if sc == "BANK":
            assert resp["var"] > standard[sc]                                     # k = 3 at 250: the tail days differ
        tile = pg.evaluate(TILE % (0, ".v"))
        assert abs(money(tile) - resp["var"]) <= tile_tolerance(tile), (sc, tile, resp["var"])
        assert pg.evaluate(TILE % (0, ".l")).startswith("Smoothed VaR")
        assert pg.locator("[data-vt-badge]").inner_text() == "Smoothed \u2014 not the official VaR"
        wait(pg, "document.querySelector('[data-vx-var-legend]').textContent.indexOf('Smoothed VaR') === 0", 60)
        node = pg.evaluate("""(sc) => { const t = window.Drishti.VarExplorer.state.tree; const n = ((t && t.nodes) || []).find((x) => x.scope === sc
            || (sc === 'BANK' && x.scope === 'NODE:MGMT~BANK')); return n ? n.var : null; }""", sc)
        if sc == "BANK":
            assert node is not None, "the tree has the bank"
        if node is not None:
            assert abs(node - resp["var"]) <= 0.5, (sc, node, resp["var"])
        assert float(pg.input_value("[data-vt-decay]")) == 0.35
        assert not pg.errors, pg.errors
        pg.close()


def test_smoothed_without_a_decay_takes_the_setting_and_goes_into_the_link(stack, browser):
    base = str(stack)
    pg = tail_page(browser, base, "/var?scope=BANK")
    painted(pg, "BANK")
    wait(pg, "document.querySelector('[data-var]').dataset.lensReady === 'true'", 30)
    st = fetch(pg, "GET", "/m/banking/api/var/status")["body"]
    mark = len(pg.var_requests)
    pg.click('[data-vt="smoothed"]')
    wait(pg, "(document.querySelector('[data-var]').dataset.lens || '').indexOf('|SM:') > 0", 90)
    asked = pg.var_requests[mark:]
    assert asked and all("rankRule=smoothed" in u and "tailDecay" not in u for u in asked if "/scope?" in u), asked
    assert float(pg.input_value("[data-vt-decay]")) == st["tailDecay"]
    assert "tp=smoothed" in pg.url and ("td=%s" % st["tailDecay"]) in pg.url, pg.url
    assert pg.locator("[data-vt-badge]").is_visible()
    pg.close()


def test_the_tail_point_with_parametric_and_in_the_exports(stack, browser):
    base = str(stack)
    pg = tail_page(browser, base, "/var?scope=BANK&pm=1&tp=smoothed&td=0.35")
    painted(pg, "BANK")
    wait(pg, "document.querySelectorAll('[data-vp-tiles] .vx-tile').length >= 3", 90)
    assert pg.evaluate(TILE % (0, ".l")).startswith("Smoothed VaR")
    pg.close()
    texts = {}
    for name, path in (("smoothed", "/var?scope=BANK&tp=smoothed&td=0.35"), ("standard", "/var?scope=BANK")):
        pg = tail_page(browser, base, path)
        painted(pg, "BANK")
        wait(pg, "!!window.Drishti.VarExplorer.state.path", 90)
        with pg.expect_download() as d:
            pg.click("[data-vx-csv-path]")
        texts[name] = open(d.value.path(), encoding="utf-8").read()
        pg.close()
    assert "# tail point: Smoothed (not the official VaR) \u00b7 decay 0.35" in texts["smoothed"]
    assert "tail point" not in texts["standard"]


def test_a_smoothed_page_keeps_history_captures_exports_and_explain_honest(stack, browser):
    base = str(stack)
    pg = tail_page(browser, base, "/var?scope=BANK&tp=smoothed&td=0.35")
    painted(pg, "BANK")
    wait(pg, "!!window.Drishti.VarExplorer.state.path", 90)
    smoothed = [r for r in pg.var_responses if "/m/banking/api/var/scope?" in r.url and "rankRule=smoothed" in r.url][-1].json()["var"]
    standard = scope_var(pg, "BANK")
    assert smoothed > standard
    # (4) Explain is not on the smoothed VaR tile (the official figure sits under Explain); the ES tile keeps its own
    assert pg.locator('.vx-tile[data-tile="0"] [data-explain-link]').count() == 0
    assert pg.locator('.vx-tile[data-tile="1"] [data-explain-link]').count() == 1
    # (1) the history is a smoothed replay, never "Official history" under the Smoothed badge
    pg.click('.vx-tab[data-tab="hist"]')
    wait(pg, "(document.querySelector('[data-vx-hist-note]').textContent || '').length > 20", 90)
    note = pg.inner_text("[data-vx-hist-note]")
    assert "Official history" not in note and note.startswith("Smoothed replay"), note
    hist = [r for r in pg.var_responses if "/m/banking/api/var/scope/history?" in r.url and "rankRule=smoothed" in r.url][-1].json()
    assert hist["mode"] == "replay" and abs(hist["rows"][0]["var"] - smoothed) <= 0.5, (hist["mode"], hist["rows"][0]["var"], smoothed)
    # (2) a capture stores the official (Standard) figure
    pg.click('.vx-tab[data-tab="captures"]')
    assert pg.locator("[data-vt-cap]").is_visible()
    pg.click("[data-vx-capture]")
    wait(pg, "(document.querySelector('[data-vx-cap-msg]').textContent || '').indexOf('Captured') === 0", 90)
    got = pg.inner_text("[data-vx-cap-msg]")
    assert abs(float(re.search(r"VaR (-?[\d,]+)", got).group(1).replace(",", "")) - standard) <= 0.5, (got, standard)
    # (3) the JSON Lines export names the rule on every row
    pg.click('.vx-tab[data-tab="path"]')
    with pg.expect_download() as d:
        pg.click("[data-vx-jsonl-path]")
    rows = [json.loads(x) for x in open(d.value.path(), encoding="utf-8").read().splitlines() if x.strip()]
    assert rows and all(r.get("TAIL_POINT", "").startswith("Smoothed") and "0.35" in r["TAIL_POINT"] for r in rows)
    assert not pg.errors, pg.errors
    pg.close()


def test_the_tail_point_bar_wraps_on_a_phone_without_sideways_scroll(stack, browser):
    pg = browser.new_page(viewport={"width": 390, "height": 800})
    pg.goto(str(stack) + "/var?scope=BANK&tp=smoothed&td=0.35")
    painted(pg, "BANK")
    bar = pg.evaluate("(() => { const b = document.querySelector('[data-vp-bar]'); return [b.scrollWidth, b.clientWidth]; })()")
    assert bar[0] <= bar[1] + 1, bar
    assert pg.evaluate("document.documentElement.scrollWidth <= window.innerWidth + 1")
    pg.close()

# --- test tags (tools/test_tags.py) ---
import pytest as _tag_pytest  # noqa: E402
_TAGGED = ['module', 'module_banking']
_mine = globals().get('pytestmark', [])
pytestmark = [*(_mine if isinstance(_mine, (list, tuple)) else [_mine]), *(getattr(_tag_pytest.mark, _t) for _t in _TAGGED)]
