<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking 1.0.0: release notes

Release date: 2026-12-09, on Drishti framework `v2.9.11.i_9f`.

Drishti Banking is the banking application of Drishti: market risk (VaR, expected shortfall, FRTB SA, SIMM), counterparty exposure, the trading-system
source modules (Endur, Calypso, Murex, WSS, SwapOne, ICI), the console part and the Drishti Risk engines. It runs on Drishti framework i9f
(`v2.9.11.i_9f`) with Drishti Risk 0.2.4.

## What changes for users

- Banking is a separate application. Every page, command, lens and figure of the banking install is as before; the framework alone no longer shows any
  banking page, command, lens or Help page.
- The figures are held: VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972 on the stack's data, through `varcli` and `doctor --acceptance`.

## What changes for operators

- Install it into its own folder: `check`, `build`, `pack`, `install` of `tools/app.py` ([docs/INSTALL.md](docs/INSTALL.md)) write the application's folder and `banking.ini`; set `plugins.dirs`
  to the console plugin folder and start with `--app banking`.
- A running single install moves with [docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md); the data folder, the lakes and the
  identity database are not touched, and the document ends with the way back.
- Site files once edited in place are reported at every start (`module resources, upgrade: ...`, Admin -> Health): move the change to the override
  folder or delete the identical copy.
- Retired settings: none are new. `modules/banking/module.yaml` lists 20 retired keys (17 since i7b, the three route keys since i8); a site that sets one
  stops the start and the refusal names the key to use (`DRISHTI_MODULE_BANKING_VAR_CONFIDENCE`, `..._VAR_ES_CONFIDENCE`, `..._VAR_TEN_DAY_METHOD`,
  `..._VAR_WINDOW`, `..._VAR_ROUTE` and so on). **`DRISHTI_VAR_*` as a family is not retired**: `DRISHTI_VAR_REPORTING_CURRENCY`,
  `DRISHTI_VAR_ROUTE` and `DRISHTI_VAR_CONSUMERS_ROUTE` are placeholders of `modules/banking/engines/var.yaml` (lines 26-29), and the engine switches and
  tuning variables of that file (`DRISHTI_VAR_ENABLED`, `DRISHTI_VAR_TIER`, `DRISHTI_VAR_MEMORY_MB` and the others in [docs/SETTINGS.md](docs/SETTINGS.md))
  are read as before; the module-key form (`DRISHTI_MODULE_BANKING_VAR_REPORTING_CURRENCY`, ...) also works.

## Known issues

- **Two currencies at once on the VaR and market-risk pages:** when two requests for different currencies need a book at the same moment and the 256 MB market-risk budget is full, the second is refused with HTTP 503 (`DRS-1022`, "held by running calls"). Retry it; it succeeds once the first finishes.
- **The first VaR backtest of the whole bank can take over 20 s** on a busy server.
- **Guide addresses in the about text:** the about text of the market-risk and counterparty-risk kinds names the six guides by their earlier Help addresses (`docs-guides-var-guide`, `docs-guides-exposure-guide`, ...). The guides are in the Help centre through the Banking plugin; no figure and no page is affected. The list is in `docs/plans/I9F_CARRY_IN.md` (row C1).
