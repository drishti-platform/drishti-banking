<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking 1.6.0: release notes

Release date: 2026-12-29. Runs on Drishti framework i13 (`v2.9.11.i_13`, kernel API level 1.1) with Drishti Risk 0.6.0 and Rūpaka 0.13.0. The figures of the shipped sample are unchanged (acceptance VaR 99% 167,372,692, ES 97.5% 210,131,972). The full list is in [CHANGELOG.md](CHANGELOG.md).

## What a site checks before upgrading

- **VaR is closed by default.** A role that opens VaR and has no entry in `drishti.var.access` sees no node, on every page, route, file, live view, Ask and official record, and is told why in words. Give each role that reads VaR its nodes (for the whole bank: `drishti.var.access.<role>[MGMT~BANK]=positions`), or set `drishti.module.banking.var.access-default: all` to keep the earlier behaviour. At start the server logs one warning naming each such role, and Admin → Health lists them.
- **Exposure what-if and the pre-deal check need the SA-CCR module.** Banking keeps no SA-CCR table of its own: the `addon` what-if and the pre-deal check ask the SA-CCR module (`sa_ccr_py`), as the person asking, and give the same figures as before, to the bit. Without the module they answer 503 in words that name it; everything else in exposure works as before. The supplied SA-CCR figures are shown by the module's page.
- **VaR dates are built ahead on a server, not on a laptop.** `drishti.module.banking.var.build-ahead` (`auto`, `on`, `off`): `auto` builds the hot window of VaR dates ahead on a server's heap (8 GB or more); a person who asks for a date still being built sees **Preparing** and the page asks again by itself. On a cluster each date is built by one member, and the official VaR capture at start runs on one member.

## What changes for users

- A record that cannot be used no longer stops a VaR date: both VaR routes leave out the same rows, count them and name the first with the reason.
- A role that may not open VaR is refused in words (403) on the engine route, before the engine is asked.
- The exposure guide points to the Large exposures module (`large_exposures_py`: OSFI B-2 concentration against Tier 1).

## Upgrade

Rebuild, pack and install the module as for any Banking version (the kernel API level of i13 is 1.1). Install `sa_ccr_py` (and `large_exposures_py` if you read concentration) with `module install`.

# Drishti Banking 1.5.1: release notes

Release date: 2026-12-20. A patch of 1.5.0 (framework i12, Drishti Risk 0.5.0, Rūpaka 0.12.0); the console only, no figure changes, no upgrade steps beyond rebuilding and installing the module.

- **A tidier VaR page.** The VaR and ES cards each keep only their own Explain (**Explain VaR ›**, **Explain ES ›**). The actions that were repeated on both cards, **What if ›**, **Playground ›**, **Scenario matrix ›** and **↓ XLSX**, now appear once, in the toolbar beside **Backtest ›** and **MR cube ›**; each acts on the scope on screen, as before. On a narrow screen the toolbar wraps.

# Drishti Banking 1.5.0: release notes

Release date: 2026-12-20. Runs on Drishti framework i12 (`v2.9.11.i_12`) with Drishti Risk 0.5.0 and Rūpaka 0.12.0.

## Upgrade from 1.4.0

Rebuild, pack and install the module with the Drishti Risk engines it pins, on a Java 25 framework with kernel API 1.0. What to check:

