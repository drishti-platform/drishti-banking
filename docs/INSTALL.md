<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Install Drishti Banking

Drishti Banking is an application on the Drishti framework: two modules (`banking` and `trading-systems`), a console part and the Drishti Risk
engines. It is installed into a framework folder; the framework never names it. Genomics and banking are separate applications: one install
runs one of them.

## What you need

| Need | Detail |
|---|---|
| A framework folder | a built install or checkout of the framework release named in `.mvn/maven.config` (`-Drevision=`): the exec jar `lib/drishti-server-<revision>-exec.jar`, the module SDK (`sdk/settings.xml`) and the stock modules `market-data` and `reference-data` packed in `modules/` |
| Java and Maven | the JDK the framework names, and Maven on the path (or the framework's `mvnw`) |
| Python 3 | to run `tools/app.py`; the packages it needs are checked and the command to install them is printed, never run for you |
| Drishti Risk | the two engine JARs of the pin (`drishti.risk.version` in `pom.xml`), built in a checkout beside this one or given with `--risk-home` |
| A Maven repository folder | `--maven-repo <folder>` (or `DRISHTI_LOCAL_MAVEN_REPO`); the tool never writes the user's default repository |

## Steps

```
python3 tools/app.py --framework <framework-folder> check
python3 tools/app.py --framework <framework-folder> build
python3 tools/app.py --framework <framework-folder> pack
python3 tools/app.py --framework <framework-folder> install
```

1. `check` reports the tools, the framework folder, the exec jar and the revision, and refuses a framework of another revision.
2. `build` compiles both modules against the SDK of the framework.
3. `pack` writes the two `.dmod` files to `target/dmod`, each stamped with the exec jar it will run on, then runs the conformance checks of the
   packages beside the stock ones.
4. `install` places the `.dmod` files in `<framework>/modules`, the Drishti Risk JARs in `<framework>/lib/engines` and the console part in the
   console plugin folder (`--console-plugins <folder>`, else `<this repo>/target/console-plugins`, the application's own folder).

> **What the install touches.** It places **only packaged artefacts** into the framework install's plug-in slots: the `.dmod` files into `modules/`
> and the Drishti Risk engine jars into `lib/engines/` (it replaces any older `drishti-risk-*.jar` there), and it updates `modules/first-party.yaml`.
> Nothing else of the framework install is changed. The console part goes to the application's own folder, `<app folder>/target/console-plugins`
> (`--console-plugins <app folder>/target/console-plugins`, also the default), which the console reads through `plugins.dirs`. In i9f the application gets its
> own folders and never touches the framework install.

The command prints one more thing to do: tell the console where its plugin folder is, with the setting `plugins.dirs` (an absolute folder,
or one starting with `${drishti.home}`; the environment form is `DRISHTI_CONSOLE__PLUGINS__DIRS`). Then start the framework as usual
(`python tools/drishti.py start server` and `start console`, or `start cluster`), and select the application's distribution file,
`distribution/drishti.banking.yaml`, which brings the brand, the Risk, Trading and Market lenses and the module list.

## Check the install

`python3 tools/app.py --framework <framework-folder> test` runs the start test: the framework install plus the two `.dmod` files must start
and every module must load. On a running install, **Admin -> Modules** shows `banking` and `trading-systems` on, **Admin -> Engines** the engines on, and
`python tools/drishti.py doctor --acceptance` asks the acceptance check the banking module declares
(`modules/banking/tests/banking.acceptance.yaml`) and compares the stack's VaR and expected shortfall with the golden figures of
the same file.

## Settings

Every setting the application brings, with its default and what it does, is generated into [SETTINGS.md](SETTINGS.md) from the engine files
and the distribution files of this repository; the framework's own settings are in the framework's configuration document.

## Moving an existing install

An install that has the banking module inside the one Drishti folder moves to this shape as described in
[UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md).

## The full guides

The step-by-step guide for every operating system is [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md); how QA tests the application is [QA_GUIDE.md](QA_GUIDE.md).
