<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking: deployment guide

Step by step, on **Linux, Windows and macOS**: prepare the machine, build Drishti Banking against a Drishti framework install, install it into its own
folder beside that install, configure it, start it with the framework, verify it with the banking figures, upgrade and roll back. A PDF copy is
[DEPLOYMENT_GUIDE.pdf](DEPLOYMENT_GUIDE.pdf). The testers' companion is [QA_GUIDE.md](QA_GUIDE.md); the IDE setup is [IDE_GUIDE.md](IDE_GUIDE.md).

Drishti Banking is an application on the Drishti framework: two modules (`banking`, `trading_systems`), a console part and the Drishti Risk engines,
installed into **its own folder** beside a framework install (the framework folder is only read). The framework never names it. Everything that is the framework's job (installing Java and Python, the data folder,
the settings folder with `base.ini`, clusters, services, PostgreSQL, TLS, the Lake wheel) is in the framework's
[Deployment and QA guide](https://github.com/drishti-platform/drishti/blob/main/docs/DEPLOYMENT_AND_QA_GUIDE.md) and its
[Operations guide](https://github.com/drishti-platform/drishti/blob/main/docs/guides/OPERATIONS_GUIDE.md); this guide covers what the application adds.

**Conventions.** `<framework>` is the framework folder (a built checkout or an unpacked release, the framework's `DRISHTI_HOME`); `<app>` is this
repository's checkout; `<risk>` the built Drishti Risk of the pin; `<app-home>` the application's own install folder (an absolute folder of your choice); `<settings>` the settings folder (`DRISHTI_ENVS`); `<maven-repo>` a Maven local repository folder you choose. Every command is a Python command.
Linux and macOS write `python3 tools/app.py ...` with `/` paths; Windows writes `py -3.13 tools\app.py ...` (or `python`) with `\` paths. Where only the
slashes differ, one line is shown. No `.exe` is needed anywhere: Java, Python and Maven only.

## 1. What you need

| Need | Detail | Linux | Windows | macOS |
|---|---|---|---|---|
| The framework install it pins | the release named by the line `-Drevision=` of `.mvn/maven.config` (today `2.9.11.i9f`): its exec jar `lib/drishti-server-<revision>-exec.jar`, `sdk/settings.xml` and the stock modules in `modules/`. `check` refuses any other revision | built with the framework's `python3 tools/drishti.py build jar` and `build sdk --framework` | `py -3.13 tools\drishti.py build jar`, `build sdk --framework` | as Linux |
| Java 21 | the JDK the framework names; `JAVA_HOME` points at it | distribution package, e.g. `/usr/lib/jvm/java-21-openjdk-amd64` | `C:\jdk-21` | `/Library/Java/JavaVirtualMachines/jdk-21.jdk/Contents/Home` |
| Maven | on the path (the application has no wrapper; the framework's `mvnw` also works for the framework itself) | package manager | unzip, add `bin` to `PATH` | as Linux |
| Python 3.11 or newer (tested on 3.13) | runs `tools/app.py`, `tools/drill.py` and the framework's `tools/drishti.py`. The libraries the console needs are **checked, never installed**: the tool prints the command for you to run. Drishti makes no virtual environment | `python3` | `py -3.13` | `python3` |
| Drishti Lake wheel 0.9.4 | installed by you, offline, into the Python that runs the console and the tools (see below) | | | |
| Drishti Risk of the pin | the two engine JARs of `drishti.risk.version` in `pom.xml`, built in `<risk>` | | | |
| A Maven repository folder | `--maven-repo <maven-repo>` or `DRISHTI_LOCAL_MAVEN_REPO`; `build` stops without it and the tool never writes `$DRISHTI_LOCAL_MAVEN_REPO` | | | |

**The Lake wheel.** Install it from the framework's `lib/wheels`, offline, into the Python that runs the console (never from a public index):

```
python3 -m pip install --no-index --no-deps --force-reinstall <framework>/lib/wheels/drishti_lake-0.9.4-py3-none-any.whl
python3 <framework>/tools/lake/lakewheel.py              # prints the pin and "(ok)" for the wheel
python3 -c "import drishti_lake; print(drishti_lake.__version__)"      # 0.9.4
```

Windows: `py -3.13 -m pip install --no-index --no-deps --force-reinstall <framework>\lib\wheels\drishti_lake-0.9.4-py3-none-any.whl`. Use the interpreter of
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
| `DRISHTI_APP_HOME` (required by `install`) | `--app-home` | the application's own folder: not this repository, not the framework folder or inside it |
| `DRISHTI_ENVS` | `--envs` | the settings folder: holds `base.ini`; `install` writes `banking.ini` there |

Linux and macOS: `export DRISHTI_FRAMEWORK=<framework> DRISHTI_LOCAL_MAVEN_REPO=<maven-repo> DRISHTI_RISK_HOME=<risk> DRISHTI_APP_HOME=<app-home> DRISHTI_ENVS=<settings>`. Windows (PowerShell):
`$env:DRISHTI_FRAMEWORK="<framework>"` and the same for the others. The examples below spell the flags out, which also works.

## 3. Build against the framework SDK

```
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> check
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> build
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> pack
```

| Step | What it does | You should see |
|---|---|---|
| `check` | the tools, the pin in `.mvn/maven.config`, the framework's SDK and exec jar | no failure line; a revision other than the pin is refused with both names |
| `build` | `mvn package` of both modules against `<framework>/sdk` (`--offline` passes Maven's offline switch; `--tail <folder>` names a read-only second repository) | `BUILD SUCCESS` for both modules |
| `pack` | the two `.dmod` files in `target/dmod`, each stamped with the exec jar it will run on, then the conformance checks | two files, `banking-*.dmod` and `trading_systems-*.dmod`; a failed check fails the step |

`build --tests` also runs the modules' unit tests (the drill's `build` part does this). Run `pack` again after any change of the framework jar: a `.dmod`
packed against another jar is refused at start. Stop the framework before a build or install on Windows, which locks the jars it runs.

## 4. Install the application

```
python3 tools/app.py --framework <framework> --risk-home <risk> --maven-repo <maven-repo> --app-home <app-home> --envs <settings> install
```

`install` runs three things you can also run alone: `install-risk-engines` (the two Drishti Risk engine JARs of the pin into `<app-home>/engines`; an
older `drishti-risk-*.jar` there is replaced, a missing JAR stops the command and names it), the two `.dmod` files and `first-party.yaml` into `<app-home>/modules`
with `distribution/drishti.banking.yaml` into `<app-home>/distribution`, and `install-console` (`console-plugin/banking` with its Elements library into
`<app-home>/console-plugins`, or `--console-plugins <folder>`). It then writes `<settings>/banking.ini`.

> **What the install touches.** The application's own folder, `<app-home>`, and **one file of the settings folder, `banking.ini`**: `drishti.distribution` and the whole lists
> `drishti.modules.home` and `drishti.engine-lib.path` (the framework's folder first, then the application's), all absolute. The framework folder, `base.ini`
> and `secrets.ini` are never written, and an `--app-home` that is the framework folder, inside it, or this repository is refused.

Check: `ls <app-home>/modules` lists `banking-*.dmod` and `trading_systems-*.dmod`, and `ls <app-home>/engines` the Risk JARs.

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
   the modules `banking, market_data, reference_data, trading_systems` and the Risk, Trading and Market lenses.
3. **The module switch.** `config/modules/banking.yaml` holds the site default (`enabled: true`); **Admin -> Modules** records a switch that wins over the file;
   the setting `drishti.modules.banking.enabled` given at launch wins over both. A change takes effect at the next start; off, nothing of the module loads
   and its API answers `404 DRS-1025`.

**Engine files.** The application's compute engines are configured by one YAML each, shipped inside the module: `ccr`, `exposure`, `frtb-sa`, `market-risk`,
`mr-cube`, `sensitivities`, `simm` and `var` (`modules/banking/engines/<name>.yaml`). Each has `drishti.engines.<name>.enabled` (**Admin -> Engines**: off, the engine
is gone everywhere), its inputs (the kinds it reads), limits (memory, request time, disk) and access (`row-rules`). **Never edit the shipped file.** Put a site
change in the override folder (`drishti.overrides.dir`, an absolute folder) at `banking/<kind>/<path>`. [SETTINGS.md](SETTINGS.md) lists every setting with its
default and meaning; it is generated (`python3 tools/settings_reference.py`).

**Retired names.** The VaR settings take the module's keys, `DRISHTI_MODULE_BANKING_VAR_*` (for example `DRISHTI_MODULE_BANKING_VAR_WINDOW`,
`DRISHTI_MODULE_BANKING_VAR_SYSTEM_BASKETS_SEED`). The old `DRISHTI_VAR_*` variables (`DRISHTI_VAR_SCENARIO_WINDOW`, `DRISHTI_VAR_SYSTEM_BASKETS_SEED`) are retired and
a packaged start refuses them: unset them in service files, `dev.ini` and the cluster file. A site edit of a file the framework used to hold under `config/`
(engine files, lenses, homes, tables) moves to the override folder; the start reports each one (`module resources, upgrade: ...`, also in **Admin -> Health**),
see [UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md#6-start-and-read-the-upgrade-report).

## 6. Start and stop with the framework

The framework starts and stops everything; the application has no process of its own.

```
export DRISHTI_ENVS=<settings>                # holds base.ini, banking.ini, secrets.ini (the framework's tools read them in that order, the later wins)
export DRISHTI_CONSOLE__PLUGINS__DIRS=<app folder>/console-plugins     # the console reads the application's plugin folder
python3 tools/drishti.py --settings $DRISHTI_ENVS/base.ini,$DRISHTI_ENVS/banking.ini start cluster   # three servers (18480, 18791, 18792) and the console (17480)
python3 tools/drishti.py status all
python3 tools/drishti.py --settings <settings>/base.ini,<settings>/banking.ini stop cluster
```

A cluster takes the application through layered settings files; `--app` is for a single server.

Run them from `<framework>`. A missing `base.ini` or `banking.ini`, or `DRISHTI_ENVS` unset, stops the start naming the file. A single server: `--app banking start server` and `--app banking start console` (and `stop server`, `stop console`). On Windows write
`py -3.13 tools\drishti.py ...`. Give people the machine's real address (`http://<host>:17480`), never `localhost`. Sign in as the framework's guide says.
Stop before every build or install; a running JVM keeps the old `.dmod` until the next start.

## 7. Verify

```
python3 tools/drishti.py --app banking doctor --acceptance
```

The banking module declares the check (`modules/banking/tests/banking.acceptance.yaml`: open `VAR BANK`, read the two figures). It passes when it prints the
stack's data figures, the same ones the application's goldens hold:

| Figure | Value |
|---|---|
| VaR 99% | **167,372,692** |
| Expected shortfall 97.5% | **210,131,972** |

By hand: open the console, enter `VAR BANK`, read the same two numbers. **Admin -> Modules** shows `banking` and `trading_systems` on beside the framework's stock
modules; **Admin -> Engines** shows the Risk engines on. A failure `fix:` line printed by the check (`lake demo --engine java`) builds the demo lake the check
reads. If a figure differs, edit nothing: roll back (section 9) and follow [QA_GUIDE.md](QA_GUIDE.md#6-reporting-a-failure).

Before you hand over, the application's own start test proves the install loads: `python3 tools/app.py --framework <framework> test` (the framework install plus
the two `.dmod` files must start and every module must load).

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
| [ ] | Java 21, Python 3.11+, Maven answer; the Lake wheel prints `0.9.4` |
| [ ] | `app.py check` clean; `build` and `pack` finish; two `.dmod` files in `target/dmod` |
| [ ] | `install` finished; `<app-home>/modules` and `<app-home>/engines` hold the application's files and `<settings>/banking.ini` exists |
| [ ] | `plugins.dirs` is set; no `DRISHTI_VAR_*` variable remains |
| [ ] | `start cluster` and `status all` show every node and the console up |
| [ ] | `doctor --acceptance` prints VaR 167,372,692 and ES 210,131,972 |
| [ ] | `app.py test` passes |
