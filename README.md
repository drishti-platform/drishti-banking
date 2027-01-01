<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

<p><picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/brand/drishti_banking-mark-on-dark.svg">
  <img src="docs/brand/drishti_banking-mark-on-light.svg" alt="Drishti Banking mark: the Drishti orbit with the Banking satellite" width="96">
</picture></p>

# Drishti Banking

The banking application of the Drishti platform: **market risk** (historical and parametric VaR with an optional smoothed tail rule, expected shortfall, FRTB standardised approach,
sensitivities, the market-risk cube, regulatory VaR reporting), **counterparty exposure** (EE, EPE, PFE, netting sets, collateral, the pre-deal check) and **trading-system source modules** (Endur, Calypso, Murex, WSS,
SwapOne, ICI) with a live blotter. The numbers are computed on the server by the Drishti Risk engines; the console shows them.

It is two modules on the one Drishti framework (one server, one console): `banking` and `trading_systems`. Its reports, boards and Python visuals run on the
[Rūpaka](https://github.com/drishti-platform/drishti-rupaka) module, which Banking requires and installs with itself. Dependencies run one way: this repository needs a pinned release of
the framework, the Drishti Risk engines and Rūpaka; the framework names nothing here.

## Version 1.8.0

Drishti Banking 1.8.0 is for Drishti framework 2.9.11.i15 (`v2.9.11.i_15`), with Drishti Risk 0.7.1 and Rūpaka 0.15.0. New for a risk desk:

- **Limit breaches are worked on the screen.** A VaR limit has its own page (`VLIM`) with a breach explanation and a request for a temporary limit
  increase, approved by someone who is not the requester; limit checks, the playground and official captures say which limit applied.
- **`PLAY VAR` and `PLAY FRTB`** open the playgrounds, and the VaR what-if takes a limit to try.
- **Three roles** ship (`risk-viewer`, `risk-manager`, `risk-officer`), with golden applications under `modules/banking/examples/apps`.
- **Row rules:** only the five `banking.trading_risk_*` tables limit rows, by desk. The other Banking tables declare `rows: open`: every reader of the source sees every row, also one a row rule limits (column masks still apply).

## What is in it

| Part | What |
|---|---|
| `banking` module | the risk engines (`var`, `exposure`, `ccr`, `sensitivities`, `frtb-sa`, `mr-cube`, `market-risk`: one YAML each in `modules/banking/engines/`), the `/api/v1/risk/` API, the `market-risk` and `counterparty-risk` packs, the Risk and Trading lenses, role homes, a page per function under `/m/banking/`, the playgrounds, Help and seven guides |
| `trading_systems` module | the trade kind, the live blotter, the six source-system packs (`endur`, `calypso`, `murex`, `wss`, `swapone`, `ici`), the trading home |
| Console part | `console-plugin/banking/`, a console plugin loaded from the install folder, with the domain Elements library `drishti-risk` |
| Drishti Risk engines | the two engine JARs of the pin, built from the Drishti Risk checkout and installed into the application's folder |
| Command line tools | `modules/banking/cli/` (`varcli.py`, `expcli.py`, `frtbcli.py`) |
| Test data | `testdata/` (synthetic): market risk, trades and counterparty risk, with `testdata/CHECKSUMS.sha256` |

## Compatibility

| Needs | Where the pin is |
|---|---|
| Drishti framework | the `-Drevision=` line of `.mvn/maven.config`, the one place it is stated |
| Drishti Risk | `drishti.risk.version` in `pom.xml` |
| Drishti Rūpaka | `requires:` in `modules/banking/module.yaml` |
| Drishti Elements | `elements:` in both `module.yaml` files |
| Drishti Lake (Python wheel) | the framework's `lib/wheels` (its `lib/lake-wheel.pin` names it) |

The module versions are the `version:` lines of `modules/banking/module.yaml` and `modules/trading_systems/module.yaml`. The versions that go together are in the index
repository's [COMPATIBILITY.md](https://github.com/drishti-platform/drishti-platform/blob/main/COMPATIBILITY.md). History: [CHANGELOG.md](CHANGELOG.md) and [RELEASE_NOTES.md](RELEASE_NOTES.md).

## Build, install and run

You need a built Drishti framework folder at the revision named in `.mvn/maven.config`, the JDK and Maven it names, Python 3.11 or newer, a built and packed Rūpaka (`DRISHTI_RUPAKA_HOME`) and the two Drishti Risk engine
JARs of the pin (`DRISHTI_RISK_HOME`). Nothing is installed for you: the tools check, and print the command to run. Name the folders once
(`DRISHTI_FRAMEWORK`, `DRISHTI_LOCAL_MAVEN_REPO`, `DRISHTI_RISK_HOME`, `DRISHTI_RUPAKA_HOME`, `DRISHTI_APP_HOME`, `DRISHTI_ENVS`) or pass the flags (`python3 tools/app.py --help`).

```
python3 tools/app.py check          # the pin: .mvn/maven.config, the framework's SDK and exec jar
python3 tools/app.py build          # both modules against the framework's SDK (--tests also runs their unit tests)
python3 tools/app.py pack           # the two .dmod files, stamped with the exec jar they will run on, then the conformance checks
python3 tools/app.py install        # the application's own folder (--app-home) and one file of the settings folder, banking.ini
python3 tools/app.py demo-lake      # the demo lake with Banking's data, which the acceptance figures read (framework stopped)
python3 tools/app.py test           # the start test: the framework install plus the .dmod files
```

> **What the install touches.** The application's own folder (`--app-home`: the `.dmod` files in `modules/`, the distribution in `distribution/`, the Drishti Risk JARs in `engines/`, the console parts of
> Banking and Rūpaka in `console-plugins/`) and **one file of the settings folder, `banking.ini`**. The framework folder, `base.ini` and `secrets.ini` are never written. Removing the application is deleting its folder and `banking.ini`.

