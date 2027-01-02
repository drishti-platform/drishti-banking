<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Changelog

## Unreleased

- **Banking works without the three Python risk samples** (`sa_ccr_py`, `sa_cva_py`, `large_exposures_py`). The proxy what-if and the
  pre-deal check without a template are the only answers that need one (`sa_ccr_py`); their refusal now names the command that adds it. The
  samples' access-grid cells and lens checks carry the test mark `sample`.
  Without `sa_ccr_py` the pre-deal page offers a booked trade only and says how to add the described one
  (`GET /predeal/grammar` answers `proxy {available, note}`). The pre-deal answer no longer carries `saCcr`, and the page and
  `drishti.py exposure predeal` show no SA-CCR incremental EAD line: it is not computed.
  The PDFs of the guides are rebuilt at the S17 documentation step.
- **The trade, counterparty, netting-set, VaR, exposure and limit tables are open to every desk.** Each declares `rows: open`, so a person whose row
  rule limits them on the table's kind (also the shipped `trader-<system>` roles) sees every row of them, as every other reader does; column masks
  still apply. The five `banking.trading_risk_*` tables keep their rules by desk. A site that wants one of the others limited gives it rules in its
  own copy of the table, in place of `rows: open`.
- **A new module's lens needs no edit of the distribution.** The risk and banking distributions list their lenses as `risk, trading, default`:
  the word `default` offers every other lens of the modules that are on, so a lens of a module installed later appears by itself.
- **The official results stores are healthy on a fresh install.** `var-results` and `exposure-results` are `may-be-empty`: until the
  first official capture they read "empty: nothing loaded yet" (UP) instead of DOWN in the retry loop, and the capture is read at once,
  with no connector restart.

## 1.8.0 (2027-01-01; for Drishti framework i15, `v2.9.11.i_15`; Drishti Risk 0.7.1, Rūpaka 0.15.0)

- **The generated Sutras declare the newest Rachana level.** The trading-system, counterparty-risk, market-risk and example pack Sutras
  read 1.12, as their generators write them.
- **Banking tables are closed only to people with a row rule.** The trade, counterparty, netting-set, VaR and exposure tables keep no rules of
  their own: a person whose row rule limits them on the table's kind sees no rows of it, and everyone else (every shipped or site-defined role)
  sees every row as before. `tables check` warns of these tables so that a site writes the rules its people need.
  Twelve tables over a kind keep neither rules nor `rows: open`: `banking.counterparty_exposure_counterparties`,
  `banking.counterparty_exposure_netting_sets`, `banking.counterparty_exposure_official`, `banking.live_exposure_netting`,
  `banking.live_trading_trade`, `banking.market_risk_var_official`, `banking.trades_basic_trade`, `banking.trading_cashflows_cashflows`,
  `banking.trading_cashflows_legs`, `banking.trading_cashflows_payments`, `banking.trading_cashflows_trades` and `banking.var_limits`.
  Four further tables, over a table or computed in Python, have none either: `banking.counterparty_exposure_official_counterparties`,
  `banking.counterparty_exposure_official_netting_sets`, `banking.market_risk_var_latest` and
  `banking.desk_pnl_vs_exposure_py_result`. The five `banking.trading_risk_*` tables have rules.
- **The trader's Home offers only Banking's and the platform's words.** Its launch list no longer names NEWS, a word of the news and events
  module, which a Banking installation does not include: every chip on the Home opens.
- **Every link of a Banking guide opens in Help.** The guides link only to what the Banking module ships: their pictures are in the module, a
  data contract opens its kind on the contract page, and links to repository files outside the module are gone. A test fails on any guide
  link that leaves the module.
- **The limit breach flow on a VaR limit's page.** VaR limits get their own page (VLIM): the limit, and two changes a risk manager makes when the
  node breaches it. **Record a breach explanation** keeps the desk's words on the limit's record as a correction (no approval); **Request a
  temporary limit increase** asks for a higher limit until a date, with a reason, and waits for one approver who is never the requester. Both are
  Banking's declared actions (`var-limit.explain-breach`, `var-limit.request-increase`), so a screen or a generated application asks for them
  only through the server's checks, as the person, with write-back's four eyes and audit.
- **An approved temporary limit is used by the limit checks.** The var-limit record has `TEMP_LIMIT_AMOUNT`, `TEMP_LIMIT_FROM`,
  `TEMP_LIMIT_TO`, `TEMP_LIMIT_STATUS`, `TEMP_LIMIT_APPROVED_BY` and `BREACH_EXPLANATION`. When a temporary limit is approved and the
  business date is inside its dates, the server compares VaR with it instead of the standing limit, and every answer says which limit
  applied (VAR_GUIDE.md section 15.15).
- **Temporary limits, tightened.** The server stamps the approver (`save.stamp`, so the module needs a framework with write-back overlays);
  a request at or below the standing limit is refused; a new approved request is said to replace the one on the record; an unreadable
  temporary limit is said (`limitWarning`); kept answers follow the write-back revision; one read serves every node of a view.
- **The VaR Playground and official captures say which limit applied.** The playground's explanation has a step for the limit that binds;
  captures and published official results record `LIMIT_APPLIED` (standing or temporary).
- **The temporary limit request application.** A list of limits, a limit's detail, the request form and the approval queue
  (`modules/banking/examples/apps/var-temp-limit`).
- **The VaR what-if takes a limit to try.** `POST /api/v1/risk/var/what-if` accepts an optional `limit`; the answer's `limit` then holds the
  server's use, status and headroom at it, before and after, marked `whatIf`. Nothing is stored; without `limit` the answer is unchanged.
- **Golden applications for generated screens** (`modules/banking/examples/apps`): the official VaR board with drill, the counterparty
  exposure desk and the trade concentration view (Elements components, level 1.11), the temporary limit flow, a what-if limit (beside the official figures)
  and a bullet view drawn by a code panel (level 1.12). Each has a scenario file.
- **Published official VaR results carry `LIMIT_STATUS`** (contract 1.8): within, near or breach by the server's rule. The golden
  official board reads it; records published before have none.
- **Three roles ship with Banking:** `risk-viewer`, `risk-manager` and `risk-officer` (market-risk pack), each limited to Banking's record
  kinds. The manager and the officer may record a breach explanation and request a temporary increase once editing is on (VAR_GUIDE.md
  section 15.17).
- **Every command of the Homes opens a page.** `VHIST` and `VHIST BANK` (P&L against VaR, history and backtest) were no command: the Homes now
  run `VAR BANK BACKTEST`. `VAR DESK`, `VAR BOOK`, `VAR LE` and `VAR DIV` typed alone open the VaR explorer to pick one from (before: a word
  search).
- **The SA-CVA, SA-CCR and large exposures lenses are offered.** A site's or a distribution's lens list wins over a module's own lens, so
  both distributions (`drishti.banking`, `drishti.risk`) now name `sa_cva_py`, `sa_ccr_py` and `large_exposures_py` beside risk, trading and
  market. A test checks that each distribution lists every lens of every module it installs.
- **`PLAY VAR` and `PLAY FRTB` open their playgrounds.** The Playgrounds route declares `playground: [VAR]` (the kernel's `PLAY VAR` opens the
  VaR Playground) and a new route, `/m/banking/play/frtb`, declares `playground: [FRTB]`: the FRTB-SA Playground's start, with no record id
  (the whole bank, the rates desk, and the words for any other scope or a saved recipe). `PLAY VAR <scope>` and `PLAY FRTB <scope>` keep their
  scope through Banking's own handling.

**What a site checks:** the module needs a framework that reads `actions:` in a module manifest.

## 1.7.0 (2026-12-30; for Drishti framework i14, `v2.9.11.i_14`; Drishti Risk 0.7.0, Rūpaka 0.14.0)

- **A person limited to some nodes opens the VaR page.** The engine's index for such a person holds their rows only, at the whole book's
  ordinals and position numbers; the scope book now reads those numbers with the gaps (rows and positions they do not see are never read or
  found) instead of failing on them.
- **Arrow Flight never sends a negative zero.** The VaR and ES in a read's metadata and every P&L cell it sends are written as plain zero when
  they are zero, so another desk's node reads exactly as a node that does not exist, to the byte.
