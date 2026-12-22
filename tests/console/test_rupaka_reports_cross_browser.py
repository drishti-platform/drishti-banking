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

"""Rupaka phase 3 in Chromium over the cross-pack samples (tests/rupaka_report_stack.py: ports 18990 and 17990, security on, a small Delta lake made by
tools/packgen/banking/make_data.py: trades, counterparties, desks, books and netting sets across three packs): the "Counterparty risk" report with its slicers,
its top-10 bar and its drill-through to a page about one counterparty; the same report for a desk head (her row rule shows only her desk's trades; the netting sets, a fact of
their own that the model lets her read, are not cut by it) and for an analyst (the counterparty name is masked); the "Cashflow ladder" report over legs and cashflows that are arrays inside the
trade documents, drilled from year to quarter.

Skipped when Playwright, Chromium, uv (to make the lake; or DRISHTI_RUPAKA_DELTA_ROOT) or the built server jar is missing, or a scratch port is in use. Never run with pytest -n."""
import testenv  # noqa: E402 - a missing artefact fails in a drill, skips elsewhere (tools/testenv.py)
import json
import re
import urllib.parse
from pathlib import Path

import pytest


pytest.importorskip("playwright.sync_api", reason="needs Playwright (pip install playwright)")
from playwright.sync_api import expect, sync_playwright  # noqa: E402

import rupaka_report_stack  # noqa: E402
from rupaka_report_helpers import card_value, chart, clean, click_mark, table_rows, open_report, pick_in_control, row_settled, settled, sign_in, still  # noqa: E402
from rupaka_report_stack import api  # noqa: E402

COUNTERPARTY = "file:report:counterparty-risk"
LADDER = "file:report:cashflow-ladder"


@pytest.fixture(scope="module")
def stack(tmp_path_factory):
    s = rupaka_report_stack.ReportStack(tmp_path_factory).start()
    yield s
    s.close()


@pytest.fixture(scope="module")
def browser(stack):
    with sync_playwright() as p:
        try:
            b = p.chromium.launch()
        except Exception as e:  # noqa: BLE001
            testenv.missing(f"needs Playwright's Chromium: {str(e)[:100]}")
        yield b
        b.close()


@pytest.fixture(autouse=True)
def _windows_closed(browser):
    """Every chart of an open report is a live query of its person, who may hold 20 (drishti.model.mq.max-subscriptions-per-user): a test leaves no window open for the next one."""
    yield
    for context in list(browser.contexts):
        context.close()


def engine(user, roles, body, dataset="trading-risk"):
    """The engine's answer as ``user``: the 2.1 query body asked as one model query on the sample's model (2.2)."""
    from rupaka_samples import as_mq
    s, r = api("POST", "/bi/mq", user, roles, as_mq(f"{dataset}@1", body))
    assert s == 200, r
    return r


# ---- counterparty risk ------------------------------------------------------------------------------------------------------

def test_the_counterparty_report_shows_what_the_engine_answers(stack, browser):
    page = sign_in(browser, "rita")
    open_report(page, COUNTERPARTY)
    settled(page)
    ee = engine("rita", ["risk"], {"measures": ["Exposure (EE peak)", "Exposure (PFE peak)", "Netting sets"]})["rows"][0]
    assert card_value(page, "ee") == int(ee[0]) and card_value(page, "pfe") == int(ee[1]) and card_value(page, "sets") == int(ee[2])
    top = engine("rita", ["risk"], {"fields": ["counterparties.NAME"], "measures": ["Exposure (EE peak)"], "orderBy": [{"by": "Exposure (EE peak)", "desc": True}], "limit": 10})["rows"]
    every = engine("rita", ["risk"], {"fields": ["counterparties.NAME"], "measures": ["Exposure (EE peak)"]})["rows"]     # the counterparties the lake has exposure for
    bar = chart(page, "by-counterparty")
    assert len(every) >= 3, f"the lake has too few counterparties with exposure to show a top-10: {len(every)}"
    assert len(bar["categories"]) == len(top) == min(10, len(every)) and set(bar["categories"]) == {r[0] for r in top}   # the top-10 filter kept the ten largest (or all there are)
    assert [s["name"] for s in bar["series"]] == ["Exposure (EE peak)", "Exposure (PFE peak)"]
    donut = chart(page, "by-sector")
    assert round(sum(donut["series"][0]["values"])) == int(ee[0])
    assert table_rows(page, "mtm-by-counterparty")                                                       # the table has its rows
    clean(page)


