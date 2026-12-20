<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking: QA guide

How QA proves Drishti Banking on its own, against one pinned Drishti framework install: the application's test suites, the drill that runs them in parts, the
golden figures, what green looks like and how to report a failure. A PDF copy is [QA_GUIDE.pdf](QA_GUIDE.pdf). Preparing the machine and installing are in the
[DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md); the framework's own QA (its server, console, lakes, cluster) is the framework's
[Deployment and QA guide](https://github.com/drishti-platform/drishti/blob/main/docs/DEPLOYMENT_AND_QA_GUIDE.md) and is not repeated here.

**Conventions** are those of the deployment guide: `<framework>`, `<app>`, `<risk>`, `<maven-repo>`; Linux and macOS write `python3`, Windows `py -3.13`.
Heavy commands take minutes; run **one at a time** and keep the lake small on a laptop. The tests use temporary folders and clean them up; remove anything
else a run left in your temp folder.

## 1. The test suites

| Suite | Where | What it proves | Run alone |
|---|---|---|---|
| Unit | `modules/banking/java`, `modules/trading_systems/java` (`src/test`) | the Java of both modules, no server | `python3 tools/app.py ... build --tests` |
| Start | `tests/test_start.py`, `tests/test_pin.py` | the framework install plus the two `.dmod` files start in one JVM, every module loads, the catalogue does not leak the other application; the pin names one revision | `python3 tools/app.py --framework <framework> test` |
| Goldens | `tests/it` (Maven): `PackagedVarGoldenTest` | the packaged VaR and ES figures on the stack's data | `python3 tools/drill.py --framework <framework> --parts goldens` |
| Side by sides | `tests/it`: `RiskSideBySideTest`, `RiskSideBySideCadTest`, `ExposureSideBySideTest`, the 29 and 30 September goldens (`PackagedVarGoldenSept29Test`, `PackagedVarGoldenSept30Test`), the behaviour diffs | the application's engines against Drishti Risk's recorded results, bit for bit | with `it` below |
| Integration (`it`) | the rest of `tests/it` | routes, homes, engines, packs, readers on an engine over the application's packages | `python3 tools/drill.py --framework <framework> --parts it` |
| Console | every test file of `tests/console` that needs no browser | the console part, the generated pages, tools and contracts, no browser | `--parts console` |
| Browser | the `*_browser.py` files of `tests/console` | the banking pages in a browser: VaR explorer, regulatory, exposure, cube, play, FRTB | `--parts browser` |
| Docs guards | `tools/test_docs_guards.py`, `tools/check_docs.py` | links, copyright headers, no unfinished markers, `SETTINGS.md` current | `python3 tools/check_docs.py` |
| Acceptance and drill | `tests/test_acceptance.py`, `tests/test_drill.py`, `tests/test_itlake.py` | the golden figures' file, the drill's own logic, the lake the `it` parts build | `python3 -m pytest -q tests/test_acceptance.py` |

`tests/DECISIONS.tsv` records, for every test the framework once held, whether it moved here (`a-java`, `a-py`) or stays there (`b-java`, `b-py`) and why. It is a record: the console and browser parts run every
`test_*.py` of `tests/console`, listed there or not; a file left out on purpose stands in `NOT_IN_THE_DRILL` of `tools/drill.py` with its reason.

## 2. Prepare

Install as the deployment guide says (section 4 there; Rūpaka built and packed first, `DRISHTI_RUPAKA_HOME`), with the framework's Lake wheel in the Python you test with. The browser tests need Playwright's Chromium
installed by you into that Python (you install it; nothing is installed for you). Name the framework, the Maven repository, the Risk
home, the Rūpaka checkout, the application folder and the settings folder once (`DRISHTI_FRAMEWORK`, `DRISHTI_LOCAL_MAVEN_REPO`, `DRISHTI_RISK_HOME`, `DRISHTI_RUPAKA_HOME`, `DRISHTI_APP_HOME`, `DRISHTI_ENVS`), or pass the flags. For the side-by-side tests the recorded results of Drishti Risk
(`tck/recorded/ccr/recorder-<date>.yaml`) are named with `--risk-recorded` (or `DRISHTI_RISK_RECORDED`).

## 3. The drill

`tools/drill.py` runs the application's proof set in parts, one after the other, each in a process group of its own, with a journal. It is the one full run of a release.

```
python3 tools/drill.py --framework <framework> --maven-repo <maven-repo> --list        # parts and budgets, runs nothing
python3 tools/drill.py --framework <framework> --maven-repo <maven-repo> --dry         # the command of each part, runs nothing
python3 tools/drill.py --framework <framework> --maven-repo <maven-repo> --risk-recorded <recorder.yaml>     # all parts
python3 tools/drill.py --framework <framework> --maven-repo <maven-repo> --parts goldens,it --heavy          # chosen parts, through the machine's heavy-job slots (`DRISHTI_HEAVY` names the slot script; `--heavy` stops without it)
python3 tools/drill.py --framework <framework> --maven-repo <maven-repo> --resume                            # after a failure
```

| Part | Minutes | Command | What it proves |
|---|---|---|---|
| `preflight` | 1 | `app.py check` | the pin, Java, the machine's load; fails fast on a wrong framework revision |
| `build` | 10 | `app.py build --tests` | both modules compile and their unit tests pass |
| `pack` | 3 | `app.py pack` | the two `.dmod` files and the conformance checks (a failed check fails the part) |
| `install` | 1 | `app.py install` | the `.dmod` files, the distribution, the two Risk engine JARs and the console part land in the application's own folder (`--app-home`) and `banking.ini` in the settings folder |
| `start` | 4 | `tests/test_start.py`, `tests/test_pin.py` | the install starts in one JVM, every module loads, the pin holds |
| `goldens` | 30 | Maven, `tests/it`: `PackagedVarGoldenTest`, `RiskSideBySideTest` | the packaged figures and the engine side by side, on the framework's exec jar over a lake of its stock test data plus `testdata/` |
| `it` | 40 | Maven, the rest of `tests/it` | every other integration and side-by-side test |
| `lake` | 8 | `tools/itlake.py --shared` | the one lake the console and browser tests read is there before their workers start (built once, then found) |
| `console` | 8 | pytest on four workers, the files of `tests/console` without a browser | the console part, the generated pages and contracts |
| `browser` | 20 | pytest on two workers, the files named `*_browser` | the banking pages in a browser |

About 125 minutes in all. Other options: `--out <folder>` (default `target/drill`), `--offline`, `--tail <folder>`, `--risk-jars <folder>` (Risk's engine JARs for
`tests/it`, default `<app-home>/engines`, where `install` put them), `--allow-blocked`, `--ignore-load` (the drill otherwise stops when the machine's load is above its core count).

How it behaves:

* `DRILL_REQUIRE_ENGINES` is set, so a missing engine JAR **fails** a test and never skips it.
* A part is **blocked** (reported by name, and failing the drill unless `--allow-blocked`) when `tests/it` is not a module of the root pom or the SDK lacks the test kit.
* The **journal** `<out>/journal.jsonl` holds one line per finished part: part, outcome (`passed`, `failed`, `blocked`), seconds, key and the failed test ids. The key is the
  application's commit and uncommitted changes plus the framework's exec jar. `--resume` skips a part that passed under the same key and runs only the failed tests of a
  failed pytest part. One drill at a time (the lock `<out>/drill.lock`). A part over twice its budget is stopped by its process group.

## 4. The golden figures

The one home of the figures is `modules/banking/tests/banking.acceptance.yaml`; the Java goldens and `doctor --acceptance` both read it.

| Figure | Value | Proved by |
|---|---|---|
| VaR 99% (`VAR BANK`) | **167,372,692** | `PackagedVarGoldenTest` (and the 29 and 30 September goldens), `doctor --acceptance` |
| Expected shortfall 97.5% | **210,131,972** | the same |

They are exact integers, compared with `equals`; a difference of one is a failure. They must not change with a release that changes no model. A release that
changes a model changes the file, the tests and the deck of figures together, with the reason in `CHANGELOG.md`.

## 5. What green looks like

* `drill.py` ends with `summary: preflight passed ..., build passed ..., ... browser passed ..., total N min of 109 budgeted` and exit code 0; every journal line says `passed`.
* `python3 tools/drishti.py --app banking doctor --acceptance` on the running install, with `DRISHTI_TOKEN_SECRET` set (without it the line says `PASS (kernel only; application check skipped)`: not a pass of Banking), prints `VAR BANK`: VaR 99% 167,372,692 and ES 97.5% 210,131,972, both ok.
* `python3 tools/check_docs.py` prints no line; `python3 tools/settings_reference.py --check` exits 0.
* **Admin -> Modules** lists `banking`, `trading_systems` and `rupaka` on; **BI -> Catalogue** opens; **Admin -> Engines** the Risk engines on; **Admin -> Health** has no `module resources, upgrade` line left.
* A skipped test is not green when it is a test of this list: the Risk engine tests must run (`DRILL_REQUIRE_ENGINES`), and a test that reports a missing framework
  install (`DRISHTI_HOME` not set; `tests/test_start.py` skips without it) has not run at all.

The manual checks of a release, by a person in the console (sign in as the framework's guide says): open `VAR BANK` and read the figures; open the VaR explorer, a
playground, the exposure and the counterparty pages and FRTB; open the trading home and one source system's deal page (Endur, Calypso, Murex, WSS, SwapOne, ICI);
switch the lens between Risk, Trading and Market; change the theme. Pages must show data, no error banner, no empty chart.

## 6. Reporting a failure

Do not edit anything to make a figure agree. Collect, then file one report per failing part:

1. **Identify:** the application's commit (`git rev-parse HEAD` in `<app>`), the framework revision (`.mvn/maven.config`) and its exec jar name, the Risk pin
   (`drishti.risk.version` in `pom.xml`), the operating system, Java and Python versions.
2. **The failing part and test ids:** the line of `<out>/journal.jsonl` (`target/drill/journal.jsonl`), and `<out>/<part>.xml` (the JUnit file of a pytest part).
   For Maven parts, the `target/surefire-reports` folder of `tests/it`.
3. **The log:** the part's log, `<out>/<part>.log`; for a start failure the server log of the run and the `DRS-` or `ENG-` codes in it (the framework's Admin -> Health
   shows them). Never paste a secret, token or password.
4. **Reproduce small:** `python3 tools/drill.py --framework <framework> --parts <part> --resume` (only the failed tests run again), or one test with
   `python3 -m pytest -q tests/<file>::<test>`.
5. **Say what you saw against what is expected** (the figure you read, the golden above), whether `--resume` repeats it, and whether it happens on the framework's
   own checks too (then it is the framework's: report it there).

Failures that are not the application's core functions are recorded as carried items with the test id, the cause and the decision; the
release goes ahead only on that decision.

## Known limitations and workarounds

Each item says what you see and what to do; commands are given for Linux and for PowerShell.

### Building a module from the quickstart

Name the framework folder by its full path, for the module's conformance step and for Maven alike.

```bash
cd greet && DRISHTI_HOME="$(cd .. && pwd)" mvn -s ../sdk/settings.xml -Ddrishti.home="$(cd .. && pwd)" verify
```

```powershell
cd greet
$env:DRISHTI_HOME = (Resolve-Path ..).Path
mvn -s ..\sdk\settings.xml "-Ddrishti.home=$env:DRISHTI_HOME" verify
```

### Building Banking beside Risk

Install Drishti Risk into your own Maven local repository (`~/.m2/repository`; on Windows `%USERPROFILE%\.m2\repository`), then build Banking against that same repository. Rupaka's build reads the same folder through `DRISHTI_LOCAL_MAVEN_REPO`, Banking's through `--maven-repo`. Without Risk in it, Banking's build stops with "Could not find artifact com.ash.drishtiplatform.risk:risk-quant:jar:..."; a separate, empty Maven repository does not work either, because Risk built into it cannot use the SDK's bills of materials there ("drishti-api-bom ... present, but unavailable").

```bash
(cd drishti-risk/java && ./mvnw clean install -DskipTests)
cd drishti-banking
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo ~/.m2/repository check
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo ~/.m2/repository build
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo ~/.m2/repository pack
```

```powershell
Push-Location drishti-risk\java; .\mvnw.cmd clean install -DskipTests; Pop-Location
Set-Location drishti-banking
$repo = "$env:USERPROFILE\.m2\repository"
py -3.13 tools\app.py --framework <framework> --risk-home <risk> --maven-repo $repo check
py -3.13 tools\app.py --framework <framework> --risk-home <risk> --maven-repo $repo build
py -3.13 tools\app.py --framework <framework> --risk-home <risk> --maven-repo $repo pack
```

### A date's build has a time limit

The first VaR of a large date is built inside the request, and a build may take at most 600 seconds (`DRISHTI_MARKET_RISK_REQUEST_SECONDS`). A build that reaches the limit is ended and nothing is kept, so the next ask starts it again. The nightly preparation keeps to the same limit. For very large dates raise it, then restart:

```bash
export DRISHTI_MARKET_RISK_REQUEST_SECONDS=900
```

```powershell
$env:DRISHTI_MARKET_RISK_REQUEST_SECONDS = "900"
```

A page stops waiting for a VaR answer after one minute (two for some pages) while the server goes on building the date. Open the page again a little later.

### Many people on live pages

The console keeps a pool of connections to the server (`backend.pool_size`, 512 per console process, four processes by default); the sizing rule is in the framework operations guide, section 5.6a.

- **Linux:** the console service needs `LimitNOFILE=65536` (the shipped service file sets it; check it if you start the console another way: `grep 'Max open files' /proc/<console pid>/limits`).
- **Windows:** a console with several processes can watch about 512 sockets per process, browser connections included: plan for at most about 250 live pages per process. Set `backend.pool_size` to 200, or run one process (`server.workers: 1`).

### Smaller limits in reports and the VaR cube

| What you see | What to do |
|---|---|
| Drilling down a date in a chart shows `DRS-9020` | the chart is ordered by its date (the default); order it by its measure. No wrong figure is shown. Among the shipped Banking reports this is the cashflow ladder |
| A masked name is a dash in a chart | the name stays hidden; tables and exports show the mask. Mask the identifiers too if they reveal the names |
| A book that sits under two desks | give the hierarchy ids as the path, not the leaf |
| A very small bar in a chart | pick it in the table instead |
| A page that mixes live and lake tables shows a new lake load with the next live update | wait for the next live update, or reload |
| A person follows at most 20 visuals; a visual says "Too many live queries" | reload the page after closing others |

### Preview and unsupported parts

- **Intraday P&L is a preview** and not for production use. Keep the stream off (`DRISHTI_VAR_PV_STREAM` off); files act only when a site loads a batch of run kind `INTRADAY`.
- **A whole lake on plain files cannot be configured:** a lake file that says `format: files` is refused. Use Delta or Iceberg; the File connector reading JSON Lines folders is a separate feature.
- **Inserting a library fragment in the Studio** is refused with `RCH-2008` unless the report is at language level 1.8: under Advanced change its first line to `rachana: 1.8` and insert again.
- **PostgreSQL and Aerospike lakes were not tested in this release.** Use them only after your own acceptance run.