- **The membership hash names the members, not their places.** The hash a VaR answer, a capture, an explanation and an exposure answer carry
  (`membershipHash`, the explanation's "Members") is now drawn from the members' trade ids, order-free, with their count; before, it was drawn
  from their rows' places in the day's book, which moved when another desk's trade was added ahead of them. A capture stored before reads
  once as "members differ".
- **VaR access: the same answer on every route; the PV stream starts on a fresh server.** A scope naming trades, positions, a
  counterparty, a rule or a basket gets the same answer on every route: `403 DRS-5002` for rows your role sees in aggregate, the
  unknown-id answer for rows outside your view (VAR_GUIDE section 9). For a person limited by node rules this holds on the scope, every
  figure beside it and the basket sheet (also as a basket part, plus or minus; a system basket's members outside their view are not
  theirs, as on the scope), and no refusal names an id; a rule counts their positions only, and "Why it moved" treats a trade that was
  not theirs on the other date as new to (or out of) their scope. The intraday PV stream (`pv-updates`) waits for the module's executors
  and begins reading when they come, instead of staying idle until a restart of its connector.
- **An explanation tells a limited viewer no count and no claim.** "Outside your view" reads "Only trades you may see are included." for a
  person limited by node rules or a row rule (before: a count, then "none", which could read as "nothing is outside").
- **VaR and exposure reads of hot memory hold a reader scope, so a book is never released under a reader.** The `var-positions` connector
  (its data version, documents and fetches, also as asked at the start and by the Drishti*net digest) and a pinned VaR or exposure date
  opened in the background each read inside a reader scope of their own.
**What a site checks:** nothing to change in the settings; the module needs a framework with kernel API 1.2.
**Known limitation:** on the engine route, one scenario's contributions (`scope/contributions?scenario=`) of a scope of single trades or
positions answer `503 DRS-1022`; ask with `path=in-tree`. Node scopes are not affected.

- **The VaR benchmark runs against an installed application again.** `tools/bench/var_bench.py run` starts the framework's server jar (from
  `DRISHTI_FRAMEWORK`'s lib/) with the application's modules (`--modules-home`, else `DRISHTI_MODULES_HOME`), takes the packs from the modules,
  and records each first answer's words (its warnings) and the records it left out. `vargen.py` writes the `fx-scenario` rows of every
  non-USD trade currency and `var_bench.py load` loads them, so the benchmark lake holds the complete currency set of a date.
- **Every shipped data contract is checked to parse.** A guard test reads each `*.contract.yaml` of this repository and fails on one that is not
  valid YAML or not a mapping (an unescaped apostrophe in a single-quoted line is enough), before the server would read it as no contract.
- **A data hold stops the official publish.** The official VaR and exposure captures ask Drishti's data quality before publishing: while an input of
  the date (the P&L vectors, scenario sets, scenario PVs, FX scenarios, limits and trades; for exposure the simulation run, paths, netting sets, CSAs,
  collateral, valuations and limits) is under a data hold or still being checked, the record is captured but not published; its `published` line says
  why (`DRS-4091`) and the audit log has `var-official-publish-refused` or `ccr-official-publish-refused`. The next capture after the release publishes.
- **The VaR intake is a data quality finding.** The morning run's rows left out as unusable are reported as the finding `var-intake` of the P&L vector
  kind (a warn): an issue opens when rows are left out and resolves when none are.
- **VaR node limits are applied by the engine.** A person limited to some nodes (`drishti.var.access`) is now answered by the engine like
  everyone else: the server gives the engine the person's node grants with each ask (the engine file's `access.grants`, read from
  `drishti.var.access`, still the one place to write), and the engine computes over the rows of those nodes only. What changes for such a
  person:
  - **no count of what is left out.** `hidden` reads 0 and *View* reads *restricted by node*, with no number: a count of the trades outside
    the view moved with another desk's trades;
  - **another desk's node or trade is answered as an unknown one**, on every route: the same status, code and words as an id the date does
    not have. Before, a node of another desk could read VaR 0 and a trade of another desk was refused, which said that it exists;
  - **every date the engine answers.** Such a person reads the same dates as everyone, and a person with node limits and a row rule on the
    P&L vectors now gets the figures of the rows both leave on the engine route (before: refused on both routes);
  - **the replay, the matured items and the basket limits follow the same rule**: a person's history is the replay of their rows (the official
    history stays the full viewer's); matured items are counted over their rows only; a system basket's limit and limit use show only when
    every trade of the basket is theirs;
  - **security off is said loudly**: with security off the entries of `drishti.var.access` limit nobody; the server now says so at start and on
    Admin → Health;
  - what stays: on a date the server answers itself for everyone, a person with a row rule on the P&L vectors gets no figure (Known
    limitations in the deployment guide).
- **The VaR guide links only to documents that exist.** References to lens designs that are not published now point to the list of
  work under construction, and the (Blank) node rule is described on its own terms.
- **Documentation checked against the code:** the trading source systems are described as packs of the trading systems module, the under-construction
  list and the SA-CCR design pages are up to date, and the unused contract fields are described as they behave.
- **Sutras that use a Rachana library are written at language level 1.9, and the modules declare Elements `>=5.0 <6`.** The libraries'
  fragments are written for 1.9 and a Sutra uses fragments of its own level or below: the market-risk correlation matrix, the retail-banking,
  finance and logistics examples and the VaR reports page check now declare `rachana: 1.9`; nothing else in them changes.

## 1.6.0 (2026-12-29; for Drishti framework i13, `v2.9.11.i_13`; Drishti Risk 0.6.0, Rūpaka 0.13.0)

- **On a cluster, the official VaR capture at start runs on one member.** The official capture of the newest date at start (and, on the in-tree route, the
  opening of the date before) waits until the Drishti\*net members have settled and runs only on the member that builds that date ahead; the others no longer
  run it, and the record is taken once. A single server is unchanged.
- **The exposure proxy takes its SA-CCR factor from the SA-CCR module.** The `addon` what-if and the pre-deal check without a template ask
  the SA-CCR module (`sa_ccr_py`) for each trade's supervisory scale by engine id; Banking keeps no SA-CCR table of its own and does not
  depend on the module to build. The figures are the same as before, to the bit. Without the module those two answer in words that it is
  not installed or is off (`503 DRS-1022`); everything else in exposure works as before. The exposure guide now says credit is taken at a
  BBB single name (0.54%), as the factor always was.
- **SA-CCR is the SA-CCR module's alone.** The word `SACCR` and the bank's supplied SA-CCR figures (the kind `sa-ccr` and its contract)
  moved to the SA-CCR module (`sa_ccr_py`): its page of a netting set shows the module's EAD and, where a supplied figure exists for that
  netting set, the supplied one and the difference. The supplied figures still load the same way, into the same table (`credit.sa-ccr` of
  the lake `demo`); without the module they are not shown. A netting set's `SACCR` field is unchanged and links to its figure when the module
  is installed. **What a site checks:** install and switch on the SA-CCR module where people read supplied SA-CCR figures.
- **The proxy what-if and the pre-deal check ask the SA-CCR module as you.** The supervisory factors come from the SA-CCR module under the access of the person asking, never the server's own, so a viewer limited to some counterparties gets the same answers and refusals through the module as everywhere else in exposure.
- **Large exposures sit beside exposure.** The exposure guide points to the Large exposures module (`large_exposures_py`: OSFI B-2
  concentration against Tier 1) and the access grid covers its page, JSON API, file export and Ask cells.
- Builds on the engine API 1.1.0 the framework ships (`drishti.engine.api.version`; the parameter readers are unchanged).
- **VaR is closed by default.** A role that opens VaR and has no entry in `drishti.var.access` now sees no node, on every page, route, file,
  live view, Ask and official record, and is told why in words. `drishti.module.banking.var.access-default: all` restores the earlier behaviour (every node).
  At start the server logs one warning naming each such role, and Admin → Health lists them. **What a site checks:** before upgrading, give each
  role that reads VaR its nodes under `drishti.var.access` (for a role that should see the whole bank: `drishti.var.access.<role>[MGMT~BANK]=positions`),
  or set `drishti.module.banking.var.access-default: all` (`DRISHTI_VAR_UNLISTED_ROLES=all`).
- **A role without VaR is refused in words on the engine route.** A role that may not open the VaR kind was answered 404 *no rows on this date* with the
  dates the lake holds; it is now refused (403, *your role may not see VaR*) before the engine is asked, on every VaR route and page. **What a site checks:**
  nothing to change.
- **VaR dates are ready before people ask, and a date's build no longer dies with the person who asked for it.** The hot window of VaR dates
  (`drishti.hot.target.var.window-dates`, for example 15 or 90) is built each day at `drishti.hot.warmup.at` and as soon as a date's data has loaded,
  and the oldest date beyond it is retired (its prepared files only, never lake data). New `drishti.module.banking.var.build-ahead`: `auto` builds ahead
  on a server's heap (8 GB or more) and not on a laptop; `on`; `off`. A date being built is built once, whoever asks, on both VaR routes: on the shipped
  route the market-risk engine builds a date's book inside the first question that needs it, and the server now runs that question on its own threads.
  A person who asks waits up to `drishti.module.banking.var.build-wait-seconds` (10), then the page says **Preparing** with how long the date has been
  built and asks again by itself; a second asker joins the same build; the build goes on if they leave or time out. A limited viewer is told the asked
  date and the seconds alone. The window job builds both routes' dates ahead (an `engine` entry of each date in Admin → Hot memory). On a cluster without
  sharding, each date is built ahead by one member. A failed build is named once in health and tried again an hour later, not in a loop. Administrators
  see the window, date by date, in Admin → Caches → Hot memory (target `var`) or `drishti.py hot window --target var`, and build or retire a date there
  (VAR_GUIDE.md section 26.10). **What to check:** on a laptop the window is no longer built ahead; set `build-ahead: on` to keep the earlier behaviour.
