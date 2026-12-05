<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

<p><picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/brand/drishti_banking-mark-on-dark.svg">
  <img src="docs/brand/drishti_banking-mark-on-light.svg" alt="Drishti Banking mark: the Drishti orbit with the Banking satellite" width="96">
</picture></p>

# Drishti Banking

The banking application of Drishti: market risk (VaR, expected shortfall, FRTB SA, SIMM), counterparty exposure, trading-system source modules
(Endur, Calypso, Murex, WSS, SwapOne, ICI), the console plugin and the Drishti Risk engines' pin. It is two modules on the one Drishti framework
(one server, one console). Dependencies run one way: this repository needs a pinned release of the framework; the framework names nothing here.

**State: package P5 of the i9e banking extraction** (`~/drishti-bench-scratch/plans/banking-extraction.md`): the repository has its files, history and
build (`python3 tools/app.py build|pack|install|test`, against one exact framework revision, `.mvn/maven.config`), and its goldens: `tests/it` (a module
of the root pom) runs the VaR golden and the risk side by sides on the framework install's exec jar with this repository's packages, over a lake of the
framework's stock test data plus `testdata/` (`python3 tools/drill.py --parts goldens,it`; MIGRATION.md, P5). G-app is green with 0 differences.

## Layout

| Path | What |
|---|---|
| `modules/banking/` | the `banking` module: manifest, `java/` (compute, service), packs, BI, engines, lakes, lenses, homes, reports, data, guides, `elements/drishti-risk` (the domain Elements library), tools (`varcli`, `expcli`, `frtbcli`, `simmcli`) |
| `modules/trading-systems/` | the `trading-systems` module: manifest, `java/trading-service`, the source-system packs, blotters, homes, console part |
| `console-plugin/banking/` | the format-1 console plugin, unchanged (the console bridge; deleted by the i9f second cut); loaded from an install folder |
| `distribution/` | `drishti.risk.yaml` (moved as it is); `drishti.banking.yaml` is the primary distribution |
| `config/` | the application's own config: `modules/banking.yaml`, the Risk Home roles, connector examples, `acceptance.yaml` (the golden figures) |
| `testdata/` | market-risk, trades, counterparty-risk and their `testdata.yaml` rows; `testdata/CHECKSUMS.sha256` |
| `tools/` | the docs guards (`check_docs.py`, `test_docs_guards.py`), the generated settings reference (`settings_reference.py`), generators (`packgen/{banking,var,ccr,sensitivity,trades}`, `pvgen`, `samplegen`, `ccr`), `loaders/mrloader`, bench and doc-shot helpers |
| `tests/it/`, `tests/server/`, `tests/console/`, `tests/tools/`, `tests/connectors/` | the banking-tagged tests cut from the framework, the goldens and their harness, console tests and snapshots |
| `docs/` | install, upgrade and settings pages, the load pages, contracts, lens documents and mock-ups, design plans, tutorial data (index: [docs/README.md](docs/README.md)) |
| `checksums/moved-files.sha256` | SHA-256 of every other moved file (see `MIGRATION.md`) |

History of every moved code, config, test and document file is kept (rewritten with `git filter-repo` from the framework branch `i9e/genomics-out`);
the three test-data folders (157 MB) start from one import commit; the framework's history stays their record.

## Documents

Install: [docs/INSTALL.md](docs/INSTALL.md). Moving a running single install to the framework plus this application:
[docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md). Every setting the application brings: [docs/SETTINGS.md](docs/SETTINGS.md)
(generated). The guides of the two modules are in `modules/banking/guides/`; the module's Help reaches the framework's Help at run time.

```
python3 tools/check_docs.py              # links, copyright headers, documentation rot
python3 tools/settings_reference.py      # rewrite docs/SETTINGS.md (--check: fail when it is stale)
```