def test_a_report_scope_slicer_filters_every_visual_through_the_relationships(stack, browser):
    page = sign_in(browser, "rita")
    open_report(page, COUNTERPARTY)
    row_settled(page)
    pick_in_control(page, "sector", "Banking")                   # the slicer is a control of the page's controls row
    row_settled(page)
    want = engine("rita", ["risk"], {"measures": ["Exposure (EE peak)"], "filters": [{"field": "counterparties.SECTOR", "op": "in", "values": ["Banking"]}]})["rows"][0][0]
    assert card_value(page, "ee") == int(want)
    mtm_sectors = [row[0] for row in table_rows(page, "mtm-by-counterparty")]
    assert mtm_sectors == ["Banking"]                                                                   # the trades table was filtered by the counterparties' sector too
    expect(page.locator('[data-chip="slicer"]')).to_contain_text("Banking")
    clean(page)


SECOND_MARK = """([vis, category]) => {
  const el = document.querySelector('[data-visual="' + vis + '"] :is(.bi-chart, .dv-report-chart, .dv-chart)');
  const c = echarts.getInstanceByDom(el), o = c.getOption(), i = (o.yAxis[0].type === 'category' ? o.yAxis : o.xAxis)[0].data.indexOf(category);
  const lay = c.getModel().getSeriesByIndex(1).getData().getItemLayout(i), r = el.getBoundingClientRect();
  return { x: r.left + lay.x + lay.width / 2, y: r.top + lay.y + lay.height / 2 };
}"""


# every text the chart has painted in its canvas (the axes, the legend, the tooltip), piece by piece
PAINTED = """(vis) => {
  const c = echarts.getInstanceByDom(document.querySelector('[data-visual="' + vis + '"] :is(.bi-chart, .dv-report-chart, .dv-chart)'));
  return c.getZr().storage.getDisplayList(true).filter(e => e.type === 'tspan' && !e.ignore && !e.invisible).map(e => e.style.text);
}"""


def test_a_chart_of_two_measures_names_them_as_the_model_does_everywhere_it_is_read(stack, browser):
    names = ["Exposure (EE peak)", "Exposure (PFE peak)"]
    page = sign_in(browser, "rita")
    open_report(page, COUNTERPARTY)
    settled(page)
    box = page.locator('[data-visual="by-counterparty"] :is(.bi-chart, .dv-report-chart, .dv-chart)')
    before = chart(page, "by-counterparty")
    assert [s["name"] for s in before["series"]] == names
    second = before["series"][1]["values"]
    who = [c for c, v in zip(before["categories"], second) if v >= max(second) / 50][-1]                # the last bar wide enough to be clicked (the smallest counterparty's is thinner than a pixel)
    click_at = lambda: page.evaluate(SECOND_MARK, ["by-counterparty", who])  # noqa: E731
    box.scroll_into_view_if_needed()
    still(page, "by-counterparty")                                                                      # the chart lays itself out again after the scroll: waited for until its place and data stop changing
    at = click_at()
    page.mouse.move(at["x"] - 3, at["y"])
    page.mouse.move(at["x"], at["y"])
    page.wait_for_function("(v) => (" + PAINTED + ")(v).some(t => t.startsWith('Exposure (PFE peak): '))", arg="by-counterparty", timeout=10000)   # the tooltip (drawn in the chart's canvas): the measure's own name
    tip = page.evaluate(PAINTED, "by-counterparty")
    shown = {t.split(": ")[0]: t.split(": ")[1] for t in tip if re.match(r"Exposure \(\w+ peak\): ", t)}
    bar = before["categories"].index(who)
    assert shown == {s["name"]: f'{round(s["values"][bar]):,}' for s in before["series"]}, tip             # both figures of that bar
    assert tip.count(who) == 2, tip                                                                     # the bar's name: on the axis, and at the head of the tooltip
    assert not any("Exposure_" in t or "PFE_peak" in t for t in tip), tip                              # and no identifier made of it
    page.mouse.click(at["x"], at["y"])                                                                  # a click on the SECOND measure's bar selects the counterparty
    expect(page.locator('[data-chip="selection"]')).to_contain_text(who)
    row_settled(page)
    settled(page)
    one = [{"field": "counterparties.NAME", "op": "eq", "values": [who]}]
    want = engine("rita", ["risk"], {"measures": names, "filters": one})["rows"][0]
    assert card_value(page, "ee") == int(want[0]) and card_value(page, "pfe") == int(want[1])            # the other visuals are filtered by it
    after = chart(page, "by-counterparty")
    assert [s["name"] for s in after["series"]] == names and after["categories"] == before["categories"]   # the chart drawn again keeps its names and its bars
    assert [s["values"] for s in after["series"]] == [s["values"] for s in before["series"]]
    page.locator('[data-visual="by-counterparty"] [data-act="clear"]').click()
    expect(page.locator('[data-chip="selection"]')).to_have_count(0)
    row_settled(page)
    page.evaluate("() => document.querySelector('[data-export-scope]').component.setValue('by-counterparty')")
    with page.expect_download(timeout=60000) as got:
        page.click('[data-export-fmt="csv"]')
    text = Path(got.value.path()).read_text(encoding="utf-8-sig")
    assert all(n in text for n in names) and "Exposure_" not in text, text[:400]                        # the file's columns too
    assert all(c in text for c in before["categories"]), text[:400]
    clean(page)