- **A record that cannot be used no longer stops a VaR date, and both VaR routes leave out the same rows.** A row of the date's run with a short vector,
  a missing value, no key, no scenario set, no CURRENCY (never taken as USD), a currency not written as its code in capitals (`eur`, `" EUR"`), a currency
  without supplied scenario FX (rates derived from the FX history convert no row; they still serve a reporting currency) or a value that is not a number
  before the VaR window is left out of every figure, counted and named, on the engine route and the server's own route alike; the rest of the date is
  answered. Every answer, file (`X-Drishti-Warning`), capture and official record (`rowsLeftOut` in its index) says how many records were left out and
  names the first with the reason. A viewer who does not see every trade reads that records were left out, without count or name. A date none of whose
  records can be used is refused, as before. The figures of the shipped sample are unchanged (none of its rows is such a row). **What a site checks:**
  official records of such dates are now made; a source that sent P&L vectors or scenario PVs in a currency without `fx-scenario` rates: send them,
  or its trades are in no figure (the answer names them).
- **A VaR date's checks cover the whole date.** A trade sent twice, or two runs or valuation dates in one date, refuse the date even when the rows
  lie outside the viewer's rights; such a viewer is told the cause alone, never a row, a trade or a count.
- **Kept VaR rows in double precision, as a reference.** `drishti.var.tier.mode: mapped-double` keeps the hot file's rows in float64 (twice
  the disk) to compare against the default float32 rows. Node and book figures are the same in both forms; see the VaR guide, section 26.1,
  for the measured differences on positions and baskets.
- **The first VaR question of a large date is answered sooner.** The market-risk engine builds a date's book by column and on all cores: on a
  date of a million positions its own part takes about 8 seconds (it took about 18).
- **FRTB-SA shows a masked field as the mask.** A role without raw access saw the real value of a masked attribute (a legal entity, say) as the name of a
  group in the parts and sums by that field, in the playground and in its workbook; it now reads the mask there, as on every page. **What a site checks:**
  roles without `raw` that read FRTB, if `drishti.security.redact` names a placement field (`LEGAL_ENTITY`, `DESK`, `TT_BOOK` ...).
- **A FRTB recipe replayed by someone else no longer tells its recorded figures.** Replaying another person's recipe over inputs the reader does not read alike
  (a desk outside their view) listed the recorded figures beside their own; the replay is now the reader's own figures, and the recorded ones are named as
  the maker's and not shown. **What a site checks:** nothing to change; recipes kept before are replayed the same way.
- **One access grid shows, for every module with its own limits, what each role gets on each way out.** A table (`tests/access/access_grid.tsv`) lists module, way out
  (page, API, file, print, live, Flight, Ask, official records, admin) and role class (limited: row rules, node limits, masks; none: no right to the kind) with the
  result expected. A covered cell names its test; the VaR, FRTB and exposure tests read their cells from the table and run each against one server, and a cell
  they do not know fails. Every cell is now covered or says why the way is not offered: VaR, FRTB and exposure on every way they offer; SA-CCR through
  the exposure routes that serve it (the add-on what-if and the pre-deal proxy); SA-CVA's page, API, Playground book, files and Ask hand-over on its own
  server; the reports' files, PDF, Flight model form, what Ask reads, kept runs and governance on one shared server as a masked and as a closed role; and
  the console's ways. Flight's kind form reads stored datasets only, so the computed exposure results are refused to every role there.

- **Fixed: the VaR toolbar fits one row on a laptop.** From 1200 px wide up, the two basket pickers give way first (down to 132 px each,
  the chosen name ends in an ellipsis), so Backtest, MR cube, What if, Playground, Scenario matrix, ↓ XLSX and Explain stay in one row and the page no
  longer scrolls sideways on a laptop.

## 1.5.1 (2026-12-20; for Drishti framework i12, `v2.9.11.i_12`; Drishti Risk 0.5.0, Rūpaka 0.12.0)

- **A tidier VaR page.** The VaR and ES cards each keep only their own Explain: **Explain VaR ›** and **Explain ES ›**. **What if ›**, **Playground ›**,
  **Scenario matrix ›** and **↓ XLSX** appear once, in the toolbar beside **Backtest ›** and **MR cube ›**, and act on the scope on screen, as before.
  The figures do not change; the server is unchanged.

## 1.5.0 (2026-12-20; for Drishti framework i12, `v2.9.11.i_12`; Drishti Risk 0.5.0, Rūpaka 0.12.0)

- **The first VaR of a large date is no longer ended after 30 seconds.** The market-risk engine's `limits.request-seconds` is 600, ten minutes (it was 30), and covers the build of a date's book. A build that took longer was
  ended and nothing was kept, so the date never opened. `DRISHTI_MARKET_RISK_REQUEST_SECONDS` still sets another value. **What a site checks:** a site's own copy of `config/engines/market-risk.yaml`
  keeps its 30: write `600` there, or set the variable.
- **A kept VaR date takes far less memory.** The scope index of a date holds each node of the hierarchy as the runs of rows the engine answers, not as a bitmap of the whole date, and the
  answer cache counts what the nodes hold. The figures do not change.
- **The scenario matrix and the VaR page read their figures as Arrow again.** They named a version of the Arrow library the console does not serve, so they read the larger JSON answer.
- **Exposure: access levels and row rules hold on every way out.** A site that uses `drishti.ccr.exposure.access.<role>` or row rules (`drishti.security.roles.<role>.rows`) should take this
  release (EXPOSURE_GUIDE.md, section 9). The figures of a person without levels and without row rules do not change.
  - Names, limits, group members, notes, the lines of the load's intake, captures and refusals are those the viewer may see; the counts stay (`hiddenSets`, `hiddenTrades`,
    `setsWithoutPaths`). `nettingSetsKnown` and `nettingSetsWithPaths` of the tree are the viewer's own numbers.
  - A counterparty, netting set or trade outside the levels is answered as an id the date does not hold, with the same status and words.
  - A role with a level `aggregate` is answered by the server's own route, and the answer's `path` says so. The server opens the date's paths in its own memory for such a role.
  - A reader with levels finds a capture only when they see all it covers; one of an earlier release only when it is of a netting set, or of a counterparty whose every netting set they see.
  - `GET /api/v1/risk/exposure/status` gives the lines of a date's intake to who sees everything, and the counts to every other caller. `exposure-result` keeps the counts.
  - **Breaking:** a role with a row rule on a kind the figures are computed from (`simulation-run`, `exposure-path`, `netting-set`, `csa`, `collateral-balance`, `trade-valuation`,
    `credit-limit`) gets no exposure: `403` with the cause. With a rule on `trade` or `position` it sees the figures by counterparty and above, and no netting set or trade.
    A rule on `counterparty` or `counterparty-group` limits those records; which counterparties exposure shows is for the levels to say.
  - **What a site checks:** roles with a row rule on one of the seven kinds that are to see exposure get levels in its place; `exposure-result` is not among the kinds
    (`drishti.security.roles.<role>.kinds`) of a role with levels.
- **A site's own exposure settings reach the ccr engine (fixed).** `drishti.module.banking.exposure.limit-confidence`, `.rank-rule` and `drishti.ccr.exposure.collateral-model` were not
  handed on: with `exposure.route: engine` an answer that named no `q` or `collateral` was computed at 0.95, k-th and lagged under the site's labels, and the use of a credit limit with it.
  The shipped values and their figures do not change; a site that changed one reads other figures after the upgrade, the ones its labels name. Where the engine would still compute
  with another value than the labels say, exposure on `exposure.route: engine` answers `503 DRS-1022` with the file, the key, the value and the value to write, and the start's log says
  it too. VaR and the rest of Banking run, and so does `exposure.route: in-tree`, as before. **Before the upgrade, on `exposure.route: engine`**, look at these places:
  - `config/engines/ccr.yaml` of the site, `drishti.engines.ccr.options`: take `pfe-confidence`, `rule` and `model` out, and write the value you mean in `config/engines/exposure.yaml` as
    `drishti.module.banking.exposure.limit-confidence` (shipped `0.95`), `drishti.module.banking.exposure.rank-rule` (`kth`) and `drishti.ccr.exposure.collateral-model` (`lagged`).
  - `config/engines/exposure.yaml`, the two words: `rank-rule` is `kth` or `interpolated`, `collateral-model` is `lagged`, `current` or `none`, in just these letters. The engine takes the
    text as it is written: write `interpolated` for `Interp` or `INTERPOLATED`, and `kth` for `KTH` or `kth-worst`.
  - `config/engines/exposure.yaml`, `limit-confidence`: above 0.5 and at most 0.9999.

  **Check before the upgrade** too whether the site changed `drishti.ccr.exposure.contribution-window` (shipped `21`), `drishti.ccr.exposure.im-model` (`current`),
  `drishti.risk.limit-near` (`0.8`, in `config/engines/var.yaml`) or a `drishti.ccr.exposure.kinds.*`: the engine computes with the shipped values, so with another one its route answers
  the same `503`. Such a site sets `drishti.module.banking.exposure.route: in-tree`. The kinds of the counterparties and their groups are free.
