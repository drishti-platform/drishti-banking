<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking: deployment guide

Step by step, on **Linux, Windows and macOS**: prepare the machine, build Drishti Banking against a Drishti framework install, install it into its own
folder beside that install, configure it, start it with the framework, verify it with the banking figures, upgrade and roll back. A PDF copy is
[DEPLOYMENT_GUIDE.pdf](DEPLOYMENT_GUIDE.pdf). The Windows walkthrough, numbered and copy-pasteable, is [WINDOWS_DEPLOYMENT.md](WINDOWS_DEPLOYMENT.md).
The testers' companion is [QA_GUIDE.md](QA_GUIDE.md); the IDE setup is [IDE_GUIDE.md](IDE_GUIDE.md).

Drishti Banking is an application on the Drishti framework: two modules (`banking`, `trading_systems`), a console part and the Drishti Risk engines,
installed into **its own folder** beside a framework install (the framework folder is only read). **Banking requires the `rupaka` module** (its reports, boards and
Python visuals are Rūpaka's: BI left the framework): a Banking install installs Rūpaka's package and console part too, built from the Rūpaka checkout, whose
[deployment guide](https://github.com/drishti-platform/drishti-rupaka/blob/main/docs/DEPLOYMENT_GUIDE.md) owns everything about Rūpaka itself. The framework never names it. Everything that is the framework's job (installing Java and Python, the data folder,
the settings folder with `base.ini`, clusters, services, PostgreSQL, TLS, the Lake wheel) is in the framework's
[Deployment and QA guide](https://github.com/drishti-platform/drishti/blob/main/docs/DEPLOYMENT_AND_QA_GUIDE.md) and its
[Operations guide](https://github.com/drishti-platform/drishti/blob/main/docs/guides/OPERATIONS_GUIDE.md); this guide covers what the application adds.

**Conventions.** `<framework>` is the framework folder (a built checkout or an unpacked release, the framework's `DRISHTI_HOME`); `<app>` is this
repository's checkout; `<risk>` the built Drishti Risk of the pin; `<rupaka>` the Rūpaka checkout, built and packed; `<app-home>` the application's own install folder (an absolute folder of your choice); `<settings>` the settings folder (`DRISHTI_ENVS`); `<maven-repo>` a Maven local repository folder you choose, the same one for Rūpaka and Banking. Every command is a Python command.
Linux and macOS write `python3 tools/app.py ...` with `/` paths; Windows writes `py -3.13 tools\app.py ...` (or `python`) with `\` paths. Where only the
slashes differ, one line is shown. No `.exe` is needed anywhere: Java, Python and Maven only.

## 1. What you need

| Need | Detail | Linux | Windows | macOS |
|---|---|---|---|---|
| The framework install it pins | the release named by the line `-Drevision=` of `.mvn/maven.config` (the one place this repository states it; `python3 tools/version.py` of the framework prints the install's): its exec jar `lib/drishti-server-<revision>-exec.jar`, `sdk/settings.xml` and the stock modules in `modules/`. `check` refuses any other revision | built with the framework's `python3 tools/drishti.py build jar` and `build sdk --framework` | `py -3.13 tools\drishti.py build jar`, `build sdk --framework` | as Linux |
| Java 25 | the JDK the framework names; `JAVA_HOME` points at it | distribution package, e.g. `/usr/lib/jvm/java-25-openjdk-amd64` | `C:\jdk-25` | `/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home` |
| Maven | on the path (the application has no wrapper; the framework's `mvnw` also works for the framework itself) | package manager | unzip, add `bin` to `PATH` | as Linux |
| Python 3.11 or newer (tested on 3.13) | runs `tools/app.py`, `tools/drill.py` and the framework's `tools/drishti.py`. The libraries the console needs are **checked, never installed**: the tool prints the command for you to run. Drishti makes no virtual environment | `python3` | `py -3.13` | `python3` |
| Drishti Lake wheel | the one in the framework's `lib/wheels`, installed by you, offline, into the Python that runs the console and the tools (see below) | | | |
| Drishti Risk of the pin | the two engine JARs of `drishti.risk.version` in `pom.xml`, built in `<risk>` from the Risk tag that the index repository's COMPATIBILITY.md names for this framework | | | |
| Rūpaka, packed | `<rupaka>/target/dmod/rupaka-*.dmod`, made by `tools/app.py build` and `pack` in the Rūpaka checkout against the same framework ([section 3](#3-build-against-the-framework-sdk)); named by `DRISHTI_RUPAKA_HOME` | | | |
| A Maven repository folder | `--maven-repo <maven-repo>` or `DRISHTI_LOCAL_MAVEN_REPO`, the same folder as for Rūpaka's `build`, which puts its jar there for this build to read; `build` stops without it and the tool never writes `$DRISHTI_LOCAL_MAVEN_REPO` | | | |

**The Lake wheel.** Install it from the framework's `lib/wheels`, offline, into the Python that runs the console (never from a public index):

```
python3 -m pip install --no-index --no-deps --force-reinstall <framework>/lib/wheels/drishti_lake-<version>-py3-none-any.whl
python3 <framework>/tools/lake/lakewheel.py              # prints the pin and "(ok)" for the wheel
python3 -c "import drishti_lake; print(drishti_lake.__version__)"      # the version the pin names
```

Windows: `py -3.13 -m pip install --no-index --no-deps --force-reinstall <framework>\lib\wheels\drishti_lake-<version>-py3-none-any.whl`. Use the interpreter of
the console's environment when it is not the system one. Prepare the framework's own environment first by its guide
(`python3 tools/drishti.py setup`, which checks and prints the missing pieces).

## 2. Get the application

```
git clone <the application repository> <app>
cd <app>
git checkout <release tag>
```

An application release is **source**: the `.dmod` files are packed on the install, against that install's exec jar, and never shipped pre-packed.
Name the three locations once, as environment variables, so the commands below stay short:

| Variable | Equivalent flag | Meaning |
|---|---|---|
| `DRISHTI_FRAMEWORK` (else `DRISHTI_HOME`; one is required) | `--framework` | the framework folder |
| `DRISHTI_LOCAL_MAVEN_REPO` | `--maven-repo` | Maven's local repository |
| `DRISHTI_RISK_HOME` (required by `install-risk-engines`) | `--risk-home` | the built Drishti Risk |
| `DRISHTI_RUPAKA_HOME` (required by `pack` and `install`) | none | the Rūpaka checkout, packed (`target/dmod/rupaka-*.dmod`) |
| `DRISHTI_APP_HOME` (required by `install`) | `--app-home` | the application's own folder: not this repository, not the framework folder or inside it |
| `DRISHTI_ENVS` | `--envs` | the settings folder: holds `base.ini`; `install` writes `banking.ini` there |

```bash
# Linux and macOS
export DRISHTI_FRAMEWORK=<framework> DRISHTI_LOCAL_MAVEN_REPO=<maven-repo> DRISHTI_RISK_HOME=<risk> DRISHTI_RUPAKA_HOME=<rupaka> DRISHTI_APP_HOME=<app-home> DRISHTI_ENVS=<settings>
```

```powershell
# Windows PowerShell (this window only)
$env:DRISHTI_FRAMEWORK = "<framework>"; $env:DRISHTI_LOCAL_MAVEN_REPO = "<maven-repo>"; $env:DRISHTI_RISK_HOME = "<risk>"
$env:DRISHTI_RUPAKA_HOME = "<rupaka>"; $env:DRISHTI_APP_HOME = "<app-home>"; $env:DRISHTI_ENVS = "<settings>"
```

The examples below spell the flags out where a flag exists, which also works. **A global flag goes before the command** (`app.py --offline build`, not `app.py build --offline`).

## 3. Build against the framework SDK

**First Rūpaka, once** (in `<rupaka>`, against the same framework: [its guide, section 3](https://github.com/drishti-platform/drishti-rupaka/blob/main/docs/DEPLOYMENT_GUIDE.md#3-build-and-pack)):
`python3 tools/app.py --framework <framework> --maven-repo <maven-repo> build`, then `pack`. Banking's conformance checks run against its package, so
`pack` and `install` below stop and name `DRISHTI_RUPAKA_HOME` when it is missing. Then, here:

```
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> check
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> build
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> pack
```

| Step | What it does | You should see |
|---|---|---|
| `check` | the tools, the pin in `.mvn/maven.config`, the framework's SDK and exec jar | no failure line; a revision other than the pin is refused with both names |
| `build` | `mvn package` of both modules against `<framework>/sdk` (`--offline` passes Maven's offline switch; `--tail <folder>` names a read-only second repository) | `BUILD SUCCESS` for both modules |
| `pack` | the two `.dmod` files in `target/dmod`, each stamped with the exec jar it will run on, then the conformance checks beside the stock packages and Rūpaka's | two files, `banking-*.dmod` and `trading_systems-*.dmod`, and `all <n> conformance checks passed` for each; a failed check fails the step |

`build --tests` also runs the modules' unit tests (the drill's `build` part does this). Run `pack` again after any change of the framework jar: a `.dmod`
packed against another jar is refused at start. Stop the framework before a build or install on Windows, which locks the jars it runs.

## 4. Install the application

```
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> --app-home <app-home> --envs <settings> install
```

`install` runs these things, which you can also run alone: `install-risk-engines` (the two Drishti Risk engine JARs of the pin into `<app-home>/engines`; an
older `drishti-risk-*.jar` there is replaced, a missing JAR stops the command and names it), the two `.dmod` files **and Rūpaka's `rupaka-*.dmod`** (from `DRISHTI_RUPAKA_HOME`) with
`first-party.yaml` into `<app-home>/modules`, `distribution/drishti.banking.yaml` and `drishti.risk.yaml` into `<app-home>/distribution`, and `install-console` (`console-plugin/banking` with its Elements library into
`<app-home>/console-plugins`, or `--console-plugins <folder>`). It then writes `<settings>/banking.ini`. **`install` also places Rūpaka's console part** (`<rupaka>/console-plugin/rupaka`) in the same folder: without it the console answers `404` on the BI pages (`/bi/catalogue`, `/bi/designer`).

> **What the install touches.** The application's own folder, `<app-home>`, and **one file of the settings folder, `banking.ini`**: `drishti.distribution` and the whole lists
> `drishti.modules.home` and `drishti.engine-lib.path` (the framework's folder first, then the application's), all absolute. The framework folder, `base.ini`
> and `secrets.ini` are never written, and an `--app-home` that is the framework folder, inside it, or this repository is refused.

Check: `ls <app-home>/modules` lists `banking-*.dmod`, `trading_systems-*.dmod` and `rupaka-*.dmod`, `ls <app-home>/engines` the Risk JARs, and `ls <app-home>/console-plugins` `banking` and `rupaka`.

**The demo lake with Banking's data.** The framework's own test data holds no banking datasets, so the lake of the acceptance figures is built by this application, after `install` and with the framework stopped:

```bash
python3 tools/app.py --framework <framework> --app-home <app-home> --envs <settings> demo-lake
```

```powershell
py -3.13 tools\app.py --framework <framework> --app-home <app-home> --envs <settings> demo-lake
```

It makes `<app-home>/testdata` (links to the framework's test data and to this repository's `testdata/`, junctions on Windows: no privilege needed) and runs the framework's `lake demo --engine java --exposure committed` over it,
through `--app banking`. **You should see** `lake writer: java (asked for)`, a line per table, and `Demo lake ready: …` after a few minutes.

## 5. Configure

The application brings its settings with it; you choose three things.

1. **The console plugin folder.** `install-console` prints the line (the folder is `<app-home>/console-plugins` unless you named another). The setting is `plugins.dirs` (absolute folders, or starting with `${drishti.home}`,
   comma separated; the environment form is `DRISHTI_CONSOLE__PLUGINS__DIRS`). In a cluster file `deploy/stack/stack.yaml`:

   ```yaml
   console:
     settings:
       DRISHTI_CONSOLE__PLUGINS__DIRS: "<app-home>/console-plugins"
   ```

2. **The distribution.** `banking.ini` already names `<app-home>/distribution/drishti.banking.yaml`: the brand,
   the modules `banking, market_data, reference_data, trading_systems, rupaka` and the Risk, Trading and Market lenses.
3. **The module switch.** `config/modules/banking.yaml` holds the site default (`enabled: true`); **Admin -> Modules** records a switch that wins over the file;
   the setting `drishti.modules.banking.enabled` given at launch wins over both. A change takes effect at the next start; off, nothing of the module loads
   and its API answers `404 DRS-1025`.

**Engine files.** The application's compute engines are configured by one YAML each, shipped inside the module: `ccr`, `exposure`, `frtb-sa`, `market-risk`,
`mr-cube`, `sensitivities` and `var` (`modules/banking/engines/<name>.yaml`). Each has `drishti.engines.<name>.enabled` (**Admin -> Engines**: off, the engine
is gone everywhere), its inputs (the kinds it reads), limits (memory, request time, disk) and access (`row-rules`). **Never edit the shipped file.** Put a site
change in the override folder (`drishti.overrides.dir`, an absolute folder) at `banking/<kind>/<path>`. [SETTINGS.md](SETTINGS.md) lists every setting with its
default and meaning; it is generated (`python3 tools/settings_reference.py`).

**Retired names.** The VaR settings take the module's keys, `DRISHTI_MODULE_BANKING_VAR_*` (for example `DRISHTI_MODULE_BANKING_VAR_WINDOW`,
`DRISHTI_MODULE_BANKING_VAR_SYSTEM_BASKETS_SEED`). The old `DRISHTI_VAR_*` variables (`DRISHTI_VAR_SCENARIO_WINDOW`, `DRISHTI_VAR_SYSTEM_BASKETS_SEED`) are retired and
a packaged start refuses them: unset them in service files, `dev.ini` and the cluster file. A site edit of a file the framework used to hold under `config/`
(engine files, lenses, homes, tables) moves to the override folder; the start reports each one (`module resources, upgrade: ...`, also in **Admin -> Health**),
see [UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md#6-start-and-read-the-upgrade-report).

## 6. Start and stop with the framework

The framework starts and stops everything; the application has no process of its own. Run every command from `<framework>`. The settings folder `<settings>` (`DRISHTI_ENVS`) holds `base.ini`
(the install's own folders: copy the `dev.ini` that the framework's `setup` made, or `config/settings.examples/base.ini`; **Windows: forward slashes inside the file**, `C:/drishti-platform/drishti`),
`banking.ini` (written by `install`) and optionally `secrets.ini`. A missing file, or `DRISHTI_ENVS` unset, stops the start and names it.

**One server and one console** (the single-node start; `--demo` is the QA profile with development secrets, not for production):

```bash
export DRISHTI_ENVS=<settings>
export DRISHTI_CONSOLE__PLUGINS__DIRS=<app-home>/console-plugins           # the console reads the application's plugin folder
export DRISHTI_VAR_UNLISTED_ROLES=all                                      # the demo only: VaR shows every node to a role without an access entry
python3 tools/drishti.py --app banking start all --demo
python3 tools/drishti.py --app banking status
python3 tools/drishti.py --app banking stop all
```

```powershell
$env:DRISHTI_ENVS = "<settings>"
$env:DRISHTI_CONSOLE__PLUGINS__DIRS = "<app-home>\console-plugins"
$env:DRISHTI_VAR_UNLISTED_ROLES = "all"
py -3.13 tools\drishti.py --app banking start all --demo
py -3.13 tools\drishti.py --app banking status
py -3.13 tools\drishti.py --app banking stop all
```

**VaR is closed by default.** A role that opens VaR and has no entry in `drishti.var.access` sees no node, the administrator of the demo included, so the
acceptance check of section 7 would be refused. The demo opens it with `DRISHTI_VAR_UNLISTED_ROLES=all` in the window that starts it (above; a cluster: the same
line before `start cluster`). A shared or production site leaves it unset and gives each role its nodes instead (Known limitations: *VaR shows no node to a role
without an access entry*).

**A cluster** (three servers on 18480, 18791 and 18792 and the console on 17480) takes the application through **layered settings files** and **Banking's own cluster file**. The framework's shipped
`deploy/stack/stack.yaml` is stock-only (no `lakes:`, and no `lake:`, `packs:` or `off:` per node): started as shipped, a Banking cluster's other nodes point at a lake that does not exist and
their connectors go DOWN. This repository's `deploy/stack/` holds `banking-stack.yaml`, in which **every member reads the data folder's demo lake** (`lake: demo`: the lake `demo-lake` of [section 4](#4-install-the-application) builds, so build it first), with the two settings files it names
(`stack.ini`, `member.ini`). Copy that folder into the settings folder once, then start with the file:

```bash
cp -r <app>/deploy/stack <settings>/stack
python3 tools/drishti.py --settings <settings>/base.ini,<settings>/banking.ini start cluster --cluster <settings>/stack/banking-stack.yaml
python3 tools/drishti.py --settings <settings>/base.ini,<settings>/banking.ini status --cluster <settings>/stack/banking-stack.yaml
python3 tools/drishti.py --settings <settings>/base.ini,<settings>/banking.ini stop cluster --cluster <settings>/stack/banking-stack.yaml
```

```powershell
Copy-Item -Recurse <app>\deploy\stack <settings>\stack
$B = "$env:USERPROFILE\drishti-envs"
py -3.13 tools\drishti.py --settings "$B\base.ini,$B\banking.ini" start cluster --cluster "$B\stack\banking-stack.yaml"
py -3.13 tools\drishti.py --settings "$B\base.ini,$B\banking.ini" status --cluster "$B\stack\banking-stack.yaml"
py -3.13 tools\drishti.py --settings "$B\base.ini,$B\banking.ini" stop cluster --cluster "$B\stack\banking-stack.yaml"
```

**The acceptance check of a cluster** needs the cluster's token secret in the window that runs `doctor`: the first start made it in `stack/secrets.env` beside the cluster file.

```bash
set -a; . <settings>/stack/secrets.env; set +a
```

```powershell
Get-Content "$env:USERPROFILE\drishti-envs\stack\secrets.env" | ForEach-Object { $k, $v = $_ -split '=', 2; if ($k -and $v) { Set-Item "env:$k" $v } }
```

(A single node started with `--demo` runs on the development secret: `DRISHTI_TOKEN_SECRET=drishti-dev-only-token-secret-change-me-0123456789`.)

`<settings>` is the full path of the settings folder (Windows: `$env:USERPROFILE\drishti-envs`, as `$B` above). **`~` is not expanded inside `--settings`**: let the shell expand `$HOME` for you, use `$env:USERPROFILE`, or write the full path. The cluster's secrets
(`secrets.env`) and node folders are made in the cluster file's folder on the first start. The console of the cluster reads the plugin folder through `DRISHTI_CONSOLE__PLUGINS__DIRS` (set as above in the window, or under `console: settings:` of the cluster file).
`--app banking` is for a single server; a cluster uses the layered `--settings`. Run **either** the single node **or** the cluster: they share 18480 and 17480.

Give people the machine's real address (`http://<host>:17480`), never `localhost`. Sign in as the framework's guide says. Stop before every build or install; a running JVM keeps the old `.dmod` until the next start.

## 7. Verify

```bash
export DRISHTI_TOKEN_SECRET=<the token secret the server runs with>      # a single --demo node: drishti-dev-only-token-secret-change-me-0123456789; a cluster: stack/secrets.env (section 6)
python3 tools/drishti.py --app banking doctor --acceptance
```

```powershell
$env:DRISHTI_TOKEN_SECRET = "<the token secret the server runs with>"
py -3.13 tools\drishti.py --app banking doctor --acceptance
```

(`--server` and `--console` name the addresses when the ports are not 18480 and 17480.) The banking module declares the check (`modules/banking/tests/banking.acceptance.yaml`: open `VAR BANK`, read the two figures).
It passes when it prints the stack's data figures, the same ones the application's goldens hold:

| Figure | Value |
|---|---|
| VaR 99% | **167,372,692** |
| Expected shortfall 97.5% | **210,131,972** |

**You should see** one `PASS  Drishti acceptance: VAR BANK VaR 99% 167,372,692 and VAR BANK ES 97.5% 210,131,972 and about product Drishti Banking …` line and exit code 0. **Without `DRISHTI_TOKEN_SECRET`** the server names its
modules only to the service identity, so the application's check is not asked, and the line reads `PASS (kernel only; application check skipped)` after `application check skipped: DRISHTI_TOKEN_SECRET not set; the modules banking were not asked ...`: that is not a pass of Banking.
**Large dates.** The first VaR ask of a business date builds its book, which can take minutes for a large date; afterwards the kept file is used. `DRISHTI_MARKET_RISK_REQUEST_SECONDS` (600, ten minutes) is the longest one request may take, that build included ([VAR_GUIDE.md](../modules/banking/guides/VAR_GUIDE.md), "How long a first open may take").

A line `[FAIL] VAR BANK: ... the engine market-risk has no rows` means the lake has no Banking data: run `demo-lake` ([section 4](#4-install-the-application)) with the framework stopped, and start again.

By hand: open the console, enter `VAR BANK`, read the same two numbers. **Admin -> Modules** shows `banking`, `trading_systems` and `rupaka` on beside the framework's stock
modules; **Admin -> Engines** shows the Risk engines on; **BI -> Catalogue** opens (Rūpaka's pages). If a figure differs, edit nothing: roll back (section 9) and follow [QA_GUIDE.md](QA_GUIDE.md#6-reporting-a-failure).

Before you hand over, the application's own start test proves the install loads: `python3 tools/app.py --framework <framework> test` (the framework install plus
the application's `.dmod` files and Rūpaka's must start and every module must load; `DRISHTI_RUPAKA_HOME` names Rūpaka's folder).

## 8. Upgrade

* **From a single install** (the banking module inside one Drishti folder): [UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md): back up, stop, upgrade the
  framework, install the application, name `plugins.dirs`, start the cluster with the layered settings files, read the report, verify, roll back. Nothing is converted; data stays where it is.
* **To a new application release** on the same framework: stop the stack, `git checkout <new tag>` in `<app>`, run `check`, `build`, `pack`, `install` again
  (it rewrites `banking.ini` whole), start, verify.
* **To a new framework revision:** the application is rebuilt for it: change the revision only with the application release that names it
  (`.mvn/maven.config`); `check` refuses a mismatch. Install the new framework, then `build`, `pack` and `install` again (the `.dmod` stamp follows the new exec jar).

## 9. Roll back

The data folder is never touched by the application, so only the program is returned. Stop the stack, then:

```
python3 tools/drishti.py stop cluster
rm -r <app-home>.previous && cp -r <app-home> <app-home>.previous          # before an upgrade: keeps the old modules, engines, distribution, console part
```

To go back, stop the stack, put `<app-home>.previous` back as `<app-home>` (or `git checkout` the previous application tag in `<app>` and run `pack` and `install` again,
which rewrites `banking.ini`), start, and run the checks of section 7. To remove the application altogether: stop, delete `<app-home>` and `<settings>/banking.ini`, start the
framework with `--settings <settings>/base.ini` alone. Rolling back to the single install is the last section of
[UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md#8-roll-back).

## 10. Check list

| Done | Check |
|---|---|
| [ ] | Java 25, Python 3.11+, Maven answer; the Lake wheel prints the version its pin names; Rūpaka is built and packed (`DRISHTI_RUPAKA_HOME`) |
| [ ] | `app.py check` clean; `build` and `pack` finish; two `.dmod` files in `target/dmod` |
| [ ] | `install` finished; `<app-home>/modules` (banking, trading_systems, rupaka), `engines` and `console-plugins` (banking, rupaka) hold the application's files and `<settings>/banking.ini` exists; `demo-lake` finished |
| [ ] | `plugins.dirs` is set; no `DRISHTI_VAR_*` variable remains |
| [ ] | `start cluster` and `status all` show every node and the console up |
| [ ] | `doctor --acceptance` (with `DRISHTI_TOKEN_SECRET` set) prints VaR 167,372,692 and ES 210,131,972, not `application check skipped` |
| [ ] | `app.py test` passes |

## Known limitations and workarounds

Each item says what you see and what to do; commands are given for Linux and for PowerShell.

### VaR dates built ahead on a cluster without sharding

Each date of the VaR window is built ahead by one member; another member builds it the first time a person asks it for that date, and that person sees
**Preparing** until it is ready. For every member to answer every date of the window at once, switch VaR sharding on (VAR_GUIDE.md section 28), or set
`drishti.hot.target.var.window-dates` lower so the first builds are short. On the shipped route the same member also has the engine build the date (the
date's `engine` entry in Admin → Hot memory; VAR_GUIDE.md section 26.10).

### VaR shows no node to a role without an access entry

With security on, VaR is closed by default: a role that opens VaR and has no entry in `drishti.var.access` is refused with *VaR shows you no node*,
and Admin → Health (`varAccessWarnings`) names each such role. Give the role its nodes (`drishti.var.access.<role>[MGMT~BANK]=positions` for the whole
bank), or set `drishti.module.banking.var.access-default: all` (environment `DRISHTI_VAR_UNLISTED_ROLES=all`) for every role without an entry to see every node.

### With security off, VaR node limits limit nobody

`drishti.var.access` limits the roles of signed-in people. With `drishti.security.enabled: false` there are no roles, so everyone sees every
node; while the setting has entries the server logs one warning at start and Admin → Health shows it (`varAccessWarnings`). Switch security on
wherever the node limits must apply.

### A row rule on the P&L vectors gives no VaR on a date the server answers itself

A role with a row rule on `pnl-vector` or `scenario-pv` is answered by the engine, over the rows the rule leaves. On a date the server answers
itself for everyone (pinned inputs, intraday marks, a load the engine refused: VAR_GUIDE.md section 9), that role gets no figure and is told why
in words, because the server's own route cannot apply such a rule. Limit such a role with node rules (`drishti.var.access`) instead where it
must read those dates.

### The exposure proxy and the pre-deal check without a template need the SA-CCR module

The `addon` what-if and a pre-deal check of a described trade (asset class, notional, maturity) take each trade's SA-CCR supervisory factor
from the SA-CCR module (`sa_ccr_py`). Without it they answer *the proxy what-if ... take each trade's SA-CCR supervisory factor from the
SA-CCR module ..., which is not installed or is off on this server* (`503 DRS-1022`); the exact method, a check `LIKE` a booked trade and
every other exposure figure work as before. Install the module's `.dmod` into the modules folder and switch it on for the roles that use
exposure (Admin → Modules), as for any module; the node needs Python 3.11 with PyYAML and PyArrow (`DRISHTI_PYTHON`).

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

Install Drishti Risk into your own Maven local repository (a folder of your choosing, passed to Maven as `-Dmaven.repo.local=<maven-repo>`), then build Banking against that same repository. Rupaka's build reads the same folder through `DRISHTI_LOCAL_MAVEN_REPO`, Banking's through `--maven-repo`. Without Risk in it, Banking's build stops with "Could not find artifact com.ash.drishtiplatform.risk:risk-quant:jar:..."; a separate, empty Maven repository does not work either, because Risk built into it cannot use the SDK's bills of materials there ("drishti-api-bom ... present, but unavailable").

```bash
(cd drishti-risk/java && ./mvnw clean install -DskipTests -Dmaven.repo.local=<maven-repo>)
cd drishti-banking
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> check
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> build
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> pack
```

```powershell
Push-Location drishti-risk\java; .\mvnw.cmd clean install -DskipTests "-Dmaven.repo.local=<maven-repo>"; Pop-Location
Set-Location drishti-banking
$repo = "<maven-repo>"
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

A page stops waiting for a VaR answer after one minute (two for some pages). Open the page again a little later.

The first question of a date of about a million positions takes up to about 40 seconds on a 24-core server, most of it reading the date
from the lake on one thread; later questions take milliseconds. Prepare the newest dates ahead (the nightly preparation, or one question
after the load) so that nobody waits for the first one.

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