def test_drill_through_carries_the_counterparty_to_its_own_page_and_back(stack, browser):
    page = sign_in(browser, "rita")
    open_report(page, COUNTERPARTY)
    settled(page)
    name = chart(page, "by-counterparty")["categories"][0]
    click_mark(page, "by-counterparty", name)
    page.click('[data-visual="by-counterparty"] [data-act="drill-through"]')
    page.wait_for_url("**/counterparty?carry=**")
    settled(page)
    expect(page.locator('[data-chip="carry"]')).to_contain_text(name)
    assert json.loads(urllib.parse.unquote(page.url.split("carry=")[1]))[0]["field"] == "counterparties.NAME"
    one = [{"field": "counterparties.NAME", "op": "eq", "values": [name]}]
    trades = engine("rita", ["risk"], {"measures": ["Trades"], "filters": one})["rows"][0][0]
    ee = engine("rita", ["risk"], {"measures": ["Exposure (EE peak)"], "filters": one})["rows"][0][0]
    assert card_value(page, "c-trades") == int(trades) and card_value(page, "c-ee") == int(ee)
    sent, table = min(int(trades), 200), page.locator('[data-visual="c-trades-table"]')
    if sent > 100:                                                                                      # the table draws its first 100 rows and offers the others
        assert len(table_rows(page, "c-trades-table")) == 100
        table.get_by_role("button", name=f"Show {sent - 100} more", exact=True).click()
    rows = table_rows(page, "c-trades-table")
    assert len(rows) == sent == len({row[0] for row in rows})                          # one row per trade of that counterparty (the visual's limit is 200)
    if int(trades) > 200:                                                                               # the visual says that it is cut, and gives the reader the rest
        expect(table.locator(".bi-vis-foot")).to_contain_text(f"first 200 of {int(trades)}")
        table.locator("[data-show-all]").click()
        expect(table.locator(".bi-vis-foot")).to_contain_text(f"{int(trades)} rows", timeout=20000)
        expect(table.locator(".bi-vis-cut")).to_have_count(0)
    page.locator('[data-visual="c-trades-table"] table.dv-tbl tbody tr').first.click()                  # a trade is a Drishti kind: its row offers to open it in the terminal
    expect(page.locator('[data-visual="c-trades-table"] [data-act="open-terminal"]')).to_have_attribute("title", f"Open {rows[0][0]} in the terminal")
    assert page.locator('[data-pages] [data-page="exposure"]').count() == 1 and page.locator('[data-pages] [data-page="counterparty"]').count() == 1
    page.click("[data-back]")
    page.wait_for_selector('[data-visual="by-counterparty"] :is(.bi-chart, .dv-report-chart, .dv-chart)')
    expect(page.locator('[data-chip="carry"]')).to_have_count(0)
    clean(page)


