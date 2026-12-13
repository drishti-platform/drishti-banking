<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking 1.2.1: release notes

Release date: 2026-12-13.

Drishti Banking 1.2.1 is a patch of 1.2.0: it runs on Drishti framework i10b (`v2.9.11.i_10b`) with Drishti Risk 0.2.6, Drishti Rūpaka 0.10.0 and Elements 4.0.1, as 1.2.0 did. The Standard figures are unchanged (the bank's VaR 167,372,692 and ES 210,131,972 on the acceptance data).

## What changes for users

- **The Tail point on the VaR page.** Beside Parametric, choose Standard (the official figure) or Smoothed, with the decay λ under Advanced (0.20 to 0.80, starting at the setting). Smoothed shows on every panel, with the badge "Smoothed — not the official VaR"; the link (`tp`, `td`) and the exports carry it. Captures, the what-if, Explain and limit use stay official. It is never saved to your settings. See VAR_GUIDE section 18.1a.
- The VaR / ES history of a Smoothed view is a replay of today's members against today's smoothed VaR (labelled "Smoothed replay"), never the official records.
- Correction: the 1.2.0 notes named the VaR pages for the smoothed tail point; 1.2.0 offered it on the market-risk lens and the Playground only.

## What changes for operators

- The VaR API's `GET /status` says `tailDecay`, `tailDecayMin` and `tailDecayMax`; a smoothed answer's `lens` names `rankRule` and `tailDecay`. No setting changes. Rebuild, pack and install as for any Banking version (`tools/app.py build`, `pack`, `install`).

## Known issues

- **Fourteen framework-mechanism tests left Banking in i10a, and still do** (list: `tests/DECISIONS.tsv`); two landed in the framework and twelve are covered only through Banking's packaged server.
- **Two currencies at once on the VaR and market-risk pages:** the second request is refused with HTTP 503 (`DRS-1022`) while the 256 MB market-risk budget is full; retry.
- **The first VaR backtest of the whole bank can take over 20 s** on a busy server.
- **The stored counterparty copy still counts matured trades:** live trades past their maturity count in no derived total, while the stored counterparty copy still counts them, so the two differ (about 0.4% today) and the gap grows as trades mature. This is the pre-existing rule, unchanged since i9f.

The versions that go together:

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i10b | `v2.9.11.i_10b` |
| Drishti API | 0.10.0 | `v0.10.0` |
| Drishti AI | 0.9.0 | `v0.9.0` |
| Drishti Platform Engines | 0.3.0 | `v0.3.0` |
| Rachana | 1.8.0 | `v1.8.0` |
| Drishti Elements | 4.0.1 | `v4.0.1` |
| Drishti Lake | 0.9.6 | `v0.9.6` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.3.0 | `v1.3.0` |
| Drishti Rūpaka | 0.10.0 | `v0.10.0` |
| Drishti Banking | 1.2.1 | `v1.2.1` |
| Drishti Risk | 0.2.6 | `v0.2.6` |
| Drishti Genomics | 0.1.3 | `v0.1.3` |

# Drishti Banking 1.1.0: release notes

Release date: 2026-12-11.

Drishti Banking 1.1.0 runs on Drishti framework i10a (`v2.9.11.i_10a`), the structure release, with Drishti Risk 0.2.5 and Drishti Rūpaka 0.9.0 (required: `rupaka >=0.9 <2`). The figures are held: VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972 on the stack's data, on one node and on three.

## What changes for users

- Every page, command, lens and figure is as in 1.0.0. The BI pages (reports, boards, Python visuals) are Rūpaka's: Banking installs its console part beside its own.

## What changes for operators

- `tools/app.py install` installs Rūpaka's console part (from `DRISHTI_RUPAKA_HOME`); `tools/app.py demo-lake` builds the demo lake from Banking's data; `deploy/stack/banking-stack.yaml` is the cluster file (`lake: demo`).
- The revision is `2.9.11.i10a` (`.mvn/maven.config`); a 1.0.0 package does not load on i10a: rebuild and install it. Upgrade: see [docs/INSTALL.md](docs/INSTALL.md), [docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md) and, on Windows, [docs/WINDOWS_DEPLOYMENT_1.1.0.md](docs/WINDOWS_DEPLOYMENT.md).
- The example Sutras of `modules/banking/examples/rachana` are written at language level 1.6 (their ViewModels are identical to the 1.2 files').

## Known issues

- **Fourteen framework-mechanism tests left Banking in i10a** (list: `tests/DECISIONS.tsv`); two landed in the framework and twelve are covered only through Banking's packaged server.
- **Two currencies at once on the VaR and market-risk pages:** the second request is refused with HTTP 503 (`DRS-1022`) while the 256 MB market-risk budget is full; retry.
- **The first VaR backtest of the whole bank can take over 20 s** on a busy server.
- **The stored counterparty copy still counts matured trades:** live trades past their maturity count in no derived total, while the stored counterparty copy still counts them, so the two differ (about 0.4% today) and the gap grows as trades mature. This is the pre-existing rule, unchanged since i9f.

The versions that go together:

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i10a | `v2.9.11.i_10a` |
| Drishti API | 0.9.0 | `v0.9.0` |
| Drishti AI | 0.9.0 | `v0.9.0` |
| Drishti Platform Engines | 0.2.0 | `v0.2.0` |
| Rachana | 1.7.0 | `v1.7.0` |
| Drishti Elements | 3.8.1 | `v3.8.1` |
| Drishti Lake | 0.9.5 | `v0.9.5` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.2.2 | `v1.2.2` |
| Drishti Rūpaka | 0.9.0 | `v0.9.0` |
| Drishti Banking | 1.1.0 | `v1.1.0` |
| Drishti Risk | 0.2.5 | `v0.2.5` |
| Drishti Genomics | 0.1.2 | `v0.1.2` |

Known items of i10a (all products): some Python tools tests that start a JVM are load-sensitive (they pass alone); the Rūpaka standalone host is not in i10a (Rūpaka 0.9.0 is the `rupaka` module);
twelve framework mechanisms are covered only through Banking's tests; the Analytics engine is off by default until measured; the cluster Net tests are parked for Drill B (the final i10).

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
