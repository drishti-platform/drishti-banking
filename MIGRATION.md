<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Upgrading to 1.5.0

Rebuild, pack and install the module with the Drishti Risk engines it pins, on a Java 25 framework with kernel API 1.0. What to check:

1. **Java 25.** The module is built for Java 25 and no longer runs on Java 21; the test JVMs take `--enable-native-access=ALL-UNNAMED`.
2. **Status answers lose four fields.** `tier.diskDates` and `tier.maxDiskBytes` (`GET /api/v1/risk/var/status` and `/risk/exposure/status`), `tier.keepOnShutdown` (both) and `tier.closeGraceSeconds` (VaR) are gone, not null. The node's hot memory owns the disk limits: read the cap and the free-space floor from `GET /api/v1/admin/hot/budgets` (`diskMaxGb`, `diskMinFreePct`).
3. **Hot-file settings are no longer shipped.** `drishti.var.tier.dir`, `.disk-dates`, `.max-disk-gb`, `.keep-on-shutdown` and the exposure equivalents (`drishti.ccr.exposure.hot-folder`, `.disk-dates`, `.max-disk-gb`, `.keep-on-shutdown`) are gone from the shipped files. A node that did not set them changes nothing; a site that still sets one is told at start what replaces it.
4. **A bad input row stops the date.** The engines refuse a date with a vector row they cannot use (`DRS-5203` for VaR; the inconsistent-run refusal on every exposure route), and the message names the row and the trade. Trades that fail in their pricer are left out and counted: `provenance.failed` (VaR), `provenance.failedTrades` and `provenance.intake.failed` (exposure); `null` means not read.
5. **FRTB-SA parameter files** are the ones Drishti Risk carries; `drishti.module.banking.frtb.parameters-dir` (`DRISHTI_FRTB_PARAMETERS`) is blank as shipped. The files' SHA-256 in an answer changes once; figures do not.
6. **`simmBucket`** is gone from `/api/v1/risk/risk-factors`.
7. **Every module outside the Drishti repositories must be rebuilt** for kernel API 1.0.

# Upgrading to 1.4.0 (SIMM removed)

Rebuild, pack and install the module with Drishti Risk 0.4.0 on framework i11.3 or later (an older framework still loads the `simm` contracts of the demo lake). Nothing else is needed: the `simm` engine, routes, words, menu items and settings are gone, and a setting `drishti.module.banking.simm.*` left in a settings file is ignored. The market-risk columns `SIMM_*`, the API field `simmBucket` and the codes DRS-5331, DRS-5333 and DRS-5336 are retired (accepted, ignored, removed in i12).

# Moved from the framework (i9e package P3)

Source: framework branch `i9e/genomics-out` (worktree `i9e/banking-out`), `modules/banking`, `modules/trading-systems`, `drishti-console/plugins/banking` and the
files listed below. The framework keeps its copy: nothing is deleted before G-app is green (package P8).

## Data checksums (the G-data proof)

SHA-256 of every moved file, taken from the framework tree before the copy and checked again in this repository after it:
**3,623 files compared, 0 differences, 0 missing.** The lists are in the repository (`sha256sum -c` format, paths relative to the repository root):

| List | Files | SHA-256 of the list |
|---|---|---|
| `testdata/CHECKSUMS.sha256` (market-risk, trades, counterparty-risk) | 1,215 | `0c537408c366653c696c9445c91cf846e7c0dd97567a42893ca7838cbb300730` |
| `checksums/moved-files.sha256` (every other moved file: module data, packs, golden shapes, snapshots, answers, edited trade files, code) | 2,414 | `964edbe2f975107ef08c60e9f642586818b230f869265e966a5b4db920ca4c0e` |

Check: `sha256sum -c testdata/CHECKSUMS.sha256 && sha256sum -c checksums/moved-files.sha256` from the repository root, and against the framework tree
with each path mapped by the table below (the framework paths of the test data are `data/testdata/<folder>/...`). The golden inputs among them: every
file of `tests/it/src/test/resources/shapes/**` (route shapes), `tests/console/snapshots/**`, `tests/console/answers/**`, `modules/*/data/**`,
`modules/*/packs/**/samples`, `tools/testdata/edited/trade-*.jsonl`. `testdata/testdata.yaml` is the one derived file (the 31 banking rows of the framework's
`data/testdata/testdata.yaml`); it is not in the lists.

The built lake's table checksums (G-data's second half) are compared in package P5, against the reference taken in P0.

## Where each moved item came from and went (files, size)