- **`app.py --offline` builds with a Maven folder that has not seen the SDK yet (fixed).** Maven's `-o` also refused the framework's `sdk/repo`, which is a folder on
  this machine; the tool now tells Maven that such a folder may be read offline. Nothing is fetched from the network.
- **What is left out of a figure is counted beside it.** With the engines of Drishti Risk (market-risk 0.2.8, ccr 0.3.1) the VaR and exposure answers say how
  many trades of the date failed in their pricer and are in no figure: `provenance.failed` (VaR), `provenance.failedTrades` and `provenance.intake.failed`
  (exposure). `null` means not read, never 0. The FRTB-SA answer has `leftOut`: the scope's sensitivities, default-risk rows and residual-risk rows without an FX rate, and
  the positions of a residual-risk type without a notional (`sensitivitiesNoFx`, `defaultRiskNoFx`, `residualRiskNoFx`, `positionsNoNotional`); the last two were
  dropped without a word.
- **The official records carry the count.** `FAILED_TRADES` of the exposure record is the engine's when the figures are, and empty when it was not read; the index of
  both records has `failed`, and the VaR table report names it in its footnotes.
- **One bad row stops the date (Drishti Risk).** The engines refuse a date with a vector row they cannot use: `DRS-5203` for VaR and, now on every exposure route,
  the inconsistent-run refusal, both with the engine's words: the row, the trade, what it has and what is needed. Exposure said "engine blocked" before.
- **FRTB-SA's parameter files have one home: Drishti Risk.** The engine reads the `frtb-sa-sbm.yaml` and `frtb-sa-drc-rrao.yaml` that `risk-quant`
  carries; the market-risk pack's copies (the same values) are gone. `drishti.module.banking.frtb.parameters-dir` (`DRISHTI_FRTB_PARAMETERS`)
  is blank as shipped and names a site's own folder with both files; a folder without them is `DRS-5329`, never another copy. Figures do not
  change. The files' SHA-256 in an answer changes once (their comments differ); a saved recipe keeps its own files.
- **SETTINGS.md lists every key of the modules' settings records.** `tools/settings_reference.py` adds the keys of the modules' settings records that no
  shipped file sets (`drishti.var.sharding.*`, `drishti.var.hierarchies`, `drishti.var.root-names`, `drishti.var.inputs`,
  `drishti.ccr.exposure.kinds.valuation`), each with its text from the code.
- **Fixed: intraday updates count on the engine route.** With `drishti.module.banking.var.route=engine` (as shipped) a date with intraday rows was answered from all of its
  rows as one run: a cancel was ignored, a new trade was counted without the intraday label, and an amended trade refused the date. The engine (market-risk of
  Drishti Risk 0.5.0) now refuses such a date, and the server answers it by its own route: the updates applied and labelled, `path: in-tree`, and a warning that gives
  the reason. The same holds for a date of two runs, one whose records contradict themselves and a source system pinned to a form or a grain (VAR_GUIDE section 8.4).
  Dates of one whole run are the engine's, with the same figures as before.
- **The intraday P&L vector stream is not supported for production use in this release.** The stream (connector `pv-updates`, off by
  default) starts reliably only when the module is already up. Updates loaded as files are not affected.
- **Official records of earlier versions can hold a new trade of the day.** On the engine route, a record made when the day's updates already held a new trade has that trade in its
  VaR and ES, though not in its members. Only dates with `INTRADAY` rows are concerned. The upgrade changes no stored record.
- **No figure over fewer trades than were sent (route `engine`).** A date the server answers itself is refused, on screen and for the official record (`DRS-5203`), when a row of its
  morning run cannot be used, as the engine refuses it. The route `in-tree` is as before.
- **In the first moments after a load that adds positions or trades, VaR says "ask again" (route `engine`).** The answer is `503` with the code of an engine that is opening a load, also
  before the engine has noticed the load; `DRS-1022` stays for an engine and a server that disagree over the same load.
- **A viewer with a row rule gets no VaR of a date the server answers itself (route `engine`).** `403` with the cause: the in-tree figures follow `drishti.var.access`, not the row rules of
  `drishti.security.roles.<role>.rows`. VAR_GUIDE section 9 says which rules hold on which route.
- **Breaking: with `var.route: in-tree`, a viewer with a row rule on `pnl-vector` or `scenario-pv` gets no VaR (`403`).** That route applies no such rule. Limit the role with
  `drishti.var.access`, or use the route `engine`, which answers over the rows the rule leaves. Needs the framework of this release.
- **A date whose morning run has records that cannot be used gives no smaller figure.** On a site with `var.route: engine`, what the server computes itself (viewers with node rules,
  `path=in-tree`, the playground, the basket sheet, the matrix) answers `422 DRS-5203` with the count and the first record. On every site a date of which no record can be used is
  refused the same way. A request without a date (a compare of two stored captures) is held to the newest one. A site with `var.route: in-tree` leaves single records out and says so, as before.
- **Node rules (`drishti.var.access`) hold on every route.** A viewer limited to some nodes is answered by the server's own route on every date and every way out, whatever
  `path` the request names, and refused when the rules cannot be read. With node rules and a row rule: `403`. Viewers without rules are answered as before. The regulatory
  reports, approvals and official records are refused to a viewer with a row rule. Sites that limit viewers by node should upgrade and compare VAR_GUIDE section 9 with their roles.
- **Breaking: the engines' own routes answer administrators only.** The host's `/api/v1/engines/market-risk/…` and `/api/v1/engines/ccr/…` answer `403 ENG-4003` to everybody but
  administrators (`access.direct: admin`): read the figures on Banking's routes. A site with its own copy of either engine file adds the setting. Needs the framework of this release.
  With levels in `drishti.ccr.exposure.access` and another value of `access.direct` in a site's `ccr.yaml`, Banking does not start and says what to write.
- **Breaking: a viewer with a row rule is refused what the server computes itself (route `engine`).** The playground, the basket sheet and hints, the scenario matrix, other currencies,
  matured items, `/scopes/{scope}` and `path=in-tree` answer `403`; so does VaR Explain of a scope with a trade the rule hides. A trade's page leaves out its base PV, currency and
  vector links.
- **Breaking: a row rule on `trade` or `position` limits VaR to figures by node.** Such a role sees no single trade or position in VaR, also none of the
  trades its rule leaves. VAR_GUIDE section 9.
- **Breaking: a row rule on an input beside the trades leaves no VaR.** With a rule on `scenario-set`, `fx-scenario`, `var-limit`, `var-official`, `desk-pnl`, `pnl-history`
  or `risk-factor` both routes answer `403` with the cause: limit such a role with `drishti.var.access`.
- **A node outside a viewer's entries is answered as one that does not exist**, in scopes, lists, files and texts.
- **The guide says what a row rule on `desk`, `book`, `legal-entity` or `division` does:** it limits those records; `drishti.var.access` limits which nodes and names VaR shows.
- **A capture taken in aggregate counts its trades and does not list them.** A compare of it shows no trades added or removed.
- **Fixed: a stressed answer of the engine names the stress set's days.** Its provenance said the date's window (*120 of 509 scenarios*) though the whole stress set was used;
  an answer over 10-day sums now gives its 1-day scenarios in `lens.scenarios` and the sums in `lens.windows`, as the server's own route does.
  A scope that is not one node (*BANK - TRD:…*) gave the `k` and `esCount` of the 1-day headline with its 10-day, stressed or other-confidence figures; now their own. No figure changes.
- **Breaking: groups by a trade column (`by=attribute:<COLUMN>`) need the positions level.** A role that sees a node at `aggregate` gets `403`: a column can
  name single trades.
- **Notes and refusals follow the viewer.** A viewer limited to some nodes gets the code and the count of the rows left out, not their ids.
- **FRTB asks for the default-risk and residual-risk kinds too.** A run over kinds the viewer may not open is refused.
- **Fixed: the engine computes at the site's confidences.** `drishti.module.banking.var.confidence` and `.es-confidence` reach the market-risk engine: a site that set another
  confidence read the 99% VaR and 97.5% ES under its own label. Its official records made on the engine route hold those figures; the upgrade changes no stored record. A
  limit for another confidence is shown as not comparable on both routes.
