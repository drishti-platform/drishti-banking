<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# From one install to the framework and Drishti Banking

Until this release a Drishti install was one folder with the banking module inside it. From now on the install is two things: the **Drishti
framework** (the kernel, the stock modules, the console) and the **Drishti Banking application** (the banking and trading_systems modules,
the console part, the Drishti Risk engines, and **Rūpaka** (the `rupaka` module, which Banking requires: BI left the framework), which this repository builds and places into the framework folder. This page moves one running
install, its data and its site configuration, from the first shape to the second. Nothing is converted: the data folder, the lakes and the
identity database stay where they are.

The worked example is a three-node cluster (server nodes on ports 18480, 18791 and 18792, console on 17480) started with
`python tools/drishti.py start cluster --cluster <cluster file>` (step 6), whose node `home: repo` keeps its data in the install folder's `data/`. A single server node follows
the same steps with `start server` and `start console`. `<install>` below is the install folder, `<app>` this repository's checkout.

**The interpreter.** Every `python tools/drishti.py ...` below runs with the Python of the console's environment (`<console-python>`, step 3.6b: for example
`<install>/drishti-console/.venv/bin/python`). That environment holds the console's libraries (fastapi, uvicorn, Lake's Python); the system `python3` has none of them,
and `build all`, `start cluster` and `doctor` stop in words when run with it. Name it once for every command: `export DRISHTI_PYTHON=<console-python>`.
`tools/app.py` (step 4) needs no library and runs with any `python3`.

`<lake-version>` below is the `drishti.lake.version` of the framework's `pom.xml` (the Lake release the framework pins).

## What changes and what does not

| Stays as it is | Changes |
|---|---|
| `data/` (lakes, content store, identity database, secrets file), the node folders under `data/stack/` | the install folder's `modules/` holds the framework's four stock `.dmod` files plus the application's two, `banking` and `trading_systems`; every older package is removed first (step 3) |
| your edits under `config/` and `deploy/stack/` (connectors, lenses, settings, the cluster file `deploy/stack/stack.yaml`): step 3 keeps each one | the Drishti Risk engine JARs in `lib/engines` come from the application's pin, not from the framework |
| every URL, port, user and token | the console reads one more plugin folder, named by the setting `plugins.dirs` |
| the figures: VaR 167,372,692 and expected shortfall 210,131,972 on the stack's data | the framework release deletes the tracked files of the old banking module under `config/` (its engine files, lenses, homes, tables, lake and module switch): the application brings them; a site's edit of one is moved to the override folder (step 6) |