| Destination | Files | Size |
|---|---|---|
| `config` | 15 | 0.0 MB |
| `console-plugin` | 63 | 0.7 MB |
| `distribution` | 1 | 0.0 MB |
| `docs/architecture` | 40 | 4.4 MB |
| `docs/contracts` | 5 | 0.5 MB |
| `docs/how-it-fits` | 3 | 0.3 MB |
| `docs/img` | 1 | 0.2 MB |
| `docs/knowledge` | 1 | 0.1 MB |
| `docs/lenses` | 80 | 9.0 MB |
| `docs/loaders` | 1 | 0.0 MB |
| `docs/loads` | 7 | 0.1 MB |
| `docs/plans` | 14 | 0.6 MB |
| `docs/tutorials` | 20 | 0.0 MB |
| `modules/banking` | 788 | 10.9 MB |
| `modules/trading-systems` | 503 | 13.3 MB |
| `run-configs` | 1 | 0.0 MB |
| `testdata` | 1215 | 160.4 MB |
| `testing/connectors` | 66 | 0.0 MB |
| `tests/console` | 169 | 6.7 MB |
| `tests/it` | 225 | 1.2 MB |
| `tests/server` | 116 | 1.1 MB |
| `tests/tools` | 36 | 0.4 MB |
| `tools/bench` | 4 | 0.1 MB |
| `tools/ccr` | 2 | 0.0 MB |
| `tools/docs` | 5 | 0.0 MB |
| `tools/loaders` | 85 | 0.6 MB |
| `tools/packgen` | 127 | 1.1 MB |
| `tools/pvgen` | 8 | 0.1 MB |
| `tools/samplegen` | 19 | 0.1 MB |
| `tools/testdata` | 3 | 0.1 MB |

