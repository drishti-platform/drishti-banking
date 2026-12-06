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
| `data/` (lakes, content store, identity database, secrets file), the node folders under `data/stack/` | the install folder's `modules/` holds the framework's four stock `.dmod` files plus the application's two, `banking` and `trading-systems`; every older package is removed first (step 3) |
| your edits under `config/` and `deploy/stack/` (connectors, lenses, settings, the cluster file `deploy/stack/stack.yaml`): step 3 keeps each one | the Drishti Risk engine JARs in `lib/engines` come from the application's pin, not from the framework |
| every URL, port, user and token | the console reads one more plugin folder, named by the setting `plugins.dirs` |
| the figures: VaR 167,372,692 and expected shortfall 210,131,972 on the stack's data | the framework release deletes the tracked files of the old banking module under `config/` (its engine files, lenses, homes, tables, lake and module switch): the application brings them; a site's edit of one is moved to the override folder (step 6) |

## 1. Back up

Stop nothing yet; make the copy first so the stop is the only downtime. `<backup>` is a folder outside `<install>`, with the install's permissions.

```
cd <install>
tar -C <install> -czf <backup>/drishti-before-split.tgz data config deploy/stack modules lib/engines $(ls lib/*.jar)
git -C <install> rev-parse HEAD > <backup>/old-revision.txt      # the way back
git -C <install> status --porcelain > <backup>/git-status-before.txt
ls lib/engines > <backup>/old-engines.txt
```

The copy holds the old server jar (`lib/*.jar`) and the old packages (`modules/`), which step 8 puts back. Keep beside it the values of the `DRISHTI_*`
environment variables of your service files. The secrets file is part of `deploy/stack/` and stays private. A multi-node cluster needs the copy of every
node folder, which `data/stack/` holds; a node on another machine needs the same copy there.

## 2. Stop the stack

```
python tools/drishti.py stop cluster
python tools/drishti.py status all                   # nothing runs
```

## 3. Upgrade the framework in place

There is one way for an install that is a git checkout (the worked example): switch the checkout to the framework revision. A site that unpacks each
release beside the others (`/opt/drishti/releases/<version>`) instead unpacks the new release next to the old one, copies `data/`, `config/`, `deploy/stack/`
and `lib/engines` into it, then follows steps 3.5 to 3.7 there.

The framework revision is the line `-Drevision=` of `<app>/.mvn/maven.config`; `<framework-revision>` below is its tag (or the commit you were given).