def carry(field, *values):
    return "?carry=" + urllib.parse.quote(json.dumps([{"field": field, "values": list(values)}], separators=(",", ":")))


def test_a_trade_row_opens_in_the_terminal_and_an_unknown_counterparty_is_an_empty_page_not_an_error(stack, browser):
    page = sign_in(browser, "rita")
    open_report(page, COUNTERPARTY, "/counterparty" + carry("counterparties.NAME", "No such counterparty plc"))
    settled(page)
    empty = page.locator('[data-visual="c-trades-table"] table.dv-tbl tbody tr')                        # no trade, and the table says so in words
    expect(empty).to_have_count(1)
    expect(empty).to_have_text("No data available")
    expect(page.locator('[data-visual="c-trades-table"] .bi-vis-failed')).to_have_count(0)
    assert card_value(page, "c-trades") == 0
    open_report(page, COUNTERPARTY)
    settled(page)
    name = chart(page, "by-counterparty")["categories"][0]
    open_report(page, COUNTERPARTY, "/counterparty" + carry("counterparties.NAME", name))
    settled(page)
    ids = [row[0] for row in table_rows(page, "c-trades-table")]
    trade_id = ids[-1]                                                                                   # the last row, so that a way that always takes the first is found out
    assert len(set(ids)) == len(ids) >= 2, ids
    page.locator('[data-visual="c-trades-table"] table.dv-tbl tbody tr').last.click()                  # a click on a row: its actions, the row selected
    expect(page.locator('[data-chip="selection"]')).to_contain_text("trades.TRADE_ID")
    expect(page.locator('[data-chip="selection"]')).to_contain_text(trade_id)
    page.locator('[data-visual="c-trades-table"] [data-act="open-terminal"]').click()
    page.wait_for_url(f"**/v/trade/{trade_id}")
    expect(page.locator("main")).to_contain_text(trade_id, timeout=30000)                                # and the terminal shows that trade
    clean(page)


def test_a_desk_head_sees_her_desk_and_the_exposure_of_every_counterparty(stack, browser):
    page = sign_in(browser, "hana")
    open_report(page, COUNTERPARTY)
    settled(page)
    mine = engine("hana", ["desk-head"], {"measures": ["Trades"]})["rows"][0][0]
    everyone = engine("rita", ["risk"], {"measures": ["Trades"]})["rows"][0][0]
    assert mine < everyone
    total = sum(int(row[1].replace(",", "")) for row in table_rows(page, "mtm-by-counterparty"))
    assert total == mine                                                                                 # the table counts only her desk's trades, whatever she clicks
    assert page.locator(".bi-vis-failed").count() == 0                                                # 2.2: the netting sets are a fact of their own, not cut by her trades' rule
    ee = engine("hana", ["desk-head"], {"measures": ["Exposure (EE peak)"]})["rows"][0][0]
    assert ee == engine("rita", ["risk"], {"measures": ["Exposure (EE peak)"]})["rows"][0][0]          # may-see-all: the model says she reads every netting set
    clean(page)


def test_an_analyst_sees_the_masked_name_as_dots_and_the_report_says_it_is_masked(stack, browser):
    page = sign_in(browser, "ana")                                                              # the lane's masked reader: a role the models' row rules name, without the raw power
    open_report(page, COUNTERPARTY)
    settled(page)
    assert "masked" in page.locator('[data-visual="by-counterparty"] .bi-vis-foot').inner_text()
    _no_counterparty_is_named(page)
    clean(page)
    bar = chart(page, "by-counterparty")                                                        # last: the label of the mask hides none of the checks above
    assert bar["categories"] == ["Restricted"]                                                 # every counterparty is the same mask: one bar