| Framework path | Repository path |
|---|---|
| `modules/banking`, `modules/trading-systems` | same |
| `drishti-console/plugins/banking` | `console-plugin/banking` |
| `drishti-console/web/static/elements/drishti-risk` | `modules/banking/elements/drishti-risk` |
| `data/testdata/{market-risk,trades,counterparty-risk}` | `testdata/...` |
| `config/distributions/drishti.risk.yaml` | `distribution/drishti.risk.yaml` |
| `config/modules/banking.yaml`, `config/homes/core/risk-controller.*`, `config/connectors.examples/*/risk-store.yaml` | same |
| `config/ui-kit/fragments/risk-links.*` | `modules/banking/ui-kit/fragments/` (packed in the package; the framework reads a module's `ui-kit/` through its module-resources resolver) |
| `tools/packgen/{banking,var,ccr,sensitivity,trades}`, `tools/pvgen`, `tools/samplegen`, `tools/ccr` | same |
| `tools/bench/{trades,var_bench,vargen,test_bench_trades}.py`, `tools/docs/{shots/_risk,_var,var,varskip; trading_products}.py`, `tools/testdata/edited/trade-*` | same |
| `testing/drishti-modules-it` (pom, shapes, harness: PackagedServer, SideBySide, BehaviourDiff, RouteShapes, BootedPackages, ExposureHomesSideBySide; tests tagged banking or trading-systems) | `tests/it/` |
| `testing/connectors/{var-*,mr-cube-off,exposure-*,hierarchy-column-missing,recent-store-api,trading-sutra-next-equivalence}` | `testing/connectors/` |
| `kernel/drishti-server` tests tagged banking or trading-systems | `tests/server/`; the tagged tests of other framework projects (`kernel/*`, `plugins`, `compute`, `deploy`) under `tests/server/other/<framework path>` |
| `drishti-console/tests` tagged files, risk helpers, snapshots, answers, contracts, shadow sutras | `tests/console/` |
| `tools/**` tests tagged banking or trading-systems | `tests/tools/` |
| `docs/contracts/{FRTB,SIMM}.md`, `packs/{counterparty-risk,market-risk,trading}.md`; the risk, trading, CCR, FRTB, SIMM, VaR lens mock-ups; var-playground, stress-window, ro1-var-change mock-ups; the `DRISHTI_RISK_DESIGN`, `COUNTERPARTY_ENGINES` plans and the contract plans; `docs/knowledge/risk.md`; tutorial 23 and its desk, trade and counterparty data | `docs/...`  |

History kept for everything except the three test-data folders (one import commit). Not copied: the six guides and Help live in `modules/banking/guides` and
`modules/banking/docs` (they moved with the module).

## Still open (for P4 to P8)

- **Build (P4, done):** root `pom.xml` (parent `drishti-parent` from the framework's SDK repository at the exact `-Drevision` of `.mvn/maven.config`), module poms re-parented to it, `tools/app.py`, `distribution/drishti.banking.yaml`, `tests/test_start.py`, `tests/test_pin.py`.
- **Risk engine pin (P4, copied here; P8 removes the framework's):** `drishti.risk.version` 0.2.3 and `drishti.risk.home` are in this root pom; `install-risk-engines` is `tools/app.py install-risk-engines`. **P8 must delete from the framework:** `drishti.risk.version` and `drishti.risk.home` (root `pom.xml`, the Drishti Risk comment above them) and the `install-risk-engines` antrun execution with its comment (`packaging/dist/pom.xml`). Not deleted yet.
- **Shared framework code the moved tools import**: `tools/packgen/common`, `tools/packgen/{childkinds,readme,...}.py`, `tools/loaders/common`, `tools/module_layout.py`, `tools/testenv.py`, `drishti-console/tests/conftest.py` and helper modules
  (`rupaka_report_helpers.py` and similar) are not copied: the application runs against a framework checkout or install (`DRISHTI_FRAMEWORK`). Tests in `tests/console` and `tests/server/other` that need
  framework fixtures are re-pointed in P5/P7 (P6 decides each kernel-project test).
- **The doctor's golden figures** are in `config/acceptance.yaml`; the framework's `tools/doctor.py` and `test_doctor_acceptance.py` still hold them (P9).
- **Console bridge (P7, done):** the framework console's `plugins.dirs` (drishti-console/core/modules.py `configure`, listed in CONFIGURATION.md) names the folder `tools/app.py install-console` fills (`<framework>/console/plugins/banking`, with the Elements library under its `static/elements/drishti-risk`, so `/static/elements/drishti-risk/...` is served unchanged; the `/m/banking/elements` form waits for i9f). `tests/console/conftest.py` runs the framework's conftest and gives the console this repository's `console-plugin/` as `plugins.dirs`.
- **docs not moved**: the framework's generic mock-ups (admin-modules, bi-depth, navigation, menus, pivot-fields, ready-upload, virtual-tables, pack-designer, market, world), the stock-module load pages and contracts.

## Fixes after the start test (i9e)

The framework's `i9e/phase0` fix (a63ed8558c) is applied here: the unquoted YAML 1.1 key `on:` in `engines/ccr.yaml` and `engines/market-risk.yaml` is quoted (`"on":`), because the module host reads engine files as properties and refused banking at start; and the ten `tables/*.table.yaml` drop `from.connector` (conformance C9: a module binds no connector; the kind's own dataset resolves it). The checksum list and its hash above are updated for these 12 files.

## P6 and P7: tests (i9e)

`tests/DECISIONS.tsv` lists every banking-tagged test file with its class; `tests/FRAMEWORK_REMOVALS.txt` lists what the framework drops (staged, not committed: P8 commits it after G-app is green).

- **Java (P6), 114 files:** (a) the banking test `ShippedRoutesTest`, now in `tests/it` (it reads `modules/banking`); `PythonBiTest` and `PythonBiApiTest` are no longer tests of this repository (the in-process mechanism test `PythonBiApiTest` was deleted in the framework in i9e, `PythonBiTest` is not in `tests/it`); (b) 111 kernel tests that name banking or trading-systems only as fixture words stay in the framework (39 of them already moved to neutral fixtures: `sample`, `sample-pack`, `sample-official`, `alpha`/`beta`/`gamma`/`delta` source systems). `tests/server` is gone from this repository.
- **Python (P7), 149 files in `tests/console` and `tests/tools`:** all run here against the framework (`DRISHTI_FRAMEWORK`); 55 are banking tests (a), 94 are framework tests tagged by vocabulary (b) that stay in the framework too: the copies here can be dropped when P9 has re-pointed the framework's.

## Documents edited after the move (P12)

The guides, pack READMEs, load pages, contracts, plans and the tutorial linked into framework folders by relative paths that do not exist here; those
links are now plain text (a framework document is named, not linked), and 88 screenshots they show were copied from the framework (`docs/guides/img`,
`docs/tutorials/img`). The 46 documents whose text changed have their new SHA-256 in `checksums/moved-files.sha256`; the rest are as moved.
`tools/check_docs.py` guards links, headers and rot from here on.

## P5: tests/it on the pinned framework (i9e)

`tests/it` is a module of the root pom (`drishti-banking-it`, parent `drishti-banking-app`). Its test dependencies (`drishti-server` and its test jar,
`drishti-engine` test jar, `drishti-testkit`, `drishti-testroots`) come from the framework's SDK repository at the exact revision; nothing of the
framework's reactor is built or named by path. `mvn package` of the root compiles it; its tests run in `verify` (integration-test), after `app.py pack`.

- **The server under test** (`PackagedServer`): the exec jar of the framework install (`<framework>/lib/drishti-server-<revision>-exec.jar`), the install's
  stock `.dmod` packages with this repository's `banking` and `trading-systems` packages (`target/dmod`) in their place, and a first-party list of all of them
  written by the install's own packer (`target/modules-home`, the pre-integration-test step); the Risk engine JARs of the install's `lib/engines`
  (`app.py install-risk-engines`: the 0.2.3 pin) or `-Ddrishti.risk.jars`. The site `config/` is the framework's with this repository's `config/` files over
  it (not `acceptance.yaml`). Every start is checked by `ExpectedModules`: a refused package (banking stamped for another exec jar) fails the run with
  the refusal's reason.
- **The lake** (`tools/itlake.py`): one merged test-data folder, the framework's `data/testdata` folders but this repository's three, plus `testdata/`
  (`market-risk`, `trades`, `counterparty-risk`), and one `testdata.yaml` (the framework's stock datasets, then `testdata/testdata.yaml`'s 31); built by
  the framework's `lake demo --testdata <merged>` through its lake cache, keyed by both repositories' sources. Still read from the framework tree by
  its lake build (for P8): `tools/packgen/{banking,ccr,trades}`, `modules/trading-systems/packs/<system>` (`build_demo_lakes.py`), and the modules the
  resolver boots (the install's `modules/`).
- **The in-process tests** (Spring contexts: `server/*`, `packs/*`) run on the install's own kernel: the drishti-server jar inside the exec jar is put
  on the test class path in place of the SDK's (`target/install-kernel`), because the SDK repository's drishti-server jar is a later build of the
  same revision (build.time 15:24:54Z against the exec jar's 15:15:25Z on i9e-bout) and refuses packages packed for the exec jar ("module refused:
  banking ... built for kernel ..."): before this, 19 in-process classes ran with banking refused and passed without it. Framework follow-up: `build
  sdk --framework` should ship the jars of the exec jar's own build.
- **The repository view** (`Roots.view()`, `target/it-view`): links only, the framework's layout with this application in it (site config with
  `distribution/` added, this repository's two modules beside the framework's others, the merged test data, the framework's docs, examples, console,
  tools, lib), for the tests written against "the repository" (ConfigResolution.repository, ModuleHomes.source, the Help centre's files).
- **The last banking tests of the framework's modules-it** (P8): `PackagedVarGoldenSept29Test`, `…Sept30Test`, `RiskSideBySideCadTest`,
  `RiskMaxPartsSideBySideTest`, `BehaviourDiffVarTest`, `BehaviourDiffExposureTest`, `VarRouteShapeTest`, `HomesSideBySideTest`,
  `ExposureHomesOfficialSideBySideTest`, `F2ReadersOnEngineTest`, `OpenBlasBoundTest`, `NoInTreeRefusalLiteralTest` (tagged kernel there by
  vocabulary) moved here; the members the other tests read come from them directly (no copy).
- **Settings names**: the harness sets `DRISHTI_MODULE_BANKING_VAR_WINDOW` and `DRISHTI_MODULE_BANKING_VAR_SYSTEM_BASKETS_SEED` (the retired
  `DRISHTI_VAR_SCENARIO_WINDOW` / `DRISHTI_VAR_SYSTEM_BASKETS_SEED` refuse a packaged start); the framework's commit `652da28c64` (i9e/phase0) did the same
  and added the guard `tools/test_retired_settings_unset.py`.
- **Run**: `python3 tools/drill.py --parts goldens,it --heavy` (or `mvn -s <framework>/sdk/settings.xml -Drevision=<rev> -Ddrishti.framework=<framework>
  -f tests/it/pom.xml verify -Dtest=PackagedVarGoldenTest,RiskSideBySideTest`).
- **The code files changed in the re-pointing** (`PackagedServer`, `SideBySide`, `RouteShapes`, `ExposureHomesSideBySide`, `RiskSpeedCheckTest`,
  `SyntheticHistoryOnEngineTest`, `PackagedPackLifecycleTest`, `PreparedDateTest`, the pom) no longer match `checksums/moved-files.sha256`, which records
  the move; the golden inputs among the listed files (259: route shapes, snapshots, answers, module data, pack samples, edited trades, the VaR golden
  matrix) all still match.

## The SIMM parameter row (i9e P8)

`testdata/counterparty-risk/simm-parameters/simm-parameters.2026-09-30.jsonl.gz` is regenerated from its source, the TOY file
`modules/banking/java/banking-compute/src/test/resources/simm/simm-toy.yaml` (the generator's rule, `tools/packgen/sensitivity/make_sensitivity_data.py`
`simm_parameter_rows`: the row's `TEXT` is the file as delivered). Phase 0 R5 changed one comment line of the file (a guide's path) without regenerating
the row, so the in-tree SIMM (the file, SHA-256 `1aaadcae…`) and the engine (the lake row, `92e0b44c…`) named different parameter sets in
`PARAMETER_SHA256` while every figure agreed (SimmSideBySideTest). Only that file and its line of `testdata/CHECKSUMS.sha256` changed.
