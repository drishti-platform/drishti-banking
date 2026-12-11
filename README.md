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

Version 1.1.0, for Drishti framework i10a (`v2.9.11.i_10a`; the revision is the line `-Drevision=` of `.mvn/maven.config`, where the framework revision is stated once), Rūpaka 0.9.0 and Drishti Risk 0.2.4.

## Install, build, run, test

You need a built Drishti framework folder at the revision named in `.mvn/maven.config`, the JDK and Maven it names, Python 3, and the two Drishti Risk
engine JARs of the pin (`drishti.risk.version` in `pom.xml`). Nothing is installed for you: the tools check and print the command to run.

```
python3 tools/app.py --framework <framework-folder> --risk-home <risk-folder> --maven-repo <maven-repo> check      # the pin, the framework's SDK and exec jar
python3 tools/app.py --framework <framework-folder> --risk-home <risk-folder> --maven-repo <maven-repo> build      # both modules against the framework's SDK
python3 tools/app.py --framework <framework-folder> --risk-home <risk-folder> --maven-repo <maven-repo> pack       # the two .dmod files, stamped with that exec jar
python3 tools/app.py --framework <framework-folder> --risk-home <risk-folder> --maven-repo <maven-repo> --app-home <app-folder> --envs <settings-folder> install    # the application's own folder and banking.ini
```

`--maven-repo` (or `DRISHTI_LOCAL_MAVEN_REPO`) names the Maven local repository (`build` stops without it; `$DRISHTI_LOCAL_MAVEN_REPO` is never used); `--risk-home` (or
`DRISHTI_RISK_HOME`; one of them is required) the built Drishti Risk of the pin. The framework's Lake Python wheel 0.9.4 is installed by you, offline, from
its `lib/wheels` (`<python> -m pip install --no-index --no-deps --force-reinstall <framework-folder>/lib/wheels/drishti_lake-0.9.4-py3-none-any.whl`).

> **What the install touches.** The application's own folder (`--app-home`, else `DRISHTI_APP_HOME`: the `.dmod` files in `modules/`, the distribution in
> `distribution/`, the Drishti Risk engine JARs in `engines/`, the console part in `console-plugins/`) and **one file of the settings folder (`--envs`, else
> `DRISHTI_ENVS`), `banking.ini`**. The framework install, `base.ini` and `secrets.ini` are never written. Removing the application is deleting its folder and `banking.ini`.

Then name the console plugin folder with `plugins.dirs` (`DRISHTI_CONSOLE__PLUGINS__DIRS`; the install prints the line; the folder is `<app folder>/console-plugins`) and start the
framework's cluster with the application's layered settings: `python tools/drishti.py --settings $DRISHTI_ENVS/base.ini,$DRISHTI_ENVS/banking.ini start cluster` (absolute paths, the later file wins;
`banking.ini` names `distribution/drishti.banking.yaml`; a cluster takes `--settings`, not `--app`). To check it:
`python tools/drishti.py --app banking doctor --acceptance` must print VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972 on the stack's data.

```
python3 tools/app.py --framework <framework-folder> test           # the start test: the framework install plus the two .dmod files
python3 tools/drill.py --framework <framework-folder> --list       # the application's own proof set, in parts (goldens, side by sides, it)
```

An application release is source: the `.dmod` files are packed on the install against that install's exec jar, never shipped pre-packed. Moving a
running single install: [docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md). What changed in this release:
[CHANGELOG.md](CHANGELOG.md) and [RELEASE_NOTES.md](RELEASE_NOTES.md).

## Layout

| Path | What |
|---|---|
| `modules/banking/` | the `banking` module: manifest, `java/` (compute, service), packs, BI, engines, lakes, lenses, homes, reports, data, guides, `elements/drishti-risk` (the domain Elements library), tools (`varcli`, `expcli`, `frtbcli`, `simmcli`) |
| `modules/trading_systems/` | the `trading_systems` module: manifest, `java/trading-service`, the source-system packs, blotters, homes, console part |
| `console-plugin/banking/` | the format-1 console plugin, unchanged (the console bridge; deleted by the i9f second cut); loaded from an install folder |
| `distribution/` | `drishti.banking.yaml`, the application's distribution, and `drishti.risk.yaml` (moved as it is) |
| `config/` | the application's own config: `modules/banking.yaml`, the Risk Home roles, connector examples (and `modules/banking/tests/banking.acceptance.yaml`, the one home of the golden figures) |
| `testdata/` | market-risk, trades, counterparty-risk and their `testdata.yaml` rows; `testdata/CHECKSUMS.sha256` |
| `tools/` | the docs guards (`check_docs.py`, `test_docs_guards.py`), the generated settings reference (`settings_reference.py`), generators (`packgen/{banking,var,ccr,sensitivity,trades}`, `pvgen`, `samplegen`, `ccr`), `loaders/mrloader`, bench and doc-shot helpers |
| `tests/it/`, `tests/server/`, `tests/console/`, `tests/tools/`, `testing/connectors/` | the banking-tagged tests cut from the framework, the goldens and their harness, console tests and snapshots |
| `run-configs/`, `drishti-banking.code-workspace` | the checked-in IDE launchers (IntelliJ, PyCharm, VS Code), named `Drishti Banking: <verb>` |
| `docs/` | deployment, QA and IDE guides, install, upgrade and settings pages, the load pages, contracts, lens documents and mock-ups, design plans, tutorial data (index: [docs/README.md](docs/README.md)) |
| `checksums/moved-files.sha256` | SHA-256 of every other moved file (see `MIGRATION.md`) |

History of every moved code, config, test and document file is kept; the three test-data folders (157 MB, synthetic) start from one import commit.

## Documents

Deploy: [docs/DEPLOYMENT_GUIDE.md](docs/DEPLOYMENT_GUIDE.md) (prerequisites, build, install, configure, start, verify, upgrade, roll back; Linux, Windows, macOS).
Test: [docs/QA_GUIDE.md](docs/QA_GUIDE.md) (the suites, the drill, the golden figures, reporting a failure). Develop: [docs/IDE_GUIDE.md](docs/IDE_GUIDE.md)
(IntelliJ IDEA, PyCharm, VS Code; the launchers in `run-configs/` and `drishti-banking.code-workspace`). Install, short form: [docs/INSTALL.md](docs/INSTALL.md). Moving a running single install to the framework plus this application:
[docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md). Every setting the application brings: [docs/SETTINGS.md](docs/SETTINGS.md)
(generated). The guides of the two modules are in `modules/banking/guides/`; the module's Help reaches the framework's Help at run time.

```
python3 tools/check_docs.py              # links, copyright headers, documentation rot
python3 tools/settings_reference.py      # rewrite docs/SETTINGS.md (--check: fail when it is stale)
```

## Known gaps

- **Guide data sections.** The data sections of the banking guides (`<!-- guide-data:begin var|exposure|frtb-sa|simm -->` in `modules/banking/guides/`) are no longer generated or checked: the framework's guide-data tool reads one fixed spec and has no seam for a module's own. The markers stay; a module contribution point for guide-data specs is carried into i9f.
- **Datamap contract links.** The framework's datamap looks for a kind's contract page in its own `docs/contracts/packs/` only, so the banking and trading-systems contract pages (now in each module's `docs/contracts/packs/`, listed in its `help.yaml`) are not linked from the datamap yet.