**Genomics moves out.** If the install also runs the Genomics module (a `modules/genomics-*.dmod`, as the worked example's does), the upgrade removes it from this install:
step 3.5 deletes every older package and the framework no longer carries it. Genomics runs as its **own separate install** (`drishti-genomics`, its own
ports: server 19480, console 19470), set up with the Genomics deployment guide (`docs/DEPLOYMENT_GUIDE.md` of the `drishti-genomics` repository); its data is not converted
here. After this upgrade `/public/about` lists seven modules (Rūpaka among them); before it, seven (Genomics among them) (the roll-back brings Genomics back).

**Anything else on the console's Python environment.** An application that shares that environment (the GenUI sample on port 8765 is one) must be stopped before
step 3.6b installs the wheel into it and started again after it; check it answers (its port) before step 4.

## 0. Pre-flight: nothing is stopped yet

Downtime begins at step 2. Before it, check that the build of step 3 can finish. Each line below must print a file, or no `MISSING`; fix what is missing first (steps
3.6a and 3.6b say how), then go on.

```
git -C <install> fetch --tags
for p in lake:lake-bom:drishti.lake.version rachana:rachana-api:drishti.rachana.version engine:engine-api:drishti.engine.version tools:tools-bom:drishti.tools.version; do
  IFS=: read -r g a k <<<"$p"; v=$(git -C <install> show <framework-revision>:pom.xml | sed -n "s|.*<$k>\(.*\)</$k>.*|\1|p" | head -1)
  ls $DRISHTI_LOCAL_MAVEN_REPO/com/ash/drishtiplatform/$g/$a/$v/$a-$v.pom || echo "MISSING $g/$a $v"       # each pinned product of the new revision, in the Maven repository
done
ls <drishti-platform-engines>/java/engine-*/target/*.jar                                              # the four platform engine jars, built
ls <wheel-folder>/drishti_lake-<lake-version>-py3-none-any.whl                                        # the pinned Lake wheel, built or taken from the release (3.6b)
<console-python> -c "import fastapi, uvicorn, drishti_lake"                                  # the console's libraries (drishti_lake may still be an older version here)
ls <risk-folder>/java/risk-engine-*/target/drishti-risk-*.jar                                # the Drishti Risk engines of the pin (step 4)
```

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

**3.5 Remove every older package and server jar.** `modules/*.dmod` and the `first-party.yaml` beside them are untracked (ignored), so the checkout leaves the
old build's packages in place, and a package built for another jar is refused at the start:

```
rm -f <install>/modules/*.dmod <install>/modules/first-party.yaml
rm -f <install>/lib/drishti-server-*-exec.jar                        # one server jar only (the old one is in the backup)
```

**3.6a Have the pinned products in the Maven repository, and the platform engines built.** The framework build is offline: it takes Drishti Tools, Rachana,
Drishti Lake, the extension API and Drishti AI from the Maven local repository the build uses (`$DRISHTI_LOCAL_MAVEN_REPO`; without it, the one the running user's `settings.xml` names), at the versions
`<install>/pom.xml` pins (`drishti.tools.version`, `drishti.rachana.version`, `drishti.lake.version`, `drishti.api.version`, `drishti.ai.version`). An install that moved from an
older release lacks the newer ones: the build stops at once with `Non-resolvable import POM ... com.ash.drishtiplatform.lake:lake-bom:pom:<lake-version> (absent)`. Install each from its
release tag (the tags are in `<install>/COMPATIBILITY.md`; the pin for this release is the Lake tag of `drishti.lake.version` in the framework's `pom.xml`), in this order, from a checkout of the tag; every command writes the
Maven repository of the user running it:

```
git -C <drishti-lake> checkout v<lake-version> && (cd <drishti-lake>/java && ./mvnw -q install -DskipTests)        # lake-bom, lake-api, ...: <lake-version>
git -C <drishti-tools> checkout <tools tag> && (cd <drishti-tools>/java && ./mvnw -q install -DskipTests)    # a tag in COMPATIBILITY.md
git -C <drishti-rachana> checkout <rachana tag> && (cd <drishti-rachana>/java && ./mvnw -q install -DskipTests)
git -C <drishti-api> checkout <api tag> && (cd <drishti-api>/java && ./mvnw -q install -DskipTests)           # the extension API (it replaced drishti-engine)
git -C <drishti-ai> checkout <ai tag> && (cd <drishti-ai>/java && ./mvnw -q install -DskipTests)
git -C <drishti-platform-engines> checkout <engines tag> && (cd <drishti-platform-engines>/java && ./mvnw -q package -DskipTests)    # the four platform engine JARs: copied, never a dependency
```

Each checkout is a clone of the product's repository at its tag (`https://github.com/drishti-platform/<product>.git`) or the source bundle of the release. `build all`
copies the four platform engine JARs from the built `drishti-platform-engines` checkout that sits **beside `<install>`** (the sibling folder of `<install>`, `<drishti-platform-engines>`); a checkout elsewhere
is named with `-Ddrishti.engines.home=<folder>`, and without one the build stops and says where it looked. The checks of step 0 prove each one (Lake, Rachana, the engine API, Tools in the repository; the engine jars built). A repository that holds only older products
fails there, not in the middle of the build.

`build all` is told another engines folder through Maven's own argument variable, in the same shell (a value without spaces):
`export MAVEN_ARGS=-Ddrishti.engines.home=<drishti-platform-engines>`. It is not needed when `<drishti-platform-engines>` is the sibling of `<install>`.

**3.6b Put the Lake Python wheel <lake-version> in place (offline; you install it yourself), before the build.** The server runs the pinned Lake (Java); the console, the tools and
`build all` import Lake's Python, which must be the same release (`lib/lake-wheel.pin`): `build all` stops with `drishti_lake is not installed in this Python` otherwise.
`<install>/lib/wheels` is not tracked by git, so a checkout does not bring the wheel: take `drishti_lake-<lake-version>-py3-none-any.whl` from the release bundle into
`<install>/lib/wheels`, or build it from the tag the pin names (needs `uv`), then check it. Nothing is fetched for you and nothing is installed for you:

```
git clone --branch v<lake-version> https://github.com/drishti-platform/drishti-lake.git <drishti-lake-tag>      # or the release's source bundle
uv build --wheel <drishti-lake-tag>/python --out-dir <install>/lib/wheels
python3 <install>/tools/lake/lakewheel.py                            # prints the pin and "(ok)": the wheel is the pinned file (sha256)
<console-python> -m pip install --no-index --no-deps --force-reinstall <install>/lib/wheels/drishti_lake-<lake-version>-py3-none-any.whl
<console-python> -c "import drishti_lake; print(drishti_lake.__version__)"    # <lake-version>
```

(`<console-python>` is the interpreter of the console's environment, for example `<install>/drishti-console/.venv/bin/python`, Windows
`<install>\drishti-console\.venv\Scripts\python.exe`.) Stop anything else that runs on that environment first and start it again after (see the top of this page).
An environment that still holds an older Lake wheel is stepped over by the wheel in `lib/wheels` when the tools start, and refused in words when that file is missing; install it
anyway so the console and the tools agree.

**3.6c Build the framework: the jar, the four stock modules and the SDK.**

```
python tools/drishti.py build all                                    # the server jar into <install>/lib, the stock packages into <install>/modules
python tools/drishti.py build sdk --framework                        # the module SDK the application is built against
ls <install>/modules                                                 # exactly external_data, market_data, news_and_events, reference_data (.dmod) and first-party.yaml
```

**3.7 Check the edits again.** `git -C <install> status --porcelain -- config deploy` lists your edits as modified or untracked files: each of the files of
`<backup>/edited.txt` is there. The framework no longer holds the banking module, so `modules/` carries the stock modules only until step 4.

## 4. Install the application

From `<app>`, with the framework folder named once (`--framework <install>`, or the variable `DRISHTI_FRAMEWORK`), the Drishti Risk of the pin named
with `--risk-home <folder>` (a built checkout of `drishti.risk.version` in `pom.xml`; else `DRISHTI_RISK_HOME`; one is required), the **packed Rūpaka** named with `DRISHTI_RUPAKA_HOME` (a Rūpaka checkout in which `python3 tools/app.py build` and `pack` have run: `pack` and `install` read its `target/dmod/rupaka-*.dmod`, and stop naming the variable without it) and the Maven local
repository named with `--maven-repo <folder>` (or `DRISHTI_LOCAL_MAVEN_REPO`; `build` stops without it, and the tool never writes `$DRISHTI_LOCAL_MAVEN_REPO`):

```
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> check
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> build
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> pack
python3 tools/app.py --framework <install> --risk-home <risk-folder> --maven-repo <maven-repo> --app-home <app-home> --envs <settings-folder> install
```

`<app-home>` is the application's own folder (an absolute folder of your choice; not `<app>` and not inside `<install>`), `<settings-folder>` the folder
`DRISHTI_ENVS` names. It holds `base.ini`: copy the example `<install>/config/settings.examples/base.ini` and fill the folders in (or copy the folder lines of
your `dev.ini` into it).

| Command | What it does |
|---|---|
| `check` | the tools, the framework folder, the exec jar and the revision |
| `build` | the Java of both modules against the framework SDK |
| `pack` | the two `.dmod` files in `target/dmod`, each stamped with the exec jar it will run on, then the conformance checks |
| `install` | into `<app-home>`: the two `.dmod` files, the `rupaka` package and `first-party.yaml` (`modules/`), `distribution/`, `install-risk-engines`, `install-console`; then `<settings-folder>/banking.ini` |
| `install-risk-engines` | only the two Drishti Risk engine JARs of the pin into `<app-home>/engines` (an older `drishti-risk-*.jar` is replaced); a missing JAR stops the command and names it |
| `install-console` | only the console part: `console-plugin/banking` and its Elements library into the plugin folder (`--console-plugins <folder>`, default `<app-home>/console-plugins`) |

> **What the install touches.** It writes **only the application's own folder** (`<app-home>`: `modules/`, `distribution/`, `engines/`, `console-plugins/`)
> and **one file of the settings folder, `banking.ini`**. The framework install (`<install>`), `base.ini` and `secrets.ini` are never written, and the
> tool refuses an `--app-home` that is the framework folder or inside it. `banking.ini` names the whole folder lists (`drishti.modules.home` =
> `<install>/modules,<app-home>/modules`, `drishti.engine-lib.path` = `<install>/lib/engines,<app-home>/engines`) and `drishti.distribution`. The old
> packages in `<install>/modules` are removed once (step 3.5); nothing of the application is placed there again.

Run `pack` again after any change of the framework jar: a `.dmod` packed against another jar is refused at the start. After `install`,
`ls <install>/modules` lists the stock packages only and `ls <app-home>/modules` lists `banking-*.dmod`, `trading_systems-*.dmod` and `rupaka-*.dmod`.

## 5. Tell the console where its plugin folder is

`install-console` prints the line to use. The setting is **`plugins.dirs`**: one or more absolute folders (or folders starting with
`${drishti.home}`) that hold `<plugin>/plugin.yaml`, separated by a comma. Give it to the console in its configuration, or by environment
variable. For the cluster file `deploy/stack/stack.yaml`:

```yaml
console:
  settings:
    DRISHTI_CONSOLE__PLUGINS__DIRS: "<app-home>/console-plugins"
```

A root named here comes before the console's own `plugins/` folder, so the application's plugin wins on a name. A relative folder is refused with
a message that says so.

## 6. Start, and read the upgrade report

```
export DRISHTI_ENVS=<settings-folder>
python tools/drishti.py --app banking start server      # one server: reads base.ini, banking.ini, secrets.ini
# the cluster: the layered settings files and Banking's own cluster file (its lakes and each node's lake, packs and off list), copied from <app>/deploy/stack/ into <settings-folder>/stack/
python tools/drishti.py --settings <settings>/base.ini,<settings>/banking.ini start cluster --cluster <settings>/stack/banking-stack.yaml     # here <settings-folder> is <settings>
```

A `~` is not expanded inside `--settings`: give a full path (Windows `$env:USERPROFILE\drishti-envs`), or let the shell expand `$HOME` for you. The shipped framework cluster file `deploy/stack/stack.yaml` is stock-only (no lakes), so a Banking cluster started with it
has nodes that point at a lake that does not exist; the deployment guide's [section 6](DEPLOYMENT_GUIDE.md#6-start-and-stop-with-the-framework) has the details.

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
ls <app-home>/modules                                # banking and trading_systems; <install>/modules holds the stock packages only
```

The banking module declares the acceptance check (`modules/banking/tests/banking.acceptance.yaml`), so the run asks the module's own question and
passes when it prints the two figures of the stack's data, **VaR 99% 167,372,692** and **expected shortfall 97.5% 210,131,972**, the figures the
application's own goldens hold (the same file). By hand: open the console, enter `VAR BANK` and read the same two numbers; open
**Admin -> Modules** and read exactly `external_data`, `market_data`, `news_and_events`, `reference_data`, `banking`, `trading_systems` and `rupaka`, all on (`/public/about` names the same seven; Genomics is no longer among them: it runs as its own install); open
**Admin -> Engines** and read the two Drishti Risk engines on. A site edit of step 3 is still in place (for example an edited engine file) or reported by step 6.
If a figure differs, do not edit anything: go back (next section), then look at Health's lines for the module and the engine files.

## 8. Roll back

The roll-back restores the old module list too: after it `/public/about` names the old modules (seven in the worked example, with `genomics`), and the old figures.

The first shape is restored from the backup of step 1. The data is untouched by every step above, so only the program is returned: the revision, the old
server jar, the old packages, the old engines and your edits.

```
python tools/drishti.py stop cluster
git -C <install> checkout -f $(cat <backup>/old-revision.txt)          # -f: the files of the release and the restored site copies give way
rm -rf <install>/modules <app-home> <settings-folder>/banking.ini <install>/lib/drishti-server-*-exec.jar <install>/lib/engines
tar -C <install> -xzf <backup>/drishti-before-split.tgz modules lib     # the old packages, the old server jar, the old engines
cp -a <backup>/site-edits/. <install>/                                   # your edits of tracked files, at their old paths
```

Remove the `plugins.dirs` line of step 5 from the cluster file (the tar of step 1 holds the old `deploy/stack`; restore it with
`tar -C <install> -xzf <backup>/drishti-before-split.tgz deploy/stack` when you changed it). If the backup holds no `lib/*.jar`, build the old jar at the
old revision instead: `python tools/drishti.py build all`. Start the cluster and run the checks of step 7 with the old install's expectations (the two
figures, the old module list). If the data folder itself was touched by something else in the meantime, restore it from the backup: stop the cluster, move
`data/` aside, unpack the saved `data` and start.