- **Figures of the load before say so.** While an engine prepares a date's newest load, its answers carry a warning (`warnings`, and the header `X-Drishti-Warning`); when it
  cannot open that load, no official record, capture, file or Arrow Flight read is made of the one before, and the VaR and exposure tiles of the Homes stay empty. The note on the
  counterparty and netting-set pages says it too. The server's own route (`in-tree`) does the same for a date whose new version is loading or could not be loaded.
- **Fixed: the flag `stale-run` is in every exposure answer of an earlier load.** An answer computed before the newest load failed carries it too, and the pre-deal check is not made on it.
- **Records left out of an in-tree figure are said with it.** Where the server's own route leaves out records of the morning run it cannot use (no `VALUE_TYPE`, `GRAIN` or
  `SOURCE_SYSTEM`), the answer, the file and the capture say how many of how many. The figures stay as they are.
- **The engine computes by the site's rank rule and component settings.** `drishti.module.banking.var.rank-rule`, `drishti.var.component-window` and
  `drishti.var.component-scale-to-var` reach the market-risk engine. The shipped values and their figures do not change; a site that changed one reads other figures after the
  upgrade, the ones its labels name. The upgrade changes no stored record. Where the engine would compute with another value than the labels say, VaR on `var.route: engine`
  answers `503 DRS-1022` with the file, the key, the value and the value to write; `var.route: in-tree` is as before. **Before the upgrade, on `var.route: engine`**, look at:
  - `config/engines/var.yaml`: `rank-rule` is `kth-worst` or `interpolated`, in just these letters (write `interpolated` for `Interp`); `component-window` is 1 to 50.
  - a `config/engines/market-risk.yaml` of your own: take these settings out of its `options`.
  - `drishti.var.kinds.*` (vector, scenario-set, scenario-pv, fx-scenario, limit) and `drishti.regulatory.pnl-kind`: they name the kinds the engine reads (`inputs` of
    `market-risk.yaml`).
  - `drishti.regulatory.backtesting.*` (window, count, multipliers, green, amber) and `drishti.var.stress.id-prefix`: a value of your own goes into both files, VAR_GUIDE says under
    which name; green and amber are 4 and 9 on this route. Hierarchies, live statuses and position rules of your own go into both files too; live
    statuses and the columns of the hierarchies' levels are checked, the rest is not.
- **A site that limits what a role sees closes the engine's own routes.** With `drishti.var.access` or a row rule, a `config/engines/market-risk.yaml` that sets `access.direct` to
  anything but `admin` stops the start, with the line to write.
- **Fixed: a headline no longer fails when the engine holds a row that the server's own intake rejects.**
- **Fixed: VaR Explain no longer says "none" about what it did not read.** When the date's book is not open on the server (the engine answered alone), the rows
  **By source system**, **Intraday** and **Warnings** say *not read*, as **Rows left out** already did; a warning that is there is still shown, with the words that the date's own were not read. No figure changes.
- **Breaking: four fields leave the status answers of VaR and exposure (decided 2026-12-19, before API 1.0).** `tier.diskDates` and `tier.maxDiskBytes`
  (`GET /api/v1/risk/var/status` and `GET /api/v1/risk/exposure/status`), `tier.keepOnShutdown` (both) and `tier.closeGraceSeconds` (VaR) are gone, not null.
  Why: the node's hot memory owns the disk limits, so a module has no value of its own to show. The node's disk cap and free-space floor are in
  `GET /api/v1/admin/hot/budgets` (`diskMaxGb`, `diskMinFreePct`); the files always stay when the server stops.
- **The old hot-file settings are no longer shipped.** `var.yaml` loses `drishti.var.tier.dir`, `.disk-dates`, `.max-disk-gb` and `.keep-on-shutdown`; `exposure.yaml` loses
  `drishti.ccr.exposure.hot-folder`, `.disk-dates`, `.max-disk-gb` and `.keep-on-shutdown`. Nothing changes for a node that did not set them (the node's cap is
  `drishti.hot.disk.max-gb`, 50 GB, as before); a site that still sets one is told at start what replaces it. The old tier folders (`var/hot`, `ccr/hot`) are looked for in the
  server's own data folder, `drishti.data.dir` of a site's YAML included; only the old tiers' own files there are removed, and a folder a site named is left as it is, with one log line.
- **A single node stops at once.** With sharding on, a node that is the only member waited up to 90 s at every stop for a next owner of its shards that could not come.
  It is now safe to stop as soon as it drains: a shard's book is only ever built from the lake, so the next start builds it again or maps its hot file. A node whose other members
  are down or still starting keeps the wait.
- **The integration tests fail at once without Drishti Risk's engines.** The check looks for the market-risk and counterparty-risk JARs by name (the framework's own engine JARs passed it
  before) and runs before a server starts: one line says what is missing and how to install it.
- Java 25 only: the build level is 25 (`maven.compiler.release`, enforcer `[25,26)`, compiler plugin 3.14.1); every mention of Java 21 in guides, scripts and comments is now Java 25; `--enable-native-access=ALL-UNNAMED` in the test JVMs.
- **`tools/app.py` reads the layered settings with the Drishti API's SDK** (`drishti_sdk.settings`, from the framework's pinned wheel
  through its `tools/sdkwheel.py`): the framework's `tools/settings_layers.py` is gone. The install and start tests check the new route
  (`tools/sdkwheel.py`, `tools/wheelpin.py`, `lib/api-wheel.pin` and the pinned wheel). Merges together with drishti's `i12/api-1-0`.
- **`simmBucket` is gone from `/api/v1/risk/risk-factors` (i12, Risk 0.6.0).** `FactorDictionary.Factor` no longer carries `simmBucket` (the retired SIMM field, always null); `FrtbData` builds the factor without it and `FrtbController` drops the key. The `SIMM_BUCKET` column stays accepted and ignored.

- **A tier's hot window comes from its own hot-dates, only when the site sets it (G20 ruling).** `VarTier` and `ExposureTier` register their target with `HotSpec.windowDates` = `drishti.module.banking.var.hot-dates` / `drishti.ccr.exposure.hot-dates` when the site sets the key (one log line at start), else empty, so the server's `drishti.hot.window-dates` applies (the module default 10 never overrides it). Per target now, instead of the framework reading the module's keys. `SiteHotDates` decides; `VarTierWindowTest`, `ExposureTierWindowTest`.

- **`HealthApiTest` follows the hot-memory disk contract (i12 ruling A2).** The Disk check named `limitBytes > 0` on `var/hot`, which the hot memory made 0 (the cap now governs the hot folder as a whole). It now asserts the `hot` row, its cap equal to `drishti.hot.disk.max-gb` in bytes, the modules' shares uncapped on the same path and no larger than `hot` together, and every state in ok / amber / red: equal or stronger than before.

- **`VarWindowApiTest` compares answers without their own compute time (i12 kit).** The steady-answer filter removed `computedMs` but the engine's field is `computeMs`, so Standard-named and plain answers differed whenever the two calls took different milliseconds (load); both names are removed and the test asserts the field is present and not negative.

- **VaR guide section 26 follows the hot memory (i12 H14).** The hot file's folder, window, warm-up, freshness, clean-up and disk cap are the node's hot memory's (`drishti.hot.*`); the guide names the new file path (`<drishti.hot.dir>/banking/var/<date>/DRSHVAR1-<digest>.hot`, a currency's or shard's book a variant folder), the leases that give a file back after its last reader, and the settings row that replaces `drishti.var.tier.dir`, `.disk-dates`, `.max-disk-gb`, `.keep-on-shutdown` and `.close-grace-seconds`.

- **BANK_DATA_GUIDE section 9.2 describes the one-format lake (i12).** `lake demo-all --store all=<delta|iceberg>` is the only store form; the per-system and per-domain forms, the Delta-to-Iceberg copy and `stores_equality.py` are retired in drishti; the proof is `stack_parity.py` (68 tables, 2,664 table-dates, 6,608,889 rows equal).