Then name the console plugin folder (`plugins.dirs`, environment form `DRISHTI_CONSOLE__PLUGINS__DIRS`, the folder `<app-home>/console-plugins`) and start the framework with the application:
`python3 tools/drishti.py --app banking start all --demo` for one server and one console, or the layered settings and `deploy/stack/banking-stack.yaml` for a cluster. Check it with
`python3 tools/drishti.py --app banking doctor --acceptance` (with `DRISHTI_TOKEN_SECRET` set), which must read VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972 on the stack's data.
An application release is source: the `.dmod` files are packed on the install against that install's exec jar, never shipped pre-packed. Every step, on Linux, Windows and macOS: [docs/DEPLOYMENT_GUIDE.md](docs/DEPLOYMENT_GUIDE.md).

## Test

| What | Command |
|---|---|
| unit tests of the two modules | `python3 tools/app.py build --tests` |
| the start test | `python3 tools/app.py test` |
| the proof set in parts (goldens, side by sides, integration, console, browser) | `python3 tools/drill.py --framework <framework> --list`, then `--parts ...` or all |
| the docs guards | `python3 tools/check_docs.py` and `python3 tools/settings_reference.py --check` |

What each suite proves, the golden figures and how to report a failure: [docs/QA_GUIDE.md](docs/QA_GUIDE.md).

## Layout

| Path | What |
|---|---|
| `modules/banking/` | the `banking` module: manifest, `java/` (compute, service), packs, BI, engines, lakes, lenses, homes, reports, data, guides, `elements/drishti-risk`, `cli/` |
| `modules/trading_systems/` | the `trading_systems` module: manifest, `java/` (trading service), the source-system packs, blotters, homes, console part |
| `console-plugin/banking/` | the console plugin (the console bridge), loaded from an install folder |
| `distribution/` | `drishti.banking.yaml`, the application's distribution, and `drishti.risk.yaml` |
| `deploy/stack/` | `banking-stack.yaml` and its two settings files: the local cluster whose members read the demo lake |
| `testdata/`, `examples/` | the synthetic data and its rows; example packs |
| `tools/` | `app.py` (build, pack, install, test), `drill.py` (the proof set), the docs guards (`check_docs.py`, `test_docs_guards.py`), `settings_reference.py`, and the generators (`packgen/`, `pvgen`, `samplegen`, `testdata`, `bench`) |
| `tests/` | `it/` (the Maven integration tests), `console/` (console and browser tests), `tools/`, and the start, pin, acceptance and drill tests; `DECISIONS.tsv` records where each test belongs |
| `run-configs/`, `drishti-banking.code-workspace` | the checked-in IDE launchers (IntelliJ, PyCharm, VS Code), named `Drishti Banking: <verb>` |
| `docs/` | deployment, QA and IDE guides, install, upgrade and settings pages, the data loading pages, contracts, lens documents and tutorials (index: [docs/README.md](docs/README.md)) |

The three test-data folders are synthetic.

## Large VaR books

For a book of a million positions or more, five settings decide whether the first answer of a date is fast. The full text, with what each costs, what you see when it is too small and
how to check it, is the VaR guide's [section 27b](modules/banking/guides/VAR_GUIDE.md#27b-large-books-what-to-set-and-how-to-check-it).

| Setting | Shipped | Sets |
|---|---|---|
| `DRISHTI_MARKET_RISK_REQUEST_SECONDS` | 600 | the longest one request may take, the first build of a date included |
| `DRISHTI_MARKET_RISK_PREWARM_DATES` | 5 | how many of the newest dates are prepared every night (`..._PREWARM_CRON`, `..._PREWARM_ZONE`: when) |
| `DRISHTI_MARKET_RISK_HOT_DATES` | 10 | how many dates are held open at once |
| `disk-dates`, `DRISHTI_MARKET_RISK_KEPT_GB` | 60, 0 | how many dates of kept files stay on disk, and the most disk they may take |
| `drishti.engine-lib.answers-mb`, `.answers-mapped-mb` | from the heap | room for finished answers, in memory and in files |

## Documents

| For | Read |
|---|---|
| Deploying (prerequisites, build, install, configure, start, verify, upgrade, roll back) | [docs/DEPLOYMENT_GUIDE.md](docs/DEPLOYMENT_GUIDE.md); short form [docs/INSTALL.md](docs/INSTALL.md); Windows, numbered: [docs/WINDOWS_DEPLOYMENT.md](docs/WINDOWS_DEPLOYMENT.md) |
| Testing | [docs/QA_GUIDE.md](docs/QA_GUIDE.md) |
| Developing (IntelliJ IDEA, PyCharm, VS Code) | [docs/IDE_GUIDE.md](docs/IDE_GUIDE.md) |
| Moving a running single install to the framework plus this application | [docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md) |
| Every setting the application brings | [docs/SETTINGS.md](docs/SETTINGS.md) (generated) |
| Using the product | the guides in `modules/banking/guides/` (VaR, regulatory reporting, exposure, FRTB SA, correlations and beta, bank data, bring your extract); the module's Help reaches the framework's Help at run time |
| What is not built yet | [docs/UNDER_CONSTRUCTION.md](docs/UNDER_CONSTRUCTION.md) |
| All of it, indexed | [docs/README.md](docs/README.md) |
