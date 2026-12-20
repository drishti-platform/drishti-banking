<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking: IntelliJ IDEA, PyCharm and VS Code

How to open the application in the three IDEs, build and test it, and run and debug it against a Drishti framework install. The IDE setup of the framework itself
(its server launchers, the settings file `<your folder>/dev.ini`, the console's environment, the PKIX note behind a company proxy) is the framework's
[IDE guide](https://github.com/drishti-platform/drishti/blob/main/docs/guides/IDE_GUIDE.md) and is not repeated here. Deploying is [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md); testing is [QA_GUIDE.md](QA_GUIDE.md).

| IDE | Use it for | Open this |
|---|---|---|
| IntelliJ IDEA | the Java of the two modules and `tests/it`: build, unit tests, debug in a running server | the root `pom.xml` of this repository |
| PyCharm | the Python: `tools/`, `tests/`, the console part, the drill | this repository's folder |
| VS Code | both, in one window | `drishti-banking.code-workspace` |

## 1. The launchers and where they live

The platform has one launcher standard, the same in every repository: launchers are named `<Product>: <verb> [<what>]` and are checked in as visible files, with no
`.idea`, `.run` or `.vscode` folder in the source. This repository follows it exactly:

* `run-configs/*.run.xml`: the JetBrains launchers (IntelliJ shows the Maven and Remote ones, PyCharm the Python ones). A file is named without the colon
  (`Drishti Banking build.run.xml`); the launcher inside is `Drishti Banking: build`.
* `drishti-banking.code-workspace`: the VS Code workspace, with a **task** per build and check launcher and a **launch** entry (F5) per Python tool and for the Java attach, under the same names.

| Launcher | Runs | Where |
|---|---|---|
| `Drishti Banking: check` | `tools/app.py check` | PyCharm, VS Code |
| `Drishti Banking: build` | `tools/app.py build --tests` | PyCharm, VS Code |
| `Drishti Banking: build modules` | Maven `clean package -DskipTests` on `modules/banking` and `modules/trading_systems` | IntelliJ, VS Code |
| `Drishti Banking: unit tests` | Maven `clean test` on the same two modules | IntelliJ, VS Code |
| `Drishti Banking: pack` | `tools/app.py pack` | PyCharm, VS Code |
| `Drishti Banking: install` | `tools/app.py install` | PyCharm, VS Code |
| `Drishti Banking: test` | `tools/app.py test`, the start test | PyCharm, VS Code |
| `Drishti Banking: drill list` / `drill dry run` | `tools/drill.py --list` / `--dry` (run nothing) | PyCharm, VS Code |
| `Drishti Banking: drill goldens` | `tools/drill.py --parts goldens --heavy` (about 30 minutes) | PyCharm, VS Code (task) |
| `Drishti Banking: check docs` | `tools/check_docs.py` | PyCharm, VS Code |
| `Drishti Banking: check settings` | `tools/settings_reference.py --check` | PyCharm, VS Code |
| `Drishti Banking: attach to server (port 5005)` | a remote JVM debug session on port 5005 | IntelliJ, VS Code |

Nothing here writes a machine path, creates an environment or installs a library. The launchers read these environment variables, set once for the IDE:

| Variable | Value |
|---|---|
| `DRISHTI_FRAMEWORK` | the framework folder (the install the application is built for) |
| `DRISHTI_LOCAL_MAVEN_REPO` | Maven's local repository folder (the tool never uses Maven's default one unless you name it) |
| `DRISHTI_RISK_HOME` | the built Drishti Risk of the pin |
| `DRISHTI_RUPAKA_HOME` | the Rūpaka checkout, built and packed (`target/dmod/rupaka-*.dmod`): Banking requires the `rupaka` module, so `pack` (its conformance checks) and `install` need it |
| `DRISHTI_APP_HOME`, `DRISHTI_ENVS` | `install` only: the application's own folder and the settings folder (it writes `banking.ini` there) |

In IntelliJ and PyCharm set them under **Run, Edit Configurations, Edit configuration templates** (Python, Maven), or in the environment you start the IDE from; in VS Code in
the environment you start it from (Windows: user environment variables, then restart VS Code). The Python the launchers use is the interpreter you choose: Python 3.11
or newer with the libraries of the framework's console environment and the Lake wheel of the framework's `lib/wheels` ([DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md#1-what-you-need)).
Drishti makes no virtual environment; if you made your own, choose it.

## 2. IntelliJ IDEA (Java)

1. **Open** the root `pom.xml` (**File, Open**, choose the file, **Open as Project**). The modules are `modules/banking`, `modules/trading_systems` and `tests/it`; the JDK is Java 25
   (**Project Structure, SDK**).
2. **Maven settings, once.** The modules compile against the framework's SDK, which is a Maven repository inside the framework. **Settings, Build Tools, Maven**: *User settings file*
   `<framework>/sdk/settings.xml` (override ticked), *Local repository* your `<maven-repo>`. The version is the line `-Drevision=` of `.mvn/maven.config`, which Maven reads by itself.
   Behind a company proxy that re-signs HTTPS see the framework's guide for `PKIX path building failed`.
3. **Reload** the Maven project. Folders **IntelliJ-banking** in the drop-down list the Maven and Remote launchers.
4. **Build:** run `Drishti Banking: build modules`; **unit tests:** `Drishti Banking: unit tests`, or the green arrow beside one test class. A packed, installable result still comes from `Drishti Banking: pack` and `install`
   (PyCharm or the command line): the `.dmod` is stamped against the exec jar of the install.
5. **Debug the Java in a running server.** The application runs inside the framework's server JVM. Add one line to that server's JVM options file (the framework's
   `<your folder>/jvm-<profile>.args`):

   ```
   -agentlibjdwp=transport=dt_socket,server=y,suspend=n,address=localhost:5005
   ```

   Stop the framework, run `build`, `pack` and `install`, start the server, set a breakpoint in the module's Java and run `Drishti Banking: attach to server (port 5005)`.
   Remove the line when you are done: a debug port is not for a shared server.
6. **The integration tests** (`tests/it`) run in the IDE too, but they need the framework's exec jar, its stock packages and a lake: the drill builds all of that
   (`tools/drill.py --parts goldens`, [QA_GUIDE.md](QA_GUIDE.md#3-the-drill)). Run them from the drill, then re-run one class from the IDE once the drill has left its `target/` folders.

## 3. PyCharm (Python)

1. **Open** this repository's folder as the project (not the same folder in IntelliJ at the same time: *module not specified*).
2. **Interpreter:** **Settings, Project, Python Interpreter**: choose your Python 3.11+. PyCharm's *Package requirement is not satisfied* hints are the framework's libraries
   the console needs; install them with the framework's two pip commands from its wheel pack, as its guide says.
3. The launchers appear in the folder **PyCharm-banking**. Run `Drishti Banking: check`, then `build`, `pack`, `install`, `test`. Output shows in the Run window; stop the framework before `install`.
4. **Debug** any of them with the bug icon (breakpoints in `tools/app.py`, `tools/drill.py`, `tools/itlake.py`).
5. **Run one test:** right-click a test function or file in `tests/` and **Run pytest**, or make a pytest run configuration with the working directory `$PROJECT_DIR$`. Tests that need a framework
   install read `DRISHTI_HOME` (set it to `<framework>` in the run configuration; `tests/test_start.py` skips without it). The pytest options are in `pytest.ini` (no cache folder is created).
6. **The drill and the docs guards:** `Drishti Banking: drill list`, `drill dry run`, `check docs`, `check settings`. A full drill is run from a terminal ([QA_GUIDE.md](QA_GUIDE.md#3-the-drill)).

## 4. VS Code

1. Install the extensions the workspace recommends (Python, Python Debugger, Extension Pack for Java, YAML).
2. **File, Open Workspace from File:** `drishti-banking.code-workspace` (a visible file at the root; a copy for yourself is fine, a pull overwrites the shipped one).
3. Set `JAVA_HOME` to JDK 25 and the environment variables of section 1 *before* starting VS Code; choose the interpreter with **Python: Select Interpreter**.
4. **Terminal, Run Task** lists the tasks under the standard names: `Drishti Banking: check`, `build`, `build modules`, `unit tests`, `pack`, `install`, `test`, `drill list`, `drill dry run`, `drill goldens`, `check docs`, `check settings`.
   The default build task (Ctrl+Shift+B) is `Drishti Banking: build`; the default test task is `Drishti Banking: test`.
5. **Run and Debug** (Ctrl+Shift+D) lists the launch entries with the same names: F5 on a Python tool debugs it; `Drishti Banking: attach to server (port 5005)` attaches the Java debugger as in section 2, step 5.
6. The Maven tasks use `${env:DRISHTI_FRAMEWORK}/sdk/settings.xml` and `${env:DRISHTI_LOCAL_MAVEN_REPO}`; on Windows the paths use `\`. Python is `python3`, or `py -3.13` on Windows.

## 5. Running the application against a framework install

From any IDE, the loop is the same: stop the framework, build and pack Rūpaka once in its own checkout ([its IDE guide](https://github.com/drishti-platform/drishti-rupaka/blob/main/docs/IDE_GUIDE.md)), then `check`, `build`, `pack`, `install` here, start the framework (the framework's own launchers or
`python3 tools/drishti.py start cluster` from `<framework>`), then verify with `python3 tools/drishti.py doctor --acceptance`: VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972
([DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md#7-verify)). The console's pages are on `http://<host>:17480`, as the framework's guide says. The framework's launchers
(`Drishti: run server (demo)` and its console) belong to the framework's project; open it in its own window, beside this one, and use its launcher folders there. Do not touch a stack someone else is testing.

## 6. When it does not work

| Symptom | Cause and fix |
|---|---|
| `app.py` stops at `check` naming two revisions | the framework folder is another revision than `.mvn/maven.config`; point `DRISHTI_FRAMEWORK` at the right one |
| `pack` or `install` says banking requires the rupaka module and names `DRISHTI_RUPAKA_HOME` | build and pack the Rūpaka checkout first (`python3 tools/app.py build`, then `pack`, there) and name it |
| `build` says to name the Maven repository | `DRISHTI_LOCAL_MAVEN_REPO` is not in the launcher's environment (templates, section 1) |
| IntelliJ cannot resolve the framework's artifacts | the Maven *User settings file* is not `<framework>/sdk/settings.xml`, or the framework's `build sdk` was not run |
| the server refuses a `.dmod` | packed against another exec jar: run `pack` and `install` again after any framework change |
| `install` cannot replace a file on Windows | the framework is still running: stop it |
| the debugger cannot attach | the JVM options line is missing, or the server was not restarted after adding it |
| a launcher in the IDE differs from the command line | the IDE's environment lacks the variables; start the IDE from a shell that has them |

## Known limitations and workarounds

- **JDK 25 is the project SDK.** IntelliJ: File, Project Structure, Project SDK; VS Code: the Java home of the Java extension. An IDE left on an older JDK builds nothing.
- **Maven settings and one repository.** Give Maven the framework's `sdk/settings.xml`, and one local repository shared by Risk, Rupaka and Banking, so that each finds the others it was built beside (see "Building Banking beside Risk" in the deployment guide).
- **A module's run configuration needs the framework folder by its full path:** the environment variable `DRISHTI_HOME` and the Maven option `-Ddrishti.home`, both absolute (a relative `..` misses the jar).

```bash
export DRISHTI_HOME="$(cd .. && pwd)"
mvn -s "$DRISHTI_HOME/sdk/settings.xml" -Ddrishti.home="$DRISHTI_HOME" verify
```

```powershell
$env:DRISHTI_HOME = (Resolve-Path ..).Path
mvn -s "$env:DRISHTI_HOME\sdk\settings.xml" "-Ddrishti.home=$env:DRISHTI_HOME" verify
```

PyCharm and VS Code run the console, tests and the module the same way: put `DRISHTI_HOME` in the run configuration's environment, as a full path.
