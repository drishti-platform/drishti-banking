<!-- Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved. -->
# Drishti Banking: Windows deployment walkthrough

One path, numbered, copy-pasteable PowerShell, from a built Drishti framework to Banking and the Rūpaka it requires, running on one node and on a cluster, with the acceptance figures and a short QA list. **No `.exe` is placed
on the machine**: Java (the Temurin ZIP), Python (`py`) and Maven (its ZIP, unpacked) only; every command is `py -3.13 tools\app.py ...` or `py -3.13 tools\drishti.py ...`. The reference is the [deployment guide](DEPLOYMENT_GUIDE.md); the tests are in the [QA guide](QA_GUIDE.md).

**It starts where the framework walkthrough ends.** Do the steps 1 to 8 of [WINDOWS_DEPLOYMENT.md](https://github.com/drishti-platform/drishti/blob/main/docs/WINDOWS_DEPLOYMENT.md) first (Java, Python, the release, the build, the libraries, `setup`) and its step 4a (the module SDK):
they are not repeated here. Banking needs the framework revision named in this repository's `.mvn\maven.config` (`check` refuses any other), the Rūpaka release of the same row of [COMPATIBILITY.md](https://github.com/drishti-platform/drishti-platform/blob/main/COMPATIBILITY.md)
([its walkthrough](https://github.com/drishti-platform/drishti-rupaka/blob/main/docs/WINDOWS_DEPLOYMENT.md) is the same steps for Rūpaka alone) and Drishti Risk at the tag that row names.

**Tags.** A release is the tag of each repository that the COMPATIBILITY.md row names (Banking, Rūpaka, Risk). Before a release is tagged, the same steps work on the `develop` branch of each repository.

Folders: the platform `C:\drishti-platform` (the framework `C:\drishti-platform\drishti`), Banking `C:\drishti-platform\drishti-banking`, Rūpaka `C:\drishti-platform\drishti-rupaka`, Risk `C:\drishti-platform\drishti-risk`, Banking's own folder `C:\drishti-apps\banking`,
the settings folder `$env:USERPROFILE\drishti-envs`. One PowerShell window for the whole walkthrough.

## 1. The window: Java, Maven, the folders

```powershell
$env:JAVA_HOME = "C:\jdk-25"
$env:DRISHTI_JAVA_HOME = "C:\jdk-25"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$m = (Get-ChildItem "$env:USERPROFILE\.m2\wrapper\dists" -Recurse -Filter mvn.cmd | Select-Object -First 1).DirectoryName
$env:Path = "$m;$env:Path"
mvn -version
```

*You should see* `Apache Maven 3.9…` on Java 25. (`$m` is the Maven that the framework's build fetched through its wrapper; without it, unpack Maven's ZIP anywhere and put its `bin` folder on the path in the same way.)

```powershell
$env:DRISHTI_FRAMEWORK = "C:\drishti-platform\drishti"
$env:DRISHTI_LOCAL_MAVEN_REPO = "$env:USERPROFILE\.m2\repository"
$env:DRISHTI_RISK_HOME = "C:\drishti-platform\drishti-risk"
$env:DRISHTI_RUPAKA_HOME = "C:\drishti-platform\drishti-rupaka"
$env:DRISHTI_APP_HOME = "C:\drishti-apps\banking"
$env:DRISHTI_ENVS = "$env:USERPROFILE\drishti-envs"
```

## 2. Get the three sources

**From a release**, on the release page of the index repository: `drishti-banking-<version>-source.zip` (the framework, Banking at its tag and Drishti Risk at its tag, with checksums) and
`drishti-rupaka-<version>-source.zip` (Rūpaka at its tag). Check the hashes against the checksum lists, unpack each into a temporary folder and move the repository folders you need next to `drishti`:

```powershell
Get-FileHash -Algorithm SHA256 "$env:USERPROFILE\Downloads\drishti-banking-<version>-source.zip", "$env:USERPROFILE\Downloads\drishti-rupaka-<version>-source.zip" | Format-Table Hash, Path
Expand-Archive "$env:USERPROFILE\Downloads\drishti-banking-<version>-source.zip" -DestinationPath C:\drishti-unpack-banking
Expand-Archive "$env:USERPROFILE\Downloads\drishti-rupaka-<version>-source.zip" -DestinationPath C:\drishti-unpack-rupaka
Move-Item C:\drishti-unpack-banking\drishti-banking C:\drishti-platform\drishti-banking
Move-Item C:\drishti-unpack-banking\drishti-risk C:\drishti-platform\drishti-risk
Move-Item C:\drishti-unpack-rupaka\drishti-rupaka C:\drishti-platform\drishti-rupaka
dir C:\drishti-platform
```

*You should see* `drishti-banking`, `drishti-risk` and `drishti-rupaka` beside `drishti`. (If an application bundle was unpacked with one top folder, move the three folders out of it.) The framework folders inside the application bundles are the ones you already built: leave them.
Before the tags exist, take the source zip of the `develop` branch of each of the three repositories (the repository page, *Code, Download ZIP*) and rename each folder as above.

## 3. Build Drishti Risk

Risk's two engine JARs are Banking's pin (`drishti.risk.version` of `drishti-banking\pom.xml`). One Maven run, with the wrapper:

```powershell
cd C:\drishti-platform\drishti-risk\java
.\mvnw.cmd -B package -DskipTests -Dspotless.check.skip=true
dir C:\drishti-platform\drishti-risk\java\risk-engine-market\target\drishti-risk-market-*.jar
dir C:\drishti-platform\drishti-risk\java\risk-engine-ccr\target\drishti-risk-ccr-*.jar
```

*You should see* `BUILD SUCCESS` and the two JARs. Behind a company proxy that re-signs HTTPS add `-Djavax.net.ssl.trustStoreType=Windows-ROOT` (framework walkthrough, step 2).

## 4. Build and pack Rūpaka (once)

Banking's conformance checks and its install read Rūpaka's package, so Rūpaka comes first. Its own steps are in [its walkthrough](https://github.com/drishti-platform/drishti-rupaka/blob/main/docs/WINDOWS_DEPLOYMENT.md); the commands are:

```powershell
cd C:\drishti-platform\drishti-rupaka
py -3.13 tools\app.py check
py -3.13 tools\app.py build
py -3.13 tools\app.py pack
```

*You should see* `all <n> conformance checks passed`, `[app] packed: rupaka-<version>.dmod` and `[app] verified: the conformance checks passed`, and `C:\drishti-platform\drishti-rupaka\target\dmod\rupaka-<version>.dmod`.

## 5. Build and pack Banking

```powershell
cd C:\drishti-platform\drishti-banking
py -3.13 tools\app.py check
py -3.13 tools\app.py build
py -3.13 tools\app.py pack
```

*You should see* `[app] framework …; revision …; Risk engines <version>` (no `FAIL`: a revision other than the pin is refused with both names), `BUILD SUCCESS` for both modules, `all <n> conformance checks passed` for each package and
`[app] packed: banking-<version>.dmod, trading_systems-<version>.dmod`, `[app] verified: the conformance checks passed`. If `pack` says banking requires the rupaka module, step 4 or `DRISHTI_RUPAKA_HOME` is missing.

## 6. The settings folder, then install

`install` writes `banking.ini` beside a `base.ini` naming the framework's folders; `setup` already made the content as `dev.ini`:

```powershell
Copy-Item "$env:USERPROFILE\drishti-envs\dev.ini" "$env:USERPROFILE\drishti-envs\base.ini"
py -3.13 tools\app.py install
dir C:\drishti-apps\banking\modules, C:\drishti-apps\banking\console-plugins
```

*You should see* `3 package(s) …: banking-<version>.dmod, rupaka-<version>.dmod, trading_systems-<version>.dmod`, the two Risk JARs placed in `engines`, the console parts of `banking` and `rupaka` in `console-plugins` and `settings written: …\banking.ini`. Only
`C:\drishti-apps\banking` and `banking.ini` are written; the framework folder, `base.ini` and `secrets.ini` never are. Stop the framework first when it runs (Windows locks the files it uses).

## 7. The demo lake with Banking's data

The framework's own test data does not hold the banking datasets; this command makes `C:\drishti-apps\banking\testdata` (junctions to the framework's test data and Banking's `testdata`, which need no privilege) and runs the framework's
`lake demo` over it. A few minutes; the framework stopped:

```powershell
py -3.13 tools\app.py demo-lake
```

*You should see* `lake writer: java (asked for)`, a line per table (trades of six systems, market risk, counterparty risk) and `Demo lake ready: …`.

## 8. Start one node, and the acceptance figures

```powershell
cd C:\drishti-platform\drishti
$env:DRISHTI_CONSOLE__PLUGINS__DIRS = "C:\drishti-apps\banking\console-plugins"
py -3.13 tools\drishti.py --app banking start all --demo
py -3.13 tools\drishti.py --app banking status
$env:DRISHTI_TOKEN_SECRET = "drishti-dev-only-token-secret-change-me-0123456789"
py -3.13 tools\drishti.py --app banking doctor --acceptance
```

*You should see* `server: up on http://<host>:18480`, `console: up on http://<host>:17480`, both `running … UP`, and

```text
PASS  Drishti acceptance: VAR BANK VaR 99% 167,372,692 and VAR BANK ES 97.5% 210,131,972 and about product Drishti Banking …
```

with exit code 0. `--demo` runs on the development token secret, which the second line names for `doctor`; without that line the output is `PASS (kernel only; application check skipped)`, which is **not** a Banking pass. The server and console take 1 to 3 minutes to start on a first run.

## 9. The QA list

Open `http://<host>:17480` (the machine's real address, `ipconfig`), sign in as `drishti-dev-admin` / `drishti-dev-admin123`.

| ☐ | Check | You should see |
|---|---|---|
| ☐ | the acceptance line of step 8 | VaR 99% **167,372,692** and ES 97.5% **210,131,972**, exactly |
| ☐ | the command bar: `VAR BANK` | the same two numbers on the page |
| ☐ | the command bar: `TRD` (the trade lookup), then open one trade | a trade page with its source system's fields (Endur, Calypso, Murex, WSS, SwapOne or ICI), no error banner |
| ☐ | **Admin → Modules** | `banking`, `trading_systems` and `rupaka` on beside `market_data`, `reference_data`, `external_data`, `news_and_events` |
| ☐ | **Admin → Engines** | the two Risk engines on |
| ☐ | **BI → Catalogue** (`/bi/catalogue`) | Rūpaka's catalogue opens and lists Banking's published boards; open one: it draws with numbers |
| ☐ | **BI → Report designer** (`/bi/designer`) | the designer opens; a model from the data panel gives a table |
| ☐ | the lenses Risk, Trading, Market; the theme | each switches; pages show data |
| ☐ | module-off: `C:\drishti-platform\drishti\config\modules\rupaka.yaml` with `enabled: false`, `stop all`, start again, open `/bi/catalogue` | `404 DRS-1025` in words (the module is off), while `VAR BANK` still answers; set `enabled: true`, restart |
| ☐ | **Admin → Health** | green, no `module resources, upgrade` line |

The full lists: [QA guide, section 5](QA_GUIDE.md#5-what-green-looks-like).

## 10. The cluster (three servers and the console)

Stop the single node first (`py -3.13 tools\drishti.py --app banking stop all`): the cluster uses the same ports 18480 and 17480. A cluster takes Banking through **layered settings files** and **Banking's own cluster file**, `deploy\stack\banking-stack.yaml`, in which
every member reads the demo lake of step 7. The framework's shipped `stack.yaml` has no lake for the members, so Banking's connectors on them would be DOWN: do not use it for Banking. Copy Banking's `stack` folder into the settings folder once:

```powershell
Copy-Item -Recurse C:\drishti-platform\drishti-banking\deploy\stack "$env:USERPROFILE\drishti-envs\stack"
$B = "$env:USERPROFILE\drishti-envs"
cd C:\drishti-platform\drishti
$env:DRISHTI_CONSOLE__PLUGINS__DIRS = "C:\drishti-apps\banking\console-plugins"
py -3.13 tools\drishti.py --settings "$B\base.ini,$B\banking.ini" start cluster --cluster "$B\stack\banking-stack.yaml"
py -3.13 tools\drishti.py --settings "$B\base.ini,$B\banking.ini" status --cluster "$B\stack\banking-stack.yaml"
```

A tilde is **not** expanded inside `--settings`: `$B` is the full path. *You should see* `drishti-main`, `drishti-b` and `drishti-c` each `up` on 18480, 18791, 18792, the console on 17480, and `members as drishti-main sees them:` all three `alive`.
The first start made the cluster's secrets in `$B\stack\secrets.env`; the acceptance check needs them in this window:

```powershell
Get-Content "$B\stack\secrets.env" | ForEach-Object { $k, $v = $_ -split '=', 2; if ($k -and $v) { Set-Item "env:$k" $v } }
py -3.13 tools\drishti.py --settings "$B\base.ini,$B\banking.ini" doctor --acceptance
```

*You should see* the same `PASS …167,372,692 … 210,131,972` line. Stop: `py -3.13 tools\drishti.py --settings "$B\base.ini,$B\banking.ini" stop cluster --cluster "$B\stack\banking-stack.yaml"`.

## 11. Stop, upgrade, roll back

```powershell
py -3.13 tools\drishti.py --app banking stop all          # the single node (the cluster: step 10's stop line)
```

**Upgrade** to a new Banking release: stop; replace the three repository folders with the new release; steps 3 to 7 again (`install` rewrites `banking.ini` whole; the data folder is never touched); start; step 8. **Roll back:** stop; keep
`C:\drishti-apps\banking` as `C:\drishti-apps\banking.previous` before an upgrade and put it back; start. **Remove Banking:** stop; delete `C:\drishti-apps\banking` and `$env:USERPROFILE\drishti-envs\banking.ini`; start the framework without `--app banking`.
Moving an older single install to this shape: [UPGRADE_FROM_SINGLE_INSTALL.md](UPGRADE_FROM_SINGLE_INSTALL.md).

## 12. When something stops

| You see | Why, and the fix |
|---|---|
| `no mvn on the PATH` | step 1 in this window |
| `check` names two revisions | the framework folder is another build than `.mvn\maven.config`: use the framework of the same release |
| `pack` or `install` names `DRISHTI_RUPAKA_HOME` / says banking requires the rupaka module | step 4, and the variable of step 1 |
| `rupaka >=<version> is not available` | the Rūpaka package is older than the range `requires:` of `modules\banking\module.yaml` names: rebuild it (step 4) |
| `install` refuses `--app-home` | it must be absolute and neither this repository, nor the framework folder, nor inside either |
| the server refuses a `.dmod` (stamped for another build) | the framework was rebuilt: steps 4, 5 and 6 again |
| `[FAIL] VAR BANK … the engine market-risk has no rows` | the lake has no Banking data: step 7 with the framework stopped, then start |
| `PASS (kernel only; application check skipped)` | `DRISHTI_TOKEN_SECRET` is not set in this window (step 8, or step 10's secrets line) |
| `/bi/catalogue` is a 404 with the module on | Rūpaka's console part is not in `C:\drishti-apps\banking\console-plugins`, or `DRISHTI_CONSOLE__PLUGINS__DIRS` is not set in the window that started the console: step 6, step 8 |
| a cluster member's connectors are DOWN | the cluster was started with the framework's own `stack.yaml`: use `banking-stack.yaml` (step 10) |
| `install` cannot replace a file | the framework still runs: stop it |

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