**3.1 Keep every edit of a tracked file.** The release deletes tracked files under `config/` (the banking module's own), and `git checkout` refuses to
switch over a file you changed, or removes an unchanged one without a word. So first write down and copy what the site changed:

```
git -C <install> diff --name-only HEAD > <backup>/edited.txt                    # tracked files the site edited (also in config/ and deploy/)
mkdir -p <backup>/site-edits
git -C <install> ls-files --others --exclude-standard -- config deploy lib/engines >> <backup>/site-added.txt   # files the site added: untouched by the checkout
while read -r f; do mkdir -p "<backup>/site-edits/$(dirname "$f")"; cp -p "<install>/$f" "<backup>/site-edits/$f"; done < <backup>/edited.txt
```

**3.2 List what the release removes, and which of the removed files you edited.**

```
git -C <install> fetch --tags
git -C <install> diff --name-only --diff-filter=D HEAD <framework-revision> | LC_ALL=C sort > <backup>/removed.txt
LC_ALL=C sort <backup>/edited.txt | LC_ALL=C comm -12 - <backup>/removed.txt > <backup>/edited-and-removed.txt      # the edits that belong to the application now
LC_ALL=C sort <backup>/edited.txt | LC_ALL=C comm -23 - <backup>/removed.txt > <backup>/edited-and-kept.txt         # the edits of files the release still has
xargs -a <backup>/edited-and-kept.txt -r git -C <install> diff HEAD -- > <backup>/edited-and-kept.patch   # empty when none
```

`removed.txt` is the list of the files the release deletes (read it: the banking module's engine files, lenses, homes, tables, lake and module switch).

**3.3 Switch.** The edits are safe in `<backup>`, so the tree is made clean and the checkout cannot be refused for them:

```
git -C <install> checkout -- .                                       # the edits are in <backup>/site-edits
git -C <install> checkout <framework-revision>
```

If git still refuses ("untracked working tree files would be overwritten"), a file you added sits at a path the release now tracks: move that file to
`<backup>/site-edits/<same path>` and run the checkout again.

**3.4 Put the edits back.**

```
[ -s <backup>/edited-and-kept.patch ] && git -C <install> apply --3way <backup>/edited-and-kept.patch   # the edits of files the release still has (git reports a conflict in the file)
while read -r f; do mkdir -p "<install>/$(dirname "$f")"; cp -p "<backup>/site-edits/$f" "<install>/$f"; done < <backup>/edited-and-removed.txt
```

An edited file the release removed is restored at its old path as a site file: it is the module's file now (the application brings the original), so the
start reports it and step 6 moves it to the override folder. Untracked folders (`data/`, your `config/` additions) were left where they are by the checkout.

**3.5 Remove every older package and server jar.** `modules/*.dmod` and `modules/first-party.yaml` are untracked (ignored), so the checkout leaves the
old build's packages in place, and a package built for another jar is refused at the start:

```
rm -f <install>/modules/*.dmod <install>/modules/first-party.yaml
rm -f <install>/lib/drishti-server-*-exec.jar                        # one server jar only (the old one is in the backup)
```

**3.6a Have the pinned products in the Maven repository, and the platform engines built.** The framework build is offline: it takes Drishti Tools, Rachana,
Drishti Lake and the engine API from the Maven repository of the user who runs it (`~/.m2/repository`, or the one that user's `settings.xml` names), at the versions
`<install>/pom.xml` pins (`drishti.tools.version`, `drishti.rachana.version`, `drishti.lake.version`, `drishti.engine.version`). An install that moved from an
older release lacks the newer ones: the build stops at once with `Non-resolvable import POM ... com.ash.lake:lake-bom:pom:0.9.4 (absent)`. Install each from its
release tag (the tags are in `<install>/COMPATIBILITY.md`; the pin for this release is Lake **v0.9.4**), in this order, from a checkout of the tag; every command writes the
Maven repository of the user running it:

```
git -C <drishti-lake> checkout v0.9.4 && (cd <drishti-lake>/java && ./mvnw -q install -DskipTests)        # lake-bom, lake-api, ...: 0.9.4
git -C <drishti-tools> checkout <tools tag> && (cd <drishti-tools>/java && ./mvnw -q install -DskipTests)    # only when the pin moved
git -C <drishti-rachana> checkout <rachana tag> && (cd <drishti-rachana>/java && ./mvnw -q install -DskipTests)
git -C <drishti-engine> checkout <engine tag> && (cd <drishti-engine>/java && ./mvnw -q install -DskipTests)
git -C <drishti-engines> checkout <engines tag> && (cd <drishti-engines>/java && ./mvnw -q package -DskipTests)    # the four platform engine JARs: copied, never a dependency
```

Each checkout is a clone of the product's repository at its tag (`https://github.com/drishti-platform/<product>.git`) or the source bundle of the release. `build all`
copies the four platform engine JARs from the built `drishti-engines` checkout that sits **beside `<install>`** (`<install>/../drishti-engines`); a checkout elsewhere
is named with `-Ddrishti.engines.home=<folder>`, and without one the build stops and says where it looked. Check before step 3.6:
`ls ~/.m2/repository/com/ash/lake/lake-bom/0.9.4/lake-bom-0.9.4.pom` (or the same path in the repository the build uses) and `ls <install>/../drishti-engines/java/engine-*/target/*.jar`.

**3.6 Build the framework: the jar, the four stock modules and the SDK.**

```
python tools/drishti.py build all                                    # the server jar into <install>/lib, the stock packages into <install>/modules
python tools/drishti.py build sdk --framework                        # the module SDK the application is built against
ls <install>/modules                                                 # exactly external-data, market-data, news-and-events, reference-data (.dmod) and first-party.yaml
```

**3.6b Put the Lake Python wheel 0.9.4 in place (offline; you install it yourself).** The server runs Lake 0.9.4 (Java); the console and the tools import
Lake's Python, which must be the same release (`lib/lake-wheel.pin`). The wheel is in the release (`<install>/lib/wheels/drishti_lake-0.9.4-py3-none-any.whl`),
or build it as `lib/lake-wheel.pin` says. Nothing is installed for you and nothing is fetched. Install it into the Python environment the console runs in, from
the file, with no index:

```
<console-python> -m pip install --no-index --no-deps --force-reinstall <install>/lib/wheels/drishti_lake-0.9.4-py3-none-any.whl
python3 <install>/tools/lake/lakewheel.py                            # prints the pin and "(ok)" for the wheel
<console-python> -c "import drishti_lake; print(drishti_lake.__version__)"    # 0.9.4
```

(`<console-python>` is the interpreter of the console's environment, for example `<install>/drishti-console/.venv/bin/python`, Windows
`<install>\drishti-console\.venv\Scripts\python.exe`.) An environment that still holds 0.9.3 is stepped over by the wheel in `lib/wheels` when the tools
start, and refused in words when that file is missing; install it anyway so the console and the tools agree.

**3.7 Check the edits again.** `git -C <install> status --porcelain -- config deploy` lists your edits as modified or untracked files: each of the files of
`<backup>/edited.txt` is there. The framework no longer holds the banking module, so `modules/` carries the stock modules only until step 4.

## 4. Install the application

From `<app>`, with the framework folder named once (`--framework <install>`, or the variable `DRISHTI_FRAMEWORK`), the Drishti Risk of the pin named
with `--risk-home <folder>` (a built checkout of `drishti.risk.version` in `pom.xml`; else `DRISHTI_RISK_HOME`; one is required) and the Maven local
repository named with `--maven-repo <folder>` (or `DRISHTI_LOCAL_MAVEN_REPO`; `build` stops without it, and the tool never writes `$DRISHTI_LOCAL_MAVEN_REPO`):

```
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> check
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> build
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> pack
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> install --console-plugins <app>/target/console-plugins
```

| Command | What it does |
|---|---|
| `check` | the tools, the framework folder, the exec jar and the revision |
| `build` | the Java of both modules against the framework SDK |
| `pack` | the two `.dmod` files in `target/dmod`, each stamped with the exec jar it will run on, then the conformance checks |
| `install` | runs `install-risk-engines`, then the two `.dmod` files into `<install>/modules`, then `install-console` |
| `install-risk-engines` | only the two Drishti Risk engine JARs of the pin into `<install>/lib/engines` (an older `drishti-risk-*.jar` is replaced); a missing JAR stops the command and names it |
| `install-console` | only the console part: `console-plugin/banking` and its Elements library into the plugin folder (`--console-plugins <folder>`, default `<app>/target/console-plugins`) |

> **What the install touches.** It places **only packaged artefacts** into the framework install's plug-in slots: the `.dmod` files into `modules/`
> and the Drishti Risk engine jars into `lib/engines/` (it replaces any older `drishti-risk-*.jar` there), and it updates `modules/first-party.yaml`.
> Nothing else of the framework install is changed. The console part goes to the application's own folder, `<app folder>/target/console-plugins`
> (`--console-plugins <app folder>/target/console-plugins`, also the default), which the console reads through `plugins.dirs`. In i9f the application gets its
> own folders and never touches the framework install.

Run `pack` again after any change of the framework jar: a `.dmod` packed against another jar is refused at the start. After `install`,
`ls <install>/modules` lists the four stock packages and `banking-*.dmod` and `trading-systems-*.dmod`.

## 5. Tell the console where its plugin folder is

`install-console` prints the line to use. The setting is **`plugins.dirs`**: one or more absolute folders (or folders starting with
`${drishti.home}`) that hold `<plugin>/plugin.yaml`, separated by a comma. Give it to the console in its configuration, or by environment
variable. For the cluster file `deploy/stack/stack.yaml`:

```yaml
console:
  settings:
    DRISHTI_CONSOLE__PLUGINS__DIRS: "<app>/target/console-plugins"
```

A root named here comes before the console's own `plugins/` folder, so the application's plugin wins on a name. A relative folder is refused with
a message that says so.

## 6. Start, and read the upgrade report

```
python tools/drishti.py start cluster
```

At every start the server compares your site's files with the module files it now loads. Where you had edited a module's file in place (every file of
`<backup>/edited-and-removed.txt` is one), the start writes one line per file to the log (`module resources, upgrade: ...`) and **Admin -> Health** lists
the same lines under module resources. Each line says one of two things:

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
ls <install>/modules                                 # four stock packages, banking and trading-systems: no other .dmod
```

The banking module declares the acceptance check (`modules/banking/tests/banking.acceptance.yaml`), so the run asks the module's own question and
passes when it prints the two figures of the stack's data, **VaR 99% 167,372,692** and **expected shortfall 97.5% 210,131,972**, the figures the
application's own goldens hold (the same file). By hand: open the console, enter `VAR BANK` and read the same two numbers; open
**Admin -> Modules** and read exactly `external-data`, `market-data`, `news-and-events`, `reference-data`, `banking` and `trading-systems`, all on; open
**Admin -> Engines** and read the two Drishti Risk engines on. A site edit of step 3 is still in place (for example an edited engine file) or reported by step 6.
If a figure differs, do not edit anything: go back (next section), then look at Health's lines for the module and the engine files.

## 8. Roll back

The first shape is restored from the backup of step 1. The data is untouched by every step above, so only the program is returned: the revision, the old
server jar, the old packages, the old engines and your edits.

```
python tools/drishti.py stop cluster
git -C <install> checkout -f $(cat <backup>/old-revision.txt)          # -f: the files of the release and the restored site copies give way
rm -rf <install>/modules <app>/target/console-plugins/banking <install>/lib/drishti-server-*-exec.jar <install>/lib/engines
tar -C <install> -xzf <backup>/drishti-before-split.tgz modules lib     # the old packages, the old server jar, the old engines
cp -a <backup>/site-edits/. <install>/                                   # your edits of tracked files, at their old paths
```

Remove the `plugins.dirs` line of step 5 from the cluster file (the tar of step 1 holds the old `deploy/stack`; restore it with
`tar -C <install> -xzf <backup>/drishti-before-split.tgz deploy/stack` when you changed it). If the backup holds no `lib/*.jar`, build the old jar at the
old revision instead: `python tools/drishti.py build all`. Start the cluster and run the checks of step 7 with the old install's expectations (the two
figures, the old module list). If the data folder itself was touched by something else in the meantime, restore it from the backup: stop the cluster, move
`data/` aside, unpack the saved `data` and start.
