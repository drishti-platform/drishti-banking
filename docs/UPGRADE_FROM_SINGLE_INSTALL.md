<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# From one install to the framework and Drishti Banking

Until this release a Drishti install was one folder with the banking module inside it. From now on the install is two things: the **Drishti
framework** (the kernel, the stock modules, the console) and the **Drishti Banking application** (the banking and trading-systems modules,
the console part, the Drishti Risk engines), which this repository builds and places into the framework folder. This page moves one running
install, its data and its site configuration, from the first shape to the second. Nothing is converted: the data folder, the lakes and the
identity database stay where they are.

The worked example is a three-node cluster (server nodes on ports 18480, 18791 and 18792, console on 17480) started with
`python tools/drishti.py start cluster`, whose node `home: repo` keeps its data in the install folder's `data/`. A single server node follows
the same steps with `start server` and `start console`. `<install>` below is the install folder, `<app>` this repository's checkout.

## What changes and what does not

| Stays as it is | Changes |
|---|---|
| `data/` (lakes, content store, identity database, secrets file), the node folders under `data/stack/` | the install folder's `modules/` holds the framework's stock `.dmod` files plus the application's two, `banking` and `trading-systems` |
| your edits under `config/` (connectors, lenses, settings, the cluster file `deploy/stack/stack.yaml`) | the Drishti Risk engine JARs in `lib/engines` come from the application's pin, not from the framework |
| every URL, port, user and token | the console reads one more plugin folder, named by the setting `plugins.dirs` |
| the figures: VaR 167,372,692 and expected shortfall 210,131,972 on the stack's data | module files a site once edited in place are reported by the start (step 6) |

## 1. Back up

Stop nothing yet; make the copy first so the stop is the only downtime.

```
cd <install>
tar -C <install> -czf <backup-folder>/drishti-before-split.tgz data config deploy/stack lib/engines modules
git -C <install> rev-parse HEAD                      # write the revision down: it is the way back
```

Keep three facts beside the copy: the revision, the content of `lib/engines` (the two `drishti-risk-*.jar` files by name) and, if you
set them, the values of `DRISHTI_*` environment variables in your service files. The secrets file is part of `deploy/stack/` and stays private;
the backup folder takes the same permissions as the install folder. A multi-node cluster needs the copy of every node folder, which `data/stack/`
holds; a node on another machine needs the same copy there.

## 2. Stop the stack

```
python tools/drishti.py stop cluster
python tools/drishti.py status all                   # nothing runs
```

## 3. Upgrade the framework

Check out (or unpack) the framework release that carries the split next to the old folder, never over it, and switch to it, as the
production guide's release switch does (`releases/<version>` and the `current` link). For a checkout install:

```
git -C <install> fetch --tags
git -C <install> checkout <framework-tag>
python tools/drishti.py build jar                    # the server jar into <install>/lib
python tools/drishti.py build sdk --framework        # the module SDK the application is built against
```

The framework no longer holds the banking module, so after this step the folder `modules/` carries the stock modules only. The framework version the
application needs is the line `-Drevision=` of `<app>/.mvn/maven.config`: the application refuses to build against another one. Untracked
folders (`data/`, your `config/` additions) are left where they are by the checkout.

## 4. Install the application

From `<app>`, with the framework folder named once (`--framework <install>`, or the variable `DRISHTI_FRAMEWORK`):

```
python3 tools/app.py check
python3 tools/app.py build
python3 tools/app.py pack
python3 tools/app.py install
python3 tools/app.py install-console --console-plugins <install>/console/plugins
```

| Command | What it does |
|---|---|
| `check` | the tools, the framework folder, the exec jar and the revision |
| `build` | the Java of both modules against the framework SDK |
| `pack` | the two `.dmod` files in `target/dmod`, each stamped with the exec jar it will run on, then the conformance checks |
| `install` | the `.dmod` files into `<install>/modules`, the Drishti Risk engine JARs of the pin into `<install>/lib/engines` (an older `drishti-risk-*.jar` is replaced), and the console part |
| `install-console` | only the console part: `console-plugin/banking` and its Elements library into the plugin folder |

`install-risk-engines` needs the built Drishti Risk of the pin (`drishti.risk.version` in `pom.xml`): a checkout of it beside this one, or
`--risk-home <folder>`. A missing JAR stops the command and names it. Run `pack` again after any change of the framework jar: a `.dmod`
packed against another jar is refused at the start.

## 5. Tell the console where its plugin folder is

`install-console` prints the line to use. The setting is **`plugins.dirs`**: one or more absolute folders (or folders starting with
`${drishti.home}`) that hold `<plugin>/plugin.yaml`, separated by a comma. Give it to the console in its configuration, or by environment
variable. For the cluster file `deploy/stack/stack.yaml`:

```yaml
console:
  settings:
    DRISHTI_CONSOLE__PLUGINS__DIRS: "<install>/console/plugins"
```

A root named here comes before the console's own `plugins/` folder, so the application's plugin wins on a name. A relative folder is refused with
a message that says so.

## 6. Start, and read the upgrade report

```
python tools/drishti.py start cluster
```

At every start the server compares your site's files with the module files it now loads. Where you had edited a module's file in place, the
start writes one line per file to the log (`module resources, upgrade: ...`) and **Admin -> Health** lists the same lines under module
resources. Each line says one of two things:

| The line says | What you do |
|---|---|
| `identical: safe to delete` | the site copy equals the module's file: delete the site copy |
| `different: move to the override folder as <module>/<kind>/<path>` | the file holds your change: put it at that path under the override folder (`drishti.overrides.dir`, an absolute folder), then delete the site copy; until then the module's file is the one read |

Do both on one node, restart it, and the report is empty. A name held by two layers is also reported once as `DRS-1044`; the line names the file read
and the file left unread. The other nodes of the cluster follow the same files, or the same folder on their machine.

## 7. Verify

```
python tools/drishti.py status all                   # the three servers and the console are up, in one cluster
python tools/drishti.py doctor --acceptance          # the acceptance run through the console
```

The acceptance run passes when it prints the two figures of the stack's data, **VaR 99% 167,372,692** and **expected shortfall 97.5% 210,131,972**, the figures
the application's own goldens hold (`modules/banking/tests/banking.acceptance.yaml`). By hand: open the console, enter `VAR BANK` and read the same two numbers; open
**Admin -> Modules** and read `banking` and `trading-systems` on; open **Admin -> Engines** and read the two Drishti Risk engines on.
If a figure differs, do not edit anything: go back (next section), then look at Health's lines for the module and the engine files.

## 8. Roll back

The first shape is restored from the three things written down in step 1; the data is untouched by every step above, so only the program is returned.

```
python tools/drishti.py stop cluster
git -C <install> checkout <revision-written-down>
```

Then remove what the application placed, so that the old install does not read it: `<install>/modules/banking-*.dmod` and
`trading-systems-*.dmod`, the plugin folder `<install>/console/plugins/banking`, the `plugins.dirs` line of step 5, and put back
the two `drishti-risk-*.jar` of the saved `lib/engines`. Start the cluster and run the acceptance check of step 7. If the data folder itself
was touched by something else in the meantime, restore it from the backup: stop the cluster, move `data/` aside, unpack the saved `data` and start.
