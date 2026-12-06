<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking 1.0.0: release notes

Drishti Banking is the banking application of Drishti: market risk (VaR, expected shortfall, FRTB SA, SIMM), counterparty exposure, the trading-system
source modules (Endur, Calypso, Murex, WSS, SwapOne, ICI), the console part and the Drishti Risk engines. It runs on Drishti framework i9e
(`v2.9.11.i_9e`) with Drishti Risk 0.2.3.

## What changes for users

- Banking is a separate application. Every page, command, lens and figure of the banking install is as before; the framework alone no longer shows any
  banking page, command, lens or Help page.
- The figures are held: VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972 on the stack's data, through `varcli` and `doctor --acceptance`.

## What changes for operators

- Install it into the framework folder: `check`, `build`, `pack`, `install` of `tools/app.py` ([docs/INSTALL.md](docs/INSTALL.md)); set `plugins.dirs`
  to the console plugin folder; select `distribution/drishti.banking.yaml`.
- A running single install moves with [docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md); the data folder, the lakes and the
  identity database are not touched, and the document ends with the way back.
- Site files once edited in place are reported at every start (`module resources, upgrade: ...`, Admin -> Health): move the change to the override
  folder or delete the identical copy.
- The `DRISHTI_VAR_*` environment variables are retired: use `DRISHTI_MODULE_BANKING_VAR_CONFIDENCE`, `..._VAR_ES_CONFIDENCE`,
  `..._VAR_TEN_DAY_METHOD`, `..._VAR_WINDOW`, `..._VAR_REPORTING_CURRENCY`, `..._VAR_ROUTE` and `..._VAR_CONSUMERS_ROUTE`. A retired name that is still
  set stops the start and the refusal names its replacement. The full list is [docs/SETTINGS.md](docs/SETTINGS.md).

## Known issues

- [Rows of `docs/plans/I9F_CARRY_IN.md` at the freeze: test id, cause, decision.]
