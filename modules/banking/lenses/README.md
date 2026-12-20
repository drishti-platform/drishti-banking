<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Banking lenses

A lens is a workspace: a person opens it for their own session and it arranges what the distribution has for a role (the starting Home, the order of the
menus, the placeholder of the command line). It never hides anything; what exists is the distribution's, and what runs where is the module and engine
switches'. The framework's lens guide is the home of the mechanism; this page says what the Banking lenses arrange. What is not built yet is in
[docs/lenses/PROPOSALS.md](../../../docs/lenses/PROPOSALS.md); the pictures of the designs are in [docs/lenses/mockups](../../../docs/lenses/mockups).

| Lens | File | Opens the Home | Top menus, in order | Risk menu items |
|---|---|---|---|---|
| Drishti Risk | `risk.yaml` | `risk-manager` | views, risk, counterparties, bi, admin, help | my-var, vlim, pnlv, var-explorer, var-explain, play-var, smat, var-reports, backtesting, stress-window, var-results, var-official, exp-explorer, exp-cpty, exp-nset |
| Drishti Trading | `trading.yaml` | `trader` | views, markets, blotter, positions, risk, counterparties, help | my-var, vlim, tval, pnlv, dpnl, pnl, sens, var-explorer, var-explain, play-var, smat, var-reports, backtesting, stress-window, var-results, exp-explorer, exp-cpty, exp-nset, frsa, play-frtb |

The Risk lens also lists the Counterparties menu (cpty, nset, lim, predeal, exp). The two lenses' landings A, B and C are retired: each lens opens a
role Home (`homes/`), the one Home machinery of the framework.

## The role Homes (`homes/`)

| Home | For | Question it answers |
|---|---|---|
| `risk-manager` | market risk manager | exceptions first, what changed and why, desk VaR and counterparty exposure against limits, the backtest, data health |
| `risk-officer` | risk officer | firm VaR, ES and exposure against their limits, what needs a decision, what changed and why, the backtest |
| `credit-officer` | counterparty credit officer | exposure by counterparty against its limit, worst first, what moved, margin calls, the data it rests on |
| `trader` | trader | my books against their limits, exceptions, what changed overnight, the backtest, data health |
| `desk-head` | desk head | the desk by trader and by book against its limits, what moved overnight, today's blotter, exceptions |
| `quant` | quant, model validator | model figures by desk with their history, the backtest, model runs, the days the data holds |
| `risk-controller` | risk controller | did every feed arrive and load: sign-off checks, health by source, the 14-day load state by table, breaks |

The panels the Homes draw from the module are defined in `homes/banking.panels.yaml`: `desk-limits` and `book-limits` (VaR against its limit, fullest first),
`exposure` (potential future exposure against its limit), `backtest` (one tick a day, exceptions marked, the light), `stress` (the firm under each stress
scenario against its limit), `margin-calls` and `model-runs`. A panel whose data is not served is absent, never estimated. The trading source modules add
`modules/trading_systems/homes/trading.panels.yaml`.

## What the Trading lens reads

The `trading:` section of `trading.yaml`: `people` (who is which trader or desk head), `match-records` (fall back to a trader record whose id or name is the
person's), `live-statuses` (the trade statuses that count in DV01, top lists and the check: NEW, VALIDATED, AMENDED), `limit-days` (5), `pnl-var-days` (60)
and `max-rows` (20,000 trade valuations per date for a scope; more is shown as partial). Scoping chooses what a landing shows; it never widens access.

## Built from the proposals

| Proposal | What exists |
|---|---|
| The scenario matrix in the lens | the `smat` item of the Risk menu in both lenses |
| Backtesting on the bank's P&L | the `backtest` Home panel and the `backtesting` menu item; the regulatory guide describes the test |
| What changed and why | the `changes` Home panel and the `var-explain` menu item |
| Position sensitivities: contract, loader, ladders | the `position-sensitivity` and `risk-factor` kinds, the `sens` menu item and the DV01 ladder |
| The cube core and ladders | the `mr-cube` engine (`engines/mr-cube.yaml`), the pivot engine and the risk measure provider |
| Recently opened | the `activity` Home panel |
| The risk-manager, trader, desk-head, risk-officer, credit-officer, quant and risk-controller views | the seven role Homes above |
| Regulatory capital SA (SBM, DRC, RRAO) | the `frtb-sa` engine; the MR cube offers SBM per cell (`sbm-max-cells`) |
| The counterparty exposure pivot | the `ccr` pivot preset (`/pivot?preset=ccr`) |

## Mock-ups

`docs/lenses/mockups/<name>/` holds the design pictures: `risk`, `trading`, `trading-blotter`, `var`, `var-layout`, `var-matured`, `parametric-var`,
`frtb-sa`, `fva`, `saccr`, `risk-factors` (screens that exist in some form), and `mr-cube`, `ccr-cube`, `cro`, `cio` (the proposals of
[PROPOSALS.md](../../../docs/lenses/PROPOSALS.md)). A mock-up is a design, not a screenshot of the product.