1. **Java 25.** The module is built for Java 25 and does not run on Java 21; the test JVMs take `--enable-native-access=ALL-UNNAMED`.
2. **Status answers lose four fields.** `tier.diskDates` and `tier.maxDiskBytes` (`GET /api/v1/risk/var/status` and `/risk/exposure/status`), `tier.keepOnShutdown` (both) and `tier.closeGraceSeconds` (VaR) are gone, not null. The node's hot memory owns the disk limits: read the cap and the free-space floor from `GET /api/v1/admin/hot/budgets` (`diskMaxGb`, `diskMinFreePct`).
3. **Hot-file settings are not shipped.** `drishti.var.tier.dir`, `.disk-dates`, `.max-disk-gb`, `.keep-on-shutdown` and the exposure equivalents (`drishti.ccr.exposure.hot-folder`, `.disk-dates`, `.max-disk-gb`, `.keep-on-shutdown`) are gone from the shipped files. A node that did not set them changes nothing; a site that still sets one is told at start what replaces it.
4. **A bad input row stops the date.** The engines refuse a date with a vector row they cannot use (`DRS-5203` for VaR; the inconsistent-run refusal on every exposure route), and the message names the row and the trade. Trades that fail in their pricer are left out and counted: `provenance.failed` (VaR), `provenance.failedTrades` and `provenance.intake.failed` (exposure); `null` means not read.
5. **FRTB-SA parameter files** are the ones Drishti Risk carries; `drishti.module.banking.frtb.parameters-dir` (`DRISHTI_FRTB_PARAMETERS`) is blank as shipped. The files' SHA-256 in an answer changes once; figures do not.
6. **`simmBucket`** is gone from `/api/v1/risk/risk-factors`.
7. **Every module outside the Drishti repositories must be rebuilt** for kernel API 1.0.

# Drishti Banking 1.4.0: release notes

Release date: 2026-12-17. ISDA SIMM is removed from the platform. Pairs: Banking 1.4.0 needs **Drishti Risk 0.4.0** (`v0.4.0`, pinned in `pom.xml`) and **Drishti framework i11.3 (`v2.9.11.i_11.3`) or later**, because the demo lake and the pack drop the SIMM contracts together. Rūpaka 0.11.0 and Elements 4.1.0 are unchanged.

**Removed.** The `simm` engine (`DRISHTI_SIMM_ENABLED`), the routes `/simm`, `/play/simm`, `/api/v1/risk/simm*` and `/api/v1/simm`, the words SIMM, SIMMP and PLAY SIMM, their menu items, Help pages and the SIMM guide, the settings `drishti.module.banking.simm.*`, the kinds `simm` and `simm-parameters` of the counterparty-risk pack and the lake tables `collateral.simm*`, the netting-set field `SIMM`. The engine count is 5 and the Risk menu column "Capital and margin" is "Capital". Help slugs are renumbered (`module-banking-6` is the correlations guide). Exposure, pre-deal, what-if, VaR, ES and FRTB-SA are unchanged; the acceptance figures (VaR 167,372,692 and ES 210,131,972) are unchanged.

**Retired, kept for compatibility, removed in i12.** The market-risk columns `SIMM_RISK_CLASS`, `SIMM_BUCKET`, `SIMM_LABEL1` and `SIMM_LABEL2` (now optional: accepted, ignored), the API field `simmBucket` of `/api/v1/risk/risk-factors` (always null), and the error codes DRS-5331, DRS-5333 and DRS-5336 (no longer raised; no Drishti API release in this patch). Existing lake folders `collateral/simm*` stay where they are (a lake is never deleted); nothing reads them.

# Drishti Banking 1.3.1: release notes

Release date: 2026-12-16. A patch of 1.3.0 (framework i11, Drishti Risk 0.3.0, Rūpaka 0.11.0); no figure changes, no upgrade steps beyond rebuilding and installing the module.

- **The VaR Explain Workbook download works again, from the card.** The old link pointed at a console route retired in i9e and answered 404. The VaR and ES cards now carry one row of actions: What if, Explain, Playground, Scenario matrix and Download XLSX (the module proxy path `/m/banking/api/var/explain.xlsx`). Playground and Scenario matrix moved from the page's header strip, What-if from the toolbar; the Explain panel no longer lists the workbook item. The matured-items "more" link had the same retired-route fault and is fixed.
- Download XLSX is the VaR workbook of the scope on the page's date and confidence; on the ES card its title says so. The underlined Explain links come with framework i11.2; 1.3.1 also runs on i11 and i11.1.

# Drishti Banking 1.3.0: release notes

Release date: 2026-12-15.