- **Exposure delete waits for all three matrices (i12).** `ExposureBook.closeAndDelete` is `closeThen` plus the file delete (the way VarBook shares), so the file goes only after the value, exposure and netting matrices are all unmapped. The unused `drishti.ccr.exposure.close-grace-seconds` property is gone from `ExposureProperties` (the key stays an ignored alias in the framework's `HotKeyAliases`). Test: `ExposureParityTest.closeAndDeleteWaitsForAllThreeMatrices`.
- **No hand-over timer for evicted books (i12 H8-4).** The VaR and exposure tiers share one `OpenBooks`: the open book keeps its lease and
  counts its readers (one per request, stream or background unit of work); a retired book's lease is released at once when nobody reads
  it, else by the last reader leaving. The 60-second hand-over and the tiers' schedulers are gone, and the shipped engine files no longer
  set `close-grace-seconds`. The hand-outs (`VarService.date`, in a currency, stressed, matured, held and loaded dates, the shard books,
  `ExposureService.date`) count the reader and resolve again (at most 3 times) when the book was retired in between. Background work runs
  in its own scope per unit (shard rounds and rebuilds, each PV poll, official captures, currencies built ahead); the scenario matrix
  carries the request's scope onto its workers. Tests run with `drishti.hot.strict-scopes` on; each test method of
  banking-service is one reader scope (`TestReaderScope`, JUnit service loader), set-up and workers stay unscoped.
  `TestReaderScope` fails the run when strict scopes are off (it would hide every unscoped read). The test sites that needed it are listed by
  class in the H8-4 evidence note. `HotEntryPointsStrictTest` and `ApprovalSourcesBareThreadTest` (no test scope) drive a measure source
  through the home snapshot job, a fact source through the Home facts and the approval sources from a bare thread on a mapped date.
  The tiers reach no kernel internals for the hot memory (i12 ruling A1): the node's hot folder is `HotMemory.root()` and the cold-read signal is `api.hot.HotUnavailable`; `kernel-internals.txt` keeps no `framework.server.hot` line (`BankingReachTest` passes without it).

- **Exposure date unmaps safely under readers (H8).** `ExposureBook.closeThen` runs the hot memory's release hook after the value, exposure and negative-exposure matrices are all unmapped; `ExposureTier`'s view passes it on, the same way as `VarTier`.

- **VaR date unmaps safely under readers (H8).** `VarBook.closeThen` runs the hot memory's release hook after every matrix is unmapped; `VarTier`'s view passes it on, so the file's mappings are never released while a request still reads the date.

- **Exposure hot files live in the node's hot memory (H9).** `ExposureTier` is the builder of the hot target `exposure` of module `banking` (files under `<hot.dir>/banking/exposure/<date>/`); leases with a hand-over, pins through `pin()`, the old `ccr/hot` folder removed once. `disk-dates`, `close-grace-seconds`, `version-check`, `hot-folder` are ignored and logged by the hot memory.

- **VaR hot files live in the node's hot memory (H8).** `VarTier` keeps the `DRSHVAR1` file (`VarHotFile`) as the builder of the hot target `var` of module `banking` (`<hot.dir>/banking/var/<date>[/<variant>]/DRSHVAR1-<digest>.hot`); a currency or shard book is a variant of its date (`eur`, `shard-3`, `eur-shard-3`). Window, tiers, disk cap, clean-up and delete are the hot memory's: `disk-dates`, `close-grace-seconds` and "0 = half the disk" are gone, `drishti.var.tier.dir`, `max-disk-gb` and `keep-on-shutdown` are read as aliases and logged once. Currency retention stays Banking policy, run as `HotMemory.delete` with the variant. VaR numbers are unchanged.

## 1.4.0 (2026-12-17; for Drishti framework i11.3 (`v2.9.11.i_11.3`) or later; Drishti Risk 0.4.0, Rūpaka 0.11.0)

- **ISDA SIMM is removed (owner 2026-12-17).** The `simm` engine, its API (`/api/v1/risk/simm`), the SIMM and PLAY SIMM pages, menus, command words and Help, the `simm` and `simm-parameters` kinds of the counterparty-risk pack (contracts, Sutra, samples, test data), the netting set's `SIMM` link, the CCR engine's SIMM inputs and prepare asks, the SIMM guide, contract, CLI and tests are gone; the risk-factor dictionary keeps its `SIMM_*` mapping columns.

## 1.3.1 (2026-12-16; for Drishti framework i11, `v2.9.11.i_11`; Drishti Risk 0.3.0, Rūpaka 0.11.0)

- **The VaR Explain Workbook download works again, from the card.** The explainer's workbook link was `/api/var/explain.xlsx`, a console route retired in i9e (404 DRS-1001). The VaR and ES cards now carry one row of actions: **What if ›**, **Explain ›**, **Playground ›**, **Scenario matrix ›** and **⤓ Download XLSX** (the module proxy's `/m/banking/api/var/explain.xlsx`, the page's scope and date). The Playground and Scenario matrix links moved there from the page's header strip and What-if… from the toolbar; the Explain panel no longer lists the xlsx or the "Worked in the playground" item (`VarNumberExplainer` emits no workbook links; the Playground page keeps its own Export to Excel).
- **One public base path.** `BankingPublicPaths` holds the module proxy prefix (`/m/banking`); the matured-items "more" link of the explanation (`/api/var/scope/matured`, the same retired route) uses it. `BankingPublicPathsTest` and `VarExplainApiTest` assert it. Browser tests (`test_var_explorer_browser.py`) cover the five actions in order, the Playground grid and Scenario matrix opening, the xlsx download and the Explain panel at desktop and 390 x 844.

## 1.3.0 (2026-12-15; for Drishti framework i11, `v2.9.11.i_11`; Drishti Risk 0.3.0, Rūpaka 0.11.0)

**Upgrade from 1.2.1.** Three renames reach existing installs, and the release gate proves the upgrade on a copy of an i10b install with no manual step: the rate index mnemonic of the example finance pack, `IDX`, is `RIX` (`IDX` stays the index-membership command of the us-equities pack); the module's `bi/` folders are `rupaka/`; and the Aerospike record layout of the example connectors is retired, so those examples are reloaded through the Lake loader.

- **BuildQueueSpeedCheckTest forces one collection before B5's start sample (last-fix lane).** `jcmd GC.run` runs in the server before the heap-in-use start sample, so the rise per size is the live heap above its start, not the garbage of the start-up (the three-point slope is not a limit).
- **The Rūpaka browser test says what a missing chart held (last-fix lane).** `test_rupaka_wave_c_browser.py` waits for the strip's chart through one helper; when the chart never shows, the failure carries the tile's refusal paragraph, its chart stamps and its chart element, which separate a refused specification from a chart that was never stamped. The strip's stamps themselves were Rūpaka's (a chart drawn into a panel body not yet attached).
- **Banking's copies of the SIMM, FRTB-SA, exposure and parametric maths are gone: Banking uses Drishti Quant (`risk-quant` of the exact Risk pin) for every finance formula (M5, B1).** Deleted from `banking-compute`: `simm/*`, `frtb/*`, `ccr/{ExposureMath,ExposureWhatIfMath,ExposureGrid,CsaTerms}`, `var/ParametricVar` and `MethodChoices`; the `risk-market` dependency and the `risk-market.jar` module jar are now `risk-quant`. No figure changes (the B0 golden cross-check held on every vector before the copies went). Quant raises neutral refusals, so Banking has one table of the platform's codes (`banking.QuantCodes`) and every site that tells a refusal goes through it: the SIMM parameter-file refusals (DRS-5333), the factor dictionary (DRS-5322) and the "left out by the method" summary (DRS-5331, DRS-5336) read as in the i10b release, as `QuantTextsTest` proves with literal texts captured before the copies were deleted. `drishti.var.parametric.weighting` and `.lambda` keep their own refusal words (`VarParametricTest`). The SIMM and FRTB parameter files are read with the platform's `StrictYaml` (passed to Quant as the reader). `BankingReachTest` allows `com.ash.drishtiplatform.quant` in place of `risk.market.calc`. The Banking tests of the deleted subjects went with them; each case has its counterpart in Drishti Risk's `risk-quant` tests.

- **Streamed kept-book builds (V2).** The market-risk ceiling's comment and the VaR guide (section 8.3) say what a build now reserves (16 MB + 1,536 bytes a position; its scenario rows stream to the kept disk); `memory-mb` is unchanged. `BuildQueueSpeedCheckTest` gains B5' (the heap peak of the first open, bytes a position) and B9 (the kept images of one date, each part's SHA-256, equal between the base and the lane run).

- **One owner per mnemonic: the retired finance example pack's `IDX` (Rate index) is `RIX`.** `IDX` is the index-membership command of the us-equities pack (module external_data); with both packs loaded (the test contexts that load the example packs) the loader refused us-equities ("mnemonic IDX is defined by both pack finance and pack us-equities"), which failed every Banking context test that loads the packs of the site.

- **Engine kept images: one host-wide cap and 60 dates (was 20 GB an engine); nightly pre-warm of the 5 newest dates.** `market-risk.yaml` and `ccr.yaml`: `limits.disk-gb` 20 to 0 (the node's `drishti.engine-lib.kept-max-gb` applies), `limits.disk-dates: 60`; market-risk gains the `schedule` trigger at 02:30 America/New_York with the asks `prewarm-index` and `prewarm-nodes` (`DRISHTI_MARKET_RISK_PREWARM_DATES`, `_CRON`, `_ZONE`; 0 dates turns it off). `BuildQueueSpeedCheckTest` measures the first open, concurrent opens, shared opens and a mixed load.

- **Test helpers and tests are `rupaka_*` (A1 S6).** The console test stack files `tests/console/bi_*.py` and `test_bi_*.py` are `rupaka_*` and `test_rupaka_*`; the sample report resource is under `src/test/resources/rupaka/`.

- **`BiLiveApiTest` reads the module's folders as A1 S5 left them.** Its tables come from `modules/banking/tables/banking` and its reports from `modules/banking/rupaka/reports` (it read `modules/banking/rupaka/tables`, which no longer exists).

- **Test fixes after the A1 S5 and BLAS-seam moves.** The two official-BI tests copy the module's tables from `tables/banking/` and its reports from `rupaka/<kind>/` (they looked in the old `bi/` folder, which threw in a static initialiser and failed every test of the Exposure and VaR API classes); the module-reach list treats `com.ash.drishtiplatform.math.` (the kernel's drishti-math library, which every module is given) like tools, rachana and lake: not a kernel internal.

- **`ParametricVar.matrix` takes drishti-math's `ArrayBlas`** (the framework's `LinearAlgebra` went with the one BLAS seam, so Banking did not compile against the i11 framework); the console's recorded answers are re-recorded from real servers (modules at 1.2.1).

- **The module's items are in `modules/banking/rupaka/` and its tables in `modules/banking/tables/` (A1 S5).** The folder `bi/` is renamed (files unchanged); the test stacks write `config/rupaka`.

- **The Aerospike examples are a Drishti Lake (framework S5).** `risk-store.yaml` (market-risk) and the new `credit-store.yaml` and `collateral-store.yaml` (counterparty-risk) under `connectors/examples/aerospike/` use `plugin: aerospike` and the lake file `modules/banking/examples/lakes/bank-aerospike.yaml` (the hosts from `DRISHTI_AEROSPIKE_HOSTS`, no host in a module); the old record-per-entity-per-date layout, its loader and `--ttl-days` are retired (retention is the lake's row retention). `BANK_DATA_GUIDE.md` section 9.10 and the loader table say the Lake loader.
- **The PostgreSQL examples are a Drishti Lake (framework S3).** `risk-store.yaml` (market-risk) and the new `credit-store.yaml` and `collateral-store.yaml` (counterparty-risk) under `connectors/examples/postgres/` use `plugin: postgres` and the lake file `modules/banking/examples/lakes/bank-postgres.yaml` (the bank's risk, credit and collateral tables in one schema); the data is loaded by the Lake loader (`drishti.py data load --store postgres postgresql://host:port/database/schema --user U --password-env VAR`, or `samplegen/load_rows.py --format postgres` for a `make_data.py --jsonl` tar). BANK_DATA_GUIDE.md section 9.5 and the commands table say so.
- **The test stacks' variables are `DRISHTI_RUPAKA_*` (A1 S4).** `DRISHTI_BI_*_PORT` and `DRISHTI_BI_DELTA_ROOT` of the console test stacks and shot scripts become `DRISHTI_RUPAKA_*_PORT` and `DRISHTI_RUPAKA_DELTA_ROOT`.

- **`drishti.py data load --trades` works on a Banking-only install.** The module brings its own demo-rows generator, `modules/banking/data/demo/rows.py` (it ships in the .dmod with its `trade.schema.json`): ENDUR trades in the trade contract's UPPER_SNAKE shape (header, LEGS with cash flows, EVENTS), made by the framework's neutral generator, the same bytes for the same seed, at most 10,000 trades unless `DRISHTI_DEMO_MAX_TRADES` says more. BANK_DATA_GUIDE describes what `--trades` writes.
- **`tools/gates.yaml` (the gate list of this repository).** The generators with their `--check` lines, the tier-0 commit checks, the guards, and the merge and batch commands the gates and the drill chain run, in one file read by `quick.py` of the index repository (`python3 quick.py commit`, `merge`, `batch`, `doctor`, `list`). No suite is new; the file only names them.
- **The framework's `drishti.py` is named in one place.** `tools/framework.py` `drishti_py()` is the framework's own `tools/drishti.py`; the tools that run `lake build` (pvgen, bench trades and VaR) used a path inside this repository, which has no such script. A guard test refuses the old form.

## 1.2.1 (2026-12-13; for Drishti framework i10b, `v2.9.11.i_10b`; Drishti Risk 0.2.6, Rūpaka 0.10.0)

- **The Tail point on the VaR page.** Beside Parametric, a Standard / Smoothed choice with the Advanced decay λ: Smoothed asks every panel (tiles, tree, histogram marker, contributions, history, other currencies) with `rankRule=smoothed&tailDecay=λ`, shows the badge "Smoothed — not the official VaR", and goes into the link (`tp`, `td`) and the exports. It is a per-view choice, never saved; captures, the what-if, Explain and limit use stay official. The VaR page's Smoothed figure equals the MR cube's cell for the same scope, date and λ.
- **The history of a Smoothed view is a replay with its own rule** ("Smoothed replay"): it no longer shows the Standard or official rows under the Smoothed badge.
- **Server: `GET /status` of the VaR API says `tailDecay` (the setting `var.tail-decay`), `tailDecayMin` and `tailDecayMax`; a smoothed answer's `lens` names `rankRule` and `tailDecay`.** A Standard answer is unchanged to the byte.
- **Figures held:** the bank's VaR 167,372,692 and ES 210,131,972 on the acceptance data are unchanged.
- **Version 1.2.1** with the same revision (`2.9.11.i10b`), the same Drishti Risk pin (0.2.6) and the same requirements as 1.2.0.
- **Correction:** 1.2.0 offered the smoothed rule on the market-risk lens and the Playground only, and its notes named the VaR pages too early; 1.2.1 puts it on the VaR page.
- **Documentation:** guides, tutorials, README and Help reviewed and corrected.

**Part of Drishti i10b (2026-12-12).** The versions that go together:

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i10b | `v2.9.11.i_10b` |
| Drishti API | 0.10.0 | `v0.10.0` |
| Drishti AI | 0.9.0 | `v0.9.0` |
| Drishti Platform Engines | 0.3.0 | `v0.3.0` |
| Rachana | 1.8.0 | `v1.8.0` |
| Drishti Elements | 4.0.1 | `v4.0.1` |
| Drishti Lake | 0.9.6 | `v0.9.6` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.3.0 | `v1.3.0` |
| Drishti Rūpaka | 0.10.0 | `v0.10.0` |
| Drishti Banking | 1.2.1 | `v1.2.1` |
| Drishti Risk | 0.2.6 | `v0.2.6` |
| Drishti Genomics | 0.1.3 | `v0.1.3` |

## 1.2.0 (2026-12-12; for Drishti framework i10b, `v2.9.11.i_10b`; Drishti Risk 0.2.6, Rūpaka 0.10.0)

- **Version 1.2.0 (i10b).** Pins Drishti Risk 0.2.6 (`drishti.risk.version`; the release guard `DRISHTI_RELEASE=1 pytest tests/test_pin.py` refuses a development pin), requires Rūpaka `>=0.9 <2` (0.10.0 ships with the release) and Elements `>=4.0 <5`; the revision is `2.9.11.i10b`.
- **Fix: a VaR request with no date on the engine path.** The engine routes (headline, path, history, contributions, tree, what-if, capture) read a request that names no date as the newest date the VaR data holds, not as a 400 "the engine path needs the business date" (`doctor --acceptance` asks for none).
- **The smoothed tail point.** The VaR pages, the VaR Playground and the market-risk lens take the smoothed tail rule of Drishti Risk 0.2.6 on the wire (`rankRule=smoothed&tailDecay=`), through a Tail point selector and the Advanced decay; VAR_GUIDE 18.1a and SETTINGS (`var.tail-decay`) name it. The default rule and every figure are unchanged: VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972.
- **One VarMath.** `banking-compute` drops its own VarMath, VarCalc and Backtest and uses Drishti Risk's risk-market.
- **Bring your data.** Guides for the 26 Banking risk kinds (generated), hand files, a landing page per pack, an index by module, pack and kind, with a reachability guard; the neutral trades generator of the pivot benchmark is Banking's.
- **Fixes.** A VaR route that names no date reads it as none, so the engine's default moves back when a date is deleted; a VaR date with no data says in words which dates the lake holds; the risk-market calc API is a library, not a kernel internal.
- **Elements 4.** The console JavaScript and templates use the fine libraries of Elements 4.0.1.

- **Docs: the smoothed tail point has a worked example** in VAR_GUIDE 18.1a (the six losses 100 90 80 70 60 50: 59.047619 against the standard 50).

- **Docs: Bring your extract, a neutral guide from a CSV to the JSON Lines kinds.** `modules/banking/guides/BRING_YOUR_EXTRACT.md` (Help page of the module): the mapping table, the type rules, a standard-library converter and the check-then-load steps, with made-up column names only. Linked from `BANK_DATA_GUIDE.md` and from every kind's page that says the extract is converted by your own loader (hand files and pages, and the pack READMEs that carry the sentence).
- **`tools/bench/schemas/trades.schema.json`: the trades of the pivot benchmark are Banking's.** The framework's benchmark generator is neutral now (`tools/bench/schemagen.py`, workplan schema); this schema (`bench_trade`, 40 columns, the views V1 to V5 and the rollup) makes the same rows the framework's `trade_row` made before, byte for byte (`tools/bench/test_trades_schema.py`, needs `DRISHTI_FRAMEWORK`). Use it with `pivot_bench.py --schema trades` and `DRISHTI_APP_HOME` at this folder.

**Part of Drishti i10b (2026-12-12).** The versions that go together:

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i10b | `v2.9.11.i_10b` |
| Drishti API | 0.10.0 | `v0.10.0` |
| Drishti AI | 0.9.0 | `v0.9.0` |
| Drishti Platform Engines | 0.3.0 | `v0.3.0` |
| Rachana | 1.8.0 | `v1.8.0` |
| Drishti Elements | 4.0.1 | `v4.0.1` |
| Drishti Lake | 0.9.6 | `v0.9.6` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.3.0 | `v1.3.0` |
| Drishti Rūpaka | 0.10.0 | `v0.10.0` |
| Drishti Banking | 1.2.0 | `v1.2.0` |
| Drishti Risk | 0.2.6 | `v0.2.6` |
| Drishti Genomics | 0.1.3 | `v0.1.3` |

## 1.1.0 (2026-12-11; for Drishti framework i10a, `v2.9.11.i_10a`; Drishti Risk 0.2.5, Rūpaka 0.9.0)

- **Version 1.1.0 (i10a).** The version of each module is the `version:` of its `module.yaml` (the one place; `distribution/*.yaml` repeat it for the distribution file). Banking requires `rupaka >=0.9 <2` (Rūpaka 0.9.0 is the pre-1.0 release).
- **`app.py install` installs Rūpaka's console part** (from `DRISHTI_RUPAKA_HOME`) beside Banking's: without it the BI pages answered 404. **`app.py demo-lake`** builds the demo lake with Banking's data (the framework's test data and `testdata/` as one folder, junctions on Windows), so the acceptance figures need no test tooling.
- **`deploy/stack/banking-stack.yaml`** is Banking's cluster file (every member reads the demo lake: `lake: demo`, a framework feature of the same release); the guides start a cluster with `start cluster --cluster <it>` and the layered `--settings base.ini,banking.ini`.
- Guides: deployment, QA, IDE, install and upgrade guides name Rūpaka and the cluster file; **`docs/WINDOWS_DEPLOYMENT_1.1.0.md`** is the numbered Windows walkthrough.
- **C1 rest: the retired example packs' generators are Banking's.** `tools/packgen/{climate,liquidity,oprisk,retail}` (the climate-risk, liquidity-risk, operational-risk and retail-banking packs in `examples/packs`, which this repository already held) come from the framework, and `tools/packgen/example_packs.py` puts this repository's generator folders first and the framework's `packgen/common` (the pack builder `packbuild.py`) after them; the builder writes here through `DRISHTI_GENERATORS_ROOT`. The four `--check` runs are green (retail-banking's eight Sutras are regenerated at the newest Rachana level, 1.5). `make_sutras.py`, `trades/tests.py` read the licence header from the framework; `trades/endur.py` reaches the framework's `comswap_synth.py`; `make_testdata.py` reaches the framework's tool folders; `tools/framework.py` shares `tools/testdata`. `checksums/moved-files.sha256` lists the moved generators.

- **W7 (C1 and carry-in 20): the generators and the trade-grain stack are Banking's.** `tests/console/trade_grain_stack.py` (was in the framework's console tests, where `tools/pvgen/morning.py` does not exist: 8 tests skipped) reads `tools/pvgen/morning.py` of this repository, and the pvgen tools reach the framework's helpers through `framework.reach()`. The test-data universe (`tools/testdata/universe.py`, `make_testdata.py`, `history.py`, `marketdays.py`, `test_testdata.py`, `test_market_quotes.py`) comes from the framework, which no longer holds it.

**Part of Drishti i10a, the structure release (2026-12-11).** The extension API, Drishti AI, the platform engines and Rūpaka are products of their own, the server is carved into capability jars, and every Maven coordinate is `com.ash.drishtiplatform.<product>`. The versions that go together (the index repository's `COMPATIBILITY.md`, row `i10a`):

| Product | Version | Tag |
|---|---|---|
| Drishti (framework) | i10a | `v2.9.11.i_10a` |
| Drishti API | 0.9.0 | `v0.9.0` |
| Drishti AI | 0.9.0 | `v0.9.0` |
| Drishti Platform Engines | 0.2.0 | `v0.2.0` |
| Rachana | 1.7.0 | `v1.7.0` |
| Drishti Elements | 3.8.1 | `v3.8.1` |
| Drishti Lake | 0.9.5 | `v0.9.5` |
| Drishti Tools | 1.2.0 | `v1.2.0` |
| GenUI sample | 1.2.2 | `v1.2.2` |
| Drishti Rūpaka | 0.9.0 | `v0.9.0` |
| Drishti Banking | 1.1.0 | `v1.1.0` |
| Drishti Risk | 0.2.5 | `v0.2.5` |
| Drishti Genomics | 0.1.2 | `v0.1.2` |

Known items of i10a (all products): some Python tools tests that start a JVM are load-sensitive (they pass alone); the Rūpaka standalone host is not in i10a (Rūpaka 0.9.0 is the `rupaka` module);
twelve framework mechanisms are covered only through Banking's tests; the Analytics engine is off by default until measured; the cluster Net tests are parked for Drill B (the final i10).

Upgrade from 1.0.0: build the i10a framework first ([Deployment and QA guide](https://github.com/drishti-platform/drishti/blob/v2.9.11.i_10a/docs/DEPLOYMENT_AND_QA_GUIDE.md), section 4.1), build and install Drishti Rūpaka 0.9.0 and Drishti Risk 0.2.5, then `tools/app.py check | build | pack | install` here ([docs/INSTALL.md](docs/INSTALL.md), [docs/UPGRADE_FROM_SINGLE_INSTALL.md](docs/UPGRADE_FROM_SINGLE_INSTALL.md)); on Windows [docs/WINDOWS_DEPLOYMENT_1.1.0.md](docs/WINDOWS_DEPLOYMENT.md). A Banking 1.0.0 package does not load on i10a: rebuild it.

## 1.0.0 (2026-12-09; for Drishti framework i9f, `v2.9.11.i_9f`; Drishti Risk 0.2.4)

- First release as its own repository. The banking and trading-systems modules, the console plugin, the Drishti Risk pin, the Banking distribution
  (`drishti.banking.yaml`, with `drishti.risk.yaml`), the banking guides, lenses, mock-ups and test data moved out of the Drishti framework, which is
  now domain-free. The history of every moved code, config, test and document file is kept.
- The `var`, `exposure`, `sens`, `frtb`, `simm` and `play` command groups ship in the package: `module.yaml` declares `cli:` (the four files now in
  `modules/banking/cli/`, their tests stay in `tools/`), so a packaged install has them; `tests/test_packaged_cli.py` proves it.
- `tools/app.py` builds, packs, installs and tests the application against one exact framework revision (`.mvn/maven.config`); a `.dmod` is packed
  against the exec jar of the install it runs on.
- `tools/drill.py`: the application's proof set (build, pack, install, start, goldens, risk side by sides, tests) in parts, with a resumable journal.
- `config/acceptance.yaml` holds the golden figures: VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972, unchanged by the move.
- `docs/UPGRADE_FROM_SINGLE_INSTALL.md`: moving a running single install (backup, framework upgrade, application install, `plugins.dirs`, the upgrade
  report, verification, roll back).
- Following framework i9f: the revision is `2.9.11.i9f`; the Risk distribution names its Domains menu `Risk` (`menus: domain:`); the P&L explain panel is a
  waterfall; Help pages name their packs (`pack:`), the Help tile is `Risk measures`; the four Rachana examples carry their notes
  (`modules/banking/examples/rachana/README.md`); the guide `CORRELATION_AND_BETA_GUIDE.md` holds CORRC and EQB (moved from the framework's groupings guide);
  the recorded answers are re-made from real servers (a server lists the modules and commands of the distribution it runs).
- The VaR settings take the module's keys (`DRISHTI_MODULE_BANKING_VAR_*`); the `DRISHTI_VAR_*` variables are retired.
