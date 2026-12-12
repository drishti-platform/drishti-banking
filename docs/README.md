<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking: documents

The documents of the application. The framework's documents (architecture, the framework guides, its settings) are the framework's own;
this repository holds everything about banking and trading. The module's Help (the six guides below)
reaches the framework's Help at run time, through the module, and shows only where the module is installed and on.

## Install and operate

| Document | What it is |
|---|---|
| [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md) ([PDF](DEPLOYMENT_GUIDE.pdf)) | prerequisites, build against the framework SDK, install, configure, start with the framework, verify with `doctor --acceptance`, upgrade, roll back; Linux, Windows, macOS |
| [QA_GUIDE.md](QA_GUIDE.md) ([PDF](QA_GUIDE.pdf)) | the test suites, the drill's parts, the golden figures, what green looks like, reporting a failure |
| [WINDOWS_DEPLOYMENT_1.1.0.md](WINDOWS_DEPLOYMENT_1.1.0.md) ([PDF](WINDOWS_DEPLOYMENT_1.1.0.pdf)) | the numbered Windows walkthrough, PowerShell only, no `.exe`: Rūpaka, Risk, Banking, install, the demo lake, one node and the cluster, the acceptance figures, the QA list |
| [IDE_GUIDE.md](IDE_GUIDE.md) | IntelliJ IDEA, PyCharm and VS Code: the checked-in launchers, build, run and debug against a framework install |
| [INSTALL.md](INSTALL.md) | build, pack and install the application into a framework folder |
| [UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md) | move a running single install to the framework and the application: backup, upgrade, install, `plugins.dirs`, the upgrade report, start, verify, roll back |
| [SETTINGS.md](SETTINGS.md) | every setting of the application, generated from its files (`python3 tools/settings_reference.py`) |
| [plans/I9F_CARRY_IN.md](plans/I9F_CARRY_IN.md) | the open items carried from this release into the next, one row each: test id, cause, decision |

## Guides

| Guide | What it covers |
|---|---|
| [BANK_DATA_GUIDE.md](../modules/banking/guides/BANK_DATA_GUIDE.md) | the trading and bank data: kinds, loading, the data contracts in practice |
| [VAR_GUIDE.md](../modules/banking/guides/VAR_GUIDE.md) | market risk: VaR, expected shortfall, the playground, hierarchies |
| [REGULATORY_VAR_REPORTING.md](../modules/banking/guides/REGULATORY_VAR_REPORTING.md) | regulatory reporting of VaR to cell level |
| [EXPOSURE_GUIDE.md](../modules/banking/guides/EXPOSURE_GUIDE.md) | counterparty exposure, netting sets, collateral, the pre-deal check |
| [FRTB_SA_GUIDE.md](../modules/banking/guides/FRTB_SA_GUIDE.md) | the FRTB standardised approach |
| [SIMM_GUIDE.md](../modules/banking/guides/SIMM_GUIDE.md) | initial margin, SIMM |

## Loading data

| Page | What it covers |
|---|---|
| [trade](../modules/trading_systems/docs/bring-your-data/trade.md), [load-positions.md](loads/load-positions.md), [load-portfolio.md](loads/load-portfolio.md) | trades, positions and portfolios |
| [Banking risk guides](../modules/banking/docs/bring-your-data/README.md) | one Bring your data guide per risk kind (the JSON Lines shape, the three ways to load it, the checks, the errors), generated from the contracts |
| [load-scenario-pv.md](loads/load-scenario-pv.md) | the scenario present-value files: the PVF CSV converter that writes the `scenario-set`, `fx-scenario` and `scenario-pv` guides' files |
| [load-csv-counterparty.md](loads/load-csv-counterparty.md), [load-csv-limits-and-factors.md](loads/load-csv-limits-and-factors.md), [load-csv-sensitivities-and-pnl.md](loads/load-csv-sensitivities-and-pnl.md) | the CSV converters of the counterparty, limit, factor, sensitivity, valuation and desk P&L kinds (each kind's own guide is in the list above) |
| [mrloader.md](loaders/mrloader.md) | the market-risk loader's command line |

## Reference and design

| Document | What it is |
|---|---|
| [FRTB.md](../modules/banking/docs/contracts/FRTB.md), [SIMM.md](../modules/banking/docs/contracts/SIMM.md) | the data contracts of the two capital measures |
| [risk.md](../modules/banking/docs/knowledge/risk.md) | the risk knowledge pages the assistant reads |
| [23-the-risk-lake-on-iceberg.md](tutorials/23-the-risk-lake-on-iceberg.md) | tutorial: the risk lake on Iceberg |
| [DRISHTI_RISK_DESIGN.md](plans/DRISHTI_RISK_DESIGN.md), [COUNTERPARTY_ENGINES.md](plans/COUNTERPARTY_ENGINES.md) | the engines' design |

The pack data contracts under `contracts/packs` and `plans/contracts`, the lens mock-ups under `lenses/mockups` and the architecture examples under
`architecture` are the working material of the modules and are read from the files.

## Guards of these documents

`python3 tools/check_docs.py` checks that every relative link and image resolves (and a `#fragment` names a heading), that every source and
document file carries the copyright header, and that no document carries an unfinished marker, a link into a checkout on a disk, or is left
unlinked. `tools/test_docs_guards.py` runs it, and checks that `SETTINGS.md` is what the files say.
