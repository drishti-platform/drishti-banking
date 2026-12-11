<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Install Drishti Banking

Drishti Banking is an application on the Drishti framework: two modules (`banking` and `trading_systems`), a console part and the Drishti Risk
engines, and it **requires the `rupaka` module** (Rūpaka, the BI module: its package and console part are installed with Banking's). It is installed into its own folder beside a framework folder; the framework never names it. Genomics and banking are separate applications: one install
runs one of them.

## What you need

| Need | Detail |
|---|---|
| A framework folder | a built install or checkout of the framework release named in `.mvn/maven.config` (`-Drevision=`): the exec jar `lib/drishti-server-<revision>-exec.jar`, the module SDK (`sdk/settings.xml`) and the stock modules `market_data` and `reference_data` packed in `modules/` |
| Java and Maven | the JDK the framework names, and Maven on the path (or the framework's `mvnw`) |
| Python 3 | to run `tools/app.py`; the packages it needs are checked and the command to install them is printed, never run for you |
| Rūpaka, packed | a Rūpaka checkout in which `python3 tools/app.py build` and `pack` have run, named by `DRISHTI_RUPAKA_HOME` (`pack` and `install` stop without it) |
| Drishti Risk | the two engine JARs of the pin (`drishti.risk.version` in `pom.xml`), built in a checkout beside this one or given with `--risk-home` |
| A Maven repository folder | `--maven-repo <folder>` (or `DRISHTI_LOCAL_MAVEN_REPO`); the tool never writes the user's default repository |

## Steps

```
python3 tools/app.py --framework <framework-folder> check
python3 tools/app.py --framework <framework-folder> build
python3 tools/app.py --framework <framework-folder> pack
python3 tools/app.py --framework <framework-folder> --app-home <application-folder> --envs <settings-folder> install
python3 tools/app.py --framework <framework-folder> --app-home <application-folder> --envs <settings-folder> demo-lake
```

1. `check` reports the tools, the framework folder, the exec jar and the revision, and refuses a framework of another revision.
2. `build` compiles both modules against the SDK of the framework.
3. `pack` writes the two `.dmod` files to `target/dmod`, each stamped with the exec jar it will run on, then runs the conformance checks of the
   packages beside the stock ones.
4. `install` writes **the application's own folder** (`--app-home`, else `DRISHTI_APP_HOME`; an absolute folder that is neither this repository nor
   inside the framework): the `.dmod` files (Banking's two and Rūpaka's) and their `first-party.yaml` in `modules/`, `distribution/drishti.banking.yaml`, the Drishti Risk JARs in
   `engines/` and the console parts of Banking and Rūpaka in `console-plugins/` (`--console-plugins <folder>` names another). It also writes **`banking.ini`** in the
   settings folder (`--envs`, else `DRISHTI_ENVS`): `drishti.distribution` and the whole lists `drishti.modules.home` and `drishti.engine-lib.path` (the
   framework's folder first, then the application's), all absolute.

> **What the install touches.** The application's own folder and **one file of the settings folder, `banking.ini`**. The framework folder, `base.ini`
> and `secrets.ini` are never written, and the tool refuses an `--app-home` that is the framework folder or inside it. Removing the application is
> deleting its folder and `banking.ini`.

`demo-lake` then builds the demo lake with Banking's data (the framework stopped), which the acceptance figures read. The command `install` prints one more thing to do: tell the console where its plugin folder is, with the setting `plugins.dirs` (an absolute folder,
or one starting with `${drishti.home}`; the environment form is `DRISHTI_CONSOLE__PLUGINS__DIRS`). The settings folder (`DRISHTI_ENVS`) holds `base.ini`
(the install's own: framework folder, data folder, ports; the framework's `config/settings.examples/base.ini` is the example) and, optionally,
`secrets.ini`. Start the application with the framework's tools and its name:

```
export DRISHTI_ENVS=<settings-folder>
python tools/drishti.py --app banking start server      # reads base.ini, banking.ini, secrets.ini; a cluster takes the same files through `--settings $DRISHTI_ENVS/base.ini,$DRISHTI_ENVS/banking.ini start cluster` (with `DRISHTI_CONSOLE__PLUGINS__DIRS` naming `<app folder>/console-plugins`)
```

A missing `base.ini` or `banking.ini`, or `DRISHTI_ENVS` unset, stops the start with a line that names the file and the fix. `banking.ini` names the
distribution file `distribution/drishti.banking.yaml`, which brings the brand, the Risk, Trading and Market lenses and the module list.

## Check the install

`python3 tools/app.py --framework <framework-folder> test` runs the start test: the framework install plus the two `.dmod` files must start
and every module must load. On a running install, **Admin -> Modules** shows `banking` and `trading_systems` on, **Admin -> Engines** the engines on, and
`python tools/drishti.py --app banking doctor --acceptance` (with `DRISHTI_TOKEN_SECRET` set: without it the application's check is skipped, and the output says so) asks the acceptance check the banking module declares
(`modules/banking/tests/banking.acceptance.yaml`) and compares the stack's VaR and expected shortfall with the golden figures of
the same file.

## Settings

Every setting the application brings, with its default and what it does, is generated into [SETTINGS.md](SETTINGS.md) from the engine files
and the distribution files of this repository; the framework's own settings are in the framework's configuration document.

## Moving an existing install

An install that has the banking module inside the one Drishti folder moves to this shape as described in
[UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md).

## The full guides

The step-by-step guide for every operating system is [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md) (the Windows walkthrough is [WINDOWS_DEPLOYMENT_1.1.0.md](WINDOWS_DEPLOYMENT_1.1.0.md)); how QA tests the application is [QA_GUIDE.md](QA_GUIDE.md).