Drishti Banking 1.3.0 runs on Drishti framework i11 (`v2.9.11.i_11`) with Drishti Risk 0.3.0, Drishti Rūpaka 0.11.0 and Elements 4.1.0. The Standard figures are unchanged: every finance formula now comes from Drishti Quant (Risk's `risk-quant`), and the golden cross-check held on every vector before Banking's own copies were removed.

## Upgrade from 1.2.1

Three renames reach an existing install. The release gate proves the upgrade on a copy of an i10b install with no manual step.

- **IDX is RIX.** The rate index mnemonic of the example finance pack is now `RIX`. `IDX` stays the index-membership command of the us-equities pack, so with both packs loaded there is no longer a clash.
- **`bi/` is `rupaka/`.** The module's folders called `bi/` are `rupaka/` (the files are unchanged); its tables are under `modules/banking/tables/`.
- **The Aerospike record layout is retired.** The Aerospike examples are a Drishti Lake: `risk-store.yaml` (market risk) and the new `credit-store.yaml` and `collateral-store.yaml` (counterparty risk) use `plugin: aerospike` and the lake file `modules/banking/examples/lakes/bank-aerospike.yaml`, with the hosts from `DRISHTI_AEROSPIKE_HOSTS`. Reload those examples through the Lake loader; the old loader and `--ttl-days` are gone (retention is the lake's row retention).

Rebuild, pack and install the module as for any Banking version; a 1.2.1 package does not load on i11.

## What changes for users

- Every figure of the VaR, expected shortfall, exposure, SIMM and FRTB pages is as in 1.2.1; the refusals keep their codes and words.
- The PostgreSQL examples are a Drishti Lake too (`connectors/examples/postgres/`, lake file `bank-postgres.yaml`), loaded by the Lake loader.
- `drishti.py data load --trades` works on a Banking-only install: the module brings its own demo-rows generator (at most 10,000 trades unless `DRISHTI_DEMO_MAX_TRADES` says more).

## What changes for operators

- Kept images of the market-risk and counterparty engines follow one host-wide cap with 60 dates; the market-risk engine pre-warms the five newest dates nightly at 02:30 America/New_York (`DRISHTI_MARKET_RISK_PREWARM_DATES`, `_CRON`, `_ZONE`; 0 dates turns it off). A build streams its rows to the kept disk, so a large book no longer needs the heap.
- The console test stacks' variables are `DRISHTI_RUPAKA_*` (were `DRISHTI_BI_*`).

## Known issues

- Known issue: on a Banking checkout the demo data tools `tools/pvgen/morning.py`, `intraday.py` and `publish_kafka.py` stop with "No such file or directory: .../data/testdata/testdata.yaml" unless `--testdata` names the application's test data folder (`<app-home>/testdata`, made by `python3 tools/app.py install`). Servers, loads and the VaR screens are not affected. The default is corrected in the next release.
- **Fourteen framework-mechanism tests left Banking in i10a, and still do** (list: `tests/DECISIONS.tsv`); twelve are covered only through Banking's packaged server.
- **Two currencies at once on the VaR and market-risk pages:** the second request is refused with HTTP 503 (`DRS-1022`) while the 256 MB market-risk budget is full; retry.
- **The first VaR backtest of the whole bank can take over 20 s** on a busy server.

The versions that go together:

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i11 | `v2.9.11.i_11` |
| Drishti API | 0.11.0 | `v0.11.0` |
| Drishti AI | 0.9.1 | `v0.9.1` |
| Drishti Platform Engines | 0.4.0 | `v0.4.0` |
| Drishti Math | 0.2.0 | `v0.2.0` |
| Rachana | 1.9.0 | `v1.9.0` |
| Drishti Elements | 4.1.0 | `v4.1.0` |
| Drishti Lake | 0.10.0 | `v0.10.0` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.4.0 | `v1.4.0` |
| Drishti Rūpaka | 0.11.0 | `v0.11.0` |
| Drishti Banking | 1.3.0 | `v1.3.0` |
| Drishti Risk | 0.3.0 | `v0.3.0` |
| Drishti Genomics | 0.1.4 | `v0.1.4` |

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