def test_a_role_no_rule_names_gets_no_rows_and_the_report_says_so(stack, browser):
    page = sign_in(browser, "ann")                                                              # a reader whose role no row rule of the models names: closed, never open
    open_report(page, COUNTERPARTY)
    settled(page)
    assert card_value(page, "sets") == 0
    for visual in ("by-sector", "mtm-by-counterparty"):
        expect(page.locator(f'[data-visual="{visual}"]')).to_contain_text("Your role has no rows of")
    _no_counterparty_is_named(page)
    clean(page)


def _no_counterparty_is_named(page):
    names = [r[0] for r in engine("rita", ["risk"], {"fields": ["counterparties.NAME"], "measures": ["Netting sets"]})["rows"]]
    shown = page.evaluate("() => document.body.innerText") + json.dumps(chart(page, "by-counterparty")["categories"])
    assert len(names) >= 3 and not [n for n in names if n and n in shown]


# ---- the cashflow ladder ------------------------------------------------------------------------------------------------------

def test_the_ladder_drills_from_year_to_quarter_and_the_legs_matrix_has_totals(stack, browser):
    page = sign_in(browser, "rita")
    open_report(page, LADDER)
    settled(page)
    years = chart(page, "by-pay-date")
    assert len(years["categories"]) >= 2 and all(re.fullmatch(r"20\d\d", c) for c in years["categories"])
    total = engine("rita", ["risk"], {"measures": ["Cashflow amount"], "filters": [{"field": "payments.EVENT_DATE", "op": "not-null"}]}, "trading-cashflows")["rows"][0][0]   # the visual's own filter
    assert round(sum(years["series"][0]["values"])) == round(total)
    year = years["categories"][0]
    click_mark(page, "by-pay-date", year)
    page.click('[data-visual="by-pay-date"] [data-act="drill-down"]')
    settled(page)
    q = chart(page, "by-pay-date")
    assert all(c in {"1", "2", "3", "4"} for c in q["categories"])                                        # the quarters of that year
    assert year in page.locator('[data-visual="by-pay-date"] .bi-vis-title').inner_text()
    page.click('[data-visual="by-pay-date"] [data-act="drill-up"]')
    settled(page)
    assert chart(page, "by-pay-date")["categories"] == years["categories"]
    page.click('[data-pages] [data-page="legs"]')
    settled(page)
    matrix = page.locator('[data-visual="leg-matrix"]')
    total = matrix.locator("table.dv-tbl tfoot tr.dv-total")                                          # the Sutra matrix's grand-total line
    expect(total).to_have_count(1)
    heads = matrix.locator("table.dv-tbl thead tr:last-child th").all_inner_texts()[1:]                # each figure column's measure (the first head is the rows' field)
    cells = total.locator("td").all_inner_texts()
    assert len(cells) == len(heads)
    legs = engine("rita", ["risk"], {"measures": ["Legs"]}, "trading-cashflows")["rows"][0][0]
    at = len(heads) - 1 - [h.strip() for h in heads][::-1].index("Legs")                                 # the Legs of the last column group: the row total
    assert int(cells[at].replace(",", "")) == legs
    clean(page)


def test_a_phone_reads_the_counterparty_page_in_one_column(stack, browser):
    page = sign_in(browser, "rita", viewport={"width": 390, "height": 844}, has_touch=True, is_mobile=True)
    open_report(page, COUNTERPARTY)
    settled(page)
    assert page.evaluate("document.documentElement.scrollWidth <= window.innerWidth + 1")
    assert len(set(page.evaluate("[...document.querySelectorAll('.bi-vis')].map(v => Math.round(v.getBoundingClientRect().left))"))) == 1
    for el in page.locator(".bi-slicer summary, [data-pages] a, .bi-vis-btn").all():
        if el.is_visible():
            assert el.bounding_box()["height"] >= 43, (el.evaluate("e => e.outerHTML.slice(0, 160)"), el.bounding_box())
    clean(page)


# --- test tags (tools/test_tags.py) ---
import pytest as _tag_pytest  # noqa: E402
_TAGGED = ['module', 'module_banking']
_mine = globals().get('pytestmark', [])
pytestmark = [*(_mine if isinstance(_mine, (list, tuple)) else [_mine]), *(getattr(_tag_pytest.mark, _t) for _t in _TAGGED)]
